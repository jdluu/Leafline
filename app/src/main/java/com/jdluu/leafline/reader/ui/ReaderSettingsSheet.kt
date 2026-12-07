package com.jdluu.leafline.reader.ui

import androidx.annotation.StringRes
import com.jdluu.leafline.R
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.reader.FONT_SIZE_DEFAULT
import com.jdluu.leafline.reader.FONT_SIZE_MAX
import com.jdluu.leafline.reader.FONT_SIZE_MIN
import com.jdluu.leafline.reader.FONT_SIZE_STEP
import com.jdluu.leafline.reader.PAGE_MARGINS_DEFAULT
import com.jdluu.leafline.reader.PAGE_MARGINS_MAX
import com.jdluu.leafline.reader.PAGE_MARGINS_MIN
import com.jdluu.leafline.reader.PAGE_MARGINS_STEP
import com.jdluu.leafline.reader.PageTurnAnimation
import com.jdluu.leafline.reader.READER_FONT_FAMILIES
import com.jdluu.leafline.reader.ReaderOrientation
import com.jdluu.leafline.reader.ReaderSettings
import com.jdluu.leafline.reader.ReaderStylePreset
import com.jdluu.leafline.reader.StyleMode
import com.jdluu.leafline.reader.TapZoneAction
import com.jdluu.leafline.reader.font.CustomFont
import com.jdluu.leafline.reader.snapFontSize
import com.jdluu.leafline.reader.snapPageMargins
import com.jdluu.leafline.reader.styleModeFor
import com.jdluu.leafline.reader.theme.ReaderTheme
import com.jdluu.leafline.reader.withStyleMode
import com.jdluu.leafline.theme.Padding
import com.jdluu.leafline.theme.Spacing
import com.jdluu.leafline.theme.sheetBelowStatusBar
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.shared.ExperimentalReadiumApi

