package com.example.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.SoundEffectsPlayer
import com.example.data.DisplayCurrency
import com.example.data.ExchangeRates
import com.example.model.CoinInfo
import com.example.model.LossSoundOption
import com.example.model.MultiplierSettings
import com.example.model.StreakSoundOption
import com.example.model.SupportedCoins
import com.example.model.WinSoundOption
import com.example.model.calculateGreyToBust
import com.example.model.formatMultCompact
import com.example.model.formatRiskPercent
import com.example.ui.components.formatStepButtonLabel
import com.example.ui.components.formatUnitRateCompact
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
import java.math.BigDecimal
import kotlin.math.abs

private val DEFAULT_STEP_PRESETS = listOf(
    1.1, 1.2, 1.3, 1.4, 1.5, 1.6, 1.7, 1.8, 1.9, 2.0
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    settings: MultiplierSettings,
    activeCoin: CoinInfo,
    activeBalance: Double = 0.0,
    betAmount: Double = 0.0,
    gameMultiplier: Double = 2.0,
    winChance: Double = 49.5,
    balanceHidden: Boolean = false,
    exchangeRates: ExchangeRates = ExchangeRates(),
    isRefreshingRates: Boolean = false,
    onUpdateDisplayCurrency: (DisplayCurrency) -> Unit = {},
    onRefreshRates: () -> Unit = {},
    onUpdateBetStepFactor: (Double) -> Unit = {},
    onUpdateBetStepEnabled: (Boolean) -> Unit = {},
    hasOverlayPermission: Boolean = true,
    onRequestOverlayPermission: () -> Unit = {},
    onOpenAppInfoSettings: () -> Unit = {},
    onApplySettings: (MultiplierSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current

    var stepFactorText by remember { mutableStateOf(formatCleanDecimal(settings.betStepFactor)) }
    var suggStreakText by remember { mutableStateOf(settings.suggestionStreakTarget.toString()) }
    var stopStreakText by remember { mutableStateOf(settings.stopAutoBetStreakTarget.toString()) }
    var targetProfitText by remember {
        mutableStateOf(
            if (settings.targetProfitAmount > 0.0) formatCleanDecimal(settings.targetProfitAmount) else ""
        )
    }

    // Every change saves immediately (zero Save button, Allow Zero always enabled by default)
    fun patch(transform: (MultiplierSettings) -> MultiplierSettings) {
        onApplySettings(transform(settings).copy(allowZeroBalance = true))
    }

    val activeStepFactor = (stepFactorText.toDoubleOrNull() ?: settings.betStepFactor).coerceIn(1.01, 1000.0)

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
                Text(
                    text = "Bot Settings",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = StakeTextPrimary
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close Settings", tint = StakeTextSecondary)
                }
            }

            // 1. 2× Button Multiple
            SectionCard(
                title = "2× Button Multiple",
                actionLabel = "Reset",
                onActionClick = {
                    stepFactorText = "2"
                    onUpdateBetStepEnabled(true)
                    onUpdateBetStepFactor(2.0)
                }
            ) {
                ToggleRow(
                    label = "Enable 2× Button",
                    checked = settings.betStepEnabled,
                    onCheckedChange = onUpdateBetStepEnabled
                )
                ToggleRow(
                    label = "Show Flat Bet Bust In",
                    checked = settings.showFlatBustIn,
                    onCheckedChange = { enabled -> patch { it.copy(showFlatBustIn = enabled) } }
                )
                Spacer(modifier = Modifier.height(6.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (settings.betStepEnabled) 1f else 0.42f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        SheetInputField(
                            label = "Custom Multiple",
                            value = stepFactorText,
                            onValueChange = { raw ->
                                if (!settings.betStepEnabled) return@SheetInputField
                                val clean = filterDecimalInput(raw)
                                stepFactorText = clean
                                val parsed = clean.toDoubleOrNull()
                                if (parsed != null && parsed in 1.01..1000.0) {
                                    onUpdateBetStepFactor(parsed)
                                }
                            },
                            placeholder = "2",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_step_factor_input")
                        )

                        Row(
                            modifier = Modifier
                                .height(42.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(StakeSurfaceControl)
                                .border(1.dp, StakeBorder, RoundedCornerShape(6.dp)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(38.dp)
                                    .height(42.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "½",
                                    color = StakeTextSecondary,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(20.dp)
                                    .background(StakeBgDeep)
                            )
                            Box(
                                modifier = Modifier
                                    .widthIn(min = 46.dp)
                                    .height(42.dp)
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (settings.betStepEnabled) formatStepButtonLabel(activeStepFactor) else "Off",
                                    color = if (settings.betStepEnabled) StakeBluePrimary else StakeTextMuted,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (settings.betStepEnabled) 13.5.sp else 11.5.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DEFAULT_STEP_PRESETS.forEach { preset ->
                            val selected = settings.betStepEnabled && abs(activeStepFactor - preset) < 0.001
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) StakeBluePrimary else StakeSurfaceControl)
                                    .border(
                                        1.dp,
                                        if (selected) StakeBluePrimary else StakeBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable(enabled = settings.betStepEnabled) {
                                        stepFactorText = formatCleanDecimal(preset)
                                        onUpdateBetStepFactor(preset)
                                    }
                                    .padding(horizontal = 11.dp, vertical = 7.dp)
                                    .testTag("step_preset_${formatCleanDecimal(preset)}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = formatStepButtonLabel(preset),
                                    color = if (selected) Color.White else StakeTextPrimary,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Live Bal Bust readout fetching balance, selected game multiplier, and multiple button (or fixed bet if disabled)
                val bustEstimate = remember(activeBalance, betAmount, activeStepFactor, settings.betStepEnabled, activeCoin, winChance) {
                    calculateGreyToBust(
                        balance = activeBalance,
                        currentBet = betAmount,
                        stepFactor = activeStepFactor,
                        coin = activeCoin,
                        winChancePercent = winChance,
                        useMultiple = settings.betStepEnabled
                    )
                }
                val flatBustEstimate = remember(activeBalance, betAmount, activeCoin, winChance) {
                    calculateGreyToBust(
                        balance = activeBalance,
                        currentBet = betAmount,
                        stepFactor = 1.01,
                        coin = activeCoin,
                        winChancePercent = winChance,
                        useMultiple = false
                    )
                }
                val bustAccent = when {
                    bustEstimate.greyCount <= 3 -> StakeRedLoss
                    bustEstimate.greyCount <= 7 -> StakeAmberWarn
                    else -> StakeGreenWin
                }
                val flatBustAccent = when {
                    flatBustEstimate.greyCount <= 3 -> StakeRedLoss
                    flatBustEstimate.greyCount <= 7 -> StakeAmberWarn
                    else -> StakeGreenWin
                }
                val bustCountText = if (bustEstimate.capped) "500+" else bustEstimate.greyCount.toString()
                val flatBustCountText = if (flatBustEstimate.capped) "500+" else flatBustEstimate.greyCount.toString()
                val balLabel = if (balanceHidden) "••••" else SupportedCoins.formatAmount(activeBalance, activeCoin)
                val baseLabel = SupportedCoins.formatAmount(bustEstimate.usedBaseBet, activeCoin)
                val gameMultLabel = remember(gameMultiplier) { formatMultCompact(gameMultiplier) }
                val btnMultLabel = remember(activeStepFactor) { formatStepButtonLabel(activeStepFactor) }
                val riskLabel = remember(bustEstimate.bustRiskPercent) { formatRiskPercent(bustEstimate.bustRiskPercent) }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(StakeCardElevated)
                        .border(1.dp, StakeBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("settings_bal_bust_card"),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "Bal Bust",
                                color = StakeTextSecondary,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp
                            )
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
                                        if (settings.betStepEnabled) StakeBluePrimary.copy(alpha = 0.18f)
                                        else StakeSurfaceControl
                                    )
                                    .border(
                                        0.5.dp,
                                        if (settings.betStepEnabled) StakeBluePrimary.copy(alpha = 0.5f)
                                        else StakeBorder,
                                        RoundedCornerShape(4.dp)
                                    )
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = if (settings.betStepEnabled) "Btn $btnMultLabel" else "Fixed",
                                    color = if (settings.betStepEnabled) StakeBluePrimary else StakeTextSecondary,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Bal: $balLabel",
                            color = StakeTextMuted,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${bustEstimate.progressionPreview} • Risk $riskLabel",
                            color = StakeTextMuted,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Covers",
                                color = StakeTextSecondary,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp
                            )
                            Text(
                                text = if (bustEstimate.capped) "500+ grey" else "$bustCountText (bust #${bustEstimate.bustOnLossNumber})",
                                color = bustAccent,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                modifier = Modifier.testTag("settings_bal_bust_value")
                            )
                        }
                    }
                    if (settings.betStepEnabled && settings.showFlatBustIn) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Flat bet bust in",
                                color = StakeTextMuted,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 10.5.sp
                            )
                            Text(
                                text = if (flatBustEstimate.capped) "500+ grey" else "$flatBustCountText (bust #${flatBustEstimate.bustOnLossNumber})",
                                color = flatBustAccent,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                modifier = Modifier.testTag("settings_flat_bust_value")
                            )
                        }
                    }
                }
            }

            // 2. Display Currency (INR / USDT / USD converted coin values & fiat betting)
            SectionCard(title = "Display Currency (INR / USDT / USD)") {
                SoundChoiceRow(
                    label = "Show Coin Values & Bet In",
                    options = DisplayCurrency.entries.map { it to it.label },
                    selected = settings.displayCurrency,
                    activeColor = StakeBluePrimary,
                    testTagPrefix = "settings_display_currency",
                    onSelect = onUpdateDisplayCurrency
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val summaryText = remember(exchangeRates, settings.displayCurrency, isRefreshingRates) {
                        val target = if (settings.displayCurrency == DisplayCurrency.OFF) DisplayCurrency.INR else settings.displayCurrency
                        val usdcRate = exchangeRates.ratePerCoin(SupportedCoins.USDC, target)
                        val btcRate = exchangeRates.ratePerCoin(SupportedCoins.BTC, target)
                        when {
                            isRefreshingRates && !exchangeRates.hasRates -> "Fetching live rates..."
                            usdcRate != null && btcRate != null -> {
                                if (target == DisplayCurrency.USDT) {
                                    "1 BTC = ${formatUnitRateCompact(btcRate, target)} • 1 USD = ₹${String.format(java.util.Locale.US, "%.2f", exchangeRates.usdToInr)}"
                                } else {
                                    "1 USDC = ${formatUnitRateCompact(usdcRate, target)} • 1 BTC = ${formatUnitRateCompact(btcRate, target)}"
                                }
                            }
                            else -> "Rates unavailable — tap refresh"
                        }
                    }
                    Text(
                        text = summaryText,
                        color = StakeTextMuted,
                        fontFamily = InterFontFamily,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onRefreshRates,
                        enabled = !isRefreshingRates,
                        modifier = Modifier.testTag("settings_refresh_rates_button")
                    ) {
                        if (isRefreshingRates) {
                            CircularProgressIndicator(
                                color = StakeBluePrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh Live Exchange Rates",
                                tint = StakeTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // 3. Grey Streak Alert (in-app vibration & sound, no notification)
            SectionCard(title = "Grey Streak Alert") {
                SheetInputField(
                    label = "Alert From Grey Loss Streak",
                    value = suggStreakText,
                    onValueChange = { raw ->
                        val clean = raw.filter { it.isDigit() }.take(2)
                        suggStreakText = clean
                        val parsed = clean.toIntOrNull()
                        if (parsed != null && parsed in 1..99) {
                            patch { it.copy(suggestionStreakTarget = parsed) }
                        }
                    },
                    keyboardType = KeyboardType.Number,
                    placeholder = "5",
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_streak_input")
                )
                Spacer(modifier = Modifier.height(6.dp))
                val t = settings.suggestionStreakTarget
                ToggleRow(
                    label = "Vibrate on Every Loss (≥ $t)",
                    checked = settings.streakVibrationEnabled
                ) { checked ->
                    patch { it.copy(streakVibrationEnabled = checked) }
                    if (checked) SoundEffectsPlayer.triggerStreakVibration(context)
                }
                Text(
                    text = "Vibrates & plays streak sound on losses $t, ${t + 1}, ${t + 2}…",
                    color = StakeTextMuted,
                    fontFamily = InterFontFamily,
                    fontSize = 10.5.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    label = "Stop AutoBet on Grey Streak",
                    checked = settings.stopAutoBetOnStreakEnabled,
                    onCheckedChange = { checked ->
                        patch { it.copy(stopAutoBetOnStreakEnabled = checked) }
                    }
                )
                if (settings.stopAutoBetOnStreakEnabled) {
                    Spacer(modifier = Modifier.height(4.dp))
                    SheetInputField(
                        label = "Stop AutoBet After Grey Losses",
                        value = stopStreakText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(2)
                            stopStreakText = clean
                            val parsed = clean.toIntOrNull()
                            if (parsed != null && parsed in 1..99) {
                                patch { it.copy(stopAutoBetStreakTarget = parsed) }
                            }
                        },
                        keyboardType = KeyboardType.Number,
                        placeholder = "5",
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_stop_streak_input")
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Stops AutoBet silently after ${settings.stopAutoBetStreakTarget} consecutive grey losses.",
                        color = StakeTextMuted,
                        fontFamily = InterFontFamily,
                        fontSize = 10.5.sp
                    )
                }
            }

            // 4. Sounds (choose distinct Green win, Grey loss, and Streak alert tones)
            SectionCard(title = "Sounds") {
                SoundChoiceRow(
                    label = "Green (Win) Sound",
                    options = WinSoundOption.entries.map { it to it.label },
                    selected = settings.winSound,
                    activeColor = StakeGreenWin,
                    testTagPrefix = "sound_win",
                    onSelect = { opt ->
                        patch { it.copy(winSound = opt) }
                        SoundEffectsPlayer.playWin(opt, maxOf(settings.soundVolume, 0.75f))
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                SoundChoiceRow(
                    label = "Grey (Loss) Sound",
                    options = LossSoundOption.entries.map { it to it.label },
                    selected = settings.lossSound,
                    activeColor = StakeTextSecondary,
                    testTagPrefix = "sound_loss",
                    onSelect = { opt ->
                        patch { it.copy(lossSound = opt) }
                        SoundEffectsPlayer.playLoss(opt, maxOf(settings.soundVolume, 0.75f))
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                SoundChoiceRow(
                    label = "Streak Alert Sound",
                    options = StreakSoundOption.entries.map { it to it.label },
                    selected = settings.streakSound,
                    activeColor = StakeRedLoss,
                    testTagPrefix = "sound_streak",
                    onSelect = { opt ->
                        patch { it.copy(streakSound = opt) }
                        SoundEffectsPlayer.playStreakAlert(opt, maxOf(settings.soundVolume, 0.85f))
                    }
                )
            }

            // 5. Notifications (separate toggles for status bar S logo icon & live AutoBet panel)
            SectionCard(title = "Live AutoBet Notification") {
                ToggleRow("Show Status Bar Icon", settings.notifStatusIconEnabled) { checked ->
                    patch { it.copy(notifStatusIconEnabled = checked) }
                }
                ToggleRow("Show Notification Panel", settings.notifPanelEnabled) { checked ->
                    patch { it.copy(notifPanelEnabled = checked) }
                }
            }

            // 5.5 Main Screen Controls (dual side-by-side Bet & Start Auto buttons like floating window)
            SectionCard(title = "Main Screen Controls") {
                ToggleRow(
                    label = "Bet & Start Auto Buttons (Side by Side)",
                    checked = settings.dualBetButtonsInMain,
                    modifier = Modifier.testTag("settings_dual_bet_buttons_toggle")
                ) { checked ->
                    patch { it.copy(dualBetButtonsInMain = checked) }
                }
                Text(
                    text = "Shows equal-size Bet and Start Auto buttons side by side in the main screen, just like the floating window.",
                    color = StakeTextMuted,
                    fontFamily = InterFontFamily,
                    fontSize = 10.5.sp
                )
            }

            // 5.6 Target Profit (shows displayed profit minus set amount in all stats)
            val targetUnitLabel = if (
                settings.displayCurrency != DisplayCurrency.OFF &&
                !activeCoin.code.equals(settings.displayCurrency.code, ignoreCase = true)
            ) {
                settings.displayCurrency.code
            } else {
                activeCoin.code
            }
            SectionCard(
                title = "Target Profit",
                actionLabel = if (settings.targetProfitAmount > 0.0 || settings.targetProfitEnabled) "Reset" else null,
                onActionClick = {
                    targetProfitText = ""
                    patch { it.copy(targetProfitEnabled = false, targetProfitAmount = 0.0) }
                }
            ) {
                ToggleRow(
                    label = "Enable Target Profit",
                    checked = settings.targetProfitEnabled,
                    modifier = Modifier.testTag("settings_target_profit_toggle")
                ) { checked ->
                    patch { it.copy(targetProfitEnabled = checked) }
                }
                Spacer(modifier = Modifier.height(6.dp))
                SheetInputField(
                    label = "Set Amount ($targetUnitLabel)",
                    value = targetProfitText,
                    onValueChange = { raw ->
                        val filtered = raw.filter { it.isDigit() || it == '.' }
                        val dotIdx = filtered.indexOf('.')
                        val clean = if (dotIdx >= 0) {
                            filtered.substring(0, dotIdx + 1) +
                                filtered.substring(dotIdx + 1).replace(".", "").take(8)
                        } else {
                            filtered
                        }
                        targetProfitText = clean
                        val parsed = clean.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                        patch {
                            it.copy(
                                targetProfitAmount = parsed,
                                targetProfitEnabled = if (parsed > 0.0) it.targetProfitEnabled || clean.isNotEmpty() else false
                            )
                        }
                    },
                    keyboardType = KeyboardType.Decimal,
                    placeholder = "0.00",
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_target_profit_input")
                )
                Spacer(modifier = Modifier.height(6.dp))
                val previewOffset = if (settings.targetProfitEnabled && settings.targetProfitAmount > 0.0) {
                    settings.targetProfitAmount
                } else {
                    0.0
                }
                val previewText = if (targetUnitLabel != activeCoin.code) {
                    val dc = DisplayCurrency.fromCode(targetUnitLabel)
                    com.example.data.formatSignedDisplayAmount(-previewOffset, dc, includePlus = true)
                } else {
                    SupportedCoins.formatProfit(-previewOffset, activeCoin, includePlus = true)
                }
                Text(
                    text = if (previewOffset > 0.0) {
                        "Starts all stats profit at $previewText until earned (does not change real balance)."
                    } else {
                        "Set an amount to show profit in minus set amount across main stats, popout, floating window, icon, and notification."
                    },
                    color = if (previewOffset > 0.0) StakeRedLoss else StakeTextMuted,
                    fontFamily = InterFontFamily,
                    fontSize = 10.5.sp
                )
            }

            // 6. Small Window (floating mini window & auto-switch on Back / leaving app)
            SectionCard(title = "Small Window") {
                ToggleRow(
                    label = "Small Window on Back",
                    checked = settings.smallWindowOnBack,
                    modifier = Modifier.testTag("settings_small_window_on_back_toggle")
                ) { checked ->
                    patch { it.copy(smallWindowOnBack = checked) }
                    if (checked && !hasOverlayPermission) {
                        onRequestOverlayPermission()
                    }
                }
                Text(
                    text = "Automatically switches to the floating small window when you press Back or leave the app.",
                    color = StakeTextMuted,
                    fontFamily = InterFontFamily,
                    fontSize = 10.5.sp
                )
                ToggleRow(
                    label = "Reset Stats Button in Floating",
                    checked = settings.floatingResetStatsEnabled,
                    modifier = Modifier.testTag("settings_floating_reset_toggle")
                ) { checked ->
                    patch { it.copy(floatingResetStatsEnabled = checked) }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Floating Icon Info",
                    color = StakeTextSecondary,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp
                )
                ToggleRow(
                    label = "Show W/L",
                    checked = settings.floatingIconShowWL,
                    modifier = Modifier.testTag("settings_icon_wl_toggle")
                ) { checked ->
                    patch { it.copy(floatingIconShowWL = checked) }
                }
                ToggleRow(
                    label = "Show Bet / Profit",
                    checked = settings.floatingIconShowBetProfit,
                    modifier = Modifier.testTag("settings_icon_bet_profit_toggle")
                ) { checked ->
                    patch { it.copy(floatingIconShowBetProfit = checked) }
                }
                ToggleRow(
                    label = "Show Balance",
                    checked = settings.floatingIconShowBalance,
                    modifier = Modifier.testTag("settings_icon_balance_toggle")
                ) { checked ->
                    patch { it.copy(floatingIconShowBalance = checked) }
                }
                ToggleRow(
                    label = "Hide Floating Window in Screenshots",
                    checked = settings.floatingHideInScreenshots,
                    modifier = Modifier.testTag("settings_hide_screenshot_toggle")
                ) { checked ->
                    patch { it.copy(floatingHideInScreenshots = checked) }
                }
                Text(
                    text = "Keeps screenshots allowed in other apps (e.g., OneDrive) while hiding the Stake logo/window. Turn off if your phone blocks screenshots with overlays.",
                    color = StakeTextMuted,
                    fontFamily = InterFontFamily,
                    fontSize = 10.5.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(StakeSurfaceControl)
                        .border(1.dp, StakeBorder, RoundedCornerShape(8.dp))
                        .clickable(onClick = onRequestOverlayPermission)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("settings_overlay_permission_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Display Over Other Apps",
                        color = StakeTextPrimary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp
                    )
                    Text(
                        text = if (hasOverlayPermission) "Allowed" else "Tap to Allow",
                        color = if (hasOverlayPermission) StakeGreenWin else StakeBluePrimary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp
                    )
                }
                if (!hasOverlayPermission) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(StakeCardElevated)
                            .border(1.dp, StakeBorder, RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenAppInfoSettings)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("settings_restricted_help_row"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Blocked as \"Restricted setting\"? Tap App Info → ⋮ → Allow restricted settings.",
                            color = StakeTextMuted,
                            fontFamily = InterFontFamily,
                            fontSize = 10.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "App Info",
                            color = StakeBluePrimary,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> SoundChoiceRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    activeColor: Color,
    testTagPrefix: String,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            color = StakeTextSecondary,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.5.sp
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { (value, text) ->
                val isSelected = value == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) activeColor.copy(alpha = 0.22f) else StakeSurfaceControl)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) activeColor else StakeBorder,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelect(value) }
                        .padding(horizontal = 6.dp, vertical = 7.dp)
                        .testTag("${testTagPrefix}_${text.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = text,
                        color = if (isSelected) StakeTextPrimary else StakeTextSecondary,
                        fontFamily = InterFontFamily,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 11.5.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun filterDecimalInput(raw: String): String {
    val sb = StringBuilder()
    var seenDot = false
    for (c in raw) {
        if (c.isDigit()) {
            sb.append(c)
        } else if (c == '.' && !seenDot) {
            seenDot = true
            sb.append(c)
        }
    }
    return sb.toString()
}

private fun formatCleanDecimal(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        runCatching {
            BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
        }.getOrElse { value.toString() }
    }
}

@Composable
fun SectionCard(
    title: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(StakeBgDeep)
            .border(1.dp, StakeBorder, RoundedCornerShape(10.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = StakeTextSecondary,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp
            )
            if (actionLabel != null && onActionClick != null) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(StakeSurfaceControl)
                        .clickable(onClick = onActionClick)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = actionLabel,
                        color = StakeTextPrimary,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    )
                }
            }
        }
        content()
    }
}

@Composable
fun SheetInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Decimal,
    placeholder: String = ""
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            color = StakeTextMuted,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            modifier = Modifier.padding(bottom = 3.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(StakeCardElevated)
                .border(1.dp, StakeBorder, RoundedCornerShape(6.dp))
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                Text(placeholder, color = StakeTextMuted, fontSize = 13.5.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = StakeTextPrimary,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp
                ),
                cursorBrush = SolidColor(StakeTextPrimary),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = StakeTextPrimary,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = StakeBluePrimary,
                uncheckedTrackColor = StakeSurfaceControl
            )
        )
    }
}
