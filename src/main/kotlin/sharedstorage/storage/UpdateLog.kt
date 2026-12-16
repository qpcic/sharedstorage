package sharedstorage.storage

import sharedstorage.SharedStorage
import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import tech.thatgravyboat.skyblockapi.api.events.base.Subscription
import tech.thatgravyboat.skyblockapi.api.events.base.predicates.MustBeContainer
import tech.thatgravyboat.skyblockapi.api.events.base.predicates.OnlyOnSkyBlock
import tech.thatgravyboat.skyblockapi.api.events.chat.ChatReceivedEvent
import tech.thatgravyboat.skyblockapi.api.events.hypixel.SacksChangeEvent
import tech.thatgravyboat.skyblockapi.api.events.screen.InventoryChangeEvent
import tech.thatgravyboat.skyblockapi.api.events.screen.PlayerInventoryChangeEvent
import tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland
import tech.thatgravyboat.skyblockapi.api.remote.api.SkyBlockId
import tech.thatgravyboat.skyblockapi.api.remote.api.SkyBlockId.Companion.getSkyBlockId
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.utils.extentions.toTitleCase
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** When the mod last saw the contents of a storage, and which player's game saw them. */
data class UpdateStamp(val time: Long, val player: String) {

    override fun toString() = "${format(time)} by $player"

    companion object {
        private val FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", Locale.ENGLISH)

        fun format(time: Long): String = FORMAT.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()))

        val CODEC: Codec<UpdateStamp> = RecordCodecBuilder.create {
            it.group(
                Codec.LONG.fieldOf("time").forGetter(UpdateStamp::time),
                Codec.STRING.fieldOf("player").forGetter(UpdateStamp::player),
            ).apply(it, ::UpdateStamp)
        }

        /** Stacked items can come from several storages, so the oldest one is shown too when it differs. */
        fun describe(stamps: Collection<UpdateStamp?>): List<Component> {
            val known = stamps.filterNotNull()
            val newest = known.maxByOrNull { it.time } ?: return listOf(Text.of("Last updated: unknown", TextColor.DARK_GRAY))
            val oldest = known.minBy { it.time }
            return buildList {
                add(Text.of("Last updated on $newest", TextColor.DARK_GRAY))
                if (oldest.toString() != newest.toString()) add(Text.of("Oldest part updated on $oldest", TextColor.DARK_GRAY))
                if (known.size < stamps.size) add(Text.of("Some parts have no update time yet", TextColor.DARK_GRAY))
            }
        }
    }
}

/** The names under which [UpdateLog] files each storage. */
object UpdateKeys {
    const val INVENTORY = "inventory"
    const val RIFT_INVENTORY = "rift_inventory"
    const val EQUIPMENT = "equipment"
    const val RIFT_EQUIPMENT = "rift_equipment"
    const val ACCESSORY_BAG = "accessory_bag"
    const val FORGE = "forge"
    const val VAULT = "vault"
    const val SACK_OF_SACKS = "sack_of_sacks"
    const val HUNTAXE = "huntaxe"
    const val HUNTING_TOOLKIT = "hunting_toolkit"
    const val FARMING_TOOLKIT = "farming_toolkit"
    const val PETS = "pets"
    const val CHEST_PREFIX = "chest:"

    /** All sacks together, as they are shared with the co-op. */
    const val SACKS = "sacks"

    private const val WARDROBE_PAGE_SIZE = 9

    fun chest(pos: BlockPos) = "$CHEST_PREFIX${pos.x},${pos.y},${pos.z}"
    fun isChest(key: String) = key.startsWith(CHEST_PREFIX)
    fun chestPos(key: String): BlockPos? {
        if (!isChest(key)) return null
        val (x, y, z) = key.removePrefix(CHEST_PREFIX).split(',').map { it.toIntOrNull() ?: return null }.takeIf { it.size == 3 } ?: return null
        return BlockPos(x, y, z)
    }

    fun enderChest(page: Int) = "ender_chest:$page"
    fun backpack(slot: Int) = "backpack:$slot"
    fun riftStorage(page: Int) = "rift_storage:$page"
    fun sackItem(id: SkyBlockId) = "sack:${id.skyblockId.lowercase()}"
    fun museum(category: String) = "museum:${category.trim().lowercase().replace(' ', '_')}"
    fun armorWardrobe(slot: Int) = "armor_wardrobe:${(slot - 1) / WARDROBE_PAGE_SIZE + 1}"
    fun equipmentWardrobe(slot: Int) = "equipment_wardrobe:${(slot - 1) / WARDROBE_PAGE_SIZE + 1}"

    /** A readable name for a storage, such as "Backpack 3" or "Museum, Special Items". */
    fun describe(key: String): String {
        val name = key.substringBefore(':').toTitleCase()
        val detail = key.substringAfter(':', "")
        return when {
            detail.isEmpty() -> name
            detail.toIntOrNull() == null -> "$name, ${detail.toTitleCase()}"
            name == "Backpack" -> "$name $detail"
            else -> "$name page $detail"
        }
    }

    private val enderChestTitle = Regex("Ender Chest \\((\\d+)/\\d+\\)")
    private val backpackTitle = Regex(".* Backpack (?:✦ )?\\(Slot #(\\d+)\\)")
    private val riftStorageTitle = Regex("Rift Storage(?: \\((\\d+)/\\d+\\))?")
    private val armorWardrobeTitle = Regex("\\((\\d+)/\\d+\\) Armor Sets")
    private val equipmentWardrobeTitle = Regex("\\((\\d+)/\\d+\\) Equipment Sets")
    private val museumTitle = Regex("Museum ➜ (.+)")
    // Searching in the menu changes the title, so this only matches the full list.
    private val petsTitle = Regex("(?:\\((\\d+)/(\\d+)\\) )?Pets(?: \\((\\d+)/(\\d+)\\))?")
    private val equipmentTitle = Regex("Your Equipment and Stats|Stats & Equipment")
    private val accessoryBagTitle = Regex("Accessory Bag(?: \\(\\d+/\\d+\\))?")

