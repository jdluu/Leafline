package com.jdluu.leafline.reader.ui

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import com.jdluu.leafline.R
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.jdluu.leafline.sync.ReadingPace
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.library.data.Bookmark
import com.jdluu.leafline.library.data.LocatorIdentity
import com.jdluu.leafline.reader.BRIGHTNESS_MAX
import com.jdluu.leafline.reader.BRIGHTNESS_MIN
import com.jdluu.leafline.reader.MinimalHudMode
import com.jdluu.leafline.reader.clampBrightness
import com.jdluu.leafline.reader.tts.ReaderTtsState
import com.jdluu.leafline.reader.tts.TtsSleepState
import com.jdluu.leafline.sync.ReadingProgressMath
import com.jdluu.leafline.theme.Padding
import com.jdluu.leafline.theme.Spacing
import kotlin.math.roundToInt
import org.readium.r2.shared.publication.Link
import com.jdluu.leafline.library.percentReadLabel
import com.jdluu.leafline.library.timeLeftLabel

/** The reader's brightness slider and the chip that hands brightness back to the phone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrightnessControl(
    brightness: Float?,
    onBrightnessChange: (Float) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stringRes = LocalResources.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        modifier = modifier.fillMaxWidth()
    ) {
        Icon(
            Icons.Default.Brightness6,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // The phone's own brightness is not known here, so while it is in charge the
        // slider rests muted in the middle instead of claiming a value.
        val followsSystem = brightness == null
        val muted = MaterialTheme.colorScheme.outline
        Slider(
            value = brightness ?: ((BRIGHTNESS_MIN + BRIGHTNESS_MAX) / 2),
            onValueChange = { onBrightnessChange(clampBrightness(it)) },
            valueRange = BRIGHTNESS_MIN..BRIGHTNESS_MAX,
            colors = if (followsSystem) {
                SliderDefaults.colors(
                    thumbColor = muted,
                    activeTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            } else {
                SliderDefaults.colors()
            },
            modifier = Modifier
                .weight(1f)
                .semantics {
                    contentDescription = stringRes.getString(R.string.reader_brightness)
                    if (followsSystem) stateDescription = stringRes.getString(R.string.reader_set_by_the_system)
                }
        )
        FilterChip(
            selected = followsSystem,
            onClick = { if (!followsSystem) onReset() },
            label = { Text(stringResource(R.string.reader_system)) },
            modifier = Modifier.semantics { contentDescription = stringRes.getString(R.string.reader_use_system_brightness) }
        )
    }
}

/**
 * Quick controls row in the reader overlay toolbar: the text-to-speech controls
 * (play, pause, skip, stop, speed, and the sleep timer).
 */
