package com.soundsphere.shared.account

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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
)

@Serializable
data class ServerPlaylist(
    val id: String,
    val name: String,
    @SerialName("cover_url") val coverUrl: String? = null,
    val tracks: List<ServerPlaylistSong> = emptyList(),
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
data class ServerPlay(
    val track: ServerSong,
    /** ISO 8601, in UTC. */
    @SerialName("played_at") val playedAt: String,
)

@Serializable
internal data class ServerHistory(
    val history: List<ServerPlay>,
)
