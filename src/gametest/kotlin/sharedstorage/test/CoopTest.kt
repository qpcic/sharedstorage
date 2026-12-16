package sharedstorage.test

import sharedstorage.config.Config
import sharedstorage.coop.ContainerContents
import sharedstorage.coop.CoopClient
import sharedstorage.coop.CoopCommands
import sharedstorage.coop.CoopException
import sharedstorage.coop.CoopState
import sharedstorage.coop.CoopStorage
import sharedstorage.coop.CoopSync
import sharedstorage.coop.StoredItem
import sharedstorage.coop.StoredSackItem
import sharedstorage.coop.Upload
import sharedstorage.search.screen.ItemSearchScreen
import sharedstorage.sources.RemoteItems
import sharedstorage.storage.ChestItem
import sharedstorage.storage.IslandChestStorage
import sharedstorage.storage.UpdateKeys
import sharedstorage.storage.UpdateLog
import sharedstorage.storage.UpdateStamp
import sharedstorage.utils.asBlueprint
import com.mojang.serialization.JsonOps
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import tech.thatgravyboat.skyblockapi.api.SkyBlockAPI
import tech.thatgravyboat.skyblockapi.api.events.profile.ProfileChangeEvent
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI
import tech.thatgravyboat.skyblockapi.api.remote.api.SkyBlockId

/**
 * Plays one member through the real mod and two made-up members through the client.
 * Needs the sync server from `backend/` and its address in the SHAREDSTORAGE_SYNC_SERVER environment variable.
 */
@Suppress("UnstableApiUsage")
class CoopTest(private val context: ClientGameTestContext, private val server: String) {

    private val alice = CoopClient(server, "00000000-0000-4000-8000-00000000000a", "Alice")
    private val bob = CoopClient(server, "00000000-0000-4000-8000-00000000000b", "Bob")

    private val now = System.currentTimeMillis()
    private val sharedChest = BlockPos(1, 64, 1)
    private val sharedChestHalf = BlockPos(2, 64, 1)
    private val ownChest = BlockPos(5, 64, 5)
    private val bobsChest = BlockPos(-9, 70, 9)

    fun run() {
        onClient { ProfileChangeEvent("Test").post(SkyBlockAPI.eventBus) }
        // The data of the new profile is loaded in the background.
        context.waitTicks(20)
        onClient {
            check(CoopStorage.state != null) { "No profile loaded" }
            Config.syncServer = server
            CoopStorage.replace(CoopState())
            IslandChestStorage.clear()
            IslandChestStorage.replace(
                mapOf(
                    sharedChest to listOf(ChestItem(ItemStack(Items.DIRT, 10), 0, sharedChest, sharedChestHalf)),
                    ownChest to listOf(ChestItem(ItemStack(Items.COBBLESTONE, 7), 4, ownChest, null)),
                ),
            )
            UpdateLog[UpdateKeys.chest(sharedChest)] = UpdateStamp(now - 60_000, "me")
            UpdateLog[UpdateKeys.chest(ownChest)] = UpdateStamp(now - 60_000, "me")
            CoopCommands.create()
        }
        waitFor { (CoopStorage.active?.lastSync ?: 0) > 0 && !CoopSync.isBusy }
        val code = fromClient { CoopStorage.active!!.code }
        val me = fromClient { it.user.profileId.toString() }

        try {
            checkExchange(code, me)
            checkAutomaticSync(code)
            checkScreen()
            checkLimits(code)
        } finally {
            alice.leave(code)
            bob.leave(code)
        }
        sync()
        onClient { check(RemoteItems.getAll(null).isEmpty()) { "Members who left should be gone" } }
        val client = fromClient { CoopSync.client() }
        client.leave(code)
        onClient { CoopStorage.replace(CoopState()) }
    }

