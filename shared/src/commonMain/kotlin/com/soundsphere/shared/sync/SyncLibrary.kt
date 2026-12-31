package com.soundsphere.shared.sync

import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.ArtistEntity
import com.metrolist.shared.db.entities.PlaylistEntity
import com.metrolist.shared.db.entities.PlaylistSongMap
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.db.localUtcOffsetMinutes
import com.metrolist.shared.db.recordHistoryPlay
import com.metrolist.shared.db.upsertHistorySongs
import com.metrolist.shared.db.withDatabaseTransaction
import com.metrolist.shared.model.AlbumTiny
import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.playlist.PlaylistChanges
import com.metrolist.shared.playback.mixingPlaylistKey
import com.metrolist.shared.state.SongLikeState
import com.soundsphere.shared.account.ServerPlaylistSong
import com.soundsphere.shared.account.ServerSong
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val MAX_TEXT = 512
private const val MAX_URL = 2048
private const val SOURCE = "SOUNDSPHERE"

private val builtInPlaylists =
    setOf(
        PlaylistEntity.LIKED_PLAYLIST_ID,
        PlaylistEntity.DOWNLOADED_PLAYLIST_ID,
        PlaylistEntity.WEEKLY_MOST_PLAYLIST_ID,
        PlaylistEntity.MONTHLY_MOST_PLAYLIST_ID,
    )

/** The liked songs on this computer, which are kept outside the database. */
interface LikedSongs {
    val songs: List<SongItem>

    fun apply(
        added: List<SongItem>,
        removedIds: Set<String>,
    )
}

object AppLikedSongs : LikedSongs {
    override val songs: List<SongItem> get() = SongLikeState.likedSongsFlow.value

    override fun apply(
        added: List<SongItem>,
        removedIds: Set<String>,
    ) = SongLikeState.applyAccountLikes(added, removedIds)
}

class LocalPlaylist(
    val id: String,
    val name: String,
    val songs: List<SongItem>,
) {
    val songIds: Set<String> = songs.mapTo(linkedSetOf(), SongItem::id)
}

class LocalPlay(
    val eventId: Long,
    val song: SongItem?,
    val playedAt: Instant,
)

/** Files on this computer and uploads don't exist for the phone, so they stay here. */
internal val SongItem.canSync: Boolean get() = !isLocal && !isUploaded && title.isNotBlank()

internal fun SongItem.toServerSong(): ServerSong =
    ServerSong(
        id = id,
        title = title.take(MAX_TEXT),
        artist = artists.joinToString(", ") { it.name }.take(MAX_TEXT),
        album = album?.name?.takeIf(String::isNotBlank)?.take(MAX_TEXT),
        duration = duration?.coerceAtLeast(0) ?: 0,
        artworkUrl = thumbnail?.takeIf { it.startsWith("http") && it.length <= MAX_URL },
        year = year,
    )

internal fun ServerSong.toSongItem(): SongItem =
    SongItem(
        id = id,
        title = title,
        thumbnail = artworkUrl,
        artists = listOf(ArtistTiny(null, artist)).filter { it.name.isNotBlank() },
        album = album?.let { AlbumTiny(null, it) },
        duration = duration.takeIf { it > 0 },
        year = year,
    )