    /** The page and the number of pages if this is the title of the Pets menu. */
    fun petPage(title: String): Pair<Int, Int>? {
        val numbers = petsTitle.matchEntire(title)?.groupValues?.drop(1)?.mapNotNull { it.toIntOrNull() } ?: return null
        return Pair(numbers.getOrElse(0) { 1 }, numbers.getOrElse(1) { 1 })
    }

    /** The storage shown by the menu with this title, or null if the menu is not a storage. */
    fun fromTitle(title: String, inRift: Boolean): String? {
        fun Regex.page(key: (Int) -> String) = matchEntire(title)?.let { key(it.groupValues[1].toIntOrNull() ?: 1) }

        enderChestTitle.page(::enderChest)?.let { return it }
        backpackTitle.page(::backpack)?.let { return it }
        riftStorageTitle.page(::riftStorage)?.let { return it }
        armorWardrobeTitle.page { "armor_wardrobe:$it" }?.let { return it }
        equipmentWardrobeTitle.page { "equipment_wardrobe:$it" }?.let { return it }
        museumTitle.find(title)?.let { return museum(it.groupValues[1]) }
        return when {
            equipmentTitle.matches(title) -> if (inRift) RIFT_EQUIPMENT else EQUIPMENT
            accessoryBagTitle.matches(title) -> ACCESSORY_BAG
            petPage(title) != null -> PETS
            title == "The Forge" -> FORGE
            title == "Personal Vault" -> VAULT
            title == "Sack of Sacks" -> SACK_OF_SACKS
            title.contains("Huntaxe") -> HUNTAXE
            title.contains("Hunting Toolkit") -> HUNTING_TOOLKIT
            title.contains("Farming Toolkit") -> FARMING_TOOLKIT
            else -> null
        }
    }
}

object UpdateLog {

    /** A menu fires one event per slot, so repeated updates within this time are treated as one. */
    private const val MERGE_MILLIS = 1000L
    private val equippedMessage = Regex("You equipped a .+!")
    private val gemstoneTiers = listOf("ROUGH_", "FLAWED_", "FINE_")

    private val storage = SharedStorage.profileStorage(
        fileName = "updates",
        defaultData = { ConcurrentHashMap<String, UpdateStamp>() },
        codec = Codec.unboundedMap(Codec.STRING, UpdateStamp.CODEC).xmap({ ConcurrentHashMap(it) }, { it }),
    )

    operator fun get(key: String?): UpdateStamp? = key?.let { storage.get()?.get(it) }

    fun mark(key: String) {
        val data = storage.get() ?: return
        val now = System.currentTimeMillis()
        val player = McClient.self.user.name
        val previous = data[key]
        if (previous != null && previous.player == player && now - previous.time in 0 until MERGE_MILLIS) return
        data[key] = UpdateStamp(now, player)
        storage.save()
    }

    operator fun set(key: String, stamp: UpdateStamp) {
        storage.get()?.put(key, stamp)
        storage.save()
    }

    fun chests(): Map<String, UpdateStamp> = storage.get()?.filterKeys(UpdateKeys::isChest).orEmpty()

    fun remove(key: String) {
        if (storage.get()?.remove(key) != null) storage.save()
    }

    fun clearChests() {
        storage.get()?.keys?.removeIf(UpdateKeys::isChest)
        storage.save()
    }

    @Subscription
    @OnlyOnSkyBlock
    @MustBeContainer
    private fun onMenuChange(event: InventoryChangeEvent) {
        val key = UpdateKeys.fromTitle(event.title, SkyBlockIsland.THE_RIFT.inIsland())
        if (key != null) {
            mark(key)
        } else if (event.title.endsWith(" Sack") && !event.isInPlayerInventory) {
            val id = event.item.getSkyBlockId() ?: return
            mark(UpdateKeys.sackItem(id))
            // The gemstone sack shows one item that stands for all tiers.
            if (event.title == "Gemstones Sack" && id.skyblockId.contains("ROUGH_")) {
                gemstoneTiers.forEach { mark(UpdateKeys.sackItem(SkyBlockId.item(id.skyblockId.replace("ROUGH_", it)))) }
            }
        }
    }

    @Subscription
    @OnlyOnSkyBlock
    private fun onSacksChange(event: SacksChangeEvent) {
        event.changedItems.forEach { item -> mark(UpdateKeys.sackItem(item.id)) }
    }

    @Subscription(PlayerInventoryChangeEvent::class)
    @OnlyOnSkyBlock
    private fun onInventoryChange() {
        mark(if (SkyBlockIsland.THE_RIFT.inIsland()) UpdateKeys.RIFT_INVENTORY else UpdateKeys.INVENTORY)
    }

    @Subscription
    @OnlyOnSkyBlock
    private fun onChat(event: ChatReceivedEvent.Pre) {
        if (!equippedMessage.matches(event.text)) return
        mark(if (SkyBlockIsland.THE_RIFT.inIsland()) UpdateKeys.RIFT_EQUIPMENT else UpdateKeys.EQUIPMENT)
    }
}
