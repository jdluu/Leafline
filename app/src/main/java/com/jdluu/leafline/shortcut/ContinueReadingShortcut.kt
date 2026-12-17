package com.jdluu.leafline.shortcut

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.jdluu.leafline.R
import com.jdluu.leafline.ReaderActivity

object ContinueReadingShortcut {

    private const val ID = "continue-reading"

    fun publish(context: Context, book: ContinueReading?) {
        if (book == null) {
            ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(ID))
            return
        }
        val label = context.getString(R.string.shortcut_continue_reading_book, book.title)
        val shortcut = ShortcutInfoCompat.Builder(context, ID)
            .setShortLabel(context.getString(R.string.library_book_cards_continue_reading))
            .setLongLabel(label)
            .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(ReaderActivity.newIntent(context, book.filePath).setAction(Intent.ACTION_VIEW))
            .build()
        ShortcutManagerCompat.setDynamicShortcuts(context, listOf(shortcut))
    }
}
