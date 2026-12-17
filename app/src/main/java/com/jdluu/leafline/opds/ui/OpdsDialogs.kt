package com.jdluu.leafline.opds.ui

import com.jdluu.leafline.opds.model.DownloadFailure
import androidx.annotation.StringRes
import com.jdluu.leafline.R
import com.jdluu.leafline.sendsCredentialsInTheClear
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.RadioButton
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jdluu.leafline.opds.model.DownloadStatus
import com.jdluu.leafline.opds.model.OpdsBook
import com.jdluu.leafline.opds.model.OpdsFeedSource
import com.jdluu.leafline.theme.LeaflineTextField
import com.jdluu.leafline.theme.Spacing

/** "Blue Box Press · 2020 · English": what the catalog says about the edition. */
internal fun bookFacts(book: OpdsBook, locale: java.util.Locale = java.util.Locale.getDefault()): String = listOfNotNull(
    book.publisher,
    book.publishedYear?.toString(),
    book.language?.let { code ->
        java.util.Locale.forLanguageTag(code).getDisplayLanguage(locale).ifBlank { null }
            ?.replaceFirstChar { it.titlecase(locale) }
    }
).joinToString(" · ")

/** Catalogs such as Grimmory tag a book with a dozen or more genres; a few say enough. */
internal const val PREVIEW_GENRE_LIMIT = 6

/** The genres the preview names, and how many it leaves out. */
internal fun previewGenres(categories: List<String>): Pair<List<String>, Int> =
    categories.take(PREVIEW_GENRE_LIMIT) to (categories.size - PREVIEW_GENRE_LIMIT).coerceAtLeast(0)

