package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.DisplayCurrency
import com.example.data.formatDisplayAmount
import com.example.data.formatSignedDisplayAmount
import com.example.model.BetMode
import com.example.model.SupportedCoins
import com.example.model.adjustedProfitHistory
import com.example.model.effectiveTargetProfitOffset
import com.example.service.BackgroundBotService
import com.example.service.BackgroundStatsPayload
import com.example.service.FloatingWindowService
import com.example.ui.components.DiceArenaCard
import com.example.ui.components.LiveStatsCard
import com.example.ui.components.SettingsPopoverMenu
import com.example.ui.components.StakeBottomBar
import com.example.ui.components.StakeControlsSection
import com.example.ui.components.StakeTopHeader
import com.example.ui.sheets.ApiLoginBottomSheet
import com.example.ui.sheets.SettingsBottomSheet
import com.example.ui.sheets.StatsPopoutSheet
import com.example.ui.sheets.StrategyBottomSheet
import com.example.ui.sheets.WalletCoinsBottomSheet
import com.example.ui.theme.StakeBgApp
import com.example.ui.theme.StakeBgDeep
import com.example.ui.theme.StakeDiceTheme
import com.example.viewmodel.DiceViewModel

class MainActivity : ComponentActivity() {
    internal var onAutoSmallWindowLeave: (() -> Boolean)? = null
    internal var skipNextUserLeave: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Compatible dark system bars across all Android versions (API 24+)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(StakeBgApp.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(StakeBgDeep.toArgb())
        )
        setContent {
            StakeDiceTheme {
                DiceBotApp(
                    onBindAutoSmallWindow = { callback -> onAutoSmallWindowLeave = callback },
                    onSkipNextUserLeave = { skipNextUserLeave = true },
                    onMoveTaskToBack = { moveTaskToBack(true) }
                )
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (skipNextUserLeave) {
            skipNextUserLeave = false
            return
        }
        onAutoSmallWindowLeave?.invoke()
    }
}

@Composable
fun DiceBotApp(
    viewModel: DiceViewModel = viewModel(),
    onBindAutoSmallWindow: ((() -> Boolean)?) -> Unit = {},
    onSkipNextUserLeave: () -> Unit = {},
    onMoveTaskToBack: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var askedBatteryExemption by remember { mutableStateOf(false) }
    var hasOverlayPerm by remember { mutableStateOf(FloatingWindowService.canDrawOverlay(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current

    fun openAppInfoSettings() {
        onSkipNextUserLeave()
        runCatching {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun openOverlayPermissionScreen() {
        onSkipNextUserLeave()
        val opened = runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.isSuccess
        if (!opened) {
            openAppInfoSettings()
        }
    }

    fun launchSmallWindow(moveToBack: Boolean = true): Boolean {
        if (!FloatingWindowService.canDrawOverlay(context)) {
            openOverlayPermissionScreen()
            return false
        }
        FloatingWindowService.show(context, viewModel.currentFloatingWindowState())
        if (moveToBack) {
            onMoveTaskToBack()
        }
        return true
    }

    // Bind Home/Recents auto small-window hook to live toggle state
    DisposableEffect(state.settings.smallWindowOnBack) {
        onBindAutoSmallWindow {
            if (state.settings.smallWindowOnBack && FloatingWindowService.canDrawOverlay(context)) {
                FloatingWindowService.show(context, viewModel.currentFloatingWindowState())
                true
            } else {
                false
            }
        }
        onDispose { onBindAutoSmallWindow(null) }
    }

    // Auto-refresh balance & dismiss floating overlay whenever returning to the app
    DisposableEffect(lifecycleOwner) {
        var hasPaused = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> hasPaused = true
                Lifecycle.Event.ON_RESUME -> {
                    hasOverlayPerm = FloatingWindowService.canDrawOverlay(context)
                    FloatingWindowService.dismiss(context)
                    if (hasPaused) viewModel.refreshBalanceNow()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Stop or Start AutoBet immediately when user taps buttons on notification or lock screen
    LaunchedEffect(Unit) {
        BackgroundBotService.stopRequests.collect {
            viewModel.stopAutoBet(keepNotification = true)
        }
    }
    LaunchedEffect(Unit) {
        BackgroundBotService.startRequests.collect {
            viewModel.startAutoBetFromNotification()
        }
    }

    val targetCurrency = state.settings.displayCurrency
    val canConvert = targetCurrency != DisplayCurrency.OFF &&
        !state.activeCoin.code.equals(targetCurrency.code, ignoreCase = true) &&
        state.exchangeRates.ratePerCoin(state.activeCoin, targetCurrency) != null
    val targetProfitOffset = state.settings.effectiveTargetProfitOffset()
    val conversionRate = if (canConvert) {
        state.exchangeRates.ratePerCoin(state.activeCoin, targetCurrency)
    } else null
    val displayProfitValue = remember(state.sessionProfit, conversionRate, canConvert, targetProfitOffset) {
        if (canConvert && conversionRate != null) {
            (state.sessionProfit * conversionRate) - targetProfitOffset
        } else {
            state.sessionProfit - targetProfitOffset
        }
    }
    val displayProfitPositive = displayProfitValue >= 0.0
    val displayProfitHistory = remember(state.profitHistory, targetProfitOffset, conversionRate, canConvert) {
        adjustedProfitHistory(
            rawHistory = state.profitHistory,
            targetOffset = targetProfitOffset,
            displayScale = if (canConvert && conversionRate != null) conversionRate else 1.0
        )
    }
    val profitText = remember(displayProfitValue, state.activeCoin, targetCurrency, canConvert) {
        if (canConvert) {
            formatSignedDisplayAmount(displayProfitValue, targetCurrency, includePlus = true)
        } else {
            SupportedCoins.formatProfit(displayProfitValue, state.activeCoin, includePlus = true)
        }
    }
    val wageredText = remember(state.sessionWagered, state.activeCoin, targetCurrency, state.exchangeRates, canConvert) {
        if (canConvert) {
            val conv = state.exchangeRates.convert(state.sessionWagered, state.activeCoin, targetCurrency) ?: 0.0
            formatDisplayAmount(conv, targetCurrency)
        } else {
            SupportedCoins.formatAmount(state.sessionWagered, state.activeCoin)
        }
    }
    val balText = remember(state.activeBalance, state.activeCoin, targetCurrency, state.exchangeRates, canConvert) {
        if (canConvert) {
            val conv = state.exchangeRates.convert(state.activeBalance, state.activeCoin, targetCurrency) ?: 0.0
            formatDisplayAmount(conv, targetCurrency)
        } else {
            SupportedCoins.formatAmount(state.activeBalance, state.activeCoin)
        }
    }
    val betText = remember(state.betAmount, state.activeCoin, targetCurrency, state.exchangeRates, canConvert) {
        if (canConvert) {
            val conv = state.exchangeRates.convert(state.betAmount, state.activeCoin, targetCurrency) ?: 0.0
            formatDisplayAmount(conv, targetCurrency)
        } else {
            SupportedCoins.formatAmount(state.betAmount, state.activeCoin)
        }
    }
    val displayCoinCode = if (canConvert) targetCurrency.code else state.activeCoin.code
    val bgPayload = remember(
        profitText,
        displayProfitPositive,
        wageredText,
        balText,
        betText,
        displayCoinCode,
        state.sessionWins,
        state.sessionLosses,
        state.consecutiveLosses,
        state.maxConsecutiveLosses,
        displayProfitHistory,
        state.settings.notifStatusIconEnabled,
        state.isAutoRunning
    ) {
        BackgroundStatsPayload(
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

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        if (state.isAutoRunning && state.settings.notifPanelEnabled) {
            BackgroundBotService.start(context, bgPayload)
        }
    }

    LaunchedEffect(state.isAutoRunning, state.settings.notifPanelEnabled) {
        if (state.isAutoRunning && state.settings.notifPanelEnabled) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                BackgroundBotService.start(context, bgPayload)
            }
            if (!askedBatteryExemption && !isIgnoringBatteryOptimizations(context)) {
                askedBatteryExemption = true
                onSkipNextUserLeave()
                runCatching {
                    val intent = Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${context.packageName}")
                    )
                    context.startActivity(intent)
                }
            }
        }
    }

    val anyOverlayOpen = state.showSettingsMenu ||
        state.showSettingsSheet ||
        state.showWalletSheet ||
        state.showApiLoginSheet ||
        state.showStrategySheet ||
        state.showStatsPopout ||
        state.showCoinDropdown

    BackHandler(enabled = state.showSettingsMenu) {
        viewModel.closeSettingsMenu()
    }
    BackHandler(enabled = state.settings.smallWindowOnBack && !anyOverlayOpen) {
        launchSmallWindow(moveToBack = true)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StakeBgApp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            // Fixed Top Header: Left Current Streak | Middle Balance | Right Busted In + Login Icon
            StakeTopHeader(
                activeCoin = state.activeCoin,
                balance = state.activeBalance,
                balances = state.balances,
                balanceHidden = state.balanceHidden,
                showCoinDropdown = state.showCoinDropdown,
                isLiveConnected = state.apiConfig.isLiveMode && state.apiConfig.isConnected,
                consecutiveLosses = state.consecutiveLosses,
                maxConsecutiveLosses = state.maxConsecutiveLosses,
                streakTarget = state.settings.suggestionStreakTarget,
                betAmount = state.betAmount,
                betStepFactor = state.settings.betStepFactor,
                betStepEnabled = state.settings.betStepEnabled,
                showFlatBustIn = state.settings.showFlatBustIn,
                winChance = state.winChance,
                displayCurrency = state.settings.displayCurrency,
                exchangeRates = state.exchangeRates,
                onLogoClick = { viewModel.openSettingsSheet() },
                onOpenCoinDropdown = { viewModel.openCoinDropdown() },
                onDismissCoinDropdown = { viewModel.closeCoinDropdown() },
                onSelectCoin = viewModel::selectCoin,
                onToggleBalanceHidden = viewModel::toggleBalanceHidden,
                onWalletClick = { viewModel.openWalletSheet() },
                onProfileClick = { viewModel.openApiLoginSheet() },
                onStreakClick = { viewModel.openSettingsSheet() }
            )

            // Main single-screen content area + floating overlays
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val isUltraShort = maxHeight < 610.dp

                val contentModifier = if (isUltraShort) {
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                } else {
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                }

                Column(
                    modifier = contentModifier,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // 1. Game Arena Card (Roll Pills, Scale, Isometric Cube, Slider, Multiplier/Roll Over/Win Chance)
                    DiceArenaCard(
                        recentRolls = state.recentRolls,
                        lastRoll = state.lastRoll,
                        target = state.target,
                        rollCondition = state.rollCondition,
                        multiplierText = state.multiplierText,
                        targetText = state.targetText,
                        winChanceText = state.winChanceText,
                        customMultiplierOverride = state.settings.customMultiplierOverride,
                        animationsEnabled = state.settings.animationsEnabled,
                        instantBet = state.settings.instantBet,
                        isAutoRunning = state.isAutoRunning,
                        onSliderChange = viewModel::onSliderChanged,
                        onToggleCondition = viewModel::toggleRollCondition,
                        onMultiplierChange = viewModel::onMultiplierTextChanged,
                        onMultiplierBlur = viewModel::onMultiplierFocusLost,
                        onTargetChange = viewModel::onTargetTextChanged,
                        onTargetBlur = viewModel::onTargetFocusLost,
                        onWinChanceChange = viewModel::onWinChanceTextChanged,
                        onWinChanceBlur = viewModel::onWinChanceFocusLost,
                        onOpenMultiplierSettings = viewModel::openSettingsSheet,
                        modifier = if (isUltraShort) Modifier.height(255.dp) else Modifier.weight(1.18f)
                    )

                    // 2. Live Profit Chart & 2×2 Summary Card
                    if (state.statsVisible) {
                        LiveStatsCard(
                            activeCoin = state.activeCoin,
                            profitHistory = state.profitHistory,
                            sessionProfit = state.sessionProfit,
                            sessionWagered = state.sessionWagered,
                            sessionWins = state.sessionWins,
                            sessionLosses = state.sessionLosses,
                            isExpanded = state.statsExpanded,
                            isPinned = state.statsPinned,
                            onTogglePin = viewModel::toggleStatsPinned,
                            onResetStats = viewModel::resetStats,
                            onPopout = { viewModel.toggleStatsPopout(true) },
                            onToggleExpand = viewModel::toggleStatsExpanded,
                            onClose = viewModel::toggleStatsVisible,
                            displayCurrency = state.settings.displayCurrency,
                            exchangeRates = state.exchangeRates,
                            targetProfitOffset = targetProfitOffset,
                            modifier = when {
                                !state.statsExpanded -> Modifier.height(34.dp)
                                isUltraShort -> Modifier.height(175.dp)
                                else -> Modifier.weight(0.95f)
                            }
                        )
                    }

                    // 3. Controls Section (Bet Button, Bet Amount ½/2×, Profit on Win / AutoBet, Manual/Auto)
                    StakeControlsSection(
                        activeCoin = state.activeCoin,
                        betMode = state.betMode,
                        betAmount = state.betAmount,
                        betAmountText = state.betAmountText,
                        profitOnWin = state.profitOnWin,
                        numberOfBets = state.autoConfig.numberOfBets,
                        advancedEnabled = state.autoConfig.advancedEnabled,
                        isAutoRunning = state.isAutoRunning,
                        isRolling = state.isRolling,
                        betStepFactor = state.settings.betStepFactor,
                        betStepEnabled = state.settings.betStepEnabled,
                        displayCurrency = state.settings.displayCurrency,
                        exchangeRates = state.exchangeRates,
                        betFiatText = state.betFiatText,
                        isEditingFiatBet = state.isEditingFiatBet,
                        onFiatBetAmountChange = viewModel::onFiatBetAmountChanged,
                        dualBetButtons = state.settings.dualBetButtonsInMain,
                        onManualBetClick = viewModel::triggerManualBet,
                        onToggleAutoClick = viewModel::toggleAutoBet,
                        onPrimaryBetClick = viewModel::onPrimaryBetButtonClicked,
                        onBetAmountChange = viewModel::onBetAmountChanged,
                        onHalveBet = viewModel::halveBet,
                        onDoubleBet = viewModel::doubleBet,
                        onNumberOfBetsChange = {
                            viewModel.updateAutoConfig(state.autoConfig.copy(numberOfBets = it))
                        },
                        onToggleAdvanced = {
                            viewModel.updateAutoConfig(state.autoConfig.copy(advancedEnabled = it))
                        },
                        onSelectMode = viewModel::setBetMode,
                        onOpenStrategy = viewModel::openStrategySheet
                    )

                    Spacer(modifier = Modifier.height(2.dp))
                }

                // Outside-tap scrim for Settings Popover Menu
                if (state.showSettingsMenu) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = viewModel::closeSettingsMenu
                            )
                    )
                }

                // Floating Settings Popover Menu anchored directly above the Settings gear icon
                androidx.compose.animation.AnimatedVisibility(
                    visible = state.showSettingsMenu,
                    enter = fadeIn(tween(150)) + scaleIn(
                        initialScale = 0.92f,
                        transformOrigin = TransformOrigin(0.15f, 1f),
                        animationSpec = tween(170)
                    ),
                    exit = fadeOut(tween(110)) + scaleOut(
                        targetScale = 0.94f,
                        transformOrigin = TransformOrigin(0.15f, 1f),
                        animationSpec = tween(120)
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 8.dp, bottom = 6.dp)
                ) {
                    SettingsPopoverMenu(
                        soundVolume = state.settings.soundVolume,
                        instantBet = state.settings.instantBet,
                        animationsEnabled = state.settings.animationsEnabled,
                        onVolumeChange = viewModel::updateSoundVolume,
                        onToggleMute = viewModel::toggleMute,
                        onToggleInstantBet = viewModel::toggleInstantBet,
                        onToggleAnimations = viewModel::toggleAnimations
                    )
                }
            }

            // Fixed Bottom Utility Bar (Settings Popover, Live Stats, Suggest, Eye, Bot Settings)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StakeBgDeep)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                StakeBottomBar(
                    statsVisible = state.statsVisible,
                    balanceHidden = state.balanceHidden,
                    settingsMenuOpen = state.showSettingsMenu,
                    onSettingsClick = viewModel::toggleSettingsMenu,
                    onToggleStatsClick = viewModel::toggleStatsVisible,
                    onToggleBalanceHidden = viewModel::toggleBalanceHidden,
                    onBotSettingsClick = viewModel::openSettingsSheet,
                    onSmallWindowClick = { launchSmallWindow(moveToBack = true) }
                )
            }
        }
    }

    // ---- Modal Sheets ----
    if (state.showSettingsSheet) {
        SettingsBottomSheet(
            settings = state.settings,
            activeCoin = state.activeCoin,
            activeBalance = state.activeBalance,
            betAmount = state.betAmount,
            gameMultiplier = state.multiplier,
            winChance = state.winChance,
            balanceHidden = state.balanceHidden,
            exchangeRates = state.exchangeRates,
            isRefreshingRates = state.isRefreshingRates,
            onUpdateDisplayCurrency = viewModel::updateDisplayCurrency,
            onRefreshRates = viewModel::refreshExchangeRates,
            onUpdateBetStepFactor = viewModel::updateBetStepFactor,
            onUpdateBetStepEnabled = viewModel::updateBetStepEnabled,
            hasOverlayPermission = hasOverlayPerm,
            onRequestOverlayPermission = ::openOverlayPermissionScreen,
            onOpenAppInfoSettings = ::openAppInfoSettings,
            onApplySettings = viewModel::updateSettings,
            onDismiss = viewModel::closeSettingsSheet
        )
    }

    if (state.showWalletSheet) {
        WalletCoinsBottomSheet(
            activeCoin = state.activeCoin,
            balances = state.balances,
            balanceHidden = state.balanceHidden,
            isLiveMode = state.apiConfig.isLiveMode && state.apiConfig.isConnected,
            displayCurrency = state.settings.displayCurrency,
            exchangeRates = state.exchangeRates,
            onSelectCoin = viewModel::selectCoin,
            onOpenApiLogin = viewModel::openApiLoginSheet,
            onDismiss = viewModel::closeWalletSheet
        )
    }

    if (state.showApiLoginSheet) {
        ApiLoginBottomSheet(
            apiConfig = state.apiConfig,
            onConnect = viewModel::connectStakeApi,
            onDismiss = viewModel::closeApiLoginSheet
        )
    }

    if (state.showStrategySheet) {
        StrategyBottomSheet(
            autoConfig = state.autoConfig,
            onSelectStrategy = viewModel::applyBotStrategy,
            onUpdateConfig = viewModel::updateAutoConfig,
            onDismiss = viewModel::closeStrategySheet
        )
    }

    if (state.showStatsPopout) {
        StatsPopoutSheet(
            activeCoin = state.activeCoin,
            profitHistory = state.profitHistory,
            sessionProfit = state.sessionProfit,
            sessionWagered = state.sessionWagered,
            sessionWins = state.sessionWins,
            sessionLosses = state.sessionLosses,
            onResetStats = viewModel::resetStats,
            onDismiss = { viewModel.toggleStatsPopout(false) },
            displayCurrency = state.settings.displayCurrency,
            exchangeRates = state.exchangeRates,
            targetProfitOffset = targetProfitOffset
        )
    }
}

private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    return runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(false)
}
