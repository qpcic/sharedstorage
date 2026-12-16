package sharedstorage.coop

import sharedstorage.SharedStorage
import sharedstorage.config.Config
import sharedstorage.storage.ChestItem
import sharedstorage.storage.IslandChestStorage
import sharedstorage.storage.UpdateKeys
import sharedstorage.storage.UpdateLog
import sharedstorage.utils.sendWithPrefix
import com.mojang.serialization.DynamicOps
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.core.BlockPos
import net.minecraft.nbt.Tag
import tech.thatgravyboat.skyblockapi.api.location.LocationAPI
import tech.thatgravyboat.skyblockapi.api.profile.profile.ProfileAPI
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.helpers.McLevel
import tech.thatgravyboat.skyblockapi.utils.text.Text
import tech.thatgravyboat.skyblockapi.utils.text.TextColor
import java.util.concurrent.CancellationException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.concurrent.Executors

/** Sends changed storages to the sync server and fetches what the other members changed. */
object CoopSync {

    private const val SYNC_INTERVAL = 5 * 60 * 1000L

    /** Gives the game time to load the profile and the inventory after joining. */
    private const val JOIN_DELAY = 10 * 1000L

    private const val MAX_REQUEST_CHARS = 200_000
    private const val MAX_REQUEST_CONTAINERS = 100
    private const val MAX_CONTAINER_CHARS = 1_000_000

    private val executor = Executors.newSingleThreadExecutor { Thread(it, "SharedStorage sync").apply { isDaemon = true } }

    // All of these are only used on the main thread.
    private var readySince = 0L
    private var lastState: CoopState? = null
    private var lastAttempt = 0L
    private var lastError: String? = null
    var isBusy = false
        private set

    fun register() = ClientTickEvents.END_CLIENT_TICK.register { tick() }

    private fun tick() {
        val isReady = LocationAPI.isOnSkyBlock && !LocationAPI.onAlpha && ProfileAPI.isLoaded && McLevel.hasLevel
        val state = if (isReady) CoopStorage.active else null
        if (state == null) {
            readySince = 0
            return
        }
        val now = System.currentTimeMillis()
        if (state !== lastState) {
            lastState = state
            lastAttempt = 0
            readySince = now
        }
        if (readySince == 0L) readySince = now
        if (isBusy || now - readySince < JOIN_DELAY || now - lastAttempt < SYNC_INTERVAL) return
        syncNow()
    }

    fun client() = CoopClient(Config.syncServer, McClient.self.user.profileId.toString(), McClient.self.user.name)

    /** Runs [work] in the background and [done] on the main thread. */
    fun <T : Any> launch(work: () -> T, onError: (String) -> Unit = ::sendError, done: (T) -> Unit) {
        if (isBusy) return sendError("Still talking to the sync server, try again in a moment.")
        isBusy = true
        CompletableFuture.supplyAsync(work, executor).whenCompleteAsync({ result, failure ->
            isBusy = false
            when (val cause = generateSequence(failure) { it.cause }.firstOrNull { it !is CompletionException }) {
                null -> done(result)
                is CancellationException -> {}
                is CoopException -> onError(cause.message!!)
                else -> {
                    SharedStorage.error("Co-op sync failed", cause)
                    onError("Something went wrong, see the game log.")
                }
            }
        }, McClient.self)
    }

    fun syncNow(onDone: () -> Unit = {}) {
        val state = CoopStorage.active ?: return
        lastAttempt = System.currentTimeMillis()
        val client = try {
            client()
        } catch (exception: CoopException) {
            return reportSyncError(exception.message!!)
        }
        val local = LocalContainers.collect(state)
        val ops = ContainerContents.createOps()
        launch({ exchange(client, state, local, ops) }, ::reportSyncError) {
            lastError = null
            onDone()
        }
    }

    /** The sync repeats every few minutes, so don't repeat the same error every time. */
    private fun reportSyncError(message: String) {
        if (message != lastError) sendError("Co-op sync: $message")
        lastError = message
    }

    fun sendError(message: String) = Text.of(message, TextColor.RED).sendWithPrefix()

