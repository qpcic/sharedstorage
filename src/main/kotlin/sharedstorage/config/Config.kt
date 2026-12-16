package sharedstorage.config

import sharedstorage.SharedStorage
import sharedstorage.search.highlight.ItemHighlightMode
import sharedstorage.utils.MinecraftColor
import com.teamresourceful.resourcefulconfig.api.types.info.ResourcefulConfigLink
import com.teamresourceful.resourcefulconfig.api.types.info.Translatable
import com.teamresourceful.resourcefulconfig.api.types.options.TranslatableValue
import com.teamresourceful.resourcefulconfigkt.api.CachedTransformedEntry
import com.teamresourceful.resourcefulconfigkt.api.ConfigKt
import kotlin.time.Duration.Companion.seconds

object Config : ConfigKt("sharedstorage/config") {

    override val name: TranslatableValue = TranslatableValue("SharedStorage")
    override val description: TranslatableValue = TranslatableValue("SharedStorage (v${SharedStorage.VERSION})")
    override val links: Array<ResourcefulConfigLink> = emptyArray()
    override val baseTranslation: String = "sharedstorage.config"

    var itemSearchKeybindOnHover by boolean(false) {
        translation = "keybind_on_hover"
    }

    var itemSearchItemHighlight by enum(MinecraftColor.RED) {
        translation = "highlight_color"
    }

    var itemSearchHighlightMode by enum(ItemHighlightMode.GLASS_PANE) {
        translation = "highlight_mode"
    }

    var highlightTime by CachedTransformedEntry(
        long(10) {
            translation = "highlight_time"
            slider = true
            range = 10L..60L
        },
        { it.inWholeSeconds },
        { it.seconds },
    )

    var priceSource by enum(PriceSource.BAZAAR) {
        translation = "price_source"
    }

    var showTotalValue by boolean(true) {
        translation = "show_total_value"
    }

    var preserveLastSearch by boolean(false) {
        translation = "preserve_search"
    }

    var itemSearchWarpToIsland by boolean(false) {
        translation = "warp_to_island"
    }

    /** Address of another sync server, or empty for [sharedstorage.coop.CoopClient.DEFAULT_SERVER]. */
    var syncServer by string("") {
        translation = "sync_server"
    }
}

enum class PriceSource : Translatable {
    BAZAAR,
    NPC,
    ;

    override fun getTranslationKey() = "sharedstorage.price_source.${name.lowercase()}"
}
