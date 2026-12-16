package sharedstorage.storage

import sharedstorage.SharedStorage
import com.mojang.serialization.Codec
import sharedstorage.utils.containerItems
import sharedstorage.utils.asBlueprint
import sharedstorage.utils.ItemStackBlueprint
import sharedstorage.utils.levelBound
import sharedstorage.utils.withSetter
import tech.thatgravyboat.skyblockapi.api.events.base.Subscription
import tech.thatgravyboat.skyblockapi.api.events.base.predicates.OnlyOnSkyBlock
import tech.thatgravyboat.skyblockapi.api.events.screen.InventoryChangeEvent
import tech.thatgravyboat.skyblockapi.utils.extentions.getSkyBlockId

object FarmingItemStorage {
    private val storage = SharedStorage.profileStorage(
        fileName = "farming_items",
        defaultData = { FarmingItems() },
        codec = FarmingItems.CODEC,
    )

    val data get() = storage.get()

    @Subscription
    @OnlyOnSkyBlock
    private fun InventoryChangeEvent.onInventoryChange() {
        val items = inventory.containerItems()
        when {
            title.contains("Farming Toolkit") -> {
                val toolkitItems =
                    items.filter { it.getSkyBlockId() != null && it.getSkyBlockId() != "FARMING_TOOLKIT" }
                storage.get()?.toolkitItems = toolkitItems
                storage.save()
            }
        }
    }
}

data class FarmingItems(
    var toolkitItemsTemplate: List<ItemStackBlueprint> = listOf(),
) {
    var toolkitItems by levelBound { toolkitItemsTemplate.map { it.create() } }.withSetter {
        toolkitItemsTemplate = it.map { it.asBlueprint() }
    }

    companion object {
        val CODEC: Codec<FarmingItems> = ItemStackBlueprint.CODEC.listOf().optionalFieldOf("toolkit_items", emptyList())
            .xmap(::FarmingItems, FarmingItems::toolkitItemsTemplate).codec()
    }
}
