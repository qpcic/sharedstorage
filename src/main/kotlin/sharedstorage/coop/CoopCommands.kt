package sharedstorage.coop

import sharedstorage.storage.UpdateStamp
import sharedstorage.utils.sendWithPrefix
import com.mojang.brigadier.arguments.StringArgumentType
import tech.thatgravyboat.skyblockapi.api.events.base.Subscription
import tech.thatgravyboat.skyblockapi.api.events.misc.RegisterCommandsEvent
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.utils.text.Text

object CoopCommands {

    @Subscription
    private fun onCommand(event: RegisterCommandsEvent) {
        event.register("sharedstorage") {
            then("coop") {
                then("create") { callback { create() } }
                then("join") {
                    then("code", StringArgumentType.word()) {
                        callback { join(StringArgumentType.getString(this, "code")) }
                    }
                }
                then("code") { callback { withCoop { copyCode(it.code) } } }
                then("leave") { callback { withCoop(::leave) } }
                then("sync") { callback { withCoop { CoopSync.syncNow { send("Synced.") } } } }
                callback { withCoop(::status) }
            }
        }
    }

    fun create() = withoutCoop { state ->
        contactServer { client ->
            CoopSync.launch(client::createCoop) { code ->
                if (enter(state, code)) copyCode(code)
            }
        }
    }

    private fun join(code: String) = withoutCoop { state ->
        contactServer { client ->
            // This first exchange checks the code before anything is saved.
            CoopSync.launch({ client.sync(code, 0, emptyList()) }) {
                if (enter(state, code)) send("Joined the co-op.")
            }
        }
    }

    private fun enter(previous: CoopState, code: String): Boolean {
        if (CoopStorage.state !== previous) {
            CoopSync.sendError("Your SkyBlock profile changed in the meantime. Join with the code on the profile you want to share.")
            return false
        }
        CoopStorage.replace(CoopState(code))
        CoopSync.syncNow()
        return true
    }

    private fun leave(state: CoopState) = contactServer { client ->
        CoopSync.launch({ client.leave(state.code) }) {
            if (CoopStorage.state === state) CoopStorage.replace(CoopState())
            send("Left the co-op. Your own storages were deleted from the sync server.")
        }
    }

    private fun status(state: CoopState) {
        if (state.lastSync == 0L) return send("This profile is in a co-op, but it hasn't synced yet.")
        send("Last synced on ${UpdateStamp.format(state.lastSync)}. Members:")
        state.members.forEach { send("${it.name}, last seen on ${UpdateStamp.format(it.lastSeen)}") }
    }

    private fun copyCode(code: String) {
        McClient.clipboard = code
        send("The co-op code is on your clipboard. Your co-op members join with /sharedstorage coop join <code>")
        send("Anyone with the code can see and change your shared storages, so only give it to them.")
    }

    private fun contactServer(action: (CoopClient) -> Unit) = try {
        action(CoopSync.client())
    } catch (exception: CoopException) {
        CoopSync.sendError(exception.message!!)
    }

    private fun withCoop(action: (CoopState) -> Unit) {
        val state = CoopStorage.state ?: return sendNoProfile()
        if (state.isActive) action(state) else CoopSync.sendError("This profile isn't in a co-op. Use /sharedstorage coop create or join.")
    }

    private fun withoutCoop(action: (CoopState) -> Unit) {
        val state = CoopStorage.state ?: return sendNoProfile()
        if (state.isActive) CoopSync.sendError("This profile is already in a co-op. Use /sharedstorage coop leave first.") else action(state)
    }

    private fun sendNoProfile() = CoopSync.sendError("Join SkyBlock first, because each profile has its own co-op.")
    private fun send(message: String) = Text.of(message).sendWithPrefix()
}
