package com.example.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import com.example.model.SupportedCoins
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight Bitmap renderer for circular coin badges inside the overlay service
 * (which uses Android Views instead of Compose). Bitmaps are cached by (coinCode, sizePx)
 * so rapid AutoBet updates allocate zero extra objects.
 */
object CoinBadgeBitmapRenderer {

    private val cache = HashMap<String, Bitmap>()

    fun getBitmap(coinCode: String, sizePx: Int): Bitmap {
        val code = coinCode.uppercase(Locale.US)
        val clampedSize = sizePx.coerceIn(16, 128)
        val key = "$code@$clampedSize"
        synchronized(cache) {
            cache[key]?.let { if (!it.isRecycled) return it }
            val bmp = render(code, clampedSize)
            cache[key] = bmp
            return bmp
        }
    }

    private fun render(code: String, sizePx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val s = sizePx.toFloat()
        val cx = s * 0.5f
        val cy = s * 0.5f
        val r = s * 0.5f

        val bgColor = when (code) {
            "INR" -> Color.parseColor("#138808")
            "USD" -> Color.parseColor("#20B26C")
            "EUR" -> Color.parseColor("#003399")
            "USDT" -> Color.parseColor("#26A17B")
            "USDC" -> Color.parseColor("#2775CA")
            "BTC" -> Color.parseColor("#F7931A")
            "BCH" -> Color.parseColor("#0AC18E")
            "ETH" -> Color.parseColor("#627EEA")
            "LTC" -> Color.parseColor("#345D9D")
            "DOGE" -> Color.parseColor("#C2A633")
            "XRP" -> Color.parseColor("#1E262E")
            "TRX" -> Color.parseColor("#EF0027")
            "EOS" -> Color.parseColor("#16191D")
            "BNB" -> Color.parseColor("#F3BA2F")
            "SOL" -> Color.parseColor("#13141A")
            "SHIB" -> Color.parseColor("#F00500")
            "LINK" -> Color.parseColor("#2A5ADA")
            "UNI" -> Color.parseColor("#FF007A")
            "POL" -> Color.parseColor("#8247E5")
            "DAI" -> Color.parseColor("#F5AC37")
            "APE" -> Color.parseColor("#0054F9")
            "CRO" -> Color.parseColor("#002D74")
            "SAND" -> Color.parseColor("#00ADEF")
            "BUSD" -> Color.parseColor("#F0B90B")
            "TRUMP" -> Color.parseColor("#163A63")
            else -> {
                val coin = SupportedCoins.byCode(code)
                Color.argb(
                    (coin.badgeColor.alpha * 255f).toInt().coerceIn(0, 255),
                    (coin.badgeColor.red * 255f).toInt().coerceIn(0, 255),
                    (coin.badgeColor.green * 255f).toInt().coerceIn(0, 255),
                    (coin.badgeColor.blue * 255f).toInt().coerceIn(0, 255)
                )
            }
        }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, r - s * 0.02f, bgPaint)

