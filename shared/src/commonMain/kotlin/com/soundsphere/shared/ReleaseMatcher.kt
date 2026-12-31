package com.soundsphere.shared

import com.metrolist.shared.model.AlbumItem
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.YTItem
import com.soundsphere.shared.account.ArtistRelease

private val featuring = Regex("""[(\[]\s*(feat|ft|featuring|with)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
private val releaseType = Regex("""\s+-\s+(single|ep)$""", RegexOption.IGNORE_CASE)
private val notWord = Regex("""[^\p{L}\p{N}]+""")

/** What to search for to find this release on YouTube Music. */
val ArtistRelease.searchText: String get() = "$artist ${title.replace(releaseType, "")}"

/** Whether this is clearly the same release, so that a wrong song never plays. */
fun YTItem.isRelease(release: ArtistRelease): Boolean {
    val artists =
        when (this) {
            is AlbumItem -> artists
            is SongItem -> artists
            else -> return false
        }
    val wantedArtist = release.artist.simplified()
    return wantedArtist.isNotEmpty() &&
        title.simplified() == release.title.simplified() &&
        artists.any { artist ->
            val name = artist.name.simplified()
            // Joint credits come as one name on some releases ("Wizkid & Asake").
            name.isNotEmpty() && (" $name ".contains(" $wantedArtist ") || " $wantedArtist ".contains(" $name "))
        }
}

private fun String.simplified() =
    replace(featuring, "")
        .trim()
        .replace(releaseType, "")
        .lowercase()
        .replace(notWord, " ")
        .trim()
