package com.soundsphere.shared.sync

import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.getDesktopDatabaseBuilder
import com.metrolist.shared.db.recordHistoryPlay
import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import com.russhwolf.settings.MapSettings
import com.soundsphere.shared.account.ServerPlay
import com.soundsphere.shared.account.ServerPlaylist
import com.soundsphere.shared.account.ServerPlaylistSong
import com.soundsphere.shared.account.ServerSong
import com.soundsphere.shared.account.SoundsphereApi
import com.soundsphere.shared.account.SoundsphereApiException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val ME = "me"

class AccountSyncTest {
    private lateinit var path: Path
    private lateinit var database: MusicDatabase
    private lateinit var library: SyncLibrary
    private val server = FakeServer()
    private val liked = FakeLikedSongs()
    private val account = FakeAccountState()

    @BeforeTest
    fun setUp() {
        Settings.replaceSharedForTest(Settings(MapSettings()))
        path = Files.createTempFile("account-sync", ".db")
        Files.delete(path)
        database = getDesktopDatabaseBuilder(path.toFile()).build()
        library = SyncLibrary(database)
    }

    @AfterTest
    fun tearDown() {
        database.close()
        listOf("", "-wal", "-shm").forEach { Files.deleteIfExists(Path.of("$path$it")) }
        Settings.replaceSharedForTest(null)
    }

    private suspend fun sync() = AccountSync(server.api, "token", ME, library, liked, account).run()

    private suspend fun addPlaylist(
        name: String,
        vararg songs: String,
    ): String = library.createPlaylist(name, null).also { edit(it, add = songs.toList()) }

    private suspend fun edit(
        id: String,
        add: List<String> = emptyList(),
        remove: Set<String> = emptySet(),
    ) = library.changePlaylistSongs(id, add.map { ServerPlaylistSong(song(it)) }, remove)

    private suspend fun playlistsHere() = library.playlists().associate { it.name to it.songIds.toList() }

    private fun likeHere(
        id: String,
        added: Boolean,
    ) {
        liked.songs = if (added) listOf(song(id).toSongItem()) + liked.songs else liked.songs.filterNot { it.id == id }
        account.update { it.copy(likes = it.likes.changedHere(listOf(id), added)) }
    }

    @Test
    fun firstSyncCombinesBothSidesAndASecondOneChangesNothing() =
        runBlocking {
            liked.songs = listOf(song("a").toSongItem())
            server.likes += song("b")
            addPlaylist("Mine", "a")
            addPlaylist("Shared", "a", "b")
            server.addPlaylist("Shared", "b", "c")
            server.addPlaylist("Phone", "d")
            library.setFollowed("UC1", "One", true)
            server.artists["UC2"] = "Two"
            sync()

            val expected = mapOf("Mine" to setOf("a"), "Shared" to setOf("a", "b", "c"), "Phone" to setOf("d"))
            assertEquals(expected, playlistsHere().mapValues { it.value.toSet() })
            assertEquals(expected, server.playlistSongs().mapValues { it.value.toSet() })
            assertEquals(setOf("a", "b"), liked.ids)
            assertEquals(setOf("a", "b"), server.likes.map { it.id }.toSet())
            assertEquals(setOf("UC1", "UC2"), library.followedArtists().keys)
            assertEquals(setOf("UC1", "UC2"), server.artists.keys)

            server.writes = 0
            sync()
            assertEquals(0, server.writes)
            assertEquals(expected, playlistsHere().mapValues { it.value.toSet() })
        }