@Composable
internal fun QuickControls(
    ttsState: ReaderTtsState = ReaderTtsState.UNAVAILABLE,
    ttsRate: Float = 1.0f,
    ttsSleepState: TtsSleepState = TtsSleepState(),
    onTtsPlay: () -> Unit = {},
    onTtsPause: () -> Unit = {},
    onTtsStop: () -> Unit = {},
    onTtsSkipPrevious: () -> Unit = {},
    onTtsSkipNext: () -> Unit = {},
    onTtsRateChange: (Float) -> Unit = {},
    onOpenSleepTimer: () -> Unit = {}
) {
    val stringRes = LocalResources.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        // Opaque: page text showing through the controls made both unreadable.
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            modifier = Modifier.padding(horizontal = Padding.screen, vertical = Spacing.xs)
        ) {
            when (ttsState) {
                ReaderTtsState.PLAYING -> {
                    FilterChip(
                        selected = false,
                        onClick = onTtsSkipPrevious,
                        label = { Text(stringResource(R.string.reader_prev)) },
                        leadingIcon = {
                            Icon(Icons.Default.SkipPrevious, contentDescription = null)
                        },
                        modifier = Modifier.semantics {
                            role = Role.Button
                            contentDescription = stringRes.getString(R.string.reader_previous_sentence)
                        }
                    )
                    FilterChip(
                        selected = true,
                        onClick = onTtsPause,
                        label = { Text(stringResource(R.string.reader_pause)) },
                        leadingIcon = {
                            Icon(Icons.Default.Pause, contentDescription = null)
                        },
                        modifier = Modifier.semantics {
                            role = Role.Button
                            contentDescription = stringRes.getString(R.string.reader_pause_text_to_speech)
                        }
                    )
                    FilterChip(
                        selected = false,
                        onClick = onTtsSkipNext,
                        label = { Text(stringResource(R.string.reader_next)) },
                        leadingIcon = {
                            Icon(Icons.Default.SkipNext, contentDescription = null)
                        },
                        modifier = Modifier.semantics {
                            role = Role.Button
                            contentDescription = stringRes.getString(R.string.reader_next_sentence)
                        }
                    )
                    FilterChip(
                        selected = false,
                        onClick = onTtsStop,
                        label = { Text(stringResource(R.string.reader_stop)) },
                        leadingIcon = {
                            Icon(Icons.Default.Stop, contentDescription = null)
                        },
                        modifier = Modifier.semantics {
                            role = Role.Button
                            contentDescription = stringRes.getString(R.string.reader_stop_text_to_speech)
                        }
                    )
                    val speedOptions = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                    FilterChip(
                        selected = false,
                        onClick = {
                            val idx = speedOptions.indexOf(ttsRate).let { if (it == -1) 1 else it }
                            val next = speedOptions[(idx + 1) % speedOptions.size]
                            onTtsRateChange(next)
                        },
                        label = { Text(stringResource(R.string.reader_tts_rate, ttsRate.toString())) },
                        modifier = Modifier.semantics {
                            role = Role.Button
                            contentDescription = stringRes.getString(R.string.reader_text_to_speech_speed_x, ttsRate.toString())
                        }
                    )
                    val timerLabel = sleepTimerChipLabel(ttsSleepState)
                    FilterChip(
                        selected = ttsSleepState.isActive,
                        onClick = onOpenSleepTimer,
                        label = { Text(timerLabel) },
                        leadingIcon = {
                            Icon(Icons.Default.Timer, contentDescription = null)
                        },
                        modifier = Modifier.semantics {
                            role = Role.Button
                            contentDescription = if (ttsSleepState.isActive) {
                                stringRes.getString(R.string.reader_sleep_timer_active_tap_to_adjust, timerLabel.toString())
                            } else {
                                stringRes.getString(R.string.reader_set_sleep_timer)
                            }
                        }
                    )
                }
                ReaderTtsState.PAUSED -> {
                    FilterChip(
                        selected = false,
                        onClick = onTtsSkipPrevious,
                        label = { Text(stringResource(R.string.reader_prev)) },
                        leadingIcon = {
                            Icon(Icons.Default.SkipPrevious, contentDescription = null)
                        },
                        modifier = Modifier.semantics {
                            role = Role.Button
                            contentDescription = stringRes.getString(R.string.reader_previous_sentence)
                        }
                    )
                    FilterChip(
                        selected = false,
                        onClick = onTtsPlay,
                        label = { Text(stringResource(R.string.reader_resume)) },
                        leadingIcon = {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                        },
                        modifier = Modifier.semantics {
                            role = Role.Button
                            contentDescription = stringRes.getString(R.string.reader_resume_text_to_speech)
                        }
                    )
                    FilterChip(
                        selected = false,
                        onClick = onTtsSkipNext,
                        label = { Text(stringResource(R.string.reader_next)) },
                        leadingIcon = {
                            Icon(Icons.Default.SkipNext, contentDescription = null)
                        },
                        modifier = Modifier.semantics {
                            role = Role.Button
                            contentDescription = stringRes.getString(R.string.reader_next_sentence)
                        }
                    )
                    FilterChip(
                        selected = false,
                        onClick = onTtsStop,
                        label = { Text(stringResource(R.string.reader_stop)) },
                        leadingIcon = {
                            Icon(Icons.Default.Stop, contentDescription = null)
                        },
                        modifier = Modifier.semantics {
                            role = Role.Button
                            contentDescription = stringRes.getString(R.string.reader_stop_text_to_speech)
                        }
                    )
                    val speedOptions = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                    FilterChip(
                        selected = false,
                        onClick = {
                            val idx = speedOptions.indexOf(ttsRate).let { if (it == -1) 1 else it }
                            val next = speedOptions[(idx + 1) % speedOptions.size]
                            onTtsRateChange(next)
                        },
                        label = { Text(stringResource(R.string.reader_tts_rate, ttsRate.toString())) },
                        modifier = Modifier.semantics {
                            role = Role.Button
                            contentDescription = stringRes.getString(R.string.reader_text_to_speech_speed_x, ttsRate.toString())
                        }
                    )
                    val timerLabel = sleepTimerChipLabel(ttsSleepState)
                    FilterChip(
                        selected = ttsSleepState.isActive,
                        onClick = onOpenSleepTimer,
                        label = { Text(timerLabel) },
                        leadingIcon = {
                            Icon(Icons.Default.Timer, contentDescription = null)
                        },
                        modifier = Modifier.semantics {
                            role = Role.Button
                            contentDescription = if (ttsSleepState.isActive) {
                                stringRes.getString(R.string.reader_sleep_timer_active_tap_to_adjust, timerLabel.toString())
                            } else {
                                stringRes.getString(R.string.reader_set_sleep_timer)
                            }
                        }
                    )
                }
                ReaderTtsState.ERROR -> {
                    FilterChip(
                        selected = false,
                        onClick = onTtsPlay,
                        label = { Text(stringResource(R.string.reader_retry_tts)) },
                        leadingIcon = {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                        },
                        modifier = Modifier.semantics {
                            role = Role.Button
                            contentDescription = stringRes.getString(R.string.reader_retry_text_to_speech)
                        }
                    )
                    FilterChip(
                        selected = false,
                        onClick = onTtsStop,
                        label = { Text(stringResource(R.string.reader_stop)) },
                        leadingIcon = {
                            Icon(Icons.Default.Stop, contentDescription = null)
                        },
                        modifier = Modifier.semantics {
                            role = Role.Button
                            contentDescription = stringRes.getString(R.string.reader_stop_text_to_speech)
                        }
                    )
                }
                ReaderTtsState.IDLE -> {
                    FilterChip(
                        selected = false,
                        onClick = onTtsPlay,
                        label = { Text(stringResource(R.string.reader_read_aloud)) },
                        leadingIcon = {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                        },
                        modifier = Modifier.semantics {
                            role = Role.Button
                            contentDescription = stringRes.getString(R.string.reader_read_aloud_with_text_to_speech)
                        }
                    )
                }
                ReaderTtsState.UNAVAILABLE -> {
                    // Hidden when TTS is not supported for the publication
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderTopBar(
    title: String,
    bookmarks: List<Bookmark>,
    bookmarkActionsEnabled: Boolean,
    currentLocatorJson: String?,
    onBack: () -> Unit,
    onOpenToc: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHighlights: () -> Unit,
    canNavigateHistoryBack: Boolean = false,
    canNavigateHistoryForward: Boolean = false,
    onNavigateHistoryBack: () -> Unit = {},
    onNavigateHistoryForward: () -> Unit = {}
) {
    var moreMenuExpanded by remember { mutableStateOf(false) }
    val currentKey = remember(currentLocatorJson) {
        currentLocatorJson?.let { LocatorIdentity.key(it) }
    }
    val isCurrentLocationBookmarked = currentKey != null && bookmarks.any {
        LocatorIdentity.key(it.locatorJson) == currentKey
    }
    TopAppBar(
        title = {
            Text(
                title,
                // At large font sizes one word of a title can be wider than the room
                // beside the actions; hyphenating breaks it at a syllable, not any letter.
                style = MaterialTheme.typography.titleMedium.copy(hyphens = Hyphens.Auto),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.opds_top_bar_back))
            }
        },
        actions = {
            if (canNavigateHistoryBack) {
                IconButton(onClick = onNavigateHistoryBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.Undo,
                        contentDescription = stringResource(R.string.reader_back_to_previous_location)
                    )
                }
            }
            if (canNavigateHistoryForward) {
                IconButton(onClick = onNavigateHistoryForward) {
                    Icon(
                        Icons.AutoMirrored.Filled.Redo,
                        contentDescription = stringResource(R.string.reader_forward_to_next_location)
                    )
                }
            }
            IconButton(onClick = onOpenToc) {
                Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.reader_contents))
            }
            IconButton(onClick = onOpenSearch) {
                Icon(Icons.Default.Search, contentDescription = stringResource(R.string.book_search_search_in_book))
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.reader_reader_settings))
            }
            IconButton(onClick = { moreMenuExpanded = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.library_top_more_options))
            }
            DropdownMenu(
                expanded = moreMenuExpanded,
                onDismissRequest = { moreMenuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = {
                        Text(if (isCurrentLocationBookmarked) stringResource(R.string.reader_remove_bookmark) else stringResource(R.string.reader_add_bookmark))
                    },
                    onClick = {
                        moreMenuExpanded = false
                        onToggleBookmark()
                    },
                    leadingIcon = {
                        Icon(
                            if (isCurrentLocationBookmarked) Icons.Default.Bookmark
                            else Icons.Default.BookmarkBorder,
                            contentDescription = null
                        )
                    },
                    enabled = bookmarkActionsEnabled && currentLocatorJson != null
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.reader_bookmarks)) },
                    onClick = {
                        moreMenuExpanded = false
                        onOpenBookmarks()
                    },
                    leadingIcon = { Icon(Icons.Default.BookmarkBorder, contentDescription = null) },
                    enabled = bookmarkActionsEnabled
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.reader_highlights)) },
                    onClick = {
                        moreMenuExpanded = false
                        onOpenHighlights()
                    },
                    leadingIcon = {
                        Icon(Icons.Default.FormatColorFill, contentDescription = null)
                    },
                    enabled = bookmarkActionsEnabled
                )
            }
        }
    )
}

