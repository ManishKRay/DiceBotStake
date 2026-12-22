package com.example.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface

/**
 * Renders the live session profit curve as a crisp dark-mode Bitmap suitable for
 * Android NotificationCompat.BigPictureStyle in both the notification shade and lock screen.
 */
object ProfitGraphBitmapRenderer {

    private val BG_COLOR = Color.parseColor("#0F212E")
    private val INNER_BG_COLOR = Color.parseColor("#0B1822")
    private val BORDER_COLOR = Color.parseColor("#2A4150")
    private val ZERO_LINE_COLOR = Color.parseColor("#3B5566")
    private val IDLE_LINE_COLOR = Color.parseColor("#4D6575")
    private val GREEN_LINE = Color.parseColor("#00E701")
    private val GREEN_FILL_TOP = Color.argb(190, 0, 139, 109)
    private val GREEN_FILL_BOTTOM = Color.argb(120, 0, 91, 79)
    private val RED_LINE = Color.parseColor("#E9113C")
    private val RED_FILL_TOP = Color.argb(135, 107, 20, 44)
    private val RED_FILL_BOTTOM = Color.argb(195, 142, 20, 52)
    private val TEXT_PRIMARY = Color.parseColor("#FFFFFF")
    private val TEXT_MUTED = Color.parseColor("#9DB2C0")
    private val AMBER = Color.parseColor("#F5B041")

    fun render(
        values: List<Double>,
        profitText: String,
        isPositive: Boolean,
        wins: Int,
        losses: Int,
        curStreak: Int,
        maxStreak: Int,
        widthPx: Int = 720,
        heightPx: Int = 260
    ): Bitmap {
        val safeW = widthPx.coerceAtLeast(160)
        val safeH = heightPx.coerceAtLeast(90)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Outer card
        val outerRect = RectF(0f, 0f, safeW.toFloat(), safeH.toFloat())
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BG_COLOR }
        canvas.drawRoundRect(outerRect, 20f, 20f, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BORDER_COLOR
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(RectF(1f, 1f, safeW - 1f, safeH - 1f), 20f, 20f, borderPaint)

        // Header stats inside card
        val padX = 24f
        val headerLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_MUTED
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val profitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isPositive) GREEN_LINE else RED_LINE
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rightStatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_PRIMARY
            textSize = 21f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rightSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (curStreak > 0) AMBER else TEXT_MUTED
            textSize = 19f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        canvas.drawText("PROFIT", padX, 34f, headerLabelPaint)
        canvas.drawText(profitText, padX, 64f, profitPaint)
        canvas.drawText("W $wins  /  L $losses", safeW - padX, 36f, rightStatPaint)
        canvas.drawText("Grey $curStreak (Max $maxStreak)", safeW - padX, 64f, rightSubPaint)

        // Inner chart well
        val chartLeft = padX
        val chartTop = 80f
        val chartRight = safeW - padX
        val chartBottom = safeH - 18f
        val chartRect = RectF(chartLeft, chartTop, chartRight, chartBottom)
        val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INNER_BG_COLOR }
        canvas.drawRoundRect(chartRect, 14f, 14f, innerPaint)

        val innerW = (chartRight - chartLeft).coerceAtLeast(10f)
        val innerH = (chartBottom - chartTop).coerceAtLeast(10f)
        val plotTop = chartTop + 14f
        val plotBottom = chartBottom - 14f
        val plotH = (plotBottom - plotTop).coerceAtLeast(10f)

        val series = if (values.isEmpty()) listOf(0.0) else values
        if (series.size <= 1 || series.all { it == 0.0 }) {
            val idlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = IDLE_LINE_COLOR
                strokeWidth = 4f
                strokeCap = Paint.Cap.ROUND
            }
            val y = chartBottom - 22f
            canvas.drawLine(chartLeft + 14f, y, chartRight - 14f, y, idlePaint)
            return bitmap
        }

        val minVal = (series.minOrNull() ?: 0.0).coerceAtMost(0.0)
        val maxVal = (series.maxOrNull() ?: 0.0).coerceAtLeast(0.0)
        val span = (maxVal - minVal).takeIf { it > 0.0 } ?: 1.0
        val stepX = (innerW - 24f) / (series.size - 1).coerceAtLeast(1)
        val originX = chartLeft + 12f

        fun yFor(v: Double): Float {
            val norm = ((v - minVal) / span).toFloat()
            return plotTop + plotH * (1f - norm)
        }

        val zeroY = yFor(0.0).coerceIn(plotTop, plotBottom)

        val linePath = Path()
        val fillPath = Path()
        series.forEachIndexed { idx, v ->
            val x = originX + idx * stepX
            val y = yFor(v)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, zeroY)
                fillPath.lineTo(x, y)
            } else {
                val prevX = originX + (idx - 1) * stepX
                val prevY = yFor(series[idx - 1])
                val midX = (prevX + x) / 2f
                linePath.cubicTo(midX, prevY, midX, y, x, y)
                fillPath.cubicTo(midX, prevY, midX, y, x, y)
            }
        }
        fillPath.lineTo(originX + (series.size - 1) * stepX, zeroY)
        fillPath.close()

        val lineStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        // Above zero (green)
        canvas.save()
        canvas.clipRect(chartLeft, chartTop, chartRight, zeroY)
        val greenFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, plotTop, 0f, zeroY,
                GREEN_FILL_TOP, GREEN_FILL_BOTTOM,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(fillPath, greenFill)
        lineStroke.color = GREEN_LINE
        canvas.drawPath(linePath, lineStroke)
        canvas.restore()

        // Below zero (red)
        if (minVal < 0.0) {
            canvas.save()
            canvas.clipRect(chartLeft, zeroY, chartRight, chartBottom)
            val redFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, zeroY, 0f, plotBottom,
                    RED_FILL_TOP, RED_FILL_BOTTOM,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawPath(fillPath, redFill)
            lineStroke.color = RED_LINE
            canvas.drawPath(linePath, lineStroke)
            canvas.restore()
        }

        // Zero baseline
        val zeroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ZERO_LINE_COLOR
            strokeWidth = 2f
        }
        canvas.drawLine(originX, zeroY, chartRight - 12f, zeroY, zeroPaint)

        return bitmap
    }
}