/** The parts of the music database that sync reads and changes. */
class SyncLibrary(
    private val database: MusicDatabase,
) {
    private val dao get() = database.dao()

    /** Emits when playlists or plays may have changed here. */
    val changes: Flow<Any> =
        combine(dao.allPlaylists(), dao.playlistSongMapCount(), dao.eventCount()) { playlists, songs, plays ->
            Triple(playlists.map { Triple(it.id, it.name, it.lastUpdateTime) }, songs, plays)
        }.distinctUntilChanged()

    suspend fun playlists(): List<LocalPlaylist> =
        dao
            .allPlaylists()
            .first()
            .filter { it.browseId == null && it.isLocal && it.isEditable && it.id !in builtInPlaylists }
            .map { playlist ->
                val songs = dao.playlistSongs(playlist.id).first().map { it.song.toSongItem() }
                LocalPlaylist(playlist.id, playlist.name, songs.filter(SongItem::canSync))
            }

    suspend fun createPlaylist(
        name: String,
        coverUrl: String?,
    ): String {
        val playlist = PlaylistEntity(name = name, isLocal = true, thumbnailUrl = coverUrl)
        dao.insert(playlist)
        return playlist.id
    }

    /** Songs already known here, such as ones from the history. */
    suspend fun addKnownSongs(
        playlistId: String,
        songIds: List<String>,
    ) = database.withDatabaseTransaction {
        var position = dao.nextPlaylistPosition(playlistId)
        songIds.forEach { dao.insert(PlaylistSongMap(playlistId = playlistId, songId = it, position = position++)) }
    }

    suspend fun mostPlayedSongs(limit: Int): List<String> =
        dao
            .mostPlayedSongs(0, limit * 2)
            .first()
            .map { it.toSongItem() }
            .filter(SongItem::canSync)
            .take(limit)
            .map(SongItem::id)

    suspend fun renamePlaylist(
        id: String,
        name: String,
    ) {
        val playlist = dao.findPlaylistEntity(id) ?: return
        dao.update(playlist.copy(name = name))
        PlaylistChanges.notifyChanged(id)
    }

    suspend fun deletePlaylist(id: String) {
        val playlist = dao.findPlaylistEntity(id) ?: return
        database.withDatabaseTransaction {
            dao.clearPlaylist(id)
            dao.delete(playlist)
            dao.deleteMixingTransitions(mixingPlaylistKey(id))
        }
        PlaylistChanges.notifyChanged(id)
    }

    suspend fun changePlaylistSongs(
        id: String,
        added: List<ServerPlaylistSong>,
        removedIds: Set<String>,
    ) {
        if (added.isEmpty() && removedIds.isEmpty()) return
        database.withDatabaseTransaction {
            val playlist = dao.findPlaylistEntity(id) ?: return@withDatabaseTransaction
            saveNewSongs(added.map(ServerPlaylistSong::track))
            val present = dao.playlistSongMaps(id, Int.MIN_VALUE)
            val removed = present.filter { it.songId in removedIds }
            dao.deletePlaylistMappings(id, removed.map(PlaylistSongMap::id))
            val presentIds = present.mapTo(hashSetOf(), PlaylistSongMap::songId)
            var position = dao.nextPlaylistPosition(id)
            added.map { it.track.id }.distinct().filter { it !in presentIds }.forEach { songId ->
                dao.insert(PlaylistSongMap(playlistId = id, songId = songId, position = position++))
            }
            dao.update(
                playlist.copy(
                    remoteSongCount = dao.playlistSongMaps(id, Int.MIN_VALUE).size,
                    lastUpdateTime = Clock.System.now().toLocalDateTime(TimeZone.UTC),
                ),
            )
        }
        PlaylistChanges.notifyChanged(id)
    }

    suspend fun followedArtists(): Map<String, String> =
        dao
            .artistsBookmarkedByCreateDateAsc()
            .first()
            .map { it.artist }
            .filter { !it.isLocal && canSyncArtist(it.id) }
            .associate { it.id to it.name }

    suspend fun setFollowed(
        artistId: String,
        name: String?,
        followed: Boolean,
    ) = database.withDatabaseTransaction {
        val artist = dao.getArtistById(artistId) ?: ArtistEntity(id = artistId, name = name ?: return@withDatabaseTransaction)
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)
        dao.upsert(artist.copy(bookmarkedAt = if (followed) artist.bookmarkedAt ?: now else null))
    }

    suspend fun artistName(id: String): String? = dao.getArtistById(id)?.name

    suspend fun newestEventId(): Long = dao.newestEventId()

    suspend fun playsAfter(
        eventId: Long,
        limit: Int,
    ): List<LocalPlay> {
        val events = dao.localEventsAfter(eventId, limit)
        val songs = dao.getSongsByIds(events.map { it.songId }.distinct()).associateBy { it.id }
        return events.map { LocalPlay(it.id, songs[it.songId]?.toSongItem(), it.timestamp.toInstant(TimeZone.UTC)) }
    }

    /** Adds a play from another device, unless this computer has that play already. */
    suspend fun addPlay(
        song: ServerSong,
        playedAt: Instant,
    ) {
        val from = (playedAt - 2.seconds).toLocalDateTime(TimeZone.UTC)
        val to = (playedAt + 2.seconds).toLocalDateTime(TimeZone.UTC)
        if (dao.hasEventBetween(song.id, from, to)) return
        val stored = dao.getSongById(song.id)?.toSongItem()
        val playedAtMs = playedAt.toEpochMilliseconds()
        database.recordHistoryPlay(
            stored ?: song.toSongItem(),
            playedAtMs,
            source = SOURCE,
            utcOffsetMinutes = localUtcOffsetMinutes(playedAtMs),
        )
    }

    // Songs known here keep their own details, which are richer than the server's.
    private suspend fun saveNewSongs(songs: List<ServerSong>) {
        val distinct = songs.distinctBy(ServerSong::id)
        val known = dao.getSongsByIds(distinct.map(ServerSong::id)).mapTo(hashSetOf()) { it.id }
        val new = distinct.filter { it.id !in known }
        if (new.isNotEmpty()) dao.upsertHistorySongs(new.map(ServerSong::toSongItem))
    }
}

/** Artists without a YouTube channel only have an id that means something on this computer. */
internal fun canSyncArtist(id: String): Boolean = !id.startsWith("LH:") && !id.startsWith("LA")
