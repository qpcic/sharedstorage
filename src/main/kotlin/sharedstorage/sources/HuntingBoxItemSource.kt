package sharedstorage.sources

import sharedstorage.sources.system.ItemContext
import sharedstorage.sources.system.SimpleTrackedItem
import sharedstorage.utils.not
import net.minecraft.network.chat.Component
import tech.thatgravyboat.skyblockapi.api.profile.hunting.AttributeAPI

object HuntingBoxItemSource : ItemSource {
    override fun getAll(): List<SimpleTrackedItem> = buildList {
        AttributeAPI.attributeMap.forEach { (id, data) ->
            add(SimpleTrackedItem(id.toItem().copyWithCount(data.owned), HuntingBoxItemContext))
        }
    }

    override val type: ItemSources = ItemSources.HUNTING_BOX
}

object HuntingBoxItemContext : ItemContext {
    override fun collectLines(): List<Component> = listOf(!"In your hunting box!")

    override val source: ItemSources = ItemSources.HUNTING_BOX
}
