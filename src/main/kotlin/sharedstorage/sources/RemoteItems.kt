package sharedstorage.sources

import sharedstorage.coop.CoopMember
import sharedstorage.coop.CoopStorage
import sharedstorage.coop.stampOrNull
import sharedstorage.sources.system.ItemContext
import sharedstorage.sources.system.SimpleTrackedItem
import sharedstorage.storage.UpdateKeys
import sharedstorage.storage.UpdateStamp
import tech.thatgravyboat.skyblockapi.helpers.McClient
import tech.thatgravyboat.skyblockapi.utils.text.TextColor

/** The storages of the other co-op members. Island chests are not in here, because everyone shares those. */
object RemoteItems {

    val members: List<CoopMember>
        get() {
            val self = McClient.self.user.profileId.toString()
            return CoopStorage.active?.members.orEmpty().filter { it.uuid != self }
        }

    /** The items of one member, or of everyone if [uuid] is null. The latter leaves out the Rift, as for your own items. */
    fun getAll(uuid: String?): List<SimpleTrackedItem> {
        val remote = CoopStorage.active?.remote ?: return emptyList()
        return members.filter { uuid == null || it.uuid == uuid }.flatMap { member ->
            remote[member.uuid].orEmpty()
                .filterKeys { uuid != null || !it.startsWith("rift_") }
                .flatMap { (key, container) ->
                    val contents = container.contents ?: return@flatMap emptyList()
                    val context = RemoteItemContext(member.name, key, stampOrNull(container.time, member.name))
                    val items = contents.items.map { SimpleTrackedItem(it.item.create(), context) }
                    val sackItems = contents.sackItems.map {
                        SimpleTrackedItem(it.id.toItem().copyWithCount(it.amount), context.copy(stamp = stampOrNull(it.time, member.name)))
                    }
                    items + sackItems
                }
        }
    }
}

data class RemoteItemContext(val owner: String, val key: String, val stamp: UpdateStamp?) : ItemContext {
    val place = UpdateKeys.describe(key)

    override val remote get() = this

    /** Only used to tell sources apart; other members' items are listed by owner and place instead. */
    override val source get() = ItemSources.STORAGE

    override fun collectLines() = build {
        add("$owner: $place", TextColor.GRAY)
        add("Only $owner can open this.", TextColor.DARK_GRAY)
    }
}
