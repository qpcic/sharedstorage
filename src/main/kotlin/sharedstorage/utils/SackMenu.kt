package sharedstorage.utils

import earth.terrarium.olympus.client.components.Widgets
import earth.terrarium.olympus.client.ui.context.ContextMenu
import me.owdding.lib.layouts.withPadding
import tech.thatgravyboat.skyblockapi.api.remote.api.SkyBlockId
import tech.thatgravyboat.skyblockapi.helpers.McClient

object SackMenu {
    fun openGfsContextMenu(id: SkyBlockId) {
        ContextMenu.open { menu ->
            menu.withAutoCloseOff()
            menu.add { Widgets.text("Select Amount").withPadding(3) }
            menu.add {
                SelectAmountWidget(id) { amount ->
                    McClient.sendCommand("/gfs ${id.skyblockId} $amount")
                    menu.onClose()
                }.withPadding(3)
            }
        }
    }
}