    @Test
    fun removalsAndRenamesTravelBothWays() =
        runBlocking {
            val here = addPlaylist("Mix", "a", "b", "c")
            val old = addPlaylist("Old", "a")
            server.addPlaylist("Gone", "x")
            likeHere("a", true)
            likeHere("b", true)
            library.setFollowed("UC1", "One", true)
            sync()

            edit(here, add = listOf("d"), remove = setOf("a"))
            library.deletePlaylist(old)
            likeHere("a", false)
            server.likes.removeAll { it.id == "b" }
            server.artists.clear()
            server.edit("Mix") { songs -> songs.filterNot { it.track.id == "b" } + ServerPlaylistSong(song("e"), 9) }
            server.playlists.removeAll { it.name == "Gone" }
            sync()

            assertEquals(mapOf("Mix" to setOf("c", "d", "e")), playlistsHere().mapValues { it.value.toSet() })
            assertEquals(mapOf("Mix" to setOf("c", "d", "e")), server.playlistSongs().mapValues { it.value.toSet() })
            assertEquals(emptySet(), liked.ids)
            assertTrue(server.likes.isEmpty())
            assertEquals(emptySet(), library.followedArtists().keys)

            library.renamePlaylist(here, "Mine now")
            sync()
            assertEquals(setOf("Mine now"), server.playlistSongs().keys)
            server.playlists[0] = server.playlists[0].copy(name = "Phone name")
            sync()
            assertEquals(setOf("Phone name"), playlistsHere().keys)
        }

    @Test
    fun songsAddedHereSurviveWhenThePhoneDeletesThePlaylist() =
        runBlocking {
            val id = addPlaylist("Mix", "a")
            sync()
            edit(id, add = listOf("b"))
            server.playlists.clear()
            sync()
            assertEquals(mapOf("Mix" to listOf("a", "b")), playlistsHere())
            assertEquals(mapOf("Mix" to listOf("a", "b")), server.playlistSongs())
        }

    @Test
    fun likesDroppedByYouTubeStayInTheAccount() =
        runBlocking {
            likeHere("a", true)
            sync()
            liked.songs = emptyList()
            sync()
            assertEquals(listOf("a"), server.likes.map { it.id })
        }

    @Test
    fun aSongUnlikedOnThePhoneIsNotSentBackWhenYouTubeStillHasIt() =
        runBlocking {
            likeHere("a", true)
            sync()
            server.likes.clear()
            sync()
            assertEquals(emptySet(), liked.ids)
            liked.songs = listOf(song("a").toSongItem())
            sync()
            assertTrue(server.likes.isEmpty())
        }

    @Test
    fun suddenlyEmptyAnswersRemoveNothing() =
        runBlocking {
            val songs = (1..12).map { "s$it" }
            songs.forEach { likeHere(it, true) }
            addPlaylist("Big", *songs.toTypedArray())
            sync()
            server.likes.clear()
            server.edit("Big") { emptyList() }
            sync()
            assertEquals(songs.toSet(), liked.ids)
            assertEquals(songs, playlistsHere().getValue("Big"))
        }

    @Test
    fun aReplacedDatabaseDoesNotEmptyTheAccount() =
        runBlocking {
            val id = addPlaylist("Mix", "a", "b")
            database.recordHistoryPlay(song("a").toSongItem(), 1_000_000)
            sync()
            val newest = library.newestEventId()
            library.deletePlaylist(id)
            account.update { it.copy(lastEventId = newest + 5) }
            sync()
            assertEquals(mapOf("Mix" to listOf("a", "b")), server.playlistSongs())
            assertEquals(mapOf("Mix" to listOf("a", "b")), playlistsHere())
        }

    @Test
    fun signingInAgainOnlyAdds() =
        runBlocking {
            val id = addPlaylist("Mix", "a", "b")
            addPlaylist("Other", "a")
            likeHere("a", true)
            sync()
            edit(id, remove = setOf("a"))
            library.deletePlaylist(library.playlists().first { it.name == "Other" }.id)
            liked.songs = emptyList()
            account.update { it.copy(joining = true) }
            sync()
            assertEquals(mapOf("Mix" to setOf("a", "b"), "Other" to setOf("a")), playlistsHere().mapValues { it.value.toSet() })
            assertEquals(setOf("a"), liked.ids)
        }

    @Test
    fun anInterruptedSyncCarriesOnWithoutDuplicates() =
        runBlocking {
            addPlaylist("Mix", "a", "b")
            addPlaylist("Two", "c")
            likeHere("a", true)
            for (allowed in 0..12) {
                server.writesLeft = allowed
                runCatching { sync() }.onFailure { assertTrue(it is SoundsphereApiException) }
            }
            server.writesLeft = null
            sync()
            assertEquals(mapOf("Mix" to listOf("a", "b"), "Two" to listOf("c")), server.playlistSongs())
            assertEquals(2, server.playlists.size)
            assertEquals(listOf("a"), server.likes.map { it.id })
        }

