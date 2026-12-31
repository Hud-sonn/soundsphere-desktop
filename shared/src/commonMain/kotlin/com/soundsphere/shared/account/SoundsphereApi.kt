package com.soundsphere.shared.account

import com.metrolist.shared.network.createHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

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
    private val json = Json { ignoreUnknownKeys = true }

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
        configure: HttpRequestBuilder.() -> Unit,
    ): String {
        var unreachable: IOException? = null
        for (baseUrl in baseUrls) {
            val response =
                try {
                    client.request(baseUrl + path) {
                        this.method = method
                        configure()
                    }
                } catch (e: IOException) {
                    unreachable = e
                    continue
                }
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
