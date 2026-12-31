package com.metrolist.shared.utils

import com.soundsphere.shared.listenInviteUrl
import com.soundsphere.shared.playlistInviteUrl
import com.soundsphere.shared.sharedPlaylistToken
import com.soundsphere.shared.soundsphereRoomCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SoundsphereLinksTest {
    private val token = "abcDEF_123-xyz456"

    @Test
    fun readsRoomInvites() {
        for (link in listOf(listenInviteUrl("room1234"), "soundsphere://l/ROOM1234", "soundsphere://listen?code=ROOM1234")) {
            assertEquals("ROOM1234", soundsphereRoomCode(link), link)
            assertEquals("ROOM1234", extractListenTogetherRoomCode(link), link)
            assertNull(sharedPlaylistToken(link), link)
        }
    }

    @Test
    fun readsPlaylistInvites() {
        for (link in listOf(
            playlistInviteUrl(token),
            "share.soundsphere.name.ng/p/$token",
            "https://share.soundsphere.name.ng/b/$token?x=1",
            "soundsphere://p/$token",
        )) {
            assertEquals(token, sharedPlaylistToken(link), link)
            assertNull(soundsphereRoomCode(link), link)
        }
    }

    @Test
    fun ignoresOtherLinks() {
        for (link in listOf("https://example.com/p/$token", "http://share.soundsphere.name.ng/p/$token", "soundsphere://p/../x", "", "hello")) {
            assertNull(sharedPlaylistToken(link), link)
            assertNull(soundsphereRoomCode(link), link)
        }
    }
}
