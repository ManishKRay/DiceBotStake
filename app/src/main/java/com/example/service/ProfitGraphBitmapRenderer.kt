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

data class ProfitGraphPalette(
    val outerBgColor: Int = Color.TRANSPARENT,
    val wellBgColor: Int = Color.argb(26, 255, 255, 255),
    val borderColor: Int = Color.argb(36, 255, 255, 255),
    val zeroLineColor: Int = Color.argb(64, 255, 255, 255),
    val idleLineColor: Int = Color.argb(74, 255, 255, 255),
    val greenLine: Int = Color.parseColor("#00E701"),
    val greenFillTop: Int = Color.argb(153, 0, 200, 83),
    val greenFillBottom: Int = Color.argb(20, 0, 200, 83),
    val redLine: Int = Color.parseColor("#FF4B6B"),
    val redFillTop: Int = Color.argb(22, 233, 17, 60),
    val redFillBottom: Int = Color.argb(136, 233, 17, 60),
    val textPrimary: Int = Color.parseColor("#F2F5F8"),
    val textMuted: Int = Color.parseColor("#B0B8C4"),
    val streakWarn: Int = Color.parseColor("#F5B041")
) {
    companion object {
        fun light(): ProfitGraphPalette = ProfitGraphPalette(
            outerBgColor = Color.TRANSPARENT,
            wellBgColor = Color.argb(16, 0, 0, 0),
            borderColor = Color.argb(30, 0, 0, 0),
            zeroLineColor = Color.argb(51, 0, 0, 0),
            idleLineColor = Color.argb(61, 0, 0, 0),
            greenLine = Color.parseColor("#008F01"),
            greenFillTop = Color.argb(136, 0, 184, 77),
            greenFillBottom = Color.argb(16, 0, 184, 77),
            redLine = Color.parseColor("#C81038"),
            redFillTop = Color.argb(20, 233, 17, 60),
            redFillBottom = Color.argb(114, 233, 17, 60),
            textPrimary = Color.parseColor("#161C24"),
            textMuted = Color.parseColor("#53606E"),
            streakWarn = Color.parseColor("#9E6400")
        )

        fun dark(): ProfitGraphPalette = ProfitGraphPalette()

        fun stakeFloatingCard(): ProfitGraphPalette = ProfitGraphPalette(
            outerBgColor = Color.TRANSPARENT,
            wellBgColor = Color.parseColor("#0B1822"),
            borderColor = Color.parseColor("#2A4150"),
            zeroLineColor = Color.parseColor("#3B5566"),
            idleLineColor = Color.parseColor("#4D6575"),
            greenLine = Color.parseColor("#00E701"),
            greenFillTop = Color.argb(175, 0, 139, 109),
            greenFillBottom = Color.argb(60, 0, 91, 79),
            redLine = Color.parseColor("#E9113C"),
            redFillTop = Color.argb(50, 107, 20, 44),
            redFillBottom = Color.argb(180, 142, 20, 52),
            textPrimary = Color.parseColor("#FFFFFF"),
            textMuted = Color.parseColor("#9DB2C0"),
            streakWarn = Color.parseColor("#F5B041")
        )
    }
}

/**
 * Renders the live session profit curve onto a transparent-outer Bitmap so it blends seamlessly
 * into both Light and Dark system notification panels (and the Stake floating small window).
 */
object ProfitGraphBitmapRenderer {

    /**
     * Downsamples an arbitrarily long profit series while preserving the starting point,
     * the exact latest point, and every bucket's min/max peak & dip so the full session
     * history from roll 0 until reset stays visible in one continuous graph.
     */
    fun downsampleSeries(values: List<Double>, maxPoints: Int = 240): List<Double> {
        if (values.size <= maxPoints || maxPoints < 4) return values
        val out = ArrayList<Double>(maxPoints + 2)
        out.add(values.first())
        val middleCount = values.size - 2
        val buckets = ((maxPoints - 2) / 2).coerceAtLeast(1)
        val bucketSize = middleCount.toDouble() / buckets.toDouble()
        for (b in 0 until buckets) {
            val start = 1 + (b * bucketSize).toInt().coerceAtMost(values.size - 2)
            val endExclusive = if (b == buckets - 1) {
                values.size - 1
            } else {
                (1 + ((b + 1) * bucketSize).toInt()).coerceIn(start + 1, values.size - 1)
            }
            var minIdx = start
            var maxIdx = start
            for (i in start until endExclusive) {
                if (values[i] < values[minIdx]) minIdx = i
                if (values[i] > values[maxIdx]) maxIdx = i
            }
            if (minIdx == maxIdx) {
                out.add(values[minIdx])
            } else if (minIdx < maxIdx) {
                out.add(values[minIdx])
                out.add(values[maxIdx])
            } else {
                out.add(values[maxIdx])
                out.add(values[minIdx])
            }
        }
        out.add(values.last())
        return out
    }