@Composable
internal fun OpdsBookDetailDialog(
    book: OpdsBook,
    downloadStatus: DownloadStatus,
    isInLibrary: Boolean,
    onDismiss: () -> Unit,
    onDownloadClick: () -> Unit,
    onOpenInReader: () -> Unit,
    coverAuthHeader: String? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = book.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    val cover = com.jdluu.leafline.opds.rememberOpdsCoverBitmap(book.coverUrl, coverAuthHeader)
                    if (cover != null) {
                        androidx.compose.foundation.Image(
                            bitmap = cover.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(88.dp)
                                .aspectRatio(2f / 3f)
                                .clip(MaterialTheme.shapes.small)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        if (!book.author.isNullOrBlank()) {
                            Text(
                                text = stringResource(R.string.opds_by, book.author.toString()),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        book.formattedSeries()?.let {
                            Text(text = it, style = MaterialTheme.typography.bodyMedium)
                        }
                        val facts = remember(book) { bookFacts(book) }
                        if (facts.isNotEmpty()) {
                            Text(
                                text = facts,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Subjects are information, not actions, so they read as text that wraps
                // instead of chips that look tappable and clip a long subject.
                if (book.categories.isNotEmpty()) {
                    val (shown, hidden) = previewGenres(book.categories)
                    val genres = shown.joinToString(" · ")
                    Text(
                        text = if (hidden == 0) {
                            genres
                        } else {
                            pluralStringResource(R.plurals.opds_genres_more, hidden, genres, hidden)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (!book.summary.isNullOrBlank()) {
                    Text(
                        text = book.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (!isInLibrary && book.downloadUrl.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.opds_this_catalog_does_not_offer_an),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                when (downloadStatus) {
                    is DownloadStatus.Downloading -> {
                        LinearProgressIndicator(
                            progress = { downloadStatus.progressFraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = stringResource(R.string.opds_downloading, ((downloadStatus.progressFraction * 100).toInt()).toString()),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    is DownloadStatus.Importing -> {
                        Text(
                            text = stringResource(R.string.opds_importing_into_your_leafline_library),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    is DownloadStatus.Error -> {
                        Text(
                            // Each reason is already a whole sentence; a "Download error:" prefix
                            // only repeated what the red text says.
                            text = downloadStatus.message ?: stringResource(
                                when (downloadStatus.reason) {
                                    DownloadFailure.NO_LINK -> R.string.opds_download_no_link
                                    DownloadFailure.NOT_EPUB -> R.string.opds_download_not_epub
                                    DownloadFailure.DRM_PROTECTED -> R.string.opds_download_drm_protected
                                    DownloadFailure.FAILED -> R.string.opds_download_failed_generic
                                }
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    else -> {}
                }
            }
        },
        confirmButton = {
            if (isInLibrary) {
                Button(onClick = onOpenInReader) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text(stringResource(R.string.opds_read_book))
                }
            } else if (!book.downloadUrl.isNullOrBlank()) {
                Button(
                    onClick = onDownloadClick,
                    enabled = downloadStatus !is DownloadStatus.Downloading && downloadStatus !is DownloadStatus.Importing
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDownload,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text(stringResource(R.string.opds_download_add_to_library))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.notes_export_close))
            }
        }
    )
}

internal enum class OpdsAuthType(@StringRes val label: Int) {
    NONE(R.string.opds_none),
    BASIC(R.string.opds_auth_basic),
    BEARER(R.string.opds_auth_token)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddOpdsFeedDialog(
    onDismiss: () -> Unit,
    initialTitle: String = "",
    initialUrl: String = "",
    initialUsername: String = "",
    initialAuthType: OpdsAuthType = OpdsAuthType.NONE,
    // Editing a saved catalog: a blank password or token keeps the one already saved.
    editing: Boolean = false,
    onAdd: (String, String, String?, String?, String?) -> Unit
) {
    val stringRes = LocalResources.current
    // A rotation or theme change keeps what was typed. The password and token are left
    // out on purpose: saved instance state leaves the app's process, and secrets do not.
    var title by rememberSaveable { mutableStateOf(initialTitle) }
    var url by rememberSaveable { mutableStateOf(initialUrl) }
    var authType by rememberSaveable { mutableStateOf(initialAuthType) }
    var username by rememberSaveable { mutableStateOf(initialUsername) }
    var password by remember { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var token by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    // A saved password is sent too when the field is left blank, so this follows the
    // sign-in type rather than what has been typed.
    val cleartextWarning = if (authType != OpdsAuthType.NONE && sendsCredentialsInTheClear(url)) {
        stringResource(R.string.unencrypted_address_warning)
    } else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (editing) R.string.opds_edit_catalog else R.string.opds_add_catalog_feed))
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                if (!editing) {
                    Text(
                        text = stringResource(R.string.opds_add_an_opds_catalog_url_from),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LeaflineTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = stringResource(R.string.opds_feed_name),
                    placeholder = stringResource(R.string.opds_my_calibre_library)
                )
                LeaflineTextField(
                    value = url,
                    onValueChange = { url = it; isError = false },
                    label = stringResource(R.string.opds_opds_url),
                    placeholder = "http://192.168.1.10:8080/opds",
                    keyboardType = KeyboardType.Uri,
                    isError = isError,
                    supportingText = if (isError) stringResource(R.string.opds_url_must_start_with_http_or) else null
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = stringResource(R.string.opds_authentication),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Three equal segments cut "Token" short at the largest text sizes, so
                // there the same choice is a list of radio buttons with room for each label.
                if (LocalDensity.current.fontScale > STACKED_AUTH_CHOICE_FONT_SCALE) {
                    Column(modifier = Modifier.fillMaxWidth().selectableGroup()) {
                        OpdsAuthType.entries.forEach { type ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .selectable(
                                        selected = authType == type,
                                        onClick = { authType = type },
                                        role = Role.RadioButton
                                    )
                            ) {
                                RadioButton(selected = authType == type, onClick = null)
                                Text(
                                    stringResource(type.label),
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.padding(start = Spacing.sm)
                                )
                            }
                        }
                    }
                } else SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    OpdsAuthType.entries.forEachIndexed { index, type ->
                        SegmentedButton(
                            selected = authType == type,
                            onClick = { authType = type },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = OpdsAuthType.entries.size
                            ),
                            // No leading icon: the default check glyph reserves width and
                            // forces these three labels to wrap.
                            icon = {},
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(type.label), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                when (authType) {
                    OpdsAuthType.NONE -> { /* Open catalog: nothing more to ask for. */ }
                    OpdsAuthType.BASIC -> {
                        LeaflineTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = stringResource(R.string.opds_username),
                            placeholder = "admin"
                        )
                        LeaflineTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = stringResource(R.string.opds_password),
                            supportingText = listOfNotNull(
                                if (editing && initialAuthType == OpdsAuthType.BASIC) {
                                    stringResource(R.string.opds_blank_keeps_saved_password)
                                } else null,
                                cleartextWarning
                            ).joinToString(" ").ifEmpty { null },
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
                    }
                    OpdsAuthType.BEARER -> {
                        LeaflineTextField(
                            value = token,
                            onValueChange = { token = it },
                            label = stringResource(R.string.opds_api_bearer_token),
                            placeholder = "kavita-api-key",
                            supportingText = listOfNotNull(
                                if (editing && initialAuthType == OpdsAuthType.BEARER) {
                                    stringResource(R.string.opds_blank_keeps_saved_token)
                                } else null,
                                cleartextWarning
                            ).joinToString(" ").ifEmpty { null }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = url.trim()
                    if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                        onAdd(
                            title.trim().ifEmpty { stringRes.getString(R.string.opds_custom_catalog) },
                            trimmed,
                            if (authType == OpdsAuthType.BASIC) username.trim().ifBlank { null } else null,
                            if (authType == OpdsAuthType.BASIC) password.ifBlank { null } else null,
                            if (authType == OpdsAuthType.BEARER) token.trim().ifBlank { null } else null
                        )
                    } else {
                        isError = true
                    }
                }
            ) {
                Text(stringResource(if (editing) R.string.opds_save_catalog else R.string.opds_add_feed))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.book_detail_cancel))
            }
        }
    )
}

@Composable
internal fun OpdsRemoveCredentialsDialog(
    source: OpdsFeedSource,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.opds_remove_saved_credentials)) },
        text = {
            Text(
                stringResource(R.string.opds_keeps_its_place_in_the_list, source.title.toString())
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.opds_remove_credentials), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.opds_keep))
            }
        }
    )
}

@Composable
internal fun OpdsDeleteCatalogDialog(
    source: OpdsFeedSource,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.opds_delete_catalog_title)) },
        text = { Text(stringResource(R.string.opds_delete_catalog_body, source.title.toString())) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.opds_delete_catalog), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.opds_keep))
            }
        }
    )
}

/** Above this system font scale the sign-in choice stacks instead of sitting in one row. */
private const val STACKED_AUTH_CHOICE_FONT_SCALE = 1.5f
