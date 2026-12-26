package com.example.model

import com.example.data.DisplayCurrency
import com.example.data.ExchangeRates

enum class BetMode {
    MANUAL,
    AUTO
}

enum class RollCondition(val apiValue: String, val label: String) {
    OVER("above", "Roll Over"),
    UNDER("below", "Roll Under");

    fun toggle(): RollCondition = if (this == OVER) UNDER else OVER
}

enum class BotStrategy(val displayName: String, val summary: String) {
    FLAT("Flat Bet", "Keep bet amount unchanged on every roll"),
    MARTINGALE("Martingale", "Multiply bet on loss, reset on win"),
    ANTI_MARTINGALE("Anti-Martingale (Paroli)", "Multiply bet on win, reset on loss"),
    DALEMBERT("D'Alembert", "Add 1 base unit on loss, subtract 1 on win"),
    FIBONACCI("Fibonacci", "Step up sequence on loss, down 2 on win"),
    CUSTOM("Custom Rules", "Use your edited On Win / On Loss percentages")
}

data class RollResult(
    val id: String,
    val roll: Double,          // 0.00 to 100.00
    val target: Double,
    val condition: RollCondition,
    val multiplier: Double,
    val amount: Double,
    val profit: Double,
    val isWin: Boolean,
    val coinCode: String,
    val nonce: Long = 0L,
    val isLiveApi: Boolean = true,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class SuggestionMode(val label: String) {
    DOUBLE_ON_LOSS("Double"),
    SELECTED_FIXED("Selected")
}

enum class WinSoundOption(val label: String) {
    CHIME("Chime"),
    BELL("Bell"),
    COIN("Coin"),
    NONE("Off")
}

enum class LossSoundOption(val label: String) {
    THUD("Thud"),
    DROP("Drop"),
    BUZZ("Buzz"),
    NONE("Off")
}

enum class StreakSoundOption(val label: String) {
    ALARM("Alarm"),
    SIREN("Siren"),
    BEEP("Beep"),
    NONE("Off")
}

data class MultiplierSettings(
    val houseEdgePercent: Double = 1.0,        // Default 1.00% edge
    val customMultiplierOverride: Boolean = false,
    val lockedMultiplier: Double = 2.0000,     // Editable multiplier override from Settings
    val betStepEnabled: Boolean = true,        // Enable/disable 2× step button & multiple bust calc
    val betStepFactor: Double = 2.0,           // Factor for ½ / 2× buttons (editable in Settings!)
    val quickPresets: List<Double> = listOf(1.25, 1.5, 2.0, 3.0, 5.0, 10.0),
    val instantBet: Boolean = false,
    val animationsEnabled: Boolean = true,
    val betDelayMs: Long = 180L,
    val showLiveStats: Boolean = true,
    val maxBetLimit: Double = 0.0,             // 0 = disabled
    val allowZeroBalance: Boolean = true,      // Allow rolling even at 0.00 balance
    val suggestionEnabled: Boolean = false,    // Suggestion panel (hidden by default; toggle via Suggest icon)
    val suggestionStreakTarget: Int = 5,       // Editable __ streak loss threshold
    val suggestionBaseBet: Double = 0.01,      // Base bet for bust/double math (default 0.01)
    val suggestionMode: SuggestionMode = SuggestionMode.DOUBLE_ON_LOSS,
    val suggestionSelectedMult: Double = 2.0,  // Selected multiplier for bust/fix helper
    val suggestionAutoFixOnBust: Boolean = false,
    val soundVolume: Float = 0.0f,             // 0.0 = muted (blue thumb at left), 0..1
    val winSound: WinSoundOption = WinSoundOption.CHIME,
    val lossSound: LossSoundOption = LossSoundOption.THUD,
    val streakSound: StreakSoundOption = StreakSoundOption.ALARM,
    val streakVibrationEnabled: Boolean = true, // Vibrate on every loss >= target (e.g. 5, 6, 7...)
    val stopAutoBetOnStreakEnabled: Boolean = false, // Stop AutoBet when grey streak hits target
    val stopAutoBetStreakTarget: Int = 5,       // Grey loss count at which AutoBet stops
    val hotkeysEnabled: Boolean = false,
    val maxBetEnabled: Boolean = false,
    val notifStatusIconEnabled: Boolean = true, // Small circular S icon beside clock
    val notifPanelEnabled: Boolean = true,      // Ongoing AutoBet notification panel & lock screen card
    val showFlatBustIn: Boolean = true,         // Show Flat Bet Bust In beside BUST in header & Bal Bust card
    val displayCurrency: DisplayCurrency = DisplayCurrency.INR, // Convert coin balances & bet box to INR/USDT/USD
    val smallWindowOnBack: Boolean = false,     // Switch to floating small window when leaving/backing out of app
    val floatingResetStatsEnabled: Boolean = true,  // Show Reset Stats button in floating window
    val floatingIconShowWL: Boolean = true,         // Show W/L inside minimized floating icon
    val floatingIconShowBetProfit: Boolean = true,  // Show Bet / Profit inside minimized floating icon
    val floatingIconShowBalance: Boolean = true,    // Show Balance inside minimized floating icon
    val floatingHideInScreenshots: Boolean = true,  // Exclude floating overlay from screenshots (FLAG_SECURE)
    val dualBetButtonsInMain: Boolean = false,      // Show side-by-side Bet & Start Auto buttons in main screen
    val targetProfitEnabled: Boolean = false,       // Display profit offset by -targetProfitAmount in all stats
    val targetProfitAmount: Double = 0.0            // Target profit amount (shown as minus until earned)
)

/**
 * Returns the Target Profit offset to subtract from displayed profit values in the active
 * display unit (display currency when conversion is active, otherwise the active coin).
 */
fun MultiplierSettings.effectiveTargetProfitOffset(): Double =
    if (targetProfitEnabled && targetProfitAmount.isFinite() && targetProfitAmount > 0.0) {
        targetProfitAmount
    } else {
        0.0
    }

/**
 * Returns a profit history series shifted by `-targetOffset` (and scaled by [displayScale]
 * when converting coin profit values to the active display currency).
 */
fun adjustedProfitHistory(
    rawHistory: List<Double>,
    targetOffset: Double,
    displayScale: Double = 1.0
): List<Double> {
    if (targetOffset == 0.0 && displayScale == 1.0) return rawHistory
    if (rawHistory.isEmpty()) return listOf(-targetOffset)
    return rawHistory.map { it * displayScale - targetOffset }
}

data class AutoBetConfig(
    val numberOfBets: Int = 0,                 // 0 = infinite
    val advancedEnabled: Boolean = false,
    val strategy: BotStrategy = BotStrategy.CUSTOM,
    val onWinIncrease: Boolean = false,
    val onWinPercent: Double = 0.0,
    val onLossIncrease: Boolean = true,
    val onLossPercent: Double = 100.0,         // +100% = 2× Martingale
    val stopOnProfit: Double = 0.0,
    val stopOnLoss: Double = 0.0,
    val switchConditionEveryNLosses: Int = 0,  // 0 = disabled
    val resetOnProfitStep: Boolean = true,
    val maxConsecutiveLosses: Int = 0          // 0 = disabled
)

data class StakeApiConfig(
    val apiToken: String = "",
    val mirrorDomain: String = "stake.com",
    val isLiveMode: Boolean = false,
    val isConnected: Boolean = false,
    val username: String = "",
    val lastError: String? = null,
    val isConnecting: Boolean = false
)

val STAKE_MIRRORS = listOf(
    "stake.com",
    "stake.bet",
    "stake.games",
    "stake.ac",
    "stake.mba",
    "stake.jp",
    "stake.pet",
    "stake.bz",
    "stake.ceo"
)

data class DiceUiState(
    val activeCoin: CoinInfo = SupportedCoins.INR,
    val balances: Map<String, Double> = SupportedCoins.all.associate { it.code to 0.0 },
    val betMode: BetMode = BetMode.MANUAL,
    val rollCondition: RollCondition = RollCondition.OVER,
    val target: Double = 50.50,
    val multiplier: Double = 2.0000,
    val winChance: Double = 49.5000,
    val multiplierText: String = "2.0000",
    val targetText: String = "50.50",
    val winChanceText: String = "49.5000",
    val betAmount: Double = 0.03,
    val betAmountText: String = "0.03",
    val lastRoll: RollResult? = null,
    val recentRolls: List<RollResult> = emptyList(),
    val profitHistory: List<Double> = listOf(0.0),
    val sessionProfit: Double = 0.0,
    val sessionWagered: Double = 0.0,
    val sessionWins: Int = 0,
    val sessionLosses: Int = 0,
    val isRolling: Boolean = false,
    val isAutoRunning: Boolean = false,
    val autoBetsRemaining: Int = 0,
    val consecutiveLosses: Int = 0,
    val maxConsecutiveLosses: Int = 0,
    val bustAlertText: String? = null,
    val statsExpanded: Boolean = true,
    val statsPinned: Boolean = false,
    val statsVisible: Boolean = true,
    val settings: MultiplierSettings = MultiplierSettings(),
    val autoConfig: AutoBetConfig = AutoBetConfig(),
    val apiConfig: StakeApiConfig = StakeApiConfig(),
    val statusBanner: String? = null,
    val notifications: List<String> = emptyList(),
    // Active sheet/dialog/dropdown state
    val showCoinDropdown: Boolean = false,
    val showWalletSheet: Boolean = false,
    val showSettingsMenu: Boolean = false,
    val showSettingsSheet: Boolean = false,
    val showGameInfoDialog: Boolean = false,
    val showHotkeysDialog: Boolean = false,
    val showMaxBetDialog: Boolean = false,
    val showApiLoginSheet: Boolean = false,
    val showStrategySheet: Boolean = false,
    val showNotificationsSheet: Boolean = false,
    val showStatsPopout: Boolean = false,
    val balanceHidden: Boolean = false,
    val exchangeRates: ExchangeRates = ExchangeRates(),
    val isRefreshingRates: Boolean = false,
    val betFiatText: String = "",
    val isEditingFiatBet: Boolean = false
) {
    val activeBalance: Double
        get() = balances[activeCoin.code] ?: 0.0

    val profitOnWin: Double
        get() = betAmount * (multiplier - 1.0).coerceAtLeast(0.0)
}

data class BustEstimate(
    val greyCount: Int,
    val usedBaseBet: Double,
    val isFallbackBase: Boolean,
    val bustRiskPercent: Double = 0.0,
    val capped: Boolean = false,
    val nextBetAfterFirstLoss: Double = 0.0,
    val totalRisked: Double = 0.0,
    val bustOnLossNumber: Int = 1,
    val progressionPreview: String = ""
)

/**
 * Simulates consecutive grey losses using exact BigDecimal coin-rounded bet progression
 * for the selected step multiple (matching DiceViewModel.doubleBet()).
 * Example: bal=0.03, bet=0.01, 2× -> step 1: 0.01 (rem 0.02), step 2: 0.02 (rem 0.00),
 * next bet 0.04 exceeds balance -> covers 2 losses, busts on loss #3.
 * Also computes the streak bust probability from the live game win chance.
 */
fun calculateGreyToBust(
    balance: Double,
    currentBet: Double,
    stepFactor: Double,
    coin: CoinInfo,
    winChancePercent: Double = 49.5,
    useMultiple: Boolean = true
): BustEstimate {
    val scale = coin.decimals.coerceIn(0, 12)
    val unitBd = java.math.BigDecimal.ONE.movePointLeft(scale)
    val isFallback = currentBet <= 0.0
    val safeFactorBd = java.math.BigDecimal.valueOf(stepFactor.coerceIn(1.01, 1000.0))

    fun roundCoinBd(v: java.math.BigDecimal): java.math.BigDecimal =
        v.setScale(scale, java.math.RoundingMode.HALF_UP)

    fun formatStepBd(v: java.math.BigDecimal): String =
        roundCoinBd(v).stripTrailingZeros().let {
            if (it.compareTo(java.math.BigDecimal.ZERO) == 0) "0" else it.toPlainString()
        }

    val startBetBd = if (isFallback) unitBd else roundCoinBd(java.math.BigDecimal.valueOf(currentBet.coerceAtLeast(0.0)))
    val balanceBd = java.math.BigDecimal.valueOf(balance.coerceAtLeast(0.0))

    val firstNextBd = if (!useMultiple) {
        startBetBd
    } else {
        val multiplied = roundCoinBd(startBetBd.multiply(safeFactorBd))
        if (safeFactorBd > java.math.BigDecimal.ONE && multiplied.compareTo(startBetBd) <= 0) {
            roundCoinBd(startBetBd.add(unitBd))
        } else {
            multiplied
        }
    }

    if (balanceBd.compareTo(java.math.BigDecimal.ZERO) <= 0 || startBetBd.compareTo(java.math.BigDecimal.ZERO) <= 0) {
        return BustEstimate(
            greyCount = 0,
            usedBaseBet = startBetBd.toDouble(),
            isFallbackBase = isFallback,
            bustRiskPercent = 100.0,
            nextBetAfterFirstLoss = firstNextBd.toDouble(),
            totalRisked = 0.0,
            bustOnLossNumber = 1,
            progressionPreview = "${formatStepBd(startBetBd)} → ${formatStepBd(firstNextBd)}"
        )
    }

    val maxSteps = 500
    val losses: Int
    val capped: Boolean
    var totalRiskedBd = java.math.BigDecimal.ZERO
    val previewSteps = mutableListOf<String>()

    if (!useMultiple) {
        val rawCountBd = balanceBd.divideToIntegralValue(startBetBd)
        val rawCount = runCatching { rawCountBd.longValueExact() }.getOrElse { Long.MAX_VALUE }
        capped = rawCount > maxSteps.toLong()
        losses = rawCount.coerceIn(0L, maxSteps.toLong()).toInt()
        totalRiskedBd = startBetBd.multiply(java.math.BigDecimal.valueOf(losses.toLong()))
        previewSteps.add(formatStepBd(startBetBd))
        if (losses >= 2) previewSteps.add(formatStepBd(startBetBd))
    } else {
        var betBd = startBetBd
        var remainingBd = balanceBd
        var count = 0
        while (count < maxSteps && remainingBd.compareTo(betBd) >= 0 && betBd.compareTo(java.math.BigDecimal.ZERO) > 0) {
            if (previewSteps.size < 3) previewSteps.add(formatStepBd(betBd))
            remainingBd = remainingBd.subtract(betBd)
            totalRiskedBd = totalRiskedBd.add(betBd)
            count += 1
            val multiplied = roundCoinBd(betBd.multiply(safeFactorBd))
            betBd = if (safeFactorBd > java.math.BigDecimal.ONE && multiplied.compareTo(betBd) <= 0) {
                roundCoinBd(betBd.add(unitBd))
            } else {
                multiplied
            }
        }
        if (previewSteps.isEmpty()) {
            previewSteps.add(formatStepBd(startBetBd))
            previewSteps.add(formatStepBd(firstNextBd))
        } else if (previewSteps.size == 1) {
            previewSteps.add(formatStepBd(betBd))
        }
        losses = count
        capped = count >= maxSteps
    }

    val clampedWinChance = winChancePercent.coerceIn(0.01, 99.99)
    val lossProb = ((100.0 - clampedWinChance) / 100.0).coerceIn(0.0, 1.0)
    val riskPct = when {
        losses == 0 -> 100.0
        capped -> 0.0
        else -> (Math.pow(lossProb, losses.toDouble()) * 100.0).coerceIn(0.0, 100.0)
    }

    return BustEstimate(
        greyCount = losses,
        usedBaseBet = startBetBd.toDouble(),
        isFallbackBase = isFallback,
        bustRiskPercent = riskPct,
        capped = capped,
        nextBetAfterFirstLoss = firstNextBd.toDouble(),
        totalRisked = roundCoinBd(totalRiskedBd).toDouble(),
        bustOnLossNumber = if (capped) maxSteps else losses + 1,
        progressionPreview = previewSteps.joinToString(" → ")
    )
}

fun formatMultCompact(multiplier: Double): String {
    val clean = runCatching {
        java.math.BigDecimal.valueOf(multiplier)
            .setScale(2, java.math.RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }.getOrElse { String.format(java.util.Locale.US, "%.2f", multiplier) }
    return "${clean}×"
}

fun formatRiskPercent(riskPct: Double): String = when {
    riskPct >= 10.0 -> String.format(java.util.Locale.US, "%.1f%%", riskPct)
    riskPct >= 0.01 -> String.format(java.util.Locale.US, "%.2f%%", riskPct)
    riskPct > 0.0 -> "<0.01%"
    else -> "0%"
}