    @Test
    fun aRemovalThatCouldNotBeSentIsSentLater() =
        runBlocking {
            val id = addPlaylist("Mix", "a", "b", "c")
            sync()
            edit(id, remove = setOf("a", "b"))
            server.writesLeft = 1
            assertFailsWith<SoundsphereApiException> { sync() }
            server.writesLeft = null
            sync()
            assertEquals(mapOf("Mix" to listOf("c")), server.playlistSongs())
            assertEquals(mapOf("Mix" to listOf("c")), playlistsHere())
        }

    @Test
    fun aFullAccountKeepsTheRestHere() =
        runBlocking {
            server.maxLikes = 1
            server.maxPlaylists = 1
            addPlaylist("A", "a")
            addPlaylist("B", "b")
            likeHere("a", true)
            likeHere("b", true)
            assertTrue(sync().accountFull)
            assertEquals(setOf("a", "b"), liked.ids)
            assertEquals(setOf("A", "B"), playlistsHere().keys)
            assertEquals(1, server.likes.size)
            assertEquals(1, server.playlists.size)

            likeHere(server.likes.single().id, false)
            sync()
            assertEquals(liked.ids, server.likes.map { it.id }.toSet())
        }

    @Test
    fun playsTravelBothWaysOnce() =
        runBlocking {
            database.recordHistoryPlay(song("here").toSongItem(), 1_700_000_000_000)
            server.history += ServerPlay(song("phone"), "2024-01-02T03:04:05.123456+00:00")
            repeat(3) { sync() }
            assertEquals(listOf("here", "phone"), server.history.map { it.track.id }.sorted())
            assertEquals(2, database.dao().eventCount().first())
        }

    @Test
    fun deletingSomeoneElsesBlendLeavesIt() =
        runBlocking {
            joinedBlend("Theirs", "a")
            sync()
            library.deletePlaylist(library.playlists().single().id)
            repeat(2) { sync() }
            assertEquals(listOf(ME), server.left)
            assertEquals(mapOf("Theirs" to listOf("a")), server.playlistSongs())
            assertTrue(playlistsHere().isEmpty())
        }

    @Test
    fun aJoinedBlendNeverMergesWithAPlaylistOfTheSameName() =
        runBlocking {
            val mine = addPlaylist("Party", "private")
            sync()
            server.playlists.clear()
            account.update { AccountSyncState() }
            joinedBlend("Party", "a")
            sync()
            assertEquals(listOf("a"), server.playlists.first { it.isBlend }.tracks.map { it.track.id })
            assertEquals(setOf("private"), library.playlists().first { it.id == mine }.songIds)
            assertEquals(2, library.playlists().size)
        }

    @Test
    fun aNewBlendSendsItsSongsAndRemembersWhoAddedThem() =
        runBlocking {
            database.recordHistoryPlay(song("played").toSongItem(), 1_700_000_000_000, playTimeMs = 60_000)
            val id = blends().create("Ours", fromHistory = true)
            sync()
            val remote = server.playlists.single()
            assertTrue(remote.isBlend)
            assertEquals(listOf("played"), remote.tracks.map { it.track.id })
            assertEquals(mapOf("played" to ME), synced(id).addedBy)

            server.edit("Ours") { it + ServerPlaylistSong(song("theirs"), 5, addedByUserId = "friend") }
            sync()
            assertEquals(listOf("played", "theirs"), playlistsHere().getValue("Ours"))
            assertEquals("friend", synced(id).addedBy["theirs"])
        }

    @Test
    fun aPlaylistTurnsIntoABlendOnce() =
        runBlocking {
            val synced = addPlaylist("Synced", "a")
            sync()
            val new = addPlaylist("New", "b")
            blends().turnIntoBlend(synced)
            blends().turnIntoBlend(new)
            sync()
            assertEquals(mapOf("Synced" to listOf("a"), "New" to listOf("b")), server.playlistSongs())
            assertTrue(server.playlists.all { it.isBlend })
        }

