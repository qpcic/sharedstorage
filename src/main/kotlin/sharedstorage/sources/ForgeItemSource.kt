package sharedstorage.sources

import sharedstorage.storage.UpdateKeys
import me.owdding.lib.utils.MeowddingLogger
import me.owdding.lib.utils.MeowddingLogger.Companion.featureLogger
import sharedstorage.SharedStorage
import sharedstorage.sources.system.ItemContext
import sharedstorage.sources.system.SimpleTrackedItem
import sharedstorage.utils.mapNotNull
import tech.thatgravyboat.skyblockapi.api.profile.items.forge.ForgeAPI
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.color
import kotlin.time.Instant

object ForgeItemSource : ItemSource, MeowddingLogger by SharedStorage.featureLogger() {
    override fun getAll() = ForgeAPI.getForgeSlots().mapNotNull(
        { (id) -> debug("Couldn't find item for $id") },
        { (slot, item) ->
            createFromIdAndAmount(item.skyBlockId, 1)?.let { SimpleTrackedItem(it, ForgeItemContext(slot, item.expiryTime)) }
        },
    )

    override val type = ItemSources.FORGE
}

data class ForgeItemContext(val slot: Int, val finishTime: Instant) : ItemContext {
    override val updateKey get() = UpdateKeys.FORGE
    override val source = ItemSources.FORGE
    override fun collectLines() = build {
        add("Forge slot: $slot") { color = TextColor.GRAY }
    }
}
