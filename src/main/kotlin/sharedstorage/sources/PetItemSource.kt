package sharedstorage.sources

import sharedstorage.sources.system.ItemContext
import sharedstorage.sources.system.SimpleTrackedItem
import sharedstorage.storage.PetStorage
import sharedstorage.storage.UpdateKeys
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.utils.text.TextColor

object PetItemSource : ItemSource {
    override fun getAll() = PetStorage.pets.map { SimpleTrackedItem(it, PetItemContext) }

    override val type = ItemSources.PETS
}

data object PetItemContext : ItemContext {
    override val updateKey get() = UpdateKeys.PETS
    override val source = ItemSources.PETS

    override fun collectLines() = build {
        add("Pets menu", TextColor.GRAY)
        requiresOverworld { add("Click to open pets!", TextColor.YELLOW) }
        riftWarning()
    }

    override fun open() = requiresOverworld(true) { McClient.sendCommand("pets") }
}