internal fun matchesChapter(linkHref: String, currentHref: String?): Boolean {
    if (currentHref == null) return false
    val cleanLink = linkHref.substringBefore("#").trimStart('/')
    val cleanCurrent = currentHref.substringBefore("#").trimStart('/')
    if (cleanLink.isEmpty() || cleanCurrent.isEmpty()) return false
    return cleanLink == cleanCurrent ||
        cleanCurrent.endsWith("/$cleanLink") ||
        cleanLink.endsWith("/$cleanCurrent")
}

/**
 * The single contents entry for the reader's position, or -1.
 *
 * Many EPUBs (every Project Gutenberg book, for one) keep several chapters in one
 * file and address them by fragment. Matching on the file alone marked every chapter
 * in that file as current. Among entries for the current file, prefer the one at
 * [activeFragment], the anchor the visible page has reached, then the one whose title
 * matches the locator's title, and otherwise the first.
 *
 * @param entries each contents entry's href and title, in reading order.
 */
internal fun resolveActiveTocIndex(
    entries: List<Pair<String, String?>>,
    currentHref: String?,
    currentTitle: String?,
    activeFragment: String? = null
): Int {
    val candidates = entries.indices.filter { matchesChapter(entries[it].first, currentHref) }
    if (candidates.size <= 1) return candidates.firstOrNull() ?: -1
    if (!activeFragment.isNullOrEmpty()) {
        candidates.firstOrNull { entries[it].first.substringAfter('#', "") == activeFragment }?.let { return it }
    }
    val title = currentTitle?.trim()?.takeIf { it.isNotEmpty() }
    return candidates.firstOrNull { entries[it].second?.trim() == title } ?: candidates.first()
}

