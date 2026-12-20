package com.jdluu.leafline.settings

import android.net.Uri

internal const val SOURCE_CODE_URL = "https://github.com/jdluu/Leafline"
private const val NEW_ISSUE_URL = "$SOURCE_CODE_URL/issues/new"

/** The template name and query keys match `.github/ISSUE_TEMPLATE/problem.yml`; GitHub drops any that do not. */
internal fun problemReportUrl(appVersion: String, androidVersion: String): String =
    Uri.parse(NEW_ISSUE_URL).buildUpon()
        .appendQueryParameter("template", "problem.yml")
        .appendQueryParameter("version", appVersion)
        .appendQueryParameter("android", androidVersion)
        .build()
        .toString()
