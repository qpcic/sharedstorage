package sharedstorage.sources.system

import sharedstorage.storage.UpdateLog
import sharedstorage.config.Config
import net.minecraft.world.item.ItemStack
import tech.thatgravyboat.skyblockapi.api.item.calculator.getItemValue
import tech.thatgravyboat.skyblockapi.api.remote.hypixel.itemdata.ItemData
import tech.thatgravyboat.skyblockapi.utils.extentions.getSkyBlockId

class SimpleTrackedItem(
    override val itemStack: ItemStack,
    override val context: ItemContext,
    val updateKey: String? = context.updateKey,
) : TrackedItem {
    override val price
        get() = when (Config.priceSource) {
            BAZAAR -> itemStack.getItemValue().price
            NPC -> (ItemData.getNpcSellPrice(itemStack.getSkyBlockId() ?: "") ?: 0).toLong()
        }

    override val updates get() = listOf(context.remote.let { if (it != null) it.stamp else UpdateLog[updateKey] })

    override fun add(other: TrackedItem) = TrackedItemBundle(this).apply { this.add(other) }
}
