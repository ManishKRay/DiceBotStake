package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CoinInfo
import com.example.model.SupportedCoins
import com.example.model.calculateGreyToBust
import com.example.model.formatMultCompact
import com.example.model.formatRiskPercent
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.StakeAmberWarn
import com.example.ui.theme.StakeBgDeep
import com.example.ui.theme.StakeBluePrimary
import com.example.ui.theme.StakeBorder
import com.example.ui.theme.StakeCardElevated
import com.example.ui.theme.StakeGreenWin
import com.example.ui.theme.StakeRedLoss
import com.example.ui.theme.StakeSurfaceControl
import com.example.ui.theme.StakeTextMuted
import com.example.ui.theme.StakeTextPrimary
import com.example.ui.theme.StakeTextSecondary
import kotlin.math.roundToInt

/**
 * Draggable floating Suggest card showing:
 * - Current grey streak / editable alert threshold + session max grey streak (resets with stats reset)
 * - Live Bal Bust forecast fetching current balance, selected game multiplier, and multiple button factor.
 */
@Composable
fun FloatingSuggestionOverlay(
    consecutiveLosses: Int,
    maxConsecutiveLosses: Int,
    streakTarget: Int,
    activeCoin: CoinInfo,
    activeBalance: Double,
    betAmount: Double,
    gameMultiplier: Double,
    winChance: Double,
    betStepFactor: Double,
    betStepEnabled: Boolean = true,
    balanceHidden: Boolean,
    onStreakTargetChange: (Int) -> Unit,
    onHideOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var targetText by remember { mutableStateOf(streakTarget.toString()) }

    LaunchedEffect(streakTarget) {
        val currentParsed = targetText.toIntOrNull()
        if (currentParsed != streakTarget) {
            targetText = streakTarget.toString()
        }
    }

    val isHit = consecutiveLosses >= streakTarget && streakTarget > 0
    val isNear = !isHit && consecutiveLosses > 0 && consecutiveLosses >= streakTarget - 1
    val accent = when {
        isHit -> StakeRedLoss
        isNear -> StakeAmberWarn
        else -> StakeTextSecondary
    }
    val borderColor = when {
        isHit -> StakeRedLoss.copy(alpha = 0.9f)
        isNear -> StakeAmberWarn.copy(alpha = 0.7f)
        else -> StakeBorder
    }

    val bust = remember(activeBalance, betAmount, betStepFactor, betStepEnabled, activeCoin, winChance) {
        calculateGreyToBust(
            balance = activeBalance,
            currentBet = betAmount,
            stepFactor = betStepFactor,
            coin = activeCoin,
            winChancePercent = winChance,
            useMultiple = betStepEnabled
        )
    }
    val bustColor = when {
        bust.greyCount <= 3 -> StakeRedLoss
        bust.greyCount <= 7 -> StakeAmberWarn
        else -> StakeGreenWin
    }
    val bustText = if (bust.capped) "500+" else bust.greyCount.toString()
    val balText = if (balanceHidden) "••••" else SupportedCoins.formatAmount(activeBalance, activeCoin)
    val baseText = SupportedCoins.formatAmount(bust.usedBaseBet, activeCoin)
    val gameMultLabel = remember(gameMultiplier) { formatMultCompact(gameMultiplier) }
    val btnMultLabel = remember(betStepFactor) { formatStepButtonLabel(betStepFactor) }
    val riskText = remember(bust.bustRiskPercent) { formatRiskPercent(bust.bustRiskPercent) }

    Column(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    offsetX += dragAmount.x
                    offsetY += dragAmount.y
                }
            }
            .widthIn(min = 276.dp, max = 340.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(StakeCardElevated.copy(alpha = 0.94f))
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(start = 11.dp, end = 4.dp, top = 4.dp, bottom = 7.dp)
            .testTag("grey_streak_alert_pill"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Row 1: Current grey streak / editable threshold | Session max grey streak | Close
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = "Grey Streak Alert",
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )

                Text(
                    text = "Cur",
                    color = StakeTextMuted,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp
                )
                Text(
                    text = "$consecutiveLosses/",
                    color = if (consecutiveLosses > 0) accent else StakeTextPrimary,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )

                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(StakeBgDeep)
                        .border(1.dp, if (isHit) StakeRedLoss else StakeBorder, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    BasicTextField(
                        value = targetText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(2)
                            targetText = clean
                            val parsed = clean.toIntOrNull()
                            if (parsed != null && parsed in 1..99) {
                                onStreakTargetChange(parsed)
                            }
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = StakeTextPrimary,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            fontFeatureSettings = "tnum"
                        ),
                        cursorBrush = SolidColor(StakeTextPrimary),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .testTag("grey_streak_target_input")
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(16.dp)
                        .background(StakeBorder)
                )

                Text(
                    text = "Max",
                    color = StakeTextMuted,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp
                )
                Text(
                    text = maxConsecutiveLosses.toString(),
                    color = if (maxConsecutiveLosses > 0) StakeAmberWarn else StakeTextPrimary,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.testTag("grey_streak_max_value")
                )
            }

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onHideOverlay)
                    .testTag("grey_streak_close_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Hide Grey Streak Alert",
                    tint = StakeTextMuted,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 7.dp)
                .height(1.dp)
                .background(StakeBorder.copy(alpha = 0.65f))
        )

        // Row 2: Fetched selected game multiplier, multiple button factor & current balance
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(StakeSurfaceControl)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "Mult $gameMultLabel",
                        color = StakeTextPrimary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (betStepEnabled) StakeBluePrimary.copy(alpha = 0.18f)
                            else StakeSurfaceControl
                        )
                        .border(
                            0.5.dp,
                            if (betStepEnabled) StakeBluePrimary.copy(alpha = 0.5f)
                            else StakeBorder,
                            RoundedCornerShape(4.dp)
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = if (betStepEnabled) "Btn $btnMultLabel" else "Fixed",
                        color = if (betStepEnabled) StakeBluePrimary else StakeTextSecondary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Text(
                text = "Bal $balText",
                color = StakeTextMuted,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }

        // Row 3: Exact progression & bust risk | Covers / Busts on #___
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${bust.progressionPreview} • Risk $riskText",
                color = StakeTextMuted,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.weight(1f, fill = false)
            )

            Spacer(modifier = Modifier.width(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "Bust in",
                    color = StakeTextSecondary,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.5.sp
                )
                Text(
                    text = if (bust.capped) "500+" else "$bustText (#${bust.bustOnLossNumber})",
                    color = bustColor,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.testTag("grey_streak_bust_value")
                )
            }
        }
    }
}
