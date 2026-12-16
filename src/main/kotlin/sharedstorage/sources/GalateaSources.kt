package sharedstorage.sources

import sharedstorage.storage.UpdateKeys
import sharedstorage.storage.GalateaItemStorage
import sharedstorage.sources.system.ItemContext
import sharedstorage.sources.system.ParentItemContext
import sharedstorage.sources.system.SimpleTrackedItem
import net.minecraft.network.chat.Component
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.utils.extentions.getSkyBlockId
import tech.thatgravyboat.skyblockapi.utils.text.TextBuilder.append
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.color

private val HUNTAXES = setOf("VENATOR_GENESIS", "SILVA_DOMINUS", "CURSUS_FERAE", "APEX_PRAEDATOR", "NEX_TITANUM")

object HuntaxeItemSource : ItemSource {
    override val type = ItemSources.HUNT_AXE

    override fun getAll(): List<SimpleTrackedItem> = emptyList()

    override fun postProcess(items: List<SimpleTrackedItem>): List<SimpleTrackedItem> {
        return items.filter { (itemStack, context) -> context.remote == null && itemStack.getSkyBlockId() in HUNTAXES }.mapNotNull { item ->
            GalateaItemStorage.data?.huntaxeItem?.let {
                SimpleTrackedItem(it, HuntaxeItemContext(item))
            }
        }
    }
}

data class HuntaxeItemContext(override val parent: SimpleTrackedItem) : ParentItemContext(parent) {
    override val updateKey get() = UpdateKeys.HUNTAXE
    override val source: ItemSources = ItemSources.HUNT_AXE

    override fun collectLines(): List<Component> = build {
        add("Contained in ") {
            append(parent.itemStack.hoverName)
            append("!")
            color = TextColor.GRAY
        }
        lines().addAll(parent.context.collectLines())
    }

    override fun open() {
        parent.context.open()
    }
}


object HuntingToolkitItemSource : ItemSource, ItemContext {
    override val updateKey get() = UpdateKeys.HUNTING_TOOLKIT
    override val type = ItemSources.TOOLKIT
    override val source get() = ItemSources.TOOLKIT

    override fun getAll(): List<SimpleTrackedItem> = GalateaItemStorage.data?.toolkitItems?.map {
        SimpleTrackedItem(it, this)
    } ?: emptyList()

    override fun collectLines(): List<Component> = build {
        add("Contained in ") {
            append("Hunting Toolkit", TextColor.GREEN)
            append("!")
            color = TextColor.GRAY
        }
    }

    override fun open() = requiresOverworld(true) {
        McClient.sendCommand("huntingtoolkit")
    }
}



