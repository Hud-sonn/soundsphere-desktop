@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.soundsphere.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.close
import com.metrolist.shared.generated.resources.soundsphere_account_failed
import com.metrolist.shared.generated.resources.soundsphere_account_offline
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.soundsphere.shared.account.SoundsphereApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

suspend fun serverProblem(error: Exception): String =
    when (error) {
        is SoundsphereApiException -> error.detail ?: getString(Res.string.soundsphere_account_failed)
        is IOException -> getString(Res.string.soundsphere_account_offline)
        else -> getString(Res.string.soundsphere_account_failed)
    }

/** Runs one request at a time and keeps what went wrong. */
class Request(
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
                problem = serverProblem(e)
            } finally {
                busy = false
            }
        }
    }
}

@Composable
fun rememberRequest(): Request {
    val scope = rememberCoroutineScope()
    return remember { Request { action -> scope.launch { action() } } }
}

@Composable
fun DialogHeading(
    title: String,
    subtitle: String?,
    onDismiss: () -> Unit,
    icon: @Composable () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        icon()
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
fun BusyButton(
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
fun Problem(text: String?) {
    if (text == null) return
    Text(
        text,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
    )
}

@Composable
fun SmallText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
