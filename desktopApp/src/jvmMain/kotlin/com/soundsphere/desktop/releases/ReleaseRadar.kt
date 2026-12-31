@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.soundsphere.desktop.releases

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.desktop.state.app.AppState
import com.metrolist.desktop.state.content.PlaylistAlbumState
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.desktop.utils.AppLogger
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.release_radar
import com.metrolist.shared.generated.resources.release_radar_not_found
import com.metrolist.shared.generated.resources.release_radar_search_failed
import com.metrolist.shared.model.AlbumItem
import com.metrolist.shared.model.SearchFilter
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.YTItem
import com.metrolist.shared.state.GlobalYouTubeRepository
import com.metrolist.shared.ui.components.DesktopHorizontalScrollControls
import com.metrolist.shared.ui.components.SectionTitle
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.navigation.AdaptiveWidthBreakpoint
import com.metrolist.shared.ui.navigation.ContentMaxWidth
import com.metrolist.shared.ui.navigation.widthBreakpoint
import com.soundsphere.shared.account.ArtistRelease
import com.soundsphere.shared.account.SoundsphereAccount
import com.soundsphere.shared.isRelease
import com.soundsphere.shared.searchText
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private const val RELEASES_SHOWN = 20
private val refreshInterval = 30.minutes
private val cardPadding = 8.dp

/** New releases of the artists followed in the Soundsphere account. */
object ReleaseRadar {
    var releases by mutableStateOf<List<ArtistRelease>>(emptyList())
        private set
    var opening by mutableStateOf<ArtistRelease?>(null)
        private set
    private var loadedFor: String? = null
    private var loadedAt: TimeSource.Monotonic.ValueTimeMark? = null

    suspend fun refresh(userId: String?) {
        if (userId != loadedFor) {
            releases = emptyList()
            loadedAt = null
            loadedFor = userId
        }
        val token = SoundsphereAccount.token ?: return
        if (loadedAt?.let { it.elapsedNow() < refreshInterval } == true) return
        try {
            val fresh = SoundsphereAccount.api.releases(token).filter { it.title.isNotBlank() }
            if (loadedFor != userId) return
            releases = fresh.distinctBy { it.source to it.sourceId }.take(RELEASES_SHOWN)
            loadedAt = TimeSource.Monotonic.markNow()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Home works without it; the next visit tries again.
            AppLogger.warning("ReleaseRadar", "New releases didn't load: ${e.message}")
        }
    }

    fun open(release: ArtistRelease) {
        if (opening != null) return
        opening = release
        AppState.scope.launch {
            try {
                when (val found = find(release)) {
                    is AlbumItem -> PlaylistAlbumState.fetchAlbumData(found.id)
                    is SongItem -> PlayerState.playTrack(found)
                    else -> AppState.scope.launch { AppState.snackbarHostState.showSnackbar(getString(Res.string.release_radar_not_found)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                AppState.scope.launch { AppState.snackbarHostState.showSnackbar(getString(Res.string.release_radar_search_failed)) }
            } finally {
                opening = null
            }
        }
    }

    private suspend fun find(release: ArtistRelease): YTItem? {
        for (filter in listOf(SearchFilter.ALBUM, SearchFilter.SONG)) {
            val page = GlobalYouTubeRepository.instance.searchFiltered(release.searchText, filter, allowOfflineFallback = false)
            page.items.firstOrNull { it.isRelease(release) }?.let { return it }
        }
        return null
    }
}

/** Loads the releases while Home is open. */
@Composable
fun LoadReleaseRadar() {
    val userId = SoundsphereAccount.profile?.id
    LaunchedEffect(userId) { ReleaseRadar.refresh(userId) }
}

@Composable
fun ReleaseRadarShelf() {
    val scrollState = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        val isWide = maxWidth.widthBreakpoint >= AdaptiveWidthBreakpoint.EXPANDED
        val margin = if (isWide) 24.dp else 16.dp
        Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()) {
            SectionTitle(stringResource(Res.string.release_radar), Modifier.padding(horizontal = margin), isWide = isWide)
            DesktopHorizontalScrollControls(scrollState) {
                Row(
                    modifier = Modifier.horizontalScroll(scrollState).padding(horizontal = margin - cardPadding),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ReleaseRadar.releases.forEach { ReleaseCard(it) }
                }
            }
        }
    }
}

@Composable
private fun ReleaseCard(release: ArtistRelease) {
    Column(
        modifier =
            Modifier
                .width(156.dp)
                .clip(MaterialTheme.shapes.large)
                .clickable { ReleaseRadar.open(release) }
                .padding(cardPadding),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            AsyncImage(url = release.artwork?.takeIf(String::isNotBlank), modifier = Modifier.size(140.dp).clip(MaterialTheme.shapes.medium))
            if (ReleaseRadar.opening == release) ContainedLoadingIndicator()
        }
        Text(
            release.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            release.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
