package sharedstorage.storage

import sharedstorage.utils.ItemStackBlueprint
import sharedstorage.utils.asBlueprint
import sharedstorage.utils.levelBound
import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.util.StringRepresentable
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.item.ItemStack

class DimensionInventory(
    inventory: List<ItemStackBlueprint> = emptyList(),
    armour: Map<EquipmentSlot, ItemStackBlueprint> = emptyMap(),
) {
    private var inventoryTemplate = inventory
    private val armourTemplate = LinkedHashMap(armour)

    private val inventoryDelegate = levelBound { inventoryTemplate.map { it.create() } }
    val inventory: List<ItemStack> by inventoryDelegate

    private val armourDelegate = levelBound { armourTemplate.mapValues { (_, value) -> value.create() } }
    val armour: Map<EquipmentSlot, ItemStack> by armourDelegate

    fun updateInventory(list: List<ItemStack>) {
        inventoryTemplate = list.map { it.asBlueprint() }
        inventoryDelegate.invalidate()
    }

    fun updateArmour(slot: EquipmentSlot, item: ItemStack) {
        armourTemplate[slot] = item.asBlueprint()
        armourDelegate.invalidate()
    }

    companion object {
        val CODEC: Codec<DimensionInventory> = RecordCodecBuilder.create {
            it.group(
                ItemStackBlueprint.CODEC.listOf().optionalFieldOf("inventory", emptyList()).forGetter { data -> data.inventoryTemplate },
                Codec.unboundedMap(EquipmentSlot.CODEC, ItemStackBlueprint.CODEC)
                    .optionalFieldOf("armour", emptyMap()).forGetter { data -> data.armourTemplate },
            ).apply(it, ::DimensionInventory)
        }
    }
}

typealias InventoryData = MutableMap<InventoryType, DimensionInventory>

enum class InventoryType : StringRepresentable {
    NORMAL,
    RIFT,
    ;

    override fun getSerializedName() = name

    companion object {
        val CODEC: Codec<InventoryData> = Codec.unboundedMap(
            StringRepresentable.fromEnum(InventoryType::values),
            DimensionInventory.CODEC,
        ).xmap({ it.toMutableMap() }, { it })
    }
}
