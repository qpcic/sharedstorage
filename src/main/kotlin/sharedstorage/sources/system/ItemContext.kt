package sharedstorage.sources.system

import sharedstorage.sources.ItemSources
import sharedstorage.sources.RemoteItemContext
import sharedstorage.utils.sendWithPrefix
import net.minecraft.network.chat.Component
import tech.thatgravyboat.skyblockapi.api.location.SkyBlockIsland
import tech.thatgravyboat.skyblockapi.api.profile.effects.EffectsAPI
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileType
import tech.thatgravyboat.skyblockapi.utils.builders.TooltipBuilder
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import tech.thatgravyboat.skyblockapi.utils.text.TextStyle.color

interface ItemContext {

    fun open() {}
    fun collectLines(): List<Component>
    val source: ItemSources

    /** Where [sharedstorage.storage.UpdateLog] keeps the update time of this storage, or null if it has none. */
    val updateKey: String? get() = null

    /** Set if the item belongs to another co-op member. */
    val remote: RemoteItemContext? get() = null

    fun build(init: TooltipBuilder.() -> Unit): List<Component> {
        val builder = TooltipBuilder()
        builder.init()
        return builder.lines()
    }

    fun TooltipBuilder.riftWarning() {
        requiresRift { add("Not currently in overworld!") { color = TextColor.RED } }
    }

    fun requiresCookie(allowOnBingo: Boolean = false, runnable: () -> Unit) {
        if (!(EffectsAPI.isBoosterCookieActive ||
                (allowOnBingo && ProfileAPI.profileType == ProfileType.BINGO))
        ) {
            Text.of("Requires a booster cookie!").sendWithPrefix()
            return
        }
        runnable()
    }

    fun requiresOverworld(sendMessage: Boolean = false, runnable: () -> Unit) {
        if (SkyBlockIsland.THE_RIFT.inIsland()) {
            if (sendMessage) Text.of("Requires not to be in the rift!").sendWithPrefix()
            return
        }
        runnable()
    }

    fun requiresRift(sendMessage: Boolean = false, runnable: () -> Unit) {
        if (!SkyBlockIsland.THE_RIFT.inIsland()) {
            if (sendMessage) Text.of("Requires to be in the rift!").sendWithPrefix()
            return
        }
        runnable()
    }
}

abstract class ParentItemContext(open val parent: SimpleTrackedItem) : ItemContext {
    override val updateKey: String? get() = parent.updateKey
    override val remote get() = parent.context.remote
}
