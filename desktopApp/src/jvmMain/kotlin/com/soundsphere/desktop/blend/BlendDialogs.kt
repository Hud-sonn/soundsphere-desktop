@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.soundsphere.desktop.blend

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.metrolist.desktop.state.app.AppState
import com.metrolist.desktop.state.app.UiState
import com.metrolist.desktop.state.content.PlaylistAlbumState
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.account_sign_in
import com.metrolist.shared.generated.resources.blend_by
import com.metrolist.shared.generated.resources.blend_copy_link
import com.metrolist.shared.generated.resources.blend_create
import com.metrolist.shared.generated.resources.blend_create_hint
import com.metrolist.shared.generated.resources.blend_from_history
import com.metrolist.shared.generated.resources.blend_from_history_hint
import com.metrolist.shared.generated.resources.blend_invite_link
import com.metrolist.shared.generated.resources.blend_invite_link_wrong
import com.metrolist.shared.generated.resources.blend_invite_owner_only
import com.metrolist.shared.generated.resources.blend_invite_title
import com.metrolist.shared.generated.resources.blend_invited_by
import com.metrolist.shared.generated.resources.blend_join
import com.metrolist.shared.generated.resources.blend_join_hint
import com.metrolist.shared.generated.resources.blend_leave
import com.metrolist.shared.generated.resources.blend_link_gone
import com.metrolist.shared.generated.resources.blend_manage
import com.metrolist.shared.generated.resources.blend_name
import com.metrolist.shared.generated.resources.blend_open_link
import com.metrolist.shared.generated.resources.blend_owner
import com.metrolist.shared.generated.resources.blend_remove_member
import com.metrolist.shared.generated.resources.blend_save_copy
import com.metrolist.shared.generated.resources.blend_sign_in_to_join
import com.metrolist.shared.generated.resources.blend_spots
import com.metrolist.shared.generated.resources.blend_title
import com.metrolist.shared.generated.resources.blend_you
import com.metrolist.shared.generated.resources.close
import com.metrolist.shared.generated.resources.retry
import com.metrolist.shared.generated.resources.soundsphere_account_failed
import com.metrolist.shared.generated.resources.soundsphere_account_offline
import com.metrolist.shared.ui.components.Dialog
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.soundsphere.desktop.account.desktopSync
import com.soundsphere.shared.account.BlendMember
import com.soundsphere.shared.account.SharedPlaylist
import com.soundsphere.shared.account.SoundsphereAccount
import com.soundsphere.shared.account.SoundsphereApiException
import com.soundsphere.shared.sharedPlaylistToken
import com.soundsphere.shared.sync.MAX_BLEND_GUESTS
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private const val HTTP_NOT_FOUND = 404
private const val MAX_NAME = 100
private const val SONGS_SHOWN = 5

suspend fun blendProblem(error: Exception): String =
    when (error) {
        is SoundsphereApiException -> error.detail ?: getString(Res.string.soundsphere_account_failed)
        is IOException -> getString(Res.string.soundsphere_account_offline)
        else -> getString(Res.string.soundsphere_account_failed)
    }

@Composable
fun BlendDialogs() {
    val dialog = BlendState.dialog ?: return
    val onDismiss = { BlendState.dialog = null }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (dialog) {
                    BlendDialog.Create -> CreateContent(onDismiss)
                    is BlendDialog.Members -> MembersContent(dialog.playlistId, onDismiss)
                    is BlendDialog.Invite -> InviteContent(dialog.shareToken, onDismiss)
                }
            }
        }
    }
}

/** Runs one request at a time and keeps what went wrong. */
private class Request(
    private val launch: (suspend () -> Unit) -> Unit,
) {
    var busy by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
        private set

    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        problem = null
        launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                problem = blendProblem(e)
            } finally {
                busy = false
            }
        }
    }
}

@Composable
private fun rememberRequest(): Request {
    val scope = rememberCoroutineScope()
    return remember { Request { action -> scope.launch { action() } } }
}

