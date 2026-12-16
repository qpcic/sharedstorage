package sharedstorage.sources

import sharedstorage.search.screen.ItemSearchScreen
import sharedstorage.search.screen.SearchCategory
import sharedstorage.sources.system.SimpleTrackedItem
import net.minecraft.world.item.ItemStack
import tech.thatgravyboat.skyblockapi.api.remote.api.SkyBlockId

interface ItemSource {

    fun getAll(): List<SimpleTrackedItem>
    fun postProcess(items: List<SimpleTrackedItem>): List<SimpleTrackedItem> = emptyList()
    val type: ItemSources

    fun createFromIdAndAmount(id: SkyBlockId?, amount: Int): ItemStack? = id?.toItem()?.copyWithCount(amount)

}

enum class ItemSources(val itemSource: ItemSource?, vararg val disabledIn: ItemSourceTag) {
    BUNDLE(null),
    CHEST(ChestItemSource),
    STORAGE(StorageItemSource),
    WARDROBE(ArmorWardrobeItemSource),
    SACKS(SacksItemSource),
    ACCESSORY_BAG(AccessoryBagItemSource),
    FORGE(ForgeItemSource),
    INVENTORY(InventoryItemSource),
    VAULT(VaultItemSource),
    MUSEUM(MuseumItemSource),
    RIFT(RiftItemSource, ItemSourceTag.ITEM_SEARCH),
    DRILL_UPGRADE(DrillUpgradeItemSource),
    ROD_UPGRADE(RodUpgradesItemSource),
    HUNT_AXE(HuntaxeItemSource),
    TOOLKIT(HuntingToolkitItemSource),
    SACK_OF_SACKS(SackOfSacksItemSource),
    HUNTING_BOX(HuntingBoxItemSource, ItemSourceTag.ITEM_SEARCH),
    FARMING_TOOLKIT(FarmingToolkitSource),
    EQUIPMENT_WARDROBE(EquipmentWardrobeItemSource),
    PETS(PetItemSource),
    CRYSTAL(CrystalItemSource, ItemSourceTag.ITEM_SEARCH),
    ;
    // todo POTION_BAG(TODO()),

    init {
        if (itemSource == null && ordinal != 0) {
            error("Only BUNDLE might not have a source!")
        }
    }

    companion object {
        fun getAllItems(): Iterable<SimpleTrackedItem> {
            val entries = entries.filter { ItemSearchScreen.category.source.isEmpty() || it.itemSource in ItemSearchScreen.category.source }

            val member = ItemSearchScreen.member
            val own = if (member == null) entries.mapNotNull { it.itemSource?.getAll() }.flatten() else emptyList()
            val remote = if (member != null || ItemSearchScreen.category == SearchCategory.ALL) RemoteItems.getAll(member) else emptyList()
            val list = (own + remote).filterNot { (itemStack, _) -> itemStack.isEmpty }

            return buildList {
                addAll(list)
                addAll(entries.mapNotNull { it.itemSource?.postProcess(list) }.flatten())
            }
        }

        fun getMatching(vararg disabledTags: ItemSourceTag) = entries.filterNot { itemSource -> itemSource.disabledIn.any { disabledTags.contains(it) } }
        val craftHelperSources = getMatching(ItemSourceTag.CRAFT_HELPER)
        val itemSearchSources = getMatching(ItemSourceTag.ITEM_SEARCH)
    }
}

enum class ItemSourceTag {
    ITEM_SEARCH,
    CRAFT_HELPER,
}
