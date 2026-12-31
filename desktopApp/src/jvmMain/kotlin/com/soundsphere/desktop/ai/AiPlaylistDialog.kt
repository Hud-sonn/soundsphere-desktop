@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.soundsphere.desktop.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.ai_playlist_agree
import com.metrolist.shared.generated.resources.ai_playlist_consent
import com.metrolist.shared.generated.resources.ai_playlist_hint
import com.metrolist.shared.generated.resources.ai_playlist_idea_1
import com.metrolist.shared.generated.resources.ai_playlist_idea_2
import com.metrolist.shared.generated.resources.ai_playlist_idea_3
import com.metrolist.shared.generated.resources.ai_playlist_idea_4
import com.metrolist.shared.generated.resources.ai_playlist_make
import com.metrolist.shared.generated.resources.ai_playlist_making
import com.metrolist.shared.generated.resources.ai_playlist_prompt
import com.metrolist.shared.generated.resources.ai_playlist_title
import com.metrolist.shared.generated.resources.back
import com.metrolist.shared.ui.components.Dialog
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.soundsphere.desktop.ui.BusyButton
import com.soundsphere.desktop.ui.DialogHeading
import com.soundsphere.desktop.ui.Problem
import com.soundsphere.desktop.ui.SmallText
import org.jetbrains.compose.resources.stringResource

// The limits the server enforces.
private const val MIN_PROMPT = 3
private const val MAX_PROMPT = 1024

private val ideas =
    listOf(Res.string.ai_playlist_idea_1, Res.string.ai_playlist_idea_2, Res.string.ai_playlist_idea_3, Res.string.ai_playlist_idea_4)

@Composable
fun AiPlaylistDialog() {
    if (!AiPlaylists.showDialog) return
    var prompt by remember { mutableStateOf("") }
    Dialog(onDismissRequest = AiPlaylists::close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DialogHeading(stringResource(Res.string.ai_playlist_title), stringResource(Res.string.ai_playlist_hint), AiPlaylists::close) {
                    Icon(
                        MetrolistIcons.Filled.LibraryMusic,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                if (AiPlaylists.askConsent) ConsentContent(prompt) else PromptContent(prompt) { prompt = it.take(MAX_PROMPT) }
            }
        }
    }
}

@Composable
private fun PromptContent(
    prompt: String,
    onPromptChange: (String) -> Unit,
) {
    val busy = AiPlaylists.busy
    OutlinedTextField(
        value = prompt,
        onValueChange = onPromptChange,
        label = { Text(stringResource(Res.string.ai_playlist_prompt)) },
        readOnly = busy,
        minLines = 3,
        maxLines = 5,
        modifier = Modifier.fillMaxWidth(),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ideas.forEach { idea ->
            val text = stringResource(idea)
            AssistChip(onClick = { onPromptChange(text) }, label = { Text(text) }, enabled = !busy)
        }
    }
    Problem(AiPlaylists.problem)
    if (busy) SmallText(stringResource(Res.string.ai_playlist_making))
    BusyButton(stringResource(Res.string.ai_playlist_make), busy, enabled = prompt.trim().length >= MIN_PROMPT) {
        AiPlaylists.make(prompt)
    }
}

@Composable
private fun ConsentContent(prompt: String) {
    Text(stringResource(Res.string.ai_playlist_consent), style = MaterialTheme.typography.bodyMedium)
    Problem(AiPlaylists.problem)
    if (AiPlaylists.busy) SmallText(stringResource(Res.string.ai_playlist_making))
    BusyButton(stringResource(Res.string.ai_playlist_agree), AiPlaylists.busy) { AiPlaylists.make(prompt, agreed = true) }
    TextButton(
        onClick = { AiPlaylists.askConsent = false },
        enabled = !AiPlaylists.busy,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(Res.string.back)) }
}
