package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.AutoBetConfig
import com.example.model.BetMode
import com.example.model.BotStrategy
import com.example.model.LossSoundOption
import com.example.model.MultiplierSettings
import com.example.model.RollCondition
import com.example.model.StreakSoundOption
import com.example.model.SuggestionMode
import com.example.model.SupportedCoins
import com.example.model.WinSoundOption

/**
 * Persists all user settings, login credentials, cached balances, AutoBet configuration,
 * and last dice setup so nothing is lost when restarting the app.
 */
class SettingsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("stake_dicebot_prefs", Context.MODE_PRIVATE)
    private val secureTokenStore = SecureTokenStore(context)

    fun saveMultiplierSettings(settings: MultiplierSettings) {
        prefs.edit()
            .putFloat(KEY_HOUSE_EDGE, settings.houseEdgePercent.toFloat())
            .putBoolean(KEY_CUSTOM_MULT_OVERRIDE, settings.customMultiplierOverride)
            .putFloat(KEY_LOCKED_MULT, settings.lockedMultiplier.toFloat())
            .putBoolean(KEY_BET_STEP_ENABLED, settings.betStepEnabled)
            .putFloat(KEY_BET_STEP_FACTOR, settings.betStepFactor.toFloat())
            .putString(KEY_QUICK_PRESETS, settings.quickPresets.joinToString(","))
            .putBoolean(KEY_INSTANT_BET, settings.instantBet)
            .putBoolean(KEY_ANIMATIONS, settings.animationsEnabled)
            .putLong(KEY_BET_DELAY_MS, settings.betDelayMs)
            .putBoolean(KEY_SHOW_LIVE_STATS, settings.showLiveStats)
            .putFloat(KEY_MAX_BET_LIMIT, settings.maxBetLimit.toFloat())
            .putBoolean(KEY_ALLOW_ZERO_BAL, settings.allowZeroBalance)
            .putBoolean(KEY_SUGG_ENABLED, settings.suggestionEnabled)
            .putInt(KEY_SUGG_STREAK_TARGET, settings.suggestionStreakTarget)
            .putFloat(KEY_SUGG_BASE_BET, settings.suggestionBaseBet.toFloat())
            .putString(KEY_SUGG_MODE, settings.suggestionMode.name)
            .putFloat(KEY_SUGG_SELECTED_MULT, settings.suggestionSelectedMult.toFloat())
            .putBoolean(KEY_SUGG_AUTO_FIX, settings.suggestionAutoFixOnBust)
            .putFloat(KEY_SOUND_VOLUME, settings.soundVolume)
            .putString(KEY_WIN_SOUND, settings.winSound.name)
            .putString(KEY_LOSS_SOUND, settings.lossSound.name)
            .putString(KEY_STREAK_SOUND, settings.streakSound.name)
            .putBoolean(KEY_STREAK_VIBRATION, settings.streakVibrationEnabled)
            .putBoolean(KEY_STOP_AUTO_STREAK_ENABLED, settings.stopAutoBetOnStreakEnabled)
            .putInt(KEY_STOP_AUTO_STREAK_TARGET, settings.stopAutoBetStreakTarget)
            .putBoolean(KEY_HOTKEYS_ENABLED, settings.hotkeysEnabled)
            .putBoolean(KEY_MAX_BET_ENABLED, settings.maxBetEnabled)
            .putBoolean(KEY_NOTIF_STATUS_ICON, settings.notifStatusIconEnabled)
            .putBoolean(KEY_NOTIF_PANEL, settings.notifPanelEnabled)
            .putBoolean(KEY_SHOW_FLAT_BUST_IN, settings.showFlatBustIn)
            .putString(KEY_DISPLAY_CURRENCY, settings.displayCurrency.name)
            .putBoolean(KEY_SMALL_WINDOW_ON_BACK, settings.smallWindowOnBack)
            .putBoolean(KEY_FLOATING_RESET_STATS, settings.floatingResetStatsEnabled)
            .putBoolean(KEY_FLOATING_ICON_WL, settings.floatingIconShowWL)
            .putBoolean(KEY_FLOATING_ICON_BET_PROFIT, settings.floatingIconShowBetProfit)
            .putBoolean(KEY_FLOATING_ICON_BALANCE, settings.floatingIconShowBalance)
            .putBoolean(KEY_FLOATING_HIDE_SCREENSHOT, settings.floatingHideInScreenshots)
            .putBoolean(KEY_DUAL_BET_BUTTONS_MAIN, settings.dualBetButtonsInMain)
            .putBoolean(KEY_TARGET_PROFIT_ENABLED, settings.targetProfitEnabled)
            .putString(
                KEY_TARGET_PROFIT_AMOUNT,
                settings.targetProfitAmount.coerceAtLeast(0.0).takeIf { it.isFinite() }
                    ?.let { java.math.BigDecimal.valueOf(it).stripTrailingZeros().toPlainString() }
                    ?: "0"
            )
            .apply()
    }

    fun loadMultiplierSettings(): MultiplierSettings {
        val rawPresets = prefs.getString(KEY_QUICK_PRESETS, null)
        val presets = rawPresets
            ?.split(",")
            ?.mapNotNull { it.trim().toDoubleOrNull() }
            ?.filter { it >= 1.01 }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(1.25, 1.5, 2.0, 3.0, 5.0, 10.0)

        val modeName = prefs.getString(KEY_SUGG_MODE, SuggestionMode.DOUBLE_ON_LOSS.name)
        val mode = SuggestionMode.entries.firstOrNull { it.name == modeName }
            ?: SuggestionMode.DOUBLE_ON_LOSS

        val winSoundName = prefs.getString(KEY_WIN_SOUND, WinSoundOption.CHIME.name)
        val winSound = WinSoundOption.entries.firstOrNull { it.name == winSoundName }
            ?: WinSoundOption.CHIME
        val lossSoundName = prefs.getString(KEY_LOSS_SOUND, LossSoundOption.THUD.name)
        val lossSound = LossSoundOption.entries.firstOrNull { it.name == lossSoundName }
            ?: LossSoundOption.THUD
        val streakSoundName = prefs.getString(KEY_STREAK_SOUND, StreakSoundOption.ALARM.name)
        val streakSound = StreakSoundOption.entries.firstOrNull { it.name == streakSoundName }
            ?: StreakSoundOption.ALARM

        return MultiplierSettings(
            houseEdgePercent = prefs.getFloat(KEY_HOUSE_EDGE, 1.0f).toDouble(),
            customMultiplierOverride = prefs.getBoolean(KEY_CUSTOM_MULT_OVERRIDE, false),
            lockedMultiplier = prefs.getFloat(KEY_LOCKED_MULT, 2.0f).toDouble(),
            betStepEnabled = prefs.getBoolean(KEY_BET_STEP_ENABLED, true),
            betStepFactor = prefs.getFloat(KEY_BET_STEP_FACTOR, 2.0f).toDouble(),
            quickPresets = presets,
            instantBet = prefs.getBoolean(KEY_INSTANT_BET, false),
            animationsEnabled = prefs.getBoolean(KEY_ANIMATIONS, true),
            betDelayMs = prefs.getLong(KEY_BET_DELAY_MS, 180L),
            showLiveStats = prefs.getBoolean(KEY_SHOW_LIVE_STATS, true),
            maxBetLimit = prefs.getFloat(KEY_MAX_BET_LIMIT, 0.0f).toDouble(),
            allowZeroBalance = prefs.getBoolean(KEY_ALLOW_ZERO_BAL, true),
            suggestionEnabled = prefs.getBoolean(KEY_SUGG_ENABLED, false),
            suggestionStreakTarget = prefs.getInt(KEY_SUGG_STREAK_TARGET, 5).coerceIn(1, 99),
            suggestionBaseBet = prefs.getFloat(KEY_SUGG_BASE_BET, 0.01f).toDouble().coerceAtLeast(0.0),
            suggestionMode = mode,
            suggestionSelectedMult = prefs.getFloat(KEY_SUGG_SELECTED_MULT, 2.0f).toDouble().coerceAtLeast(1.0102),
            suggestionAutoFixOnBust = prefs.getBoolean(KEY_SUGG_AUTO_FIX, false),
            soundVolume = prefs.getFloat(KEY_SOUND_VOLUME, 0.0f).coerceIn(0f, 1f),
            winSound = winSound,
            lossSound = lossSound,
            streakSound = streakSound,
            streakVibrationEnabled = prefs.getBoolean(KEY_STREAK_VIBRATION, true),
            stopAutoBetOnStreakEnabled = prefs.getBoolean(KEY_STOP_AUTO_STREAK_ENABLED, false),
            stopAutoBetStreakTarget = prefs.getInt(KEY_STOP_AUTO_STREAK_TARGET, 5).coerceIn(1, 99),
            hotkeysEnabled = prefs.getBoolean(KEY_HOTKEYS_ENABLED, false),
            maxBetEnabled = prefs.getBoolean(KEY_MAX_BET_ENABLED, false),
            notifStatusIconEnabled = prefs.getBoolean(KEY_NOTIF_STATUS_ICON, true),
            notifPanelEnabled = prefs.getBoolean(KEY_NOTIF_PANEL, true),
            showFlatBustIn = prefs.getBoolean(KEY_SHOW_FLAT_BUST_IN, true),
            displayCurrency = DisplayCurrency.fromCode(prefs.getString(KEY_DISPLAY_CURRENCY, DisplayCurrency.INR.name)),
            smallWindowOnBack = prefs.getBoolean(KEY_SMALL_WINDOW_ON_BACK, false),
            floatingResetStatsEnabled = prefs.getBoolean(KEY_FLOATING_RESET_STATS, true),
            floatingIconShowWL = prefs.getBoolean(KEY_FLOATING_ICON_WL, true),
            floatingIconShowBetProfit = prefs.getBoolean(KEY_FLOATING_ICON_BET_PROFIT, true),
            floatingIconShowBalance = prefs.getBoolean(KEY_FLOATING_ICON_BALANCE, true),
            floatingHideInScreenshots = prefs.getBoolean(KEY_FLOATING_HIDE_SCREENSHOT, true),
            dualBetButtonsInMain = prefs.getBoolean(KEY_DUAL_BET_BUTTONS_MAIN, false),
            targetProfitEnabled = prefs.getBoolean(KEY_TARGET_PROFIT_ENABLED, false),
            targetProfitAmount = prefs.getString(KEY_TARGET_PROFIT_AMOUNT, "0")
                ?.toDoubleOrNull()
                ?.takeIf { it.isFinite() && it >= 0.0 }
                ?: 0.0
        )
    }

    fun saveAutoBetConfig(config: AutoBetConfig) {
        prefs.edit()
            .putInt(KEY_AUTO_NUM_BETS, config.numberOfBets)
            .putBoolean(KEY_AUTO_ADV_ENABLED, config.advancedEnabled)
            .putString(KEY_AUTO_STRATEGY, config.strategy.name)
            .putBoolean(KEY_AUTO_WIN_INC, config.onWinIncrease)
            .putString(KEY_AUTO_WIN_PCT, config.onWinPercent.toString())
            .putBoolean(KEY_AUTO_LOSS_INC, config.onLossIncrease)
            .putString(KEY_AUTO_LOSS_PCT, config.onLossPercent.toString())
            .putString(KEY_AUTO_STOP_PROFIT, config.stopOnProfit.toString())
            .putString(KEY_AUTO_STOP_LOSS, config.stopOnLoss.toString())
            .putInt(KEY_AUTO_SWITCH_LOSSES, config.switchConditionEveryNLosses)
            .putBoolean(KEY_AUTO_RESET_PROFIT, config.resetOnProfitStep)
            .putInt(KEY_AUTO_MAX_LOSSES, config.maxConsecutiveLosses)
            .apply()
    }

    fun loadAutoBetConfig(): AutoBetConfig {
        val stratName = prefs.getString(KEY_AUTO_STRATEGY, BotStrategy.CUSTOM.name)
        val strat = BotStrategy.entries.firstOrNull { it.name == stratName } ?: BotStrategy.CUSTOM
        return AutoBetConfig(
            numberOfBets = prefs.getInt(KEY_AUTO_NUM_BETS, 0).coerceAtLeast(0),
            advancedEnabled = prefs.getBoolean(KEY_AUTO_ADV_ENABLED, false),
            strategy = strat,
            onWinIncrease = prefs.getBoolean(KEY_AUTO_WIN_INC, false),
            onWinPercent = prefs.getString(KEY_AUTO_WIN_PCT, null)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
            onLossIncrease = prefs.getBoolean(KEY_AUTO_LOSS_INC, true),
            onLossPercent = prefs.getString(KEY_AUTO_LOSS_PCT, null)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 100.0,
            stopOnProfit = prefs.getString(KEY_AUTO_STOP_PROFIT, null)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
            stopOnLoss = prefs.getString(KEY_AUTO_STOP_LOSS, null)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
            switchConditionEveryNLosses = prefs.getInt(KEY_AUTO_SWITCH_LOSSES, 0).coerceAtLeast(0),
            resetOnProfitStep = prefs.getBoolean(KEY_AUTO_RESET_PROFIT, true),
            maxConsecutiveLosses = prefs.getInt(KEY_AUTO_MAX_LOSSES, 0).coerceAtLeast(0)
        )
    }

    fun saveLastBetState(
        betAmount: Double,
        multiplier: Double,
        target: Double,
        winChance: Double,
        condition: RollCondition,
        betMode: BetMode
    ) {
        prefs.edit()
            .putString(KEY_LAST_BET_AMOUNT, betAmount.toString())
            .putString(KEY_LAST_MULTIPLIER, multiplier.toString())
            .putString(KEY_LAST_TARGET, target.toString())
            .putString(KEY_LAST_WIN_CHANCE, winChance.toString())
            .putString(KEY_LAST_CONDITION, condition.name)
            .putString(KEY_LAST_BET_MODE, betMode.name)
            .apply()
    }

    fun loadLastBetAmount(): Double =
        prefs.getString(KEY_LAST_BET_AMOUNT, null)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    fun loadLastMultiplier(fallback: Double): Double =
        prefs.getString(KEY_LAST_MULTIPLIER, null)?.toDoubleOrNull()?.coerceIn(1.0102, 99000.0) ?: fallback

    fun loadLastTarget(fallback: Double): Double =
        prefs.getString(KEY_LAST_TARGET, null)?.toDoubleOrNull()?.coerceIn(0.01, 99.99) ?: fallback

    fun loadLastWinChance(fallback: Double): Double =
        prefs.getString(KEY_LAST_WIN_CHANCE, null)?.toDoubleOrNull()?.coerceIn(0.01, 98.0) ?: fallback

    fun loadLastCondition(): RollCondition {
        val name = prefs.getString(KEY_LAST_CONDITION, RollCondition.OVER.name)
        return RollCondition.entries.firstOrNull { it.name == name } ?: RollCondition.OVER
    }

    fun loadLastBetMode(): BetMode {
        val name = prefs.getString(KEY_LAST_BET_MODE, BetMode.MANUAL.name)
        return BetMode.entries.firstOrNull { it.name == name } ?: BetMode.MANUAL
    }

    fun saveStatsUiState(expanded: Boolean, pinned: Boolean) {
        prefs.edit()
            .putBoolean(KEY_STATS_EXPANDED, expanded)
            .putBoolean(KEY_STATS_PINNED, pinned)
            .apply()
    }

    fun loadStatsExpanded(): Boolean = prefs.getBoolean(KEY_STATS_EXPANDED, true)
    fun loadStatsPinned(): Boolean = prefs.getBoolean(KEY_STATS_PINNED, false)

    fun saveActiveCoin(coinCode: String) {
        prefs.edit().putString(KEY_ACTIVE_COIN, coinCode).apply()
    }

    fun loadActiveCoin(): String = prefs.getString(KEY_ACTIVE_COIN, "INR") ?: "INR"

    fun saveMirrorDomain(domain: String) {
        prefs.edit().putString(KEY_MIRROR_DOMAIN, domain).apply()
    }

    fun loadMirrorDomain(): String = prefs.getString(KEY_MIRROR_DOMAIN, "stake.com") ?: "stake.com"

    fun saveApiToken(token: String) {
        secureTokenStore.saveToken(token)
        // Always ensure no plaintext token remains in regular preferences
        if (prefs.contains(KEY_API_TOKEN)) {
            prefs.edit().remove(KEY_API_TOKEN).apply()
        }
    }

    fun loadApiToken(): String {
        val legacyPlaintext = prefs.getString(KEY_API_TOKEN, null)
        if (!legacyPlaintext.isNullOrEmpty()) {
            secureTokenStore.saveToken(legacyPlaintext)
            prefs.edit().remove(KEY_API_TOKEN).apply()
            return legacyPlaintext
        }
        return secureTokenStore.loadToken()
    }

    fun saveApiUsername(username: String) {
        prefs.edit().putString(KEY_API_USERNAME, username).apply()
    }

    fun loadApiUsername(): String = prefs.getString(KEY_API_USERNAME, "") ?: ""

    fun saveCachedBalances(balances: Map<String, Double>) {
        val editor = prefs.edit()
        balances.forEach { (code, value) ->
            if (value.isFinite()) {
                val plain = java.math.BigDecimal.valueOf(value.coerceAtLeast(0.0)).toPlainString()
                editor.putString("cached_bal_$code", plain)
            }
        }
        editor.apply()
    }

    fun saveCachedBalancesExact(balances: Map<String, java.math.BigDecimal>) {
        val editor = prefs.edit()
        balances.forEach { (code, value) ->
            val safe = if (value.compareTo(java.math.BigDecimal.ZERO) < 0) java.math.BigDecimal.ZERO else value
            editor.putString("cached_bal_$code", safe.stripTrailingZeros().toPlainString())
        }
        editor.apply()
    }

    fun saveCachedBalance(coinCode: String, balance: Double) {
        if (!balance.isFinite()) return
        val plain = java.math.BigDecimal.valueOf(balance.coerceAtLeast(0.0)).toPlainString()
        prefs.edit().putString("cached_bal_$coinCode", plain).apply()
    }

    fun saveCachedBalanceExact(coinCode: String, balance: java.math.BigDecimal) {
        val safe = if (balance.compareTo(java.math.BigDecimal.ZERO) < 0) java.math.BigDecimal.ZERO else balance
        prefs.edit().putString("cached_bal_$coinCode", safe.stripTrailingZeros().toPlainString()).apply()
    }

    fun loadCachedBalances(): Map<String, Double> {
        return SupportedCoins.all.associate { coin ->
            val saved = prefs.getString("cached_bal_${coin.code}", null)?.toDoubleOrNull() ?: 0.0
            coin.code to if (saved.isFinite()) saved.coerceAtLeast(0.0) else 0.0
        }
    }

    fun loadCachedBalancesExact(): Map<String, java.math.BigDecimal> {
        return SupportedCoins.all.associate { coin ->
            val raw = prefs.getString("cached_bal_${coin.code}", null)?.trim()
            val saved = if (!raw.isNullOrEmpty()) {
                runCatching { java.math.BigDecimal(raw) }.getOrDefault(java.math.BigDecimal.ZERO)
            } else {
                java.math.BigDecimal.ZERO
            }
            coin.code to if (saved.compareTo(java.math.BigDecimal.ZERO) < 0) java.math.BigDecimal.ZERO else saved
        }
    }

    fun saveSimBalance(coinCode: String, balance: Double) {
        prefs.edit().putString("sim_bal_$coinCode", balance.toString()).apply()
    }

    fun loadSimBalance(coinCode: String, fallback: Double): Double {
        return prefs.getString("sim_bal_$coinCode", null)?.toDoubleOrNull() ?: fallback
    }

    fun saveBalanceHidden(hidden: Boolean) {
        prefs.edit().putBoolean(KEY_BALANCE_HIDDEN, hidden).apply()
    }

    fun loadBalanceHidden(): Boolean = prefs.getBoolean(KEY_BALANCE_HIDDEN, false)

    fun saveExchangeRates(rates: ExchangeRates) {
        if (!rates.hasRates) return
        prefs.edit().putString(KEY_EXCHANGE_RATES_JSON, rates.toJson()).apply()
    }

    fun loadExchangeRates(): ExchangeRates =
        ExchangeRates.fromJson(prefs.getString(KEY_EXCHANGE_RATES_JSON, null))

    private companion object {
        const val KEY_BALANCE_HIDDEN = "balance_hidden"
        const val KEY_HOUSE_EDGE = "house_edge"
        const val KEY_CUSTOM_MULT_OVERRIDE = "custom_mult_override"
        const val KEY_LOCKED_MULT = "locked_mult"
        const val KEY_BET_STEP_ENABLED = "bet_step_enabled"
        const val KEY_BET_STEP_FACTOR = "bet_step_factor"
        const val KEY_QUICK_PRESETS = "quick_presets"
        const val KEY_INSTANT_BET = "instant_bet"
        const val KEY_ANIMATIONS = "animations"
        const val KEY_BET_DELAY_MS = "bet_delay_ms"
        const val KEY_SHOW_LIVE_STATS = "show_live_stats"
        const val KEY_MAX_BET_LIMIT = "max_bet_limit"
        const val KEY_ALLOW_ZERO_BAL = "allow_zero_bal"
        const val KEY_SUGG_ENABLED = "sugg_enabled"
        const val KEY_SUGG_STREAK_TARGET = "sugg_streak_target"
        const val KEY_SUGG_BASE_BET = "sugg_base_bet"
        const val KEY_SUGG_MODE = "sugg_mode"
        const val KEY_SUGG_SELECTED_MULT = "sugg_selected_mult"
        const val KEY_SUGG_AUTO_FIX = "sugg_auto_fix"
        const val KEY_SOUND_VOLUME = "sound_volume"
        const val KEY_WIN_SOUND = "win_sound"
        const val KEY_LOSS_SOUND = "loss_sound"
        const val KEY_STREAK_SOUND = "streak_sound"
        const val KEY_STREAK_VIBRATION = "streak_vibration"
        const val KEY_STOP_AUTO_STREAK_ENABLED = "stop_auto_streak_enabled"
        const val KEY_STOP_AUTO_STREAK_TARGET = "stop_auto_streak_target"
        const val KEY_HOTKEYS_ENABLED = "hotkeys_enabled"
        const val KEY_MAX_BET_ENABLED = "max_bet_enabled"
        const val KEY_NOTIF_STATUS_ICON = "notif_status_icon"
        const val KEY_NOTIF_PANEL = "notif_panel"
        const val KEY_SHOW_FLAT_BUST_IN = "show_flat_bust_in"
        const val KEY_DISPLAY_CURRENCY = "display_currency"
        const val KEY_SMALL_WINDOW_ON_BACK = "small_window_on_back"
        const val KEY_FLOATING_RESET_STATS = "floating_reset_stats"
        const val KEY_FLOATING_ICON_WL = "floating_icon_wl"
        const val KEY_FLOATING_ICON_BET_PROFIT = "floating_icon_bet_profit"
        const val KEY_FLOATING_ICON_BALANCE = "floating_icon_balance"
        const val KEY_FLOATING_HIDE_SCREENSHOT = "floating_hide_screenshot"
        const val KEY_DUAL_BET_BUTTONS_MAIN = "dual_bet_buttons_main"
        const val KEY_TARGET_PROFIT_ENABLED = "target_profit_enabled"
        const val KEY_TARGET_PROFIT_AMOUNT = "target_profit_amount"
        const val KEY_EXCHANGE_RATES_JSON = "exchange_rates_json"
        const val KEY_AUTO_NUM_BETS = "auto_num_bets"
        const val KEY_AUTO_ADV_ENABLED = "auto_adv_enabled"
        const val KEY_AUTO_STRATEGY = "auto_strategy"
        const val KEY_AUTO_WIN_INC = "auto_win_inc"
        const val KEY_AUTO_WIN_PCT = "auto_win_pct"
        const val KEY_AUTO_LOSS_INC = "auto_loss_inc"
        const val KEY_AUTO_LOSS_PCT = "auto_loss_pct"
        const val KEY_AUTO_STOP_PROFIT = "auto_stop_profit"
        const val KEY_AUTO_STOP_LOSS = "auto_stop_loss"
        const val KEY_AUTO_SWITCH_LOSSES = "auto_switch_losses"
        const val KEY_AUTO_RESET_PROFIT = "auto_reset_profit"
        const val KEY_AUTO_MAX_LOSSES = "auto_max_losses"
        const val KEY_LAST_BET_AMOUNT = "last_bet_amount"
        const val KEY_LAST_MULTIPLIER = "last_multiplier"
        const val KEY_LAST_TARGET = "last_target"
        const val KEY_LAST_WIN_CHANCE = "last_win_chance"
        const val KEY_LAST_CONDITION = "last_condition"
        const val KEY_LAST_BET_MODE = "last_bet_mode"
        const val KEY_STATS_EXPANDED = "stats_expanded"
        const val KEY_STATS_PINNED = "stats_pinned"
        const val KEY_ACTIVE_COIN = "active_coin"
        const val KEY_MIRROR_DOMAIN = "mirror_domain"
        const val KEY_API_TOKEN = "api_token"
        const val KEY_API_USERNAME = "api_username"
    }
}
