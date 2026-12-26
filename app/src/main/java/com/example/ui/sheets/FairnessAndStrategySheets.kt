package com.example.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DisplayCurrency
import com.example.data.ExchangeRates
import com.example.data.formatDisplayAmount
import com.example.model.adjustedProfitHistory
import com.example.data.formatSignedDisplayAmount
import com.example.model.AutoBetConfig
import com.example.model.BotStrategy
import com.example.model.CoinInfo
import com.example.model.SupportedCoins
import com.example.ui.components.ProfitAreaChart
import com.example.ui.theme.InterFontFamily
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
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StrategyBottomSheet(
    autoConfig: AutoBetConfig,
    onSelectStrategy: (BotStrategy) -> Unit,
    onUpdateConfig: (AutoBetConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var onWinInc by remember { mutableStateOf(autoConfig.onWinIncrease) }
    var onWinPct by remember { mutableStateOf(autoConfig.onWinPercent.toString()) }
    var onLossInc by remember { mutableStateOf(autoConfig.onLossIncrease) }
    var onLossPct by remember { mutableStateOf(autoConfig.onLossPercent.toString()) }
    var stopProfit by remember { mutableStateOf(autoConfig.stopOnProfit.toString()) }
    var stopLoss by remember { mutableStateOf(autoConfig.stopOnLoss.toString()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StakeCardElevated,
        contentColor = StakeTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Advanced", fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = StakeTextSecondary)
                }
            }

            SectionCard(title = "On Win") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (onWinInc) "Increase by %" else "Reset",
                        fontSize = 13.sp,
                        color = StakeTextPrimary
                    )
                    Switch(
                        checked = onWinInc,
                        onCheckedChange = { onWinInc = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = StakeBluePrimary, uncheckedTrackColor = StakeSurfaceControl)
                    )
                }
                if (onWinInc) {
                    SheetInputField(
                        label = "Increase by (%)",
                        value = onWinPct,
                        onValueChange = { onWinPct = it.filter { c -> c.isDigit() || c == '.' } }
                    )
                }
            }

            SectionCard(title = "On Loss") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (onLossInc) "Increase by %" else "Reset",
                        fontSize = 13.sp,
                        color = StakeTextPrimary
                    )
                    Switch(
                        checked = onLossInc,
                        onCheckedChange = { onLossInc = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = StakeBluePrimary, uncheckedTrackColor = StakeSurfaceControl)
                    )
                }
                if (onLossInc) {
                    SheetInputField(
                        label = "Increase by (%)",
                        value = onLossPct,
                        onValueChange = { onLossPct = it.filter { c -> c.isDigit() || c == '.' } }
                    )
                }
            }

            SectionCard(title = "Stop Limits") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetInputField(
                        label = "Stop on Profit",
                        value = stopProfit,
                        onValueChange = { stopProfit = it.filter { c -> c.isDigit() || c == '.' } },
                        modifier = Modifier.weight(1f)
                    )
                    SheetInputField(
                        label = "Stop on Loss",
                        value = stopLoss,
                        onValueChange = { stopLoss = it.filter { c -> c.isDigit() || c == '.' } },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Button(
                onClick = {
                    onUpdateConfig(
                        autoConfig.copy(
                            advancedEnabled = true,
                            strategy = BotStrategy.CUSTOM,
                            onWinIncrease = onWinInc,
                            onWinPercent = onWinPct.toDoubleOrNull() ?: 0.0,
                            onLossIncrease = onLossInc,
                            onLossPercent = onLossPct.toDoubleOrNull() ?: 100.0,
                            stopOnProfit = stopProfit.toDoubleOrNull() ?: 0.0,
                            stopOnLoss = stopLoss.toDoubleOrNull() ?: 0.0,
                            switchConditionEveryNLosses = 0,
                            maxConsecutiveLosses = autoConfig.maxConsecutiveLosses
                        )
                    )
                    onDismiss()
                },
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StakeBluePrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                Text("Save", fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsPopoutSheet(
    activeCoin: CoinInfo,
    profitHistory: List<Double>,
    sessionProfit: Double,
    sessionWagered: Double,
    sessionWins: Int,
    sessionLosses: Int,
    onResetStats: () -> Unit,
    onDismiss: () -> Unit,
    displayCurrency: DisplayCurrency = DisplayCurrency.OFF,
    exchangeRates: ExchangeRates = ExchangeRates(),
    targetProfitOffset: Double = 0.0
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StakeCardElevated,
        contentColor = StakeTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Live Session Stats", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = StakeTextSecondary)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(StakeBgDeep)
                    .padding(12.dp)
            ) {
                ProfitAreaChart(
                    values = displayProfitHistory,
                    isPositive = displayProfitPositive,
                    modifier = Modifier.fillMaxWidth().height(166.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Profit", color = StakeTextSecondary, fontSize = 12.sp)
                    Text(
                        displayProfitText,
                        color = if (displayProfitPositive) StakeGreenWin else StakeRedLoss,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    )
                }
                Column {
                    Text("Wagered", color = StakeTextSecondary, fontSize = 12.sp)
                    Text(
                        displayWageredText,
                        color = StakeTextPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    )
                }
                Column {
                    Text("Wins", color = StakeTextSecondary, fontSize = 12.sp)
                    Text(sessionWins.toString(), color = StakeGreenWin, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                }
                Column {
                    Text("Losses", color = StakeTextSecondary, fontSize = 12.sp)
                    Text(sessionLosses.toString(), color = StakeRedLoss, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                }
            }

            Button(
                onClick = onResetStats,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StakeSurfaceControl),
                modifier = Modifier.fillMaxWidth().height(44.dp)
            ) {
                Text("Reset Session Stats", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsBottomSheet(
    notifications: List<String>,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StakeCardElevated,
        contentColor = StakeTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Notifications", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            notifications.forEach { msg ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(StakeBgDeep)
                        .border(1.dp, StakeBorder, RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Text(msg, color = StakeTextSecondary, fontSize = 13.sp, fontFamily = InterFontFamily)
                }
            }
        }
    }
}
