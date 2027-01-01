@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.soundsphere.desktop.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.account_sign_in
import com.metrolist.shared.generated.resources.action_logout
import com.metrolist.shared.generated.resources.back
import com.metrolist.shared.generated.resources.close
import com.metrolist.shared.generated.resources.soundsphere_account
import com.metrolist.shared.generated.resources.soundsphere_account_check_email
import com.metrolist.shared.generated.resources.soundsphere_account_code
import com.metrolist.shared.generated.resources.soundsphere_account_code_resent
import com.metrolist.shared.generated.resources.soundsphere_account_code_sent
import com.metrolist.shared.generated.resources.soundsphere_account_create
import com.metrolist.shared.generated.resources.soundsphere_account_create_hint
import com.metrolist.shared.generated.resources.soundsphere_account_email
import com.metrolist.shared.generated.resources.soundsphere_account_failed
import com.metrolist.shared.generated.resources.soundsphere_account_forgot
import com.metrolist.shared.generated.resources.soundsphere_account_forgot_hint
import com.metrolist.shared.generated.resources.soundsphere_account_have_one
import com.metrolist.shared.generated.resources.soundsphere_account_hide_password
import com.metrolist.shared.generated.resources.soundsphere_account_new_here
import com.metrolist.shared.generated.resources.soundsphere_account_new_password
import com.metrolist.shared.generated.resources.soundsphere_account_offline
import com.metrolist.shared.generated.resources.soundsphere_account_password
import com.metrolist.shared.generated.resources.soundsphere_account_password_hint
import com.metrolist.shared.generated.resources.soundsphere_account_resend
import com.metrolist.shared.generated.resources.soundsphere_account_reset
import com.metrolist.shared.generated.resources.soundsphere_account_reset_done
import com.metrolist.shared.generated.resources.soundsphere_account_reset_sent
import com.metrolist.shared.generated.resources.soundsphere_account_send_code
import com.metrolist.shared.generated.resources.soundsphere_account_session_ended
import com.metrolist.shared.generated.resources.soundsphere_account_show_password
import com.metrolist.shared.generated.resources.soundsphere_account_sign_in_hint
import com.metrolist.shared.generated.resources.soundsphere_account_sign_out_hint
import com.metrolist.shared.generated.resources.soundsphere_account_signed_in
import com.metrolist.shared.generated.resources.soundsphere_account_too_many_tries
import com.metrolist.shared.generated.resources.soundsphere_account_username
import com.metrolist.shared.generated.resources.soundsphere_account_username_hint
import com.metrolist.shared.generated.resources.soundsphere_account_verify
import com.metrolist.shared.generated.resources.soundsphere_account_wrong_password
import com.metrolist.shared.generated.resources.soundsphere_sync_description
import com.metrolist.shared.generated.resources.soundsphere_sync_failed
import com.metrolist.shared.generated.resources.soundsphere_sync_full
import com.metrolist.shared.generated.resources.soundsphere_sync_last
import com.metrolist.shared.generated.resources.soundsphere_sync_now
import com.metrolist.shared.generated.resources.soundsphere_sync_offline
import com.metrolist.shared.generated.resources.soundsphere_sync_running
import com.metrolist.shared.generated.resources.soundsphere_sync_title
import com.metrolist.shared.ui.components.Dialog
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.soundsphere.shared.account.SoundsphereAccount
import com.soundsphere.shared.account.SoundsphereApiException
import com.soundsphere.shared.account.SoundsphereProfile
import com.soundsphere.shared.sync.SyncProblem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// The limits the server enforces.
private const val MIN_USERNAME = 3
private const val MIN_PASSWORD = 8
private const val MIN_CODE = 6
private const val MAX_CODE = 8
private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_TOO_MANY_REQUESTS = 429

private enum class AccountStep { SIGN_IN, REGISTER, VERIFY, FORGOT, RESET }

@Composable
fun SoundsphereAccountDialog(onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val profile = SoundsphereAccount.profile
                if (profile == null) SignedOutContent(onDismiss) else SignedInContent(profile, onDismiss)
            }
        }
    }
}

