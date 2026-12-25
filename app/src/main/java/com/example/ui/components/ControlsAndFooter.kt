package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DisplayCurrency
import com.example.data.ExchangeRates
import com.example.data.formatCoinExactWithCode
import com.example.data.formatDisplayAmount
import com.example.model.BetMode
import com.example.model.CoinInfo
import com.example.model.SupportedCoins
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.StakeBgDeep
import com.example.ui.theme.StakeBluePrimary
import com.example.ui.theme.StakeBorder
import com.example.ui.theme.StakeCardControls
import com.example.ui.theme.StakeCardElevated
import com.example.ui.theme.StakeRedLoss
import com.example.ui.theme.StakeSurfaceControl
import com.example.ui.theme.StakeTextMuted
import com.example.ui.theme.StakeTextPrimary
import com.example.ui.theme.StakeTextSecondary
import androidx.compose.ui.graphics.graphicsLayer
import java.math.BigDecimal

@Composable
fun StakeControlsSection(
    activeCoin: CoinInfo,
    betMode: BetMode,
    betAmount: Double,
    betAmountText: String,
    profitOnWin: Double,
    numberOfBets: Int,
    advancedEnabled: Boolean,
    isAutoRunning: Boolean,
    isRolling: Boolean,
    betStepFactor: Double,
    betStepEnabled: Boolean = true,
    displayCurrency: DisplayCurrency = DisplayCurrency.INR,
    exchangeRates: ExchangeRates = ExchangeRates(),
    betFiatText: String = "",
    isEditingFiatBet: Boolean = false,
    onFiatBetAmountChange: (String) -> Unit = {},
    dualBetButtons: Boolean = false,
    onManualBetClick: () -> Unit = {},
    onToggleAutoClick: () -> Unit = {},
    onPrimaryBetClick: () -> Unit,
    onBetAmountChange: (String) -> Unit,
    onHalveBet: () -> Unit,
    onDoubleBet: () -> Unit,
    onNumberOfBetsChange: (Int) -> Unit,
    onToggleAdvanced: (Boolean) -> Unit,
    onSelectMode: (BetMode) -> Unit,
    onOpenStrategy: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fiatRate = remember(activeCoin, displayCurrency, exchangeRates) {
        exchangeRates.ratePerCoin(activeCoin, displayCurrency)
    }
    val showFiatMode = displayCurrency != DisplayCurrency.OFF &&
        !activeCoin.code.equals(displayCurrency.code, ignoreCase = true) &&
        fiatRate != null
    val displayedBetText = if (showFiatMode) {
        if (isEditingFiatBet) betFiatText
        else formatDisplayAmount(betAmount * fiatRate, displayCurrency, includeSymbol = false)
    } else {
        betAmountText
    }
    val leadingSymbol = if (showFiatMode) displayCurrency.symbol else activeCoin.symbol
    val trailingBadgeCoin = if (showFiatMode) displayCurrency.badgeCoin() else activeCoin

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(StakeCardControls)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Primary action area: optional side-by-side Bet + Start Auto (matching floating window)
        if (dualBetButtons) {
            val isManualRolling = isRolling && !isAutoRunning
            val pulseScale: Float
            val pulseAlpha: Float
            if (isManualRolling) {
                val pulse = rememberInfiniteTransition(label = "main_bet_pulse")
                pulseScale = pulse.animateFloat(
                    initialValue = 1f,
                    targetValue = 0.96f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(280, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "main_bet_pulse_scale"
                ).value
                pulseAlpha = pulse.animateFloat(
                    initialValue = 1f,
                    targetValue = 0.78f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(280, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "main_bet_pulse_alpha"
                ).value
            } else {
                pulseScale = 1f
                pulseAlpha = if (isAutoRunning) 0.45f else 1f
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onManualBetClick,
                    enabled = !isAutoRunning && !isRolling,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StakeSurfaceControl,
                        contentColor = Color.White,
                        disabledContainerColor = StakeSurfaceControl,
                        disabledContentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .graphicsLayer {
                            scaleX = pulseScale
                            scaleY = pulseScale
                            alpha = pulseAlpha
                        }
                        .testTag("manual_bet_button")
                ) {
                    Text(
                        text = "Bet",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        maxLines = 1
                    )
                }

                val autoBg by animateColorAsState(
                    targetValue = if (isAutoRunning) StakeRedLoss else StakeBluePrimary,
                    animationSpec = tween(180, easing = FastOutSlowInEasing),
                    label = "auto_btn_color"
                )
                Button(
                    onClick = onToggleAutoClick,
                    enabled = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = autoBg,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("toggle_auto_button")
                ) {
                    Text(
                        text = if (isAutoRunning) "Stop Auto" else "Start Auto",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        maxLines = 1
                    )
                }
            }
        } else {
            // Single full-width Bet / Start Autobet / Stop Autobet button
            Button(
                onClick = onPrimaryBetClick,
                enabled = !isRolling || betMode == BetMode.AUTO,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StakeBluePrimary,
                    contentColor = Color.White,
                    disabledContainerColor = StakeBluePrimary.copy(alpha = 0.65f),
                    disabledContentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("primary_bet_button")
            ) {
                val label = when {
                    betMode == BetMode.MANUAL -> "Bet"
                    isAutoRunning -> "Stop Autobet"
                    else -> "Start Autobet"
                }
                AnimatedContent(
                    targetState = Pair(label, isAutoRunning && betMode == BetMode.AUTO),
                    transitionSpec = {
                        fadeIn(tween(170, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(110, easing = FastOutSlowInEasing))
                    },
                    label = "primary_bet_label"
                ) { (text, showStopIcon) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = text,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                        if (showStopIcon) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Filled.Style,
                                contentDescription = "Stop Autobet",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Inputs & Mode Toggle dim smoothly while Autobet is running
        val controlsAlpha by animateFloatAsState(
            targetValue = if (isAutoRunning) 0.58f else 1f,
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            label = "controls_alpha"
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(controlsAlpha),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Bet Amount label + input + ½ | 2× buttons
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Bet Amount",
                        color = StakeTextSecondary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp
                    )
                    Text(
                        text = if (showFiatMode) {
                            formatCoinExactWithCode(betAmount, activeCoin)
                        } else {
                            SupportedCoins.formatAmount(betAmount, activeCoin)
                        },
                        color = StakeTextSecondary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.5.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(StakeSurfaceControl)
                        .border(1.5.dp, StakeBorder, RoundedCornerShape(6.dp)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .background(StakeBgDeep)
                            .padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (leadingSymbol.isNotEmpty()) {
                            Text(
                                text = leadingSymbol,
                                color = StakeTextMuted,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        BasicTextField(
                            value = displayedBetText,
                            onValueChange = { raw ->
                                if (showFiatMode) onFiatBetAmountChange(raw)
                                else onBetAmountChange(raw)
                            },
                            enabled = !isAutoRunning,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = StakeTextPrimary,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            cursorBrush = SolidColor(StakeTextPrimary),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bet_amount_input")
                        )
                        CoinBadge(coin = trailingBadgeCoin, size = 19.dp, preferRectFlag = true)
                    }

                    // Editable step buttons (default ½ | 2×)
                    val stepLabel = remember(betStepFactor) { formatStepButtonLabel(betStepFactor) }
                    Box(
                        modifier = Modifier
                            .width(68.dp)
                            .height(42.dp)
                            .clickable(enabled = !isAutoRunning, onClick = onHalveBet)
                            .testTag("bet_halve_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "½",
                            color = StakeTextPrimary,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(24.dp)
                            .background(StakeBgDeep)
                    )
                    val doubleEnabled = !isAutoRunning && betStepEnabled
                    Box(
                        modifier = Modifier
                            .widthIn(min = 72.dp)
                            .height(42.dp)
                            .alpha(if (betStepEnabled) 1f else 0.35f)
                            .clickable(enabled = doubleEnabled, onClick = onDoubleBet)
                            .padding(horizontal = 12.dp)
                            .testTag("bet_double_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (betStepEnabled) stepLabel else "Off",
                            color = if (betStepEnabled) StakeTextPrimary else StakeTextMuted,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (betStepEnabled) 14.5.sp else 12.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            // Locked 96.dp slot with pinned 42.dp input box + smooth Crossfade so switching Manual <-> Auto feels seamless
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Crossfade(
                    targetState = betMode,
                    animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                    label = "mode_slot_crossfade"
                ) { currentMode ->
                    if (currentMode == BetMode.MANUAL) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(18.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Profit on Win",
                                    color = StakeTextSecondary,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp
                                )
                                Text(
                                    text = if (showFiatMode) {
                                        formatCoinExactWithCode(profitOnWin, activeCoin)
                                    } else {
                                        SupportedCoins.formatAmount(profitOnWin, activeCoin)
                                    },
                                    color = StakeTextSecondary,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.5.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(StakeSurfaceControl.copy(alpha = 0.65f))
                                    .border(1.5.dp, StakeBorder, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                if (showFiatMode) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (displayCurrency.symbol.isNotEmpty()) {
                                            Text(
                                                text = displayCurrency.symbol,
                                                color = StakeTextMuted,
                                                fontFamily = InterFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.5.sp
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }
                                        Text(
                                            text = formatDisplayAmount(
                                                profitOnWin * fiatRate,
                                                displayCurrency,
                                                includeSymbol = false
                                            ),
                                            color = StakeTextPrimary,
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            style = TextStyle(fontFeatureSettings = "tnum")
                                        )
                                    }
                                } else {
                                    Text(
                                        text = SupportedCoins.formatAmount(profitOnWin, activeCoin),
                                        color = StakeTextPrimary,
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                                CoinBadge(coin = trailingBadgeCoin, size = 19.dp, preferRectFlag = true)
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Number of Bets",
                                    color = StakeTextSecondary,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(StakeBgDeep)
                                    .border(1.5.dp, StakeBorder, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BasicTextField(
                                    value = numberOfBets.toString(),
                                    onValueChange = { raw ->
                                        val clean = raw.filter { it.isDigit() }
                                        onNumberOfBetsChange(clean.toIntOrNull() ?: 0)
                                    },
                                    enabled = !isAutoRunning,
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = StakeTextPrimary,
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    ),
                                    cursorBrush = SolidColor(StakeTextPrimary),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Filled.AllInclusive,
                                    contentDescription = "Infinite Bets",
                                    tint = StakeTextSecondary,
                                    modifier = Modifier
                                        .size(19.dp)
                                        .clickable(enabled = !isAutoRunning) { onNumberOfBetsChange(0) }
                                )
                            }

                            Spacer(modifier = Modifier.height(1.dp))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp)
                                    .clickable(enabled = !isAutoRunning) { onToggleAdvanced(!advancedEnabled) },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Advanced",
                                    color = StakeTextSecondary,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp
                                )
                                Switch(
                                    checked = advancedEnabled,
                                    enabled = !isAutoRunning,
                                    onCheckedChange = {
                                        onToggleAdvanced(it)
                                        if (it) onOpenStrategy()
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = StakeBluePrimary,
                                        uncheckedThumbColor = StakeTextSecondary,
                                        uncheckedTrackColor = StakeSurfaceControl
                                    ),
                                    modifier = Modifier.scale(0.76f)
                                )
                            }
                        }
                    }
                }
            }

            // Segmented Manual / Auto pill with silky sliding indicator + A↗ Strategy icon button
            val manualTextColor by animateColorAsState(
                targetValue = if (betMode == BetMode.MANUAL) StakeTextPrimary else StakeTextSecondary,
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                label = "manual_tab_color"
            )
            val autoTextColor by animateColorAsState(
                targetValue = if (betMode == BetMode.AUTO) StakeTextPrimary else StakeTextSecondary,
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                label = "auto_tab_color"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(StakeBgDeep)
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                ) {
                    val tabWidth = maxWidth / 2
                    val indicatorOffset by animateDpAsState(
                        targetValue = if (betMode == BetMode.MANUAL) 0.dp else tabWidth,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        label = "mode_pill_offset"
                    )
                    // Gliding capsule background
                    Box(
                        modifier = Modifier
                            .offset(x = indicatorOffset)
                            .width(tabWidth)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(StakeSurfaceControl)
                    )
                    Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { onSelectMode(BetMode.MANUAL) }
                                .testTag("mode_manual_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Manual",
                                color = manualTextColor,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { onSelectMode(BetMode.AUTO) }
                                .testTag("mode_auto_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Auto",
                                color = autoTextColor,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenStrategy)
                        .testTag("strategy_button"),
                    contentAlignment = Alignment.Center
                ) {
                    AutoArrowAGlyph()
                }
            }
        }
    }
}

/**
 * Custom crisp A↗ icon matching the exact strategy button glyph in both screenshots.
 */
@Composable
private fun AutoArrowAGlyph() {
    Canvas(modifier = Modifier.size(19.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Left 'A' peak
        val aPath = Path().apply {
            moveTo(w * 0.08f, h * 0.86f)
            lineTo(w * 0.34f, h * 0.28f)
            lineTo(w * 0.56f, h * 0.86f)
        }
        drawPath(aPath, color = StakeTextPrimary, style = stroke)
        // 'A' crossbar
        drawLine(
            color = StakeTextPrimary,
            start = Offset(w * 0.17f, h * 0.67f),
            end = Offset(w * 0.46f, h * 0.67f),
            strokeWidth = 1.7.dp.toPx(),
            cap = StrokeCap.Round
        )
        // Curved up-right arrow shaft
        val arrowPath = Path().apply {
            moveTo(w * 0.56f, h * 0.82f)
            cubicTo(w * 0.72f, h * 0.68f, w * 0.74f, h * 0.42f, w * 0.74f, h * 0.18f)
        }
        drawPath(arrowPath, color = StakeTextPrimary, style = stroke)
        // Arrow head
        val head = Path().apply {
            moveTo(w * 0.56f, h * 0.32f)
            lineTo(w * 0.74f, h * 0.16f)
            lineTo(w * 0.92f, h * 0.32f)
        }
        drawPath(head, color = StakeTextPrimary, style = stroke)
    }
}

@Composable
fun StakeBottomBar(
    statsVisible: Boolean,
    balanceHidden: Boolean = false,
    settingsMenuOpen: Boolean = false,
    onSettingsClick: () -> Unit,
    onToggleStatsClick: () -> Unit,
    onToggleBalanceHidden: () -> Unit = {},
    onBotSettingsClick: () -> Unit = {},
    onSmallWindowClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .background(StakeBgDeep)
            .border(width = 0.5.dp, color = StakeBorder)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        IconButton(
            onClick = onSettingsClick,
            modifier = Modifier.testTag("settings_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = "Settings",
                tint = if (settingsMenuOpen) StakeTextPrimary else StakeTextSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
        IconButton(
            onClick = onToggleStatsClick,
            modifier = Modifier.testTag("toggle_stats_button")
        ) {
            Icon(
                imageVector = Icons.Filled.BarChart,
                contentDescription = "Toggle Live Stats",
                tint = if (statsVisible) StakeTextPrimary else StakeTextMuted,
                modifier = Modifier.size(24.dp)
            )
        }
        IconButton(
            onClick = onToggleBalanceHidden,
            modifier = Modifier.testTag("balance_hide_button")
        ) {
            Icon(
                imageVector = if (balanceHidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = if (balanceHidden) "Show Balance" else "Hide Balance",
                tint = if (balanceHidden) StakeTextMuted else StakeTextSecondary,
                modifier = Modifier.size(21.dp)
            )
        }
        IconButton(
            onClick = onBotSettingsClick,
            modifier = Modifier.testTag("bot_settings_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Tune,
                contentDescription = "Bot Settings",
                tint = StakeTextSecondary,
                modifier = Modifier.size(21.dp)
            )
        }
        IconButton(
            onClick = onSmallWindowClick,
            modifier = Modifier.testTag("small_window_button")
        ) {
            SmallWindowGlyph(
                tint = StakeTextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Crisp rounded-frame + corner mini-window glyph matching the system "Small window" icon.
 */
@Composable
private fun SmallWindowGlyph(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokePx = 1.9.dp.toPx()
        val inset = strokePx / 2f
        val corner = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx())
        drawRoundRect(
            color = tint,
            topLeft = Offset(inset, inset),
            size = androidx.compose.ui.geometry.Size(size.width - strokePx, size.height - strokePx),
            cornerRadius = corner,
            style = Stroke(width = strokePx)
        )
        val innerW = size.width * 0.36f
        val innerH = size.height * 0.36f
        val pad = size.width * 0.16f
        drawRoundRect(
            color = tint,
            topLeft = Offset(size.width - innerW - pad, size.height - innerH - pad),
            size = androidx.compose.ui.geometry.Size(innerW, innerH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
        )
    }
}

fun formatStepButtonLabel(factor: Double): String {
    val clean = if (factor % 1.0 == 0.0) {
        factor.toInt().toString()
    } else {
        runCatching {
            BigDecimal.valueOf(factor).stripTrailingZeros().toPlainString()
        }.getOrElse { factor.toString() }
    }
    return "${clean}×"
}