    private fun exchange(client: CoopClient, state: CoopState, local: List<LocalContainer>, ops: DynamicOps<Tag>) {
        val requests = ArrayDeque(split(changes(state, local, ops)))
        do {
            val uploads = requests.removeFirstOrNull().orEmpty()
            val response = client.sync(state.code, state.rev, uploads)
            CompletableFuture.runAsync({
                // The player may have switched profiles or left the co-op in the meantime.
                if (CoopStorage.state !== state) throw CancellationException()
                apply(state, uploads, response)
            }, McClient.self).join()
        } while (requests.isNotEmpty() || response.more)
    }

    private fun changes(state: CoopState, local: List<LocalContainer>, ops: DynamicOps<Tag>) = local.mapNotNull { container ->
        val contents = container.contents ?: return@mapNotNull Upload(container.key, container.time, null)
        val uploaded = state.uploaded[container.key]
        // A chest never changes without a new time, and most chests come from the server anyway.
        if (UpdateKeys.isChest(container.key) && uploaded?.time == container.time) return@mapNotNull null
        val data = contents.encode(ops) ?: return@mapNotNull null
        if (data.length > MAX_CONTAINER_CHARS) {
            SharedStorage.warn("${container.key} is too large to share")
            return@mapNotNull null
        }
        Upload(container.key, container.time, data).takeIf { uploaded != it.mark(data) }
    }

    private fun Upload.mark(data: String) = UploadMark(time, data.hashCode())

    private fun split(uploads: List<Upload>): List<List<Upload>> {
        val requests = mutableListOf<MutableList<Upload>>()
        var chars = 0
        uploads.forEach { upload ->
            val size = upload.data?.length ?: 0
            if (requests.isEmpty() || chars + size > MAX_REQUEST_CHARS || requests.last().size >= MAX_REQUEST_CONTAINERS) {
                requests.add(mutableListOf())
                chars = 0
            }
            requests.last().add(upload)
            chars += size
        }
        return requests
    }

    private fun apply(state: CoopState, uploads: List<Upload>, response: SyncResponse) {
        state.uploaded += uploads.mapNotNull { upload -> upload.data?.let { upload.key to upload.mark(it) } }
        // Keep chests that were broken again while this request was running.
        val sentRemovals = uploads.filter { it.data == null }.associate { it.key to it.time }
        state.removedChests = state.removedChests.filterNot { (key, time) -> sentRemovals[key] == time }

        val (chests, personal) = response.containers.partition { it.owner.isEmpty() }
        applyChests(state, chests)

        val self = McClient.self.user.profileId.toString()
        val known = state.members.map { it.uuid }
        response.members.filter { it.uuid != self && it.uuid !in known }.forEach {
            Text.of("Now sharing storages with ${it.name}.").sendWithPrefix()
        }
        state.members = response.members

        val remote = state.remote.filterKeys { owner -> response.members.any { it.uuid == owner } }.toMutableMap()
        personal.groupBy { it.owner }.forEach { (owner, containers) ->
            remote[owner] = remote[owner].orEmpty() + containers.mapNotNull { container ->
                container.data?.let { container.key to RemoteContainer(container.time, it) }
            }
        }
        state.remote = remote
        state.rev = response.rev
        state.lastSync = System.currentTimeMillis()
        CoopStorage.save()
    }

    private fun applyChests(state: CoopState, chests: List<SyncedContainer>) {
        val changed = mutableMapOf<BlockPos, List<ChestItem>>()
        chests.forEach { chest ->
            val pos = UpdateKeys.chestPos(chest.key) ?: return@forEach
            val local = UpdateLog[chest.key]
            val removed = state.removedChests[chest.key]
            val isNewer = when {
                local != null -> chest.time > local.time
                removed != null -> chest.time > removed
                IslandChestStorage.hasBlock(pos) -> chest.time > 0
                else -> true
            }
            if (!isNewer) return@forEach

            state.removedChests -= chest.key
            if (chest.data == null) {
                changed[pos] = emptyList()
                state.uploaded -= chest.key
                UpdateLog.remove(chest.key)
            } else {
                val contents = ContainerContents.decode(chest.data) ?: return@forEach
                changed[pos] = contents.items.map { ChestItem(it.item, it.slot, pos, contents.otherHalf) }
                state.uploaded += chest.key to UploadMark(chest.time, chest.data.hashCode())
                stampOrNull(chest.time, chest.player)?.let { UpdateLog[chest.key] = it }
            }
        }
        if (changed.isNotEmpty()) IslandChestStorage.replace(changed)
    }
}
