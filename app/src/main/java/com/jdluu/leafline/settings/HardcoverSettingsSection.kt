package com.jdluu.leafline.settings

import com.jdluu.leafline.R
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jdluu.leafline.di.appContainer
import com.jdluu.leafline.hardcover.HardcoverConfig
import com.jdluu.leafline.hardcover.HardcoverConfigStore
import com.jdluu.leafline.hardcover.HardcoverTrackingMode
import com.jdluu.leafline.sync.SyncWorker
import com.jdluu.leafline.theme.LeaflineTextField
import com.jdluu.leafline.theme.Spacing
import com.jdluu.leafline.theme.leaflineEnterTransition
import com.jdluu.leafline.theme.leaflineExitTransition
import com.jdluu.leafline.theme.rememberReduceMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Opt-in Hardcover sync.
 *
 * Two ways in: "Connect" runs the OAuth flow, which is the normal path and keeps a
 * refresh token so the connection does not expire mid-read; pasting a personal API
 * token stays available underneath for anyone who already has one, or for builds
 * with no OAuth app registered.
 *
 * Neither path sends anything on its own: the switch is the opt-in.
 */
@Composable
internal fun HardcoverSection() {
    val context = LocalContext.current
    remember { context.appContainer.hardcoverConfigStore }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val stored by HardcoverConfigStore.state.collectAsStateWithLifecycle()
    val reduceMotion = rememberReduceMotion()

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSectionHeading(stringResource(R.string.hardcover_settings_hardcover))
        SettingsRow(
            title = stringResource(R.string.hardcover_settings_reading_progress),
            summary = when {
                stored == null -> stringResource(R.string.hardcover_settings_not_set_up)
                stored!!.needsReauthorization -> stringResource(R.string.hardcover_settings_sign_in_again)
                !stored!!.enabled -> stringResource(R.string.hardcover_settings_connected_paused)
                else -> stringResource(R.string.hardcover_settings_sending_progress)
            },
            onClick = { expanded = !expanded },
            trailing = {
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )
        AnimatedVisibility(
            visible = expanded,
            enter = leaflineEnterTransition(reduceMotion),
            exit = leaflineExitTransition(reduceMotion)
        ) {
            HardcoverForm(stored = stored)
        }
    }
}

/**
 * Asks once whether one book may be sent to Hardcover.
 *
 * Dismissing is deliberately not an answer: it opens the book and records nothing, so
 * an accidental tap does not silently opt a book out for good.
 */
@Composable
fun HardcoverTrackingPrompt(
    onAnswer: (tracked: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.hardcover_settings_send_this_book_to_hardcover)) },
        text = {
            Text(
                stringResource(R.string.hardcover_settings_leafline_can_send_this_book_s)
            )
        },
        confirmButton = {
            TextButton(onClick = { onAnswer(true) }) { Text(stringResource(R.string.hardcover_settings_send)) }
        },
        dismissButton = {
            TextButton(onClick = { onAnswer(false) }) { Text(stringResource(R.string.hardcover_settings_don_t_send)) }
        }
    )
}

/**
 * Which books are allowed to reach Hardcover.
 *
 * "All books" is the default because switching sync on is already the consent;
 * asking about each book would be a second question the reader has effectively
 * answered. "Ask each book" exists for people who want to keep some out.
 */