    @Test
    fun leavingABlendRemovesItHereOnly() =
        runBlocking {
            joinedBlend("Theirs", "a")
            sync()
            blends().leave(library.playlists().single().id)
            sync()
            assertEquals(listOf(ME), server.left)
            assertTrue(playlistsHere().isEmpty())
            assertEquals(1, server.playlists.size)
        }

    private fun blends() = Blends(server.api, "token", ME, library, account)

    private fun synced(localId: String) =
        account.state.playlists.values
            .first { it.localId == localId }

    private fun joinedBlend(
        name: String,
        vararg songs: String,
    ): ServerPlaylist {
        val remote = server.addPlaylist(name, *songs).copy(isBlend = true)
        server.playlists[server.playlists.lastIndex] = remote
        server.notOwned += remote.id
        return remote
    }

    @Test
    fun songsKnownHereKeepTheirArtists() =
        runBlocking {
            val known =
                SongItem("a", "Title", null, listOf(ArtistTiny("UC1", "One"), ArtistTiny("UC2", "Two")), null, duration = 100)
            database.recordHistoryPlay(known, 1_700_000_000_000)
            server.addPlaylist("Phone", "a")
            server.history += ServerPlay(song("a"), "2024-01-02T03:04:05Z")
            sync()
            assertEquals(
                listOf("One", "Two"),
                library
                    .playlists()
                    .single()
                    .songs
                    .single()
                    .artists
                    .map { it.name },
            )
        }

    private fun song(id: String) = ServerSong(id = id, title = "Song $id", artist = "One, Two", duration = 100)

    private class FakeLikedSongs : LikedSongs {
        override var songs = emptyList<SongItem>()
        val ids get() = songs.map { it.id }.toSet()

        override fun apply(
            added: List<SongItem>,
            removedIds: Set<String>,
        ) {
            songs = added + songs.filterNot { it.id in removedIds }
        }
    }

    // Goes through JSON, as the saved file does.
    private class FakeAccountState : AccountStateAccess {
        private var saved = "{}"
        override val state get() = Json.decodeFromString(AccountSyncState.serializer(), saved)

        override fun update(change: (AccountSyncState) -> AccountSyncState) {
            saved = Json.encodeToString(AccountSyncState.serializer(), change(state))
        }
    }

    private class FakeServer {
        private val json = Json { encodeDefaults = true }
        val likes = mutableListOf<ServerSong>()
        val artists = mutableMapOf<String, String>()
        val playlists = mutableListOf<ServerPlaylist>()
        val history = mutableListOf<ServerPlay>()
        val notOwned = mutableSetOf<String>()
        val left = mutableListOf<String>()
        private val leftPlaylists = mutableSetOf<String>()
        var maxLikes = 2_000
        var maxPlaylists = 20
        var writes = 0
        var writesLeft: Int? = null
        private var nextId = 0

        fun addPlaylist(
            name: String,
            vararg songs: String,
        ): ServerPlaylist {
            val tracks = songs.mapIndexed { index, id -> ServerPlaylistSong(ServerSong(id, "Song $id", "One, Two"), index) }
            return ServerPlaylist("p${nextId++}", name, tracks = tracks).also(playlists::add)
        }

        fun edit(
            name: String,
            change: (List<ServerPlaylistSong>) -> List<ServerPlaylistSong>,
        ) {
            val index = playlists.indexOfFirst { it.name == name }
            playlists[index] = playlists[index].copy(tracks = change(playlists[index].tracks))
        }

        fun playlistSongs() = playlists.associate { list -> list.name to list.tracks.sortedBy { it.position }.map { it.track.id } }

        val api =
            SoundsphereApi(
                listOf("http://server"),
                HttpClient(
                    MockEngine { request ->
                        val body = request.body.toByteArray().decodeToString()
                        val path = request.url.encodedPath.split('/').drop(2)
                        val (status, answer) = answer(request.method, path, body)
                        respond(answer.toString(), HttpStatusCode.fromValue(status))
                    },
                ),
            )

