package sharedstorage.coop

import sharedstorage.SharedStorage
import sharedstorage.utils.ItemStackBlueprint
import com.mojang.serialization.Codec
import com.mojang.serialization.DynamicOps
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.core.BlockPos
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.NbtAccounter
import net.minecraft.nbt.NbtIo
import net.minecraft.nbt.NbtOps
import net.minecraft.nbt.Tag
import net.minecraft.resources.RegistryOps
import tech.thatgravyboat.skyblockapi.api.remote.api.SkyBlockId
import tech.thatgravyboat.skyblockapi.helpers.McLevel
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.Optional

data class StoredItem(val item: ItemStackBlueprint, val slot: Int) {
    companion object {
        val CODEC: Codec<StoredItem> = RecordCodecBuilder.create {
            it.group(
                ItemStackBlueprint.CODEC.fieldOf("item").forGetter(StoredItem::item),
                Codec.INT.optionalFieldOf("slot", 0).forGetter(StoredItem::slot),
            ).apply(it, ::StoredItem)
        }
    }
}

/** Sacks hold more than a stack and are updated item by item, so they only store the id, amount and time. */
data class StoredSackItem(val id: SkyBlockId, val amount: Int, val time: Long) {
    companion object {
        val CODEC: Codec<StoredSackItem> = RecordCodecBuilder.create {
            it.group(
                SkyBlockId.UNKNOWN_CODEC.fieldOf("id").forGetter { item -> item.id },
                Codec.INT.fieldOf("amount").forGetter(StoredSackItem::amount),
                Codec.LONG.fieldOf("time").forGetter(StoredSackItem::time),
            ).apply(it) { id, amount, time -> StoredSackItem(id, amount, time) }
        }
    }
}

/** The contents of one storage in the form that is sent to the other members. */
data class ContainerContents(
    val items: List<StoredItem> = emptyList(),
    val sackItems: List<StoredSackItem> = emptyList(),
    /** The other half, if this is one half of a double chest. */
    val otherHalf: BlockPos? = null,
) {

    fun encode(ops: DynamicOps<Tag>): String? {
        val tag = CODEC.encodeStart(ops, this).resultOrPartial { SharedStorage.warn("Couldn't encode part of a storage: $it") }.orElse(null)
        val bytes = ByteArrayOutputStream()
        NbtIo.writeCompressed(tag as? CompoundTag ?: return null, bytes)
        return Base64.getEncoder().encodeToString(bytes.toByteArray())
    }

    companion object {
        /** The data comes from other players, so limit how far it may unpack. */
        private const val MAX_UNPACKED_BYTES = 32L * 1024 * 1024

        val CODEC: Codec<ContainerContents> = RecordCodecBuilder.create {
            it.group(
                StoredItem.CODEC.listOf().optionalFieldOf("items", emptyList()).forGetter(ContainerContents::items),
                StoredSackItem.CODEC.listOf().optionalFieldOf("sack_items", emptyList()).forGetter(ContainerContents::sackItems),
                BlockPos.CODEC.optionalFieldOf("other_half").forGetter { contents -> Optional.ofNullable(contents.otherHalf) },
            ).apply(it) { items, sackItems, otherHalf -> ContainerContents(items, sackItems, otherHalf.orElse(null)) }
        }

        fun createOps(): DynamicOps<Tag> = RegistryOps.create(NbtOps.INSTANCE, McLevel.registry)

        fun decode(data: String): ContainerContents? = runCatching {
            val bytes = ByteArrayInputStream(Base64.getDecoder().decode(data))
            val tag = NbtIo.readCompressed(bytes, NbtAccounter.create(MAX_UNPACKED_BYTES))
            CODEC.parse(createOps(), tag).resultOrPartial { SharedStorage.warn("Couldn't read part of a shared storage: $it") }.orElse(null)
        }.onFailure { SharedStorage.warn("Couldn't read a shared storage: $it") }.getOrNull()
    }
}
