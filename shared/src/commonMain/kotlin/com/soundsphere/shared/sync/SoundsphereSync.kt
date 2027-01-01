package com.soundsphere.shared.sync

import androidx.compose.runtime.snapshotFlow
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.state.SongLikeState
import com.metrolist.shared.state.onArtistSubscriptionChangedByUser
import com.metrolist.shared.youtube.logging.YtLogger
import com.soundsphere.shared.account.HTTP_UNAUTHORIZED
import com.soundsphere.shared.account.ServerPlaylistSong
import com.soundsphere.shared.account.SharedPlaylist
import com.soundsphere.shared.account.SoundsphereAccount
import com.soundsphere.shared.account.SoundsphereApiException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlinx.serialization.json.Json

private const val TAG = "SoundsphereSync"

/** Changes made here are sent after this pause, so a series of them becomes one sync. */
private val changePause = 5.seconds

/** Changes made elsewhere arrive after at most this long. */
private val syncInterval = 15.minutes
private val offlineInterval = 1.minutes
private val failedInterval = 5.minutes

/** At least this long between syncs that nobody asked for. */
private val shortestInterval = 20.seconds

class NotSignedInException : Exception()

enum class SyncProblem { OFFLINE, ACCOUNT_FULL, FAILED }

data class SyncStatus(
    val running: Boolean = false,
    val lastSyncedAt: Long? = null,
    val problem: SyncProblem? = null,
)

