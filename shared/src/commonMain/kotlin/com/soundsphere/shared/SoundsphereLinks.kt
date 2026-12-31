package com.soundsphere.shared

import io.ktor.http.Url

private const val SHARE_URL = "https://share.soundsphere.name.ng"
private val webHosts = setOf("soundsphere.name.ng", "share.soundsphere.name.ng")
private val roomCodePattern = Regex("^[A-Za-z0-9]{8}$")
private val shareTokenPattern = Regex("^[A-Za-z0-9_-]{8,64}$")

fun playlistInviteUrl(shareToken: String): String = "$SHARE_URL/p/$shareToken"

fun listenInviteUrl(roomCode: String): String = "$SHARE_URL/l/$roomCode"

/** Reads the room code of `https://share.soundsphere.name.ng/l/{code}` and `soundsphere://l/{code}` links. */
fun soundsphereRoomCode(link: String): String? =
    linkParts(link)
        ?.takeIf { it.kind == "l" || it.kind == "listen" }
        ?.let { it.url.parameters["code"] ?: it.id }
        ?.takeIf(roomCodePattern::matches)
        ?.uppercase()

/** Reads the token of a shared playlist or a Blend invite. */
fun sharedPlaylistToken(link: String): String? =
    linkParts(link)
        ?.takeIf { it.kind == "p" || it.kind == "b" }
        ?.id
        ?.takeIf(shareTokenPattern::matches)

private class LinkParts(
    val url: Url,
    val kind: String,
    val id: String?,
)

private fun linkParts(link: String): LinkParts? {
    val text = link.trim().trim('"', '\'')
    val isAppLink = text.startsWith("soundsphere://", ignoreCase = true)
    val webAddress =
        when {
            isAppLink -> "$SHARE_URL/" + text.substringAfter("://")
            "://" in text -> text
            else -> "https://$text"
        }
    val url = runCatching { Url(webAddress) }.getOrNull() ?: return null
    if (url.protocol.name != "https" || url.host.lowercase() !in webHosts) return null
    val parts = url.encodedPath.split('/').filter(String::isNotEmpty)
    return LinkParts(url, parts.firstOrNull() ?: return null, parts.getOrNull(1))
}
