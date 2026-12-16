package sharedstorage.test

import sharedstorage.search.highlight.ItemHighlighter
import sharedstorage.search.filter.ItemFilter
import sharedstorage.search.screen.ItemSearchScreen
import sharedstorage.storage.ChestItem
import sharedstorage.storage.DimensionInventory
import sharedstorage.sources.ArmorWardrobeContext
import sharedstorage.sources.BackpackStorageItemContext
import sharedstorage.sources.EnderChestStorageItemContext
import sharedstorage.sources.EquipmentWardrobeContext
import sharedstorage.sources.MuseumItemContext
import sharedstorage.sources.RiftEnderchestPageContext
import sharedstorage.storage.UpdateKeys
import sharedstorage.storage.UpdateStamp
import com.mojang.serialization.Codec
import tech.thatgravyboat.skyblockapi.api.profile.items.museum.MuseumCategory
import com.mojang.serialization.JsonOps
import com.teamresourceful.resourcefulconfig.api.client.ResourcefulConfigScreen
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.resources.RegistryOps
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

private object PearlFilter : ItemFilter {
    override fun test(stack: ItemStack) = stack.item == Items.ENDER_PEARL
}

@Suppress("UnstableApiUsage")
object SearchScreenTest : FabricClientGameTest {

    override fun runTest(context: ClientGameTestContext) {
        context.worldBuilder().create().use { world ->
            context.waitTicks(60)
            world.server.runCommand("give @a diamond_sword")
            world.server.runCommand("give @a cobblestone 64")
            world.server.runCommand("give @a cobblestone 64")
            world.server.runCommand("give @a ender_pearl 16")
            context.waitTicks(10)

            context.runOnClient<RuntimeException> {
                checkCodecs(it)
                checkUpdates()
            }

            context.setScreen { ItemSearchScreen }
            context.waitTicks(5)
            context.input.setCursorPos(218.0, 185.0)
            context.waitTicks(5)
            context.takeScreenshot("search-all")
            context.runOnClient<RuntimeException> {
                val stone = ItemSearchScreen.items.filter { it.itemStack.item == Items.COBBLESTONE }
                check(stone.sumOf { it.itemStack.count } == 128) { "Expected 128 cobblestone, got $stone" }
                ItemSearchScreen.state.set("pearl")
                ItemSearchScreen.refreshSearch("pearl")
                check(ItemSearchScreen.items.count { ItemSearchScreen.matches(it.itemStack) } == 1) { "Search should match one item" }
            }
            context.waitTicks(5)
            context.takeScreenshot("search-pearl")

            context.setScreen { null }
            context.runOnClient<RuntimeException> { ItemHighlighter.setHighlight(PearlFilter) }
            context.waitTicks(5)
            context.takeScreenshot("highlight")

            context.setScreen { ResourcefulConfigScreen.getFactory("sharedstorage").apply(null) }
            context.waitTicks(5)
            context.takeScreenshot("config")
            context.setScreen { null }

            PetTest(context, world).run()

            val server = System.getenv("SHAREDSTORAGE_SYNC_SERVER")
            if (server != null) CoopTest(context, server).run() else println("Skipped the co-op test, SHAREDSTORAGE_SYNC_SERVER is not set")
        }
    }

    private fun checkUpdates() {
        mapOf(
            "Ender Chest (2/9)" to EnderChestStorageItemContext(2).updateKey,
            "Jumbo Backpack (Slot #12)" to BackpackStorageItemContext(12).updateKey,
            "Greater Backpack ✦ (Slot #3)" to BackpackStorageItemContext(3).updateKey,
            "Rift Storage" to RiftEnderchestPageContext(1).updateKey,
            "(2/3) Armor Sets" to ArmorWardrobeContext(10).updateKey,
            "(1/3) Equipment Sets" to EquipmentWardrobeContext(9).updateKey,
            "Museum ➜ Special Items" to MuseumItemContext(MuseumCategory.SPECIAL_ITEMS).updateKey,
            "Accessory Bag (1/2)" to UpdateKeys.ACCESSORY_BAG,
            "(2/3) Pets" to UpdateKeys.PETS,
            "Auction House" to null,
        ).forEach { (title, expected) ->
            val actual = UpdateKeys.fromTitle(title, inRift = false)
            check(actual == expected) { "$title: expected $expected, got $actual" }
        }

        val old = UpdateStamp(1_700_000_000_000, "jan")
        val new = UpdateStamp(1_790_000_000_000, "friend")
        fun lines(vararg stamps: UpdateStamp?) = UpdateStamp.describe(stamps.toList()).map { it.string }
        check(lines(null) == listOf("Last updated: unknown"))
        check(lines(new, new) == listOf("Last updated on $new"))
        check(lines(old, new, null).size == 3 && lines(old, new)[1] == "Oldest part updated on $old")
        println("Tooltip sample: ${lines(old, new)}")
    }

    private fun checkCodecs(client: Minecraft) {
        val ops = RegistryOps.create(JsonOps.INSTANCE, client.level!!.registryAccess())
        fun <T> roundTrip(codec: Codec<T>, value: T): T =
            codec.parse(ops, codec.encodeStart(ops, value).getOrThrow()).getOrThrow()

        val chest = roundTrip(ChestItem.CODEC, ChestItem(ItemStack(Items.DIAMOND, 3), 5, BlockPos(1, 2, 3), BlockPos(2, 2, 3)))
        check(chest.itemStack.count == 3 && chest.slot == 5 && chest.posList == listOf(BlockPos(1, 2, 3), BlockPos(2, 2, 3)))

        val inventory = DimensionInventory()
        inventory.updateInventory(listOf(ItemStack(Items.DIAMOND, 2), ItemStack.EMPTY))
        inventory.updateArmour(EquipmentSlot.HEAD, ItemStack(Items.DIAMOND_HELMET))
        inventory.updateArmour(EquipmentSlot.FEET, ItemStack(Items.DIAMOND_BOOTS))
        val loaded = roundTrip(DimensionInventory.CODEC, inventory)
        check(loaded.inventory.size == 2 && loaded.inventory[0].count == 2)
        check(loaded.armour.size == 2)
    }
}
