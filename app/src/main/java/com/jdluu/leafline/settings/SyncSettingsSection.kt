package com.jdluu.leafline.settings

import com.jdluu.leafline.R
import com.jdluu.leafline.sendsCredentialsInTheClear
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jdluu.leafline.di.appContainer
import com.jdluu.leafline.sync.KoreaderSyncConfig
import com.jdluu.leafline.sync.KoreaderSyncConfigStore
import com.jdluu.leafline.sync.SyncWorker
import com.jdluu.leafline.sync.isKoreaderServerUrlValid
import com.jdluu.leafline.sync.KoreaderSyncSummary
import com.jdluu.leafline.sync.koreaderSyncSummary
import com.jdluu.leafline.sync.koreaderConfigToSave
import com.jdluu.leafline.theme.FormPanel
import com.jdluu.leafline.theme.LeaflineTextField
import com.jdluu.leafline.theme.Spacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun SyncSection(onMessage: (String) -> Unit = {}) {
    val context = LocalContext.current
    // Touch the container once so saved settings land in the store before the
    // row summary reads it; otherwise a fresh process reports "Not set up".
    remember { context.appContainer.koreaderSyncConfigStore }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val stored by KoreaderSyncConfigStore.state.collectAsStateWithLifecycle()
    ExpandableSettingsSection(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        header = { toggle ->
            SettingsSectionHeading(stringResource(R.string.reader_utility_progress_sync))
            SettingsRow(
                title = stringResource(R.string.sync_settings_koreader_compatible_server),
                summary = when (val summary = koreaderSyncSummary(stored)) {
                    KoreaderSyncSummary.NotSetUp -> stringResource(R.string.sync_summary_not_set_up)
                    is KoreaderSyncSummary.On -> stringResource(R.string.sync_summary_on, summary.server)
                    is KoreaderSyncSummary.Off -> stringResource(R.string.sync_summary_off, summary.server)
                },
                onClick = toggle,
                trailing = {
                    Icon(
                        imageVector = if (expanded) {
                            Icons.Default.ExpandLess
                        } else {
                            Icons.Default.ExpandMore
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
        }
    ) {
        KoreaderSyncForm(stored = stored, onMessage = onMessage)
    }
}

/**
 * The KOReader sync form, collapsed behind its summary row until opened.
 *
 * Saving also signs in, so the reader learns at once whether the server takes these
 * details. Each result is also passed to [onMessage], since the line under the form can
 * sit below the keyboard or the fold.
 */
@Composable
private fun KoreaderSyncForm(stored: KoreaderSyncConfig?, onMessage: (String) -> Unit) {
    val stringRes = LocalResources.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Hidden rather than unfocused: on Android 8, clearing focus hands it to the first
    // field, which opens the keyboard again over the result.
    val keyboard = LocalSoftwareKeyboardController.current
    // Unsaved edits survive a rotation or theme change; the password is not put in saved state.
    var serverUrl by rememberSaveable { mutableStateOf(stored?.serverUrl.orEmpty()) }
    var syncUsername by rememberSaveable { mutableStateOf(stored?.username.orEmpty()) }
    var syncPassword by remember { mutableStateOf(stored?.password.orEmpty()) }
    var enabled by remember { mutableStateOf(stored?.enabled ?: false) }
    var passwordVisible by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<SettingsStatus?>(null) }

    fun currentConfig() = KoreaderSyncConfig(
        serverUrl = serverUrl.trim(),
        username = syncUsername.trim(),
        password = syncPassword,
        enabled = enabled
    )

    fun applySyncConfig(config: KoreaderSyncConfig) {
        KoreaderSyncConfigStore.config = config
        context.appContainer.koreaderSyncConfigStore.save(config)
        SyncWorker.updateSchedule(context)
    }

    // Save writes what the reader typed, so the button stays off until the
    // address is one this app can actually reach.
    val urlValid = isKoreaderServerUrlValid(serverUrl)
    val showUrlError = serverUrl.isNotBlank() && !urlValid

    fun report(next: SettingsStatus) {
        status = next
        onMessage(next.message)
    }

    /**
     * Signs in with [config] and reports how it went. [afterSave] words the result as the
     * second half of a save, which has already happened whatever the server says.
     */
    fun checkSignIn(config: KoreaderSyncConfig, afterSave: Boolean) {
        testing = true
        status = if (afterSave) {
            SettingsStatus(stringRes.getString(R.string.sync_saved_checking), StatusKind.INFO)
        } else {
            null
        }
        scope.launch {
            val outcome = try {
                val authorized = context.appContainer.koreaderSyncApi
                    .auth(config.serverUrl, config.username, config.password)
                if (authorized) SignInCheck.Accepted else SignInCheck.Rejected
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SignInCheck.Failed(com.jdluu.leafline.sync.koreaderSyncFailure(e))
            }
            report(signInCheckStatus(stringRes, outcome, config.username, afterSave))
            testing = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.xs)
    ) {
        FormPanel {
            LeaflineTextField(
                value = serverUrl,
                onValueChange = { serverUrl = it; status = null },
                label = stringResource(R.string.sync_settings_server_url),
                placeholder = "http://server:6061/api/koreader",
                keyboardType = KeyboardType.Uri,
                isError = showUrlError,
                supportingText = if (showUrlError) {
                    stringResource(R.string.sync_settings_enter_the_full_address_starting_with)
                } else {
                    null
                }
            )
            LeaflineTextField(
                value = syncUsername,
                onValueChange = { syncUsername = it; status = null },
                label = stringResource(R.string.opds_username)
            )
            LeaflineTextField(
                value = syncPassword,
                onValueChange = { syncPassword = it; status = null },
                label = stringResource(R.string.opds_password),
                supportingText = if (syncPassword.isNotEmpty() && sendsCredentialsInTheClear(serverUrl)) {
                    stringResource(R.string.unencrypted_address_warning)
                } else null,
                keyboardType = KeyboardType.Password,
                visualTransformation = if (passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) {
                                Icons.Default.VisibilityOff
                            } else {
                                Icons.Default.Visibility
                            },
                            contentDescription = if (passwordVisible) {
                                stringResource(R.string.opds_hide_password)
                            } else {
                                stringResource(R.string.opds_show_password)
                            }
                        )
                    }
                }
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = enabled,
                        // An invalid field must not strand a syncing config: turning
                        // sync off stays available even while the address is broken.
                        enabled = urlValid || enabled,
                        role = Role.Switch,
                        onValueChange = { checked ->
                            enabled = checked
                            applySyncConfig(currentConfig().copy(enabled = checked))
                            status = null
                        }
                    )
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.sync_settings_sync_reading_position), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (urlValid || enabled) {
                            stringResource(R.string.sync_settings_sync_reading_position_detail)
                        } else {
                            stringResource(R.string.sync_settings_set_a_server_url_first)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = enabled, onCheckedChange = null)
            }
            status?.let { SettingsStatusLine(it) }
            // A row that wraps: at large text sizes the two buttons do not fit side by
            // side, and squeezing them breaks "Save" in the middle of the word.
            FlowRow(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs)
            ) {
                OutlinedButton(
                    onClick = {
                        keyboard?.hide()
                        checkSignIn(currentConfig(), afterSave = false)
                    },
                    enabled = !testing,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text(if (testing) stringResource(R.string.sync_settings_testing_u2026) else stringResource(R.string.sync_settings_test_connection)) }
                Button(
                    onClick = {
                        keyboard?.hide()
                        val saved = koreaderConfigToSave(currentConfig(), KoreaderSyncConfigStore.config)
                        enabled = saved.enabled
                        applySyncConfig(saved)
                        if (saved.username.isBlank()) {
                            report(SettingsStatus(stringRes.getString(R.string.sync_settings_saved), StatusKind.SUCCESS))
                        } else {
                            checkSignIn(saved, afterSave = true)
                        }
                    },
                    enabled = urlValid && !testing,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text(stringResource(R.string.notes_export_save)) }
            }
        }
        Text(
            stringResource(R.string.sync_settings_credentials_stay_on_this_device_the),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs)
        )
    }
}

/** The status line for a KOReader sign-in check, on its own or straight after a save. */
internal fun signInCheckStatus(
    res: android.content.res.Resources,
    outcome: SignInCheck,
    username: String,
    afterSave: Boolean
): SettingsStatus = when (outcome) {
    SignInCheck.Accepted -> SettingsStatus(
        res.getString(if (afterSave) R.string.sync_saved_signed_in else R.string.sync_signed_in_as, username),
        StatusKind.SUCCESS
    )
    SignInCheck.Rejected -> SettingsStatus(
        res.getString(if (afterSave) R.string.sync_saved_not_accepted else R.string.sync_auth_failed),
        StatusKind.FAILURE
    )
    is SignInCheck.Failed -> SettingsStatus(
        if (afterSave) res.getString(R.string.sync_saved_check_failed, outcome.reason) else outcome.reason,
        StatusKind.FAILURE
    )
}

/** What the server said to a sign-in. */
internal sealed interface SignInCheck {
    data object Accepted : SignInCheck
    data object Rejected : SignInCheck
    data class Failed(val reason: String) : SignInCheck
}