    fun render(
        values: List<Double>,
        profitText: String = "",
        isPositive: Boolean = true,
        wins: Int = 0,
        losses: Int = 0,
        curStreak: Int = 0,
        maxStreak: Int = 0,
        widthPx: Int = 720,
        heightPx: Int = 260,
        showHeader: Boolean = true,
        palette: ProfitGraphPalette = ProfitGraphPalette.dark()
    ): Bitmap {
        val safeW = widthPx.coerceAtLeast(140)
        val safeH = heightPx.coerceAtLeast(70)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (palette.outerBgColor != Color.TRANSPARENT) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.outerBgColor }
            canvas.drawRoundRect(RectF(0f, 0f, safeW.toFloat(), safeH.toFloat()), 16f, 16f, bgPaint)
        }

        val padX = if (showHeader) 20f else 2f
        val chartTop = if (showHeader) {
            val headerLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.textMuted
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val profitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isPositive) palette.greenLine else palette.redLine
                textSize = 26f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val rightStatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.textPrimary
                textSize = 21f
                textAlign = Paint.Align.RIGHT
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val rightSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (curStreak > 0) palette.streakWarn else palette.textMuted
                textSize = 19f
                textAlign = Paint.Align.RIGHT
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText("PROFIT", padX, 34f, headerLabelPaint)
            canvas.drawText(profitText, padX, 64f, profitPaint)
            canvas.drawText("W $wins  /  L $losses", safeW - padX, 36f, rightStatPaint)
            canvas.drawText("Grey $curStreak (Max $maxStreak)", safeW - padX, 64f, rightSubPaint)
            80f
        } else {
            2f
        }

        val chartLeft = padX
        val chartRight = safeW - padX
        val chartBottom = if (showHeader) safeH - 12f else safeH - 2f
        val chartRect = RectF(chartLeft, chartTop, chartRight, chartBottom)
        val cornerRadius = if (showHeader) 14f else 18f

        val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.wellBgColor }
        canvas.drawRoundRect(chartRect, cornerRadius, cornerRadius, innerPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.borderColor
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(chartRect, cornerRadius, cornerRadius, borderPaint)

        val innerW = (chartRight - chartLeft).coerceAtLeast(10f)
        val plotTop = chartTop + 14f
        val plotBottom = chartBottom - 14f
        val plotH = (plotBottom - plotTop).coerceAtLeast(10f)

        val rawSeries = if (values.isEmpty()) listOf(0.0) else values
        val series = downsampleSeries(rawSeries, maxPoints = 240)
        if (series.size <= 1 || series.all { it == 0.0 }) {
            val idlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.idleLineColor
                strokeWidth = 4f
                strokeCap = Paint.Cap.ROUND
            }
            val y = (plotTop + plotBottom) * 0.5f
            canvas.drawLine(chartLeft + 16f, y, chartRight - 16f, y, idlePaint)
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

        val clipPath = Path().apply {
            addRoundRect(chartRect, cornerRadius, cornerRadius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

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
                palette.greenFillTop, palette.greenFillBottom,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(fillPath, greenFill)
        lineStroke.color = palette.greenLine
        canvas.drawPath(linePath, lineStroke)
        canvas.restore()

        // Below zero (red)
        if (minVal < 0.0) {
            canvas.save()
            canvas.clipRect(chartLeft, zeroY, chartRight, chartBottom)
            val redFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, zeroY, 0f, plotBottom,
                    palette.redFillTop, palette.redFillBottom,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawPath(fillPath, redFill)
            lineStroke.color = palette.redLine
            canvas.drawPath(linePath, lineStroke)
            canvas.restore()
        }

        // Zero baseline
        val zeroPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.zeroLineColor
            strokeWidth = 2f
        }
        canvas.drawLine(originX, zeroY, chartRight - 12f, zeroY, zeroPaint)
        canvas.restore()

        return bitmap
    }
}
