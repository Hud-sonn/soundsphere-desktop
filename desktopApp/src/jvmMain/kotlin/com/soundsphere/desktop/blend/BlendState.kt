package com.soundsphere.desktop.blend

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.metrolist.desktop.state.app.UiState
import com.soundsphere.desktop.account.desktopSync
import com.soundsphere.shared.account.BlendMember
import com.soundsphere.shared.account.SoundsphereAccount

sealed interface BlendDialog {
    data object Create : BlendDialog

    data class Members(
        val playlistId: String,
    ) : BlendDialog

    data class Invite(
        val shareToken: String,
    ) : BlendDialog
}

object BlendState {
    var dialog by mutableStateOf<BlendDialog?>(null)

    /** The members last seen, by playlist id here. */
    var members by mutableStateOf<Map<String, List<BlendMember>>>(emptyMap())
        private set

    /** Opens [next], or the sign-in dialog without an account. */
    fun openSignedIn(next: BlendDialog) {
        if (SoundsphereAccount.profile == null) UiState.showSoundsphereAccount = true else dialog = next
    }

    suspend fun refreshMembers(playlistId: String): List<BlendMember> {
        val fresh = desktopSync.blends { members(playlistId) }
        members = members + (playlistId to fresh)
        return fresh
    }
}
