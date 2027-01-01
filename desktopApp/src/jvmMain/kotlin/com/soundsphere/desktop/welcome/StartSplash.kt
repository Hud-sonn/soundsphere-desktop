package com.soundsphere.desktop.welcome

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import com.metrolist.desktop.state.content.HomeState
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.navigation.rememberNavigationMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.lang.management.ManagementFactory

private const val SHOWN_AT_LEAST_MS = 1_500L
private const val SHOWN_AT_MOST_MS = 4_000L
private const val LEAVING_MS = 650

/** A window opened later than this, from the tray, doesn't get the splash. */
private const val STARTING_MS = 30_000L

private object StartSplashState {
    // The first start shows the same welcome beside the sign-in instead.
    var isShowing by mutableStateOf(
        Settings.shared.desktopOnboardingComplete && ManagementFactory.getRuntimeMXBean().uptime < STARTING_MS,
    )
}

/** Covers the window with the animated welcome until Home has loaded. A click takes it away. */
@Composable
fun StartSplash() {
    LaunchedEffect(Unit) {
        if (!StartSplashState.isShowing) return@LaunchedEffect
        delay(SHOWN_AT_LEAST_MS)
        withTimeoutOrNull(SHOWN_AT_MOST_MS - SHOWN_AT_LEAST_MS) { snapshotFlow { HomeState.isHomeLoading }.first { !it } }
        StartSplashState.isShowing = false
    }
    val leaving =
        if (rememberNavigationMotion().enabled) {
            fadeOut(tween(LEAVING_MS)) + scaleOut(tween(LEAVING_MS), targetScale = 1.12f)
        } else {
            ExitTransition.None
        }
    AnimatedVisibility(StartSplashState.isShowing, exit = leaving) {
        BrandSplash(
            Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) {
                StartSplashState.isShowing = false
            },
        )
    }
}
