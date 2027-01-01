package com.soundsphere.desktop.notifications

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.metrolist.desktop.state.app.UiState
import com.metrolist.desktop.utils.AppLogger
import com.soundsphere.shared.account.ServerNotification
import com.soundsphere.shared.account.SoundsphereAccount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.time.Duration.Companion.minutes

private val checkInterval = 15.minutes

/** News about the Blends in the Soundsphere account. */
object Notifications {
    var all by mutableStateOf<List<ServerNotification>>(emptyList())
        private set
    var showDialog by mutableStateOf(false)
    val hasUnread: Boolean get() = all.any { !it.read }

    fun open() {
        if (SoundsphereAccount.profile == null) UiState.showSoundsphereAccount = true else showDialog = true
    }

    /** Looks for news while someone is signed in. */
    suspend fun keepFresh() {
        snapshotFlow { SoundsphereAccount.profile?.id }.collectLatest { userId ->
            all = emptyList()
            while (userId != null) {
                quietly("Notifications didn't load") { refresh() }
                delay(checkInterval)
            }
        }
    }

    suspend fun refresh() {
        val token = SoundsphereAccount.token ?: return
        val userId = SoundsphereAccount.profile?.id
        val fresh = SoundsphereAccount.api.notifications(token)
        if (SoundsphereAccount.profile?.id == userId) all = fresh
    }

    suspend fun markAllRead() {
        val token = SoundsphereAccount.token ?: return
        for (notification in all.filterNot { it.read }) {
            quietly("A notification stays unread") {
                SoundsphereAccount.api.markNotificationRead(token, notification.id)
                all = all.map { if (it.id == notification.id) it.copy(read = true) else it }
            }
        }
    }

    private suspend fun quietly(
        problem: String,
        action: suspend () -> Unit,
    ) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.warning("Notifications", "$problem: ${e.message}")
        }
    }
}