@Composable
internal fun TocItem(
    link: Link,
    depth: Int,
    isCurrent: Boolean = false,
    hasChildren: Boolean = false,
    isExpanded: Boolean = true,
    onToggleExpand: () -> Unit = {},
    onClick: () -> Unit
) {
    val indent = (depth * 16).dp
    val currentLabel = stringResource(R.string.reader_current_section)
    val title = link.title ?: link.href.toString()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(
                onClickLabel = stringResource(R.string.reader_open_section),
                onClick = onClick
            )
            .semantics { if (isCurrent) stateDescription = currentLabel },
        shape = MaterialTheme.shapes.small,
        color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        else ComposeColor.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = indent + 12.dp,
                    top = if (hasChildren) 4.dp else 12.dp,
                    bottom = if (hasChildren) 4.dp else 12.dp,
                    end = if (hasChildren) 4.dp else 12.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isCurrent) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp) // touch-target-ok: decorative icon in 48dp Surface
                )
            }
            Text(
                text = title,
                style = if (isCurrent) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                else MaterialTheme.typography.bodyMedium,
                color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (hasChildren) {
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) stringResource(R.string.reader_collapse_section, title) else stringResource(R.string.reader_expand_section, title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
internal fun ReaderBottomBar(
    currentLocatorJson: String?,
    readingPace: ReadingPace = ReadingPace.NONE,
    currentChapterTitle: String? = null,
    rightToLeft: Boolean = false,
    canSkipPreviousChapter: Boolean = false,
    canSkipNextChapter: Boolean = false,
    onPreviousChapter: () -> Unit = {},
    onNextChapter: () -> Unit = {},
    onSeekToPercentage: ((Double) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val stringRes = LocalResources.current
    val percent = remember(currentLocatorJson) {
        ReadingProgressMath.percentageFromLocator(currentLocatorJson)
    }
    val label = remember(currentLocatorJson, stringRes) {
        ReadingProgressMath.roundedPercent(currentLocatorJson)?.let { percentReadLabel(it, stringRes) }
    }
    val remaining = remember(percent, readingPace, stringRes) {
        readingPace.remainingMinutes(percent)?.let { timeLeftLabel(it, stringRes) }
    }
    val displayText = remember(label, remaining, currentChapterTitle) {
        val chapter = currentChapterTitle?.trim()?.takeIf { it.isNotBlank() }?.let(::isolateBidi)
        val progressInfo = if (label == null) null
        else if (remaining != null) "$label • $remaining"
        else label
        when {
            chapter != null && progressInfo != null -> "$chapter • $progressInfo"
            progressInfo != null -> progressInfo
            else -> chapter
        }
    }

    var draggingPercent by remember { mutableStateOf<Double?>(null) }
    val activePercent = draggingPercent ?: percent ?: 0.0

    if (displayText != null || percent != null) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            // Opaque: page text showing through the controls made both unreadable.
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (draggingPercent != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.padding(bottom = 4.dp)
                    ) {
                        Text(
                            text = "${activePercent.roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 2.dp)
                        )
                    }
                } else if (displayText != null) {
                    Text(
                        text = displayText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }

                // The slider runs the way the book's pages do, whatever the phone's
                // language: a right-to-left book starts at the right edge, so its
                // previous chapter sits on the right and points that way.
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (rightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onPreviousChapter,
                            enabled = canSkipPreviousChapter,
                            modifier = Modifier.semantics {
                                contentDescription = stringRes.getString(R.string.reader_previous_chapter)
                            }
                        ) {
                            Icon(
                                imageVector = if (rightToLeft) Icons.Default.SkipNext else Icons.Default.SkipPrevious,
                                contentDescription = null
                            )
                        }

                        Slider(
                            value = activePercent.toFloat().coerceIn(0f, 100f),
                            onValueChange = { draggingPercent = it.toDouble() },
                            onValueChangeFinished = {
                                draggingPercent?.let { onSeekToPercentage?.invoke(it) }
                                draggingPercent = null
                            },
                            valueRange = 0f..100f,
                            modifier = Modifier
                                .weight(1f)
                                .semantics {
                                    contentDescription = stringRes.getString(R.string.reader_reading_progress, (activePercent.roundToInt()).toString())
                                }
                        )

                        IconButton(
                            onClick = onNextChapter,
                            enabled = canSkipNextChapter,
                            modifier = Modifier.semantics {
                                contentDescription = stringRes.getString(R.string.reader_next_chapter)
                            }
                        ) {
                            Icon(
                                imageVector = if (rightToLeft) Icons.Default.SkipPrevious else Icons.Default.SkipNext,
                                contentDescription = null
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * An unobtrusive single-line footer rendered at the bottom edge while menus
 * are hidden. Displays reading progress according to the selected [MinimalHudMode].
 */
/**
 * Wraps right-to-left text in Unicode first-strong isolates so it cannot take over
 * the direction of the line it sits in. Without this, an Arabic or Hebrew chapter
 * title followed by " • 0%" rendered as "%<title> • 0", with the percent sign moved
 * to the far side. Left-to-right text is returned unchanged.
 */
internal fun isolateBidi(text: String): String {
    val hasRtl = text.any {
        val dir = Character.getDirectionality(it)
        dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT || dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
    }
    return if (hasRtl) "\u2068$text\u2069" else text
}

internal fun formatMinimalFooterText(
    chapterTitle: String?,
    percent: Int?,
    remainingTime: String? = null,
    mode: MinimalHudMode = MinimalHudMode.CHAPTER_AND_PERCENT
): String? {
    val chapter = chapterTitle?.trim()?.takeIf { it.isNotBlank() }?.let(::isolateBidi)
    val progressText = percent?.let { "$it%" }
    val remaining = remainingTime?.trim()?.takeIf { it.isNotBlank() }

    return when (mode) {
        MinimalHudMode.CHAPTER_AND_PERCENT -> when {
            chapter != null && progressText != null -> "$chapter • $progressText"
            chapter != null -> chapter
            progressText != null -> progressText
            else -> null
        }
        MinimalHudMode.PERCENT_ONLY -> progressText ?: chapter
        MinimalHudMode.TIME_REMAINING -> remaining ?: progressText ?: chapter
        MinimalHudMode.CHAPTER_ONLY -> chapter ?: progressText
    }
}

/**
 * Height reserved at the bottom of the reading view for the minimal footer: its 48dp
 * minimum touch target plus the 6dp bottom margin it is laid out with.
 */
internal const val READER_FOOTER_INSET_DP = 54

@Composable
internal fun MinimalReadingFooter(
    currentChapterTitle: String?,
    currentLocatorJson: String?,
    readingPace: ReadingPace = ReadingPace.NONE,
    mode: MinimalHudMode = MinimalHudMode.CHAPTER_AND_PERCENT,
    onCycleMode: () -> Unit = {},
    pageTextColor: ComposeColor,
    modifier: Modifier = Modifier
) {
    val stringRes = LocalResources.current
    val percent = remember(currentLocatorJson) {
        ReadingProgressMath.percentageFromLocator(currentLocatorJson)?.let {
            it.roundToInt()
        }
    }
    val remainingTime = remember(percent, readingPace, stringRes) {
        percent?.let { readingPace.remainingMinutes(it.toDouble()) }?.let { timeLeftLabel(it, stringRes) }
    }
    val displayText = remember(currentChapterTitle, percent, remainingTime, mode) {
        formatMinimalFooterText(currentChapterTitle, percent, remainingTime, mode)
    }

    if (displayText != null) {
        Box(
            modifier = modifier
                .defaultMinSize(minHeight = 48.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onCycleMode
                )
                .semantics { contentDescription = stringRes.getString(R.string.reader_reading_status_tap_to_cycle_format, displayText.toString()) },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = displayText,
                style = MaterialTheme.typography.labelSmall,
                // The page's own ink, not the app scheme: the app can be dark while
                // the book page is white, where a 45% light gray disappears.
                color = pageTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
