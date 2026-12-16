package sharedstorage

import sharedstorage.config.Config
import sharedstorage.coop.CoopCommands
import sharedstorage.coop.CoopSync
import sharedstorage.search.ItemSearch
import sharedstorage.search.highlight.ItemHighlightKeybind
import sharedstorage.search.highlight.ItemHighlighter
import sharedstorage.storage.ChestTracker
import sharedstorage.storage.FarmingItemStorage
import sharedstorage.storage.GalateaItemStorage
import sharedstorage.storage.InventoryStorage
import sharedstorage.storage.PetStorage
import sharedstorage.storage.UpdateLog
import sharedstorage.utils.invalidateLevelBoundValues
import com.mojang.serialization.Codec
import com.teamresourceful.resourcefulconfig.api.loader.Configurator
import me.owdding.lib.utils.mod.MeowddingMod
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.resources.Identifier
import java.nio.file.Path

object SharedStorage : MeowddingMod("sharedstorage") {

    /** The id of this mod up to version 0.3.1, which is also where it kept its settings and data. */
    private const val OLD_ID = "chests41"

    // Must run before the settings are loaded below.
    init {
        copyOldData(FabricLoader.getInstance().configDir)
    }

    val configurator = Configurator("sharedstorage")
    val config = Config.register(configurator)

    override fun onInitializeClient() {
        ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register { _, _ -> invalidateLevelBoundValues() }

        registerEvents(
            listOf(
                ItemSearch,
                ItemHighlighter,
                ItemHighlightKeybind,
                ChestTracker,
                InventoryStorage,
                FarmingItemStorage,
                GalateaItemStorage,
                PetStorage,
                UpdateLog,
                CoopCommands,
            ),
        )
        CoopSync.register()
    }

    private fun copyOldData(configDir: Path) {
        val old = configDir.resolve(OLD_ID).toFile()
        val new = configDir.resolve("sharedstorage").toFile()
        if (!old.isDirectory || new.exists()) return
        runCatching { old.copyRecursively(new) }
            .onSuccess { info("Copied settings and storages from $OLD_ID") }
            .onFailure { error("Couldn't copy settings and storages from $OLD_ID", it) }
    }

    @Deprecated("Every storage passes its codec explicitly")
    override fun <T : Any> getCodec(clazz: Class<T>): Codec<T> = throw UnsupportedOperationException("No codec registered for $clazz")

    fun olympus(path: String): Identifier = Identifier.fromNamespaceAndPath("olympus", path)
}
