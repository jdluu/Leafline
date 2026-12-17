package com.jdluu.leafline.reader.selection

import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build

object DictionaryLookupHelper {

    const val COLORDICT_ACTION = "colordict.intent.action.SEARCH"
    const val EXTRA_QUERY = "EXTRA_QUERY"
    const val EXTRA_FULLSCREEN = "EXTRA_FULLSCREEN"

    private val PUNCTUATION_CHARS = charArrayOf(
        '"', '\'', '“', '”', '‘', '’', '«', '»',
        '.', ',', ';', ':', '!', '?',
        '(', ')', '[', ']', '{', '}',
        '—', '–', '-', '…', '`'
    )

    fun sanitizeQuery(rawText: String): String {
        val trimmed = rawText.trim()
        val cleaned = trimmed.trim(*PUNCTUATION_CHARS).trim()
        return cleaned.ifBlank { trimmed }
    }

    fun buildColorDictIntent(query: String): Intent {
        return Intent(COLORDICT_ACTION).apply {
            putExtra(EXTRA_QUERY, query)
            putExtra(Intent.EXTRA_TEXT, query)
            putExtra(EXTRA_FULLSCREEN, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildDefineIntent(query: String): Intent {
        return Intent(Intent.ACTION_DEFINE).apply {
            putExtra(Intent.EXTRA_TEXT, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildProcessTextIntent(text: String, readonly: Boolean = true): Intent {
        return Intent(Intent.ACTION_PROCESS_TEXT).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_PROCESS_TEXT, text)
            putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, readonly)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildShareIntent(text: String, title: String? = null): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            if (!title.isNullOrBlank()) {
                putExtra(Intent.EXTRA_TITLE, title)
            }
        }
    }

    fun buildWebSearchIntent(query: String): Intent {
        val url = "https://duckduckgo.com/?q=define+" + Uri.encode(query)
        return Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun resolveDictionaryIntent(pm: PackageManager, query: String): Intent? {
        val colorDictIntent = buildColorDictIntent(query)
        if (pm.resolveActivity(colorDictIntent, 0) != null) {
            return colorDictIntent
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val defineIntent = buildDefineIntent(query)
            if (pm.resolveActivity(defineIntent, 0) != null) {
                return defineIntent
            }
        }

        val baseProcessText = buildProcessTextIntent(query)
        val activities = pm.queryIntentActivities(baseProcessText, 0)
        val dictActivity = activities.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase()
            val pkg = info.activityInfo.packageName.lowercase()
            label.contains("dict") || label.contains("define") || label.contains("lexicon") ||
                label.contains("lookup") || pkg.contains("dict") || pkg.contains("define")
        }

        if (dictActivity != null) {
            return Intent(baseProcessText).apply {
                setClassName(dictActivity.activityInfo.packageName, dictActivity.activityInfo.name)
            }
        }

        return null
    }

    fun findProcessTextActivities(pm: PackageManager, callingPackage: String = ""): List<ResolveInfo> {
        val intent = Intent(Intent.ACTION_PROCESS_TEXT).apply {
            type = "text/plain"
        }
        return pm.queryIntentActivities(intent, 0).filter { info ->
            info.activityInfo.packageName != callingPackage
        }
    }
}
