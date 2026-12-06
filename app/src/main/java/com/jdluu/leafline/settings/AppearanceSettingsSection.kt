package com.jdluu.leafline.settings

import androidx.annotation.StringRes
import com.jdluu.leafline.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.theme.Spacing
import com.jdluu.leafline.theme.ThemeMode
import com.jdluu.leafline.theme.themeScheme

/** Every scheme, in the order the app offers them: the system first, then the fixed four. */
private val THEME_MODES = listOf(
    ThemeMode.SYSTEM,
    ThemeMode.LIGHT,
    ThemeMode.DARK,
    ThemeMode.OLED,
    ThemeMode.E_INK
)

@get:StringRes
private val ThemeMode.labelRes: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.theme_mode_system
        ThemeMode.LIGHT -> R.string.theme_mode_light
        ThemeMode.DARK -> R.string.theme_mode_dark
        ThemeMode.OLED -> R.string.theme_mode_oled
        ThemeMode.E_INK -> R.string.theme_mode_e_ink
    }

@get:StringRes
private val ThemeMode.summaryRes: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.theme_mode_summary_system
        ThemeMode.LIGHT -> R.string.theme_mode_summary_light
        ThemeMode.DARK -> R.string.theme_mode_summary_dark
        ThemeMode.OLED -> R.string.theme_mode_summary_oled
        ThemeMode.E_INK -> R.string.theme_mode_summary_e_ink
    }

/**
 * App-wide scheme choice as a plain radio list, the way every phone's own
 * settings offer it. A small swatch at the end of each row shows the scheme's
 * page and accent, so Dark and OLED stay tellable apart without a preview card.
 */
@Composable
internal fun AppearanceSection(
    appearance: ThemeMode,
    onAppearanceChange: (ThemeMode) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSectionHeading(stringResource(R.string.appearance_settings_appearance))
        Column(modifier = Modifier.selectableGroup()) {
            THEME_MODES.forEach { mode ->
                ThemeOptionRow(
                    mode = mode,
                    selected = appearance == mode,
                    onClick = { onAppearanceChange(mode) }
                )
            }
        }
    }
}

@Composable
private fun ThemeOptionRow(mode: ThemeMode, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(Spacing.sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(mode.labelRes), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(mode.summaryRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(Spacing.xs))
        ThemeSwatch(mode)
    }
}

/**
 * A tiny page in the scheme's surface tone with an accent rule across it.
 * Square-cornered rather than round, so it never reads as a second radio
 * button. Decoration only, so TalkBack skips it.
 */
@Composable
private fun ThemeSwatch(mode: ThemeMode) {
    // System shows the scheme in use right now; the others show their own.
    val scheme = if (mode == ThemeMode.SYSTEM) MaterialTheme.colorScheme else themeScheme(mode, darkSystem = false)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = 36.dp, height = 28.dp) // touch-target-ok: decoration inside the 56dp row
            .clip(MaterialTheme.shapes.extraSmall)
            .background(scheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraSmall)
    ) {
        Box(
            Modifier
                .size(width = 18.dp, height = 4.dp) // touch-target-ok: decoration inside the swatch
                .clip(CircleShape)
                .background(scheme.primary)
        )
    }
}
