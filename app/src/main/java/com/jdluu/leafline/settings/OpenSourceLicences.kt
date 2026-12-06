package com.jdluu.leafline.settings

import androidx.annotation.RawRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.R
import com.jdluu.leafline.theme.Padding
import com.jdluu.leafline.theme.Spacing
import com.jdluu.leafline.theme.sheetBelowStatusBar

/** One licence, with the full text that ships inside the app. */
internal enum class Licence(val title: String, @param:RawRes val text: Int) {
    APACHE_2_0("Apache License 2.0", R.raw.licence_apache_2_0),
    BSD_3_CLAUSE("BSD 3-Clause License", R.raw.licence_bsd_readium),
    MIT("MIT License", R.raw.licence_mit_jsoup),
    OFL_1_1("SIL Open Font License 1.1", R.raw.licence_ofl_1_1),
    BITSTREAM_VERA("Bitstream Vera Fonts licence", R.raw.licence_bitstream_vera)
}

/** Third-party code and fonts compiled into Leafline. Names and holders are not translated. */
internal data class OpenSourceComponent(
    val name: String,
    val copyright: String,
    val licence: Licence,
    /** Anything the licence text alone does not say, such as a second licence. */
    val note: String? = null
)

internal val OPEN_SOURCE_COMPONENTS = listOf(
    OpenSourceComponent("Readium Kotlin Toolkit", "Copyright (c) 2017, Readium", Licence.BSD_3_CLAUSE),
    OpenSourceComponent("AndroidX and Jetpack Compose", "Copyright The Android Open Source Project", Licence.APACHE_2_0),
    OpenSourceComponent("Kotlin and kotlinx.coroutines", "Copyright JetBrains s.r.o. and contributors", Licence.APACHE_2_0),
    OpenSourceComponent("Gson, Guava, and Error Prone annotations", "Copyright Google LLC", Licence.APACHE_2_0),
    OpenSourceComponent("OkHttp and Okio", "Copyright Square, Inc.", Licence.APACHE_2_0),
    OpenSourceComponent("Timber", "Copyright Jake Wharton", Licence.APACHE_2_0),
    OpenSourceComponent("Koi", "Copyright Xiaoke Zhang", Licence.APACHE_2_0),
    OpenSourceComponent("JSpecify", "Copyright The JSpecify Authors", Licence.APACHE_2_0),
    OpenSourceComponent("jsoup", "Copyright (c) 2009-2026 Jonathan Hedley", Licence.MIT),
    OpenSourceComponent(
        "OpenDyslexic font",
        "Original fonts copyright (c) 2003 Bitstream, Inc.",
        Licence.BITSTREAM_VERA,
        note = "OpenDyslexic changes and additional glyphs by Abelardo Gonzalez are licensed under " +
            "a Creative Commons Attribution 3.0 Unported License: " +
            "https://creativecommons.org/licenses/by/3.0/"
    ),
    OpenSourceComponent(
        "Accessible DfA font",
        "Copyright (c) Orange 2015, with Reserved Font Name Accessible-Dfa",
        Licence.OFL_1_1
    ),
    OpenSourceComponent(
        "iA Writer Duospace font",
        "Copyright (c) 2017 IBM Corp. with Reserved Font Name \"Plex\"",
        Licence.OFL_1_1
    )
)

/**
 * Licence files are hard-wrapped near 80 columns, which breaks badly on a phone.
 * This joins the lines of each paragraph back together, keeping list items,
 * numbered clauses, rules, and copyright lines on lines of their own. Only whitespace changes.
 */
internal fun reflowLicence(text: String): String {
    val startsOwnLine = Regex("""^(\*|-|•|\d+[.)]|\([a-z0-9]+\)|[a-z]\))\s""")
    val rule = Regex("""^[-=_*]{3,}$""")
    return text.replace("\r", "")
        .split(Regex("""\n\s*\n"""))
        .joinToString("\n\n") { paragraph ->
            val out = StringBuilder()
            var previousWasRule = true
            var previousWasCopyright = false
            for (raw in paragraph.lines()) {
                val line = raw.trim()
                if (line.isEmpty()) continue
                val isRule = rule.matches(line)
                if (out.isEmpty()) {
                    out.append(line)
                } else if (isRule || previousWasRule || previousWasCopyright || startsOwnLine.containsMatchIn(line)) {
                    out.append('\n').append(line)
                } else {
                    out.append(' ').append(line)
                }
                previousWasRule = isRule
                previousWasCopyright = line.startsWith("Copyright")
            }
            out.toString()
        }
        .trim()
}

/**
 * The libraries and fonts Leafline ships, each with its licence. Tapping an entry
 * opens its full text in place, so the notices stay readable offline.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OpenSourceLicencesSheet(onDismiss: () -> Unit) {
    val resources = LocalResources.current
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.sheetBelowStatusBar()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Padding.screen)
        ) {
            item {
                Text(
                    text = stringResource(R.string.settings_open_source_licences),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier
                        .padding(bottom = Spacing.xs)
                        .semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.settings_open_source_licences_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = Spacing.sm)
                )
            }
            items(OPEN_SOURCE_COMPONENTS, key = { it.name }) { component ->
                val isOpen = expanded == component.name
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button) {
                            expanded = if (isOpen) null else component.name
                        }
                        .padding(vertical = Spacing.xs)
                ) {
                    Text(component.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "${component.copyright} · ${component.licence.title}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isOpen) {
                        component.note?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = Spacing.xs)
                            )
                        }
                        val text = remember(component.licence) {
                            reflowLicence(
                                resources.openRawResource(component.licence.text).bufferedReader().use { it.readText() }
                            )
                        }
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = Spacing.xs)
                        )
                    }
                }
                HorizontalDivider()
            }
            item { Spacer(Modifier.height(Spacing.md)) }
        }
    }
}