@Composable
private fun SignedInContent(
    profile: SoundsphereProfile,
    onDismiss: () -> Unit,
) {
    Heading(stringResource(Res.string.soundsphere_account), stringResource(Res.string.soundsphere_account_signed_in), onDismiss)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(profile.username, style = MaterialTheme.typography.titleLarge)
        Text(profile.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    SyncStatusRow()
    Text(
        stringResource(Res.string.soundsphere_account_sign_out_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(
        onClick = SoundsphereAccount::signOut,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(Res.string.action_logout))
    }
}

@Composable
private fun SyncStatusRow() {
    val status by desktopSync.status.collectAsState()
    val lastSynced = status.lastSyncedAt
    val detail =
        when {
            status.running -> stringResource(Res.string.soundsphere_sync_running)
            status.problem == SyncProblem.OFFLINE -> stringResource(Res.string.soundsphere_sync_offline)
            status.problem == SyncProblem.ACCOUNT_FULL -> stringResource(Res.string.soundsphere_sync_full)
            status.problem == SyncProblem.FAILED -> stringResource(Res.string.soundsphere_sync_failed)
            lastSynced != null -> stringResource(Res.string.soundsphere_sync_last, formatSyncTime(lastSynced))
            else -> stringResource(Res.string.soundsphere_sync_description)
        }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(Res.string.soundsphere_sync_title), style = MaterialTheme.typography.titleMedium)
            Text(
                detail,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Button(onClick = desktopSync::syncNow, enabled = !status.running, shapes = ButtonDefaults.shapes()) {
            Text(stringResource(Res.string.soundsphere_sync_now))
        }
    }
}

internal fun formatSyncTime(epochMs: Long): String {
    val time = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
    val today = time.toLocalDate() == LocalDate.now()
    val format =
        if (today) {
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        } else {
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        }
    return time.format(format)
}

/** Sign-in, sign-up and password reset. Without [onDismiss] there is no close button. */
@Composable
internal fun SignedOutContent(onDismiss: (() -> Unit)?) {
    var step by remember { mutableStateOf(AccountStep.SIGN_IN) }
    var email by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val api = SoundsphereAccount.api
    val address = email.trim()

    fun goTo(next: AccountStep) {
        step = next
        error = null
        notice = null
        code = ""
        if (next != AccountStep.VERIFY) password = ""
    }

    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        notice = null
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = describe(e, step)
            } finally {
                busy = false
            }
        }
    }

    // Read when Enter is pressed, because fast typing can be ahead of what is on screen.
    fun isReady() =
        '@' in email &&
            when (step) {
                AccountStep.SIGN_IN -> password.isNotEmpty()
                AccountStep.REGISTER -> username.trim().length >= MIN_USERNAME && password.length >= MIN_PASSWORD
                AccountStep.VERIFY -> code.length >= MIN_CODE
                AccountStep.FORGOT -> true
                AccountStep.RESET -> code.length >= MIN_CODE && password.length >= MIN_PASSWORD
            }
    val submit = {
        if (isReady()) {
            val address = email.trim()
            run {
                when (step) {
                    AccountStep.SIGN_IN -> {
                        SoundsphereAccount.signIn(api.login(address, password))
                    }

                    AccountStep.REGISTER -> {
                        api.register(address, password, username.trim())
                        goTo(AccountStep.VERIFY)
                    }

                    AccountStep.VERIFY -> {
                        SoundsphereAccount.signIn(api.verify(address, code))
                    }

                    AccountStep.FORGOT -> {
                        api.forgotPassword(address)
                        goTo(AccountStep.RESET)
                    }

                    AccountStep.RESET -> {
                        api.resetPassword(address, code, password)
                        goTo(AccountStep.SIGN_IN)
                        notice = getString(Res.string.soundsphere_account_reset_done)
                    }
                }
            }
        }
    }

    Heading(
        title =
            stringResource(
                when (step) {
                    AccountStep.SIGN_IN -> Res.string.soundsphere_account
                    AccountStep.REGISTER -> Res.string.soundsphere_account_create
                    AccountStep.VERIFY -> Res.string.soundsphere_account_check_email
                    AccountStep.FORGOT, AccountStep.RESET -> Res.string.soundsphere_account_reset
                },
            ),
        subtitle =
            when (step) {
                AccountStep.SIGN_IN -> stringResource(Res.string.soundsphere_account_sign_in_hint)
                AccountStep.REGISTER -> stringResource(Res.string.soundsphere_account_create_hint)
                AccountStep.VERIFY -> stringResource(Res.string.soundsphere_account_code_sent, address)
                AccountStep.FORGOT -> stringResource(Res.string.soundsphere_account_forgot_hint)
                AccountStep.RESET -> stringResource(Res.string.soundsphere_account_reset_sent, address)
            },
        onDismiss = onDismiss,
    )

    val firstField = remember { FocusRequester() }
    LaunchedEffect(step) { firstField.requestFocus() }
    when (step) {
        AccountStep.SIGN_IN -> {
            EmailField(email, busy, submit, Modifier.focusRequester(firstField)) { email = it }
            PasswordField(password, Res.string.soundsphere_account_password, null, busy, submit) { password = it }
        }

        AccountStep.REGISTER -> {
            Field(
                value = username,
                label = Res.string.soundsphere_account_username,
                hint = Res.string.soundsphere_account_username_hint,
                readOnly = busy,
                onSubmit = submit,
                modifier = Modifier.focusRequester(firstField),
            ) { username = it }
            EmailField(email, busy, submit) { email = it }
            PasswordField(
                password,
                Res.string.soundsphere_account_password,
                Res.string.soundsphere_account_password_hint,
                busy,
                submit,
            ) { password = it }
        }

        AccountStep.VERIFY -> {
            CodeField(code, busy, submit, Modifier.focusRequester(firstField)) { code = it }
        }

        AccountStep.FORGOT -> {
            EmailField(email, busy, submit, Modifier.focusRequester(firstField)) { email = it }
        }

        AccountStep.RESET -> {
            CodeField(code, busy, submit, Modifier.focusRequester(firstField)) { code = it }
            PasswordField(
                password,
                Res.string.soundsphere_account_new_password,
                Res.string.soundsphere_account_password_hint,
                busy,
                submit,
            ) { password = it }
        }
    }

    val sessionEnded = SoundsphereAccount.sessionEnded && step == AccountStep.SIGN_IN
    val message = error ?: notice ?: if (sessionEnded) stringResource(Res.string.soundsphere_account_session_ended) else null
    message?.let {
        Text(
            it,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
    }

    Button(
        onClick = submit,
        enabled = isReady() && !busy,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (busy) {
            CircularWavyProgressIndicator(Modifier.widthIn(max = 24.dp))
        } else {
            Text(
                stringResource(
                    when (step) {
                        AccountStep.SIGN_IN -> Res.string.account_sign_in
                        AccountStep.REGISTER -> Res.string.soundsphere_account_create
                        AccountStep.VERIFY -> Res.string.soundsphere_account_verify
                        AccountStep.FORGOT -> Res.string.soundsphere_account_send_code
                        AccountStep.RESET -> Res.string.soundsphere_account_reset
                    },
                ),
            )
        }
    }

    when (step) {
        AccountStep.SIGN_IN -> {
            LinkButton(Res.string.soundsphere_account_forgot, !busy) { goTo(AccountStep.FORGOT) }
            LinkButton(Res.string.soundsphere_account_new_here, !busy) { goTo(AccountStep.REGISTER) }
        }

        AccountStep.REGISTER -> {
            LinkButton(Res.string.soundsphere_account_have_one, !busy) { goTo(AccountStep.SIGN_IN) }
        }

        AccountStep.VERIFY -> {
            LinkButton(Res.string.soundsphere_account_resend, !busy) {
                run {
                    api.resendCode(address)
                    notice = getString(Res.string.soundsphere_account_code_resent)
                }
            }
            LinkButton(Res.string.back, !busy) { goTo(AccountStep.REGISTER) }
        }

        AccountStep.FORGOT, AccountStep.RESET -> {
            LinkButton(Res.string.back, !busy) { goTo(AccountStep.SIGN_IN) }
        }
    }
}

