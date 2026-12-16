package sharedstorage.sources

import sharedstorage.storage.UpdateKeys
import me.owdding.lib.utils.MeowddingLogger
import me.owdding.lib.utils.MeowddingLogger.Companion.featureLogger
import sharedstorage.SharedStorage
import sharedstorage.sources.system.ItemContext
import sharedstorage.sources.system.SimpleTrackedItem
import sharedstorage.utils.mapNotNull
import tech.thatgravyboat.skyblockapi.api.profile.items.sacks.SacksAPI
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.color

object SacksItemSource : ItemSource, MeowddingLogger by SharedStorage.featureLogger() {
    override fun getAll() = SacksAPI.items.mapNotNull(
        { (_) -> },
        { (id, amount) -> createFromIdAndAmount(id, amount)?.let { SimpleTrackedItem(it, SackItemContext, UpdateKeys.sackItem(id)) } },
    )

    override val type = ItemSources.SACKS
}

object SackItemContext : ItemContext {

    override val source = ItemSources.SACKS

    override fun collectLines() = build {
        add("Sacks") { color = TextColor.GRAY }
        requiresOverworld { add("Click to open sacks!") { this.color = TextColor.YELLOW } }
        riftWarning()
    }

    override fun open() = requiresOverworld(true) { McClient.sendCommand("sacks") }
}
