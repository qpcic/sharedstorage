package sharedstorage.search.filter

import sharedstorage.sources.system.TrackedItem
import net.minecraft.world.item.ItemStack
import java.util.function.Predicate

interface ItemFilter : Predicate<ItemStack> {

    fun test(item: TrackedItem): Boolean = this.test(item.itemStack)

}
