package com.ghostcapture.app.util

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager

/**
 * API 29–36 safe display bounds & density helper.
 * Avoids NoSuchMethodError on Android 10 (API 29) where WindowManager.maximumWindowMetrics does not exist.
 */
object DisplayCompat {

    data class DisplaySpec(
        val width: Int,
        val height: Int,
        val densityDpi: Int
    )

    fun getDisplayBounds(context: Context): Rect {
        val wm = context.getSystemService(WindowManager::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wm.maximumWindowMetrics.bounds
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay?.getRealMetrics(dm)
            val w = if (dm.widthPixels > 0) dm.widthPixels else context.resources.displayMetrics.widthPixels
            val h = if (dm.heightPixels > 0) dm.heightPixels else context.resources.displayMetrics.heightPixels
            Rect(0, 0, w, h)
        }
    }

    fun getDisplaySpec(context: Context): DisplaySpec {
        val bounds = getDisplayBounds(context)
        val density = context.resources.configuration.densityDpi
            .takeIf { it > 0 }
            ?: context.resources.displayMetrics.densityDpi.coerceAtLeast(DisplayMetrics.DENSITY_DEFAULT)
        return DisplaySpec(
            width = bounds.width().coerceAtLeast(1),
            height = bounds.height().coerceAtLeast(1),
            densityDpi = density
        )
    }
}