@Composable
private fun CreateContent(onDismiss: () -> Unit) {
    val request = rememberRequest()
    var name by remember { mutableStateOf("") }
    var fromHistory by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf("") }
    var linkIsWrong by remember { mutableStateOf(false) }

    fun create() {
        if (name.isBlank()) return
        request.run {
            val id = desktopSync.changeBlends { create(name.trim(), fromHistory) }
            PlaylistAlbumState.fetchPlaylistData(id)
            BlendState.dialog = BlendDialog.Members(id)
        }
    }

    fun openLink() {
        val token = sharedPlaylistToken(link)
        if (token == null) linkIsWrong = true else BlendState.dialog = BlendDialog.Invite(token)
    }

    DialogHeading(stringResource(Res.string.blend_title), stringResource(Res.string.blend_create_hint), onDismiss)
    OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(MAX_NAME) },
        label = { Text(stringResource(Res.string.blend_name)) },
        singleLine = true,
        readOnly = request.busy,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { create() }),
        modifier = Modifier.fillMaxWidth(),
    )
    Row(
        modifier =
            Modifier.fillMaxWidth().toggleable(fromHistory, enabled = !request.busy, role = Role.Switch) {
                fromHistory = it
            },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.blend_from_history), style = MaterialTheme.typography.titleSmall)
            SmallText(stringResource(Res.string.blend_from_history_hint))
        }
        Switch(checked = fromHistory, onCheckedChange = null, enabled = !request.busy)
    }
    Problem(request.problem)
    BusyButton(stringResource(Res.string.blend_create), request.busy, enabled = name.isNotBlank(), onClick = ::create)
    HorizontalDivider()
    OutlinedTextField(
        value = link,
        onValueChange = {
            link = it
            linkIsWrong = false
        },
        label = { Text(stringResource(Res.string.blend_invite_link)) },
        supportingText = if (linkIsWrong) ({ Text(stringResource(Res.string.blend_invite_link_wrong)) }) else null,
        isError = linkIsWrong,
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { openLink() }),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedButton(
        onClick = ::openLink,
        enabled = link.isNotBlank() && !request.busy,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(Res.string.blend_open_link)) }
}

@Composable
private fun ColumnScope.MembersContent(
    playlistId: String,
    onDismiss: () -> Unit,
) {
    val loading = rememberRequest()
    val request = rememberRequest()
    val members = BlendState.members[playlistId]
    LaunchedEffect(playlistId) { loading.run { BlendState.refreshMembers(playlistId) } }

    val isOwner = members.orEmpty().any { it.isOwner && it.isSelf }
    val title = if (isOwner) Res.string.blend_invite_title else Res.string.blend_manage
    DialogHeading(stringResource(title), stringResource(Res.string.blend_create_hint), onDismiss)
    if (members == null) {
        LoadingOrProblem(loading) { loading.run { BlendState.refreshMembers(playlistId) } }
        return
    }
    SmallText(stringResource(Res.string.blend_spots, members.count { !it.isOwner }, MAX_BLEND_GUESTS))
    members.forEach { member ->
        MemberRow(member, canRemove = isOwner && !member.isOwner, enabled = !request.busy) {
            request.run {
                desktopSync.changeBlends { removeMember(playlistId, member.userId) }
                BlendState.refreshMembers(playlistId)
            }
        }
    }
    Problem(request.problem ?: loading.problem)
    if (isOwner) {
        BusyButton(stringResource(Res.string.blend_copy_link), request.busy) {
            request.run { AppState.copyToClipboard(desktopSync.blends { inviteLink(playlistId) }) }
        }
    } else {
        SmallText(stringResource(Res.string.blend_invite_owner_only))
        OutlinedButton(
            onClick = {
                request.run {
                    desktopSync.changeBlends { leave(playlistId) }
                    onDismiss()
                }
            },
            enabled = !request.busy,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(Res.string.blend_leave)) }
    }
}