        // Subtle crisp border for dark badges
        if (code == "XRP" || code == "EOS" || code == "SOL" || code == "TRUMP") {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (s * 0.06f).coerceAtLeast(1f)
                color = if (code == "TRUMP") Color.parseColor("#E5B84B") else Color.argb(65, 255, 255, 255)
            }
            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth * 0.5f, borderPaint)
        }

        val whiteFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val whiteStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = (s * 0.085f).coerceAtLeast(1.2f)
        }

        when (code) {
            "ETH" -> {
                val top = Path().apply {
                    moveTo(cx, s * 0.16f)
                    lineTo(s * 0.72f, s * 0.51f)
                    lineTo(cx, s * 0.63f)
                    lineTo(s * 0.28f, s * 0.51f)
                    close()
                }
                val bottom = Path().apply {
                    moveTo(cx, s * 0.68f)
                    lineTo(s * 0.70f, s * 0.55f)
                    lineTo(cx, s * 0.85f)
                    lineTo(s * 0.30f, s * 0.55f)
                    close()
                }
                canvas.drawPath(top, whiteFill)
                canvas.drawPath(bottom, Paint(whiteFill).apply { alpha = 210 })
            }
            "SOL" -> {
                val grad = LinearGradient(
                    s * 0.2f, s * 0.2f, s * 0.8f, s * 0.8f,
                    Color.parseColor("#00FFA3"),
                    Color.parseColor("#DC1FFF"),
                    Shader.TileMode.CLAMP
                )
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = grad }
                val barH = s * 0.11f
                listOf(s * 0.29f, s * 0.45f, s * 0.61f).forEachIndexed { idx, y ->
                    val skew = if (idx == 1) -s * 0.05f else s * 0.05f
                    val bar = Path().apply {
                        moveTo(s * 0.25f + skew, y)
                        lineTo(s * 0.75f + skew, y)
                        lineTo(s * 0.75f - skew, y + barH)
                        lineTo(s * 0.25f - skew, y + barH)
                        close()
                    }
                    canvas.drawPath(bar, p)
                }
            }
            "TRX" -> {
                val p = Path().apply {
                    moveTo(s * 0.22f, s * 0.24f)
                    lineTo(s * 0.79f, s * 0.34f)
                    lineTo(s * 0.48f, s * 0.80f)
                    close()
                }
                whiteStroke.strokeWidth = (s * 0.075f).coerceAtLeast(1f)
                canvas.drawPath(p, whiteStroke)
                canvas.drawLine(s * 0.22f, s * 0.24f, s * 0.57f, s * 0.46f, whiteStroke)
                canvas.drawLine(s * 0.79f, s * 0.34f, s * 0.57f, s * 0.46f, whiteStroke)
                canvas.drawLine(s * 0.57f, s * 0.46f, s * 0.48f, s * 0.80f, whiteStroke)
            }
            "BNB" -> {
                val d = Path().apply {
                    moveTo(cx, s * 0.18f)
                    lineTo(s * 0.64f, s * 0.32f)
                    lineTo(cx, s * 0.46f)
                    lineTo(s * 0.36f, s * 0.32f)
                    close()
                }
                canvas.drawPath(d, whiteFill)
                canvas.drawCircle(cx, cy, s * 0.10f, whiteFill)
                val b = Path().apply {
                    moveTo(cx, s * 0.54f)
                    lineTo(s * 0.64f, s * 0.68f)
                    lineTo(cx, s * 0.82f)
                    lineTo(s * 0.36f, s * 0.68f)
                    close()
                }
                canvas.drawPath(b, whiteFill)
                canvas.drawCircle(s * 0.25f, cy, s * 0.07f, whiteFill)
                canvas.drawCircle(s * 0.75f, cy, s * 0.07f, whiteFill)
            }
            "LINK" -> {
                val hex = Path()
                for (i in 0 until 6) {
                    val angle = Math.toRadians((60 * i - 90).toDouble())
                    val px = cx + (s * 0.28f) * cos(angle).toFloat()
                    val py = cy + (s * 0.28f) * sin(angle).toFloat()
                    if (i == 0) hex.moveTo(px, py) else hex.lineTo(px, py)
                }
                hex.close()
                whiteStroke.strokeWidth = (s * 0.11f).coerceAtLeast(1.4f)
                canvas.drawPath(hex, whiteStroke)
            }
            "USDT" -> {
                val bar = Paint(whiteFill)
                canvas.drawRect(s * 0.25f, s * 0.24f, s * 0.75f, s * 0.36f, bar)
                canvas.drawRect(s * 0.43f, s * 0.33f, s * 0.57f, s * 0.77f, bar)
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    style = Paint.Style.STROKE
                    strokeWidth = (s * 0.065f).coerceAtLeast(1f)
                }
                canvas.drawOval(s * 0.20f, s * 0.41f, s * 0.80f, s * 0.56f, ring)
            }
            else -> {
                val glyph = when (code) {
                    "BTC", "BCH" -> "₿"
                    "USDC", "BUSD", "USD" -> "$"
                    "LTC" -> "Ł"
                    "DOGE" -> "Ð"
                    "XRP" -> "✕"
                    "DAI" -> "◈"
                    "EUR" -> "€"
                    "INR" -> "₹"
                    "POL" -> "⬟"
                    "UNI" -> "U"
                    "SHIB" -> "S"
                    "APE" -> "A"
                    "CRO" -> "C"
                    "SAND" -> "S"
                    "EOS" -> "ε"
                    "TRUMP" -> "T"
                    else -> code.take(1)
                }
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                    textSize = if (glyph.length == 1) s * 0.62f else s * 0.46f
                }
                if (code == "BTC" || code == "BCH") {
                    canvas.save()
                    canvas.rotate(if (code == "BTC") 14f else -14f, cx, cy)
                    val fm = textPaint.fontMetrics
                    val baseline = cy - (fm.ascent + fm.descent) * 0.5f
                    canvas.drawText(glyph, cx, baseline, textPaint)
                    canvas.restore()
                } else {
                    val fm = textPaint.fontMetrics
                    val baseline = cy - (fm.ascent + fm.descent) * 0.5f
                    canvas.drawText(glyph, cx, baseline, textPaint)
                }
            }
        }
        return bmp
    }
}
