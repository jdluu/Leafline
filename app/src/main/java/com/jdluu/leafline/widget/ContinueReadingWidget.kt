package com.jdluu.leafline.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.jdluu.leafline.MainActivity
import com.jdluu.leafline.R
import com.jdluu.leafline.ReaderActivity
import com.jdluu.leafline.di.appContainer
import com.jdluu.leafline.library.cover.BitmapMemoryCache
import com.jdluu.leafline.theme.DarkColorScheme
import com.jdluu.leafline.theme.LightColorScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * A home screen widget that reopens the book read most recently, at its place.
 * It shows the cover when there is room, the title, the authors, and how much is read.
 */
class ContinueReadingWidget : GlanceAppWidget() {

    // Exact, so the cover can follow the widget's real height.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // While a session is open, an update only recomposes it, so the book is
        // collected inside the composition rather than read once before it.
        val shown = context.appContainer.libraryRepository.getRecentlyReadBooks(1)
            .map { books -> ContinueReading.from(books.firstOrNull()) }
            .distinctUntilChanged()
            .map { book -> book to book?.coverPath?.let(::decodeCover) }
            .flowOn(Dispatchers.IO)
        val initial = shown.first()
        provideContent {
            val (book, cover) = shown.collectAsState(initial).value
            GlanceTheme(colors = colors) {
                if (book == null) EmptyContent() else BookContent(book, cover)
            }
        }
    }

    private fun decodeCover(path: String): Bitmap? =
        BitmapMemoryCache.decodeSampledBitmap(path, COVER_WIDTH_PX, COVER_HEIGHT_PX)

    companion object {
        private const val COVER_WIDTH_PX = 200
        private const val COVER_HEIGHT_PX = 300
        private val colors = ColorProviders(light = LightColorScheme, dark = DarkColorScheme)
    }
}

@Composable
private fun BookContent(book: ContinueReading, cover: Bitmap?) {
    val context = LocalContext.current
    val percent = book.percentRead?.let { context.getString(R.string.reading_progress_percent_read, it) }
    val description = listOfNotNull(
        context.getString(R.string.widget_continue_reading_book, book.title),
        percent
    ).joinToString(", ")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(16.dp)
            .padding(12.dp)
            .clickable(actionStartActivity(ReaderActivity.newIntent(context, book.filePath)))
            .semantics { contentDescription = description }
    ) {
        val size = LocalSize.current
        if (cover != null && size.width >= 220.dp) {
            // A book cover is about 2:3; Glance has no aspect ratio, so the width follows
            // the height, capped so the title keeps most of the row.
            val coverWidth = minOf((size.height - 24.dp) * 2 / 3, size.width * 0.35f)
            Image(
                provider = ImageProvider(cover),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = GlanceModifier.width(coverWidth).fillMaxHeight().cornerRadius(6.dp)
            )
            Spacer(GlanceModifier.width(12.dp))
        }
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                context.getString(R.string.library_book_cards_continue_reading),
                style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
            Text(
                book.title,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Medium),
                maxLines = 2
            )
            if (book.authors.isNotBlank()) {
                Text(
                    book.authors,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp),
                    maxLines = 1
                )
            }
            if (percent != null) {
                Text(
                    percent,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun EmptyContent() {
    val context = LocalContext.current
    Column(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(16.dp)
            .padding(12.dp)
            .clickable(androidx.glance.action.actionStartActivity<MainActivity>())
    ) {
        Text(
            context.getString(R.string.widget_continue_reading_empty_title),
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Medium),
            maxLines = 2
        )
        Text(
            context.getString(R.string.widget_continue_reading_empty_body),
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp),
            maxLines = 3
        )
    }
}

/** The system's entry point for [ContinueReadingWidget]. */
class ContinueReadingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ContinueReadingWidget()
}
