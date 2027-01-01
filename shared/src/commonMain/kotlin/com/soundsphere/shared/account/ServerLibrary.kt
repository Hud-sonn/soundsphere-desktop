package com.soundsphere.shared.account

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.time.Instant

@Serializable
data class ServerSong(
    val id: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String? = null,
    /** In seconds; 0 when unknown. */
    val duration: Long = 0,
    @SerialName("artwork_url") val artworkUrl: String? = null,
    val source: String = "youtube",
    val genre: String? = null,
    val year: Int? = null,
)

@Serializable
data class ServerLike(
    val track: ServerSong,
)

@Serializable
internal data class ServerLikes(
    val tracks: List<ServerLike>,
)

@Serializable
data class ServerArtist(
    val id: String,
    val name: String? = null,
)

@Serializable
internal data class ServerArtists(
    val artists: List<ServerArtist>,
)

@Serializable
data class ServerPlaylistSong(
    val track: ServerSong,
    val position: Int = 0,
    /** Who added it, in a Blend. */
    @SerialName("added_by_user_id") val addedByUserId: String? = null,
)

@Serializable
data class ServerPlaylist(
    val id: String,
    val name: String,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("is_collaborative") val isBlend: Boolean = false,
    val tracks: List<ServerPlaylistSong> = emptyList(),
)

/** What anyone with the link can see of a shared playlist or Blend. */
@Serializable
data class SharedPlaylist(
    val id: String,
    val name: String,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("is_collaborative") val isBlend: Boolean = false,
    @SerialName("member_count") val memberCount: Int = 1,
    val tracks: List<ServerPlaylistSong> = emptyList(),
    val owner: SharedPlaylistOwner = SharedPlaylistOwner(),
)

@Serializable
data class SharedPlaylistOwner(
    val username: String = "",
)

@Serializable
data class BlendMember(
    @SerialName("user_id") val userId: String,
    val username: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("is_owner") val isOwner: Boolean = false,
    @SerialName("is_self") val isSelf: Boolean = false,
)

@Serializable
internal data class BlendMembers(
    val collaborators: List<BlendMember>,
)

@Serializable
internal data class ShareToken(
    @SerialName("share_token") val token: String,
)

@Serializable
internal data class ServerPlaylistSongs(
    val tracks: List<ServerPlaylistSong>,
)

@Serializable
internal data class ServerAddedSongs(
    @SerialName("over_limit") val overLimit: Int = 0,
)

@Serializable
data class ServerNotification(
    val id: String,
    val title: String = "",
    val body: String = "",
    val read: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
    private val data: JsonObject? = null,
) {
    /** The server's id of the Blend it is about. */
    val playlistId: String? get() = (data?.get("playlist_id") as? JsonPrimitive)?.contentOrNull

    val sentAt: Long? get() = createdAt?.let { Instant.parseOrNull(it) }?.toEpochMilliseconds()
}

@Serializable
internal data class ServerNotifications(
    val notifications: List<ServerNotification> = emptyList(),
)

@Serializable
data class ServerPlay(
    val track: ServerSong,
    /** ISO 8601, in UTC. */
    @SerialName("played_at") val playedAt: String,
)

@Serializable
internal data class ServerHistory(
    val history: List<ServerPlay>,
)

@Serializable
internal data class GeneratedPlaylist(
    val tracks: List<ServerSong> = emptyList(),
)

@Serializable
internal data class ArtistReleases(
    val releases: List<ArtistRelease> = emptyList(),
)

/** A release by a followed artist. It comes from a music store, so it has no YouTube address. */
@Serializable
data class ArtistRelease(
    @SerialName("artist_name") val artist: String = "",
    val title: String = "",
    val source: String = "",
    @SerialName("source_id") val sourceId: String = "",
    @SerialName("release_date") val date: String? = null,
    val artwork: String? = null,
)
