package sharedstorage.sources

import sharedstorage.storage.UpdateKeys
import sharedstorage.sources.system.ItemContext
import sharedstorage.sources.system.SimpleTrackedItem
import tech.thatgravyboat.skyblockapi.api.profile.maxwell.MaxwellAPI
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.utils.text.TextColor

object AccessoryBagItemSource : ItemSource {
    override fun getAll() = MaxwellAPI.accessories.map { stack -> SimpleTrackedItem(stack, AccessoryBagItemContext) }

    override val type = ItemSources.ACCESSORY_BAG
}

data object AccessoryBagItemContext : ItemContext {
    override val updateKey get() = UpdateKeys.ACCESSORY_BAG
    override fun collectLines() = build {
        add("Accessory bag", TextColor.GRAY)
        requiresOverworld { add("Click to open accessories!", TextColor.YELLOW) }
        riftWarning()
    }

    override val source = ItemSources.ACCESSORY_BAG

    override fun open() = requiresOverworld(true) { requiresCookie { McClient.sendCommand("/ab") } }
}