        private fun answer(
            method: HttpMethod,
            path: List<String>,
            body: String,
        ): Pair<Int, JsonElement> {
            val ok = JsonObject(emptyMap())
            if (method != HttpMethod.Get) {
                if (writesLeft == 0) return 429 to ok
                writesLeft = writesLeft?.minus(1)
                writes++
            }
            val id = path.getOrNull(1)
            return when (path[0] to method) {
                "liked" to HttpMethod.Get -> {
                    200 to
                        buildJsonObject {
                            put("tracks", buildJsonArray { likes.forEach { add(buildJsonObject { put("track", json.encodeToJsonElement(it)) }) } })
                        }
                }

                "liked" to HttpMethod.Post -> {
                    if (likes.size >= maxLikes) return 409 to ok
                    likes += json.decodeFromString<ServerSong>(body)
                    200 to ok
                }

                "liked" to HttpMethod.Delete -> {
                    likes.removeAll { it.id == id }
                    200 to ok
                }

                "follows" to HttpMethod.Get -> {
                    200 to
                        buildJsonObject {
                            put(
                                "artists",
                                buildJsonArray {
                                    artists.forEach { (id, name) ->
                                        add(
                                            buildJsonObject {
                                                put("id", id)
                                                put("name", name)
                                            },
                                        )
                                    }
                                },
                            )
                        }
                }

                "follows" to HttpMethod.Post -> {
                    artists[id!!] = json.parseToJsonElement(body).jsonObject["artist_name"]!!.jsonPrimitive.content
                    200 to ok
                }

                "follows" to HttpMethod.Delete -> {
                    artists.remove(id)
                    200 to ok
                }

                "history" to HttpMethod.Get -> {
                    200 to buildJsonObject { put("history", json.encodeToJsonElement(history.sortedByDescending { it.playedAt })) }
                }

                "history" to HttpMethod.Post -> {
                    history += json.decodeFromString<ServerPlay>(body)
                    200 to ok
                }

                else -> {
                    playlistAnswer(method, path, body)
                }
            }
        }

        private fun playlistAnswer(
            method: HttpMethod,
            path: List<String>,
            body: String,
        ): Pair<Int, JsonElement> {
            val ok = JsonObject(emptyMap())
            if (method == HttpMethod.Get) return 200 to json.encodeToJsonElement(playlists.filterNot { it.id in leftPlaylists })
            val name = { json.parseToJsonElement(body).jsonObject["name"]!!.jsonPrimitive.content }
            if (path.size == 1) {
                if (playlists.size >= maxPlaylists) return 409 to ok
                val blend = json.parseToJsonElement(body).jsonObject["is_collaborative"]?.jsonPrimitive?.content == "true"
                val created = addPlaylist(name()).copy(isBlend = blend)
                playlists[playlists.lastIndex] = created
                return 201 to json.encodeToJsonElement(created)
            }
            val index = playlists.indexOfFirst { it.id == path[1] }
            if (index < 0) return 404 to ok
            val list = playlists[index]
            if (path.size == 2) {
                if (list.id in notOwned) return 404 to ok
                when {
                    method == HttpMethod.Delete -> playlists.removeAt(index)
                    "is_collaborative" in body -> playlists[index] = list.copy(isBlend = true)
                    else -> playlists[index] = list.copy(name = name())
                }
                return 200 to ok
            }
            if (path[2] == "collaborators") {
                left += path[3]
                leftPlaylists += list.id
                return 200 to ok
            }
            playlists[index] =
                if (method == HttpMethod.Delete) {
                    list.copy(tracks = list.tracks.filterNot { it.track.id == path[3] })
                } else {
                    val added = json.parseToJsonElement(body).jsonObject["tracks"]!!.jsonArray
                    list.copy(tracks = list.tracks + added.map { json.decodeFromJsonElement<ServerPlaylistSong>(it) })
                }
            return 200 to buildJsonObject { put("over_limit", 0) }
        }
    }
}