private suspend fun describe(
    error: Exception,
    step: AccountStep,
): String =
    when (error) {
        is SoundsphereApiException -> {
            when {
                step == AccountStep.SIGN_IN && error.status == HTTP_UNAUTHORIZED -> getString(Res.string.soundsphere_account_wrong_password)
                error.detail != null -> error.detail.orEmpty()
                error.status == HTTP_TOO_MANY_REQUESTS -> getString(Res.string.soundsphere_account_too_many_tries)
                else -> getString(Res.string.soundsphere_account_failed)
            }
        }

        is IOException -> {
            getString(Res.string.soundsphere_account_offline)
        }

        else -> {
            getString(Res.string.soundsphere_account_failed)
        }
    }

@Composable
private fun Heading(
    title: String,
    subtitle: String,
    onDismiss: (() -> Unit)?,
) {
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onDismiss != null) {
            IconButton(onClick = onDismiss) {
                Icon(MetrolistIcons.Outlined.Close, contentDescription = stringResource(Res.string.close))
            }
        }
    }
}

@Composable
private fun EmailField(
    value: String,
    readOnly: Boolean,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit,
) = Field(
    value = value,
    label = Res.string.soundsphere_account_email,
    readOnly = readOnly,
    onSubmit = onSubmit,
    modifier = modifier,
    keyboardType = KeyboardType.Email,
    onValueChange = onValueChange,
)

@Composable
private fun CodeField(
    value: String,
    readOnly: Boolean,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit,
) = Field(
    value = value,
    label = Res.string.soundsphere_account_code,
    readOnly = readOnly,
    onSubmit = onSubmit,
    modifier = modifier,
    keyboardType = KeyboardType.Number,
    onValueChange = { onValueChange(it.filter(Char::isDigit).take(MAX_CODE)) },
)

@Composable
private fun PasswordField(
    value: String,
    label: StringResource,
    hint: StringResource?,
    readOnly: Boolean,
    onSubmit: () -> Unit,
    onValueChange: (String) -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    Field(
        value = value,
        label = label,
        hint = hint,
        readOnly = readOnly,
        onSubmit = onSubmit,
        keyboardType = KeyboardType.Password,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) MetrolistIcons.Filled.VisibilityOff else MetrolistIcons.Filled.Visibility,
                    contentDescription =
                        stringResource(
                            if (visible) Res.string.soundsphere_account_hide_password else Res.string.soundsphere_account_show_password,
                        ),
                )
            }
        },
        onValueChange = onValueChange,
    )
}

@Composable
private fun Field(
    value: String,
    label: StringResource,
    readOnly: Boolean,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    hint: StringResource? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        supportingText = hint?.let { { Text(stringResource(it)) } },
        readOnly = readOnly,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, autoCorrectEnabled = false, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun LinkButton(
    label: StringResource,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, enabled = enabled, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(label))
    }
}
