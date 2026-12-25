package com.example.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.example.model.SupportedCoins
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Exact Android Canvas port of the Compose vector marks in `CoinBadge.kt` so that
 * floating window and floating icon coin logos match the main app 1-to-1.
 * Bitmaps are cached by (coinCode, sizePx) for zero allocations during AutoBet updates.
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
        val w = sizePx.toFloat()
        val h = sizePx.toFloat()
        val cx = w * 0.5f
        val cy = h * 0.5f
        val r = w * 0.5f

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

        // Clip cleanly to circle (matching CircleShape in CoinBadge.kt)
        val clipPath = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)

        canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor
            style = Paint.Style.FILL
        })

        when (code) {
            "INR" -> drawIndiaFlagBands(canvas, w, h)
            "USD" -> drawDollarGlyph(canvas, w, h, Color.WHITE, scale = 0.85f)
            "EUR" -> drawEuroGlyph(canvas, w, h, Color.WHITE)
            "USDT" -> drawTetherMark(canvas, w, h)
            "USDC" -> drawUsdcMark(canvas, w, h)
            "BTC" -> drawBitcoinMark(canvas, w, h, tiltDeg = 14f)
            "BCH" -> drawBitcoinMark(canvas, w, h, tiltDeg = -14f)
            "ETH" -> drawEthereumMark(canvas, w, h)
            "LTC" -> drawLitecoinMark(canvas, w, h)
            "DOGE" -> drawDogeMark(canvas, w, h)
            "XRP" -> drawXrpMark(canvas, w, h)
            "TRX" -> drawTronMark(canvas, w, h)
            "EOS" -> drawEosMark(canvas, w, h)
            "BNB" -> drawBnbMark(canvas, w, h)
            "SOL" -> drawSolanaMark(canvas, w, h)
            "SHIB" -> drawShibMark(canvas, w, h)
            "LINK" -> drawChainlinkMark(canvas, w, h)
            "UNI" -> drawUniswapMark(canvas, w, h)
            "POL" -> drawPolygonMark(canvas, w, h)
            "DAI" -> drawDaiMark(canvas, w, h)
            "APE" -> drawApeMark(canvas, w, h)
            "CRO" -> drawCronosMark(canvas, w, h)
            "SAND" -> drawSandMark(canvas, w, h)
            "BUSD" -> drawBusdMark(canvas, w, h)
            "TRUMP" -> drawTrumpMark(canvas, w, h)
            else -> drawDollarGlyph(canvas, w, h, Color.WHITE, scale = 0.85f)
        }

        canvas.restore()

        // Match exact subtle border colors from CoinBadge.kt
        val borderColor = when (code) {
            "XRP" -> Color.argb(51, 255, 255, 255)
            "EOS" -> Color.argb(56, 255, 255, 255)
            "INR" -> Color.argb(64, 255, 255, 255)
            "TRUMP" -> Color.parseColor("#E5B84B")
            else -> null
        }
        if (borderColor != null) {
            val bw = (w * 0.045f).coerceAtLeast(1f)
            canvas.drawCircle(cx, cy, r - bw * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = bw
                color = borderColor
            })
        }

        return bmp
    }

    private fun fillPaint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }

    private fun strokePaint(
        color: Int,
        width: Float,
        cap: Paint.Cap = Paint.Cap.BUTT,
        join: Paint.Join = Paint.Join.MITER
    ) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = cap
        strokeJoin = join
    }

    private fun whiteAlpha(alpha: Float): Int =
        Color.argb((alpha * 255f).toInt().coerceIn(0, 255), 255, 255, 255)

    // ---- Official Bitcoin / Bitcoin Cash ₿ ----
    private fun drawBitcoinMark(canvas: Canvas, w: Float, h: Float, tiltDeg: Float) {
        canvas.save()
        canvas.rotate(tiltDeg, w * 0.5f, h * 0.5f)
        val stroke = w * 0.085f
        val leftX = w * 0.34f
        val rightX = w * 0.61f
        val topY = h * 0.25f
        val midY = h * 0.49f
        val botY = h * 0.75f
        val stem = strokePaint(Color.WHITE, stroke * 0.9f, Paint.Cap.BUTT)
        canvas.drawLine(w * 0.44f, h * 0.14f, w * 0.44f, h * 0.27f, stem)
        canvas.drawLine(w * 0.56f, h * 0.14f, w * 0.56f, h * 0.27f, stem)
        canvas.drawLine(w * 0.44f, h * 0.73f, w * 0.44f, h * 0.86f, stem)
        canvas.drawLine(w * 0.56f, h * 0.73f, w * 0.56f, h * 0.86f, stem)

        val path = Path().apply {
            moveTo(w * 0.30f, topY)
            lineTo(rightX - w * 0.03f, topY)
            cubicTo(w * 0.74f, topY, w * 0.74f, midY, rightX - w * 0.04f, midY)
            lineTo(leftX + w * 0.02f, midY)
            moveTo(leftX + w * 0.02f, midY)
            lineTo(rightX, midY)
            cubicTo(w * 0.77f, midY, w * 0.77f, botY, rightX - w * 0.01f, botY)
            lineTo(w * 0.30f, botY)
            moveTo(w * 0.37f, topY)
            lineTo(w * 0.37f, botY)
        }
        canvas.drawPath(path, strokePaint(Color.WHITE, stroke, Paint.Cap.SQUARE, Paint.Join.ROUND))
        canvas.restore()
    }

    // ---- Official Ethereum dual-tone diamond ----
    private fun drawEthereumMark(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.5f
        canvas.drawPath(Path().apply {
            moveTo(cx, h * 0.14f); lineTo(w * 0.27f, h * 0.51f); lineTo(cx, h * 0.40f); close()
        }, fillPaint(whiteAlpha(0.85f)))
        canvas.drawPath(Path().apply {
            moveTo(cx, h * 0.14f); lineTo(w * 0.73f, h * 0.51f); lineTo(cx, h * 0.40f); close()
        }, fillPaint(Color.WHITE))
        canvas.drawPath(Path().apply {
            moveTo(cx, h * 0.40f); lineTo(w * 0.27f, h * 0.51f); lineTo(cx, h * 0.64f); close()
        }, fillPaint(whiteAlpha(0.62f)))
        canvas.drawPath(Path().apply {
            moveTo(cx, h * 0.40f); lineTo(w * 0.73f, h * 0.51f); lineTo(cx, h * 0.64f); close()
        }, fillPaint(whiteAlpha(0.88f)))
        canvas.drawPath(Path().apply {
            moveTo(cx, h * 0.69f); lineTo(w * 0.27f, h * 0.56f); lineTo(cx, h * 0.87f); close()
        }, fillPaint(whiteAlpha(0.78f)))
        canvas.drawPath(Path().apply {
            moveTo(cx, h * 0.69f); lineTo(w * 0.73f, h * 0.56f); lineTo(cx, h * 0.87f); close()
        }, fillPaint(Color.WHITE))
    }

    // ---- Official Tether USDT mark (T + orbital ring) ----
    private fun drawTetherMark(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.5f
        val white = fillPaint(Color.WHITE)
        canvas.drawRect(w * 0.25f, h * 0.23f, w * 0.75f, h * 0.345f, white)
        canvas.drawRect(cx - w * 0.068f, h * 0.30f, cx + w * 0.068f, h * 0.79f, white)
        canvas.drawOval(
            RectF(w * 0.17f, h * 0.43f, w * 0.83f, h * 0.59f),
            strokePaint(Color.WHITE, h * 0.065f)
        )
        canvas.drawRect(
            cx - w * 0.09f, h * 0.50f, cx + w * 0.09f, h * 0.555f,
            fillPaint(Color.parseColor("#26A17B"))
        )
        canvas.drawRect(cx - w * 0.068f, h * 0.47f, cx + w * 0.068f, h * 0.63f, white)
    }

    // ---- Official USD Coin (USDC) mark: ( $ ) ----
    private fun drawUsdcMark(canvas: Canvas, w: Float, h: Float) {
        val rect = RectF(w * 0.16f, h * 0.16f, w * 0.84f, h * 0.84f)
        val p = strokePaint(Color.WHITE, w * 0.068f, Paint.Cap.ROUND)
        canvas.drawArc(rect, 112f, 136f, false, p)
        canvas.drawArc(rect, -68f, 136f, false, p)
        drawDollarGlyph(canvas, w, h, Color.WHITE, scale = 0.64f)
    }

    // ---- Clean Dollar $ glyph ----
    private fun drawDollarGlyph(canvas: Canvas, w: Float, h: Float, color: Int, scale: Float = 0.85f) {
        val cx = w * 0.5f
        val cy = h * 0.5f
        val sw = w * 0.088f * scale
        val rx = w * 0.19f * scale
        val ry = h * 0.27f * scale
        canvas.drawLine(cx, cy - ry * 1.32f, cx, cy + ry * 1.32f, strokePaint(color, sw * 0.9f, Paint.Cap.ROUND))
        val sPath = Path().apply {
            moveTo(cx + rx, cy - ry * 0.62f)
            cubicTo(cx + rx, cy - ry * 1.1f, cx - rx * 1.05f, cy - ry * 1.12f, cx - rx, cy - ry * 0.45f)
            cubicTo(cx - rx, cy - ry * 0.02f, cx + rx, cy + ry * 0.02f, cx + rx, cy + ry * 0.48f)
            cubicTo(cx + rx, cy + ry * 1.12f, cx - rx * 1.05f, cy + ry * 1.1f, cx - rx, cy + ry * 0.6f)
        }
        canvas.drawPath(sPath, strokePaint(color, sw, Paint.Cap.ROUND, Paint.Join.ROUND))
    }

    // ---- Official Euro € glyph ----
    private fun drawEuroGlyph(canvas: Canvas, w: Float, h: Float, color: Int) {
        val sw = w * 0.092f
        canvas.drawArc(
            RectF(w * 0.29f, h * 0.23f, w * 0.79f, h * 0.77f),
            45f, 270f, false,
            strokePaint(color, sw, Paint.Cap.ROUND)
        )
        val bar = strokePaint(color, sw * 0.85f, Paint.Cap.ROUND)
        canvas.drawLine(w * 0.20f, h * 0.43f, w * 0.60f, h * 0.43f, bar)
        canvas.drawLine(w * 0.20f, h * 0.57f, w * 0.56f, h * 0.57f, bar)
    }

    // ---- Official Litecoin Ł mark ----
    private fun drawLitecoinMark(canvas: Canvas, w: Float, h: Float) {
        val lPath = Path().apply {
            moveTo(w * 0.48f, h * 0.22f)
            lineTo(w * 0.33f, h * 0.74f)
            lineTo(w * 0.72f, h * 0.74f)
        }
        canvas.drawPath(lPath, strokePaint(Color.WHITE, w * 0.115f, Paint.Cap.BUTT, Paint.Join.MITER))
        canvas.drawLine(w * 0.25f, h * 0.56f, w * 0.60f, h * 0.43f, strokePaint(Color.WHITE, w * 0.08f, Paint.Cap.BUTT))
    }

    // ---- Official Dogecoin Ð mark ----
    private fun drawDogeMark(canvas: Canvas, w: Float, h: Float) {
        val dPath = Path().apply {
            moveTo(w * 0.34f, h * 0.24f)
            lineTo(w * 0.50f, h * 0.24f)
            cubicTo(w * 0.78f, h * 0.24f, w * 0.78f, h * 0.76f, w * 0.50f, h * 0.76f)
            lineTo(w * 0.34f, h * 0.76f)
            close()
        }
        canvas.drawPath(dPath, strokePaint(Color.WHITE, w * 0.105f, Paint.Cap.BUTT, Paint.Join.ROUND))
        canvas.drawLine(w * 0.22f, h * 0.50f, w * 0.56f, h * 0.50f, strokePaint(Color.WHITE, w * 0.085f, Paint.Cap.BUTT))
    }

    // ---- Official XRP curved opposing X mark ----
    private fun drawXrpMark(canvas: Canvas, w: Float, h: Float) {
        val p = strokePaint(Color.WHITE, w * 0.095f, Paint.Cap.ROUND, Paint.Join.ROUND)
        val top = Path().apply {
            moveTo(w * 0.22f, h * 0.25f)
            lineTo(w * 0.42f, h * 0.44f)
            quadTo(w * 0.50f, h * 0.50f, w * 0.58f, h * 0.44f)
            lineTo(w * 0.78f, h * 0.25f)
        }
        val bot = Path().apply {
            moveTo(w * 0.22f, h * 0.75f)
            lineTo(w * 0.42f, h * 0.56f)
            quadTo(w * 0.50f, h * 0.50f, w * 0.58f, h * 0.56f)
            lineTo(w * 0.78f, h * 0.75f)
        }
        canvas.drawPath(top, p)
        canvas.drawPath(bot, p)
    }

    // ---- Official TRON origami triangle mark ----
    private fun drawTronMark(canvas: Canvas, w: Float, h: Float) {
        val sw = w * 0.068f
        val pTopLx = w * 0.22f; val pTopLy = h * 0.23f
        val pTopRx = w * 0.78f; val pTopRy = h * 0.35f
        val pBotx = w * 0.50f; val pBoty = h * 0.82f
        val pMidx = w * 0.56f; val pMidy = h * 0.44f
        val pRightx = w * 0.71f; val pRighty = h * 0.30f

        val outer = Path().apply {
            moveTo(pTopLx, pTopLy); lineTo(pRightx, pRighty); lineTo(pTopRx, pTopRy); lineTo(pBotx, pBoty); close()
        }
        canvas.drawPath(outer, strokePaint(Color.WHITE, sw, Paint.Cap.BUTT, Paint.Join.ROUND))
        val p1 = strokePaint(Color.WHITE, sw * 0.9f)
        val p2 = strokePaint(Color.WHITE, sw * 0.85f)
        canvas.drawLine(pTopLx, pTopLy, pMidx, pMidy, p1)
        canvas.drawLine(pMidx, pMidy, pBotx, pBoty, p1)
        canvas.drawLine(pMidx, pMidy, pRightx, pRighty, p2)
        canvas.drawLine(pMidx, pMidy, pTopRx, pTopRy, p2)
    }

    // ---- Official EOS crystal mark ----
    private fun drawEosMark(canvas: Canvas, w: Float, h: Float) {
        val sw = w * 0.055f
        val topX = w * 0.50f; val topY = h * 0.14f
        val leftMidX = w * 0.27f; val leftMidY = h * 0.62f
        val rightMidX = w * 0.73f; val rightMidY = h * 0.62f
        val botX = w * 0.50f; val botY = h * 0.85f
        val innerLX = w * 0.36f; val innerLY = h * 0.37f
        val innerRX = w * 0.64f; val innerRY = h * 0.37f

        val path = Path().apply {
            moveTo(topX, topY); lineTo(innerLX, innerLY); lineTo(leftMidX, leftMidY)
            lineTo(botX, botY); lineTo(rightMidX, rightMidY); lineTo(innerRX, innerRY); close()
        }
        canvas.drawPath(path, strokePaint(Color.WHITE, sw, Paint.Cap.BUTT, Paint.Join.ROUND))
        val p1 = strokePaint(Color.WHITE, sw * 0.85f)
        val p2 = strokePaint(Color.WHITE, sw * 0.7f)
        canvas.drawLine(innerLX, innerLY, botX, botY, p1)
        canvas.drawLine(innerRX, innerRY, botX, botY, p1)
        canvas.drawLine(innerLX, innerLY, rightMidX, rightMidY, p2)
        canvas.drawLine(innerRX, innerRY, leftMidX, leftMidY, p2)
        canvas.drawLine(leftMidX, leftMidY, rightMidX, rightMidY, p2)
    }

    // ---- Official BNB diamond + 4 chevrons mark ----
    private fun drawBnbMark(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.5f
        val cy = h * 0.5f
        val white = fillPaint(Color.WHITE)
        fun diamond(x: Float, y: Float, rad: Float) {
            canvas.drawPath(Path().apply {
                moveTo(x, y - rad); lineTo(x + rad, y); lineTo(x, y + rad); lineTo(x - rad, y); close()
            }, white)
        }
        val d = w * 0.115f
        diamond(cx, cy, d)
        diamond(w * 0.25f, cy, d * 0.82f)
        diamond(w * 0.75f, cy, d * 0.82f)
        canvas.drawPath(Path().apply {
            moveTo(w * 0.31f, h * 0.38f); lineTo(cx, h * 0.19f); lineTo(w * 0.69f, h * 0.38f)
            lineTo(w * 0.60f, h * 0.44f); lineTo(cx, h * 0.33f); lineTo(w * 0.40f, h * 0.44f); close()
        }, white)
        canvas.drawPath(Path().apply {
            moveTo(w * 0.31f, h * 0.62f); lineTo(cx, h * 0.81f); lineTo(w * 0.69f, h * 0.62f)
            lineTo(w * 0.60f, h * 0.56f); lineTo(cx, h * 0.67f); lineTo(w * 0.40f, h * 0.56f); close()
        }, white)
    }

    // ---- Official Solana 3 slanted gradient bars ----
    private fun drawSolanaMark(canvas: Canvas, w: Float, h: Float) {
        val grad = LinearGradient(
            w * 0.2f, h * 0.8f, w * 0.8f, h * 0.2f,
            intArrayOf(Color.parseColor("#00FFA3"), Color.parseColor("#03E1FF"), Color.parseColor("#DC1FFF")),
            null,
            Shader.TileMode.CLAMP
        )
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = grad; style = Paint.Style.FILL }
        fun bar(y: Float, slantRight: Boolean) {
            val bh = h * 0.12f
            val path = Path().apply {
                if (slantRight) {
                    moveTo(w * 0.28f, y); lineTo(w * 0.80f, y); lineTo(w * 0.72f, y + bh); lineTo(w * 0.20f, y + bh)
                } else {
                    moveTo(w * 0.20f, y); lineTo(w * 0.72f, y); lineTo(w * 0.80f, y + bh); lineTo(w * 0.28f, y + bh)
                }
                close()
            }
            canvas.drawPath(path, p)
        }
        bar(h * 0.24f, slantRight = true)
        bar(h * 0.44f, slantRight = false)
        bar(h * 0.64f, slantRight = true)
    }

    // ---- Shiba Inu stylized geometric fox/shib emblem ----
    private fun drawShibMark(canvas: Canvas, w: Float, h: Float) {
        canvas.drawCircle(w * 0.5f, h * 0.5f, w * 0.36f, fillPaint(Color.parseColor("#FFA409")))
        val head = Path().apply {
            moveTo(w * 0.28f, h * 0.26f); lineTo(w * 0.41f, h * 0.38f); lineTo(w * 0.59f, h * 0.38f)
            lineTo(w * 0.72f, h * 0.26f); lineTo(w * 0.73f, h * 0.56f); lineTo(w * 0.50f, h * 0.76f)
            lineTo(w * 0.27f, h * 0.56f); close()
        }
        canvas.drawPath(head, fillPaint(Color.parseColor("#FFE5B4")))
        val dark = fillPaint(Color.parseColor("#1F1612"))
        canvas.drawCircle(w * 0.41f, h * 0.50f, w * 0.045f, dark)
        canvas.drawCircle(w * 0.59f, h * 0.50f, w * 0.045f, dark)
        canvas.drawCircle(w * 0.50f, h * 0.63f, w * 0.055f, dark)
    }

    // ---- Official Chainlink hollow hexagon ----
    private fun drawChainlinkMark(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.5f; val cy = h * 0.5f; val rad = w * 0.30f
        val hex = Path().apply {
            for (i in 0..5) {
                val angle = Math.toRadians((60 * i - 90).toDouble())
                val x = cx + (rad * cos(angle)).toFloat()
                val y = cy + (rad * sin(angle)).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        canvas.drawPath(hex, strokePaint(Color.WHITE, w * 0.125f, Paint.Cap.BUTT, Paint.Join.MITER))
    }

    // ---- Official Uniswap pink emblem ----
    private fun drawUniswapMark(canvas: Canvas, w: Float, h: Float) {
        val uPath = Path().apply {
            moveTo(w * 0.31f, h * 0.30f)
            lineTo(w * 0.31f, h * 0.54f)
            cubicTo(w * 0.31f, h * 0.78f, w * 0.69f, h * 0.78f, w * 0.69f, h * 0.54f)
            lineTo(w * 0.69f, h * 0.30f)
        }
        canvas.drawPath(uPath, strokePaint(Color.WHITE, w * 0.105f, Paint.Cap.ROUND))
        canvas.drawLine(w * 0.66f, h * 0.25f, w * 0.79f, h * 0.16f, strokePaint(Color.WHITE, w * 0.07f, Paint.Cap.ROUND))
    }

    // ---- Official Polygon interlocking dual hexagons ----
    private fun drawPolygonMark(canvas: Canvas, w: Float, h: Float) {
        val p = strokePaint(Color.WHITE, w * 0.095f, Paint.Cap.BUTT, Paint.Join.ROUND)
        val leftHex = Path().apply {
            moveTo(w * 0.20f, h * 0.42f); lineTo(w * 0.34f, h * 0.33f); lineTo(w * 0.49f, h * 0.42f)
            lineTo(w * 0.49f, h * 0.60f); lineTo(w * 0.34f, h * 0.69f); lineTo(w * 0.20f, h * 0.60f); close()
        }
        val rightHex = Path().apply {
            moveTo(w * 0.51f, h * 0.40f); lineTo(w * 0.66f, h * 0.31f); lineTo(w * 0.80f, h * 0.40f)
            lineTo(w * 0.80f, h * 0.58f); lineTo(w * 0.66f, h * 0.67f); lineTo(w * 0.51f, h * 0.58f); close()
        }
        canvas.drawPath(leftHex, p)
        canvas.drawPath(rightHex, p)
    }

    // ---- Official Dai D with double horizontal bars ----
    private fun drawDaiMark(canvas: Canvas, w: Float, h: Float) {
        val dPath = Path().apply {
            moveTo(w * 0.33f, h * 0.25f)
            lineTo(w * 0.50f, h * 0.25f)
            cubicTo(w * 0.77f, h * 0.25f, w * 0.77f, h * 0.75f, w * 0.50f, h * 0.75f)
            lineTo(w * 0.33f, h * 0.75f)
            close()
        }
        canvas.drawPath(dPath, strokePaint(Color.WHITE, w * 0.095f, Paint.Cap.BUTT, Paint.Join.ROUND))
        val bar = strokePaint(Color.WHITE, w * 0.068f, Paint.Cap.BUTT)
        canvas.drawLine(w * 0.21f, h * 0.42f, w * 0.79f, h * 0.42f, bar)
        canvas.drawLine(w * 0.21f, h * 0.58f, w * 0.79f, h * 0.58f, bar)
    }

    // ---- ApeCoin stylized crest ----
    private fun drawApeMark(canvas: Canvas, w: Float, h: Float) {
        canvas.drawCircle(w * 0.5f, h * 0.5f, w * 0.35f, strokePaint(Color.WHITE, w * 0.075f))
        val aPath = Path().apply {
            moveTo(w * 0.33f, h * 0.69f); lineTo(w * 0.50f, h * 0.30f); lineTo(w * 0.67f, h * 0.69f)
        }
        canvas.drawPath(aPath, strokePaint(Color.WHITE, w * 0.095f, Paint.Cap.ROUND, Paint.Join.ROUND))
        canvas.drawLine(w * 0.40f, h * 0.56f, w * 0.60f, h * 0.56f, strokePaint(Color.WHITE, w * 0.08f, Paint.Cap.ROUND))
    }

    // ---- Official Cronos (CRO) hexagon shield + inner C ----
    private fun drawCronosMark(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.5f; val cy = h * 0.5f; val rad = w * 0.34f
        val hex = Path().apply {
            for (i in 0..5) {
                val angle = Math.toRadians((60 * i - 90).toDouble())
                val x = cx + (rad * cos(angle)).toFloat()
                val y = cy + (rad * sin(angle)).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        canvas.drawPath(hex, strokePaint(Color.WHITE, w * 0.09f, Paint.Cap.BUTT, Paint.Join.MITER))
        canvas.drawArc(
            RectF(w * 0.34f, h * 0.34f, w * 0.66f, h * 0.66f),
            45f, 270f, false,
            strokePaint(Color.WHITE, w * 0.085f, Paint.Cap.BUTT)
        )
    }

    // ---- Official Sandbox blocky voxel S ----
    private fun drawSandMark(canvas: Canvas, w: Float, h: Float) {
        val sPath = Path().apply {
            moveTo(w * 0.72f, h * 0.28f); lineTo(w * 0.30f, h * 0.28f)
            lineTo(w * 0.30f, h * 0.50f); lineTo(w * 0.70f, h * 0.50f)
            lineTo(w * 0.70f, h * 0.72f); lineTo(w * 0.28f, h * 0.72f)
        }
        canvas.drawPath(sPath, strokePaint(Color.WHITE, w * 0.14f, Paint.Cap.SQUARE, Paint.Join.MITER))
    }

    // ---- Official BUSD angled diamond frame ----
    private fun drawBusdMark(canvas: Canvas, w: Float, h: Float) {
        val sw = w * 0.11f; val cx = w * 0.5f; val cy = h * 0.5f
        val p = strokePaint(Color.WHITE, sw, Paint.Cap.SQUARE)
        canvas.drawLine(cx, h * 0.20f, w * 0.72f, h * 0.42f, p)
        canvas.drawLine(w * 0.24f, h * 0.48f, w * 0.56f, h * 0.16f, p)
        canvas.drawLine(w * 0.26f, h * 0.62f, w * 0.72f, h * 0.16f, p)
        canvas.drawLine(w * 0.42f, h * 0.78f, w * 0.76f, h * 0.44f, p)
        canvas.drawCircle(cx, cy, w * 0.04f, fillPaint(Color.parseColor("#F0B90B")))
    }

    // ---- Official Trump navy/gold T emblem ----
    private fun drawTrumpMark(canvas: Canvas, w: Float, h: Float) {
        val gold = fillPaint(Color.parseColor("#F2C94C"))
        canvas.drawRect(w * 0.26f, h * 0.26f, w * 0.74f, h * 0.39f, gold)
        canvas.drawRect(w * 0.43f, h * 0.34f, w * 0.57f, h * 0.76f, gold)
    }

    // ---- Official India tricolor flag ----
    private fun drawIndiaFlagBands(canvas: Canvas, w: Float, h: Float) {
        val bandH = h / 3f
        canvas.drawRect(0f, 0f, w, bandH, fillPaint(Color.parseColor("#FF9933")))
        canvas.drawRect(0f, bandH, w, bandH * 2f, fillPaint(Color.WHITE))
        canvas.drawRect(0f, bandH * 2f, w, h, fillPaint(Color.parseColor("#138808")))
        val cx = w / 2f; val cy = h / 2f; val rad = bandH * 0.39f
        val navy = Color.parseColor("#000080")
        canvas.drawCircle(cx, cy, rad, strokePaint(navy, rad * 0.22f))
        canvas.drawCircle(cx, cy, rad * 0.20f, fillPaint(navy))
        val spoke = strokePaint(navy, rad * 0.08f)
        for (i in 0 until 12) {
            val a = Math.toRadians((i * 30).toDouble())
            canvas.drawLine(cx, cy, cx + (rad * cos(a)).toFloat(), cy + (rad * sin(a)).toFloat(), spoke)
        }
    }
}