@OptIn(ExperimentalMaterial3Api::class, ExperimentalReadiumApi::class)
@Composable
internal fun ReaderSettingsSheet(
    settings: ReaderSettings,
    onSettingsChange: (ReaderSettings) -> Unit,
    onDismiss: () -> Unit,
    onBrightnessChange: (Float) -> Unit = {},
    onBrightnessReset: () -> Unit = {},
    customFonts: List<CustomFont> = emptyList(),
    onImportFont: () -> Unit = {},
    onDeleteFont: (CustomFont) -> Unit = {},
    bookTextActive: Boolean = false,
    onBookTextActiveChange: ((Boolean) -> Unit)? = null,
    // A fixed-layout book keeps the publisher's pages as drawn, so type, spacing, margins,
    // and columns cannot change them. Only theme, brightness, and page turning still apply.
    fixedLayout: Boolean = false
) {
    val stringRes = LocalResources.current
    val preferences = settings.epub
    var showFontManagerDialog by rememberSaveable { mutableStateOf(false) }
    // Typography knobs imply custom styles: touching them while publisher
    // styles are active switches the mode so the preview matches the choice.
    val applyCustomPreference: ((EpubPreferences) -> EpubPreferences) -> Unit = { transform ->
        val base =
            if (styleModeFor(preferences.publisherStyles) == StyleMode.PUBLISHER) {
                preferences.withStyleMode(StyleMode.CUSTOM)
            } else {
                preferences
            }
        onSettingsChange(settings.copy(epub = transform(base)))
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetBelowStatusBar(),
        // Opens at half height so the page stays visible above the sheet and every
        // change shows on the text as it is made; drag up for the whole sheet.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    ) {
        var tab by rememberSaveable { mutableStateOf(ReaderSettingsTab.TEXT) }
        val visibleTabs = ReaderSettingsTab.entries.filter { !fixedLayout || it != ReaderSettingsTab.LAYOUT }
        if (tab !in visibleTabs) tab = ReaderSettingsTab.TEXT
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp)
        ) {
            Text(
                stringResource(R.string.reader_reader_settings),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = Spacing.xs).semantics { heading() }
            )
            // One flat list of about 25 controls made every visit a scroll hunt. Group
            // them by what they change: the text, the page layout, and how pages turn.
            val tabs: @Composable () -> Unit = {
                visibleTabs.forEach { entry ->
                    Tab(
                        selected = tab == entry,
                        onClick = { tab = entry },
                        text = { Text(stringResource(entry.label), maxLines = 1) }
                    )
                }
            }
            // Equal thirds split "Controls" mid-word at the largest text sizes; there the
            // tabs size to their labels and the row scrolls instead.
            if (LocalDensity.current.fontScale > SCROLLING_TABS_FONT_SCALE) {
                PrimaryScrollableTabRow(
                    selectedTabIndex = visibleTabs.indexOf(tab),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    edgePadding = 0.dp,
                    modifier = Modifier.padding(bottom = Spacing.sm),
                    tabs = tabs
                )
            } else {
                PrimaryTabRow(
                    selectedTabIndex = visibleTabs.indexOf(tab),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.padding(bottom = Spacing.sm),
                    tabs = tabs
                )
            }

            // The tabs stay put; only the selected section scrolls, and each tab opens
            // at its top instead of where the previous tab was left.
            val sectionScroll = remember(tab) { ScrollState(0) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(sectionScroll)
            ) {
            if (onBookTextActiveChange != null && !fixedLayout && tab != ReaderSettingsTab.CONTROLS) {
                BookTextOnlyRow(bookTextActive, onBookTextActiveChange)
            }
            if (tab == ReaderSettingsTab.TEXT) {

            Text(stringResource(R.string.reader_settings_theme), style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
            FlowRow(
                modifier = Modifier.padding(top = Spacing.xs, bottom = Spacing.sm)
            ) {
                // Auto (no stored theme) follows the app's light, dark, or e-ink mode.
                listOf(
                    null to stringResource(R.string.reader_settings_auto),
                    ReaderTheme.LIGHT to stringResource(R.string.reader_settings_light),
                    ReaderTheme.SEPIA to stringResource(R.string.reader_sepia),
                    ReaderTheme.DARK to stringResource(R.string.reader_settings_dark),
                    ReaderTheme.EINK to stringResource(R.string.reader_settings_e_ink)
                ).forEach { (theme, label) ->
                    FilterChip(
                        selected = settings.theme == theme,
                        onClick = {
                            onSettingsChange(settings.copy(theme = theme))
                        },
                        label = { Text(label) },
                        modifier = Modifier.padding(end = Spacing.xs)
                    )
                }
            }

            Text(stringResource(R.string.reader_brightness), style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
            BrightnessControl(
                brightness = settings.brightness,
                onBrightnessChange = onBrightnessChange,
                onReset = onBrightnessReset,
                modifier = Modifier.padding(bottom = Spacing.sm)
            )

            if (fixedLayout) {
                Text(
                    stringResource(R.string.reader_settings_fixed_layout_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = Spacing.sm)
                )
            } else {
            Text(stringResource(R.string.reader_settings_presets), style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = Spacing.xs, bottom = Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                val activePreset = ReaderStylePreset.matchingPreset(preferences)
                ReaderStylePreset.entries.forEach { preset ->
                    FilterChip(
                        selected = activePreset == preset,
                        onClick = {
                            applyCustomPreference { current ->
                                preset.applyTo(current)
                            }
                        },
                        label = { Text(stringResource(preset.labelRes)) }
                    )
                }
            }

            Text(stringResource(R.string.reader_settings_font), style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
            FlowRow(modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)) {
                READER_FONT_FAMILIES.forEach { (family, label) ->
                    FilterChip(
                        selected = preferences.fontFamily == family,
                        onClick = {
                            applyCustomPreference { it.copy(fontFamily = family) }
                        },
                        label = { Text(label) },
                        modifier = Modifier.padding(end = Spacing.xs)
                    )
                }
                customFonts.forEach { customFont ->
                    val fontFam = FontFamily(customFont.name)
                    FilterChip(
                        selected = preferences.fontFamily == fontFam,
                        onClick = {
                            applyCustomPreference { it.copy(fontFamily = fontFam) }
                        },
                        label = { Text(customFont.name) },
                        modifier = Modifier.padding(end = Spacing.xs)
                    )
                }
                AssistChip(
                    onClick = onImportFont,
                    label = { Text(stringResource(R.string.reader_settings_import_font)) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp) // touch-target-ok: decorative icon inside chip
                        )
                    },
                    modifier = Modifier.padding(end = Spacing.xs)
                )
            }

            if (customFonts.isNotEmpty()) {
                TextButton(
                    onClick = { showFontManagerDialog = true },
                    modifier = Modifier.padding(bottom = Spacing.xs)
                ) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp) // touch-target-ok: decorative icon inside text button
                    )
                    Spacer(Modifier.width(Spacing.xs))
                    Text(stringResource(R.string.reader_settings_manage_imported_fonts, customFonts.size.toString()))
                }
            }

            if (showFontManagerDialog) {
                AlertDialog(
                    onDismissRequest = { showFontManagerDialog = false },
                    title = { Text(stringResource(R.string.reader_settings_imported_fonts)) },
                    text = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        ) {
                            customFonts.forEach { font ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(font.name, style = MaterialTheme.typography.bodyLarge)
                                        Text(font.fileName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(
                                        onClick = {
                                            onDeleteFont(font)
                                        }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.library_delete_2, font.name.toString()))
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showFontManagerDialog = false }) {
                            Text(stringResource(R.string.library_done))
                        }
                    }
                )
            }

            Text(stringResource(R.string.reader_settings_text_size), style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp, bottom = Spacing.sm)
            ) {
                IconButton(onClick = {
                    applyCustomPreference { prefs ->
                        val current = prefs.fontSize ?: FONT_SIZE_DEFAULT
                        if (current > FONT_SIZE_MIN) {
                            prefs.copy(fontSize = snapFontSize(current - FONT_SIZE_STEP))
                        } else {
                            prefs
                        }
                    }
                }) {
                    Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.reader_settings_decrease_text_size))
                }
                val fontSizeValue = preferences.fontSize ?: FONT_SIZE_DEFAULT
                Text(
                    text = "${(fontSizeValue * 100).toInt()}%",
                    modifier = Modifier
                        .padding(horizontal = Padding.compact)
                        .semantics {
                            contentDescription = stringRes.getString(R.string.reader_settings_text_size_percent, ((fontSizeValue * 100).toInt()).toString())
                        }
                )
                IconButton(onClick = {
                    applyCustomPreference { prefs ->
                        val current = prefs.fontSize ?: FONT_SIZE_DEFAULT
                        if (current < FONT_SIZE_MAX) {
                            prefs.copy(fontSize = snapFontSize(current + FONT_SIZE_STEP))
                        } else {
                            prefs
                        }
                    }
                }) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.reader_settings_increase_text_size))
                }
            }

            Text(stringResource(R.string.reader_settings_page_margins), style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp, bottom = Spacing.sm)
            ) {
                IconButton(onClick = {
                    applyCustomPreference { prefs ->
                        val current = prefs.pageMargins ?: PAGE_MARGINS_DEFAULT
                        if (current > PAGE_MARGINS_MIN) {
                            prefs.copy(
                                pageMargins = snapPageMargins(current - PAGE_MARGINS_STEP)
                            )
                        } else {
                            prefs
                        }
                    }
                }) {
                    Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.reader_settings_decrease_page_margins))
                }
                val pageMarginValue = "%.2f".format(preferences.pageMargins ?: PAGE_MARGINS_DEFAULT)
                val pageMarginDescription = stringResource(R.string.reader_settings_page_margin_value, pageMarginValue)
                Text(
                    text = pageMarginValue,
                    modifier = Modifier
                        .padding(horizontal = Padding.compact)
                        .semantics {
                            contentDescription = pageMarginDescription
                        }
                )
                IconButton(onClick = {
                    applyCustomPreference { prefs ->
                        val current = prefs.pageMargins ?: PAGE_MARGINS_DEFAULT
                        if (current < PAGE_MARGINS_MAX) {
                            prefs.copy(
                                pageMargins = snapPageMargins(current + PAGE_MARGINS_STEP)
                            )
                        } else {
                            prefs
                        }
                    }
                }) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.reader_settings_increase_page_margins))
                }
            }

            Text(stringResource(R.string.reader_settings_line_height), style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp, bottom = Spacing.sm)
            ) {
                IconButton(onClick = {
                    applyCustomPreference { prefs ->
                        val current = prefs.lineHeight ?: 1.2
                        if (current > 1.0) {
                            prefs.copy(lineHeight = current - 0.2)
                        } else {
                            prefs
                        }
                    }
                }) {
                    Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.reader_settings_decrease_line_height))
                }
                val lineHeightValue = "%.1f".format(preferences.lineHeight ?: 1.2)
                val lineHeightDescription = stringResource(R.string.reader_settings_line_height_value, lineHeightValue)
                Text(
                    text = lineHeightValue,
                    modifier = Modifier
                        .padding(horizontal = Padding.compact)
                        .semantics {
                            contentDescription = lineHeightDescription
                        }
                )
                IconButton(onClick = {
                    applyCustomPreference { prefs ->
                        val current = prefs.lineHeight ?: 1.2
                        if (current < 2.5) {
                            prefs.copy(lineHeight = current + 0.2)
                        } else {
                            prefs
                        }
                    }
                }) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.reader_settings_increase_line_height))
                }
            }
            }

            }

            if (tab == ReaderSettingsTab.LAYOUT) {
            Text(stringResource(R.string.reader_settings_columns), style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.xs, bottom = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                val currentColumnCount = preferences.columnCount ?: ColumnCount.AUTO
                listOf(
                    ColumnCount.AUTO to stringResource(R.string.reader_settings_auto),
                    ColumnCount.ONE to stringResource(R.string.reader_settings_1_column),
                    ColumnCount.TWO to stringResource(R.string.reader_settings_2_columns)
                ).forEach { (count, label) ->
                    FilterChip(
                        selected = currentColumnCount == count,
                        onClick = {
                            applyCustomPreference { it.copy(columnCount = count) }
                        },
                        label = { Text(label) }
                    )
                }
            }
            Text(
                text = when (preferences.columnCount ?: ColumnCount.AUTO) {
                    ColumnCount.AUTO -> stringResource(R.string.reader_settings_single_column_in_portrait_dual_columns)
                    ColumnCount.ONE -> stringResource(R.string.reader_settings_single_column_layout_across_all_orientations)
                    ColumnCount.TWO -> stringResource(R.string.reader_settings_two_column_side_by_side_spread)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = Spacing.sm)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .toggleable(
                        value = preferences.hyphens ?: true,
                        role = Role.Switch,
                        onValueChange = { checked ->
                            applyCustomPreference { it.copy(hyphens = checked) }
                        }
                    )
            ) {
                Text(
                    stringResource(R.string.reader_settings_hyphenation),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = preferences.hyphens ?: true,
                    onCheckedChange = null
                )
            }
            Text(
                text = if (preferences.hyphens != false) {
                    stringResource(R.string.reader_settings_words_are_hyphenated_across_line_breaks)
                } else {
                    stringResource(R.string.reader_settings_words_are_kept_intact_at_line)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = Spacing.sm)
            )

            Text(stringResource(R.string.reader_settings_styles), style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
            FlowRow(modifier = Modifier.padding(top = 8.dp)) {
                listOf(
                    StyleMode.PUBLISHER to stringResource(R.string.book_detail_publisher),
                    StyleMode.CUSTOM to stringResource(R.string.reader_settings_custom)
                ).forEach { (mode, label) ->
                    FilterChip(
                        selected = styleModeFor(preferences.publisherStyles) == mode,
                        onClick = {
                            onSettingsChange(
                                settings.copy(epub = preferences.withStyleMode(mode))
                            )
                        },
                        label = { Text(label) },
                        modifier = Modifier.padding(end = Spacing.xs)
                    )
                }
            }
            Text(
                text = when (styleModeFor(preferences.publisherStyles)) {
                    StyleMode.PUBLISHER -> stringResource(R.string.reader_settings_the_publication_s_own_typography_is)
                    StyleMode.CUSTOM -> stringResource(R.string.reader_settings_your_font_line_height_and_margins)
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp, bottom = Spacing.sm)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .toggleable(
                        value = preferences.scroll ?: false,
                        role = Role.Switch,
                        onValueChange = { checked ->
                            onSettingsChange(settings.copy(epub = preferences.copy(scroll = checked)))
                        }
                    )
            ) {
                Text(
                    stringResource(R.string.reader_settings_scroll_mode),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = preferences.scroll ?: false,
                    onCheckedChange = null
                )
            }
            Text(
                text = if (preferences.scroll == true) {
                    stringResource(R.string.reader_settings_content_scrolls_continuously_swipe_up_or)
                } else {
                    stringResource(R.string.reader_settings_content_is_paginated_and_tap_zones)
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp, bottom = Spacing.sm)
            )

            }

            if (tab == ReaderSettingsTab.CONTROLS) {
            Text(stringResource(R.string.reader_settings_tap_zones), style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
            TapZoneActionRow(
                label = stringResource(R.string.reader_settings_left_zone),
                selected = settings.tapZoneConfig.leftZone,
                onSelect = { action ->
                    onSettingsChange(
                        settings.copy(
                            tapZoneConfig = settings.tapZoneConfig.copy(leftZone = action)
                        )
                    )
                }
            )
            TapZoneActionRow(
                label = stringResource(R.string.reader_settings_center_zone),
                selected = settings.tapZoneConfig.centerZone,
                onSelect = { action ->
                    onSettingsChange(
                        settings.copy(
                            tapZoneConfig = settings.tapZoneConfig.copy(centerZone = action)
                        )
                    )
                }
            )
            TapZoneActionRow(
                label = stringResource(R.string.reader_settings_right_zone),
                selected = settings.tapZoneConfig.rightZone,
                onSelect = { action ->
                    onSettingsChange(
                        settings.copy(
                            tapZoneConfig = settings.tapZoneConfig.copy(rightZone = action)
                        )
                    )
                }
            )
            Spacer(modifier = Modifier.height(Spacing.sm))

            Text(stringResource(R.string.reader_settings_screen_orientation), style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
            FlowRow(modifier = Modifier.padding(top = Spacing.xs, bottom = Spacing.sm)) {
                listOf(
                    ReaderOrientation.AUTO to stringResource(R.string.reader_settings_auto),
                    ReaderOrientation.PORTRAIT to stringResource(R.string.reader_settings_portrait),
                    ReaderOrientation.LANDSCAPE to stringResource(R.string.reader_settings_landscape)
                ).forEach { (orient, label) ->
                    FilterChip(
                        selected = settings.orientation == orient,
                        onClick = { onSettingsChange(settings.copy(orientation = orient)) },
                        label = { Text(label) },
                        modifier = Modifier.padding(end = Spacing.xs)
                    )
                }
            }

            Spacer(modifier = Modifier.height(Spacing.xs))
            Text(stringResource(R.string.reader_settings_page_turn_animation), style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
            FlowRow(modifier = Modifier.padding(top = Spacing.xs, bottom = Spacing.sm)) {
                listOf(
                    PageTurnAnimation.SLIDE to stringResource(R.string.reader_settings_slide),
                    PageTurnAnimation.NONE to stringResource(R.string.opds_none)
                ).forEach { (animation, label) ->
                    FilterChip(
                        selected = settings.pageTurnAnimation == animation,
                        onClick = { onSettingsChange(settings.copy(pageTurnAnimation = animation)) },
                        label = { Text(label) },
                        modifier = Modifier.padding(end = Spacing.xs)
                    )
                }
            }

            Spacer(modifier = Modifier.height(Spacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .toggleable(
                        value = settings.reduceMotion,
                        role = Role.Switch,
                        onValueChange = { reduce ->
                            onSettingsChange(settings.copy(reduceMotion = reduce))
                        }
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.reader_settings_reduce_motion),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f).padding(end = Spacing.sm)
                )
                Switch(
                    checked = settings.reduceMotion,
                    onCheckedChange = null
                )
            }
            Text(
                stringResource(R.string.reader_settings_disable_page_turn_animations_and_sheet),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(Spacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .toggleable(
                        value = settings.previewFootnotes,
                        role = Role.Switch,
                        onValueChange = { preview ->
                            onSettingsChange(settings.copy(previewFootnotes = preview))
                        }
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.reader_settings_preview_footnotes_notes),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f).padding(end = Spacing.sm)
                )
                Switch(
                    checked = settings.previewFootnotes,
                    onCheckedChange = null
                )
            }
            Text(
                stringResource(R.string.reader_settings_display_a_popup_preview_when_tapping),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(Spacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .toggleable(
                        value = settings.fullScreen,
                        role = Role.Switch,
                        onValueChange = { full ->
                            onSettingsChange(settings.copy(fullScreen = full))
                        }
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.reader_settings_full_screen),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f).padding(end = Spacing.sm)
                )
                Switch(
                    checked = settings.fullScreen,
                    onCheckedChange = null
                )
            }
            Text(
                stringResource(R.string.reader_settings_hide_the_status_and_navigation_bars),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(Spacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .toggleable(
                        value = settings.keepScreenOn,
                        role = Role.Switch,
                        onValueChange = { keepOn ->
                            onSettingsChange(settings.copy(keepScreenOn = keepOn))
                        }
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.reader_settings_keep_screen_on),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f).padding(end = Spacing.sm)
                )
                Switch(
                    checked = settings.keepScreenOn,
                    onCheckedChange = null
                )
            }
            Text(
                stringResource(R.string.reader_settings_prevent_screen_from_timing_out_while),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(Spacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .toggleable(
                        value = settings.showMinimalHud,
                        role = Role.Switch,
                        onValueChange = { showHud ->
                            onSettingsChange(settings.copy(showMinimalHud = showHud))
                        }
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.reader_settings_minimal_reading_hud),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f).padding(end = Spacing.sm)
                )
                Switch(
                    checked = settings.showMinimalHud,
                    onCheckedChange = null
                )
            }
            Text(
                stringResource(R.string.reader_settings_show_chapter_and_progress_subtly_when),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(Spacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .toggleable(
                        value = settings.hapticFeedback,
                        role = Role.Switch,
                        onValueChange = { haptic ->
                            onSettingsChange(settings.copy(hapticFeedback = haptic))
                        }
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.reader_settings_haptic_feedback),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f).padding(end = Spacing.sm)
                )
                Switch(
                    checked = settings.hapticFeedback,
                    onCheckedChange = null
                )
            }
            Text(
                stringResource(R.string.reader_settings_subtle_vibration_when_turning_pages_via),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(Spacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .toggleable(
                        value = settings.volumeKeyNavigation,
                        role = Role.Switch,
                        onValueChange = { enabled ->
                            onSettingsChange(settings.copy(volumeKeyNavigation = enabled))
                        }
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.reader_settings_volume_key_navigation),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f).padding(end = Spacing.sm)
                )
                Switch(
                    checked = settings.volumeKeyNavigation,
                    onCheckedChange = null
                )
            }
            Text(
                stringResource(R.string.reader_settings_turn_pages_using_physical_volume_buttons),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (settings.volumeKeyNavigation) {
                Spacer(modifier = Modifier.height(Spacing.xs))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .toggleable(
                            value = settings.invertVolumeKeys,
                            role = Role.Switch,
                            onValueChange = { inverted ->
                                onSettingsChange(settings.copy(invertVolumeKeys = inverted))
                            }
                        ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.reader_settings_invert_volume_buttons),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f).padding(end = Spacing.sm)
                    )
                    Switch(
                        checked = settings.invertVolumeKeys,
                        onCheckedChange = null
                    )
                }
                Text(
                    stringResource(R.string.reader_settings_volume_up_turns_forward_volume_down),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            }

            Spacer(modifier = Modifier.height(Spacing.lg))
            }
        }
    }
}

