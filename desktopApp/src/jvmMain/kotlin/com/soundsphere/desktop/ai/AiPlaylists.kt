package com.soundsphere.desktop.ai

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.metrolist.desktop.state.app.AppState
import com.metrolist.desktop.state.app.UiState
import com.metrolist.desktop.state.content.PlaylistAlbumState
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.ai_playlist_empty
import com.metrolist.shared.generated.resources.ai_playlist_ready
import com.soundsphere.desktop.account.desktopSync
import com.soundsphere.desktop.ui.serverProblem
import com.soundsphere.shared.account.ServerPlaylistSong
import com.soundsphere.shared.account.SoundsphereAccount
import com.soundsphere.shared.account.SoundsphereApiException
import com.soundsphere.shared.sync.NotSignedInException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

private const val HTTP_UNAUTHORIZED = 401
private const val MAX_NAME = 60

/** Playlists made from a description. They keep being made when the dialog closes, because each try counts. */
object AiPlaylists {
    var showDialog by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
        private set

    /** The person still has to agree to what is sent before the first playlist. */
    var askConsent by mutableStateOf(false)

    fun open() {
        if (SoundsphereAccount.profile == null) {
            UiState.showSoundsphereAccount = true
            return
        }
        problem = null
        askConsent = false
        showDialog = true
    }

    fun close() {
        showDialog = false
    }

    fun make(
        prompt: String,
        agreed: Boolean = false,
    ) {
        if (busy) return
        busy = true
        problem = null
        AppState.scope.launch {
            try {
                makeNow(prompt.trim(), agreed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                show(serverProblem(e))
            } finally {
                busy = false
            }
        }
    }

    private suspend fun makeNow(
        prompt: String,
        agreed: Boolean,
    ) {
        val token = SoundsphereAccount.token ?: throw NotSignedInException()
        val api = SoundsphereAccount.api
        try {
            if (agreed) {
                api.agreeToAiPlaylists(token)
                askConsent = false
            } else if (!api.agreedToAiPlaylists(token)) {
                askConsent = true
                return
            }
            val songs = api.generatePlaylist(token, prompt).filter { it.id.isNotBlank() }
            if (songs.isEmpty()) {
                show(getString(Res.string.ai_playlist_empty))
                return
            }
            val name = prompt.lineSequence().first().let { if (it.length > MAX_NAME) it.take(MAX_NAME - 1).trimEnd() + "…" else it }
            val id = desktopSync.savePlaylist(name, songs.mapIndexed { position, song -> ServerPlaylistSong(song, position) })
            if (showDialog) {
                close()
                PlaylistAlbumState.fetchPlaylistData(id)
            } else {
                AppState.scope.launch { AppState.snackbarHostState.showSnackbar(getString(Res.string.ai_playlist_ready, name)) }
            }
        } catch (e: SoundsphereApiException) {
            if (e.status == HTTP_UNAUTHORIZED) SoundsphereAccount.sessionRefused(token)
            throw e
        }
    }

    private fun show(message: String) {
        problem = message
        if (!showDialog) AppState.scope.launch { AppState.snackbarHostState.showSnackbar(message) }
    }
}
