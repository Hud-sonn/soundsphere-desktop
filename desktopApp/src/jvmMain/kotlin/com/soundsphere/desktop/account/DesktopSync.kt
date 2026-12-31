package com.soundsphere.desktop.account

import com.metrolist.desktop.state.app.AppState
import com.metrolist.shared.utils.XdgUtils
import com.soundsphere.shared.sync.FileSyncStateStore
import com.soundsphere.shared.sync.SoundsphereSync
import org.koin.core.context.GlobalContext
import java.io.File

val desktopSync: SoundsphereSync by lazy {
    SoundsphereSync(
        database = GlobalContext.get().get(),
        store = FileSyncStateStore(FileSyncStateStore.inFolder(File(XdgUtils.getXdgDataHome(), "soundsphere"))),
        scope = AppState.scope,
    )
}
