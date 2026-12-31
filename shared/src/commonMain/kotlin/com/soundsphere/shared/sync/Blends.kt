package com.soundsphere.shared.sync

import com.soundsphere.shared.account.BlendMember
import com.soundsphere.shared.account.SharedPlaylist
import com.soundsphere.shared.account.SoundsphereApi
import com.soundsphere.shared.playlistInviteUrl

private const val SONGS_FROM_HISTORY = 25

/** How many people can join someone's Blend. */
const val MAX_BLEND_GUESTS = 10

/** Makes, joins and leaves Blends: playlists that several people add songs to. */
class Blends(
    private val api: SoundsphereApi,
    private val token: String,
    private val userId: String,
    private val library: SyncLibrary,
    private val account: AccountStateAccess,
) {
    /** Returns the id of the new playlist here. */
    suspend fun create(
        name: String,
        fromHistory: Boolean,
    ): String {
        val server = api.createPlaylist(token, name, isBlend = true)
        // The server returns the same playlist when a create is repeated quickly.
        account.state.playlists[server.id]?.let { return it.localId }
        val localId = library.createPlaylist(name, null)
        pair(server.id, SyncedPlaylist(localId, name, isBlend = true))
        if (fromHistory) library.addKnownSongs(localId, library.mostPlayedSongs(SONGS_FROM_HISTORY))
        return localId
    }

    suspend fun turnIntoBlend(localId: String) {
        val known = serverId(localId)
        if (known != null) {
            api.makeBlend(token, known)
            account.update { state ->
                val playlist = state.playlists[known] ?: return@update state
                state.copy(playlists = state.playlists + (known to playlist.copy(isBlend = true)))
            }
        } else {
            val name = library.playlists().first { it.id == localId }.name
            val created = api.createPlaylist(token, name, isBlend = true)
            pair(created.id, SyncedPlaylist(localId, name, isBlend = true))
        }
    }

    /** Joins, or finds the Blend again for someone who is already in it. The next sync brings its songs. */
    suspend fun join(
        shared: SharedPlaylist,
        shareToken: String,
    ) {
        if (shared.id in account.state.playlists) return
        api.joinBlend(token, shareToken)
        account.update { it.copy(hiddenPlaylists = it.hiddenPlaylists - shared.id) }
    }

    suspend fun members(localId: String): List<BlendMember> = api.blendMembers(token, requireServerId(localId))

    suspend fun inviteLink(localId: String): String = playlistInviteUrl(api.shareToken(token, requireServerId(localId)))

    suspend fun removeMember(
        localId: String,
        memberId: String,
    ) = api.removeBlendMember(token, requireServerId(localId), memberId)

    suspend fun leave(localId: String) {
        val serverId = requireServerId(localId)
        api.removeBlendMember(token, serverId, userId)
        account.update { it.copy(playlists = it.playlists - serverId) }
        library.deletePlaylist(localId)
    }

    fun localId(serverId: String): String? = account.state.playlists[serverId]?.localId

    private fun serverId(localId: String): String? =
        account.state.playlists.entries
            .firstOrNull { it.value.localId == localId }
            ?.key

    private fun requireServerId(localId: String): String = checkNotNull(serverId(localId)) { "The Blend isn't on the server" }

    private fun pair(
        serverId: String,
        playlist: SyncedPlaylist,
    ) = account.update { it.copy(playlists = it.playlists + (serverId to playlist)) }
}