@Composable
private fun MemberRow(
    member: BlendMember,
    canRemove: Boolean,
    enabled: Boolean,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MemberAvatar(member, 40.dp)
        Column(Modifier.weight(1f)) {
            Text(
                if (member.isSelf) stringResource(Res.string.blend_you, member.username) else member.username,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (member.isOwner) SmallText(stringResource(Res.string.blend_owner))
        }
        if (canRemove) {
            IconButton(onClick = onRemove, enabled = enabled, shapes = IconButtonDefaults.shapes()) {
                Icon(MetrolistIcons.Filled.PersonRemove, stringResource(Res.string.blend_remove_member, member.username))
            }
        }
    }
}

@Composable
private fun ColumnScope.InviteContent(
    shareToken: String,
    onDismiss: () -> Unit,
) {
    val loading = rememberRequest()
    val request = rememberRequest()
    var shared by remember(shareToken) { mutableStateOf<SharedPlaylist?>(null) }
    var gone by remember(shareToken) { mutableStateOf(false) }

    fun load() =
        loading.run {
            try {
                shared = SoundsphereAccount.api.sharedPlaylist(shareToken)
            } catch (e: SoundsphereApiException) {
                if (e.status != HTTP_NOT_FOUND) throw e
                gone = true
            }
        }
    LaunchedEffect(shareToken) { load() }

    val playlist = shared
    if (playlist == null) {
        DialogHeading(stringResource(Res.string.blend_title), null, onDismiss)
        if (gone) Text(stringResource(Res.string.blend_link_gone)) else LoadingOrProblem(loading, ::load)
        return
    }
    val owner = playlist.owner.username
    val subtitle = if (playlist.isBlend) Res.string.blend_invited_by else Res.string.blend_by
    DialogHeading(playlist.name, if (owner.isBlank()) null else stringResource(subtitle, owner), onDismiss)
    SongList(playlist)
    if (playlist.isBlend) SmallText(stringResource(Res.string.blend_join_hint))
    Problem(request.problem)
    if (!playlist.isBlend) {
        BusyButton(stringResource(Res.string.blend_save_copy), request.busy) {
            request.run {
                val id = desktopSync.saveCopy(playlist)
                onDismiss()
                PlaylistAlbumState.fetchPlaylistData(id)
            }
        }
    } else if (SoundsphereAccount.profile == null) {
        SmallText(stringResource(Res.string.blend_sign_in_to_join))
        BusyButton(stringResource(Res.string.account_sign_in), busy = false) { UiState.showSoundsphereAccount = true }
    } else {
        BusyButton(stringResource(Res.string.blend_join), request.busy) {
            request.run {
                val id = desktopSync.joinBlend(playlist, shareToken)
                onDismiss()
                if (id != null) PlaylistAlbumState.fetchPlaylistData(id)
            }
        }
    }
}

@Composable
private fun SongList(playlist: SharedPlaylist) {
    val songs = playlist.tracks.sortedBy { it.position }
    songs.take(SONGS_SHOWN).forEach { song ->
        Column {
            Text(song.track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            SmallText(song.track.artist)
        }
    }
    if (songs.size > SONGS_SHOWN) SmallText("+${songs.size - SONGS_SHOWN}")
}

@Composable
private fun DialogHeading(
    title: String,
    subtitle: String?,
    onDismiss: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        BlendMark(Modifier.size(40.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        IconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
            Icon(MetrolistIcons.Outlined.Close, contentDescription = stringResource(Res.string.close))
        }
    }
}

@Composable
private fun ColumnScope.LoadingOrProblem(
    request: Request,
    onRetry: () -> Unit,
) {
    if (request.problem == null) {
        LoadingIndicator(Modifier.align(Alignment.CenterHorizontally))
    } else {
        Problem(request.problem)
        TextButton(onClick = onRetry, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.retry)) }
    }
}

@Composable
private fun BusyButton(
    label: String,
    busy: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Button(onClick = onClick, enabled = enabled && !busy, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
        if (busy) LoadingIndicator(Modifier.size(24.dp)) else Text(label)
    }
}

@Composable
private fun Problem(text: String?) {
    if (text == null) return
    Text(
        text,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
    )
}

@Composable
private fun SmallText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