    private fun checkExchange(code: String, me: String) {
        val seen = alice.sync(
            code, 0,
            listOf(
                upload("backpack:3", items(ItemStack(Items.COBBLESTONE, 64), ItemStack(Items.DIAMOND, 5))),
                upload("rift_inventory", items(ItemStack(Items.BEDROCK, 1))),
                upload("sacks", { ContainerContents(sackItems = listOf(StoredSackItem(SkyBlockId.item("COBBLESTONE"), 5000, now))) }),
                // Older than what the game has, so this must not win.
                upload(UpdateKeys.chest(ownChest), items(ItemStack(Items.SAND, 1)), now - 120_000),
            ),
        )
        val mine = seen.containers.associateBy { it.key }
        check(mine.getValue("inventory").owner == me) { "Alice should see my inventory" }
        onClient {
            val inventory = ContainerContents.decode(mine.getValue("inventory").data!!)!!.items.map { it.item.create() }
            check(inventory.any { it.item == Items.DIAMOND_SWORD }) { "No sword in $inventory" }
            check(inventory.filter { it.item == Items.COBBLESTONE }.sumOf { it.count } == 128)
            check(ContainerContents.decode(mine.getValue(UpdateKeys.PETS).data!!)!!.items.size == 2) { "Alice should see the pets from PetTest" }
            val chest = ContainerContents.decode(mine.getValue(UpdateKeys.chest(sharedChest)).data!!)!!
            check(chest.otherHalf == sharedChestHalf && chest.items.single().item.create().count == 10)
        }

        bob.sync(
            code, 0,
            listOf(
                upload("ender_chest:1", items(ItemStack(Items.ENDER_PEARL, 16))),
                upload("inventory", items(ItemStack(Items.COBBLESTONE, 3))),
                upload(UpdateKeys.chest(sharedChest), items(ItemStack(Items.GOLD_INGOT, 20), otherHalf = sharedChestHalf)),
                upload(UpdateKeys.chest(bobsChest), items(ItemStack(Items.EMERALD, 9))),
            ),
        )
        sync()
        onClient {
            val chests = IslandChestStorage.getItems().associate { it.pos to it.itemStack }
            check(chests.mapValues { it.value.item } == mapOf(sharedChest to Items.GOLD_INGOT, ownChest to Items.COBBLESTONE, bobsChest to Items.EMERALD)) { "$chests" }
            check(UpdateLog[UpdateKeys.chest(sharedChest)] == UpdateStamp(now, "Bob"))
            check(UpdateLog[UpdateKeys.chest(ownChest)]?.player == "me")
            check(RemoteItems.members.map { it.name } == listOf("Alice", "Bob"))
            check(RemoteItems.getAll(null).size == 5) { "Expected 5 items without the Rift, got ${RemoteItems.getAll(null).map { it.itemStack }}" }
            check(RemoteItems.getAll(RemoteItems.members[0].uuid).size == 4)

            // Break a chest; the others should lose it too.
            UpdateLog.remove(UpdateKeys.chest(bobsChest))
            IslandChestStorage.replace(mapOf(bobsChest to emptyList()))
            CoopStorage.onChestRemoved(UpdateKeys.chest(bobsChest))
        }
        sync()
        val broken = bob.sync(code, 0, emptyList()).containers.single { it.key == UpdateKeys.chest(bobsChest) }
        check(broken.data == null) { "Broken chests should be removed for everyone" }

        // Nothing changed, so nothing but the inventory (which the game may touch) is sent again.
        val rev = bob.sync(code, 0, emptyList()).rev
        sync()
        val repeated = bob.sync(code, rev, emptyList()).containers.map { it.key }
        check(repeated.all { it == "inventory" }) { "Sent again without a change: $repeated" }

        // What is saved to disk must load again.
        onClient {
            val state = CoopStorage.active!!
            val ops = JsonOps.INSTANCE
            val codec = CoopState.CODEC
            val loaded = codec.parse(ops, codec.encodeStart(ops, state).getOrThrow()).getOrThrow()
            check(loaded.code == state.code && loaded.remote == state.remote && loaded.uploaded == state.uploaded)
        }
    }

