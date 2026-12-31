package com.soundsphere.desktop.account

import androidx.compose.runtime.snapshotFlow
import com.metrolist.desktop.state.app.AppState
import com.metrolist.desktop.state.playback.ListenTogetherState
import com.metrolist.shared.utils.XdgUtils
import com.soundsphere.shared.account.SoundsphereAccount
import com.soundsphere.shared.sync.FileSyncStateStore
import com.soundsphere.shared.sync.SoundsphereSync
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext
import java.io.File

val desktopSync: SoundsphereSync by lazy {
    SoundsphereSync(
        database = GlobalContext.get().get(),
        store = FileSyncStateStore(FileSyncStateStore.inFolder(File(XdgUtils.getXdgDataHome(), "soundsphere"))),
        scope = AppState.scope,
    )
}

/** Uses the account's name in Listen Together until another one is chosen. */
fun useAccountNameInRooms() {
    AppState.scope.launch {
        snapshotFlow { SoundsphereAccount.profile?.username }.collect { name ->
            val rooms = ListenTogetherState.listenTogetherManager
            if (name != null && rooms.username.value.isBlank()) rooms.setUsername(name)
        }
    }
}
