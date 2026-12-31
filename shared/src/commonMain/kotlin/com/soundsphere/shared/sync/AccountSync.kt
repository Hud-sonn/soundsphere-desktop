package com.soundsphere.shared.sync

import com.metrolist.shared.model.SongItem
import com.soundsphere.shared.account.ServerPlay
import com.soundsphere.shared.account.ServerPlaylist
import com.soundsphere.shared.account.ServerPlaylistSong
import com.soundsphere.shared.account.ServerSong
import com.soundsphere.shared.account.SoundsphereApi
import com.soundsphere.shared.account.SoundsphereApiException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.time.Instant

private const val HTTP_BAD_REQUEST = 400
private const val HTTP_NOT_FOUND = 404
private const val HTTP_CONFLICT = 409
private const val HTTP_UNPROCESSABLE = 422
private const val SONGS_PER_REQUEST = 200
private const val MAX_PLAYLIST_NAME = 256

/** How many earlier plays the first sync sends, and how many one sync sends at most. */
private const val PLAYS_PER_SYNC = 100
private const val REMEMBERED_PLAYS = 2_000

/** Reads and changes the state of the account being synced. Safe to call from several threads. */
interface AccountStateAccess {
    val state: AccountSyncState

    fun update(change: (AccountSyncState) -> AccountSyncState)
}

/** What one sync couldn't send because the account is full. */
data class SyncResult(
    val accountFull: Boolean,
)

/**
 * Brings the library here and the one in a Soundsphere account together, once.
 *
 * Progress is saved after every step, so an interrupted sync carries on where it stopped.
 */
