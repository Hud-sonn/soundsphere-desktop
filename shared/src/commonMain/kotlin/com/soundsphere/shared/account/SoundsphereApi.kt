package com.soundsphere.shared.account

import com.metrolist.shared.network.createHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import kotlin.concurrent.Volatile
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

private const val AI_CONSENT_SETTING = "ai_playlist_consent"

@Serializable
data class SoundsphereProfile(
    val id: String,
    val email: String,
    val username: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

@Serializable
data class SoundsphereSession(
    val token: String,
    val user: SoundsphereProfile,
)

/** The server answered with an error. [detail] is its own explanation, when it gave one. */
class SoundsphereApiException(
    val status: Int,
    val detail: String?,
) : Exception("HTTP $status")

/** Talks to the Soundsphere server, trying its second address when the first can't be reached. */
class SoundsphereApi(
    private val baseUrls: List<String>,
    private val client: HttpClient = createHttpClient(),
) {
    @Volatile
    private var lastReached: String? = null

    private val json =
        Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            encodeDefaults = true
        }

    suspend fun login(
        email: String,
        password: String,
    ): SoundsphereSession = json.decodeFromString(post("/auth/login", mapOf("email" to email, "password" to password)))

    suspend fun register(
        email: String,
        password: String,
        username: String,
    ) {
        post("/auth/register", mapOf("email" to email, "password" to password, "username" to username))
    }

    suspend fun verify(
        email: String,
        code: String,
    ): SoundsphereSession = json.decodeFromString(post("/auth/verify", mapOf("email" to email, "otp" to code)))

    suspend fun resendCode(email: String) {
        post("/auth/resend-otp", mapOf("email" to email))
    }

    suspend fun forgotPassword(email: String) {
        post("/auth/forgot-password", mapOf("email" to email))
    }

    suspend fun resetPassword(
        email: String,
        code: String,
        newPassword: String,
    ) {
        post("/auth/reset-password", mapOf("email" to email, "otp" to code, "new_password" to newPassword))
    }

    suspend fun profile(token: String): SoundsphereProfile =
        json.decodeFromString(call("/auth/me", HttpMethod.Get) { header(HttpHeaders.Authorization, "Bearer $token") })

    suspend fun refresh(token: String): SoundsphereSession =
        json.decodeFromString(call("/auth/refresh", HttpMethod.Post) { header(HttpHeaders.Authorization, "Bearer $token") })

    // ===== Library =====

    suspend fun likes(token: String): List<ServerLike> = json.decodeFromString<ServerLikes>(get("/user/liked", token)).tracks

    suspend fun like(
        token: String,
        song: ServerSong,
    ) {
        send(HttpMethod.Post, "/user/liked/${song.id.encodeURLPathPart()}", token, json.encodeToString(song))
    }

    suspend fun unlike(
        token: String,
        songId: String,
    ) {
        send(HttpMethod.Delete, "/user/liked/${songId.encodeURLPathPart()}", token)
    }

    suspend fun followedArtists(token: String): List<ServerArtist> =
        json.decodeFromString<ServerArtists>(get("/user/follows", token)).artists

    suspend fun follow(
        token: String,
        artistId: String,
        name: String,
    ) {
        val body = JsonObject(mapOf("artist_name" to JsonPrimitive(name))).toString()
        send(HttpMethod.Post, "/user/follows/${artistId.encodeURLPathPart()}", token, body)
    }

    suspend fun unfollow(
        token: String,
        artistId: String,
    ) {
        send(HttpMethod.Delete, "/user/follows/${artistId.encodeURLPathPart()}", token)
    }

    suspend fun playlists(token: String): List<ServerPlaylist> = json.decodeFromString(get("/user/playlists", token))

    suspend fun createPlaylist(
        token: String,
        name: String,
        isBlend: Boolean = false,
    ): ServerPlaylist {
        val body = JsonObject(mapOf("name" to JsonPrimitive(name), "is_collaborative" to JsonPrimitive(isBlend))).toString()
        return json.decodeFromString(send(HttpMethod.Post, "/user/playlists", token, body))
    }

    suspend fun renamePlaylist(
        token: String,
        playlistId: String,
        name: String,
    ) {
        val body = JsonObject(mapOf("name" to JsonPrimitive(name))).toString()
        send(HttpMethod.Put, "/user/playlists/${playlistId.encodeURLPathPart()}", token, body)
    }

    suspend fun deletePlaylist(
        token: String,
        playlistId: String,
    ) {
        send(HttpMethod.Delete, "/user/playlists/${playlistId.encodeURLPathPart()}", token)
    }

    /** Returns how many songs didn't fit any more. */
    suspend fun addPlaylistSongs(
        token: String,
        playlistId: String,
        songs: List<ServerPlaylistSong>,
    ): Int {
        val body = json.encodeToString(ServerPlaylistSongs(songs))
        val answer = send(HttpMethod.Post, "/user/playlists/${playlistId.encodeURLPathPart()}/tracks/bulk", token, body)
        return json.decodeFromString<ServerAddedSongs>(answer).overLimit
    }

    suspend fun removePlaylistSong(
        token: String,
        playlistId: String,
        songId: String,
    ) {
        send(HttpMethod.Delete, "/user/playlists/${playlistId.encodeURLPathPart()}/tracks/${songId.encodeURLPathPart()}", token)
    }

    // ===== Blend =====

    suspend fun makeBlend(
        token: String,
        playlistId: String,
    ) {
        val body = JsonObject(mapOf("is_collaborative" to JsonPrimitive(true))).toString()
        send(HttpMethod.Put, "/user/playlists/${playlistId.encodeURLPathPart()}", token, body)
    }

    suspend fun shareToken(
        token: String,
        playlistId: String,
    ): String {
        val answer = send(HttpMethod.Post, "/user/playlists/${playlistId.encodeURLPathPart()}/share", token)
        return json.decodeFromString<ShareToken>(answer).token
    }

    suspend fun blendMembers(
        token: String,
        playlistId: String,
    ): List<BlendMember> =
        json.decodeFromString<BlendMembers>(get("/user/playlists/${playlistId.encodeURLPathPart()}/collaborators", token)).collaborators

    suspend fun removeBlendMember(
        token: String,
        playlistId: String,
        userId: String,
    ) {
        val path = "/user/playlists/${playlistId.encodeURLPathPart()}/collaborators/${userId.encodeURLPathPart()}"
        send(HttpMethod.Delete, path, token)
    }

    suspend fun sharedPlaylist(shareToken: String): SharedPlaylist =
        json.decodeFromString(call("/share/playlists/${shareToken.encodeURLPathPart()}", HttpMethod.Get) {})

    suspend fun joinBlend(
        token: String,
        shareToken: String,
    ) {
        send(HttpMethod.Post, "/share/playlists/${shareToken.encodeURLPathPart()}/join", token)
    }

    /** News about the user's Blends, newest first. */
    suspend fun notifications(token: String): List<ServerNotification> =
        json.decodeFromString<ServerNotifications>(get("/user/notifications", token)).notifications

    suspend fun markNotificationRead(
        token: String,
        id: String,
    ) {
        send(HttpMethod.Put, "/user/notifications/${id.encodeURLPathPart()}/read", token)
    }

    suspend fun history(token: String): List<ServerPlay> = json.decodeFromString<ServerHistory>(get("/user/history", token)).history

    suspend fun addPlay(
        token: String,
        play: ServerPlay,
    ) {
        send(HttpMethod.Post, "/user/history", token, json.encodeToString(play))
    }

    // ===== AI playlists =====

    suspend fun agreedToAiPlaylists(token: String): Boolean =
        (settings(token)[AI_CONSENT_SETTING] as? JsonPrimitive)?.booleanOrNull == true

    suspend fun agreeToAiPlaylists(token: String) {
        // The server replaces all settings at once, and the phone keeps its own in there too.
        val settings = JsonObject(settings(token) + (AI_CONSENT_SETTING to JsonPrimitive(true)))
        send(HttpMethod.Put, "/user/settings", token, JsonObject(mapOf("settings" to settings)).toString())
    }

    private suspend fun settings(token: String): JsonObject =
        (json.parseToJsonElement(get("/user/settings", token)) as? JsonObject)?.get("settings") as? JsonObject ?: JsonObject(emptyMap())

    /** Takes up to a minute or two. Every answer counts towards the daily limit, so it is asked only once. */
    suspend fun generatePlaylist(
        token: String,
        prompt: String,
    ): List<ServerSong> {
        val body = JsonObject(mapOf("prompt" to JsonPrimitive(prompt))).toString()
        val answer = send(HttpMethod.Post, "/ai/generate-playlist", token, body, onceWithin = 150.seconds)
        return json.decodeFromString<GeneratedPlaylist>(answer).tracks
    }

    /** New releases of the followed artists, newest first. */
    suspend fun releases(token: String): List<ArtistRelease> =
        json.decodeFromString<ArtistReleases>(get("/feed/releases", token)).releases

    private suspend fun get(
        path: String,
        token: String,
    ): String = send(HttpMethod.Get, path, token)

    private suspend fun send(
        method: HttpMethod,
        path: String,
        token: String,
        body: String? = null,
        onceWithin: Duration? = null,
    ): String =
        call(path, method, onceWithin) {
            header(HttpHeaders.Authorization, "Bearer $token")
            if (body != null) {
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }

    private suspend fun post(
        path: String,
        body: Map<String, String>,
    ): String =
        call(path, HttpMethod.Post) {
            contentType(ContentType.Application.Json)
            setBody(JsonObject(body.mapValues { JsonPrimitive(it.value) }).toString())
        }

    private suspend fun call(
        path: String,
        method: HttpMethod,
        onceWithin: Duration? = null,
        configure: HttpRequestBuilder.() -> Unit,
    ): String {
        var unreachable: IOException? = null
        val candidates = if (onceWithin == null) baseUrls else listOf(lastReached ?: baseUrls.first())
        for (baseUrl in candidates) {
            val response =
                try {
                    client.request(baseUrl + path) {
                        this.method = method
                        if (onceWithin != null) {
                            timeout {
                                requestTimeoutMillis = onceWithin.inWholeMilliseconds
                                socketTimeoutMillis = onceWithin.inWholeMilliseconds
                            }
                        }
                        configure()
                    }
                } catch (e: IOException) {
                    unreachable = e
                    continue
                }
            lastReached = baseUrl
            val text = response.bodyAsText()
            if (response.status.isSuccess()) return text
            throw SoundsphereApiException(response.status.value, errorDetail(text))
        }
        throw unreachable ?: IOException("No server address")
    }

    // Validation errors carry a list instead of a sentence, which isn't meant for people.
    private fun errorDetail(body: String): String? =
        runCatching { (json.parseToJsonElement(body) as? JsonObject)?.get("detail") as? JsonPrimitive }
            .getOrNull()
            ?.contentOrNull
            ?.takeIf(String::isNotBlank)
}
