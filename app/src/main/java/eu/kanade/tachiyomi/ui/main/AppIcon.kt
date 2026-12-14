package eu.kanade.tachiyomi.ui.main

import android.content.Context
import android.graphics.Bitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import eu.kanade.tachiyomi.R

/**
 * SY-specific file
 *
 * Notification icons for the app logo.
 */
object AppIcon {
    fun notificationLargeIcon(context: Context): Bitmap {
        // The launcher icon is an adaptive icon. BitmapFactory cannot decode the XML and returns null.
        val drawable = ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
        val size = drawable?.intrinsicWidth?.takeIf { it > 0 } ?: 192
        return drawable?.toBitmap(width = size, height = size)
            ?: Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    }

    fun notificationSmallIcon(): Int = R.drawable.ic_mihon
}