/** Keeps the library here and in the signed-in Soundsphere account the same while the app runs. */
@OptIn(FlowPreview::class)
class SoundsphereSync(
    database: MusicDatabase,
    private val store: SyncStateStore,
    private val scope: CoroutineScope,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val library = SyncLibrary(database)
    private val states = MutableStateFlow(load())
    private val lock = Mutex()
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val changesHere = Channel<Unit>(Channel.CONFLATED)
    private val _status = MutableStateFlow(SyncStatus())
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    fun start() {
        SongLikeState.onLikesChangedByUser = { ids, liked ->
            changedHere { it.copy(likes = it.likes.changedHere(ids, liked)) }
        }
        onArtistSubscriptionChangedByUser = { id, subscribed ->
            changedHere { it.copy(artists = it.artists.changedHere(listOf(id), subscribed)) }
        }
        showAccount(SoundsphereAccount.profile?.id)
        scope.launch(Dispatchers.IO) {
            states.drop(1).collect { save(it) }
        }
        scope.launch {
            snapshotFlow { SoundsphereAccount.signIns }.drop(1).collect {
                SoundsphereAccount.profile?.id?.let { userId -> update(userId) { it.copy(joining = true) } }
                syncNow()
            }
        }
        scope.launch(Dispatchers.IO) {
            merge(library.changes, states.map { state -> state.accounts.mapValues { it.value.likes.changes to it.value.artists.changes } })
                .distinctUntilChanged()
                .drop(1)
                .debounce(changePause)
                .collect { changesHere.trySend(Unit) }
        }
        scope.launch(Dispatchers.IO) {
            snapshotFlow { SoundsphereAccount.profile?.id }.collectLatest { userId ->
                showAccount(userId)
                while (userId != null) {
                    sync(userId)
                    waitForNextSync()
                }
            }
        }
    }

    fun syncNow() {
        requests.trySend(Unit)
    }

    private suspend fun waitForNextSync() {
        val interval =
            when (_status.value.problem) {
                SyncProblem.OFFLINE -> offlineInterval
                SyncProblem.FAILED -> failedInterval
                SyncProblem.ACCOUNT_FULL, null -> syncInterval
            }
        val asked = withTimeoutOrNull(shortestInterval) { requests.receive() }
        if (asked != null) return
        withTimeoutOrNull(interval - shortestInterval) {
            select {
                requests.onReceive {}
                changesHere.onReceive {}
            }
        }
    }

    private suspend fun sync(userId: String) {
        val token = SoundsphereAccount.token ?: return
        _status.update { it.copy(running = true) }
        val problem =
            try {
                val result =
                    lock.withLock {
                        AccountSync(SoundsphereAccount.api, token, userId, library, AppLikedSongs, accountAccess(userId)).run()
                    }
                update(userId) { it.copy(lastSyncedAt = Clock.System.now().toEpochMilliseconds()) }
                SyncProblem.ACCOUNT_FULL.takeIf { result.accountFull }
            } catch (e: CancellationException) {
                _status.update { it.copy(running = false) }
                throw e
            } catch (e: IOException) {
                SyncProblem.OFFLINE
            } catch (e: Exception) {
                YtLogger.e(TAG, "Sync failed", e)
                if (e is SoundsphereApiException && e.status == HTTP_UNAUTHORIZED) SoundsphereAccount.sessionRefused(token)
                SyncProblem.FAILED
            }
        _status.value = SyncStatus(lastSyncedAt = stateOf(userId).lastSyncedAt, problem = problem)
    }

    /** The Blend that a playlist here belongs to, or null while it isn't one. */
    fun blend(localId: String): Flow<SyncedPlaylist?> =
        combine(states, snapshotFlow { SoundsphereAccount.profile?.id }) { state, userId ->
            state.accounts[userId]
                ?.playlists
                ?.values
                ?.firstOrNull { it.isBlend && it.localId == localId }
        }.distinctUntilChanged()

    /** The id here of a playlist the server calls [serverId], once it has arrived. */
    fun localPlaylistId(serverId: String): String? = SoundsphereAccount.profile?.id?.let { stateOf(it).playlists[serverId]?.localId }

    /** Runs [action] between syncs, then syncs its result. Throws [NotSignedInException] without an account. */
    suspend fun <T> changeBlends(action: suspend Blends.() -> T): T {
        val result = blends { lock.withLock { action() } }
        syncNow()
        return result
    }

    /** For questions to the server that change nothing here. */
    suspend fun <T> blends(action: suspend Blends.() -> T): T {
        val userId = SoundsphereAccount.profile?.id ?: throw NotSignedInException()
        val token = SoundsphereAccount.token ?: throw NotSignedInException()
        return withContext(Dispatchers.IO) {
            try {
                Blends(SoundsphereAccount.api, token, userId, library, accountAccess(userId)).action()
            } catch (e: SoundsphereApiException) {
                if (e.status == HTTP_UNAUTHORIZED) SoundsphereAccount.sessionRefused(token)
                throw e
            }
        }
    }

    /** Joins a Blend and returns its id here once its songs have arrived. */
    suspend fun joinBlend(
        shared: SharedPlaylist,
        shareToken: String,
    ): String? {
        blends { lock.withLock { join(shared, shareToken) } }
        SoundsphereAccount.profile?.id?.let { sync(it) }
        return blends { localId(shared.id) }
    }

    /** Saves a copy of a shared playlist that isn't a Blend. Works without an account. */
    suspend fun saveCopy(shared: SharedPlaylist): String = savePlaylist(shared.name, shared.tracks.sortedBy { it.position }, shared.coverUrl)

    /** Makes a playlist here; it syncs like any other. Returns its id. */
    suspend fun savePlaylist(
        name: String,
        songs: List<ServerPlaylistSong>,
        coverUrl: String? = null,
    ): String =
        withContext(Dispatchers.IO) {
            val localId = library.createPlaylist(name, coverUrl)
            library.changePlaylistSongs(localId, songs, emptySet())
            localId
        }

    private fun accountAccess(userId: String) =
        object : AccountStateAccess {
            override val state get() = stateOf(userId)

            override fun update(change: (AccountSyncState) -> AccountSyncState) = update(userId, change)
        }

    private fun changedHere(change: (AccountSyncState) -> AccountSyncState) {
        SoundsphereAccount.profile?.id?.let { update(it, change) }
    }

    private fun stateOf(userId: String): AccountSyncState = states.value.accounts[userId] ?: AccountSyncState()

    private fun update(
        userId: String,
        change: (AccountSyncState) -> AccountSyncState,
    ) {
        states.update { it.copy(accounts = it.accounts + (userId to change(it.accounts[userId] ?: AccountSyncState()))) }
        if (SoundsphereAccount.profile?.id == userId) SongLikeState.accountLikeIds = stateOf(userId).likes.expected
    }

    private fun showAccount(userId: String?) {
        SongLikeState.accountLikeIds = userId?.let { stateOf(it).likes.expected }.orEmpty()
        _status.value = SyncStatus(lastSyncedAt = userId?.let { stateOf(it).lastSyncedAt })
    }

    // Starting over is safe: the first sync only adds.
    private fun load(): SyncState =
        try {
            store.read()?.let { json.decodeFromString(SyncState.serializer(), it) }
        } catch (e: Exception) {
            YtLogger.e(TAG, "Sync state is unreadable, starting over", e)
            null
        } ?: SyncState()

    private fun save(state: SyncState) {
        try {
            store.write(json.encodeToString(SyncState.serializer(), state))
        } catch (e: IOException) {
            YtLogger.e(TAG, "Couldn't save the sync state", e)
        }
    }
}
