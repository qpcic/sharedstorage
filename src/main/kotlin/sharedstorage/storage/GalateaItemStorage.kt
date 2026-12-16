package sharedstorage.storage

import sharedstorage.SharedStorage
import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import java.util.Optional
import sharedstorage.utils.containerItems
import sharedstorage.utils.asBlueprint
import sharedstorage.utils.ItemStackBlueprint
import sharedstorage.utils.levelBound
import sharedstorage.utils.withSetter
import tech.thatgravyboat.skyblockapi.api.events.base.Subscription
import tech.thatgravyboat.skyblockapi.api.events.base.predicates.OnlyOnSkyBlock
import tech.thatgravyboat.skyblockapi.api.events.screen.InventoryChangeEvent
import tech.thatgravyboat.skyblockapi.utils.extentions.getSkyBlockId

object GalateaItemStorage {
    private val storage = SharedStorage.profileStorage(
        fileName = "galatea_items",
        defaultData = { GalateaItems() },
        codec = GalateaItems.CODEC,
    )

    val data get() = storage.get()

    @Subscription
    @OnlyOnSkyBlock
    private fun InventoryChangeEvent.onInventoryChange() {
        val items = inventory.containerItems()
        when {
            title.contains("Huntaxe") -> {
                val huntaxeItem = items.firstOrNull { it.getSkyBlockId() != null }
                storage.get()?.huntaxeItem = huntaxeItem
                storage.save()
            }

            title.contains("Hunting Toolkit") -> {
                val toolkitItems =
                    items.filter { it.getSkyBlockId() != null && it.getSkyBlockId() != "HUNTING_TOOLKIT" }
                storage.get()?.toolkitItems = toolkitItems
                storage.save()
            }
        }
    }
}

data class GalateaItems(
    var huntaxeItemTemplate: ItemStackBlueprint? = null,
    var toolkitItemsTemplate: List<ItemStackBlueprint> = emptyList(),
) {
    var huntaxeItem by levelBound { huntaxeItemTemplate?.create() }.withSetter {
        huntaxeItemTemplate = it?.asBlueprint()
    }
    var toolkitItems by levelBound { toolkitItemsTemplate.map { it.create() } }.withSetter {
        toolkitItemsTemplate = it.map { it.asBlueprint() }
    }

    companion object {
        val CODEC: Codec<GalateaItems> = RecordCodecBuilder.create {
            it.group(
                ItemStackBlueprint.CODEC.optionalFieldOf("huntaxe_item").forGetter { data -> Optional.ofNullable(data.huntaxeItemTemplate) },
                ItemStackBlueprint.CODEC.listOf().optionalFieldOf("toolkit_items", emptyList()).forGetter(GalateaItems::toolkitItemsTemplate),
            ).apply(it) { huntaxe, toolkit -> GalateaItems(huntaxe.orElse(null), toolkit) }
        }
    }
}
