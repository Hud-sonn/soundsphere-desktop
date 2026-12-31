package com.metrolist.shared.utils

import com.metrolist.shared.model.AlbumItem
import com.metrolist.shared.model.ArtistTiny
import com.soundsphere.shared.account.ArtistRelease
import com.soundsphere.shared.isRelease
import com.soundsphere.shared.searchText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReleaseMatcherTest {
    private fun release(
        artist: String,
        title: String,
    ) = ArtistRelease(artist = artist, title = title)

    private fun album(
        title: String,
        vararg artists: String,
    ) = AlbumItem(id = "b", title = title, thumbnail = null, artists = artists.map { ArtistTiny(id = null, name = it) })

    @Test
    fun storeExtrasInTheTitleDontMatter() {
        assertTrue(album("Laho II", "Shallipopi").isRelease(release("Shallipopi", "Laho II (feat. Burna Boy) - Single")))
        assertTrue(album("Don't Stop", "Tems").isRelease(release("TEMS", "Don’t Stop - EP")))
        assertEquals("Tems Don't Stop", release("Tems", "Don't Stop - EP").searchText)
    }

    @Test
    fun jointCreditsMatchEitherArtist() {
        assertTrue(album("Real", "Wizkid & Asake").isRelease(release("Asake", "Real")))
        assertTrue(album("Real", "Wizkid", "Asake").isRelease(release("Asake", "Real")))
    }

    @Test
    fun otherArtistsAndVersionsAreRefused() {
        assertFalse(album("Real", "Someone Else").isRelease(release("Asake", "Real")))
        assertFalse(album("Real (Remix)", "Asake").isRelease(release("Asake", "Real")))
        assertFalse(album("Real", "Asakeba").isRelease(release("Asake", "Real")))
        assertFalse(album("Real", "").isRelease(release("Asake", "Real")))
    }
}
