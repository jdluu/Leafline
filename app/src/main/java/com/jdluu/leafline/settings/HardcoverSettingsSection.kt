package com.jdluu.leafline.settings

import com.jdluu.leafline.R
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jdluu.leafline.di.appContainer
import com.jdluu.leafline.hardcover.HardcoverConfig
import com.jdluu.leafline.hardcover.HardcoverConfigStore
import com.jdluu.leafline.hardcover.HardcoverSignIn
import com.jdluu.leafline.hardcover.HardcoverSignInProgress
import com.jdluu.leafline.sync.SyncWorker
import com.jdluu.leafline.theme.Spacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Opt-in Hardcover sync.
 *
 * "Connect" runs the OAuth flow, which keeps a refresh token so the connection does
 * not expire mid-read. Connecting sends nothing on its own: the switch is the opt-in,
 * and each book's details can then keep that one book out.
 */
@Composable
internal fun HardcoverSection(onMessage: (String) -> Unit = {}) {
    val context = LocalContext.current
    remember { context.appContainer.hardcoverConfigStore }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val stored by HardcoverConfigStore.state.collectAsStateWithLifecycle()
    val signIn by HardcoverSignInProgress.state.collectAsStateWithLifecycle()
    // A sign-in under way is reported inside the section, so it opens to show it.
    LaunchedEffect(signIn) {
        if (signIn != null) expanded = true
    }
    ExpandableSettingsSection(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        header = { toggle ->
            SettingsSectionHeading(stringResource(R.string.hardcover_settings_hardcover))
            SettingsRow(
                title = stringResource(R.string.hardcover_settings_reading_progress),
                summary = when {
                    stored == null -> stringResource(R.string.hardcover_settings_not_set_up)
                    stored!!.needsReauthorization -> stringResource(R.string.hardcover_settings_sign_in_again)
                    !stored!!.enabled -> stringResource(R.string.hardcover_settings_connected_paused)
                    else -> stringResource(R.string.hardcover_settings_sending_progress)
                },
                onClick = toggle,
                trailing = {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
        }
    ) {
        HardcoverForm(stored = stored, onMessage = onMessage)
    }
}

@Composable
private fun HardcoverForm(stored: HardcoverConfig?, onMessage: (String) -> Unit) {
    val stringRes = LocalResources.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val coordinator = remember { context.appContainer.hardcoverOAuth }

    var working by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<SettingsStatus?>(null) }
    val signIn by HardcoverSignInProgress.state.collectAsStateWithLifecycle()

    // Every step of a sign-in is said here, because the browser can fail to bring the
    // reader back and the form would otherwise look exactly as it did before.
    LaunchedEffect(signIn) {
        signIn?.let { status = signInStatus(stringRes, it) }
    }
    // Back from the browser with no reply: wait briefly, since a redirect on its way
    // arrives just after the app resumes, then say the sign-in never came back.
    LifecycleResumeEffect(Unit) {
        val check = scope.launch {
            delay(SIGN_IN_REPLY_GRACE_MILLIS)
            HardcoverSignInProgress.returnedWithoutReply()
        }
        onPauseOrDispose { check.cancel() }
    }
    // A finished sign-in is news once; opening the section later shows where things stand.
    DisposableEffect(Unit) {
        onDispose {
            when (HardcoverSignInProgress.state.value) {
                is HardcoverSignIn.Connected, is HardcoverSignIn.Failed, HardcoverSignIn.NoReply ->
                    HardcoverSignInProgress.clear()
                else -> Unit
            }
        }
    }

    fun noBrowser() {
        val message = stringRes.getString(R.string.hardcover_sign_in_no_browser)
        HardcoverSignInProgress.failed(message)
        onMessage(message)
    }

    fun startSignIn() {
        val url = coordinator.startAuthorization()
        if (url == null) {
            status = SettingsStatus(stringRes.getString(R.string.hardcover_settings_hardcover_sign_in_is_not_configured), StatusKind.FAILURE)
        } else {
            HardcoverSignInProgress.started()
            try {
                uriHandler.openUri(url)
            } catch (e: IllegalArgumentException) {
                // Compose reports a phone with no browser to take the page this way,
                // wrapping the ActivityNotFoundException.
                noBrowser()
            } catch (e: android.content.ActivityNotFoundException) {
                noBrowser()
            }
        }
    }

    fun persist(next: HardcoverConfig) {
        HardcoverConfigStore.config = next
        context.appContainer.hardcoverConfigStore.save(next)
        SyncWorker.updateSchedule(context)
    }

    val connected = stored != null && (stored.token.isNotBlank() || stored.needsReauthorization)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        if (coordinator.isConfigured) {
            if (!connected) {
                Text(
                    stringResource(R.string.hardcover_settings_sign_in_to_send_your_reading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = { startSignIn() },
                    enabled = !working && signIn != HardcoverSignIn.Finishing
                ) {
                    Text(stringResource(R.string.hardcover_settings_connect_to_hardcover))
                }
            } else {
                Text(
                    text = when {
                        stored!!.needsReauthorization -> stringResource(R.string.hardcover_settings_hardcover_needs_you_to_sign_in)
                        stored.userId != null -> stringResource(R.string.hardcover_settings_connected_as_hardcover_user, stored.userId.toString())
                        else -> stringResource(R.string.hardcover_settings_connected_to_hardcover)
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                // Wraps at large text sizes rather than squeezing a label mid-word.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    if (stored.needsReauthorization) {
                        Button(
                            onClick = { startSignIn() },
                            enabled = signIn != HardcoverSignIn.Finishing
                        ) { Text(stringResource(R.string.hardcover_settings_sign_in_again)) }
                    }
                    TextButton(
                        onClick = {
                            working = true
                            scope.launch {
                                try {
                                    coordinator.disconnect()
                                    HardcoverSignInProgress.clear()
                                    status = SettingsStatus(stringRes.getString(R.string.hardcover_settings_disconnected_from_hardcover), StatusKind.SUCCESS)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    status = SettingsStatus(stringRes.hardcoverFailureText(e, R.string.hardcover_settings_could_not_disconnect), StatusKind.FAILURE)
                                } finally {
                                    working = false
                                }
                            }
                        },
                        enabled = !working
                    ) { Text(stringResource(R.string.hardcover_settings_disconnect)) }
                }
            }
        } else {
            Text(
                stringResource(R.string.hardcover_settings_this_build_has_no_hardcover_oauth),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        stored?.takeIf { connected && !it.needsReauthorization }?.let { activeConfig ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.hardcover_settings_send_reading_progress),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f).padding(end = Spacing.sm)
                )
                Switch(
                    checked = activeConfig.enabled,
                    onCheckedChange = { next ->
                        persist(activeConfig.copy(enabled = next))
                        status = SettingsStatus(if (next) stringRes.getString(R.string.hardcover_settings_sending_progress) else stringRes.getString(R.string.hardcover_settings_paused), StatusKind.INFO)
                    }
                )
            }
            if (activeConfig.enabled) {
                Text(
                    stringResource(R.string.hardcover_settings_every_book_with_a_matching_isbn),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        status?.let { SettingsStatusLine(it) }
    }
}

/** How long a resumed app waits for a sign-in the browser may still be handing back. */
private const val SIGN_IN_REPLY_GRACE_MILLIS = 1_500L

/** The status line for a step of a sign-in started from this form. */
private fun signInStatus(res: android.content.res.Resources, signIn: HardcoverSignIn): SettingsStatus =
    when (signIn) {
        HardcoverSignIn.Waiting ->
            SettingsStatus(res.getString(R.string.hardcover_sign_in_waiting), StatusKind.INFO)
        HardcoverSignIn.NoReply ->
            SettingsStatus(res.getString(R.string.hardcover_sign_in_no_reply), StatusKind.FAILURE)
        HardcoverSignIn.Finishing ->
            SettingsStatus(res.getString(R.string.hardcover_sign_in_finishing), StatusKind.INFO)
        is HardcoverSignIn.Connected -> SettingsStatus(
            signIn.userId?.let { res.getString(R.string.hardcover_connected_as, it.toString()) }
                ?: res.getString(R.string.hardcover_connected),
            StatusKind.SUCCESS
        )
        is HardcoverSignIn.Failed -> SettingsStatus(signIn.message, StatusKind.FAILURE)
    }

/**
 * The sentence for a failed Hardcover call: a known cause in plain words, otherwise
 * [fallback]. The exception's own text is for the log.
 */
internal fun android.content.res.Resources.hardcoverFailureText(
    error: Throwable,
    @androidx.annotation.StringRes fallback: Int
): String = getString(
    when (com.jdluu.leafline.hardcover.hardcoverFailureOf(error)) {
        com.jdluu.leafline.hardcover.HardcoverFailure.UNREACHABLE -> R.string.hardcover_unreachable
        com.jdluu.leafline.hardcover.HardcoverFailure.TOKEN_REJECTED -> R.string.hardcover_token_not_accepted
        com.jdluu.leafline.hardcover.HardcoverFailure.BUSY -> R.string.hardcover_busy
        com.jdluu.leafline.hardcover.HardcoverFailure.OTHER -> fallback
    }
)

/**
 * Why Hardcover sign-in failed, always in Leafline's own words. The redirect that carries a
 * refusal can come from any app, so its text is never shown.
 */
internal fun android.content.res.Resources.hardcoverSignInProblemText(
    e: com.jdluu.leafline.hardcover.HardcoverOAuthException
): String = when (e.problem) {
    com.jdluu.leafline.hardcover.SignInProblem.NOT_STARTED_HERE -> getString(R.string.hardcover_problem_not_started_here)
    com.jdluu.leafline.hardcover.SignInProblem.MISMATCH -> getString(R.string.hardcover_problem_mismatch)
    com.jdluu.leafline.hardcover.SignInProblem.NOT_CONFIGURED -> getString(R.string.hardcover_problem_not_configured)
    com.jdluu.leafline.hardcover.SignInProblem.TOKEN_REJECTED -> getString(R.string.hardcover_problem_token_rejected)
    // Declining on Hardcover's page is a choice, not a fault, and is said as one.
    com.jdluu.leafline.hardcover.SignInProblem.REFUSED -> if (e.errorCode == "access_denied") {
        getString(R.string.hardcover_problem_declined)
    } else {
        getString(R.string.hardcover_problem_refused)
    }
    com.jdluu.leafline.hardcover.SignInProblem.PROFILE_UNREADABLE -> getString(R.string.hardcover_problem_profile)
    null -> hardcoverFailureText(e, R.string.hardcover_sign_in_try_again)
}
