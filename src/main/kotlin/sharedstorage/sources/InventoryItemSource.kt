package sharedstorage.sources

import sharedstorage.storage.UpdateKeys
import sharedstorage.storage.InventoryStorage
import sharedstorage.storage.InventoryType
import sharedstorage.sources.system.ItemContext
import sharedstorage.sources.system.SimpleTrackedItem
import net.minecraft.world.item.ItemStack
import tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland
import tech.thatgravyboat.skyblockapi.api.profile.items.equipment.EquipmentAPI
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.helpers.McPlayer
import tech.thatgravyboat.skyblockapi.utils.extentions.getArmor
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.color

object InventoryItemSource : ItemSource {
    override fun getAll() = buildList {
        fun addEquipment(stack: ItemStack) {
            add(SimpleTrackedItem(stack, EquipmentItemContext))
        }

        EquipmentAPI.normalEquipment.values.forEach(::addEquipment)

        if (SkyBlockIsland.THE_RIFT.inIsland()) {
            val overworldData = InventoryStorage.data?.get(InventoryType.NORMAL)
            overworldData?.inventory?.filterIndexed { index, _ -> index != 8 }
                ?.map { SimpleTrackedItem(it, InventoryItemContext) }?.let { addAll(it) }
            overworldData?.armour?.values?.map { SimpleTrackedItem(it, EquipmentItemContext, UpdateKeys.INVENTORY) }?.let { addAll(it) }
        } else {
            McPlayer.inventory.filterIndexed { index, _ -> index != 8 }
                .map { SimpleTrackedItem(it, InventoryItemContext) }
                .let { addAll(it) }
            McPlayer.self?.getArmor()?.forEach { add(SimpleTrackedItem(it, EquipmentItemContext, UpdateKeys.INVENTORY)) }
        }
    }

    override val type = ItemSources.INVENTORY
}

interface OnPlayerItemContext : ItemContext {
    override val source get() = ItemSources.INVENTORY
}

object EquipmentItemContext : OnPlayerItemContext {
    override val updateKey get() = UpdateKeys.EQUIPMENT
    override fun collectLines() = build {
        requiresOverworld {
            add("Equipped!") { color = TextColor.GRAY }
            add("Click to open equipment menu!") { color = TextColor.GRAY }
        }
        requiresRift {
            add("Equipped in overworld!") { color = TextColor.GRAY }
            add("Not currently in the overworld!") { color = TextColor.RED }
        }
    }

    override fun open() = requiresOverworld(true) { McClient.sendCommand("/stats") }
}

object InventoryItemContext : OnPlayerItemContext {
    override val updateKey get() = UpdateKeys.INVENTORY
    override fun collectLines() = build {
        requiresOverworld { add("In your inventory!") { color = TextColor.GRAY } }
        requiresRift { add("In your overworld inventory!") { color = TextColor.GRAY } }
    }
}
