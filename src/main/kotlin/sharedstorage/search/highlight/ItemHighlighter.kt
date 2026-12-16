package sharedstorage.search.highlight

import com.google.common.collect.Queues
import com.teamresourceful.resourcefullib.common.color.Color
import sharedstorage.config.Config
import sharedstorage.storage.ChestItem
import sharedstorage.storage.IslandChestStorage
import sharedstorage.search.highlight.ItemSearchComponent
import sharedstorage.search.highlight.ItemStackCreateEvent
import sharedstorage.search.filter.ItemFilter
import me.owdding.lib.repo.SacksRepoData
import me.owdding.lib.rendering.world.RenderTypes
import net.minecraft.core.component.DataComponents
import net.minecraft.world.item.component.TooltipDisplay
import net.minecraft.world.phys.shapes.Shapes
import tech.thatgravyboat.skyblockapi.utils.extentions.translated
import net.minecraft.core.BlockPos
import net.minecraft.util.ARGB
import net.minecraft.world.item.ItemStack
import tech.thatgravyboat.skyblockapi.api.events.base.Subscription
import tech.thatgravyboat.skyblockapi.api.events.base.predicates.InventoryTitle
import tech.thatgravyboat.skyblockapi.api.events.base.predicates.MustBeContainer
import tech.thatgravyboat.skyblockapi.api.events.base.predicates.OnlyIn
import tech.thatgravyboat.skyblockapi.api.events.base.predicates.OnlyNonGuest
import tech.thatgravyboat.skyblockapi.api.events.base.predicates.OnlyOnSkyBlock
import tech.thatgravyboat.skyblockapi.api.events.render.RenderWorldEvent
import tech.thatgravyboat.skyblockapi.api.events.screen.ContainerCloseEvent
import tech.thatgravyboat.skyblockapi.api.events.screen.InventoryChangeEvent
import tech.thatgravyboat.skyblockapi.api.item.replaceVisually
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI
import tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland
import tech.thatgravyboat.skyblockapi.api.profile.items.storage.PlayerStorageInstance
import tech.thatgravyboat.skyblockapi.api.profile.items.storage.StorageAPI
import tech.thatgravyboat.skyblockapi.api.remote.api.SkyBlockId
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.helpers.McPlayer
import tech.thatgravyboat.skyblockapi.helpers.McScreen
import tech.thatgravyboat.skyblockapi.impl.tagkey.ItemTag
import tech.thatgravyboat.skyblockapi.utils.extentions.cleanName
import tech.thatgravyboat.skyblockapi.utils.extentions.clearAnd
import tech.thatgravyboat.skyblockapi.utils.extentions.getSkyBlockId
import java.util.Collections
import java.util.Queue
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


object ItemHighlighter {

    var currentSearch: ItemFilter? = null
        private set
    private val allItems: MutableSet<ItemStack> = Collections.newSetFromMap(WeakHashMap())
    private var future: Job? = null
    private val chests: MutableSet<BlockPos> = mutableSetOf()

    private var hasHighlightInCurrentInventory = false

    private val queue: Queue<ItemStack> = Queues.newConcurrentLinkedQueue()
    private var scheduled = AtomicBoolean(false)

    private val enderchest = Regex("Ender Chest Page (\\d+)")
    private val backpack = Regex("Backpack Slot (\\d+)")
    private val sackSize = Regex("(LARGE|MEDIUM|SMALL)_")

    private fun scheduleAdd(item: ItemStack) {
        queue.add(item)
        if (!scheduled.compareAndSet(false, true)) return
        McClient.self.executeIfPossible {
            while (true) {
                val item = queue.poll() ?: break
                allItems.add(item)
            }
            scheduled.set(false)
        }
    }

    fun setHighlight(
        filter: ItemFilter?,
        updateChests: Boolean = true,
        scheduleClear: Boolean = true,
    ) = McClient.runNextTick {
        allItems.clearAnd { it.replaceVisually(null) }
        currentSearch = filter
        chests.clear()
        if (filter == null) return@runNextTick
        if (scheduleClear) cancelOrScheduleClear()
        if (updateChests) recalculateChests()
        recalculate(filter)
    }

    fun recalculateChests() = McClient.self.executeIfPossible {
        chests.clear()
        val filter = currentSearch ?: return@executeIfPossible
        IslandChestStorage.getItems().filter { filter.test(it.itemStack) }
            .flatMapTo(mutableSetOf(), ChestItem::posList)
            .let(chests::addAll)
    }

    fun addChests(chests: Collection<BlockPos>) = McClient.self.executeIfPossible {
        this.chests.addAll(chests)
    }

    fun addChest(chest: BlockPos) = McClient.self.executeIfPossible {
        this.chests.add(chest)
    }

