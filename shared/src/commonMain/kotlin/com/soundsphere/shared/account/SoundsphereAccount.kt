package com.soundsphere.shared.account

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.metrolist.shared.settings.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

internal const val HTTP_UNAUTHORIZED = 401
private const val SECONDS_PER_DAY = 86_400L

/** The Soundsphere account, which is separate from the YouTube sign-in. */
object SoundsphereAccount {
    private val json = Json { ignoreUnknownKeys = true }
    private val session: SoundsphereSession? by derivedStateOf {
        Settings.shared.soundsphereSession.takeIf(String::isNotBlank)?.let { stored ->
            runCatching { json.decodeFromString<SoundsphereSession>(stored) }.getOrNull()
        }
    }

    lateinit var api: SoundsphereApi
        private set

    val profile: SoundsphereProfile? get() = session?.user

    val token: String? get() = session?.token

    /** Counts sign-ins, so sync can tell a new sign-in from the app starting. */
    var signIns by mutableStateOf(0)
        private set

    /** True after the server refused the saved sign-in, until the next one. */
    var sessionEnded by mutableStateOf(false)
        private set

    fun configure(api: SoundsphereApi) {
        this.api = api
    }

    fun signIn(session: SoundsphereSession) {
        sessionEnded = false
        signIns++
        save(session)
    }

    fun signOut() {
        sessionEnded = false
        Settings.shared.soundsphereSession = ""
    }

    /**
     * Checks the saved sign-in now, after every new sign-in and a few times a day, and renews it.
     * Only a clear refusal from the server signs out; being offline never does.
     */
    suspend fun keepSessionFresh() {
        snapshotFlow { session?.user?.id }.collectLatest { userId ->
            while (userId != null) {
                checkSession()
                delay(6.hours)
            }
        }
    }

    private suspend fun checkSession() {
        val checked = session ?: return
        try {
            val fresh =
                if (shouldRefresh(checked.token, Clock.System.now().epochSeconds)) {
                    api.refresh(checked.token)
                } else {
                    checked.copy(user = api.profile(checked.token))
                }
            // They may have signed out or changed accounts meanwhile.
            if (session?.token == checked.token && fresh != checked) save(fresh)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is SoundsphereApiException && e.status == HTTP_UNAUTHORIZED) sessionRefused(checked.token)
        }
    }

    /** The server no longer accepts [token]. Ignored when they signed in again meanwhile. */
    fun sessionRefused(token: String) {
        if (session?.token != token) return
        signOut()
        sessionEnded = true
    }

    private fun save(session: SoundsphereSession) {
        Settings.shared.soundsphereSession = json.encodeToString(SoundsphereSession.serializer(), session)
    }

    /** A day after it was issued, so anyone who keeps opening the app stays signed in. */
    private fun shouldRefresh(
        token: String,
        nowSeconds: Long,
    ): Boolean =
        runCatching {
            val claims =
                Base64.UrlSafe
                    .withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)
                    .decode(token.split('.')[1])
                    .decodeToString()
            val issued = (json.parseToJsonElement(claims) as JsonObject).getValue("iat").jsonPrimitive.long
            nowSeconds - issued > SECONDS_PER_DAY
        }.getOrDefault(false)
}
