package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.StakeBgDeep
import com.example.ui.theme.StakeBluePrimary
import com.example.ui.theme.StakeBorder
import com.example.ui.theme.StakeTextPrimary
import com.example.ui.theme.StakeTextSecondary

private val PopoverSurface = Color(0xFF21313D)
private val PopoverBorder = Color(0xFF2E4250)

/**
 * Floating dark settings popover anchored above the bottom-left Settings gear icon,
 * matching the exact layout: Volume slider (with blue hollow ring thumb), Instant Bet,
 * Animations, Max Bet, Game Info, Hotkeys, plus a subtle Bot Settings link at the bottom.
 */
@Composable
fun SettingsPopoverMenu(
    soundVolume: Float,
    instantBet: Boolean,
    animationsEnabled: Boolean,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleInstantBet: () -> Unit,
    onToggleAnimations: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(198.dp)
            .shadow(14.dp, RoundedCornerShape(10.dp), ambientColor = Color.Black, spotColor = Color.Black)
            .clip(RoundedCornerShape(10.dp))
            .background(PopoverSurface)
            .border(1.dp, PopoverBorder, RoundedCornerShape(10.dp))
            .padding(vertical = 6.dp)
            .testTag("settings_popover_menu")
    ) {
        // 1. Volume Slider Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggleMute)
                    .testTag("settings_menu_mute_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (soundVolume <= 0.01f) {
                        Icons.AutoMirrored.Filled.VolumeOff
                    } else {
                        Icons.AutoMirrored.Filled.VolumeUp
                    },
                    contentDescription = if (soundVolume <= 0.01f) "Unmute sound" else "Mute sound",
                    tint = if (soundVolume <= 0.01f) StakeTextSecondary else StakeTextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            BlueRingVolumeSlider(
                value = soundVolume,
                onValueChange = onVolumeChange,
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp)
                    .testTag("settings_menu_volume_slider")
            )
        }

        // 2. Instant Bet
        SettingsMenuRow(
            label = "Instant Bet",
            isActive = instantBet,
            onClick = onToggleInstantBet,
            testTag = "settings_menu_instant_bet",
            leadingIcon = { tint ->
                Icon(
                    imageVector = Icons.Filled.ElectricBolt,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
        )

        // 3. Animations (custom motion ball icon matching screenshot)
        SettingsMenuRow(
            label = "Animations",
            isActive = animationsEnabled,
            onClick = onToggleAnimations,
            testTag = "settings_menu_animations",
            leadingIcon = { tint ->
                AnimationsMotionIcon(color = tint, modifier = Modifier.size(20.dp))
            }
        )
    }
}

@Composable
private fun SettingsMenuRow(
    label: String,
    isActive: Boolean,
    alwaysBright: Boolean = false,
    onClick: () -> Unit,
    testTag: String,
    leadingIcon: @Composable (Color) -> Unit
) {
    val contentColor by animateColorAsState(
        targetValue = when {
            isActive -> StakeTextPrimary
            alwaysBright -> StakeTextPrimary.copy(alpha = 0.90f)
            else -> StakeTextSecondary
        },
        animationSpec = tween(150),
        label = "menu_item_tint"
    )
    val iconColor by animateColorAsState(
        targetValue = when {
            isActive -> StakeBluePrimary
            alwaysBright -> StakeTextPrimary.copy(alpha = 0.88f)
            else -> StakeTextSecondary
        },
        animationSpec = tween(150),
        label = "menu_icon_tint"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(22.dp),
            contentAlignment = Alignment.Center
        ) {
            leadingIcon(if (isActive && label in listOf("Instant Bet", "Animations")) Color.White else iconColor)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            color = contentColor,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f)
        )
        if (isActive) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(RoundedCornerShape(50))
                    .background(StakeBluePrimary)
            )
        }
    }
}

/**
 * Custom sleek volume slider with a hollow blue circular ring thumb matching the screenshot.
 */
@Composable
private fun BlueRingVolumeSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onValueChange(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onValueChange(frac)
                }
            }
    ) {
        val trackHeight = 4.dp.toPx()
        val thumbRadius = 7.dp.toPx()
        val strokeWidth = 2.6.dp.toPx()
        val usableWidth = (size.width - thumbRadius * 2f).coerceAtLeast(1f)
        val cy = size.height / 2f
        val thumbX = thumbRadius + usableWidth * value.coerceIn(0f, 1f)

        // Inactive dark track
        drawRoundRect(
            color = StakeBgDeep,
            topLeft = Offset(thumbRadius, cy - trackHeight / 2f),
            size = Size(usableWidth, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
        )

        // Active track fill
        if (value > 0.005f) {
            drawRoundRect(
                color = StakeBluePrimary,
                topLeft = Offset(thumbRadius, cy - trackHeight / 2f),
                size = Size((thumbX - thumbRadius).coerceAtLeast(0f), trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            )
        }

        // Hollow blue-ring thumb
        drawCircle(
            color = PopoverSurface,
            radius = thumbRadius,
            center = Offset(thumbX, cy)
        )
        drawCircle(
            color = StakeBluePrimary,
            radius = thumbRadius - strokeWidth / 2f,
            center = Offset(thumbX, cy),
            style = Stroke(width = strokeWidth)
        )
    }
}

/**
 * Comet / motion ball icon matching the Animations row in the screenshot.
 */
@Composable
private fun AnimationsMotionIcon(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Main ball top-right
        drawCircle(
            color = color,
            radius = w * 0.28f,
            center = Offset(w * 0.64f, h * 0.36f)
        )
        // Three sleek diagonal speed lines
        val stroke = 2.dp.toPx()
        drawLine(
            color = color,
            start = Offset(w * 0.14f, h * 0.54f),
            end = Offset(w * 0.34f, h * 0.36f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.18f, h * 0.80f),
            end = Offset(w * 0.44f, h * 0.56f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.46f, h * 0.84f),
            end = Offset(w * 0.64f, h * 0.66f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}
