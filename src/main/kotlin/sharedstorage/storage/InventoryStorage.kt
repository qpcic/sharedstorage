package sharedstorage.storage

import sharedstorage.SharedStorage
import sharedstorage.storage.DimensionInventory
import sharedstorage.storage.InventoryType
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.item.ItemStack
import tech.thatgravyboat.skyblockapi.api.events.base.Subscription
import tech.thatgravyboat.skyblockapi.api.events.base.predicates.OnlyOnSkyBlock
import tech.thatgravyboat.skyblockapi.api.events.screen.PlayerInventoryChangeEvent
import tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland
import tech.thatgravyboat.skyblockapi.helpers.McPlayer

object InventoryStorage {
    private val storage = SharedStorage.profileStorage(
        fileName = "inventory",
        defaultData = { mutableMapOf<InventoryType, DimensionInventory>() },
        codec = InventoryType.CODEC,
    )

    val data get() = storage.get()

    @Subscription(PlayerInventoryChangeEvent::class)
    @OnlyOnSkyBlock
    private fun onInventoryChange() {
        val inventoryType = InventoryType.NORMAL.takeUnless { SkyBlockIsland.THE_RIFT.inIsland() } ?: InventoryType.RIFT

        setInventory(inventoryType, McPlayer.inventory)
        setArmour(inventoryType, EquipmentSlot.HEAD, McPlayer.helmet)
        setArmour(inventoryType, EquipmentSlot.CHEST, McPlayer.chestplate)
        setArmour(inventoryType, EquipmentSlot.LEGS, McPlayer.leggings)
        setArmour(inventoryType, EquipmentSlot.FEET, McPlayer.boots)
    }

    fun setInventory(type: InventoryType, list: List<ItemStack>) {
        data?.getOrPut(type, ::DimensionInventory)?.updateInventory(list)
        save()
    }

    fun setArmour(type: InventoryType, equipmentSlot: EquipmentSlot, item: ItemStack) {
        data?.getOrPut(type, ::DimensionInventory)?.updateArmour(equipmentSlot, item)
        save()
    }

    fun save() {
        storage.save()
    }
}
