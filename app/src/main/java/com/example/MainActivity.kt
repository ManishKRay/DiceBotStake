package com.example

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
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
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.model.BetMode
import com.example.model.SupportedCoins
import com.example.service.BackgroundBotService
import com.example.service.BackgroundStatsPayload
import kotlinx.coroutines.delay
import com.example.ui.components.DiceArenaCard
import com.example.ui.components.FloatingSuggestionOverlay
import com.example.ui.components.LiveStatsCard
import com.example.ui.components.SettingsPopoverMenu
import com.example.ui.components.StakeBottomBar
import com.example.ui.components.StakeControlsSection
import com.example.ui.components.StakeTopHeader
import com.example.ui.sheets.ApiLoginBottomSheet
import com.example.ui.sheets.NotificationsBottomSheet
import com.example.ui.sheets.SettingsBottomSheet
import com.example.ui.sheets.StatsPopoutSheet
import com.example.ui.sheets.StrategyBottomSheet
import com.example.ui.sheets.WalletCoinsBottomSheet
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.StakeBgApp
import com.example.ui.theme.StakeBgDeep
import com.example.ui.theme.StakeCardElevated
import com.example.ui.theme.StakeDiceTheme
import com.example.ui.theme.StakeTextPrimary
import com.example.viewmodel.DiceViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Compatible dark system bars across all Android versions (API 24+)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(StakeBgApp.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(StakeBgDeep.toArgb())
        )
        setContent {
            StakeDiceTheme {
                DiceBotApp()
            }
        }
    }
}

