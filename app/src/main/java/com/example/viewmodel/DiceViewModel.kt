package com.example.viewmodel

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.SoundEffectsPlayer
import com.example.data.DisplayCurrency
import com.example.data.ExchangeRateClient
import com.example.data.SettingsRepository
import com.example.data.StakeApiClient
import com.example.data.effectiveBetDecimals
import com.example.data.formatDisplayAmount
import com.example.data.formatSignedDisplayAmount
import com.example.data.isPureFiat
import com.example.model.AutoBetConfig
import com.example.model.BetMode
import com.example.model.BotStrategy
import com.example.model.CoinInfo
import com.example.model.DiceUiState
import com.example.model.MultiplierSettings
import com.example.model.RollCondition
import com.example.model.RollResult
import com.example.model.StakeApiConfig
import com.example.model.SuggestionMode
import com.example.model.SupportedCoins
import com.example.model.adjustedProfitHistory
import com.example.model.effectiveTargetProfitOffset
import com.example.service.BackgroundBotService
import com.example.service.BackgroundStatsPayload
import com.example.service.FloatingRollBadge
import com.example.service.FloatingWindowAction
import com.example.service.FloatingWindowService
import com.example.service.FloatingWindowState
import com.example.model.calculateGreyToBust
import com.example.ui.components.formatStepButtonLabel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

class DiceViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    private val apiClient = StakeApiClient()
    private val exchangeRateClient = ExchangeRateClient()

    private val _uiState = MutableStateFlow(createInitialState())
    val uiState: StateFlow<DiceUiState> = _uiState.asStateFlow()

    private var autoBetJob: Job? = null
    private var balanceRefreshJob: Job? = null
    private var balanceSyncJob: Job? = null
    private var rateRefreshJob: Job? = null
    private var baseAutoBetAmount: Double = 0.03
    private var fibIndex: Int = 0
    private var lastBgNotifUpdateMs: Long = 0L
    private var lastBalancePersistMs: Long = 0L
    private var lastBustCacheKey: String = ""
    private var cachedBustLabel: String = "B 0"
    private var cachedBustAlert: Boolean = false
    private var cachedFlatBustLabel: String = "F 0"
    private var cachedFlatBustAlert: Boolean = false
    private val isRollInFlight = AtomicBoolean(false)
    @Volatile
    private var balanceMutationVersion: Long = 0L
    private val exactBalances: MutableMap<String, BigDecimal> =
        settingsRepo.loadCachedBalancesExact().toMutableMap()
    private var sessionBaseBalanceExact: BigDecimal? = null
    @Volatile
    private var lastRollCommitMs: Long = 0L
    @Volatile
    private var lastServerSyncRequestMs: Long = 0L
    private var sessionProfitExact: BigDecimal = BigDecimal.ZERO
    private var sessionWageredExact: BigDecimal = BigDecimal.ZERO
    private val fibSeq = listOf(1, 1, 2, 3, 5, 8, 13, 21, 34, 55, 89, 144, 233, 377, 610)

    init {
        val cfg = _uiState.value.apiConfig
        if (cfg.apiToken.isNotBlank()) {
            viewModelScope.launch {
                delay(350L)
                connectStakeApi(cfg.mirrorDomain, cfg.apiToken, silent = true)
            }
        }
        startAutoBalanceRefreshLoop()
        startExchangeRateRefreshLoop()
        observeFloatingWindowBridge()
    }

    private fun observeFloatingWindowBridge() {
        viewModelScope.launch {
            FloatingWindowService.actions.collect { action ->
                when (action) {
                    FloatingWindowAction.ManualBetClick -> triggerManualBet()
                    FloatingWindowAction.ToggleAutoClick -> toggleAutoBet()
                    FloatingWindowAction.ResetStatsClick -> resetStats()
                    FloatingWindowAction.HalveBet -> halveBet()
                    FloatingWindowAction.DoubleBet -> doubleBet()
                    is FloatingWindowAction.SetBetAmount -> {
                        val st = _uiState.value
                        val targetCurrency = st.settings.displayCurrency
                        val usingFiat = targetCurrency != DisplayCurrency.OFF &&
                            !st.activeCoin.code.equals(targetCurrency.code, ignoreCase = true) &&
                            st.exchangeRates.ratePerCoin(st.activeCoin, targetCurrency) != null
                        if (usingFiat) {
                            onFiatBetAmountChanged(action.rawText)
                        } else {
                            onBetAmountChanged(action.rawText)
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            _uiState.collect { st ->
                if (FloatingWindowService.isShowing.value) {
                    FloatingWindowService.updateState(buildFloatingWindowState(st, useBustCache = true))
                }
            }
        }
    }

    fun triggerManualBet() {
        val state = _uiState.value
        if (!state.isRolling && !state.isAutoRunning && !isRollInFlight.get()) {
            viewModelScope.launch { executeSingleRoll() }
        }
    }

    fun toggleAutoBet() {
        val state = _uiState.value
        if (state.isAutoRunning) {
            stopAutoBet()
        } else {
            if (state.betMode != BetMode.AUTO) {
                _uiState.update { it.copy(betMode = BetMode.AUTO) }
                persistDiceState()
            }
            startAutoBet()
        }
    }

    fun currentFloatingWindowState(): FloatingWindowState = buildFloatingWindowState(_uiState.value)

    internal fun buildFloatingWindowState(
        state: DiceUiState,
        useBustCache: Boolean = false
    ): FloatingWindowState {
        val coin = state.activeCoin
        val targetCurrency = state.settings.displayCurrency
        val canConvert = targetCurrency != DisplayCurrency.OFF &&
            !coin.code.equals(targetCurrency.code, ignoreCase = true)
        val showBalConverted = !state.balanceHidden && canConvert
        val convertedBal = if (showBalConverted) {
            state.exchangeRates.convert(state.activeBalance, coin, targetCurrency)
        } else null
        val balText = when {
            state.balanceHidden -> "••••••"
            convertedBal != null -> formatDisplayAmount(convertedBal, targetCurrency)
            else -> SupportedCoins.formatAmount(state.activeBalance, coin)
        }
        val targetOffset = state.settings.effectiveTargetProfitOffset()
        val profitRate = if (canConvert) {
            state.exchangeRates.ratePerCoin(coin, targetCurrency)
        } else null
        val profitVal = if (profitRate != null) {
            state.sessionProfit * profitRate
        } else null
        val displayProfitVal = if (profitVal != null) {
            profitVal - targetOffset
        } else {
            state.sessionProfit - targetOffset
        }
        val displayProfitPositive = displayProfitVal >= 0.0
        val displayProfitHistory = adjustedProfitHistory(
            rawHistory = state.profitHistory,
            targetOffset = targetOffset,
            displayScale = profitRate ?: 1.0
        )
        val profitLabel = if (profitVal != null) {
            formatSignedDisplayAmount(displayProfitVal, targetCurrency, includePlus = true)
        } else {
            SupportedCoins.formatProfit(displayProfitVal, coin, includePlus = true)
        }
        val wagVal = if (canConvert) {
            state.exchangeRates.convert(state.sessionWagered, coin, targetCurrency)
        } else null
        val wagLabel = if (wagVal != null) {
            formatDisplayAmount(wagVal, targetCurrency)
        } else {
            SupportedCoins.formatAmount(state.sessionWagered, coin)
        }
        val betRate = if (
            targetCurrency != DisplayCurrency.OFF &&
            !coin.code.equals(targetCurrency.code, ignoreCase = true)
        ) {
            state.exchangeRates.ratePerCoin(coin, targetCurrency)
        } else null
        val betLabel = if (betRate != null) {
            com.example.data.formatDisplayAmount(state.betAmount * betRate, targetCurrency)
        } else {
            SupportedCoins.formatAmount(state.betAmount, coin)
        }
        val betEditable = if (betRate != null) {
            com.example.data.formatDisplayAmount(state.betAmount * betRate, targetCurrency, includeSymbol = false)
        } else {
            state.betAmountText
        }
        val bustShort: String
        val bustAlertFlag: Boolean
        val flatShort: String
        val flatAlertFlag: Boolean
        val bustKey = "${state.activeBalance}|${state.betAmount}|${state.settings.betStepFactor}|${state.settings.betStepEnabled}|${state.winChance}|${coin.code}"
        if (useBustCache && bustKey == lastBustCacheKey) {
            bustShort = cachedBustLabel
            bustAlertFlag = cachedBustAlert
            flatShort = cachedFlatBustLabel
            flatAlertFlag = cachedFlatBustAlert
        } else {
            val bust = calculateGreyToBust(
                balance = state.activeBalance,
                currentBet = state.betAmount,
                stepFactor = state.settings.betStepFactor,
                coin = coin,
                winChancePercent = state.winChance,
                useMultiple = state.settings.betStepEnabled
            )
            val flatBust = calculateGreyToBust(
                balance = state.activeBalance,
                currentBet = state.betAmount,
                stepFactor = 1.01,
                coin = coin,
                winChancePercent = state.winChance,
                useMultiple = false
            )
            bustShort = if (bust.capped) "B 500+" else "B ${bust.greyCount}"
            bustAlertFlag = bust.greyCount <= 3
            flatShort = if (flatBust.capped) "F 500+" else "F ${flatBust.greyCount}"
            flatAlertFlag = flatBust.greyCount <= 3
            if (useBustCache) {
                lastBustCacheKey = bustKey
                cachedBustLabel = bustShort
                cachedBustAlert = bustAlertFlag
                cachedFlatBustLabel = flatShort
                cachedFlatBustAlert = flatAlertFlag
            }
        }
        val rollBadges = state.recentRolls.takeLast(5).map { r ->
            FloatingRollBadge(
                text = String.format(Locale.US, "%.1f", r.roll),
                isWin = r.isWin
            )
        }
        val compactBalText = when {
            state.balanceHidden -> "••••"
            convertedBal != null -> com.example.data.formatDisplayAmount(convertedBal, targetCurrency)
            else -> SupportedCoins.formatAmount(state.activeBalance, coin)
        }
        val showCoinLogo = !state.balanceHidden && !isPureFiat(coin)
        return FloatingWindowState(
            balanceText = balText,
            compactBalanceText = compactBalText,
            balanceCoinCode = coin.code,
            showBalanceCoinLogo = showCoinLogo,
            betAmountText = betLabel,
            betAmountEditableText = betEditable,
            betStepLabel = formatStepButtonLabel(state.settings.betStepFactor),
            betStepEnabled = state.settings.betStepEnabled,
            profitText = profitLabel,
            isPositive = displayProfitPositive,
            wageredText = wagLabel,
            wins = state.sessionWins,
            losses = state.sessionLosses,
            curStreak = state.consecutiveLosses,
            maxStreak = state.maxConsecutiveLosses,
            bustLabel = bustShort,
            bustAlert = bustAlertFlag,
            flatBustLabel = flatShort,
            flatBustAlert = flatAlertFlag,
            recentRolls = rollBadges,
            profitHistory = displayProfitHistory,
            isAutoRunning = state.isAutoRunning,
            isRolling = state.isRolling,
            isAutoMode = state.betMode == BetMode.AUTO,
            showResetStatsButton = state.settings.floatingResetStatsEnabled,
            iconShowWL = state.settings.floatingIconShowWL,
            iconShowBetProfit = state.settings.floatingIconShowBetProfit,
            iconShowBalance = state.settings.floatingIconShowBalance,
            hideInScreenshots = state.settings.floatingHideInScreenshots
        )
    }

    private fun startExchangeRateRefreshLoop() {
        rateRefreshJob?.cancel()
        rateRefreshJob = viewModelScope.launch {
            delay(650L)
            while (true) {
                refreshExchangeRatesInternal()
                delay(5 * 60_000L)
            }
        }
    }

    fun refreshExchangeRates() {
        viewModelScope.launch {
            refreshExchangeRatesInternal()
        }
    }

    private suspend fun refreshExchangeRatesInternal() {
        if (_uiState.value.isRefreshingRates) return
        _uiState.update { it.copy(isRefreshingRates = true) }
        val res = exchangeRateClient.fetchLiveRates()
        res.fold(
            onSuccess = { rates ->
                settingsRepo.saveExchangeRates(rates)
                _uiState.update { it.copy(exchangeRates = rates, isRefreshingRates = false) }
            },
            onFailure = {
                _uiState.update { it.copy(isRefreshingRates = false) }
            }
        )
    }

    fun updateDisplayCurrency(currency: DisplayCurrency) {
        _uiState.update { state ->
            val updated = state.settings.copy(displayCurrency = currency)
            settingsRepo.saveMultiplierSettings(updated)
            state.copy(
                settings = updated,
                isEditingFiatBet = false,
                betFiatText = ""
            )
        }
        if (currency != DisplayCurrency.OFF && !_uiState.value.exchangeRates.hasRates) {
            refreshExchangeRates()
        }
    }

    private fun startAutoBalanceRefreshLoop() {
        balanceRefreshJob?.cancel()
        balanceRefreshJob = viewModelScope.launch {
            while (true) {
                delay(5_000L)
                val state = _uiState.value
                val settled = (System.currentTimeMillis() - lastRollCommitMs) >= BALANCE_SYNC_SETTLE_COOLDOWN_MS
                if (state.apiConfig.isConnected &&
                    state.apiConfig.apiToken.isNotBlank() &&
                    !state.isRolling &&
                    !isRollInFlight.get() &&
                    (settled || state.isAutoRunning)
                ) {
                    syncBalancesQuietly(force = false, allowDuringAuto = state.isAutoRunning)
                }
            }
        }
    }

    fun refreshBalanceNow() {
        val cfg = _uiState.value.apiConfig
        if (cfg.apiToken.isBlank()) return
        if (cfg.isConnected && cfg.isLiveMode) {
            syncBalancesQuietly(force = true)
        } else if (!cfg.isConnecting) {
            connectStakeApi(cfg.mirrorDomain, cfg.apiToken, silent = true)
        }
    }

    private fun persistDiceState() {
        val s = _uiState.value
        settingsRepo.saveLastBetState(
            betAmount = s.betAmount,
            multiplier = s.multiplier,
            target = s.target,
            winChance = s.winChance,
            condition = s.rollCondition,
            betMode = s.betMode
        )
    }

    private fun createInitialState(): DiceUiState {
        val loadedSettings = settingsRepo.loadMultiplierSettings()
        val loadedAutoConfig = settingsRepo.loadAutoBetConfig()
        val coinCode = settingsRepo.loadActiveCoin()
        val activeCoin = SupportedCoins.byCode(coinCode)
        val mirror = settingsRepo.loadMirrorDomain()
        val savedToken = settingsRepo.loadApiToken()
        val savedUsername = settingsRepo.loadApiUsername()
        val loadedBalances = settingsRepo.loadCachedBalances()
        val payoutBase = (100.0 - loadedSettings.houseEdgePercent).coerceIn(50.0, 100.0)
        val defaultMult = if (loadedSettings.customMultiplierOverride) {
            loadedSettings.lockedMultiplier
        } else {
            2.0000
        }
        val initialMult = settingsRepo.loadLastMultiplier(defaultMult)
        val defaultWinChance = (payoutBase / initialMult).coerceIn(0.01, 98.0)
        val winChance = settingsRepo.loadLastWinChance(defaultWinChance)
        val rollCondition = settingsRepo.loadLastCondition()
        val defaultTarget = if (rollCondition == RollCondition.OVER) {
            (100.0 - winChance).coerceIn(0.01, 99.99)
        } else {
            winChance.coerceIn(0.01, 99.99)
        }
        val target = settingsRepo.loadLastTarget(defaultTarget)
        val defaultBet = 0.0 // Always start Bet Amount at zero on app restart
        val betMode = settingsRepo.loadLastBetMode()

        return DiceUiState(
            activeCoin = activeCoin,
            balances = loadedBalances,
            betMode = betMode,
            rollCondition = rollCondition,
            multiplier = initialMult,
            winChance = winChance,
            target = target,
            multiplierText = formatMult(initialMult),
            winChanceText = formatChance(winChance),
            targetText = formatTarget(target),
            betAmount = defaultBet,
            betAmountText = formatBet(defaultBet, activeCoin),
            statsExpanded = settingsRepo.loadStatsExpanded(),
            statsPinned = settingsRepo.loadStatsPinned(),
            statsVisible = loadedSettings.showLiveStats,
            settings = loadedSettings,
            autoConfig = loadedAutoConfig,
            apiConfig = StakeApiConfig(
                apiToken = savedToken,
                mirrorDomain = mirror,
                username = savedUsername,
                isLiveMode = false
            ),
            balanceHidden = settingsRepo.loadBalanceHidden(),
            notifications = emptyList(),
            exchangeRates = settingsRepo.loadExchangeRates()
        )
    }

    // ---- Sheet, dropdown & panel controls ----
    fun openCoinDropdown() = _uiState.update { it.copy(showCoinDropdown = true) }
    fun closeCoinDropdown() = _uiState.update { it.copy(showCoinDropdown = false) }
    fun openWalletSheet() = _uiState.update { it.copy(showWalletSheet = true, showCoinDropdown = false) }
    fun closeWalletSheet() = _uiState.update { it.copy(showWalletSheet = false) }
    fun openSettingsMenu() = _uiState.update { it.copy(showSettingsMenu = true, showCoinDropdown = false) }
    fun closeSettingsMenu() = _uiState.update { it.copy(showSettingsMenu = false) }
    fun toggleSettingsMenu() = _uiState.update { it.copy(showSettingsMenu = !it.showSettingsMenu, showCoinDropdown = false) }
    fun openSettingsSheet() = _uiState.update { it.copy(showSettingsSheet = true, showSettingsMenu = false) }
    fun closeSettingsSheet() = _uiState.update { it.copy(showSettingsSheet = false) }
    fun openGameInfoDialog() = _uiState.update { it.copy(showGameInfoDialog = true, showSettingsMenu = false) }
    fun closeGameInfoDialog() = _uiState.update { it.copy(showGameInfoDialog = false) }
    fun openHotkeysDialog() = _uiState.update { it.copy(showHotkeysDialog = true, showSettingsMenu = false) }
    fun closeHotkeysDialog() = _uiState.update { it.copy(showHotkeysDialog = false) }
    fun openMaxBetDialog() = _uiState.update { it.copy(showMaxBetDialog = true, showSettingsMenu = false) }
    fun closeMaxBetDialog() = _uiState.update { it.copy(showMaxBetDialog = false) }
    fun openApiLoginSheet() = _uiState.update { it.copy(showApiLoginSheet = true, showSettingsMenu = false) }
    fun closeApiLoginSheet() = _uiState.update { it.copy(showApiLoginSheet = false) }
    fun openStrategySheet() = _uiState.update { it.copy(showStrategySheet = true, showSettingsMenu = false) }
    fun closeStrategySheet() = _uiState.update { it.copy(showStrategySheet = false) }
    fun openNotificationsSheet() = _uiState.update { it.copy(showNotificationsSheet = true) }
    fun closeNotificationsSheet() = _uiState.update { it.copy(showNotificationsSheet = false) }
    fun toggleStatsPopout(show: Boolean) = _uiState.update { it.copy(showStatsPopout = show) }
    fun toggleStatsExpanded() {
        _uiState.update {
            val next = !it.statsExpanded
            settingsRepo.saveStatsUiState(next, it.statsPinned)
            it.copy(statsExpanded = next)
        }
    }

    fun toggleStatsPinned() {
        _uiState.update {
            val next = !it.statsPinned
            settingsRepo.saveStatsUiState(it.statsExpanded, next)
            it.copy(statsPinned = next)
        }
    }

    fun toggleStatsVisible() {
        _uiState.update {
            val next = !it.statsVisible
            val updatedSettings = it.settings.copy(showLiveStats = next)
            settingsRepo.saveMultiplierSettings(updatedSettings)
            it.copy(statsVisible = next, settings = updatedSettings)
        }
    }

    fun dismissBanner() = _uiState.update { it.copy(statusBanner = null) }

    fun toggleBalanceHidden() {
        _uiState.update { state ->
            val next = !state.balanceHidden
            settingsRepo.saveBalanceHidden(next)
            state.copy(balanceHidden = next)
        }
    }

    fun setBetMode(mode: BetMode) {
        if (_uiState.value.isAutoRunning && mode == BetMode.MANUAL) {
            stopAutoBet()
        }
        _uiState.update { it.copy(betMode = mode) }
        persistDiceState()
    }

    // ---- Coin & Balance (Zero Balance Allowed) ----
    fun selectCoin(coin: CoinInfo) {
        if (_uiState.value.isAutoRunning) stopAutoBet()
        val coinChanged = !coin.code.equals(_uiState.value.activeCoin.code, ignoreCase = true)
        if (coinChanged) {
            balanceMutationVersion += 1L
            sessionProfitExact = BigDecimal.ZERO
            sessionWageredExact = BigDecimal.ZERO
            sessionBaseBalanceExact = exactBalances[coin.code]
            lastRollCommitMs = 0L
        }
        settingsRepo.saveActiveCoin(coin.code)
        _uiState.update { state ->
            val newBet = 0.0
            if (coinChanged) {
                state.copy(
                    activeCoin = coin,
                    betAmount = newBet,
                    betAmountText = formatBet(newBet, coin),
                    isEditingFiatBet = false,
                    betFiatText = "",
                    recentRolls = emptyList(),
                    profitHistory = listOf(0.0),
                    sessionProfit = 0.0,
                    sessionWagered = 0.0,
                    sessionWins = 0,
                    sessionLosses = 0,
                    consecutiveLosses = 0,
                    maxConsecutiveLosses = 0,
                    bustAlertText = null,
                    lastRoll = null,
                    showWalletSheet = false,
                    showCoinDropdown = false,
                    statusBanner = null
                )
            } else {
                state.copy(
                    activeCoin = coin,
                    betAmount = newBet,
                    betAmountText = formatBet(newBet, coin),
                    isEditingFiatBet = false,
                    betFiatText = "",
                    showWalletSheet = false,
                    showCoinDropdown = false,
                    statusBanner = null
                )
            }
        }
        persistDiceState()
        syncBalancesQuietly(force = true)
    }

    // ---- Floating Suggestion Overlay Actions ----
    fun toggleSuggestionOverlay() {
        _uiState.update { state ->
            val next = !state.settings.suggestionEnabled
            val updated = state.settings.copy(suggestionEnabled = next)
            settingsRepo.saveMultiplierSettings(updated)
            state.copy(settings = updated)
        }
    }
    fun updateSuggestionStreakTarget(target: Int) {
        val safeTarget = target.coerceIn(1, 99)
        _uiState.update { state ->
            val updated = state.settings.copy(suggestionStreakTarget = safeTarget)
            settingsRepo.saveMultiplierSettings(updated)
            state.copy(settings = updated)
        }
    }

    fun setSuggestionMode(mode: SuggestionMode) {
        _uiState.update { state ->
            val updated = state.settings.copy(suggestionMode = mode)
            settingsRepo.saveMultiplierSettings(updated)
            state.copy(settings = updated)
        }
    }

    fun disableSuggestionOverlay() {
        _uiState.update { state ->
            val updated = state.settings.copy(suggestionEnabled = false)
            settingsRepo.saveMultiplierSettings(updated)
            state.copy(
                settings = updated,
                statusBanner = "Suggestion overlay hidden. Re-enable in Settings."
            )
        }
    }

    /**
     * Fixes busted double-on-loss sequence at 0.01 / 2x (or user's selected base bet & multiplier).
     * DOUBLE_ON_LOSS mode applies the doubled step; SELECTED_FIXED resets cleanly to base bet + selected multiplier.
     */
    fun applySuggestionDoubleFix() {
        val state = _uiState.value
        val coin = state.activeCoin
        val unit = SupportedCoins.minUnit(coin)
        val clamped = if (state.betAmount <= 0.0) {
            unit
        } else {
            val doubled = state.betAmount * state.settings.betStepFactor.coerceAtLeast(1.01)
            val rounded = roundForCoin(doubled, coin)
            if (state.settings.maxBetLimit > 0.0) rounded.coerceAtMost(state.settings.maxBetLimit) else rounded
        }

        _uiState.update {
            it.copy(
                betAmount = clamped,
                betAmountText = formatBet(clamped, coin),
                bustAlertText = null,
                statusBanner = "Step applied: ${SupportedCoins.formatAmount(clamped, coin)} @ ${formatMult(it.multiplier)}×"
            )
        }
    }

    fun applySuggestionSelectedFix() {
        val state = _uiState.value
        val coin = state.activeCoin
        val base = if (state.settings.suggestionBaseBet > 0.0) state.settings.suggestionBaseBet else 0.01
        val targetMult = state.settings.suggestionSelectedMult.coerceIn(1.0102, 99000.0)
        val rounded = roundForCoin(base, coin)

        applyMultiplier(targetMult, keepText = false)
        _uiState.update {
            it.copy(
                betAmount = rounded,
                betAmountText = formatBet(rounded, coin),
                bustAlertText = null,
                statusBanner = "Fixed to ${SupportedCoins.formatAmount(rounded, coin)} @ ${formatMult(targetMult)}×"
            )
        }
    }

    // ---- Game math & slider ----
    fun onSliderChanged(newTarget: Float) {
        val clamped = newTarget.toDouble().coerceIn(2.0, 98.0)
        val rounded = (clamped * 100.0).roundToLong() / 100.0
        applyTarget(rounded)
    }

    fun toggleRollCondition() {
        _uiState.update { state ->
            val nextCondition = state.rollCondition.toggle()
            val nextTarget = (100.0 - state.target).coerceIn(0.01, 99.99)
            state.copy(
                rollCondition = nextCondition,
                target = nextTarget,
                targetText = formatTarget(nextTarget)
            )
        }
        persistDiceState()
    }

    fun onMultiplierTextChanged(raw: String) {
        val filtered = raw.filter { it.isDigit() || it == '.' }
        _uiState.update { it.copy(multiplierText = filtered) }
        val parsed = filtered.toDoubleOrNull() ?: return
        if (parsed >= 1.0102 && parsed <= 99000.0) {
            applyMultiplier(parsed, keepText = true)
        }
    }

    fun onMultiplierFocusLost() {
        val state = _uiState.value
        val parsed = state.multiplierText.toDoubleOrNull()
        val clamped = (parsed ?: state.multiplier).coerceIn(1.0102, 99000.0)
        applyMultiplier(clamped, keepText = false)
    }

    fun applyQuickMultiplier(value: Double) {
        val clamped = value.coerceIn(1.0102, 99000.0)
        _uiState.update { state ->
            val updatedSettings = state.settings.copy(lockedMultiplier = clamped).also {
                settingsRepo.saveMultiplierSettings(it)
            }
            val payoutBase = (100.0 - updatedSettings.houseEdgePercent).coerceIn(50.0, 100.0)
            val newChance = (payoutBase / clamped).coerceIn(0.01, 98.0)
            val newTarget = if (state.rollCondition == RollCondition.OVER) {
                (100.0 - newChance).coerceIn(0.01, 99.99)
            } else {
                newChance.coerceIn(0.01, 99.99)
            }
            state.copy(
                multiplier = clamped,
                multiplierText = formatMult(clamped),
                winChance = newChance,
                winChanceText = formatChance(newChance),
                target = newTarget,
                targetText = formatTarget(newTarget),
                settings = updatedSettings
            )
        }
        persistDiceState()
    }

    private fun applyMultiplier(value: Double, keepText: Boolean) {
        _uiState.update { state ->
            val payoutBase = (100.0 - state.settings.houseEdgePercent).coerceIn(50.0, 100.0)
            val newChance = (payoutBase / value).coerceIn(0.01, 98.0)
            val newTarget = if (state.rollCondition == RollCondition.OVER) {
                (100.0 - newChance).coerceIn(2.0, 99.99)
            } else {
                newChance.coerceIn(0.01, 98.0)
            }
            val updatedSettings = if (state.settings.customMultiplierOverride) {
                state.settings.copy(lockedMultiplier = value).also {
                    settingsRepo.saveMultiplierSettings(it)
                }
            } else {
                state.settings
            }
            state.copy(
                multiplier = value,
                multiplierText = if (keepText) state.multiplierText else formatMult(value),
                winChance = newChance,
                winChanceText = formatChance(newChance),
                target = newTarget,
                targetText = formatTarget(newTarget),
                settings = updatedSettings
            )
        }
        persistDiceState()
    }

    fun onTargetTextChanged(raw: String) {
        val filtered = raw.filter { it.isDigit() || it == '.' }
        _uiState.update { it.copy(targetText = filtered) }
        val parsed = filtered.toDoubleOrNull() ?: return
        if (parsed in 0.01..99.99) {
            applyTarget(parsed, keepText = true)
        }
    }

    fun onTargetFocusLost() {
        val state = _uiState.value
        val clamped = (state.targetText.toDoubleOrNull() ?: state.target).coerceIn(0.01, 99.99)
        applyTarget(clamped, keepText = false)
    }

    private fun applyTarget(newTarget: Double, keepText: Boolean = false) {
        _uiState.update { state ->
            val clampedTarget = newTarget.coerceIn(0.01, 99.99)
            val newChance = if (state.rollCondition == RollCondition.OVER) {
                (100.0 - clampedTarget).coerceIn(0.01, 99.99)
            } else {
                clampedTarget.coerceIn(0.01, 99.99)
            }
            val payoutBase = (100.0 - state.settings.houseEdgePercent).coerceIn(50.0, 100.0)
            val newMult = if (state.settings.customMultiplierOverride) {
                state.settings.lockedMultiplier
            } else {
                (payoutBase / newChance).coerceIn(1.0102, 99000.0)
            }
            state.copy(
                target = clampedTarget,
                targetText = if (keepText) state.targetText else formatTarget(clampedTarget),
                winChance = newChance,
                winChanceText = formatChance(newChance),
                multiplier = newMult,
                multiplierText = formatMult(newMult)
            )
        }
        persistDiceState()
    }

    fun onWinChanceTextChanged(raw: String) {
        val filtered = raw.filter { it.isDigit() || it == '.' }
        _uiState.update { it.copy(winChanceText = filtered) }
        val parsed = filtered.toDoubleOrNull() ?: return
        if (parsed in 0.01..98.0) {
            applyWinChance(parsed, keepText = true)
        }
    }

    fun onWinChanceFocusLost() {
        val state = _uiState.value
        val clamped = (state.winChanceText.toDoubleOrNull() ?: state.winChance).coerceIn(0.01, 98.0)
        applyWinChance(clamped, keepText = false)
    }

    private fun applyWinChance(newChance: Double, keepText: Boolean = false) {
        _uiState.update { state ->
            val clamped = newChance.coerceIn(0.01, 98.0)
            val payoutBase = (100.0 - state.settings.houseEdgePercent).coerceIn(50.0, 100.0)
            val newMult = if (state.settings.customMultiplierOverride) {
                state.settings.lockedMultiplier
            } else {
                (payoutBase / clamped).coerceIn(1.0102, 99000.0)
            }
            val newTarget = if (state.rollCondition == RollCondition.OVER) {
                (100.0 - clamped).coerceIn(0.01, 99.99)
            } else {
                clamped.coerceIn(0.01, 99.99)
            }
            state.copy(
                winChance = clamped,
                winChanceText = if (keepText) state.winChanceText else formatChance(clamped),
                multiplier = newMult,
                multiplierText = formatMult(newMult),
                target = newTarget,
                targetText = formatTarget(newTarget)
            )
        }
        persistDiceState()
    }

    // ---- Bet amount (works even at 0.00 balance!) ----
    fun onBetAmountChanged(raw: String) {
        val filtered = raw.filter { it.isDigit() || it == '.' }
        val parsed = filtered.toDoubleOrNull()
        _uiState.update { state ->
            state.copy(
                betAmountText = filtered,
                betAmount = (parsed ?: 0.0).coerceAtLeast(0.0),
                isEditingFiatBet = false,
                betFiatText = ""
            )
        }
        persistDiceState()
    }

    /** Handles typing inside the converted INR/USD/USDT Bet Amount box (exact underlying crypto saved). */
    fun onFiatBetAmountChanged(raw: String) {
        val filtered = raw.filter { it.isDigit() || it == '.' }
        val parsed = filtered.toDoubleOrNull()
        _uiState.update { state ->
            val coin = state.activeCoin
            val target = state.settings.displayCurrency
            val cryptoAmount = if (parsed != null && parsed > 0.0) {
                state.exchangeRates.convertToCoin(parsed, target, coin)?.let {
                    roundForBetStep(it, coin, useExactCrypto = !isPureFiat(coin))
                } ?: state.betAmount
            } else {
                0.0
            }
            state.copy(
                betFiatText = filtered,
                isEditingFiatBet = true,
                betAmount = cryptoAmount.coerceAtLeast(0.0),
                betAmountText = formatBetExact(cryptoAmount.coerceAtLeast(0.0), coin, !isPureFiat(coin))
            )
        }
        persistDiceState()
    }

    private fun useExactCryptoForState(state: DiceUiState): Boolean =
        !isPureFiat(state.activeCoin) &&
            state.settings.displayCurrency != DisplayCurrency.OFF &&
            state.exchangeRates.ratePerCoin(state.activeCoin, state.settings.displayCurrency) != null

    private fun roundForBetStep(value: Double, coin: CoinInfo, useExactCrypto: Boolean): Double {
        if (!value.isFinite() || value <= 0.0) return 0.0
        val decimals = if (useExactCrypto) effectiveBetDecimals(coin) else coin.decimals
        return BigDecimal.valueOf(value)
            .setScale(decimals, RoundingMode.HALF_UP)
            .toDouble()
    }

    private fun formatBetExact(value: Double, coin: CoinInfo, useExactCrypto: Boolean): String {
        val decimals = if (useExactCrypto) effectiveBetDecimals(coin) else coin.decimals
        return String.format(Locale.US, "%.${decimals}f", value.coerceAtLeast(0.0))
    }

    fun halveBet() {
        val state = _uiState.value
        val coin = state.activeCoin
        val exactCrypto = useExactCryptoForState(state)
        if (state.betAmount <= 0.0) {
            _uiState.update {
                it.copy(
                    betAmount = 0.0,
                    betAmountText = formatBetExact(0.0, coin, exactCrypto),
                    isEditingFiatBet = false,
                    betFiatText = ""
                )
            }
            persistDiceState()
            return
        }
        val unit = if (exactCrypto) 0.00000001 else SupportedCoins.minUnit(coin)
        val factor = state.settings.betStepFactor.coerceAtLeast(1.01)
        val next = (state.betAmount / factor).coerceAtLeast(0.0)
        var rounded = roundForBetStep(next, coin, exactCrypto)
        if (rounded >= state.betAmount) {
            rounded = if (next < unit) 0.0 else roundForBetStep((state.betAmount - unit).coerceAtLeast(0.0), coin, exactCrypto)
        }
        val finalAmount = rounded.coerceAtLeast(0.0)
        _uiState.update {
            it.copy(
                betAmount = finalAmount,
                betAmountText = formatBetExact(finalAmount, coin, exactCrypto),
                isEditingFiatBet = false,
                betFiatText = ""
            )
        }
        persistDiceState()
    }

    fun doubleBet() {
        val state = _uiState.value
        if (!state.settings.betStepEnabled) return
        val coin = state.activeCoin
        val exactCrypto = useExactCryptoForState(state)
        if (state.betAmount <= 0.0) {
            val unit = if (exactCrypto) 0.00000001 else SupportedCoins.minUnit(coin)
            _uiState.update {
                it.copy(
                    betAmount = unit,
                    betAmountText = formatBetExact(unit, coin, exactCrypto),
                    isEditingFiatBet = false,
                    betFiatText = ""
                )
            }
            persistDiceState()
            return
        }
        val factor = state.settings.betStepFactor.coerceIn(1.01, 1000.0)
        val unit = if (exactCrypto) 0.00000001 else SupportedCoins.minUnit(coin)
        val next = (state.betAmount * factor).coerceAtLeast(0.0)
        var rounded = roundForBetStep(next, coin, exactCrypto)
        if (factor > 1.0 && rounded <= state.betAmount) {
            rounded = roundForBetStep(state.betAmount + unit, coin, exactCrypto)
        }
        if (state.settings.maxBetLimit > 0.0) {
            rounded = roundForBetStep(rounded.coerceAtMost(state.settings.maxBetLimit), coin, exactCrypto)
        } else if (!state.settings.allowZeroBalance && state.activeBalance > 0.0) {
            rounded = roundForBetStep(rounded.coerceAtMost(state.activeBalance), coin, exactCrypto)
        }
        _uiState.update {
            it.copy(
                betAmount = rounded,
                betAmountText = formatBetExact(rounded, coin, exactCrypto),
                isEditingFiatBet = false,
                betFiatText = ""
            )
        }
        persistDiceState()
    }

    // ---- Settings & Editable Multiplier (all instant auto-save!) ----
    fun updateBetStepFactor(factor: Double) {
        val safe = factor.coerceIn(1.01, 1000.0)
        _uiState.update { state ->
            val updated = state.settings.copy(betStepFactor = safe)
            settingsRepo.saveMultiplierSettings(updated)
            state.copy(settings = updated)
        }
    }

    fun updateBetStepEnabled(enabled: Boolean) {
        _uiState.update { state ->
            val updated = state.settings.copy(betStepEnabled = enabled)
            settingsRepo.saveMultiplierSettings(updated)
            state.copy(settings = updated)
        }
    }

    fun updateSettings(newSettings: MultiplierSettings, showBanner: Boolean = false) {
        val sanitized = newSettings.copy(
            betStepFactor = newSettings.betStepFactor.coerceIn(1.01, 1000.0)
        )
        settingsRepo.saveMultiplierSettings(sanitized)
        _uiState.update { state ->
            val payoutBase = (100.0 - sanitized.houseEdgePercent).coerceIn(50.0, 100.0)
            val newMult = if (sanitized.customMultiplierOverride) {
                sanitized.lockedMultiplier.coerceIn(1.0102, 99000.0)
            } else {
                (payoutBase / state.winChance).coerceIn(1.0102, 99000.0)
            }
            val newChance = if (sanitized.customMultiplierOverride) {
                state.winChance
            } else {
                (payoutBase / newMult).coerceIn(0.01, 98.0)
            }
            val newTarget = if (state.rollCondition == RollCondition.OVER) {
                (100.0 - newChance).coerceIn(0.01, 99.99)
            } else {
                newChance.coerceIn(0.01, 99.99)
            }
            val stepText = if (sanitized.betStepFactor % 1.0 == 0.0) {
                sanitized.betStepFactor.toInt().toString()
            } else {
                String.format(Locale.US, "%.2f", sanitized.betStepFactor).trimEnd('0').trimEnd('.')
            }
            state.copy(
                settings = sanitized,
                statsVisible = sanitized.showLiveStats,
                multiplier = newMult,
                multiplierText = formatMult(newMult),
                winChance = newChance,
                winChanceText = formatChance(newChance),
                target = newTarget,
                targetText = formatTarget(newTarget),
                statusBanner = if (showBanner) {
                    "Saved • Button: ${stepText}× | Edge: ${String.format(Locale.US, "%.2f", sanitized.houseEdgePercent)}%"
                } else {
                    state.statusBanner
                }
            )
        }
        val latest = _uiState.value
        if (latest.isAutoRunning) {
            if (latest.settings.notifPanelEnabled) {
                syncBackgroundNotification(force = true, startIfStopped = true)
            } else {
                BackgroundBotService.stop(getApplication())
            }
        }
    }

    // ---- Quick Settings Popover Actions ----
    fun updateSoundVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _uiState.update { state ->
            val updated = state.settings.copy(soundVolume = clamped)
            settingsRepo.saveMultiplierSettings(updated)
            state.copy(settings = updated)
        }
    }

    fun toggleMute() {
        val current = _uiState.value.settings.soundVolume
        updateSoundVolume(if (current > 0f) 0f else 0.7f)
    }

    fun toggleInstantBet() {
        _uiState.update { state ->
            val next = !state.settings.instantBet
            val updated = state.settings.copy(instantBet = next)
            settingsRepo.saveMultiplierSettings(updated)
            state.copy(
                settings = updated,
                statusBanner = if (next) "Instant Bet enabled" else "Instant Bet disabled"
            )
        }
    }

    fun toggleAnimations() {
        _uiState.update { state ->
            val next = !state.settings.animationsEnabled
            val updated = state.settings.copy(animationsEnabled = next)
            settingsRepo.saveMultiplierSettings(updated)
            state.copy(
                settings = updated,
                statusBanner = if (next) "Animations enabled" else "Animations disabled"
            )
        }
    }

    fun toggleHotkeys() {
        _uiState.update { state ->
            val next = !state.settings.hotkeysEnabled
            val updated = state.settings.copy(hotkeysEnabled = next)
            settingsRepo.saveMultiplierSettings(updated)
            state.copy(
                settings = updated,
                statusBanner = if (next) "Hotkeys enabled" else "Hotkeys disabled"
            )
        }
    }

    fun setMaxBetSettings(enabled: Boolean, limit: Double) {
        val safeLimit = limit.coerceAtLeast(0.0)
        _uiState.update { state ->
            val updated = state.settings.copy(
                maxBetEnabled = enabled,
                maxBetLimit = safeLimit
            )
            settingsRepo.saveMultiplierSettings(updated)
            state.copy(
                settings = updated,
                showMaxBetDialog = false,
                statusBanner = when {
                    enabled && safeLimit > 0.0 -> "Max Bet limit set: ${SupportedCoins.formatAmount(safeLimit, state.activeCoin)}"
                    enabled -> "Max Bet enabled (uses full balance)"
                    else -> "Max Bet disabled"
                }
            )
        }
    }

    fun applyMaxBetNow() {
        val state = _uiState.value
        val coin = state.activeCoin
        val target = when {
            state.settings.maxBetLimit > 0.0 -> state.settings.maxBetLimit
            state.activeBalance > 0.0 -> state.activeBalance
            state.betAmount > 0.0 -> state.betAmount
            else -> SupportedCoins.minUnit(coin)
        }
        val rounded = roundForCoin(target.coerceAtLeast(0.0), coin)
        _uiState.update {
            it.copy(
                betAmount = rounded,
                betAmountText = formatBet(rounded, coin),
                showMaxBetDialog = false,
                statusBanner = "Bet set to max: ${SupportedCoins.formatAmount(rounded, coin)}"
            )
        }
    }

    private fun playRollTone(isWin: Boolean, volume: Float) {
        val settings = _uiState.value.settings
        if (isWin) {
            SoundEffectsPlayer.playWin(settings.winSound, volume)
        } else {
            SoundEffectsPlayer.playLoss(settings.lossSound, volume)
        }
    }

    private fun hasNotificationPermission(): Boolean {
        val ctx = getApplication<Application>()
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun buildBgPayload(state: DiceUiState): BackgroundStatsPayload {
        val coin = state.activeCoin
        val targetCurrency = state.settings.displayCurrency
        val canConvert = targetCurrency != DisplayCurrency.OFF &&
            !coin.code.equals(targetCurrency.code, ignoreCase = true) &&
            state.exchangeRates.ratePerCoin(coin, targetCurrency) != null
        val targetOffset = state.settings.effectiveTargetProfitOffset()
        val conversionRate = if (canConvert) {
            state.exchangeRates.ratePerCoin(coin, targetCurrency)
        } else null
        val displayProfitVal = if (conversionRate != null) {
            (state.sessionProfit * conversionRate) - targetOffset
        } else {
            state.sessionProfit - targetOffset
        }
        val displayProfitPositive = displayProfitVal >= 0.0
        val displayProfitHistory = adjustedProfitHistory(
            rawHistory = state.profitHistory,
            targetOffset = targetOffset,
            displayScale = conversionRate ?: 1.0
        )
        val profitText = if (canConvert) {
            formatSignedDisplayAmount(displayProfitVal, targetCurrency, includePlus = true)
        } else {
            SupportedCoins.formatProfit(displayProfitVal, coin, includePlus = true)
        }
        val wageredText = if (canConvert) {
            val conv = state.exchangeRates.convert(state.sessionWagered, coin, targetCurrency) ?: 0.0
            formatDisplayAmount(conv, targetCurrency)
        } else {
            SupportedCoins.formatAmount(state.sessionWagered, coin)
        }
        val balText = if (canConvert) {
            val conv = state.exchangeRates.convert(state.activeBalance, coin, targetCurrency) ?: 0.0
            formatDisplayAmount(conv, targetCurrency)
        } else {
            SupportedCoins.formatAmount(state.activeBalance, coin)
        }
        val betText = if (canConvert) {
            val conv = state.exchangeRates.convert(state.betAmount, coin, targetCurrency) ?: 0.0
            formatDisplayAmount(conv, targetCurrency)
        } else {
            SupportedCoins.formatAmount(state.betAmount, coin)
        }
        val displayCoinCode = if (canConvert) targetCurrency.code else coin.code
        return BackgroundStatsPayload(
            title = "Stake • Live AutoBet",
            profitText = profitText,
            isPositive = displayProfitPositive,
            wageredText = wageredText,
            balanceText = balText,
            betAmountText = betText,
            coinCode = displayCoinCode,
            wins = state.sessionWins,
            losses = state.sessionLosses,
            curStreak = state.consecutiveLosses,
            maxStreak = state.maxConsecutiveLosses,
            profitHistory = displayProfitHistory,
            showStatusIcon = state.settings.notifStatusIconEnabled,
            isAutoRunning = state.isAutoRunning
        )
    }

    private fun syncBackgroundNotification(force: Boolean = false, startIfStopped: Boolean = false) {
        val state = _uiState.value
        if (!state.settings.notifPanelEnabled || !state.isAutoRunning) return
        if (!hasNotificationPermission()) return
        val now = System.currentTimeMillis()
        if (!force && now - lastBgNotifUpdateMs < 280L) return
        lastBgNotifUpdateMs = now
        val ctx = getApplication<Application>()
        val payload = buildBgPayload(state)
        if (startIfStopped || !BackgroundBotService.isRunning.value) {
            BackgroundBotService.start(ctx, payload)
        } else {
            BackgroundBotService.update(ctx, payload)
        }
    }

    // ---- AutoBet & Bot Strategy ----
    fun updateAutoConfig(config: AutoBetConfig) {
        settingsRepo.saveAutoBetConfig(config)
        _uiState.update { it.copy(autoConfig = config) }
    }

    fun applyBotStrategy(strategy: BotStrategy) {
        _uiState.update { state ->
            val updated = when (strategy) {
                BotStrategy.FLAT -> state.autoConfig.copy(
                    strategy = strategy,
                    onWinIncrease = false,
                    onWinPercent = 0.0,
                    onLossIncrease = false,
                    onLossPercent = 0.0
                )
                BotStrategy.MARTINGALE -> state.autoConfig.copy(
                    strategy = strategy,
                    advancedEnabled = true,
                    onWinIncrease = false,
                    onWinPercent = 0.0,
                    onLossIncrease = true,
                    onLossPercent = 100.0
                )
                BotStrategy.ANTI_MARTINGALE -> state.autoConfig.copy(
                    strategy = strategy,
                    advancedEnabled = true,
                    onWinIncrease = true,
                    onWinPercent = 100.0,
                    onLossIncrease = false,
                    onLossPercent = 0.0
                )
                BotStrategy.DALEMBERT -> state.autoConfig.copy(
                    strategy = strategy,
                    advancedEnabled = true,
                    onWinIncrease = false,
                    onLossIncrease = true
                )
                BotStrategy.FIBONACCI -> state.autoConfig.copy(
                    strategy = strategy,
                    advancedEnabled = true
                )
                BotStrategy.CUSTOM -> state.autoConfig.copy(strategy = strategy, advancedEnabled = true)
            }
            settingsRepo.saveAutoBetConfig(updated)
            state.copy(
                autoConfig = updated,
                showStrategySheet = false,
                statusBanner = "Strategy set: ${strategy.displayName}"
            )
        }
    }

    // ---- Live stats ----
    fun resetStats() {
        sessionProfitExact = BigDecimal.ZERO
        sessionWageredExact = BigDecimal.ZERO
        val activeCode = _uiState.value.activeCoin.code
        sessionBaseBalanceExact = exactBalances[activeCode]
            ?: BigDecimal.valueOf(_uiState.value.activeBalance)
        _uiState.update {
            it.copy(
                recentRolls = emptyList(),
                profitHistory = listOf(0.0),
                sessionProfit = 0.0,
                sessionWagered = 0.0,
                sessionWins = 0,
                sessionLosses = 0,
                consecutiveLosses = 0,
                maxConsecutiveLosses = 0,
                bustAlertText = null,
                lastRoll = null
            )
        }
    }

    // ---- Betting Execution (Zero Balance Allowed!) ----
    fun onPrimaryBetButtonClicked() {
        val state = _uiState.value
        if (state.betMode == BetMode.MANUAL) {
            if (!state.isRolling && !isRollInFlight.get()) {
                viewModelScope.launch { executeSingleRoll() }
            }
        } else {
            if (state.isAutoRunning) {
                stopAutoBet()
            } else {
                startAutoBet()
            }
        }
    }

    private fun startAutoBet() {
        val initial = _uiState.value
        if (!initial.settings.allowZeroBalance && initial.betAmount > initial.activeBalance && initial.betAmount > 0) {
            _uiState.update { it.copy(statusBanner = "Insufficient balance for bet amount.") }
            return
        }
        baseAutoBetAmount = initial.betAmount
        fibIndex = 0
        val count = initial.autoConfig.numberOfBets
        _uiState.update {
            it.copy(
                isAutoRunning = true,
                autoBetsRemaining = count,
                statusBanner = null
            )
        }
        syncBackgroundNotification(force = true, startIfStopped = true)

        autoBetJob?.cancel()
        autoBetJob = viewModelScope.launch {
            var remaining = count
            val infinite = count == 0
            while (_uiState.value.isAutoRunning && (infinite || remaining > 0)) {
                val result = executeSingleRoll()
                if (result == null) {
                    stopAutoBet()
                    break
                }
                if (!infinite) {
                    remaining -= 1
                }

                val current = _uiState.value
                val cfg = current.autoConfig

                // Stop conditions
                if (cfg.stopOnProfit > 0 && current.sessionProfit >= cfg.stopOnProfit) {
                    if (!infinite) _uiState.update { it.copy(autoBetsRemaining = remaining) }
                    stopAutoBet()
                    break
                }
                if (cfg.stopOnLoss > 0 && current.sessionProfit <= -abs(cfg.stopOnLoss)) {
                    if (!infinite) _uiState.update { it.copy(autoBetsRemaining = remaining) }
                    stopAutoBet()
                    break
                }
                if (current.settings.stopAutoBetOnStreakEnabled &&
                    current.settings.stopAutoBetStreakTarget > 0 &&
                    current.consecutiveLosses >= current.settings.stopAutoBetStreakTarget
                ) {
                    if (!infinite) _uiState.update { it.copy(autoBetsRemaining = remaining) }
                    stopAutoBet()
                    break
                }
                if (cfg.maxConsecutiveLosses > 0 && current.consecutiveLosses >= cfg.maxConsecutiveLosses) {
                    if (!infinite) _uiState.update { it.copy(autoBetsRemaining = remaining) }
                    stopAutoBet()
                    break
                }

                // Switch Over/Under on loss streak
                if (!result.isWin && cfg.switchConditionEveryNLosses > 0 &&
                    current.consecutiveLosses % cfg.switchConditionEveryNLosses == 0
                ) {
                    toggleRollCondition()
                }

                // Adjust next bet size per strategy and commit remaining count in a single state update
                if (cfg.advancedEnabled) {
                    val nextBet = computeNextAutoBetAmount(result.isWin, current.betAmount, cfg)
                    val clampedBet = if (current.settings.maxBetLimit > 0.0) {
                        nextBet.coerceIn(0.0, current.settings.maxBetLimit)
                    } else if (!current.settings.allowZeroBalance && current.activeBalance > 0.0) {
                        nextBet.coerceIn(0.0, current.activeBalance)
                    } else {
                        nextBet.coerceAtLeast(0.0)
                    }

                    // Auto-fix on bust if enabled in settings
                    val finalBet = if (!result.isWin && current.settings.suggestionAutoFixOnBust &&
                        current.consecutiveLosses >= current.settings.suggestionStreakTarget
                    ) {
                        current.settings.suggestionBaseBet.coerceAtLeast(0.0)
                    } else {
                        clampedBet
                    }

                    val rounded = roundForCoin(finalBet, current.activeCoin)
                    _uiState.update {
                        it.copy(
                            autoBetsRemaining = if (!infinite) remaining else it.autoBetsRemaining,
                            betAmount = rounded,
                            betAmountText = formatBet(rounded, current.activeCoin)
                        )
                    }
                } else if (!infinite) {
                    _uiState.update { it.copy(autoBetsRemaining = remaining) }
                }

                val waitMs = when {
                    current.settings.instantBet -> 25L
                    current.settings.animationsEnabled -> maxOf(current.settings.betDelayMs, 240L).coerceIn(240L, 5000L)
                    else -> current.settings.betDelayMs.coerceIn(60L, 5000L)
                }
                delay(waitMs)
            }
            if (_uiState.value.isAutoRunning) {
                stopAutoBet()
            }
        }
    }

    fun startAutoBetFromNotification() {
        val state = _uiState.value
        if (state.isAutoRunning) return
        if (state.betMode != BetMode.AUTO) {
            _uiState.update { it.copy(betMode = BetMode.AUTO) }
        }
        startAutoBet()
    }

    fun stopAutoBet(keepNotification: Boolean = _uiState.value.settings.notifPanelEnabled) {
        autoBetJob?.cancel()
        autoBetJob = null
        _uiState.update {
            it.copy(
                isAutoRunning = false,
                isRolling = isRollInFlight.get()
            )
        }
        val state = _uiState.value
        exactBalances[state.activeCoin.code]?.let {
            settingsRepo.saveCachedBalanceExact(state.activeCoin.code, it)
            lastBalancePersistMs = System.currentTimeMillis()
        }
        if (keepNotification && state.settings.notifPanelEnabled && hasNotificationPermission()) {
            BackgroundBotService.showPaused(getApplication(), buildBgPayload(state))
        } else {
            BackgroundBotService.stop(getApplication())
        }
        // Reconcile immediately with the server the moment AutoBet stops
        if (!isRollInFlight.get()) {
            syncBalancesQuietly(force = true)
        }
    }

    private fun computeNextAutoBetAmount(
        isWin: Boolean,
        currentBet: Double,
        cfg: AutoBetConfig
    ): Double {
        return when (cfg.strategy) {
            BotStrategy.FLAT -> baseAutoBetAmount
            BotStrategy.DALEMBERT -> {
                if (isWin) (currentBet - baseAutoBetAmount).coerceAtLeast(baseAutoBetAmount)
                else currentBet + baseAutoBetAmount
            }
            BotStrategy.FIBONACCI -> {
                fibIndex = if (isWin) (fibIndex - 2).coerceAtLeast(0)
                else (fibIndex + 1).coerceAtMost(fibSeq.lastIndex)
                baseAutoBetAmount * fibSeq[fibIndex]
            }
            BotStrategy.MARTINGALE, BotStrategy.ANTI_MARTINGALE, BotStrategy.CUSTOM -> {
                if (isWin) {
                    if (cfg.onWinIncrease && cfg.onWinPercent > 0.0) {
                        currentBet * (1.0 + cfg.onWinPercent / 100.0)
                    } else {
                        baseAutoBetAmount
                    }
                } else {
                    if (cfg.onLossIncrease && cfg.onLossPercent > 0.0) {
                        currentBet * (1.0 + cfg.onLossPercent / 100.0)
                    } else {
                        baseAutoBetAmount
                    }
                }
            }
        }
    }

    private suspend fun executeSingleRoll(): RollResult? {
        if (!isRollInFlight.compareAndSet(false, true)) return null
        balanceSyncJob?.cancel()
        balanceSyncJob = null
        var committed = false
        try {
            val state = _uiState.value
            val coin = state.activeCoin
            val typedBet = state.betAmountText.toDoubleOrNull()
            val rawAmount = if (typedBet != null && typedBet >= 0.0) typedBet else state.betAmount
            val amount = roundForCoin(rawAmount.coerceAtLeast(0.0), coin)
            val cleanTarget = ((state.target * 100.0).roundToLong() / 100.0).coerceIn(0.01, 99.99)

            if (amount != state.betAmount) {
                _uiState.update { it.copy(betAmount = amount) }
            }

            if (!state.settings.allowZeroBalance && amount > state.activeBalance && amount > 0) {
                _uiState.update { it.copy(statusBanner = "Insufficient ${coin.code} balance.", isRolling = false) }
                return null
            }

            // If user has a saved token that hasn't connected yet, reconnect cleanly before failing
            var apiCfg = state.apiConfig
            if ((!apiCfg.isLiveMode || !apiCfg.isConnected) && apiCfg.apiToken.isNotBlank()) {
                _uiState.update { it.copy(isRolling = true, statusBanner = "Connecting to ${apiCfg.mirrorDomain}...") }
                val reconnect = apiClient.fetchAccountAndBalances(apiCfg.mirrorDomain, apiCfg.apiToken)
                val reconnectedOk = reconnect.fold(
                    onSuccess = { snapshot ->
                        val workingMirror = snapshot.effectiveMirror.ifBlank { apiCfg.mirrorDomain }
                        settingsRepo.saveMirrorDomain(workingMirror)
                        if (snapshot.username.isNotBlank()) settingsRepo.saveApiUsername(snapshot.username)
                        _uiState.update { s ->
                            balanceMutationVersion += 1L
                            val merged = mergeAndSaveBalancesExact(s.balances, snapshot.balances, snapshot.balancesExact)
                            val activeCode = s.activeCoin.code
                            val hasSessionBets = (s.sessionWins + s.sessionLosses) > 0
                            exactBalances[activeCode]?.let { synced ->
                                sessionBaseBalanceExact = if (hasSessionBets) {
                                    normalizeScale(synced.subtract(sessionProfitExact))
                                } else {
                                    synced
                                }
                            }
                            s.copy(
                                balances = merged,
                                apiConfig = s.apiConfig.copy(
                                    mirrorDomain = workingMirror,
                                    isConnected = true,
                                    isLiveMode = true,
                                    isConnecting = false,
                                    username = snapshot.username.ifBlank { s.apiConfig.username },
                                    lastError = null
                                )
                            )
                        }
                        true
                    },
                    onFailure = { error ->
                        _uiState.update { s ->
                            s.copy(
                                isRolling = false,
                                apiConfig = s.apiConfig.copy(
                                    isConnected = false,
                                    isLiveMode = false,
                                    isConnecting = false,
                                    lastError = error.message ?: "Connection failed"
                                )
                            )
                        }
                        false
                    }
                )
                if (!reconnectedOk) return null
                apiCfg = _uiState.value.apiConfig
            }

            if (!apiCfg.isLiveMode || !apiCfg.isConnected || apiCfg.apiToken.isBlank()) {
                _uiState.update {
                    it.copy(
                        isRolling = false,
                        showApiLoginSheet = true,
                        statusBanner = "Connect API first to place bets."
                    )
                }
                return null
            }

            if (!state.isAutoRunning || state.statusBanner != null) {
                _uiState.update { it.copy(isRolling = !state.isAutoRunning, statusBanner = null) }
            }

            var rollFailedAfterSend = false
            var rollProfitExact = BigDecimal.ZERO
            var rollAmountExact = BigDecimal.ZERO

            val rollResult: RollResult? = try {
                val apiOutcome = apiClient.placeDiceRoll(
                    mirrorDomain = apiCfg.mirrorDomain,
                    apiToken = apiCfg.apiToken,
                    amount = amount,
                    amountDecimals = coin.decimals,
                    target = cleanTarget,
                    condition = state.rollCondition,
                    currencyApiCode = coin.apiCode
                )
                apiOutcome.fold(
                    onSuccess = { remote ->
                        rollAmountExact = normalizeScale(remote.amountExact)
                        val payoutExact = normalizeScale(remote.payoutExact)
                        rollProfitExact = normalizeScale(payoutExact.subtract(rollAmountExact))
                        val isWin = if (rollAmountExact.compareTo(BigDecimal.ZERO) == 0) {
                            remote.payoutMultiplierExact.compareTo(BigDecimal.ZERO) > 0
                        } else {
                            rollProfitExact.compareTo(BigDecimal.ZERO) > 0
                        }
                        RollResult(
                            id = remote.id.ifEmpty { UUID.randomUUID().toString() },
                            roll = remote.roll,
                            target = cleanTarget,
                            condition = state.rollCondition,
                            multiplier = if (remote.payoutMultiplier > 0) remote.payoutMultiplier else state.multiplier,
                            amount = exactToDouble(rollAmountExact),
                            profit = exactToDouble(rollProfitExact),
                            isWin = isWin,
                            coinCode = coin.code,
                            nonce = (state.lastRoll?.nonce ?: 0L) + 1L,
                            isLiveApi = true
                        )
                    },
                    onFailure = { error ->
                        rollFailedAfterSend = true
                        _uiState.update {
                            it.copy(
                                isRolling = false,
                                statusBanner = error.message ?: "API roll failed"
                            )
                        }
                        null
                    }
                )
            } catch (e: Exception) {
                rollFailedAfterSend = true
                _uiState.update {
                    it.copy(
                        isRolling = false,
                        statusBanner = e.message ?: "Bet failed. Please retry."
                    )
                }
                null
            }

            if (rollResult == null) {
                isRollInFlight.set(false)
                if (rollFailedAfterSend) {
                    // Resync immediately with server in case Stake processed the bet before timeout/failure
                    syncBalancesQuietly(force = true)
                }
                return null
            }

            var shouldFireStreakNotif = false
            var firedStreakCount = 0
            var streakTargetValue = 0
            var updatedCoinBalanceExact = BigDecimal.ZERO

            // Commit balance, profit, wagered, version bump, and isRolling=false atomically
            _uiState.update { current ->
                balanceMutationVersion += 1L
                val targetCoinCode = rollResult.coinCode
                val prevBalExact = exactBalances[targetCoinCode]
                    ?: BigDecimal.valueOf(current.balances[targetCoinCode] ?: 0.0)
                if (current.activeCoin.code != targetCoinCode) {
                    val nextOtherBal = computeExpectedSessionBalance(prevBalExact, rollProfitExact)
                    exactBalances[targetCoinCode] = nextOtherBal
                    updatedCoinBalanceExact = nextOtherBal
                    val updatedBalances = current.balances.toMutableMap().apply {
                        put(targetCoinCode, exactToDouble(nextOtherBal))
                    }
                    return@update current.copy(
                        balances = updatedBalances,
                        isRolling = false
                    )
                }
                if ((current.sessionWins == 0 && current.sessionLosses == 0) || sessionBaseBalanceExact == null) {
                    sessionBaseBalanceExact = prevBalExact
                }
                sessionProfitExact = normalizeScale(sessionProfitExact.add(rollProfitExact))
                sessionWageredExact = normalizeScale(sessionWageredExact.add(rollAmountExact))
                val nextBalExact = computeExpectedSessionBalance(
                    sessionBaseBalanceExact ?: prevBalExact,
                    sessionProfitExact
                )
                exactBalances[targetCoinCode] = nextBalExact
                updatedCoinBalanceExact = nextBalExact
                lastRollCommitMs = System.currentTimeMillis()
                val updatedBalances = current.balances.toMutableMap().apply {
                    put(targetCoinCode, exactToDouble(nextBalExact))
                }
                val newSessionProfit = exactToDouble(sessionProfitExact)
                val newSessionWagered = exactToDouble(sessionWageredExact)
                val updatedHistory = (current.recentRolls + rollResult).takeLast(50)
                val appendedSeries = current.profitHistory + newSessionProfit
                val newProfitSeries = if (appendedSeries.size > 1_200) {
                    com.example.service.ProfitGraphBitmapRenderer.downsampleSeries(appendedSeries, maxPoints = 600)
                } else {
                    appendedSeries
                }
                val nextStreak = if (rollResult.isWin) 0 else current.consecutiveLosses + 1
                val nextMaxStreak = maxOf(current.maxConsecutiveLosses, nextStreak)

                streakTargetValue = current.settings.suggestionStreakTarget
                val isTargetStreakHit = streakTargetValue > 0 && nextStreak >= streakTargetValue
                val alert = if (!rollResult.isWin && isTargetStreakHit) {
                    "Grey Streak Alert: $nextStreak in a row!"
                } else {
                    null
                }
                if (alert != null && nextStreak == streakTargetValue) {
                    shouldFireStreakNotif = true
                    firedStreakCount = nextStreak
                }

                current.copy(
                    balances = updatedBalances,
                    lastRoll = rollResult,
                    recentRolls = updatedHistory,
                    profitHistory = newProfitSeries,
                    sessionProfit = newSessionProfit,
                    sessionWagered = newSessionWagered,
                    sessionWins = current.sessionWins + if (rollResult.isWin) 1 else 0,
                    sessionLosses = current.sessionLosses + if (rollResult.isWin) 0 else 1,
                    consecutiveLosses = nextStreak,
                    maxConsecutiveLosses = nextMaxStreak,
                    bustAlertText = alert,
                    statusBanner = null,
                    notifications = emptyList(),
                    isRolling = false
                )
            }
            committed = true
            isRollInFlight.set(false)

            val afterState = _uiState.value
            // Push balance + profit to floating overlay immediately before audio, disk persistence, or notifications
            if (FloatingWindowService.isShowing.value) {
                FloatingWindowService.updateState(buildFloatingWindowState(afterState, useBustCache = true))
            }
            val nowMs = System.currentTimeMillis()
            if (!afterState.isAutoRunning || nowMs - lastBalancePersistMs >= 1_000L) {
                lastBalancePersistMs = nowMs
                settingsRepo.saveCachedBalanceExact(rollResult.coinCode, updatedCoinBalanceExact)
            }
            playRollTone(rollResult.isWin, afterState.settings.soundVolume)

            val streakHitNow = !rollResult.isWin && streakTargetValue > 0 && afterState.consecutiveLosses >= streakTargetValue
            if (streakHitNow) {
                if (afterState.settings.streakVibrationEnabled) {
                    SoundEffectsPlayer.triggerStreakVibration(getApplication())
                }
                SoundEffectsPlayer.playStreakAlert(
                    option = afterState.settings.streakSound,
                    volume = maxOf(afterState.settings.soundVolume, 0.90f)
                )
            }

            if (afterState.isAutoRunning && afterState.settings.notifPanelEnabled) {
                syncBackgroundNotification(force = shouldFireStreakNotif)
            }

            if (!afterState.isAutoRunning) {
                syncBalancesQuietly(force = true)
            } else if (nowMs - lastServerSyncRequestMs >= 750L) {
                syncBalancesQuietly(force = true, allowDuringAuto = true)
            }
            return rollResult
        } finally {
            isRollInFlight.set(false)
            if (!committed && _uiState.value.isRolling) {
                _uiState.update { it.copy(isRolling = false) }
            }
        }
    }

    private fun mergeAndSaveBalancesExact(
        existing: Map<String, Double>,
        incoming: Map<String, Double>,
        incomingExact: Map<String, BigDecimal>
    ): Map<String, Double> {
        val merged = SupportedCoins.all.associate { it.code to (existing[it.code] ?: 0.0) }.toMutableMap()
        if (incomingExact.isNotEmpty()) {
            incomingExact.forEach { (code, amountBd) ->
                val safeBd = normalizeScale(amountBd).let {
                    if (it.compareTo(BigDecimal.ZERO) < 0) BigDecimal.ZERO else it
                }
                exactBalances[code] = safeBd
                merged[code] = exactToDouble(safeBd)
            }
            settingsRepo.saveCachedBalancesExact(exactBalances)
        } else if (incoming.isNotEmpty()) {
            incoming.forEach { (code, amount) ->
                if (amount.isFinite()) {
                    val safeBd = normalizeScale(BigDecimal.valueOf(amount.coerceAtLeast(0.0)))
                    exactBalances[code] = safeBd
                    merged[code] = exactToDouble(safeBd)
                }
            }
            settingsRepo.saveCachedBalancesExact(exactBalances)
        }
        return merged
    }

    private fun scheduleSettledBalanceSync() {
        syncBalancesQuietly(force = true)
    }

    private fun syncBalancesQuietly(force: Boolean = false, allowDuringAuto: Boolean = false) {
        val currentState = _uiState.value
        val cfg = currentState.apiConfig
        if (!cfg.isLiveMode || !cfg.isConnected || cfg.apiToken.isBlank()) return
        if (isRollInFlight.get() || currentState.isRolling || (!allowDuringAuto && currentState.isAutoRunning)) return
        lastServerSyncRequestMs = System.currentTimeMillis()
        val requestVersion = balanceMutationVersion
        val requestCoin = currentState.activeCoin.code
        balanceSyncJob?.cancel()
        balanceSyncJob = viewModelScope.launch {
            apiClient.fetchAccountAndBalances(cfg.mirrorDomain, cfg.apiToken).onSuccess { snapshot ->
                if (snapshot.username.isNotBlank()) {
                    settingsRepo.saveApiUsername(snapshot.username)
                }
                var appliedServerBalance = false
                _uiState.update { state ->
                    val hasSessionBets = (state.sessionWins + state.sessionLosses) > 0
                    val serverBalExact = snapshot.balancesExact[requestCoin]
                        ?: snapshot.balances[requestCoin]?.let { BigDecimal.valueOf(it) }
                    val expectedLocalExact = sessionBaseBalanceExact?.let {
                        computeExpectedSessionBalance(it, sessionProfitExact)
                    } ?: exactBalances[requestCoin] ?: BigDecimal.valueOf(state.balances[requestCoin] ?: 0.0)
                    val msSinceRoll = if (lastRollCommitMs > 0L) {
                        System.currentTimeMillis() - lastRollCommitMs
                    } else {
                        Long.MAX_VALUE
                    }
                    // Always match server immediately on force syncs or after the short 2s settle window,
                    // while strictly guarding against overwriting a newer in-flight/committed roll.
                    val isSafeSameState = requestVersion == balanceMutationVersion &&
                        requestCoin == state.activeCoin.code &&
                        !state.isRolling &&
                        !isRollInFlight.get() &&
                        (allowDuringAuto || !state.isAutoRunning)
                    val canApply = isSafeSameState && (
                        force ||
                            allowDuringAuto ||
                            shouldAcceptServerBalanceSnapshot(
                                requestVersion = requestVersion,
                                currentVersion = balanceMutationVersion,
                                requestCoinCode = requestCoin,
                                currentCoinCode = state.activeCoin.code,
                                isRolling = state.isRolling || isRollInFlight.get() || state.isAutoRunning,
                                hasSessionBets = hasSessionBets,
                                msSinceLastRoll = msSinceRoll,
                                serverBalance = serverBalExact ?: expectedLocalExact,
                                expectedLocalBalance = expectedLocalExact
                            )
                        )
                    val merged = if (canApply) {
                        appliedServerBalance = true
                        val updated = mergeAndSaveBalancesExact(state.balances, snapshot.balances, snapshot.balancesExact)
                        val activeCode = state.activeCoin.code
                        val syncedActiveExact = exactBalances[activeCode]
                        if (syncedActiveExact != null) {
                            sessionBaseBalanceExact = if (hasSessionBets) {
                                normalizeScale(syncedActiveExact.subtract(sessionProfitExact))
                            } else {
                                syncedActiveExact
                            }
                        }
                        updated
                    } else {
                        state.balances
                    }
                    state.copy(
                        balances = merged,
                        apiConfig = state.apiConfig.copy(
                            username = snapshot.username.ifBlank { state.apiConfig.username }
                        )
                    )
                }
                if (appliedServerBalance && FloatingWindowService.isShowing.value) {
                    FloatingWindowService.updateState(buildFloatingWindowState(_uiState.value, useBustCache = true))
                }
            }
        }
    }

    // ---- API Login ----
    fun connectStakeApi(mirrorDomain: String, apiToken: String, silent: Boolean = false) {
        val cleanedToken = apiToken.trim()
        val cleanedMirror = StakeApiClient.normalizeHost(mirrorDomain)
        if (cleanedToken.isEmpty()) {
            _uiState.update {
                it.copy(apiConfig = it.apiConfig.copy(lastError = "Please paste your API token."))
            }
            return
        }
        settingsRepo.saveMirrorDomain(cleanedMirror)
        settingsRepo.saveApiToken(cleanedToken)

        _uiState.update {
            it.copy(
                apiConfig = it.apiConfig.copy(
                    mirrorDomain = cleanedMirror,
                    apiToken = cleanedToken,
                    isConnecting = true,
                    lastError = null
                )
            )
        }

        viewModelScope.launch {
            val result = apiClient.fetchAccountAndBalances(cleanedMirror, cleanedToken)
            result.fold(
                onSuccess = { snapshot ->
                    val workingMirror = snapshot.effectiveMirror.ifBlank { cleanedMirror }
                    settingsRepo.saveMirrorDomain(workingMirror)
                    if (snapshot.username.isNotBlank()) {
                        settingsRepo.saveApiUsername(snapshot.username)
                    }
                    _uiState.update { state ->
                        balanceMutationVersion += 1L
                        val mergedBalances = if (!state.isRolling && !isRollInFlight.get() && !state.isAutoRunning) {
                            val hasSessionBets = (state.sessionWins + state.sessionLosses) > 0
                            val activeCode = state.activeCoin.code
                            val updated = mergeAndSaveBalancesExact(state.balances, snapshot.balances, snapshot.balancesExact)
                            exactBalances[activeCode]?.let { synced ->
                                sessionBaseBalanceExact = if (hasSessionBets) {
                                    normalizeScale(synced.subtract(sessionProfitExact))
                                } else {
                                    synced
                                }
                            }
                            updated
                        } else {
                            state.balances
                        }
                        state.copy(
                            balances = mergedBalances,
                            apiConfig = state.apiConfig.copy(
                                mirrorDomain = workingMirror,
                                isConnecting = false,
                                isConnected = true,
                                isLiveMode = true,
                                username = snapshot.username,
                                lastError = null
                            ),
                            showApiLoginSheet = if (silent) state.showApiLoginSheet else false,
                            statusBanner = null,
                            notifications = emptyList()
                        )
                    }
                    if (FloatingWindowService.isShowing.value) {
                        FloatingWindowService.updateState(buildFloatingWindowState(_uiState.value, useBustCache = true))
                    }
                },
                onFailure = { error ->
                    _uiState.update { state ->
                        state.copy(
                            apiConfig = state.apiConfig.copy(
                                isConnecting = false,
                                isConnected = false,
                                isLiveMode = false,
                                lastError = error.message ?: "Connection failed"
                            ),
                            statusBanner = null
                        )
                    }
                }
            )
        }
    }

    private fun formatMult(v: Double): String = String.format(Locale.US, "%.4f", v)
    private fun formatChance(v: Double): String = String.format(Locale.US, "%.4f", v)
    private fun formatTarget(v: Double): String = String.format(Locale.US, "%.2f", v)
    private fun formatBet(v: Double, coin: CoinInfo): String = String.format(Locale.US, "%.${coin.decimals}f", v)

    private fun roundForCoin(value: Double, coin: CoinInfo): Double {
        if (!value.isFinite() || value <= 0.0) return 0.0
        return BigDecimal.valueOf(value)
            .setScale(coin.decimals, RoundingMode.HALF_UP)
            .toDouble()
    }

    override fun onCleared() {
        val activeCode = _uiState.value.activeCoin.code
        exactBalances[activeCode]?.let { settingsRepo.saveCachedBalanceExact(activeCode, it) }
        autoBetJob?.cancel()
        balanceRefreshJob?.cancel()
        balanceSyncJob?.cancel()
        rateRefreshJob?.cancel()
        super.onCleared()
    }

    companion object {
        internal const val BALANCE_SYNC_SETTLE_COOLDOWN_MS = 2_000L

        internal fun normalizeScale(value: BigDecimal): BigDecimal =
            value.setScale(12, RoundingMode.HALF_UP).stripTrailingZeros()

        internal fun exactToDouble(value: BigDecimal): Double =
            if (value.compareTo(BigDecimal.ZERO) == 0) 0.0 else value.toDouble()

        internal fun computeExpectedSessionBalance(
            baseBalance: BigDecimal,
            sessionProfit: BigDecimal
        ): BigDecimal = normalizeScale(baseBalance.add(sessionProfit)).let {
            if (it.compareTo(BigDecimal.ZERO) < 0) BigDecimal.ZERO else it
        }

        internal fun exactAdd(a: Double, b: Double): Double {
            if (!a.isFinite() || !b.isFinite()) return 0.0
            val res = normalizeScale(BigDecimal.valueOf(a).add(BigDecimal.valueOf(b)))
            return exactToDouble(res)
        }

        internal fun exactSubtract(a: Double, b: Double): Double {
            if (!a.isFinite() || !b.isFinite()) return 0.0
            val res = BigDecimal.valueOf(a)
                .subtract(BigDecimal.valueOf(b))
                .setScale(12, RoundingMode.HALF_UP)
                .stripTrailingZeros()
            return if (res.compareTo(BigDecimal.ZERO) == 0) 0.0 else res.toDouble()
        }

        internal fun shouldApplyBalanceSnapshot(
            requestVersion: Long,
            currentVersion: Long,
            requestCoinCode: String,
            currentCoinCode: String,
            isRolling: Boolean
        ): Boolean = requestVersion == currentVersion && requestCoinCode == currentCoinCode && !isRolling

        internal fun shouldAcceptServerBalanceSnapshot(
            requestVersion: Long,
            currentVersion: Long,
            requestCoinCode: String,
            currentCoinCode: String,
            isRolling: Boolean,
            hasSessionBets: Boolean,
            msSinceLastRoll: Long,
            serverBalance: BigDecimal,
            expectedLocalBalance: BigDecimal
        ): Boolean {
            if (!shouldApplyBalanceSnapshot(requestVersion, currentVersion, requestCoinCode, currentCoinCode, isRolling)) {
                return false
            }
            if (hasSessionBets &&
                msSinceLastRoll < BALANCE_SYNC_SETTLE_COOLDOWN_MS &&
                serverBalance.compareTo(expectedLocalBalance) != 0
            ) {
                return false
            }
            return true
        }
    }
}