/** The reader settings sheet's sections, by what they change. */
/**
 * Keeps the text and layout settings for the open book alone. Theme, brightness,
 * and controls stay shared, so the row shows only on the tabs it governs.
 */
@Composable
private fun BookTextOnlyRow(active: Boolean, onActiveChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .toggleable(value = active, role = Role.Switch, onValueChange = onActiveChange)
    ) {
        Text(
            stringResource(R.string.reader_settings_this_book_only),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = active, onCheckedChange = null)
    }
    Text(
        text = if (active) {
            stringResource(R.string.reader_settings_this_book_only_on)
        } else {
            stringResource(R.string.reader_settings_this_book_only_off)
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp, bottom = Spacing.sm)
    )
}

internal enum class ReaderSettingsTab(@StringRes val label: Int) {
    TEXT(R.string.reader_settings_tab_text),
    LAYOUT(R.string.reader_settings_tab_layout),
    CONTROLS(R.string.reader_settings_tab_controls)
}

/** Offered actions for a configurable tap zone in the settings sheet. */
internal val TAP_ZONE_ACTION_OPTIONS: List<Pair<TapZoneAction, Int>> = listOf(
    TapZoneAction.PREVIOUS_PAGE to R.string.tap_zone_action_previous_page,
    TapZoneAction.NEXT_PAGE to R.string.tap_zone_action_next_page,
    TapZoneAction.TOGGLE_MENU to R.string.tap_zone_action_toggle_menu,
    TapZoneAction.NONE to R.string.tap_zone_action_none
)

@Composable
internal fun TapZoneActionRow(
    label: String,
    selected: TapZoneAction,
    onSelect: (TapZoneAction) -> Unit
) {
    Column(modifier = Modifier.padding(top = 8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        FlowRow(modifier = Modifier.padding(top = 4.dp)) {
            TAP_ZONE_ACTION_OPTIONS.forEach { (action, optionLabelRes) ->
                val optionLabel = stringResource(optionLabelRes)
                val optionDescription = stringResource(R.string.reader_settings_tap_zone_option, label, optionLabel)
                FilterChip(
                    selected = selected == action,
                    onClick = { onSelect(action) },
                    label = { Text(optionLabel) },
                    modifier = Modifier
                        .padding(end = Spacing.xs)
                        .semantics { contentDescription = optionDescription }
                )
            }
        }
    }
}

/** Above this system font scale the settings tabs scroll instead of splitting the width. */
private const val SCROLLING_TABS_FONT_SCALE = 1.5f
