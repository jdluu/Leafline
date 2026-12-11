package com.jdluu.leafline.reader.font

import android.net.Uri
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.shared.util.Url

/**
 * Points the page at the imported fonts that [CustomFontContainer] serves, so the WebView
 * fetches a font file only when the page uses it. The reader declares them to Readium when
 * a book opens; [inject] adds a font imported while the book is open.
 *
 * The rules used to carry every font inline as base64, built into one script: two large
 * fonts, such as a CJK family and an emoji font, ran the app out of memory.
 */
object CustomFontInjector {

    /** Where [CustomFontContainer] serves the fonts, relative to the book's root. */
    internal const val FONT_PATH = "leafline-fonts/"

    /** Where Readium's navigator serves the open book. */
    private const val PACKAGE_URL = "https://readium_package/"

    /** The font's address in the book, absolute so Readium leaves it as it is. */
    fun servedUrl(font: CustomFont): Url =
        Url("$PACKAGE_URL$FONT_PATH${Uri.encode(font.fileName)}")!!

    internal fun buildFontFacesCss(fonts: List<CustomFont>): String = fonts
        .filter { it.file.isFile }
        .joinToString("\n") { font ->
            "@font-face { font-family: '${cssString(font.name)}'; " +
                "src: url('${servedUrl(font)}'); }"
        }

    internal fun buildInjectionScript(fonts: List<CustomFont>): String? {
        val css = buildFontFacesCss(fonts)
        if (css.isEmpty()) return null
        return """
            (function() {
                var el = document.getElementById('leafline-custom-fonts');
                if (!el) {
                    el = document.createElement('style');
                    el.id = 'leafline-custom-fonts';
                    document.head.appendChild(el);
                }
                el.textContent = ${JSONObject.quote(css)};
            })();
        """.trimIndent()
    }

    fun inject(navigator: EpubNavigatorFragment?, fonts: List<CustomFont>) {
        if (navigator == null) return
        val js = buildInjectionScript(fonts) ?: return
        navigator.lifecycleScope.launch {
            try {
                navigator.evaluateJavascript(js)
            } catch (_: Exception) {}
        }
    }

    private fun cssString(text: String): String = text
        .replace(Regex("[\\u0000-\\u001f]"), "")
        .replace("\\", "\\\\")
        .replace("'", "\\'")
}
