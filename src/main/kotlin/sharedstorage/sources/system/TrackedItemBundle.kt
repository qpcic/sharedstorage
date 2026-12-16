package sharedstorage.sources.system

import sharedstorage.search.highlight.ItemHighlighter
import sharedstorage.sources.AbstractRiftStorageContext
import sharedstorage.sources.AbstractStorageItemContext
import sharedstorage.sources.BackpackStorageItemContext
import sharedstorage.sources.ChestItemContext
import sharedstorage.sources.EnderChestStorageItemContext
import sharedstorage.sources.EquipmentItemContext
import sharedstorage.sources.InventoryItemContext
import sharedstorage.sources.ItemSources
import sharedstorage.sources.OnPlayerItemContext
import sharedstorage.sources.PetItemContext
import sharedstorage.sources.RiftEnderchestPageContext
import sharedstorage.sources.RiftInventoryContext
import sharedstorage.sources.RiftItemContext
import sharedstorage.sources.RiftStorageContext
import sharedstorage.sources.StorageItemContext
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.CommonComponents
import net.minecraft.world.item.ItemStack
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.utils.extentions.toFormattedString
import tech.thatgravyboat.skyblockapi.utils.extentions.toTitleCase
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.color

class TrackedItemBundle(trackedItem: TrackedItem) : TrackedItem {
    override val itemStack: ItemStack = trackedItem.itemStack.copy()
    override var context: ItemContext = trackedItem.context
        private set
    override var price: Long = trackedItem.price
        private set

    val items: MutableList<TrackedItem> = mutableListOf(trackedItem)
    override val updates get() = items.flatMap { it.updates }

    override fun add(other: TrackedItem): TrackedItem {
        this.items.add(other)
        this.price += other.price
        this.itemStack.count += other.itemStack.count
        this.updateContext(other)
        return this
    }

    private fun updateContext(newItem: TrackedItem) {
        val context = context
        val other = (newItem.context as? ParentItemContext)?.parent ?: newItem.context
        when (context) {
            is BundledItemContext -> context.add(newItem)
            is EnderChestStorageItemContext if other is EnderChestStorageItemContext -> {
                if (context.index == other.index) return
                this.context = StorageItemContext
            }

            is BackpackStorageItemContext if other is BackpackStorageItemContext -> {
                if (context.index == other.index) return
                this.context = StorageItemContext
            }

            is AbstractStorageItemContext if other is AbstractStorageItemContext -> {
                this.context = StorageItemContext
            }

            is RiftInventoryContext if other is RiftInventoryContext -> {}
            is RiftEnderchestPageContext if other is RiftEnderchestPageContext -> {
                if (context.index == other.index) return
                this.context = RiftStorageContext
            }

            is AbstractRiftStorageContext if other is AbstractRiftStorageContext -> {}
            is RiftItemContext if other is RiftItemContext -> {}
            is InventoryItemContext if other is InventoryItemContext -> {}
            is EquipmentItemContext if other is EquipmentItemContext -> {}
            is PetItemContext if other is PetItemContext -> {}
            !is BundledItemContext -> {
                this.context = BundledItemContext().apply {
                    this@TrackedItemBundle.items.forEach(::add)
                }
            }

            else -> {
                context.add(newItem)
            }
        }
    }
}

class RemoteAmount(var count: Int = 0, val places: MutableSet<String> = mutableSetOf())

data class BundledItemContext(val map: MutableMap<ItemSources, Int> = mutableMapOf()) : ItemContext {
    val contexts = mutableListOf<ItemContext>()
    val chests = mutableSetOf<BlockPos>()

    /** The places where other co-op members have this item, by their name. */
    val others = mutableMapOf<String, RemoteAmount>()
    lateinit var item: ItemStack

    override fun collectLines() = build {
        map.entries.sortedByDescending { it.key.ordinal }.forEach { (key, value) ->
            val name = key.name.toTitleCase()
            add(if (others.isEmpty() || key == ItemSources.CHEST) name else "Your $name") {
                append(":")
                append(CommonComponents.SPACE)
                append(value.toFormattedString())
                this.color = TextColor.GRAY
            }
        }

        others.forEach { (owner, amount) ->
            add("$owner: ${amount.count.toFormattedString()} (${amount.places.joinToString()})", TextColor.GRAY)
        }

        if (map.isEmpty()) {
            add("Only they can open this.", TextColor.DARK_GRAY)
        } else if (map.contains(ItemSources.RIFT)) {
            requiresOverworld { add("Not currently in the rift!") { color = TextColor.RED } }
        } else {
            riftWarning()
        }
    }

    private inline fun <reified T> any() = contexts.filterIsInstance<T>().isNotEmpty()

    fun add(newItem: TrackedItem) {
        assert(newItem.context.source != ItemSources.BUNDLE)
        if (!this::item.isInitialized) {
            this.item = newItem.itemStack
        }
        newItem.context.remote?.let {
            val amount = others.getOrPut(it.owner, ::RemoteAmount)
            amount.count += newItem.itemStack.count
            amount.places += it.place
            return
        }
        map.merge(newItem.context.source, newItem.itemStack.count, Int::plus)
        when (val newContext = newItem.context) {
            is ChestItemContext -> chests.add(newContext.chestPos)
            is EquipmentItemContext if !any<EquipmentItemContext>() -> contexts.add(EquipmentItemContext)
            is InventoryItemContext if !any<InventoryItemContext>() -> contexts.add(InventoryItemContext)
            is AbstractStorageItemContext if any<StorageItemContext>() -> {} // skip
            is AbstractStorageItemContext -> {
                val other = contexts.filterIsInstance<AbstractStorageItemContext>().firstOrNull() // there should only ever be one entry per type
                val mergedContext: ItemContext = when {
                    other == null -> newContext

                    newContext is BackpackStorageItemContext && other is BackpackStorageItemContext ->
                        if (newContext.index == other.index) other else StorageItemContext

                    newContext is EnderChestStorageItemContext && other is EnderChestStorageItemContext ->
                        if (newContext.index == other.index) other else StorageItemContext

                    else -> StorageItemContext
                }
                other?.let(contexts::remove)
                contexts.add(mergedContext)
            }
        }
    }

    override val source = ItemSources.BUNDLE

    override fun open() = McClient.runNextTick {
        val context = map.entries.sortedByDescending { (_, value) -> value }
            .firstNotNullOfOrNull { (key, _) -> contexts.filterNot { it is OnPlayerItemContext }.firstOrNull { it.source == key } }

        context?.open()

        ItemHighlighter.addChests(chests)
    }
}
