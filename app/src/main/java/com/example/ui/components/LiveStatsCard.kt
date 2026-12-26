package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DisplayCurrency
import com.example.data.ExchangeRates
import com.example.data.formatDisplayAmount
import com.example.data.formatSignedDisplayAmount
import com.example.model.CoinInfo
import com.example.model.SupportedCoins
import com.example.model.adjustedProfitHistory
import com.example.service.ProfitGraphBitmapRenderer
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.StakeBgDeep
import com.example.ui.theme.StakeCardElevated
import com.example.ui.theme.StakeGreenChart
import com.example.ui.theme.StakeGreenChartFillBottom
import com.example.ui.theme.StakeGreenChartFillTop
import com.example.ui.theme.StakeGreenWin
import com.example.ui.theme.StakeRedChart
import com.example.ui.theme.StakeRedLoss
import com.example.ui.theme.StakeSurfaceControl
import com.example.ui.theme.StakeTextPrimary
import com.example.ui.theme.StakeTextSecondary

@Composable
fun LiveStatsCard(
    activeCoin: CoinInfo,
    profitHistory: List<Double>,
    sessionProfit: Double,
    sessionWagered: Double,
    sessionWins: Int,
    sessionLosses: Int,
    isExpanded: Boolean,
    isPinned: Boolean,
    onTogglePin: () -> Unit,
    onResetStats: () -> Unit,
    onPopout: () -> Unit,
    onToggleExpand: () -> Unit,
    onClose: () -> Unit,
    displayCurrency: DisplayCurrency = DisplayCurrency.OFF,
    exchangeRates: ExchangeRates = ExchangeRates(),
    targetProfitOffset: Double = 0.0,
    modifier: Modifier = Modifier
) {
    val canConvert = displayCurrency != DisplayCurrency.OFF &&
        !activeCoin.code.equals(displayCurrency.code, ignoreCase = true)
    val conversionRate = if (canConvert) {
        exchangeRates.ratePerCoin(activeCoin, displayCurrency)
    } else null
    val convertedProfit = if (conversionRate != null) {
        sessionProfit * conversionRate
    } else null
    val convertedWagered = if (conversionRate != null) {
        sessionWagered * conversionRate
    } else null
    val useConverted = convertedProfit != null && convertedWagered != null
    val displayBadgeCoin = if (useConverted) displayCurrency.badgeCoin() else activeCoin
    val displayProfitValue = if (useConverted) {
        convertedProfit - targetProfitOffset
    } else {
        sessionProfit - targetProfitOffset
    }
    val displayProfitPositive = displayProfitValue >= 0.0
    val displayProfitHistory = remember(profitHistory, targetProfitOffset, conversionRate, useConverted) {
        adjustedProfitHistory(
            rawHistory = profitHistory,
            targetOffset = targetProfitOffset,
            displayScale = if (useConverted && conversionRate != null) conversionRate else 1.0
        )
    }
    val displayProfitText = if (useConverted) {
        formatSignedDisplayAmount(displayProfitValue, displayCurrency, includePlus = false)
    } else {
        SupportedCoins.formatProfit(displayProfitValue, activeCoin)
    }
    val displayWageredText = if (useConverted) {
        formatDisplayAmount(convertedWagered, displayCurrency)
    } else {
        SupportedCoins.formatAmount(sessionWagered, activeCoin)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(StakeCardElevated)
    ) {
        // Header strip matching Screenshot 1 & 2 (tilted Pin, Reset, Pop-out, Chevron, Close)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SmallHeaderIcon(
                    onClick = onTogglePin,
                    contentDescription = "Pin Live Stats",
                    tag = "stats_pin_button"
                ) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = null,
                        tint = if (isPinned) StakeGreenWin else StakeTextSecondary,
                        modifier = Modifier
                            .size(16.dp)
                            .rotate(45f)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                SmallHeaderIcon(
                    onClick = onResetStats,
                    contentDescription = "Reset Live Stats",
                    tag = "stats_reset_button"
                ) {
                    Icon(
                        imageVector = Icons.Filled.Autorenew,
                        contentDescription = null,
                        tint = StakeTextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                SmallHeaderIcon(
                    onClick = onPopout,
                    contentDescription = "Expand Live Stats",
                    tag = "stats_popout_button"
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenInNew,
                        contentDescription = null,
                        tint = StakeTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                SmallHeaderIcon(
                    onClick = onToggleExpand,
                    contentDescription = "Collapse Stats",
                    tag = "stats_collapse_button"
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                        contentDescription = null,
                        tint = StakeTextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                SmallHeaderIcon(
                    onClick = onClose,
                    contentDescription = "Close Live Stats",
                    tag = "stats_close_button"
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = null,
                        tint = StakeTextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        if (isExpanded) {
            // Profit Line / Area Graph inside dark recessed well
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 10.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(StakeBgDeep)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                ProfitAreaChart(
                    values = displayProfitHistory,
                    isPositive = displayProfitPositive,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // 2x2 Summary grid: Profit, Wagered | Wins, Losses
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1.35f)) {
                        Text(
                            text = "Profit",
                            color = StakeTextSecondary,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = displayProfitText,
                            color = if (displayProfitPositive) StakeGreenWin else StakeRedLoss,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        CoinBadge(coin = displayBadgeCoin, size = 15.dp, preferRectFlag = true)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(0.8f)) {
                        Text(
                            text = "Wins",
                            color = StakeTextSecondary,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = sessionWins.toString(),
                            color = StakeGreenWin,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1.35f)) {
                        Text(
                            text = "Wagered",
                            color = StakeTextSecondary,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = displayWageredText,
                            color = StakeTextPrimary,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        CoinBadge(coin = displayBadgeCoin, size = 15.dp, preferRectFlag = true)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(0.8f)) {
                        Text(
                            text = "Losses",
                            color = StakeTextSecondary,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = sessionLosses.toString(),
                            color = StakeRedLoss,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallHeaderIcon(
    onClick: () -> Unit,
    contentDescription: String,
    tag: String,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
fun ProfitAreaChart(
    values: List<Double>,
    isPositive: Boolean,
    modifier: Modifier = Modifier
) {
    val chartData = remember(values) {
        val series = ProfitGraphBitmapRenderer.downsampleSeries(values, maxPoints = 240)
        val isIdle = series.size <= 1 || series.all { it == 0.0 }
        val minVal = (series.minOrNull() ?: 0.0).coerceAtMost(0.0)
        val maxVal = (series.maxOrNull() ?: 0.0).coerceAtLeast(0.0)
        val span = (maxVal - minVal).takeIf { it > 0.0 } ?: 1.0
        Triple(series, isIdle, Triple(minVal, maxVal, span))
    }
    val series = chartData.first
    val isIdle = chartData.second
    val minVal = chartData.third.first
    val span = chartData.third.third

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@Canvas

        // Flat subtle slate baseline when idle (matches Screenshot 1!)
        if (isIdle) {
            drawLine(
                color = Color(0xFF425461),
                start = Offset(0f, h - 8.dp.toPx()),
                end = Offset(w, h - 8.dp.toPx()),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            return@Canvas
        }

        val topPad = 6.dp.toPx()
        val bottomPad = 4.dp.toPx()
        val plotH = (h - topPad - bottomPad).coerceAtLeast(4f)
        val stepX = w / (series.size - 1).coerceAtLeast(1)

        fun yFor(v: Double): Float {
            val normalized = ((v - minVal) / span).toFloat()
            return topPad + plotH * (1f - normalized)
        }

        val zeroY = yFor(0.0).coerceIn(topPad, h - bottomPad)

        val linePath = Path()
        val fillPath = Path()

        series.forEachIndexed { i, v ->
            val x = i * stepX
            val y = yFor(v)
            if (i == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, zeroY)
                fillPath.lineTo(x, y)
            } else {
                val prevX = (i - 1) * stepX
                val prevY = yFor(series[i - 1])
                val midX = (prevX + x) / 2f
                linePath.cubicTo(midX, prevY, midX, y, x, y)
                fillPath.cubicTo(midX, prevY, midX, y, x, y)
            }
        }
        fillPath.lineTo(w, zeroY)
        fillPath.close()

        // Exact Screenshot 2 colors: bright #00E701 line + rich teal-emerald fill (#00836A -> #00584E) above zero
        drawContext.canvas.save()
        drawContext.canvas.clipRect(0f, 0f, w, zeroY)
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF008B6D).copy(alpha = 0.78f), Color(0xFF005B4F).copy(alpha = 0.56f)),
                startY = topPad,
                endY = zeroY
            )
        )
        drawPath(
            path = linePath,
            color = Color(0xFF00E701),
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawContext.canvas.restore()

        // Below-zero dips in matching crimson red (#E9113C line + deep crimson fill)
        if (minVal < 0.0) {
            drawContext.canvas.save()
            drawContext.canvas.clipRect(0f, zeroY, w, h)
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF6B142C).copy(alpha = 0.58f), Color(0xFF8E1434).copy(alpha = 0.78f)),
                    startY = zeroY,
                    endY = h
                )
            )
            drawPath(
                path = linePath,
                color = Color(0xFFE9113C),
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawContext.canvas.restore()
        }

        // Crisp subtle zero baseline across chart
        drawLine(
            color = Color(0xFF2F4553).copy(alpha = 0.55f),
            start = Offset(0f, zeroY),
            end = Offset(w, zeroY),
            strokeWidth = 1.dp.toPx()
        )
    }
}
