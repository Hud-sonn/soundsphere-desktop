package com.soundsphere.shared.sync

import kotlinx.serialization.Serializable

/** A playlist that exists both here and on the server, as both sides last agreed on it. */
@Serializable
data class SyncedPlaylist(
    val localId: String,
    val name: String,
    val songs: Set<String> = emptySet(),
    val isBlend: Boolean = false,
    /** For a Blend: user id of who added a song, by song id. */
    val addedBy: Map<String, String> = emptyMap(),
)

/**
 * A list that YouTube's own sync also changes here, such as likes. Only what someone did here is
 * sent, so YouTube dropping or restoring an item never changes the Soundsphere account.
 */
@Serializable
data class SyncedList(
    /** What the server had after the last sync. */
    val agreed: Set<String> = emptySet(),
    /** Added (true) or removed (false) here, and not on the server yet. */
    val changes: Map<String, Boolean> = emptyMap(),
) {
    /** What the account holds once the waiting changes have been sent. */
    val expected: Set<String> get() = agreed + changes.filterValues { it }.keys - changes.filterValues { !it }.keys

    fun changedHere(
        ids: Collection<String>,
        added: Boolean,
    ): SyncedList = copy(changes = changes + ids.associateWith { added })

    /** [id] now is on the server ([added]) or gone from it. A newer change made meanwhile stays waiting. */
    fun sent(
        id: String,
        added: Boolean,
    ): SyncedList =
        copy(
            agreed = if (added) agreed + id else agreed - id,
            changes = if (changes[id] == added) changes - id else changes,
        )

    /** Takes over what the server has now, and drops changes it already knows about. */
    fun received(server: Set<String>): SyncedList =
        copy(
            agreed = if (looksLost(agreed, server)) agreed else server,
            changes = changes.filter { (id, added) -> (id in server) != added },
        )

    fun toAddHere(
        here: Set<String>,
        server: Set<String>,
    ): Set<String> = server - here - agreed - changes.keys

    fun toRemoveHere(
        here: Set<String>,
        server: Set<String>,
    ): Set<String> = (removedOnServer(agreed, server) intersect here) - changes.keys
}

/**
 * What this computer and the server agreed on after the last sync, for one account.
 *
 * Something that was agreed on and is now missing on one side was removed there; something that
 * was never agreed on is new. That is enough to sync changes made while offline.
 */
@Serializable
data class AccountSyncState(
    /**
     * True until the first sync after signing in. That one only adds: music removed while signed
     * out comes back instead of being deleted everywhere.
     */
    val joining: Boolean = true,
    val likes: SyncedList = SyncedList(),
    val artists: SyncedList = SyncedList(),
    /** By server id. */
    val playlists: Map<String, SyncedPlaylist> = emptyMap(),
    /** Server ids of playlists deleted here that the server keeps, such as someone else's Blend. */
    val hiddenPlaylists: Set<String> = emptySet(),
    /** Plays on the server that this computer has already handled. */
    val history: Set<String> = emptySet(),
    /** Id of the newest local play already handled; null before the first sync. */
    val lastEventId: Long? = null,
    val lastSyncedAt: Long? = null,
)

@Serializable
data class SyncState(
    /** By Soundsphere user id. */
    val accounts: Map<String, AccountSyncState> = emptyMap(),
)

/** Where [SyncState] is kept. It belongs to the music database and has to be cleared when that is replaced. */
interface SyncStateStore {
    fun read(): String?

    fun write(json: String)
}

/** What has to change on each side to bring them together again. */
data class SetChanges(
    val addToServer: Set<String>,
    val removeFromServer: Set<String>,
    val addHere: Set<String>,
    val removeHere: Set<String>,
)

/** An empty answer after more than this many items is more likely a fault than a clean-out. */
private const val MAX_REMOVED_AT_ONCE = 10

private fun looksLost(
    before: Set<String>,
    now: Set<String>,
): Boolean = now.isEmpty() && before.size > MAX_REMOVED_AT_ONCE

fun removedOnServer(
    agreed: Set<String>,
    server: Set<String>,
): Set<String> = if (looksLost(agreed, server)) emptySet() else agreed - server

fun compareSets(
    agreed: Set<String>,
    here: Set<String>,
    server: Set<String>,
): SetChanges {
    val removedThere = removedOnServer(agreed, server)
    val removedHere = if (looksLost(agreed, here)) emptySet() else agreed - here
    return SetChanges(
        addToServer = here - server - removedThere,
        removeFromServer = removedHere intersect server,
        addHere = server - here - removedHere,
        removeHere = removedThere intersect here,
    )
}

/** Forgets agreed playlists and playlist songs that aren't here, so they are added again instead of removed on the server. */
fun Map<String, SyncedPlaylist>.keepingOnlyWhatIsHere(songsHere: Map<String, Set<String>>): Map<String, SyncedPlaylist> =
    filterValues { it.localId in songsHere }
        .mapValues { (_, playlist) -> playlist.copy(songs = playlist.songs intersect songsHere.getValue(playlist.localId)) }
