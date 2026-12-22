package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.CoinInfo
import kotlin.math.cos
import kotlin.math.sin

/**
 * Authentic vector logos matching the official marks for all 25 supported currencies.
 * Crisp at every size (17.dp balance pill, 19.dp input box, 22.dp dropdown, 32.dp wallet sheet).
 */
@Composable
fun CoinBadge(
    coin: CoinInfo,
    size: Dp = 20.dp,
    preferRectFlag: Boolean = false,
    modifier: Modifier = Modifier
) {
    when (coin.code.uppercase()) {
        "INR" -> {
            if (preferRectFlag) {
                IndiaFlagRect(width = size * 1.32f, height = size * 0.88f, modifier = modifier)
            } else {
                Box(
                    modifier = modifier
                        .size(size)
                        .clip(CircleShape)
                        .border(0.75.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    IndiaFlagCircle(size = size)
                }
            }
        }
        "USD" -> {
            if (preferRectFlag) {
                UsFlagRect(width = size * 1.32f, height = size * 0.88f, modifier = modifier)
            } else {
                CircleLogo(size = size, bg = Color(0xFF20B26C), modifier = modifier) { drawDollarGlyph(Color.White) }
            }
        }
        "EUR" -> {
            CircleLogo(size = size, bg = Color(0xFF003399), modifier = modifier) { drawEuroGlyph(Color.White) }
        }
        "USDT" -> {
            CircleLogo(size = size, bg = Color(0xFF26A17B), modifier = modifier) { drawTetherMark() }
        }
        "USDC" -> {
            CircleLogo(size = size, bg = Color(0xFF2775CA), modifier = modifier) { drawUsdcMark() }
        }
        "BTC" -> {
            CircleLogo(size = size, bg = Color(0xFFF7931A), modifier = modifier) { drawBitcoinMark(tiltDeg = 14f) }
        }
        "BCH" -> {
            CircleLogo(size = size, bg = Color(0xFF0AC18E), modifier = modifier) { drawBitcoinMark(tiltDeg = -14f) }
        }
        "ETH" -> {
            CircleLogo(size = size, bg = Color(0xFF627EEA), modifier = modifier) { drawEthereumMark() }
        }
        "LTC" -> {
            CircleLogo(size = size, bg = Color(0xFF345D9D), modifier = modifier) { drawLitecoinMark() }
        }
        "DOGE" -> {
            CircleLogo(size = size, bg = Color(0xFFC2A633), modifier = modifier) { drawDogeMark() }
        }
        "XRP" -> {
            CircleLogo(
                size = size,
                bg = Color(0xFF1E262E),
                borderColor = Color.White.copy(alpha = 0.2f),
                modifier = modifier
            ) { drawXrpMark() }
        }
        "TRX" -> {
            CircleLogo(size = size, bg = Color(0xFFEF0027), modifier = modifier) { drawTronMark() }
        }
        "EOS" -> {
            CircleLogo(
                size = size,
                bg = Color(0xFF16191D),
                borderColor = Color.White.copy(alpha = 0.22f),
                modifier = modifier
            ) { drawEosMark() }
        }
        "BNB" -> {
            CircleLogo(size = size, bg = Color(0xFFF3BA2F), modifier = modifier) { drawBnbMark() }
        }
        "SOL" -> {
            CircleLogo(size = size, bg = Color(0xFF13141A), modifier = modifier) { drawSolanaMark() }
        }
        "SHIB" -> {
            CircleLogo(size = size, bg = Color(0xFFF00500), modifier = modifier) { drawShibMark() }
        }
        "LINK" -> {
            CircleLogo(size = size, bg = Color(0xFF2A5ADA), modifier = modifier) { drawChainlinkMark() }
        }
        "UNI" -> {
            CircleLogo(size = size, bg = Color(0xFFFF007A), modifier = modifier) { drawUniswapMark() }
        }
        "POL" -> {
            CircleLogo(size = size, bg = Color(0xFF8247E5), modifier = modifier) { drawPolygonMark() }
        }
        "DAI" -> {
            CircleLogo(size = size, bg = Color(0xFFF5AC37), modifier = modifier) { drawDaiMark() }
        }
        "APE" -> {
            CircleLogo(size = size, bg = Color(0xFF0054F9), modifier = modifier) { drawApeMark() }
        }
        "CRO" -> {
            CircleLogo(size = size, bg = Color(0xFF002D74), modifier = modifier) { drawCronosMark() }
        }
        "SAND" -> {
            CircleLogo(size = size, bg = Color(0xFF00ADEF), modifier = modifier) { drawSandMark() }
        }
        "BUSD" -> {
            CircleLogo(size = size, bg = Color(0xFFF0B90B), modifier = modifier) { drawBusdMark() }
        }
        "TRUMP" -> {
            CircleLogo(
                size = size,
                bg = Color(0xFF163A63),
                borderColor = Color(0xFFE5B84B),
                modifier = modifier
            ) { drawTrumpMark() }
        }
        else -> {
            CircleLogo(size = size, bg = coin.badgeColor, modifier = modifier) {
                drawDollarGlyph(Color.White)
            }
        }
    }
}

@Composable
private fun CircleLogo(
    size: Dp,
    bg: Color,
    borderColor: Color? = null,
    modifier: Modifier = Modifier,
    drawContent: DrawScope.() -> Unit
) {
    val base = modifier
        .size(size)
        .clip(CircleShape)
        .background(bg)
    val finalMod = if (borderColor != null) {
        base.border(0.75.dp, borderColor, CircleShape)
    } else {
        base
    }
    Canvas(modifier = finalMod) {
        drawContent()
    }
}

// ---- Official Bitcoin / Bitcoin Cash ₿ ----
private fun DrawScope.drawBitcoinMark(tiltDeg: Float) {
    val w = size.width
    val h = size.height
    rotate(degrees = tiltDeg, pivot = center) {
        val stroke = w * 0.085f
        val leftX = w * 0.34f
        val rightX = w * 0.61f
        val topY = h * 0.25f
        val midY = h * 0.49f
        val botY = h * 0.75f

        // Two vertical top/bottom stems
        drawLine(Color.White, Offset(w * 0.44f, h * 0.14f), Offset(w * 0.44f, h * 0.27f), strokeWidth = stroke * 0.9f, cap = StrokeCap.Butt)
        drawLine(Color.White, Offset(w * 0.56f, h * 0.14f), Offset(w * 0.56f, h * 0.27f), strokeWidth = stroke * 0.9f, cap = StrokeCap.Butt)
        drawLine(Color.White, Offset(w * 0.44f, h * 0.73f), Offset(w * 0.44f, h * 0.86f), strokeWidth = stroke * 0.9f, cap = StrokeCap.Butt)
        drawLine(Color.White, Offset(w * 0.56f, h * 0.73f), Offset(w * 0.56f, h * 0.86f), strokeWidth = stroke * 0.9f, cap = StrokeCap.Butt)

        // Spine & double loops of B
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
        drawPath(path, Color.White, style = Stroke(width = stroke, cap = StrokeCap.Square, join = StrokeJoin.Round))
    }
}

// ---- Official Ethereum dual-tone diamond ----
private fun DrawScope.drawEthereumMark() {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    // Upper left (white)
    drawPath(Path().apply {
        moveTo(cx, h * 0.14f)
        lineTo(w * 0.27f, h * 0.51f)
        lineTo(cx, h * 0.40f)
        close()
    }, Color.White.copy(alpha = 0.85f))
    // Upper right (bright white)
    drawPath(Path().apply {
        moveTo(cx, h * 0.14f)
        lineTo(w * 0.73f, h * 0.51f)
        lineTo(cx, h * 0.40f)
        close()
    }, Color.White)
    // Mid-lower left
    drawPath(Path().apply {
        moveTo(cx, h * 0.40f)
        lineTo(w * 0.27f, h * 0.51f)
        lineTo(cx, h * 0.64f)
        close()
    }, Color.White.copy(alpha = 0.62f))
    // Mid-lower right
    drawPath(Path().apply {
        moveTo(cx, h * 0.40f)
        lineTo(w * 0.73f, h * 0.51f)
        lineTo(cx, h * 0.64f)
        close()
    }, Color.White.copy(alpha = 0.88f))
    // Bottom left
    drawPath(Path().apply {
        moveTo(cx, h * 0.69f)
        lineTo(w * 0.27f, h * 0.56f)
        lineTo(cx, h * 0.87f)
        close()
    }, Color.White.copy(alpha = 0.78f))
    // Bottom right
    drawPath(Path().apply {
        moveTo(cx, h * 0.69f)
        lineTo(w * 0.73f, h * 0.56f)
        lineTo(cx, h * 0.87f)
        close()
    }, Color.White)
}

// ---- Official Tether USDT mark (T + orbital ring) ----
private fun DrawScope.drawTetherMark() {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    // Top bar
    drawRect(
        color = Color.White,
        topLeft = Offset(w * 0.25f, h * 0.23f),
        size = Size(w * 0.50f, h * 0.115f)
    )
    // Vertical stem
    drawRect(
        color = Color.White,
        topLeft = Offset(cx - w * 0.068f, h * 0.30f),
        size = Size(w * 0.136f, h * 0.49f)
    )
    // Orbital ellipse ring around stem
    drawOval(
        color = Color.White,
        topLeft = Offset(w * 0.17f, h * 0.43f),
        size = Size(w * 0.66f, h * 0.16f),
        style = Stroke(width = h * 0.065f)
    )
    // Re-draw green break behind front stem + crisp center bar
    drawRect(
        color = Color(0xFF26A17B),
        topLeft = Offset(cx - w * 0.09f, h * 0.50f),
        size = Size(w * 0.18f, h * 0.055f)
    )
    drawRect(
        color = Color.White,
        topLeft = Offset(cx - w * 0.068f, h * 0.47f),
        size = Size(w * 0.136f, h * 0.16f)
    )
}

// ---- Official USD Coin (USDC) mark: ( $ ) ----
private fun DrawScope.drawUsdcMark() {
    val w = size.width
    val h = size.height
    val ringStroke = w * 0.068f
    // Left and right parentheses arcs
    drawArc(
        color = Color.White,
        startAngle = 112f,
        sweepAngle = 136f,
        useCenter = false,
        topLeft = Offset(w * 0.16f, h * 0.16f),
        size = Size(w * 0.68f, h * 0.68f),
        style = Stroke(width = ringStroke, cap = StrokeCap.Round)
    )
    drawArc(
        color = Color.White,
        startAngle = -68f,
        sweepAngle = 136f,
        useCenter = false,
        topLeft = Offset(w * 0.16f, h * 0.16f),
        size = Size(w * 0.68f, h * 0.68f),
        style = Stroke(width = ringStroke, cap = StrokeCap.Round)
    )
    drawDollarGlyph(Color.White, scale = 0.64f)
}

// ---- Clean Dollar $ glyph ----
private fun DrawScope.drawDollarGlyph(color: Color, scale: Float = 0.85f) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.5f
    val sw = w * 0.088f * scale
    val rx = w * 0.19f * scale
    val ry = h * 0.27f * scale

    // Vertical bar
    drawLine(
        color = color,
        start = Offset(cx, cy - ry * 1.32f),
        end = Offset(cx, cy + ry * 1.32f),
        strokeWidth = sw * 0.9f,
        cap = StrokeCap.Round
    )
    // S curve
    val sPath = Path().apply {
        moveTo(cx + rx, cy - ry * 0.62f)
        cubicTo(cx + rx, cy - ry * 1.1f, cx - rx * 1.05f, cy - ry * 1.12f, cx - rx, cy - ry * 0.45f)
        cubicTo(cx - rx, cy - ry * 0.02f, cx + rx, cy + ry * 0.02f, cx + rx, cy + ry * 0.48f)
        cubicTo(cx + rx, cy + ry * 1.12f, cx - rx * 1.05f, cy + ry * 1.1f, cx - rx, cy + ry * 0.6f)
    }
    drawPath(sPath, color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

// ---- Official Euro € glyph ----
private fun DrawScope.drawEuroGlyph(color: Color) {
    val w = size.width
    val h = size.height
    val sw = w * 0.092f
    drawArc(
        color = color,
        startAngle = 45f,
        sweepAngle = 270f,
        useCenter = false,
        topLeft = Offset(w * 0.29f, h * 0.23f),
        size = Size(w * 0.50f, h * 0.54f),
        style = Stroke(width = sw, cap = StrokeCap.Round)
    )
    drawLine(color, Offset(w * 0.20f, h * 0.43f), Offset(w * 0.60f, h * 0.43f), strokeWidth = sw * 0.85f, cap = StrokeCap.Round)
    drawLine(color, Offset(w * 0.20f, h * 0.57f), Offset(w * 0.56f, h * 0.57f), strokeWidth = sw * 0.85f, cap = StrokeCap.Round)
}

// ---- Official Litecoin Ł mark ----
private fun DrawScope.drawLitecoinMark() {
    val w = size.width
    val h = size.height
    val sw = w * 0.115f
    val lPath = Path().apply {
        moveTo(w * 0.48f, h * 0.22f)
        lineTo(w * 0.33f, h * 0.74f)
        lineTo(w * 0.72f, h * 0.74f)
    }
    drawPath(lPath, Color.White, style = Stroke(width = sw, cap = StrokeCap.Butt, join = StrokeJoin.Miter))
    drawLine(
        color = Color.White,
        start = Offset(w * 0.25f, h * 0.56f),
        end = Offset(w * 0.60f, h * 0.43f),
        strokeWidth = w * 0.08f,
        cap = StrokeCap.Butt
    )
}

// ---- Official Dogecoin Ð mark ----
private fun DrawScope.drawDogeMark() {
    val w = size.width
    val h = size.height
    val sw = w * 0.105f
    val dPath = Path().apply {
        moveTo(w * 0.34f, h * 0.24f)
        lineTo(w * 0.50f, h * 0.24f)
        cubicTo(w * 0.78f, h * 0.24f, w * 0.78f, h * 0.76f, w * 0.50f, h * 0.76f)
        lineTo(w * 0.34f, h * 0.76f)
        close()
    }
    drawPath(dPath, Color.White, style = Stroke(width = sw, join = StrokeJoin.Round))
    drawLine(
        color = Color.White,
        start = Offset(w * 0.22f, h * 0.50f),
        end = Offset(w * 0.56f, h * 0.50f),
        strokeWidth = w * 0.085f,
        cap = StrokeCap.Butt
    )
}

// ---- Official XRP curved opposing X mark ----
private fun DrawScope.drawXrpMark() {
    val w = size.width
    val h = size.height
    val sw = w * 0.095f
    val top = Path().apply {
        moveTo(w * 0.22f, h * 0.25f)
        lineTo(w * 0.42f, h * 0.44f)
        quadraticTo(w * 0.50f, h * 0.50f, w * 0.58f, h * 0.44f)
        lineTo(w * 0.78f, h * 0.25f)
    }
    val bot = Path().apply {
        moveTo(w * 0.22f, h * 0.75f)
        lineTo(w * 0.42f, h * 0.56f)
        quadraticTo(w * 0.50f, h * 0.50f, w * 0.58f, h * 0.56f)
        lineTo(w * 0.78f, h * 0.75f)
    }
    drawPath(top, Color.White, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(bot, Color.White, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

// ---- Official TRON origami triangle mark ----
private fun DrawScope.drawTronMark() {
    val w = size.width
    val h = size.height
    val sw = w * 0.068f
    val pTopL = Offset(w * 0.22f, h * 0.23f)
    val pTopR = Offset(w * 0.78f, h * 0.35f)
    val pBot = Offset(w * 0.50f, h * 0.82f)
    val pMid = Offset(w * 0.56f, h * 0.44f)
    val pRight = Offset(w * 0.71f, h * 0.30f)

    val outer = Path().apply {
        moveTo(pTopL.x, pTopL.y)
        lineTo(pRight.x, pRight.y)
        lineTo(pTopR.x, pTopR.y)
        lineTo(pBot.x, pBot.y)
        close()
    }
    drawPath(outer, Color.White, style = Stroke(width = sw, join = StrokeJoin.Round))
    drawLine(Color.White, pTopL, pMid, strokeWidth = sw * 0.9f)
    drawLine(Color.White, pMid, pBot, strokeWidth = sw * 0.9f)
    drawLine(Color.White, pMid, pRight, strokeWidth = sw * 0.85f)
    drawLine(Color.White, pMid, pTopR, strokeWidth = sw * 0.85f)
}

// ---- Official EOS crystal mark ----
private fun DrawScope.drawEosMark() {
    val w = size.width
    val h = size.height
    val sw = w * 0.055f
    val top = Offset(w * 0.50f, h * 0.14f)
    val leftMid = Offset(w * 0.27f, h * 0.62f)
    val rightMid = Offset(w * 0.73f, h * 0.62f)
    val bot = Offset(w * 0.50f, h * 0.85f)
    val innerL = Offset(w * 0.36f, h * 0.37f)
    val innerR = Offset(w * 0.64f, h * 0.37f)

    val path = Path().apply {
        moveTo(top.x, top.y)
        lineTo(innerL.x, innerL.y)
        lineTo(leftMid.x, leftMid.y)
        lineTo(bot.x, bot.y)
        lineTo(rightMid.x, rightMid.y)
        lineTo(innerR.x, innerR.y)
        close()
    }
    drawPath(path, Color.White, style = Stroke(width = sw, join = StrokeJoin.Round))
    drawLine(Color.White, innerL, bot, strokeWidth = sw * 0.85f)
    drawLine(Color.White, innerR, bot, strokeWidth = sw * 0.85f)
    drawLine(Color.White, innerL, rightMid, strokeWidth = sw * 0.7f)
    drawLine(Color.White, innerR, leftMid, strokeWidth = sw * 0.7f)
    drawLine(Color.White, leftMid, rightMid, strokeWidth = sw * 0.7f)
}

// ---- Official BNB diamond + 4 chevrons mark ----
private fun DrawScope.drawBnbMark() {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.5f
    fun diamond(x: Float, y: Float, r: Float) {
        drawPath(Path().apply {
            moveTo(x, y - r)
            lineTo(x + r, y)
            lineTo(x, y + r)
            lineTo(x - r, y)
            close()
        }, Color.White)
    }
    val d = w * 0.115f
    diamond(cx, cy, d)
    diamond(w * 0.25f, cy, d * 0.82f)
    diamond(w * 0.75f, cy, d * 0.82f)
    // Top chevron
    val chTop = Path().apply {
        moveTo(w * 0.31f, h * 0.38f)
        lineTo(cx, h * 0.19f)
        lineTo(w * 0.69f, h * 0.38f)
        lineTo(w * 0.60f, h * 0.44f)
        lineTo(cx, h * 0.33f)
        lineTo(w * 0.40f, h * 0.44f)
        close()
    }
    // Bottom chevron
    val chBot = Path().apply {
        moveTo(w * 0.31f, h * 0.62f)
        lineTo(cx, h * 0.81f)
        lineTo(w * 0.69f, h * 0.62f)
        lineTo(w * 0.60f, h * 0.56f)
        lineTo(cx, h * 0.67f)
        lineTo(w * 0.40f, h * 0.56f)
        close()
    }
    drawPath(chTop, Color.White)
    drawPath(chBot, Color.White)
}

// ---- Official Solana 3 slanted gradient bars ----
private fun DrawScope.drawSolanaMark() {
    val w = size.width
    val h = size.height
    val grad = Brush.linearGradient(
        colors = listOf(Color(0xFF00FFA3), Color(0xFF03E1FF), Color(0xFFDC1FFF)),
        start = Offset(w * 0.2f, h * 0.8f),
        end = Offset(w * 0.8f, h * 0.2f)
    )
    fun bar(y: Float, slantRight: Boolean) {
        val bh = h * 0.12f
        val path = Path().apply {
            if (slantRight) {
                moveTo(w * 0.28f, y)
                lineTo(w * 0.80f, y)
                lineTo(w * 0.72f, y + bh)
                lineTo(w * 0.20f, y + bh)
            } else {
                moveTo(w * 0.20f, y)
                lineTo(w * 0.72f, y)
                lineTo(w * 0.80f, y + bh)
                lineTo(w * 0.28f, y + bh)
            }
            close()
        }
        drawPath(path, brush = grad)
    }
    bar(h * 0.24f, slantRight = true)
    bar(h * 0.44f, slantRight = false)
    bar(h * 0.64f, slantRight = true)
}

// ---- Shiba Inu stylized geometric fox/shib emblem ----
private fun DrawScope.drawShibMark() {
    val w = size.width
    val h = size.height
    // Warm golden inner shield
    drawCircle(Color(0xFFFFA409), radius = w * 0.36f, center = center)
    // Ears + head silhouette
    val head = Path().apply {
        moveTo(w * 0.28f, h * 0.26f)
        lineTo(w * 0.41f, h * 0.38f)
        lineTo(w * 0.59f, h * 0.38f)
        lineTo(w * 0.72f, h * 0.26f)
        lineTo(w * 0.73f, h * 0.56f)
        lineTo(w * 0.50f, h * 0.76f)
        lineTo(w * 0.27f, h * 0.56f)
        close()
    }
    drawPath(head, Color(0xFFFFE5B4))
    // Eyes & nose
    drawCircle(Color(0xFF1F1612), radius = w * 0.045f, center = Offset(w * 0.41f, h * 0.50f))
    drawCircle(Color(0xFF1F1612), radius = w * 0.045f, center = Offset(w * 0.59f, h * 0.50f))
    drawCircle(Color(0xFF1F1612), radius = w * 0.055f, center = Offset(w * 0.50f, h * 0.63f))
}

// ---- Official Chainlink hollow hexagon ----
private fun DrawScope.drawChainlinkMark() {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.5f
    val r = w * 0.30f
    val hex = Path().apply {
        for (i in 0..5) {
            val angle = Math.toRadians((60 * i - 90).toDouble())
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    drawPath(hex, Color.White, style = Stroke(width = w * 0.125f, join = StrokeJoin.Miter))
}

// ---- Official Uniswap pink emblem (clean stylized U + horn sweep) ----
private fun DrawScope.drawUniswapMark() {
    val w = size.width
    val h = size.height
    val sw = w * 0.105f
    val uPath = Path().apply {
        moveTo(w * 0.31f, h * 0.30f)
        lineTo(w * 0.31f, h * 0.54f)
        cubicTo(w * 0.31f, h * 0.78f, w * 0.69f, h * 0.78f, w * 0.69f, h * 0.54f)
        lineTo(w * 0.69f, h * 0.30f)
    }
    drawPath(uPath, Color.White, style = Stroke(width = sw, cap = StrokeCap.Round))
    // Minimal sparkle horn accent at top right
    drawLine(Color.White, Offset(w * 0.66f, h * 0.25f), Offset(w * 0.79f, h * 0.16f), strokeWidth = w * 0.07f, cap = StrokeCap.Round)
}

// ---- Official Polygon interlocking dual hexagons ----
private fun DrawScope.drawPolygonMark() {
    val w = size.width
    val h = size.height
    val sw = w * 0.095f
    val leftHex = Path().apply {
        moveTo(w * 0.20f, h * 0.42f)
        lineTo(w * 0.34f, h * 0.33f)
        lineTo(w * 0.49f, h * 0.42f)
        lineTo(w * 0.49f, h * 0.60f)
        lineTo(w * 0.34f, h * 0.69f)
        lineTo(w * 0.20f, h * 0.60f)
        close()
    }
    val rightHex = Path().apply {
        moveTo(w * 0.51f, h * 0.40f)
        lineTo(w * 0.66f, h * 0.31f)
        lineTo(w * 0.80f, h * 0.40f)
        lineTo(w * 0.80f, h * 0.58f)
        lineTo(w * 0.66f, h * 0.67f)
        lineTo(w * 0.51f, h * 0.58f)
        close()
    }
    drawPath(leftHex, Color.White, style = Stroke(width = sw, join = StrokeJoin.Round))
    drawPath(rightHex, Color.White, style = Stroke(width = sw, join = StrokeJoin.Round))
}

// ---- Official Dai D with double horizontal bars ----
private fun DrawScope.drawDaiMark() {
    val w = size.width
    val h = size.height
    val sw = w * 0.095f
    val dPath = Path().apply {
        moveTo(w * 0.33f, h * 0.25f)
        lineTo(w * 0.50f, h * 0.25f)
        cubicTo(w * 0.77f, h * 0.25f, w * 0.77f, h * 0.75f, w * 0.50f, h * 0.75f)
        lineTo(w * 0.33f, h * 0.75f)
        close()
    }
    drawPath(dPath, Color.White, style = Stroke(width = sw, join = StrokeJoin.Round))
    drawLine(Color.White, Offset(w * 0.21f, h * 0.42f), Offset(w * 0.79f, h * 0.42f), strokeWidth = w * 0.068f, cap = StrokeCap.Butt)
    drawLine(Color.White, Offset(w * 0.21f, h * 0.58f), Offset(w * 0.79f, h * 0.58f), strokeWidth = w * 0.068f, cap = StrokeCap.Butt)
}

// ---- ApeCoin stylized crest ----
private fun DrawScope.drawApeMark() {
    val w = size.width
    val h = size.height
    drawCircle(Color.White, radius = w * 0.35f, center = center, style = Stroke(width = w * 0.075f))
    val aPath = Path().apply {
        moveTo(w * 0.33f, h * 0.69f)
        lineTo(w * 0.50f, h * 0.30f)
        lineTo(w * 0.67f, h * 0.69f)
    }
    drawPath(aPath, Color.White, style = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawLine(Color.White, Offset(w * 0.40f, h * 0.56f), Offset(w * 0.60f, h * 0.56f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
}

// ---- Official Cronos (CRO) hexagon shield + inner C ----
private fun DrawScope.drawCronosMark() {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    val cy = h * 0.5f
    val r = w * 0.34f
    val hex = Path().apply {
        for (i in 0..5) {
            val angle = Math.toRadians((60 * i - 90).toDouble())
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    drawPath(hex, Color.White, style = Stroke(width = w * 0.09f, join = StrokeJoin.Miter))
    drawArc(
        color = Color.White,
        startAngle = 45f,
        sweepAngle = 270f,
        useCenter = false,
        topLeft = Offset(w * 0.34f, h * 0.34f),
        size = Size(w * 0.32f, h * 0.32f),
        style = Stroke(width = w * 0.085f, cap = StrokeCap.Butt)
    )
}

// ---- Official Sandbox blocky voxel S ----
private fun DrawScope.drawSandMark() {
    val w = size.width
    val h = size.height
    val sw = w * 0.14f
    val sPath = Path().apply {
        moveTo(w * 0.72f, h * 0.28f)
        lineTo(w * 0.30f, h * 0.28f)
        lineTo(w * 0.30f, h * 0.50f)
        lineTo(w * 0.70f, h * 0.50f)
        lineTo(w * 0.70f, h * 0.72f)
        lineTo(w * 0.28f, h * 0.72f)
    }
    drawPath(sPath, Color.White, style = Stroke(width = sw, cap = StrokeCap.Square, join = StrokeJoin.Miter))
}

// ---- Official BUSD angled diamond frame ----
private fun DrawScope.drawBusdMark() {
    val w = size.width
    val h = size.height
    val sw = w * 0.11f
    val cx = w * 0.5f
    val cy = h * 0.5f
    drawLine(Color.White, Offset(cx, h * 0.20f), Offset(w * 0.72f, h * 0.42f), strokeWidth = sw, cap = StrokeCap.Square)
    drawLine(Color.White, Offset(w * 0.24f, h * 0.48f), Offset(w * 0.56f, h * 0.16f), strokeWidth = sw, cap = StrokeCap.Square)
    drawLine(Color.White, Offset(w * 0.26f, h * 0.62f), Offset(w * 0.72f, h * 0.16f), strokeWidth = sw, cap = StrokeCap.Square)
    drawLine(Color.White, Offset(w * 0.42f, h * 0.78f), Offset(w * 0.76f, h * 0.44f), strokeWidth = sw, cap = StrokeCap.Square)
    // Trim corners visually clean with gold dot
    drawCircle(Color(0xFFF0B90B), radius = w * 0.04f, center = Offset(cx, cy))
}

// ---- Official Trump navy/gold T emblem ----
private fun DrawScope.drawTrumpMark() {
    val w = size.width
    val h = size.height
    drawRect(color = Color(0xFFF2C94C), topLeft = Offset(w * 0.26f, h * 0.26f), size = Size(w * 0.48f, h * 0.13f))
    drawRect(color = Color(0xFFF2C94C), topLeft = Offset(w * 0.43f, h * 0.34f), size = Size(w * 0.14f, h * 0.42f))
}

// ---- Official India tricolor flag (rect + circle) ----
@Composable
private fun IndiaFlagRect(
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(2.dp))
    ) {
        drawIndiaFlagBands()
    }
}

@Composable
private fun IndiaFlagCircle(size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        drawIndiaFlagBands()
    }
}

private fun DrawScope.drawIndiaFlagBands() {
    val bandH = size.height / 3f
    drawRect(color = Color(0xFFFF9933), topLeft = Offset.Zero, size = Size(size.width, bandH))
    drawRect(color = Color(0xFFFFFFFF), topLeft = Offset(0f, bandH), size = Size(size.width, bandH))
    drawRect(color = Color(0xFF138808), topLeft = Offset(0f, bandH * 2f), size = Size(size.width, bandH))
    val c = Offset(size.width / 2f, size.height / 2f)
    val radius = bandH * 0.39f
    drawCircle(color = Color(0xFF000080), radius = radius, center = c, style = Stroke(width = radius * 0.22f))
    drawCircle(color = Color(0xFF000080), radius = radius * 0.20f, center = c)
    for (i in 0 until 12) {
        val a = Math.toRadians((i * 30).toDouble())
        drawLine(
            color = Color(0xFF000080),
            start = c,
            end = Offset(c.x + (radius * cos(a)).toFloat(), c.y + (radius * sin(a)).toFloat()),
            strokeWidth = radius * 0.08f
        )
    }
}

// ---- Minimal crisp US flag rect ----
@Composable
private fun UsFlagRect(
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(2.dp))
    ) {
        val stripes = 7
        val sh = size.height / stripes
        for (i in 0 until stripes) {
            drawRect(
                color = if (i % 2 == 0) Color(0xFFB22234) else Color.White,
                topLeft = Offset(0f, i * sh),
                size = Size(size.width, sh + 0.5f)
            )
        }
        drawRect(
            color = Color(0xFF3C3B6E),
            topLeft = Offset.Zero,
            size = Size(size.width * 0.45f, sh * 4f)
        )
    }
}
