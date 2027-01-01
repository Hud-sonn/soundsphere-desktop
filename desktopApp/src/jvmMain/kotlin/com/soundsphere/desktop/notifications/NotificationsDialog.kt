@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.soundsphere.desktop.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.metrolist.desktop.state.content.PlaylistAlbumState
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.blend_notifications
import com.metrolist.shared.generated.resources.blend_notifications_empty
import com.metrolist.shared.generated.resources.blend_notifications_unread
import com.metrolist.shared.generated.resources.retry
import com.metrolist.shared.ui.components.Dialog
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.soundsphere.desktop.account.desktopSync
import com.soundsphere.desktop.account.formatSyncTime
import com.soundsphere.desktop.ui.DialogHeading
import com.soundsphere.desktop.ui.Problem
import com.soundsphere.desktop.ui.SmallText
import com.soundsphere.desktop.ui.rememberRequest
import com.soundsphere.shared.account.ServerNotification
import org.jetbrains.compose.resources.stringResource

/** Opening it marks everything as read. */
@Composable
fun NotificationsDialog() {
    if (!Notifications.showDialog) return
    val onDismiss = { Notifications.showDialog = false }
    val loading = rememberRequest()
    // What was unread on opening, so the dots stay while the dialog is open.
    var newIds by remember { mutableStateOf(emptySet<String>()) }

    fun load() =
        loading.run {
            Notifications.refresh()
            newIds = newIds + Notifications.all.filterNot { it.read }.map { it.id }
            Notifications.markAllRead()
        }
    LaunchedEffect(Unit) { load() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DialogHeading(stringResource(Res.string.blend_notifications), null, onDismiss) {
                    Icon(MetrolistIcons.Outlined.Group, null, Modifier.size(32.dp), MaterialTheme.colorScheme.primary)
                }
                Problem(loading.problem)
                if (loading.problem != null) {
                    TextButton(onClick = ::load, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.retry)) }
                }
                if (Notifications.all.isEmpty()) {
                    when {
                        loading.busy -> LoadingIndicator(Modifier.align(Alignment.CenterHorizontally))
                        loading.problem == null -> Text(stringResource(Res.string.blend_notifications_empty))
                    }
                }
                Notifications.all.forEach { notification ->
                    val playlist = notification.playlistId?.let(desktopSync::localPlaylistId)
                    NotificationRow(
                        notification,
                        isNew = !notification.read || notification.id in newIds,
                        onClick =
                            playlist?.let {
                                {
                                    onDismiss()
                                    PlaylistAlbumState.fetchPlaylistData(it)
                                }
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(
    notification: ServerNotification,
    isNew: Boolean,
    onClick: (() -> Unit)?,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(notification.title, style = MaterialTheme.typography.titleSmall)
            Text(notification.body, style = MaterialTheme.typography.bodyMedium)
            notification.sentAt?.let { SmallText(formatSyncTime(it)) }
        }
        if (isNew) UnreadDot()
    }
}

@Composable
fun UnreadDot(modifier: Modifier = Modifier) {
    val label = stringResource(Res.string.blend_notifications_unread)
    Box(modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape).semantics { contentDescription = label })
}
