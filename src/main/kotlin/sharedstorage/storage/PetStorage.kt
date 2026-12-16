package sharedstorage.storage

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.mojang.serialization.Codec
import net.minecraft.core.component.DataComponents
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.ItemLore
import sharedstorage.SharedStorage
import sharedstorage.utils.ItemStackBlueprint
import sharedstorage.utils.asBlueprint
import sharedstorage.utils.levelBound
import tech.thatgravyboat.skyblockapi.api.datatype.DataTypes
import tech.thatgravyboat.skyblockapi.api.datatype.getData
import tech.thatgravyboat.skyblockapi.api.events.base.Subscription
import tech.thatgravyboat.skyblockapi.api.events.base.predicates.MustBeContainer
import tech.thatgravyboat.skyblockapi.api.events.base.predicates.OnlyOnSkyBlock
import tech.thatgravyboat.skyblockapi.api.events.profile.ProfileChangeEvent
import tech.thatgravyboat.skyblockapi.api.events.screen.InventoryChangeEvent
import tech.thatgravyboat.skyblockapi.helpers.McPlayer
import tech.thatgravyboat.skyblockapi.utils.text.TextProperties.stripped

/** The pets in the SkyBlock Pets menu by their unique id, because sorting the menu moves them between pages. */
object PetStorage {
    private val storage = SharedStorage.profileStorage(
        fileName = "pets",
        defaultData = { Pets() },
        codec = Pets.CODEC,
    )

    val pets: List<ItemStack> get() = storage.get()?.items.orEmpty()

    /** The pets on each page that was seen since the menu was last sorted differently. */
    private val seenPages = mutableMapOf<Int, Set<String>>()
    private var pageCount = 0
    private var menuId = -1

    @Subscription(ProfileChangeEvent::class)
    private fun onProfileChange() = seenPages.clear()

    @Subscription
    @OnlyOnSkyBlock
    @MustBeContainer
    private fun onMenuChange(event: InventoryChangeEvent) {
        val (page, pages) = UpdateKeys.petPage(event.title) ?: return
        val data = storage.get() ?: return
        val slots = event.inventory.filterNot { it.container is Inventory }
        val visible = slots.map { it.item }
            .filter { it.getData(DataTypes.PET_DATA) != null }
            .associate { it.petId() to it.withoutClickHints().asBlueprint() }

        var pets = data.pets + visible
        // The menu fills up slot by slot, and the close button below the pets comes after them.
        if (slots.getOrNull(slots.size - 5)?.item?.isEmpty == false) {
            updateSeenPages(page, pages, visible.keys)
            // A pet may have moved to another page, so only forget missing pets once every page was seen.
            if (seenPages.size == pages) {
                val existing = seenPages.values.flatten().toSet()
                pets = pets.filterKeys { it in existing }
            }
        }
        if (pets == data.pets) return
        storage.set(Pets(pets))
        storage.save()
    }

    private fun updateSeenPages(page: Int, pages: Int, pets: Set<String>) {
        val currentMenu = McPlayer.menu?.containerId ?: return
        val isReopened = currentMenu != menuId && seenPages[page] != null
        if (pages != pageCount || (isReopened && seenPages[page] != pets)) seenPages.clear()
        pageCount = pages
        menuId = currentMenu
        seenPages[page] = pets
    }

    private fun ItemStack.petId(): String {
        val info = get(DataComponents.CUSTOM_DATA)?.copyTag()?.getString("petInfo")?.orElse(null)
            ?.let { runCatching { JsonParser.parseString(it) }.getOrNull() as? JsonObject }
        return listOf("uuid", "uniqueId").firstNotNullOfOrNull { key -> info?.get(key)?.takeIf { it.isJsonPrimitive }?.asString }
            ?: getData(DataTypes.UUID)?.toString()
            ?: getData(DataTypes.PET_DATA).toString()
    }

    /** Lines such as "Left-click to summon!" only make sense in the menu itself. */
    private fun ItemStack.withoutClickHints(): ItemStack {
        val lore = get(DataComponents.LORE) ?: return this
        val lines = lore.lines().filterNot { "click to " in it.stripped.lowercase() }.dropLastWhile { it.stripped.isBlank() }
        return copy().also { it.set(DataComponents.LORE, ItemLore(lines)) }
    }
}

class Pets(val pets: Map<String, ItemStackBlueprint> = emptyMap()) {

    val items: List<ItemStack> by levelBound { pets.values.map { it.create() } }

    companion object {
        val CODEC: Codec<Pets> = Codec.unboundedMap(Codec.STRING, ItemStackBlueprint.CODEC).xmap(::Pets, Pets::pets)
    }
}