@Composable
private fun HardcoverTrackingModePicker(
    mode: HardcoverTrackingMode,
    onModeChange: (HardcoverTrackingMode) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Text(
            stringResource(R.string.hardcover_settings_track_books),
            style = MaterialTheme.typography.bodyMedium
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            val options = listOf(
                HardcoverTrackingMode.ALL_BOOKS to stringResource(R.string.library_all_books),
                HardcoverTrackingMode.ASK_EACH_BOOK to stringResource(R.string.hardcover_settings_ask_each_book),
                HardcoverTrackingMode.OFF to stringResource(R.string.reader_utility_off)
            )
            options.forEach { (option, label) ->
                FilterChip(
                    selected = mode == option,
                    onClick = { onModeChange(option) },
                    label = { Text(label) }
                )
            }
        }
        Text(
            text = when (mode) {
                HardcoverTrackingMode.ALL_BOOKS ->
                    stringResource(R.string.hardcover_settings_every_book_with_a_matching_isbn)
                HardcoverTrackingMode.ASK_EACH_BOOK ->
                    stringResource(R.string.hardcover_settings_you_are_asked_once_for_each)
                HardcoverTrackingMode.OFF ->
                    stringResource(R.string.hardcover_settings_nothing_is_sent_your_hardcover_connection)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun HardcoverForm(stored: HardcoverConfig?) {
    val stringRes = LocalResources.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val coordinator = remember { context.appContainer.hardcoverOAuth }

    var token by remember(stored?.token) { mutableStateOf(stored?.token.orEmpty()) }
    var tokenVisible by remember { mutableStateOf(false) }
    var showTokenEntry by rememberSaveable { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<SettingsStatus?>(null) }
    var trackingMode by remember { mutableStateOf(context.appContainer.hardcoverTracking.mode()) }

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
                    onClick = {
                        val url = coordinator.startAuthorization()
                        if (url == null) {
                            status = SettingsStatus(stringRes.getString(R.string.hardcover_settings_hardcover_sign_in_is_not_configured), StatusKind.FAILURE)
                        } else {
                            uriHandler.openUri(url)
                        }
                    },
                    enabled = !working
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
                            onClick = {
                                val url = coordinator.startAuthorization()
                                if (url == null) {
                                    status = SettingsStatus(stringRes.getString(R.string.hardcover_settings_hardcover_sign_in_is_not_configured), StatusKind.FAILURE)
                                } else {
                                    uriHandler.openUri(url)
                                }
                            }
                        ) { Text(stringResource(R.string.hardcover_settings_sign_in_again)) }
                    }
                    TextButton(
                        onClick = {
                            working = true
                            scope.launch {
                                try {
                                    coordinator.disconnect()
                                    token = ""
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
                HardcoverTrackingModePicker(
                    mode = trackingMode,
                    onModeChange = { mode ->
                        trackingMode = mode
                        context.appContainer.hardcoverTracking.setMode(mode)
                    }
                )
            }
        }

        TextButton(onClick = { showTokenEntry = !showTokenEntry }) {
            Text(if (showTokenEntry) stringResource(R.string.hardcover_settings_hide_api_token_option) else stringResource(R.string.hardcover_settings_use_an_api_token_instead))
        }

        if (showTokenEntry) {
            Text(
                stringResource(R.string.hardcover_settings_create_a_token_at_hardcover_app),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LeaflineTextField(
                value = token,
                onValueChange = {
                    token = it
                    status = null
                },
                label = stringResource(R.string.hardcover_settings_api_token),
                modifier = Modifier.fillMaxWidth(),
                visualTransformation = if (tokenVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    IconButton(onClick = { tokenVisible = !tokenVisible }) {
                        Icon(
                            imageVector = if (tokenVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (tokenVisible) stringResource(R.string.hardcover_settings_hide_token) else stringResource(R.string.hardcover_settings_show_token)
                        )
                    }
                }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Button(
                    onClick = {
                        val clean = token.trim()
                        if (clean.isEmpty() || working) return@Button
                        working = true
                        status = null
                        scope.launch {
                            try {
                                val userId = context.appContainer.hardcoverApi.userId(clean)
                                // Saving a token leaves the switch as it was, so the
                                // integration still only runs when the reader turns it on.
                                persist(
                                    HardcoverConfig.apiToken(
                                        token = clean,
                                        userId = userId,
                                        enabled = stored?.enabled ?: false
                                    )
                                )
                                status = SettingsStatus(stringRes.getString(R.string.hardcover_settings_connected_as_hardcover_user_2, userId.toString()), StatusKind.SUCCESS)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                status = SettingsStatus(stringRes.hardcoverFailureText(e, R.string.hardcover_settings_could_not_reach_hardcover), StatusKind.FAILURE)
                            } finally {
                                working = false
                            }
                        }
                    },
                    enabled = token.isNotBlank() && !working
                ) {
                    Text(if (working) stringResource(R.string.hardcover_settings_checking_u2026) else stringResource(R.string.hardcover_settings_test_and_save))
                }
            }
        }

        status?.let { SettingsStatusLine(it) }
    }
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
