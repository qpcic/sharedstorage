package sharedstorage.coop

import sharedstorage.SharedStorage
import sharedstorage.storage.UpdateStamp
import sharedstorage.utils.levelBound
import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder

data class CoopMember(val uuid: String, val name: String, val lastSeen: Long) {
    companion object {
        val CODEC: Codec<CoopMember> = RecordCodecBuilder.create {
            it.group(
                Codec.STRING.fieldOf("uuid").forGetter(CoopMember::uuid),
                Codec.STRING.fieldOf("name").forGetter(CoopMember::name),
                Codec.LONG.fieldOf("last_seen").forGetter(CoopMember::lastSeen),
            ).apply(it, ::CoopMember)
        }
    }
}

/** A storage of another member, as last received from the server. */
data class RemoteContainer(val time: Long, val data: String) {

    val contents: ContainerContents? by levelBound { ContainerContents.decode(data) }

    companion object {
        val CODEC: Codec<RemoteContainer> = RecordCodecBuilder.create {
            it.group(
                Codec.LONG.fieldOf("time").forGetter(RemoteContainer::time),
                Codec.STRING.fieldOf("data").forGetter(RemoteContainer::data),
            ).apply(it, ::RemoteContainer)
        }
    }
}

/** What the server already has of one of our storages, so that only changes are sent. */
data class UploadMark(val time: Long, val hash: Int) {
    companion object {
        val CODEC: Codec<UploadMark> = RecordCodecBuilder.create {
            it.group(
                Codec.LONG.fieldOf("time").forGetter(UploadMark::time),
                Codec.INT.fieldOf("hash").forGetter(UploadMark::hash),
            ).apply(it, ::UploadMark)
        }
    }
}

/**
 * The co-op that the current SkyBlock profile shares with; [code] is empty when it doesn't share.
 * Files are written on another thread, so the collections are replaced and never modified.
 */
class CoopState(
    val code: String = "",
    @Volatile var rev: Long = 0,
    @Volatile var lastSync: Long = 0,
    @Volatile var members: List<CoopMember> = emptyList(),
    /** Member uuid to storage key to contents. */
    @Volatile var remote: Map<String, Map<String, RemoteContainer>> = emptyMap(),
    @Volatile var uploaded: Map<String, UploadMark> = emptyMap(),
    /** Chests we saw being broken that the server doesn't know about yet, with the time. */
    @Volatile var removedChests: Map<String, Long> = emptyMap(),
) {
    val isActive get() = code.isNotEmpty()

    companion object {
        val CODEC: Codec<CoopState> = RecordCodecBuilder.create {
            it.group(
                Codec.STRING.fieldOf("code").forGetter(CoopState::code),
                Codec.LONG.fieldOf("rev").forGetter(CoopState::rev),
                Codec.LONG.fieldOf("last_sync").forGetter(CoopState::lastSync),
                CoopMember.CODEC.listOf().fieldOf("members").forGetter(CoopState::members),
                Codec.unboundedMap(Codec.STRING, Codec.unboundedMap(Codec.STRING, RemoteContainer.CODEC))
                    .fieldOf("remote").forGetter(CoopState::remote),
                Codec.unboundedMap(Codec.STRING, UploadMark.CODEC).fieldOf("uploaded").forGetter(CoopState::uploaded),
                Codec.unboundedMap(Codec.STRING, Codec.LONG).fieldOf("removed_chests").forGetter(CoopState::removedChests),
            ).apply(it, ::CoopState)
        }
    }
}

object CoopStorage {
    private val storage = SharedStorage.profileStorage(
        fileName = "coop",
        defaultData = { CoopState() },
        codec = CoopState.CODEC,
    )

    /** Null while no SkyBlock profile is loaded. */
    val state: CoopState? get() = storage.get()

    val active: CoopState? get() = state?.takeIf { it.isActive }

    fun replace(state: CoopState) {
        storage.set(state)
        storage.save()
    }

    fun save() = storage.save()

    fun onChestRemoved(key: String) {
        val state = active ?: return
        state.removedChests += key to System.currentTimeMillis()
        save()
    }
}

/** Time 0 stands for storages that were saved before update times existed. */
fun stampOrNull(time: Long, player: String) = if (time > 0) UpdateStamp(time, player) else null
