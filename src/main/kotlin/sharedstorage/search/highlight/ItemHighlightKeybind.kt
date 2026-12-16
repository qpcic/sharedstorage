package sharedstorage.search.highlight

import me.owdding.lib.events.ItemListEvent
import sharedstorage.config.SearchKeybind
import sharedstorage.search.filter.ReferenceItemFilter
import net.minecraft.world.item.ItemStack
import tech.thatgravyboat.skyblockapi.api.events.base.Subscription
import tech.thatgravyboat.skyblockapi.api.events.base.predicates.OnlyOnSkyBlock
import tech.thatgravyboat.skyblockapi.api.events.screen.ScreenKeyReleasedEvent
import tech.thatgravyboat.skyblockapi.helpers.McScreen
import tech.thatgravyboat.skyblockapi.utils.extentions.getHoveredSlot

object ItemHighlightKeybind {

    private val keybind = SearchKeybind("item_highlight")

    @Subscription
    @OnlyOnSkyBlock
    private fun onItemListKeybind(event: ScreenKeyReleasedEvent.Pre) {
        if (!keybind.matches(event)) return
        highlight(McScreen.asMenu?.getHoveredSlot()?.item)
    }

    @Subscription
    @OnlyOnSkyBlock
    private fun onItemListKeybind(event: ItemListEvent.HoveredItemKeyPress) {
        if (!keybind.key.matches(event.event)) return
        highlight(event.stack)
    }

    private fun highlight(stack: ItemStack?) {
        val filter = ReferenceItemFilter(stack?.takeUnless { it.isEmpty } ?: return)
        ItemHighlighter.setHighlight(filter)
    }

}
