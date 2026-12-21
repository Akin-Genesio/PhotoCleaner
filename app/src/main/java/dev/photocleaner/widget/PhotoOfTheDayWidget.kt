// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Akin Genesio

package dev.photocleaner.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.Size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.compose.ui.graphics.Color
import dev.photocleaner.MainActivity
import dev.photocleaner.PhotoCleanerApp
import dev.photocleaner.R
import dev.photocleaner.domain.model.MediaItem
import dev.photocleaner.domain.widget.WidgetPhotos
import dev.photocleaner.platform.uri

private fun Context.widgetPhotos(): WidgetPhotos = (applicationContext as PhotoCleanerApp).container.widgetPhotos

/** About a megapixel: what a widget's picture may weigh before the launcher refuses it. */
private val WIDGET_BITMAP = Size(1024, 1024)

/** The photo of the day on the home screen, with a button for another photo and one to send this one to the trash. */
class PhotoOfTheDayWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val photo = try {
            context.widgetPhotos().refresh(force = false)
        } catch (e: Exception) {
            null
        }
        val bitmap = photo?.let { loadBitmap(context, it) }
        provideContent {
            if (photo != null && bitmap != null) {
                Box(GlanceModifier.fillMaxSize()) {
                    Image(
                        provider = ImageProvider(bitmap),
                        contentDescription = context.getString(R.string.widget_photo_description),
                        contentScale = ContentScale.Crop,
                        modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity(openPhoto(context, photo))),
                    )
                    Box(GlanceModifier.fillMaxSize().padding(6.dp), contentAlignment = Alignment.BottomEnd) {
                        Row {
                            WidgetButton(R.drawable.ic_widget_refresh, context.getString(R.string.widget_other_photo), actionSendBroadcast(WidgetActionReceiver.intent(context, WidgetActionReceiver.REFRESH)))
                            WidgetButton(R.drawable.ic_widget_close, context.getString(R.string.widget_trash_photo), actionSendBroadcast(WidgetActionReceiver.intent(context, WidgetActionReceiver.TRASH)))
                        }
                    }
                }
            } else {
                Box(
                    GlanceModifier.fillMaxSize().background(Color(0xFF2E2E2E)).padding(12.dp).clickable(actionStartActivity(Intent(context, MainActivity::class.java))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = context.getString(R.string.widget_empty),
                        style = TextStyle(color = ColorProvider(Color.White), fontSize = 14.sp),
                    )
                }
            }
        }
    }

    private fun loadBitmap(context: Context, item: MediaItem): Bitmap? = try {
        // The gallery's own thumbnail already has the photo turned the right way up.
        context.contentResolver.loadThumbnail(item.uri, WIDGET_BITMAP, null)
    } catch (e: Exception) {
        null
    }

    /** Opens the photo in the app's own viewer. The address makes each photo's intent distinct for the launcher. */
    private fun openPhoto(context: Context, item: MediaItem): Intent = Intent(context, MainActivity::class.java)
        .setData(item.uri)
        .putExtra(MainActivity.EXTRA_OPEN_PHOTO, item.id)
}

@androidx.compose.runtime.Composable
private fun WidgetButton(icon: Int, description: String, action: androidx.glance.action.Action) {
    Box(
        modifier = GlanceModifier.padding(start = 6.dp).size(36.dp).background(ImageProvider(R.drawable.widget_button_background)).clickable(action),
        contentAlignment = Alignment.Center,
    ) {
        Image(provider = ImageProvider(icon), contentDescription = description, modifier = GlanceModifier.size(20.dp))
    }
}

/** The widget's entry for the launcher; the daily draw is scheduled while at least one widget exists. */
class PhotoOfTheDayReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PhotoOfTheDayWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        PhotoOfTheDayWork.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        PhotoOfTheDayWork.cancel(context)
    }
}
