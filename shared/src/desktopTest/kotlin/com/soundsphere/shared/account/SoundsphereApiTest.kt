package com.soundsphere.shared.account

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpMethod
import kotlinx.coroutines.runBlocking
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SoundsphereApiTest {
    @Test
    fun agreeingToAiPlaylistsKeepsThePhonesSettings() =
        runBlocking {
            var stored = """{"theme":"dark","volume":0.5,"ai_playlist_consent":false}"""
            val api =
                api { _, method, body ->
                    if (method == HttpMethod.Put) stored = body.removePrefix("""{"settings":""").removeSuffix("}")
                    """{"settings":$stored}"""
                }
            assertEquals(false, api.agreedToAiPlaylists("token"))
            api.agreeToAiPlaylists("token")
            assertEquals(true, api.agreedToAiPlaylists("token"))
            assertEquals(Json.parseToJsonElement("""{"theme":"dark","volume":0.5,"ai_playlist_consent":true}"""), Json.parseToJsonElement(stored))
        }

    @Test
    fun aPlaylistIsNeverAskedForTwice() =
        runBlocking {
            val asked = mutableListOf<String>()
            val api =
                api { host, method, _ ->
                    if (method == HttpMethod.Get) {
                        if (host == "first") throw IOException("down")
                        """{"settings":{}}"""
                    } else {
                        asked += host
                        throw IOException("timed out")
                    }
                }
            assertFailsWith<IOException> { api.generatePlaylist("token", "rain") }
            assertEquals(listOf("first"), asked)

            api.agreedToAiPlaylists("token")
            assertFailsWith<IOException> { api.generatePlaylist("token", "rain") }
            assertEquals(listOf("first", "second"), asked)
        }

    @Test
    fun readsReleasesWithMissingDetails() =
        runBlocking {
            val api = api { _, _, _ -> """{"releases":[{"artist_name":"Asake","title":"Real","track_count":1,"artwork":null}],"artists_followed":1}""" }
            assertEquals(listOf(ArtistRelease(artist = "Asake", title = "Real")), api.releases("token"))
        }

    @Test
    fun readsNotificationsAndMarksThemRead() =
        runBlocking {
            val marked = mutableListOf<HttpMethod>()
            val api =
                api { _, method, _ ->
                    if (method == HttpMethod.Put) marked += method
                    """{"notifications":[
                        {"id":"n1","user_id":"u1","title":"Blend updated","body":"Ada added a song","type":"blend_update","read":false,
                         "created_at":"2027-01-01T10:00:00.123456+00:00","data":{"playlist_id":"p1","track_id":null}},
                        {"id":"n2","title":"Old","body":"","type":"other","read":true,"created_at":null,"data":null}]}"""
                }
            val (news, old) = api.notifications("token")
            assertEquals("p1", news.playlistId)
            assertEquals(1_798_797_600_123, news.sentAt)
            assertEquals(listOf(null, null), listOf(old.playlistId, old.sentAt))
            api.markNotificationRead("token", "n1")
            assertEquals(1, marked.size)
        }

    private fun api(answer: (host: String, method: HttpMethod, body: String) -> String) =
        SoundsphereApi(
            listOf("http://first", "http://second"),
            HttpClient(MockEngine { request -> respond(answer(request.url.host, request.method, request.body.toByteArray().decodeToString())) }),
        )
}
