package sharedstorage.sources

import sharedstorage.storage.UpdateKeys
import sharedstorage.storage.FarmingItemStorage
import sharedstorage.sources.system.ItemContext
import sharedstorage.sources.system.SimpleTrackedItem
import net.minecraft.network.chat.Component
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.utils.text.TextBuilder.append
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.color


object FarmingToolkitSource : ItemSource, ItemContext {
    override val updateKey get() = UpdateKeys.FARMING_TOOLKIT
    override val type get() = ItemSources.FARMING_TOOLKIT
    override val source get() = ItemSources.FARMING_TOOLKIT

    override fun getAll(): List<SimpleTrackedItem> = FarmingItemStorage.data?.toolkitItems?.map {
        SimpleTrackedItem(it, FarmingToolkitSource)
    } ?: emptyList()


    override fun collectLines(): List<Component> = build {
        add("Contained in ") {
            append("Farming Toolkit", TextColor.GREEN)
            append("!")
            color = TextColor.GRAY
        }
    }

    override fun open() = requiresOverworld(true) {
        McClient.sendCommand("farmingtoolkit")
    }
}

