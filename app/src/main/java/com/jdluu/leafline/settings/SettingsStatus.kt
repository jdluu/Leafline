package com.jdluu.leafline.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.jdluu.leafline.theme.IconSize
import com.jdluu.leafline.theme.Spacing

/** Whether a settings action worked, failed, or only reports where things stand. */
internal enum class StatusKind { SUCCESS, FAILURE, INFO }

/** The outcome of a save, connection test, or toggle in a settings section. */
internal data class SettingsStatus(val message: String, val kind: StatusKind)

/**
 * One status line under a settings form. A result is paired with an icon so it never
 * relies on colour alone, and it is announced to screen readers when it changes.
 */
@Composable
internal fun SettingsStatusLine(status: SettingsStatus, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        val icon = when (status.kind) {
            StatusKind.SUCCESS -> Icons.Default.CheckCircle
            StatusKind.FAILURE -> Icons.Default.ErrorOutline
            StatusKind.INFO -> null
        }
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (status.kind == StatusKind.FAILURE) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(IconSize.small) // touch-target-ok: status glyph
            )
        }
        Text(
            status.message,
            style = MaterialTheme.typography.bodySmall,
            color = if (status.kind == StatusKind.FAILURE) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}