class AccountSync(
    private val api: SoundsphereApi,
    private val token: String,
    private val userId: String,
    private val library: SyncLibrary,
    private val likedSongs: LikedSongs,
    private val account: AccountStateAccess,
) {
    private var accountFull = false

    suspend fun run(): SyncResult {
        if (account.state.joining) prepareJoining()
        val newestEvent = library.newestEventId()
        account.state.lastEventId?.let { last ->
            // Plays only disappear when the history or the whole database was replaced, and then
            // missing playlists don't mean someone deleted them.
            if (newestEvent < last) {
                keepOnlyPlaylistsHere()
                account.update { it.copy(lastEventId = newestEvent) }
            }
        }
        syncPlaylists()
        syncArtists()
        receiveLikes()
        syncHistory(newestEvent)
        // Last, because a large first upload can reach the server's hourly limit.
        sendLikes()
        return SyncResult(accountFull)
    }

    private suspend fun prepareJoining() {
        keepOnlyPlaylistsHere()
        val likedHere = likedSongs.songs.filter(SongItem::canSync).map(SongItem::id)
        val followedHere = library.followedArtists().keys
        account.update { state ->
            state.copy(
                joining = false,
                likes = state.likes.joining(likedHere),
                artists = state.artists.joining(followedHere),
            )
        }
    }

    private fun SyncedList.joining(here: Collection<String>): SyncedList =
        copy(agreed = agreed intersect here.toSet())
            .run { changedHere(here.filter { it !in agreed && it !in changes }, added = true) }

    private suspend fun keepOnlyPlaylistsHere() {
        val songsHere = library.playlists().associate { it.id to it.songIds }
        account.update { it.copy(playlists = it.playlists.keepingOnlyWhatIsHere(songsHere)) }
    }

    // ===== Likes =====

    private suspend fun receiveLikes() {
        val server = api.likes(token).map { it.track }.filter { it.id.isNotBlank() }
        val serverIds = server.mapTo(linkedSetOf(), ServerSong::id)
        val here = likedSongs.songs.mapTo(hashSetOf(), SongItem::id)
        val likes = account.state.likes
        val added = likes.toAddHere(here, serverIds)
        likedSongs.apply(server.filter { it.id in added }.map(ServerSong::toSongItem), likes.toRemoveHere(here, serverIds))
        account.update { it.copy(likes = it.likes.received(serverIds)) }
    }

    private suspend fun sendLikes() {
        val songs = likedSongs.songs.associateBy(SongItem::id)
        // Removals first: they make room, and there are few of them.
        val changes =
            account.state.likes.changes.entries
                .sortedBy { it.value }
        var full = false
        for ((id, liked) in changes) {
            val song = songs[id]?.takeIf(SongItem::canSync)
            if (liked && full && song != null) continue
            when {
                !liked -> api.unlike(token, id)
                song != null && !sendIfRoom { api.like(token, song.toServerSong()) } -> {
                    full = true
                    continue
                }
            }
            account.update { state ->
                val sent = !liked || song != null
                state.copy(likes = if (sent) state.likes.sent(id, liked) else state.likes.copy(changes = state.likes.changes - id))
            }
        }
    }

    // ===== Artists =====

    private suspend fun syncArtists() {
        val server = api.followedArtists(token).associateBy { it.id }
        val here = library.followedArtists()
        val artists = account.state.artists
        artists.toAddHere(here.keys, server.keys).forEach { library.setFollowed(it, server.getValue(it).name, followed = true) }
        artists.toRemoveHere(here.keys, server.keys).forEach { library.setFollowed(it, null, followed = false) }
        account.update { it.copy(artists = it.artists.received(server.keys)) }

        val changes =
            account.state.artists.changes.entries
                .sortedBy { it.value }
        for ((id, followed) in changes) {
            if (canSyncArtist(id)) {
                if (!followed) {
                    api.unfollow(token, id)
                } else if (!sendIfRoom { api.follow(token, id, library.artistName(id).orEmpty().take(512)) }) {
                    break
                }
            }
            account.update { it.copy(artists = it.artists.sent(id, followed)) }
        }
    }

    // ===== Playlists =====

    private suspend fun syncPlaylists() {
        val server = api.playlists(token).associateBy { it.id }
        val here = library.playlists().associateBy { it.id }
        val agreed = account.state.playlists
        val goneOnServer = removedOnServer(agreed.keys, server.keys)
        for ((serverId, playlist) in agreed) {
            currentCoroutineContext().ensureActive()
            val local = here[playlist.localId]
            val remote = server[serverId]
            when {
                remote != null && local != null -> syncPlaylist(remote, local, playlist)
                remote != null -> deleteOnServer(serverId)
                serverId in goneOnServer -> {
                    // With songs added since, it is kept and becomes a new playlist on the server.
                    if (local != null && playlist.songs.containsAll(local.songIds)) library.deletePlaylist(local.id)
                    account.update { it.copy(playlists = it.playlists - serverId) }
                }
            }
        }
        // Leaves out the ones just deleted, which this answer still lists.
        receiveNewPlaylists(server - agreed.keys)
        sendNewPlaylists()
    }

    private suspend fun deleteOnServer(serverId: String) {
        // Someone else's Blend can't be deleted, only left.
        val deleted = ifFound { api.deletePlaylist(token, serverId) } || ifFound { api.removeBlendMember(token, serverId, userId) }
        account.update {
            it.copy(
                playlists = it.playlists - serverId,
                hiddenPlaylists = if (deleted) it.hiddenPlaylists else it.hiddenPlaylists + serverId,
            )
        }
    }

    private suspend fun receiveNewPlaylists(server: Map<String, ServerPlaylist>) {
        val new = server.values.filter { it.id !in account.state.hiddenPlaylists }
        if (new.isEmpty()) return
        val unclaimed = unsyncedPlaylists().toMutableList()
        for (remote in new) {
            // Never merges with a Blend: that would show someone's own playlist to its members.
            val local =
                unclaimed.firstOrNull { !remote.isBlend && it.name.trim() == remote.name.trim() }?.also(unclaimed::remove)
                    ?: LocalPlaylist(library.createPlaylist(remote.name, remote.coverUrl), remote.name, emptyList())
            syncPlaylist(remote, local, SyncedPlaylist(local.id, remote.name))
        }
    }

    private suspend fun sendNewPlaylists() {
        for (local in unsyncedPlaylists()) {
            var created: ServerPlaylist? = null
            val name = local.name.trim().take(MAX_PLAYLIST_NAME)
            if (name.isEmpty()) continue
            if (!sendIfRoom { created = api.createPlaylist(token, name) }) return
            // Two new playlists with the same name in a short time get the same one back; the second waits for a later sync.
            val remote = created?.takeIf { it.id !in account.state.playlists } ?: continue
            syncPlaylist(remote, local, SyncedPlaylist(local.id, local.name))
        }
    }

    private suspend fun unsyncedPlaylists(): List<LocalPlaylist> {
        val synced =
            account.state.playlists.values
                .mapTo(hashSetOf(), SyncedPlaylist::localId)
        return library.playlists().filter { it.id !in synced }
    }

    private suspend fun syncPlaylist(
        remote: ServerPlaylist,
        local: LocalPlaylist,
        lastAgreed: SyncedPlaylist,
    ) {
        val agreed =
            lastAgreed.copy(
                isBlend = remote.isBlend,
                addedBy =
                    if (remote.isBlend) {
                        remote.tracks.mapNotNull { song -> song.addedByUserId?.let { song.track.id to it } }.toMap()
                    } else {
                        emptyMap()
                    },
            )
        // Saved before any song is, so a sync that stops halfway doesn't make a second playlist.
        if (remote.id !in account.state.playlists) savePlaylist(remote.id, agreed)
        val name = syncName(remote, local, agreed)
        val remoteSongs = remote.tracks.filter { it.track.id.isNotBlank() }.sortedBy { it.position }
        val serverIds = remoteSongs.mapTo(linkedSetOf()) { it.track.id }
        val changes = compareSets(agreed.songs, local.songIds, serverIds)

        library.changePlaylistSongs(local.id, remoteSongs.filter { it.track.id in changes.addHere }, changes.removeHere)
        val onServer = serverIds.toMutableSet()
        savePlaylist(remote.id, agreed.copy(name = name, songs = agreedSongs(agreed, onServer, changes)))

        for (songId in changes.removeFromServer) {
            val _ = ifFound { api.removePlaylistSong(token, remote.id, songId) }
            onServer -= songId
        }
        val songs = local.songs.filter { it.id in changes.addToServer }.distinctBy(SongItem::id)
        val firstPosition = (remoteSongs.maxOfOrNull { it.position } ?: -1) + 1
        val payload = songs.mapIndexed { index, song -> ServerPlaylistSong(song.toServerSong(), firstPosition + index) }
        for (chunk in payload.chunked(SONGS_PER_REQUEST)) {
            val overLimit = api.addPlaylistSongs(token, remote.id, chunk)
            chunk.dropLast(overLimit).mapTo(onServer) { it.track.id }
            if (overLimit > 0) {
                accountFull = true
                break
            }
        }
        val addedByMe = if (remote.isBlend) (onServer - serverIds).associateWith { userId } else emptyMap()
        savePlaylist(remote.id, agreed.copy(name = name, songs = onServer, addedBy = agreed.addedBy + addedByMe))
    }

    /** Before removals are sent, they stay agreed on, so they are sent again if this sync stops here. */
    private fun agreedSongs(
        agreed: SyncedPlaylist,
        onServer: Set<String>,
        changes: SetChanges,
    ): Set<String> = (onServer - changes.removeFromServer) + (agreed.songs intersect changes.removeFromServer)

    /** Returns the name both sides have now. A rename on the server wins over one here. */
    private suspend fun syncName(
        remote: ServerPlaylist,
        local: LocalPlaylist,
        agreed: SyncedPlaylist,
    ): String {
        if (local.name.trim() == remote.name.trim()) return local.name
        val renamedHere = local.name != agreed.name && remote.name.trim() == agreed.name.trim()
        if (renamedHere && ifFound { api.renamePlaylist(token, remote.id, local.name.trim().take(MAX_PLAYLIST_NAME)) }) return local.name
        library.renamePlaylist(local.id, remote.name)
        return remote.name
    }

    private fun savePlaylist(
        serverId: String,
        playlist: SyncedPlaylist,
    ) = account.update { it.copy(playlists = it.playlists + (serverId to playlist)) }

    // ===== History =====

    private suspend fun syncHistory(newestEvent: Long) {
        val plays = api.history(token).mapNotNull { play -> parseTime(play.playedAt)?.let { play to it } }
        val known = account.state.history
        plays
            .filter { (play, time) -> play.track.id.isNotBlank() && playKey(play.track.id, time) !in known }
            .sortedBy { (_, time) -> time }
            .forEach { (play, time) -> library.addPlay(play.track, time) }
        rememberPlays(plays.asReversed().map { (play, time) -> playKey(play.track.id, time) })

        val sentUpTo = account.state.lastEventId ?: (newestEvent - PLAYS_PER_SYNC).coerceAtLeast(0)
        account.update { it.copy(lastEventId = sentUpTo) }
        for (play in library.playsAfter(sentUpTo, PLAYS_PER_SYNC)) {
            val song = play.song?.takeIf(SongItem::canSync)
            if (song != null) {
                val key = playKey(song.id, play.playedAt)
                if (key !in account.state.history) {
                    val _ = sendIfRoom { api.addPlay(token, ServerPlay(song.toServerSong(), play.playedAt.toString())) }
                    rememberPlays(listOf(key))
                }
            }
            account.update { it.copy(lastEventId = play.eventId) }
        }
    }

    /** Newest last, so the oldest are forgotten first. */
    private fun rememberPlays(keys: List<String>) =
        account.update { it.copy(history = (it.history - keys.toSet() + keys).toList().takeLast(REMEMBERED_PLAYS).toSet()) }

    private fun playKey(
        songId: String,
        time: Instant,
    ) = "$songId|${time.toEpochMilliseconds()}"

    private fun parseTime(text: String): Instant? = Instant.parseOrNull(text) ?: Instant.parseOrNull(text + "Z")

    // ===== Server answers =====

    /** Returns false when the account is full. An item the server won't take is skipped, so it can't hold up the rest. */
    private suspend fun sendIfRoom(send: suspend () -> Unit): Boolean {
        try {
            send()
        } catch (e: SoundsphereApiException) {
            when (e.status) {
                HTTP_CONFLICT -> {
                    accountFull = true
                    return false
                }

                HTTP_BAD_REQUEST, HTTP_UNPROCESSABLE -> {}

                else -> throw e
            }
        }
        return true
    }

    /** Returns false when the server doesn't have it, or it belongs to someone else. */
    private suspend fun ifFound(send: suspend () -> Unit): Boolean =
        try {
            send()
            true
        } catch (e: SoundsphereApiException) {
            if (e.status != HTTP_NOT_FOUND) throw e
            false
        }
}
