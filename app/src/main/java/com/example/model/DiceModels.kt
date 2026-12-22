package com.example.model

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
    val hotkeysEnabled: Boolean = false,
    val maxBetEnabled: Boolean = false,
    val notifStatusIconEnabled: Boolean = true, // Small icon beside clock
    val notifPanelEnabled: Boolean = true       // Ongoing AutoBet notification panel & lock screen card
)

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
    val balanceHidden: Boolean = false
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
    val capped: Boolean = false
)

/**
 * Simulates consecutive grey losses using the exact coin-rounded bet progression
 * for the selected step multiple (matching DiceViewModel.doubleBet()).
 * Also computes the streak bust probability using the live game win chance.
 */
fun calculateGreyToBust(
    balance: Double,
    currentBet: Double,
    stepFactor: Double,
    coin: CoinInfo,
    winChancePercent: Double = 49.5,
    useMultiple: Boolean = true
): BustEstimate {
    val unit = SupportedCoins.minUnit(coin)
    val isFallback = currentBet <= 0.0
    val safeFactor = stepFactor.coerceIn(1.01, 1000.0)
    val precisionFactor = Math.pow(10.0, coin.decimals.toDouble())
    fun roundCoin(v: Double): Double = Math.round(v * precisionFactor) / precisionFactor

    val startBet = if (isFallback) unit else roundCoin(currentBet)
    if (balance <= 0.0 || startBet <= 0.0) {
        return BustEstimate(
            greyCount = 0,
            usedBaseBet = startBet.coerceAtLeast(0.0),
            isFallbackBase = isFallback,
            bustRiskPercent = 100.0
        )
    }

    val eps = unit * 0.0001
    val maxSteps = 500
    val losses: Int
    val capped: Boolean

    if (!useMultiple) {
        // Fixed bet calculation: bust on amount only
        val rawCount = Math.floor((balance + eps) / startBet).toLong()
        capped = rawCount > maxSteps.toLong()
        losses = rawCount.coerceIn(0L, maxSteps.toLong()).toInt()
    } else {
        var bet = startBet
        var remaining = balance
        var count = 0
        while (count < maxSteps && remaining + eps >= bet && bet > 0.0) {
            remaining = (remaining - bet).coerceAtLeast(0.0)
            count += 1
            val multiplied = roundCoin(bet * safeFactor)
            bet = if (safeFactor > 1.0 && multiplied <= bet) {
                roundCoin(bet + unit)
            } else {
                multiplied
            }
        }
        losses = count
        capped = count >= maxSteps
    }

    val lossProb = ((100.0 - winChancePercent) / 100.0).coerceIn(0.0, 1.0)
    val riskPct = when {
        losses == 0 -> 100.0
        capped -> 0.0
        else -> (Math.pow(lossProb, losses.toDouble()) * 100.0).coerceIn(0.0, 100.0)
    }

    return BustEstimate(
        greyCount = losses,
        usedBaseBet = startBet,
        isFallbackBase = isFallback,
        bustRiskPercent = riskPct,
        capped = capped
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


