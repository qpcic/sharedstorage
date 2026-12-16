package sharedstorage.sources.system

import sharedstorage.storage.UpdateStamp
import net.minecraft.world.item.ItemStack

interface TrackedItem {

    val itemStack: ItemStack
    val context: ItemContext
    val price: Long

    /** One entry for each storage this item is in; null where no update was recorded yet. */
    val updates: List<UpdateStamp?>
    fun add(other: TrackedItem): TrackedItem

    operator fun component1() = itemStack
    operator fun component2() = context
    operator fun component3() = price

}
