package com.jdluu.leafline.opds.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.jdluu.leafline.opds.DownloadSettings

internal class DownloadNotificationAccess(
    val enabled: Boolean,
    val request: () -> Unit
)

internal enum class NotificationRequest { SYSTEM_PROMPT, APP_SETTINGS }

internal fun notificationRequestFor(sdk: Int, alreadyRequested: Boolean, systemWillAskAgain: Boolean): NotificationRequest =
    if (sdk >= Build.VERSION_CODES.TIRAMISU && (!alreadyRequested || systemWillAskAgain)) {
        NotificationRequest.SYSTEM_PROMPT
    } else {
        NotificationRequest.APP_SETTINGS
    }

@Composable
internal fun rememberDownloadNotificationAccess(settings: DownloadSettings): DownloadNotificationAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var enabled by remember { mutableStateOf(notificationsEnabled(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        enabled = notificationsEnabled(context)
    }
    LifecycleResumeEffect(Unit) {
        enabled = notificationsEnabled(context)
        onPauseOrDispose { }
    }
    return DownloadNotificationAccess(enabled) {
        val request = notificationRequestFor(
            sdk = Build.VERSION.SDK_INT,
            alreadyRequested = settings.notificationsRequested,
            systemWillAskAgain = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true
        )
        if (request == NotificationRequest.SYSTEM_PROMPT && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            settings.notificationsRequested = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            )
        }
    }
}

private fun notificationsEnabled(context: Context): Boolean =
    context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
