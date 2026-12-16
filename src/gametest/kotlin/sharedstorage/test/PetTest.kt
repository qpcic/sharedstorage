package sharedstorage.test

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext
import net.minecraft.core.component.DataComponents
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.world.SimpleContainer
import net.minecraft.world.SimpleMenuProvider
import net.minecraft.world.inventory.ChestMenu
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.CustomData
import net.minecraft.world.item.component.ItemLore
import sharedstorage.search.screen.ItemSearchScreen
import sharedstorage.search.screen.SearchCategory
import sharedstorage.storage.PetStorage
import sharedstorage.storage.Pets
import sharedstorage.storage.UpdateKeys
import sharedstorage.storage.UpdateLog
import tech.thatgravyboat.skyblockapi.api.SkyBlockAPI
import tech.thatgravyboat.skyblockapi.api.events.profile.ProfileChangeEvent
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI
import tech.thatgravyboat.skyblockapi.utils.extentions.getRawLore

/** Opens made-up Pets menus on the test server. */
@Suppress("UnstableApiUsage")
class PetTest(private val context: ClientGameTestContext, private val world: TestSingleplayerContext) {

    fun run() {
        context.runOnClient<RuntimeException> { ProfileChangeEvent("Test").post(SkyBlockAPI.eventBus) }
        context.waitTicks(20)
        setOnSkyBlock(true)

        open("(1/2) Pets", "Tiger", "Wolf")
        expect("Tiger", "Wolf")
        open("(2/2) Pets", "Bee")
        expect("Tiger", "Wolf", "Bee")

        // Sorting moves pets between pages; nothing may get lost while only one page was seen.
        open("(1/2) Pets", "Bee", "Tiger")
        expect("Tiger", "Wolf", "Bee")
        // Wolf is gone from both pages now.
        open("(2/2) Pets", "Rabbit")
        expect("Tiger", "Bee", "Rabbit")

        // A search or another menu must not change anything.
        open("Pets: \"tiger\"", "Tiger")
        open("Choose Pet", "Squid")
        expect("Tiger", "Bee", "Rabbit")

        // A menu that is still filling up must not remove pets.
        open("Pets", "Tiger", isLoaded = false)
        expect("Tiger", "Bee", "Rabbit")
        open("Pets", "Tiger", "Bee")
        expect("Tiger", "Bee")

        context.setScreen { null }
        setOnSkyBlock(false)
        context.runOnClient<RuntimeException> {
            check(UpdateLog[UpdateKeys.PETS] != null) { "Pets need an update time" }
            val lore = PetStorage.pets.first().getRawLore()
            check(lore == listOf("Combat Pet")) { "The click hint should be gone: $lore" }
            check(Pets().items.isEmpty())
        }

        context.setScreen { ItemSearchScreen }
        context.runOnClient<RuntimeException> {
            ItemSearchScreen.search = null
            ItemSearchScreen.state.set("")
            ItemSearchScreen.category = SearchCategory.PETS
            ItemSearchScreen.rebuildItems()
            ItemSearchScreen.addItems()
            check(ItemSearchScreen.items.size == 2)
        }
        context.input.setCursorPos(218.0, 185.0)
        context.waitTicks(5)
        context.takeScreenshot("pets")
        context.setScreen { null }
        context.runOnClient<RuntimeException> { ItemSearchScreen.category = SearchCategory.ALL }
    }

    private fun expect(vararg names: String) = context.runOnClient<RuntimeException> {
        val actual = PetStorage.pets.map { it.hoverName.string.removePrefix("[Lvl 100] ") }
        check(actual.toSet() == names.toSet() && actual.size == names.size) { "Expected ${names.toList()}, got $actual" }
    }

    private fun open(title: String, vararg pets: String, isLoaded: Boolean = true) {
        world.server.runOnServer<RuntimeException> { server ->
            val container = SimpleContainer(54)
            pets.forEachIndexed { index, name -> container.setItem(10 + index, pet(name)) }
            if (isLoaded) container.setItem(49, ItemStack(Items.BARRIER))
            server.playerList.players.first().openMenu(
                SimpleMenuProvider({ id, inventory, _ -> ChestMenu.sixRows(id, inventory, container) }, Component.literal(title)),
            )
        }
        context.waitTicks(10)
    }

    private fun pet(name: String) = ItemStack(Items.PLAYER_HEAD).also {
        val info = """{"type":"${name.uppercase()}","active":false,"exp":2.5E7,"tier":"LEGENDARY","hideInfo":false,"candyUsed":0,"uuid":"uuid-$name"}"""
        it.set(DataComponents.CUSTOM_NAME, Component.literal("[Lvl 100] $name"))
        it.set(DataComponents.LORE, ItemLore(listOf("Combat Pet", "", "Left-click to summon!", "Right-click to convert to an item!").map(Component::literal)))
        it.set(DataComponents.CUSTOM_DATA, CustomData.of(CompoundTag().apply { putString("id", "PET"); putString("petInfo", info) }))
    }

    private fun setOnSkyBlock(value: Boolean) = context.runOnClient<RuntimeException> {
        LocationAPI.javaClass.getDeclaredField("isOnSkyBlock").apply { isAccessible = true }.set(null, value)
    }
}
