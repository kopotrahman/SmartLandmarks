package com.cse489.landmarks.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.drawable.DrawableCompat
import com.cse489.landmarks.R

object ScoreColors {

    /** Low score -> red, middle -> yellow, high score -> green (relative to the current data). */
    fun colorFor(score: Double, min: Double, max: Double): Int {
        val fraction = if (max - min < 1e-9) 0.5 else ((score - min) / (max - min)).coerceIn(0.0, 1.0)
        val hue = (120.0 * fraction).toFloat() // 0 = red, 60 = yellow, 120 = green
        return Color.HSVToColor(floatArrayOf(hue, 0.85f, 0.85f))
    }

    /** A map pin bitmap tinted with the given color. */
    fun markerDrawable(context: Context, color: Int): Drawable {
        val density = context.resources.displayMetrics.density
        val size = (40 * density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val pin = AppCompatResources.getDrawable(context, R.drawable.ic_marker)!!.mutate()
        DrawableCompat.setTint(pin, color)
        pin.setBounds(0, 0, size, size)
        pin.draw(canvas)

        // White dot in the pin's hole (hole centre is at 12,9 of the 24x24 viewport).
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.WHITE }
        canvas.drawCircle(size * 0.5f, size * 9f / 24f, size * 2.6f / 24f, paint)

        return BitmapDrawable(context.resources, bitmap)
    }
}