    fun cancelOrScheduleClear() {
        future?.cancel()
        future = CoroutineScope(Dispatchers.Default).launch {
            delay(Config.highlightTime)
            resetSearch()
        }.apply(Job::start)
    }

    fun resetSearch() = McClient.self.executeIfPossible {
        allItems.clearAnd { it.replaceVisually(null) }
        currentSearch = null
        chests.clear()
        future?.cancel()
        future = null
    }

    private fun ItemStack.highlight() {
        this.replaceVisually {
            copyFrom(this@highlight)
            this@highlight.get(DataComponents.TOOLTIP_DISPLAY)?.let { set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay(false, it.hiddenComponents())) }
            when (Config.itemSearchHighlightMode) {
                GLASS_PANE -> {
                    if (this@highlight in ItemTag.GLASS_PANES) {
                        item = Config.itemSearchItemHighlight.paneItem
                    } else {
                        backgroundItem = Config.itemSearchItemHighlight.paneStack
                    }
                }

                FILL -> {
                    backgroundColor = Config.itemSearchItemHighlight.color
                }
            }
        }
        scheduleAdd(this)
    }

    @Subscription
    @OnlyOnSkyBlock
    @OptIn(ItemSearchComponent::class)
    private fun onItem(event: ItemStackCreateEvent) {
        val filter = currentSearch ?: return
        if (filter.test(event.itemStack)) {
            event.itemStack.highlight()
        }
    }

    /** Low priority, so that [sharedstorage.storage.ChestTracker.onClose] gets called first */
    @OnlyOnSkyBlock
    @Subscription(ContainerCloseEvent::class, priority = Subscription.LOW)
    private fun onContainerClose() {
        if (!hasHighlightInCurrentInventory) return
        hasHighlightInCurrentInventory = false
        if (SkyBlockIsland.PRIVATE_ISLAND.inIsland() && !LocationAPI.isGuest) recalculateChests()
    }

    @Subscription
    @OnlyNonGuest
    @MustBeContainer
    @OnlyIn(PRIVATE_ISLAND)
    private fun onInventoryChange(event: InventoryChangeEvent) {
        val filter = currentSearch ?: return
        if (filter.test(event.item)) {
            hasHighlightInCurrentInventory = true
            event.item.highlight()
        }
    }

    @Subscription
    @OnlyOnSkyBlock
    @MustBeContainer
    @InventoryTitle("Sack of Sacks")
    private fun onSackScreen(event: InventoryChangeEvent) {
        val filter = currentSearch ?: return
        if (event.isInBottomRow) return
        if (event.isSkyBlockFiller) return

        val id = event.item.getSkyBlockId()?.replace(sackSize, "") ?: return
        val sack = SacksRepoData.data.find { it.sack.replace(sackSize, "") == id } ?: return

        if (sack.items.any { filter.test(SkyBlockId.item(it).toItem()) }) {
            event.item.highlight()
        }
    }

    // TODO: add support for Sack/Storage highlighting when recalculating
    fun recalculate(filter: ItemFilter) {
        McPlayer.inventory.forEach {
            if (filter.test(it)) it.highlight()
        }
        val menu = McScreen.asMenu ?: return
        val slots = menu.menu.slots
        for (slot in slots) {
            val item = slot.item
            if (filter.test(item)) {
                item.highlight()
                continue
            }
        }
    }

    @Subscription
    @OnlyOnSkyBlock
    @MustBeContainer
    @InventoryTitle("Storage")
    private fun onStorage(event: InventoryChangeEvent) {
        val filter = currentSearch ?: return
        if (event.isInBottomRow) return
        val item = event.item

        val cleanName = item.cleanName
        val items: List<PlayerStorageInstance> = if (cleanName.matches(enderchest)) {
            StorageAPI.enderchests
        } else if (cleanName.matches(backpack)) {
            StorageAPI.backpacks
        } else {
            return
        }
        val id: Int = cleanName.filter { it.isDigit() }.toInt()

        items.find { storage -> storage.index == (id - 1) }?.let { handleStorage(it, item, filter) }
    }

    fun handleStorage(items: PlayerStorageInstance, item: ItemStack, filter: ItemFilter) {
        if (items.items.any { filter.test(it) }) {
            item.highlight()
        }
    }

    @Subscription
    @OnlyNonGuest
    @OnlyIn(PRIVATE_ISLAND)
    private fun RenderWorldEvent.CollectSubmits.renderWorld() {
        atCamera {
            chests.forEach { block ->
                poseStack.translated(block.x.toDouble(), block.y.toDouble(), block.z.toDouble()) {
                    submitNodeCollector.submitShapeOutline(
                        poseStack,
                        Shapes.block(),
                        RenderTypes.BLOCK_FILL_TRIANGLE_THROUGH_WALLS,
                        ARGB.color(125, Color.RAINBOW.value),
                        1f,
                        true,
                    )
                }
            }
        }
    }
}
