/**
 * Soundsphere Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.soundsphere.desktop.mascot

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.LocalVisualWorkActive
import com.metrolist.shared.ui.navigation.rememberNavigationMotion
import com.soundsphere.shared.mascot.Mascot
import com.soundsphere.shared.mascot.MascotMood
import com.soundsphere.shared.mascot.SongBeat

/** The mascot, which stands on the player bar. It never takes clicks, so what lies behind it still works. */
@Composable
fun MascotOnPlayer(modifier: Modifier = Modifier) {
    if (!Settings.shared.showMascot) return
    val isWindowVisible by LocalVisualWorkActive.current.collectAsState()
    if (!isWindowVisible) return

    DisposableEffect(Unit) {
        SongBeat.isWanted = true
        onDispose { SongBeat.isWanted = false }
    }
    Mascot(
        mood =
            when {
                !PlayerState.isPlaying -> MascotMood.SLEEPING
                PlayerState.isPlaybackLoading -> MascotMood.LOADING
                else -> MascotMood.DANCING
            },
        beat = SongBeat::current,
        moves = rememberNavigationMotion().enabled,
        modifier = modifier.size(width = 54.dp, height = 63.dp),
    )
}
