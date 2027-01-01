package com.soundsphere.desktop.welcome

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.metrolist.desktop.ui.screens.DesktopOnboarding
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.welcome_sign_in_later
import com.metrolist.shared.generated.resources.welcome_skip
import com.soundsphere.desktop.account.SignedOutContent
import com.soundsphere.desktop.ui.SmallText
import com.soundsphere.shared.account.SoundsphereAccount
import org.jetbrains.compose.resources.stringResource

/** Narrower windows show only the sign-in. */
private val splitWidth = 820.dp

/** The first thing anyone sees: the animated welcome, and beside it an optional sign-in followed by the setup. */
@Composable
fun FirstStart(onComplete: (openLogin: Boolean) -> Unit) {
    var askedToSignIn by rememberSaveable { mutableStateOf(false) }
    val isSignedIn = SoundsphereAccount.profile != null
    LaunchedEffect(isSignedIn) { if (isSignedIn) askedToSignIn = true }

    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val isSplit = maxWidth >= splitWidth
            Row(Modifier.fillMaxSize()) {
                if (isSplit) BrandSplash(Modifier.weight(0.8f).fillMaxHeight())
                Crossfade(askedToSignIn, Modifier.weight(1f).fillMaxHeight()) { asked ->
                    if (asked) DesktopOnboarding(onComplete) else OptionalSignIn(onSkip = { askedToSignIn = true })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OptionalSignIn(onSkip: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(32.dp).widthIn(max = 420.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SignedOutContent(onDismiss = null)
            HorizontalDivider()
            OutlinedButton(onClick = onSkip, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.welcome_skip))
            }
            SmallText(stringResource(Res.string.welcome_sign_in_later))
        }
    }
}
