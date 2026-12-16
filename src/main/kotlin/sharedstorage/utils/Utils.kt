package sharedstorage.utils

import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.Text.send
import tech.thatgravyboat.skyblockapi.utils.text.TextColor

operator fun String.not(): MutableComponent = Component.literal(this)

operator fun BlockPos.plus(vec: BlockPos): BlockPos = this.offset(vec.x, vec.y, vec.z)

inline fun <K, V, R> Map<out K, V>.mapNotNull(nullConsumer: (Map.Entry<K, V>) -> Unit, transform: (Map.Entry<K, V>) -> R?): List<R> =
    this.mapNotNull { entry -> transform(entry).also { if (it == null) nullConsumer(entry) } }

fun List<Slot>.containerItems() = this.filterNot { it.container is Inventory }.map { it.item }

@Suppress("UNCHECKED_CAST", "NOTHING_TO_INLINE")
inline fun <T> Any?.unsafeCast(): T = this as T

inline fun <reified E : Enum<E>> E.nextCycling(offset: Int = 1): E = enumValues<E>().let { it[(ordinal + offset) % it.size] }

fun ItemStack.asBlueprint() = ItemStackBlueprint(this.typeHolder(), this.count, this.componentsPatch)

private val prefix = Text.of("[SharedStorage] ", TextColor.GRAY)

fun Component.sendWithPrefix() = Text.join(prefix, this).send()