@Composable
fun DiceBotApp(
    viewModel: DiceViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val isBgRunning by BackgroundBotService.isRunning.collectAsStateWithLifecycle()
    var askedBatteryExemption by remember { mutableStateOf(false) }
    var lastNotifUpdateMs by remember { mutableLongStateOf(0L) }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Auto-refresh balance whenever returning to the app
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshBalanceNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Stop AutoBet immediately when user taps "Stop Autobet" on notification or lock screen
    LaunchedEffect(Unit) {
        BackgroundBotService.stopRequests.collect {
            viewModel.stopAutoBet("AutoBet stopped from notification")
        }
    }

    val profitText = remember(state.sessionProfit, state.activeCoin) {
        val sign = if (state.sessionProfit >= 0) "+" else ""
        "$sign${SupportedCoins.formatAmount(state.sessionProfit, state.activeCoin)}"
    }
    val wageredText = remember(state.sessionWagered, state.activeCoin) {
        SupportedCoins.formatAmount(state.sessionWagered, state.activeCoin)
    }
    val balText = remember(state.activeBalance, state.activeCoin) {
        SupportedCoins.formatAmount(state.activeBalance, state.activeCoin)
    }
    val bgPayload = remember(
        profitText,
        state.sessionProfit,
        wageredText,
        balText,
        state.activeCoin.code,
        state.sessionWins,
        state.sessionLosses,
        state.consecutiveLosses,
        state.maxConsecutiveLosses,
        state.profitHistory,
        state.settings.notifStatusIconEnabled
    ) {
        BackgroundStatsPayload(
            title = "DiceBotStake • AutoBet Active",
            profitText = profitText,
            isPositive = state.sessionProfit >= 0.0,
            wageredText = wageredText,
            balanceText = balText,
            coinCode = state.activeCoin.code,
            wins = state.sessionWins,
            losses = state.sessionLosses,
            curStreak = state.consecutiveLosses,
            maxStreak = state.maxConsecutiveLosses,
            profitHistory = state.profitHistory,
            showStatusIcon = state.settings.notifStatusIconEnabled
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
            lastNotifUpdateMs = System.currentTimeMillis()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                BackgroundBotService.start(context, bgPayload)
            }
            if (!askedBatteryExemption && !isIgnoringBatteryOptimizations(context)) {
                askedBatteryExemption = true
                runCatching {
                    val intent = Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${context.packageName}")
                    )
                    context.startActivity(intent)
                }
            }
        } else if (isBgRunning) {
            BackgroundBotService.stop(context)
        }
    }

    LaunchedEffect(state.consecutiveLosses, state.settings.suggestionStreakTarget, state.settings.notifPanelEnabled, state.settings.notifStatusIconEnabled) {
        val target = state.settings.suggestionStreakTarget
        if (state.settings.notifPanelEnabled && target > 0 && state.consecutiveLosses == target) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            ) {
                showGreyStreakNotification(
                    context = context,
                    streak = state.consecutiveLosses,
                    showStatusIcon = state.settings.notifStatusIconEnabled
                )
            }
        }
    }

    // Throttle live graph bitmap updates to avoid SystemUI notification rate-limiting on fast bets
    LaunchedEffect(bgPayload, isBgRunning, state.isAutoRunning, state.settings.notifPanelEnabled) {
        if (isBgRunning && state.isAutoRunning && state.settings.notifPanelEnabled) {
            val elapsed = System.currentTimeMillis() - lastNotifUpdateMs
            if (elapsed < 320L) {
                delay(320L - elapsed)
            }
            lastNotifUpdateMs = System.currentTimeMillis()
            BackgroundBotService.update(context, bgPayload)
        }
    }

    BackHandler(enabled = state.showSettingsMenu) {
        viewModel.closeSettingsMenu()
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
            // Fixed Top Header (no "Stake" word, Balance Hide button, Drop-Down Coin selector!)
            StakeTopHeader(
                activeCoin = state.activeCoin,
                balance = state.activeBalance,
                balances = state.balances,
                balanceHidden = state.balanceHidden,
                showCoinDropdown = state.showCoinDropdown,
                isLiveConnected = state.apiConfig.isLiveMode && state.apiConfig.isConnected,
                onLogoClick = { viewModel.openSettingsSheet() },
                onOpenCoinDropdown = { viewModel.openCoinDropdown() },
                onDismissCoinDropdown = { viewModel.closeCoinDropdown() },
                onSelectCoin = viewModel::selectCoin,
                onToggleBalanceHidden = viewModel::toggleBalanceHidden,
                onWalletClick = { viewModel.openWalletSheet() },
                onNotificationsClick = { viewModel.openNotificationsSheet() },
                onProfileClick = { viewModel.openApiLoginSheet() }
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

                // Draggable floating Suggest card (Cur / editable alert, Max grey streak, Bal Bust)
                if (state.settings.suggestionEnabled) {
                    FloatingSuggestionOverlay(
                        consecutiveLosses = state.consecutiveLosses,
                        maxConsecutiveLosses = state.maxConsecutiveLosses,
                        streakTarget = state.settings.suggestionStreakTarget,
                        activeCoin = state.activeCoin,
                        activeBalance = state.activeBalance,
                        betAmount = state.betAmount,
                        gameMultiplier = state.multiplier,
                        winChance = state.winChance,
                        betStepFactor = state.settings.betStepFactor,
                        betStepEnabled = state.settings.betStepEnabled,
                        balanceHidden = state.balanceHidden,
                        onStreakTargetChange = viewModel::updateSuggestionStreakTarget,
                        onHideOverlay = viewModel::disableSuggestionOverlay,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 6.dp)
                    )
                }

                // Floating Status Banner Overlay (does NOT push single-screen layout!)
                androidx.compose.animation.AnimatedVisibility(
                    visible = state.statusBanner != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    state.statusBanner?.let { msg ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(StakeCardElevated.copy(alpha = 0.96f))
                                .clickable { viewModel.dismissBanner() }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = msg,
                                color = StakeTextPrimary,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "✕",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 13.sp,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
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
                    suggestionEnabled = state.settings.suggestionEnabled,
                    balanceHidden = state.balanceHidden,
                    settingsMenuOpen = state.showSettingsMenu,
                    onSettingsClick = viewModel::toggleSettingsMenu,
                    onToggleStatsClick = viewModel::toggleStatsVisible,
                    onToggleSuggestClick = viewModel::toggleSuggestionOverlay,
                    onToggleBalanceHidden = viewModel::toggleBalanceHidden,
                    onBotSettingsClick = viewModel::openSettingsSheet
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
            onUpdateBetStepFactor = viewModel::updateBetStepFactor,
            onUpdateBetStepEnabled = viewModel::updateBetStepEnabled,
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
            onDismiss = { viewModel.toggleStatsPopout(false) }
        )
    }

    if (state.showNotificationsSheet) {
        NotificationsBottomSheet(
            notifications = state.notifications,
            onDismiss = viewModel::closeNotificationsSheet
        )
    }
}

private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    return runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(false)
}

private fun showGreyStreakNotification(
    context: Context,
    streak: Int,
    showStatusIcon: Boolean = true
) {
    runCatching {
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = if (showStatusIcon) "ustake_streak_alert" else "ustake_streak_alert_quiet"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                if (showStatusIcon) "Grey Streak Alert" else "Grey Streak Alert (No Status Icon)",
                if (showStatusIcon) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Alerts when consecutive grey losses reach your target"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            mgr.createNotificationChannel(channel)
        }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            2,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(if (showStatusIcon) R.drawable.ic_stat_dicebot else R.drawable.ic_stat_transparent)
            .setColor(0xFF1475E1.toInt())
            .setContentTitle("Grey Streak Alert")
            .setContentText("$streak grey losses in a row!")
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(if (showStatusIcon) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_MIN)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        mgr.notify(4205, notification)
    }
}
