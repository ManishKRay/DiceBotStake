package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.RollCondition
import com.example.model.RollResult
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.StakeBgDeep
import com.example.ui.theme.StakeBluePrimary
import com.example.ui.theme.StakeBlueThumb
import com.example.ui.theme.StakeBlueThumbLip
import com.example.ui.theme.StakeBlueThumbTop
import com.example.ui.theme.StakeBorder
import com.example.ui.theme.StakeCardArena
import com.example.ui.theme.StakeCardElevated
import com.example.ui.theme.StakeGreenTextDark
import com.example.ui.theme.StakeGreenWin
import com.example.ui.theme.StakeRedLoss
import com.example.ui.theme.StakeSurfaceControl
import com.example.ui.theme.StakeTextMuted
import com.example.ui.theme.StakeTextPrimary
import com.example.ui.theme.StakeTextSecondary
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DiceArenaCard(
    recentRolls: List<RollResult>,
    lastRoll: RollResult?,
    target: Double,
    rollCondition: RollCondition,
    multiplierText: String,
    targetText: String,
    winChanceText: String,
    customMultiplierOverride: Boolean,
    animationsEnabled: Boolean,
    instantBet: Boolean = false,
    isAutoRunning: Boolean,
    onSliderChange: (Float) -> Unit,
    onToggleCondition: () -> Unit,
    onMultiplierChange: (String) -> Unit,
    onMultiplierBlur: () -> Unit,
    onTargetChange: (String) -> Unit,
    onTargetBlur: () -> Unit,
    onWinChanceChange: (String) -> Unit,
    onWinChanceBlur: () -> Unit,
    onOpenMultiplierSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(StakeCardArena)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Row 1: Last 5 Roll History Pills (exact Stake pill geometry & green/slate styling)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val displayRolls = recentRolls.takeLast(5)
            displayRolls.forEach { roll ->
                val bg = if (roll.isWin) StakeGreenWin else StakeSurfaceControl
                val fg = if (roll.isWin) StakeGreenTextDark else StakeTextPrimary
                Box(
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .height(29.dp)
                        .clip(RoundedCornerShape(50))
                        .background(bg)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = String.format(Locale.US, "%.2f", roll.roll),
                        color = fg,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        maxLines = 1
                    )
                }
            }
        }

        // Row 2: Scale numbers (0, 25, 50, 75, 100) + Thick Pill Slider + Overlapping 3D Cube Die
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
        ) {
            val totalWidth = maxWidth
            val trackHorizontalPad = 18.dp
            val usableWidth = (totalWidth - trackHorizontalPad * 2).coerceAtLeast(1.dp)
            val animateDie = animationsEnabled && !instantBet
            val rollFraction by animateFloatAsState(
                targetValue = ((lastRoll?.roll ?: target) / 100.0).toFloat().coerceIn(0f, 1f),
                animationSpec = if (animateDie) {
                    spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = if (isAutoRunning) Spring.StiffnessMedium else Spring.StiffnessMediumLow
                    )
                } else {
                    snap()
                },
                label = "dice_pos"
            )

            // Stack column + overlapping floating die inside outer Box so die overlaps ticks & slider rim!
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(10.dp))

                    // Crisp white tick numbers aligned with slider inner track
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        listOf("0", "25", "50", "75", "100").forEach { tick ->
                            Text(
                                text = tick,
                                color = StakeTextPrimary,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }

                    // Small downward triangular notch markers sitting right on top of bezel
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .padding(horizontal = trackHorizontalPad)
                    ) {
                        val w = size.width
                        val h = size.height
                        listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                            val cx = w * frac
                            val notch = Path().apply {
                                moveTo(cx - 4.dp.toPx(), h)
                                lineTo(cx, 0.5.dp.toPx())
                                lineTo(cx + 4.dp.toPx(), h)
                                close()
                            }
                            drawPath(notch, color = StakeSurfaceControl)
                        }
                    }

                    // Chunky rounded pill slider track (matching Screenshot 1 & 2)
                    StakeDiceSlider(
                        target = target,
                        rollCondition = rollCondition,
                        enabled = !isAutoRunning,
                        onSliderChange = onSliderChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("dice_slider")
                    )
                }

                // Floating 3D white isometric die overlapping ticks & top edge of slider (Screenshot 2!)
                androidx.compose.animation.AnimatedVisibility(
                    visible = lastRoll != null,
                    enter = if (animateDie) fadeIn(tween(140)) + scaleIn(initialScale = 0.72f, animationSpec = tween(160)) else fadeIn(snap()),
                    exit = if (animateDie) fadeOut(tween(100)) else fadeOut(snap()),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset {
                            val dieW = 54.dp.roundToPx()
                            val padPx = trackHorizontalPad.roundToPx()
                            val usablePx = usableWidth.toPx()
                            val x = (padPx + usablePx * rollFraction - dieW / 2f)
                                .roundToInt()
                                .coerceIn(0, (totalWidth.roundToPx() - dieW).coerceAtLeast(0))
                            IntOffset(x, (-4).dp.roundToPx())
                        }
                ) {
                    lastRoll?.let { roll ->
                        IsometricResultDie(
                            rollValue = roll.roll,
                            isWin = roll.isWin
                        )
                    }
                }
            }
        }

        // Row 3: Multiplier | Roll Over / Under | Win Chance Card (dims during autobet like Screenshot 2!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(StakeCardElevated)
                .padding(horizontal = 10.dp, vertical = 9.dp)
                .alpha(if (isAutoRunning) 0.58f else 1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DiceStatInputField(
                label = if (customMultiplierOverride) "Multiplier*" else "Multiplier",
                value = multiplierText,
                enabled = !isAutoRunning,
                onValueChange = onMultiplierChange,
                onFocusLost = onMultiplierBlur,
                trailingIcon = {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clickable(enabled = !isAutoRunning, onClick = onOpenMultiplierSettings)
                            .testTag("multiplier_settings_icon"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Multiplier settings",
                            tint = StakeTextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("multiplier_input")
            )

            DiceStatInputField(
                label = rollCondition.label,
                value = targetText,
                enabled = !isAutoRunning,
                onValueChange = onTargetChange,
                onFocusLost = onTargetBlur,
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Autorenew,
                        contentDescription = "Switch Roll Over / Under",
                        tint = StakeTextPrimary,
                        modifier = Modifier
                            .size(17.dp)
                            .clickable(enabled = !isAutoRunning, onClick = onToggleCondition)
                            .testTag("toggle_condition_button")
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("target_input")
            )

            DiceStatInputField(
                label = "Win Chance",
                value = winChanceText,
                enabled = !isAutoRunning,
                onValueChange = onWinChanceChange,
                onFocusLost = onWinChanceBlur,
                trailingIcon = {
                    Text(
                        text = "%",
                        color = StakeTextSecondary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("win_chance_input")
            )
        }
    }
}

@Composable
private fun StakeDiceSlider(
    target: Double,
    rollCondition: RollCondition,
    enabled: Boolean,
    onSliderChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val pad = 18.dp.toPx()
                    val usable = (size.width - pad * 2).coerceAtLeast(1f)
                    val pct = ((offset.x - pad) / usable * 100f).coerceIn(2f, 98f)
                    onSliderChange(pct)
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val pad = 18.dp.toPx()
                    val usable = (size.width - pad * 2).coerceAtLeast(1f)
                    val pct = ((change.position.x - pad) / usable * 100f).coerceIn(2f, 98f)
                    onSliderChange(pct)
                }
            }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val h = size.height
            val w = size.width

            // Outer thick rounded pill bezel matching screenshot
            drawRoundRect(
                color = StakeSurfaceControl,
                topLeft = Offset(0f, 3.dp.toPx()),
                size = Size(w, h - 6.dp.toPx()),
                cornerRadius = CornerRadius(h / 2f, h / 2f)
            )
            // Dark recessed groove
            val insetX = 11.dp.toPx()
            val insetY = 10.dp.toPx()
            val innerW = w - insetX * 2
            val innerH = h - insetY * 2
            drawRoundRect(
                color = StakeBgDeep,
                topLeft = Offset(insetX, insetY),
                size = Size(innerW, innerH),
                cornerRadius = CornerRadius(innerH / 2f, innerH / 2f)
            )

            // Red/Green split bar
            val trackPadX = 18.dp.toPx()
            val trackW = (w - trackPadX * 2).coerceAtLeast(1f)
            val trackH = 9.5.dp.toPx()
            val trackY = (h - trackH) / 2f
            val splitX = trackPadX + (target / 100.0).toFloat().coerceIn(0.02f, 0.98f) * trackW

            val leftColor = if (rollCondition == RollCondition.OVER) StakeRedLoss else StakeGreenWin
            val rightColor = if (rollCondition == RollCondition.OVER) StakeGreenWin else StakeRedLoss

            drawRoundRect(
                color = leftColor,
                topLeft = Offset(trackPadX, trackY),
                size = Size((splitX - trackPadX).coerceAtLeast(2f), trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )
            drawRoundRect(
                color = rightColor,
                topLeft = Offset(splitX, trackY),
                size = Size((trackPadX + trackW - splitX).coerceAtLeast(2f), trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )

            // Blue 3D draggable thumb with subtle bottom bevel lip + 3 crisp vertical grip lines
            val thumbW = 34.dp.toPx()
            val thumbH = h - 8.dp.toPx()
            val thumbX = (splitX - thumbW / 2f).coerceIn(6.dp.toPx(), w - thumbW - 6.dp.toPx())
            val thumbY = (h - thumbH) / 2f

            // Bottom bevel shadow lip
            drawRoundRect(
                color = StakeBlueThumbLip,
                topLeft = Offset(thumbX, thumbY + 2.dp.toPx()),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            )
            // Main blue face
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(StakeBlueThumbTop, StakeBlueThumb, StakeBluePrimary)
                ),
                topLeft = Offset(thumbX, thumbY),
                size = Size(thumbW, thumbH - 2.dp.toPx()),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            )

            // 3 vertical grip lines
            val lineW = 2.dp.toPx()
            val lineH = (thumbH - 2.dp.toPx()) * 0.44f
            val lineY = thumbY + ((thumbH - 2.dp.toPx()) - lineH) / 2f
            val center = thumbX + thumbW / 2f
            listOf(-6.5.dp.toPx(), 0f, 6.5.dp.toPx()).forEach { dx ->
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.9f),
                    topLeft = Offset(center + dx - lineW / 2f, lineY),
                    size = Size(lineW, lineH),
                    cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun IsometricResultDie(
    rollValue: Double,
    isWin: Boolean
) {
    Box(
        modifier = Modifier.size(54.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            // Soft outer dark shadow outline
            val shadowHex = Path().apply {
                moveTo(w * 0.5f, 1.dp.toPx())
                lineTo(w * 0.95f, h * 0.27f)
                lineTo(w * 0.95f, h * 0.77f)
                lineTo(w * 0.5f, h)
                lineTo(w * 0.05f, h * 0.77f)
                lineTo(w * 0.05f, h * 0.27f)
                close()
            }
            drawPath(shadowHex, color = Color(0xFF0A141A).copy(alpha = 0.45f))

            // Crisp white hexagon body
            val hexPath = Path().apply {
                moveTo(w * 0.5f, 0f)
                lineTo(w * 0.92f, h * 0.24f)
                lineTo(w * 0.92f, h * 0.74f)
                lineTo(w * 0.5f, h * 0.96f)
                lineTo(w * 0.08f, h * 0.74f)
                lineTo(w * 0.08f, h * 0.24f)
                close()
            }
            drawPath(hexPath, color = Color(0xFFF3F6F9))

            // Top face highlight
            val topFace = Path().apply {
                moveTo(w * 0.5f, 0f)
                lineTo(w * 0.92f, h * 0.24f)
                lineTo(w * 0.5f, h * 0.48f)
                lineTo(w * 0.08f, h * 0.24f)
                close()
            }
            drawPath(topFace, color = Color.White)

            // Right shaded facet for realistic isometric 3D depth matching Screenshot 2
            val rightFace = Path().apply {
                moveTo(w * 0.5f, h * 0.48f)
                lineTo(w * 0.92f, h * 0.24f)
                lineTo(w * 0.92f, h * 0.74f)
                lineTo(w * 0.5f, h * 0.96f)
                close()
            }
            drawPath(rightFace, color = Color(0xFFDDE5EC))
        }

        Text(
            text = String.format(Locale.US, "%.2f", rollValue),
            color = if (isWin) Color(0xFF00AD00) else Color(0xFF7D92A4),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun DiceStatInputField(
    label: String,
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    onFocusLost: () -> Unit,
    trailingIcon: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        Text(
            text = label,
            color = StakeTextSecondary,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp,
            maxLines = 1,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(StakeBgDeep)
                .border(
                    width = 1.5.dp,
                    color = if (isFocused) StakeTextMuted else StakeBorder,
                    shape = RoundedCornerShape(6.dp)
                )
                .padding(start = 10.dp, end = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                textStyle = TextStyle(
                    color = StakeTextPrimary,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                    textAlign = TextAlign.Start,
                    fontFeatureSettings = "tnum"
                ),
                cursorBrush = SolidColor(StakeTextPrimary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        onFocusLost()
                        focusManager.clearFocus()
                    }
                ),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focusState ->
                        if (isFocused && !focusState.isFocused) {
                            onFocusLost()
                        }
                        isFocused = focusState.isFocused
                    }
            )
            Spacer(modifier = Modifier.width(3.dp))
            Box(
                modifier = Modifier.size(22.dp),
                contentAlignment = Alignment.Center
            ) {
                trailingIcon()
            }
        }
    }
}