    /** Pretends to be on SkyBlock, so that the mod starts syncing on its own. */
    private fun checkAutomaticSync(code: String) {
        val before = fromClient { CoopStorage.active!!.lastSync }
        bob.sync(code, 0, listOf(upload("vault", items(ItemStack(Items.NETHER_STAR, 1)), now + 1)))
        onClient {
            setPrivate(LocationAPI, "isOnSkyBlock", true)
            setPrivate(ProfileAPI, "isLoaded", true)
        }
        waitFor { CoopStorage.active!!.lastSync > before && !CoopSync.isBusy }
        onClient {
            setPrivate(LocationAPI, "isOnSkyBlock", false)
            check(RemoteItems.getAll(null).any { it.itemStack.item == Items.NETHER_STAR }) { "The automatic sync should bring Bob's vault" }
        }
    }

    private fun checkScreen() {
        onClient {
            ItemSearchScreen.search = null
            ItemSearchScreen.state.set("")
        }
        context.setScreen { ItemSearchScreen }
        context.waitTicks(5)
        onClient {
            val stone = ItemSearchScreen.items.single { it.itemStack.item == Items.COBBLESTONE && it.itemStack.count < 5000 }
            check(stone.itemStack.count == 128 + 7 + 64 + 3) { "Expected everyone's cobblestone, got ${stone.itemStack.count}" }
            println("Co-op tooltip: ${stone.context.collectLines().map { it.string } + UpdateStamp.describe(stone.updates).map { it.string }}")
        }
        hover(Items.COBBLESTONE)
        context.takeScreenshot("coop-all")
        onClient {
            ItemSearchScreen.member = RemoteItems.members[0].uuid
            ItemSearchScreen.rebuildItems()
            ItemSearchScreen.addItems()
            check(ItemSearchScreen.items.size == 4) { "Alice has 4 items, got ${ItemSearchScreen.items.map { it.itemStack }}" }
        }
        hover(Items.DIAMOND)
        context.takeScreenshot("coop-member")
        context.setScreen { null }
    }

    /** Items are laid out in rows of 20 by 20 pixels below the toolbar. */
    private fun hover(item: Item) {
        val (x, y) = fromClient { client ->
            val index = ItemSearchScreen.items.indexOfFirst { it.itemStack.item == item }
            val columns = (ItemSearchScreen.widgetWidth - 15) / 20
            val left = (ItemSearchScreen.width - ItemSearchScreen.widgetWidth) / 2 + 14
            val top = (ItemSearchScreen.height - ItemSearchScreen.widgetHeight) / 2 + 42
            val scale = client.window.guiScale
            Pair((left + index % columns * 20) * scale.toDouble(), (top + index / columns * 20) * scale.toDouble())
        }
        context.input.setCursorPos(x, y)
        context.waitTicks(5)
    }

    private fun checkLimits(code: String) {
        val stranger = CoopClient(server, "00000000-0000-4000-8000-00000000000c", "Stranger")
        val message = runCatching { stranger.sync(code, 0, emptyList()) }.exceptionOrNull()?.message
        check(message == "This co-op is full") { "Unexpected answer for a fourth member: $message" }
        check(runCatching { CoopClient("http://example.com", "", "") }.exceptionOrNull() is CoopException) { "Unencrypted servers must be refused" }
    }

    private fun items(vararg stacks: ItemStack, otherHalf: BlockPos? = null) = {
        ContainerContents(stacks.mapIndexed { slot, stack -> StoredItem(stack.asBlueprint(), slot) }, otherHalf = otherHalf)
    }

    private fun upload(key: String, contents: () -> ContainerContents, time: Long = now) =
        Upload(key, time, fromClient { contents().encode(ContainerContents.createOps())!! })

    private fun sync() {
        val before = fromClient { CoopStorage.active!!.lastSync }
        context.waitTicks(1)
        onClient { CoopSync.syncNow() }
        waitFor { CoopStorage.active!!.lastSync > before && !CoopSync.isBusy }
    }

    private fun waitFor(condition: () -> Boolean) = context.waitFor({ condition() }, 20 * 20)
    private fun onClient(action: (Minecraft) -> Unit) = context.runOnClient<RuntimeException> { action(it) }
    private fun <T> fromClient(action: (Minecraft) -> T): T = context.computeOnClient<T, RuntimeException> { action(it) }

    private fun setPrivate(target: Any, field: String, value: Any) =
        target.javaClass.getDeclaredField(field).apply { isAccessible = true }.set(null, value)
}
