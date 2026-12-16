package sharedstorage.coop

import sharedstorage.sources.AccessoryBagItemSource
import sharedstorage.sources.ArmorWardrobeItemSource
import sharedstorage.sources.EquipmentWardrobeItemSource
import sharedstorage.sources.FarmingToolkitSource
import sharedstorage.sources.ForgeItemSource
import sharedstorage.sources.HuntaxeItemSource
import sharedstorage.sources.HuntingToolkitItemSource
import sharedstorage.sources.InventoryItemSource
import sharedstorage.sources.MuseumItemSource
import sharedstorage.sources.PetItemSource
import sharedstorage.sources.RiftItemSource
import sharedstorage.sources.SackOfSacksItemSource
import sharedstorage.sources.StorageItemSource
import sharedstorage.sources.VaultItemSource
import sharedstorage.storage.IslandChestStorage
import sharedstorage.storage.UpdateKeys
import sharedstorage.storage.UpdateLog
import sharedstorage.utils.ItemStackBlueprint
import sharedstorage.utils.asBlueprint
import net.minecraft.world.item.ItemStack
import tech.thatgravyboat.skyblockapi.api.profile.items.sacks.SacksAPI

/** [contents] is null for a chest that no longer exists. */
class LocalContainer(val key: String, val time: Long, val contents: ContainerContents?)

/** Collects everything this player's game knows. Must run on the main thread. */
object LocalContainers {

    // Sacks and island chests are handled separately.
    // Items inside other items (such as drill parts) are found again by the receiver.
    private val personalSources = listOf(
        StorageItemSource,
        InventoryItemSource,
        ArmorWardrobeItemSource,
        EquipmentWardrobeItemSource,
        AccessoryBagItemSource,
        ForgeItemSource,
        VaultItemSource,
        MuseumItemSource,
        RiftItemSource,
        SackOfSacksItemSource,
        HuntingToolkitItemSource,
        FarmingToolkitSource,
        PetItemSource,
    )

    fun collect(state: CoopState): List<LocalContainer> = personal(state) + listOfNotNull(sacks()) + chests(state)

    private fun personal(state: CoopState): List<LocalContainer> {
        val items = personalSources.flatMap { it.getAll() }
        val containers = (items + HuntaxeItemSource.postProcess(items).take(1))
            .filter { it.updateKey != null }
            .groupBy({ it.updateKey!! }, { it.itemStack })
            .map { (key, stacks) -> container(key, stacks) }

        // Some storages disappear from the lists when they are emptied. Only believe that
        // if the storage was looked at since the last upload, because its data may also just not be loaded.
        val present = containers.mapTo(mutableSetOf()) { it.key }
        val emptied = state.uploaded.filter { (key, mark) ->
            key !in present && key != UpdateKeys.SACKS && !UpdateKeys.isChest(key) && (UpdateLog[key]?.time ?: 0) > mark.time
        }.map { (key) -> container(key, emptyList()) }
        return containers + emptied
    }

    private fun container(key: String, stacks: List<ItemStack>) = LocalContainer(
        key,
        UpdateLog[key]?.time ?: 0,
        ContainerContents(stacks.mapIndexedNotNull { slot, stack -> storedItem(stack.asBlueprint(), slot) }),
    )

    private fun sacks(): LocalContainer? {
        val items = SacksAPI.items.map { (id, amount) -> StoredSackItem(id, amount, UpdateLog[UpdateKeys.sackItem(id)]?.time ?: 0) }
        if (items.isEmpty()) return null
        return LocalContainer(UpdateKeys.SACKS, items.maxOf { it.time }, ContainerContents(sackItems = items.filter { it.amount > 0 }))
    }

    private fun chests(state: CoopState): List<LocalContainer> {
        val stamps = UpdateLog.chests()
        val items = IslandChestStorage.getItems().groupBy { UpdateKeys.chest(it.pos) }
        val existing = (stamps.keys + items.keys).map { key ->
            val chest = items[key].orEmpty()
            LocalContainer(
                key,
                stamps[key]?.time ?: 0,
                ContainerContents(
                    items = chest.mapNotNull { storedItem(it.itemStackBlueprint, it.slot) },
                    otherHalf = chest.firstNotNullOfOrNull { it.pos2 },
                ),
            )
        }
        val removed = state.removedChests.filterKeys { it !in stamps }.map { (key, time) -> LocalContainer(key, time, null) }
        return existing + removed
    }

    private fun storedItem(item: ItemStackBlueprint, slot: Int) = if (item.isEmpty) null else StoredItem(item, slot)
}
