@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, FlowPreview::class)

package com.soundsphere.desktop.blend

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.desktop.state.app.AppState
import com.metrolist.desktop.state.app.UiState
import com.metrolist.desktop.state.content.PlaylistAlbumState
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.isHistoryPlaylistId
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.blend_added_by
import com.metrolist.shared.generated.resources.blend_added_by_you
import com.metrolist.shared.generated.resources.blend_invite
import com.metrolist.shared.generated.resources.blend_live
import com.metrolist.shared.generated.resources.blend_manage
import com.metrolist.shared.generated.resources.blend_members
import com.metrolist.shared.generated.resources.blend_title
import com.metrolist.shared.generated.resources.blend_turn_into
import com.metrolist.shared.model.PlaylistItem
import com.metrolist.shared.ui.components.PlayerMenuAction
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.navigation.Navigator
import com.metrolist.shared.ui.navigation.Screen
import com.soundsphere.desktop.account.desktopSync
import com.soundsphere.desktop.ui.serverProblem
import com.soundsphere.shared.account.BlendMember
import com.soundsphere.shared.account.SoundsphereAccount
import com.soundsphere.shared.sync.SyncedPlaylist
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.core.context.GlobalContext

private const val AVATARS_SHOWN = 5
private val openBlendInterval = 1.minutes
private val storedChangePause = 300.milliseconds

@Composable
fun rememberBlend(playlistId: String): SyncedPlaylist? = remember(playlistId) { desktopSync.blend(playlistId) }.collectAsState(null).value

/** Keeps an open playlist up to date with changes that arrive from the account, and closes it once it is gone. */
@Composable
fun FollowStoredPlaylist(
    route: Screen.Playlist,
    navigator: Navigator,
) {
    LaunchedEffect(route.id) {
        val dao = GlobalContext.get().get<MusicDatabase>().dao()
        var wasHere = false
        combine(dao.playlist(route.id), dao.playlistSongs(route.id)) { playlist, songs ->
            playlist?.playlist?.takeIf { it.isLocal }?.let { it.name to songs.map { song -> song.map.id } }
        }.flowOn(Dispatchers.IO)
            .distinctUntilChanged()
            .debounce(storedChangePause)
            .collect { playlist ->
                val isShown = navigator.state.currentRoute == route
                when {
                    playlist != null && !wasHere -> wasHere = true
                    playlist != null && isShown -> PlaylistAlbumState.reloadStoredPlaylist(route.id)
                    playlist == null && wasHere && isShown -> navigator.goBack()
                }
            }
    }
}

/** Who is in the Blend, with the way to invite more. Also fetches songs from the others while it is on screen. */
@Composable
fun BlendHeader(playlistId: String) {
    val lastSyncedAt = desktopSync.status.collectAsState().value.lastSyncedAt
    LaunchedEffect(playlistId) {
        while (true) {
            desktopSync.syncNow()
            delay(openBlendInterval)
        }
    }
    LaunchedEffect(playlistId, lastSyncedAt) {
        try {
            BlendState.refreshMembers(playlistId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The members already shown stay until the next sync.
        }
    }
    val members = BlendState.members[playlistId].orEmpty()
    val isOwner = members.any { it.isOwner && it.isSelf }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BlendMark(Modifier.size(32.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (members.isEmpty()) stringResource(Res.string.blend_title) else pluralStringResource(Res.plurals.blend_members, members.size, members.size),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    stringResource(Res.string.blend_live),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                members.take(AVATARS_SHOWN).forEach { MemberAvatar(it, 32.dp) }
            }
            FilledTonalButton(
                onClick = { BlendState.openSignedIn(BlendDialog.Members(playlistId)) },
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(if (isOwner) Res.string.blend_invite else Res.string.blend_manage))
            }
        }
    }
}

@Composable
fun AddedByText(
    playlistId: String,
    blend: SyncedPlaylist,
    songId: String,
) {
    val member = blend.addedBy[songId]?.let { id -> BlendState.members[playlistId]?.firstOrNull { it.userId == id } } ?: return
    Text(
        if (member.isSelf) stringResource(Res.string.blend_added_by_you) else stringResource(Res.string.blend_added_by, member.username),
        modifier = Modifier.widthIn(max = 160.dp),
        style = MaterialTheme.typography.labelMedium,
        // The song that is playing has its own background and text color.
        color = LocalContentColor.current.copy(alpha = 0.75f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun MemberAvatar(
    member: BlendMember,
    size: Dp,
) {
    Box(
        modifier = Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            member.username.take(1).uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        if (!member.avatarUrl.isNullOrBlank()) {
            AsyncImage(url = member.avatarUrl, modifier = Modifier.fillMaxSize(), showPlaceholderBackground = false)
        }
    }
}

/** The Blend entry of a playlist's menu, for playlists that live in the Soundsphere account. */
@Composable
fun blendMenuActions(
    playlist: PlaylistItem,
    onDismiss: () -> Unit,
): List<PlayerMenuAction> {
    if (!playlist.isLocal || playlist.id.startsWith("auto:") || isHistoryPlaylistId(playlist.id)) return emptyList()
    val isBlend = rememberBlend(playlist.id) != null
    return listOf(
        PlayerMenuAction(
            icon = MetrolistIcons.Outlined.Group,
            title = stringResource(if (isBlend) Res.string.blend_manage else Res.string.blend_turn_into),
        ) {
            onDismiss()
            if (isBlend) BlendState.openSignedIn(BlendDialog.Members(playlist.id)) else turnIntoBlend(playlist.id)
        },
    )
}

private fun turnIntoBlend(playlistId: String) {
    if (SoundsphereAccount.profile == null) {
        UiState.showSoundsphereAccount = true
        return
    }
    AppState.scope.launch {
        try {
            desktopSync.changeBlends { turnIntoBlend(playlistId) }
            BlendState.dialog = BlendDialog.Members(playlistId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppState.snackbarHostState.showSnackbar(serverProblem(e))
        }
    }
}
