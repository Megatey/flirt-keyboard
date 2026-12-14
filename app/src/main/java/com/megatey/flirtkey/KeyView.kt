package com.megatey.flirtkey

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.widget.TextView
import kotlin.math.max

/** A key with an optional small symbol in its top-right corner. */
class KeyView(ctx: Context) : TextView(ctx) {
    var cornerHint: String? = null
    var hintColor: Int = 0
    var insetPx: Int = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.RIGHT }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val h = cornerHint ?: return
        paint.color = hintColor
        paint.textSize = textSize * 0.48f
        canvas.drawText(h, width - insetPx - textSize * 0.32f, insetPx + paint.textSize * 1.25f, paint)
    }
}

/** A photo that fills the keyboard (cropped to fit), darkened so keys stay readable. */
class PhotoDrawable(private val bmp: Bitmap, private val dim: Int) : Drawable() {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val src = Rect()

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty || bmp.width == 0 || bmp.height == 0) return
        val scale = max(b.width() / bmp.width.toFloat(), b.height() / bmp.height.toFloat())
        val sw = (b.width() / scale).toInt()
        val sh = (b.height() / scale).toInt()
        val sx = (bmp.width - sw) / 2
        val sy = (bmp.height - sh) / 2
        src.set(sx, sy, sx + sw, sy + sh)
        canvas.drawBitmap(bmp, src, b, paint)
        canvas.drawColor(dim)
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
