package sharedstorage.search

import com.mojang.blaze3d.platform.InputConstants
import com.mojang.brigadier.arguments.StringArgumentType
import sharedstorage.config.SearchKeybind
import sharedstorage.config.Config
import sharedstorage.storage.IslandChestStorage
import com.teamresourceful.resourcefulconfig.api.client.ResourcefulConfigScreen
import tech.thatgravyboat.skyblockapi.api.events.misc.RegisterCommandsEvent
import sharedstorage.search.screen.ItemSearchScreen
import sharedstorage.utils.sendWithPrefix
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import tech.thatgravyboat.skyblockapi.api.events.base.Subscription
import tech.thatgravyboat.skyblockapi.api.events.screen.ScreenKeyReleasedEvent
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.utils.extentions.cleanName
import tech.thatgravyboat.skyblockapi.utils.extentions.getHoveredSlot
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.color

object ItemSearch {

    val key = SearchKeybind("item_search", InputConstants.KEY_O) keybind@{
        if (!LocationAPI.isOnSkyBlock) return@keybind
        McClient.setScreen(ItemSearchScreen)
    }

    @Subscription
    private fun onKey(event: ScreenKeyReleasedEvent) {
        if (!key.matches(event) || !Config.itemSearchKeybindOnHover) return
        val screen = event.screen as? AbstractContainerScreen<*> ?: return
        val item = screen.getHoveredSlot()?.item ?: return

        if (item.isEmpty) {
            Text.of("You aren't hovering an item!").sendWithPrefix()
            return
        }

        screen.onClose()
        open(item.cleanName)
    }

    @Subscription
    private fun onCommand(event: RegisterCommandsEvent) {
        event.register("sharedstorage") {
            then("search") {
                then("query", StringArgumentType.greedyString()) {
                    callback { open(StringArgumentType.getString(this, "query")) }
                }
                callback { open() }
            }
            then("config") {
                callback { McClient.setScreenAsync { ResourcefulConfigScreen.getFactory("sharedstorage").apply(null) } }
            }
            then("reset") {
                callback {
                    IslandChestStorage.clear()
                    Text.of("Forgot all saved island chests.").sendWithPrefix()
                }
            }
            callback { open() }
        }
    }

    private fun open(query: String? = null) {
        if (!LocationAPI.isOnSkyBlock) {
            Text.of("You must be on Skyblock to open Item Search!") { this.color = TextColor.RED }.sendWithPrefix()
            return
        }
        ItemSearchScreen.search = query
        ItemSearchScreen.state.set(query ?: "")
        McClient.setScreenAsync { ItemSearchScreen }
    }

}
