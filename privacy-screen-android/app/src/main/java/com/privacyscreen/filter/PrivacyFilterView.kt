package com.privacyscreen.filter

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Shader
import android.view.View

/**
 * Capa que se dibuja encima de toda la pantalla.
 *  - Oscurece la imagen (baja luminancia y contraste: desde un ángulo o a distancia se lee mucho peor).
 *  - Añade una micro-rejilla de líneas que imita las láminas de un protector de privacidad.
 *  - En modo "apagón" tapa la pantalla por completo.
 */
@SuppressLint("ViewConstructor")
class PrivacyFilterView(context: Context) : View(context) {

    var intensity = Prefs.DEFAULT_INTENSITY / 100f
        set(value) { field = value.coerceIn(0f, 1f); invalidate() }

    var pattern = Prefs.DEFAULT_PATTERN
        set(value) { if (field != value) { field = value; rebuildShader() } }

    var period = Prefs.DEFAULT_DENSITY
        set(value) { if (field != value) { field = value; rebuildShader() } }

    var blackout = false
        set(value) { field = value; invalidate() }

    var blackoutMessage = ""
        set(value) { field = value; invalidate() }

    private val tintPaint = Paint()
    private val patternPaint = Paint()
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(140, 140, 140)
        textAlign = Paint.Align.CENTER
    }

    init {
        rebuildShader()
    }

    private fun rebuildShader() {
        if (pattern == 0) {
            patternPaint.shader = null
        } else {
            val p = period.coerceIn(2, 12)
            val dark = (p / 2).coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(p, p, Bitmap.Config.ARGB_8888)
            for (y in 0 until p) {
                for (x in 0 until p) {
                    val on = when (pattern) {
                        1 -> y < dark
                        2 -> x < dark
                        else -> (x < dark) != (y < dark)
                    }
                    if (on) bmp.setPixel(x, y, Color.BLACK)
                }
            }
            patternPaint.shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (blackout) {
            canvas.drawColor(Color.BLACK)
            drawBlackoutText(canvas)
            return
        }
        tintPaint.color = Color.argb((intensity * 255).toInt(), 0, 0, 0)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), tintPaint)

        if (patternPaint.shader != null) {
            patternPaint.alpha = ((0.35f + intensity * 0.65f).coerceAtMost(1f) * 255).toInt()
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), patternPaint)
        }
    }

    private fun drawBlackoutText(canvas: Canvas) {
        val d = resources.displayMetrics.density
        val cx = width / 2f
        var y = height / 2f - 40 * d
        textPaint.textSize = 22 * d
        canvas.drawText("Pantalla protegida", cx, y, textPaint)
        y += 34 * d
        textPaint.textSize = 15 * d
        if (blackoutMessage.isNotEmpty()) {
            canvas.drawText(blackoutMessage, cx, y, textPaint)
            y += 26 * d
        }
        canvas.drawText("Toca para continuar", cx, y, textPaint)
    }
}
