package sharedstorage.storage

import sharedstorage.SharedStorage
import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import sharedstorage.utils.asBlueprint
import sharedstorage.utils.ItemStackBlueprint
import sharedstorage.utils.levelBound
import net.minecraft.core.BlockPos
import net.minecraft.world.item.ItemStack
import java.util.Optional
import java.util.concurrent.CopyOnWriteArrayList

object IslandChestStorage {

    private val storage = SharedStorage.profileStorage(
        "chests",
        defaultData = { CopyOnWriteArrayList<ChestItem>() },
        codec = ChestItem.CODEC.listOf().xmap({ CopyOnWriteArrayList(it) }, { it }),
    )

    fun getItems(): List<ChestItem> {
        return storage.get() ?: mutableListOf()
    }

    fun hasBlock(position: BlockPos) = storage.get()?.any { (_, _, pos) -> pos == position } == true

    fun removeBlock(position: BlockPos) {
        val list = storage.get() ?: return
        list.removeAll { (_, _, pos) -> pos == position }
        val filter = list.filter { (_, _, _, pos2) -> pos2 == position }
        list.removeAll(filter.toSet())
        list.addAll(filter.map { (itemStack, slot, pos) -> ChestItem(itemStack, slot, pos, null) })
    }

    fun addItem(item: ItemStack, slot: Int, pos1: BlockPos, pos2: BlockPos?) {
        this.storage.get()?.add(ChestItem(item, slot, pos1, pos2))
    }

    /** Replaces the contents of several chests at once, without touching the other halves of double chests. */
    fun replace(contents: Map<BlockPos, List<ChestItem>>) {
        val list = storage.get() ?: return
        list.removeAll { it.pos in contents }
        list.addAll(contents.values.flatten())
        save()
    }

    fun clear() {
        this.storage.get()?.clear()
        save()
        UpdateLog.clearChests()
    }

    fun save() {
        this.storage.save()
    }
}

data class ChestItem(
    val itemStackBlueprint: ItemStackBlueprint,
    val slot: Int = 0,
    val pos: BlockPos,
    val pos2: BlockPos?,
) {
    constructor(template: ItemStack, slot: Int = 0, pos: BlockPos, pos2: BlockPos?) : this(template.asBlueprint(), slot, pos, pos2)

    operator fun component5() = itemStack

    val itemStack: ItemStack by levelBound { itemStackBlueprint.create() }
    val posList: List<BlockPos> get() = listOfNotNull(pos, pos2)

    companion object {
        val CODEC: Codec<ChestItem> = RecordCodecBuilder.create {
            it.group(
                ItemStackBlueprint.CODEC.fieldOf("item_stack").forGetter(ChestItem::itemStackBlueprint),
                Codec.INT.optionalFieldOf("slot", 0).forGetter(ChestItem::slot),
                BlockPos.CODEC.fieldOf("pos").forGetter(ChestItem::pos),
                BlockPos.CODEC.optionalFieldOf("pos2").forGetter { item -> Optional.ofNullable(item.pos2) },
            ).apply(it) { stack, slot, pos, pos2 -> ChestItem(stack, slot, pos, pos2.orElse(null)) }
        }
    }
}

