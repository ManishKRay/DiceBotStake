package com.example

import android.app.Application
import android.app.Notification
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.example.audio.SoundEffectsPlayer
import com.example.data.DisplayCurrency
import com.example.data.ExchangeRates
import com.example.data.SecureTokenStore
import com.example.data.SettingsRepository
import com.example.data.StakeApiClient
import com.example.data.formatCoinExactWithCode
import com.example.data.formatDisplayAmount
import com.example.data.formatSignedDisplayAmount
import com.example.model.AutoBetConfig
import com.example.model.BetMode
import com.example.model.BotStrategy
import com.example.model.DiceUiState
import com.example.model.LossSoundOption
import com.example.model.MultiplierSettings
import com.example.model.RollCondition
import com.example.model.StreakSoundOption
import com.example.model.SupportedCoins
import com.example.model.WinSoundOption
import com.example.model.calculateGreyToBust
import com.example.model.effectiveTargetProfitOffset
import com.example.model.formatMultCompact
import com.example.model.formatRiskPercent
import com.example.service.BackgroundBotService
import com.example.service.BackgroundStatsPayload
import com.example.service.DockSide
import com.example.service.DraggableOverlayRoot
import com.example.service.FloatingWindowService
import com.example.service.ProfitGraphBitmapRenderer
import com.example.service.ProfitGraphPalette
import com.example.viewmodel.DiceViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DiceBotComprehensiveTest {

    private lateinit var app: Application
    private lateinit var repo: SettingsRepository

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("stake_dicebot_prefs", Application.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        SecureTokenStore.resetTestFallback()
        repo = SettingsRepository(app)
    }

    @Test
    fun `app name and notification icon drawables exist`() {
        assertEquals("Stake", app.getString(R.string.app_name))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.dicebot_logo))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.ic_stat_s_logo))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.ic_stat_transparent))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.bg_notif_stop_btn))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.bg_notif_start_btn))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.bg_floating_window))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.bg_floating_pill))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.bg_floating_step_btn))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.bg_floating_primary_btn))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.bg_floating_logo_bubble))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.bg_floating_status_dot))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.ic_resize_corner_left))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.ic_resize_corner_right))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.ic_social_github))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.ic_social_instagram))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.ic_social_facebook))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.ic_social_youtube))
        assertNotNull(ContextCompat.getDrawable(app, R.drawable.ic_social_kick))
    }

    @Test
    fun `calculateGreyToBust matches exact 0_01 and 2x progression without float drift`() {
        val bust = calculateGreyToBust(
            balance = 0.03,
            currentBet = 0.01,
            stepFactor = 2.0,
            coin = SupportedCoins.INR,
            winChancePercent = 49.5,
            useMultiple = true
        )
        assertEquals(2, bust.greyCount) // 0.01 + 0.02 = 0.03 exact!
        assertEquals(3, bust.bustOnLossNumber) // next bet 0.04 exceeds balance -> busts on #3
        assertEquals(0.02, bust.nextBetAfterFirstLoss, 0.00001)
        assertEquals(0.03, bust.totalRisked, 0.00001)
        assertEquals("0.01 → 0.02", bust.progressionPreview)
        val expectedRisk = Math.pow((100.0 - 49.5) / 100.0, 2.0) * 100.0
        assertEquals(expectedRisk, bust.bustRiskPercent, 0.001)

        // Verify changing 2x button to 1.5x recalculates bust steps accurately
        val bust15x = calculateGreyToBust(
            balance = 0.10,
            currentBet = 0.01,
            stepFactor = 1.5,
            coin = SupportedCoins.INR,
            winChancePercent = 49.5,
            useMultiple = true
        )
        // Steps with HALF_UP rounding: 0.01 (rem 0.09) -> 0.02 (rem 0.07) -> 0.03 (rem 0.04); next 0.05 > 0.04
        assertEquals(3, bust15x.greyCount)
        assertEquals(4, bust15x.bustOnLossNumber)
        assertEquals("0.01 → 0.02 → 0.03", bust15x.progressionPreview)
    }

    @Test
    fun `StakeApiClient normalizes stake_jp and serializes plain decimal diceRoll JSON`() {
        assertEquals("stake.jp", StakeApiClient.normalizeHost(" https://STAKE.JP/casino/games/dice?tab=all "))
        val endpoints = StakeApiClient.candidateEndpoints("stake.jp")
        assertTrue(endpoints.contains("https://stake.jp/_api/graphql"))
        assertTrue(endpoints.contains("https://api.stake.jp/graphql"))
        val fallbacks = StakeApiClient.fallbackMirrorsFor("stake.jp")
        assertEquals("stake.jp", fallbacks.first())
        assertTrue(fallbacks.contains("stake.bet"))
        assertTrue(fallbacks.contains("stake.com"))

        val json = StakeApiClient.buildDiceRollPayloadJson(
            operationName = "DiceRoll",
            query = "mutation DiceRoll { diceRoll { id } }",
            amount = 0.00000001,
            amountDecimals = 8,
            target = 50.5,
            condition = RollCondition.OVER,
            currencyApiCode = "BTC",
            identifier = "abc123"
        )
        assertTrue(json.contains("\"amount\":0.00000001"))
        assertFalse(json.contains("E-"))
        assertTrue(json.contains("\"target\":50.5"))
        assertTrue(json.contains("\"currency\":\"btc\""))

        val zeroJson = StakeApiClient.buildDiceRollPayloadJson(
            operationName = "DiceRoll",
            query = "mutation DiceRoll { diceRoll { id } }",
            amount = 0.0,
            amountDecimals = 2,
            target = 50.5,
            condition = RollCondition.OVER,
            currencyApiCode = "INR",
            identifier = "zero123"
        )
        assertTrue(zeroJson.contains("\"amount\":0"))
    }

    @Test
    fun `SoundEffectsPlayer handles all win, loss, streak sound options and vibration safely on JVM`() {
        WinSoundOption.entries.forEach { SoundEffectsPlayer.playWin(it, 0.7f) }
        LossSoundOption.entries.forEach { SoundEffectsPlayer.playLoss(it, 0.7f) }
        StreakSoundOption.entries.forEach { SoundEffectsPlayer.playStreakAlert(it, 0.9f) }
        SoundEffectsPlayer.triggerStreakVibration(app)
    }

    @Test
    fun `calculateGreyToBust multiple mode matches exact martingale steps`() {
        val exact = calculateGreyToBust(
            balance = 15.0,
            currentBet = 1.0,
            stepFactor = 2.0,
            coin = SupportedCoins.INR,
            winChancePercent = 49.5,
            useMultiple = true
        )
        assertEquals(4, exact.greyCount) // 1 + 2 + 4 + 8 = 15
        assertFalse(exact.isFallbackBase)
        assertFalse(exact.capped)
        assertTrue(exact.bustRiskPercent > 0.0 && exact.bustRiskPercent < 100.0)

        val partial = calculateGreyToBust(
            balance = 10.0,
            currentBet = 1.0,
            stepFactor = 2.0,
            coin = SupportedCoins.INR,
            winChancePercent = 49.5,
            useMultiple = true
        )
        assertEquals(3, partial.greyCount) // 1 + 2 + 4 = 7, next 8 > 3
    }

    @Test
    fun `calculateGreyToBust fixed mode calculates on amount only`() {
        val fixed = calculateGreyToBust(
            balance = 10.0,
            currentBet = 1.0,
            stepFactor = 2.0,
            coin = SupportedCoins.INR,
            winChancePercent = 49.5,
            useMultiple = false
        )
        assertEquals(10, fixed.greyCount)
        assertFalse(fixed.capped)

        val cappedFixed = calculateGreyToBust(
            balance = 100.0,
            currentBet = 0.01,
            stepFactor = 2.0,
            coin = SupportedCoins.INR,
            winChancePercent = 49.5,
            useMultiple = false
        )
        assertEquals(500, cappedFixed.greyCount)
        assertTrue(cappedFixed.capped)
    }

    @Test
    fun `calculateGreyToBust handles zero balance, fallback base bet, and crypto rounding`() {
        val zeroBal = calculateGreyToBust(
            balance = 0.0,
            currentBet = 0.01,
            stepFactor = 2.0,
            coin = SupportedCoins.INR
        )
        assertEquals(0, zeroBal.greyCount)
        assertEquals(100.0, zeroBal.bustRiskPercent, 0.001)

        val fallbackBase = calculateGreyToBust(
            balance = 1.0,
            currentBet = 0.0,
            stepFactor = 2.0,
            coin = SupportedCoins.INR,
            useMultiple = false
        )
        assertTrue(fallbackBase.isFallbackBase)
        assertEquals(0.01, fallbackBase.usedBaseBet, 0.0001)
        assertEquals(100, fallbackBase.greyCount)

        val cryptoTiny = calculateGreyToBust(
            balance = 0.00000010,
            currentBet = 0.00000001,
            stepFactor = 1.2,
            coin = SupportedCoins.BTC,
            useMultiple = true
        )
        // Steps must advance by +1 satoshi even with 1.2x: 1 + 2 + 3 + 4 = 10 satoshis
        assertEquals(4, cryptoTiny.greyCount)
    }

    @Test
    fun `format helpers produce clean strings`() {
        assertEquals("2×", formatMultCompact(2.0000))
        assertEquals("1.5×", formatMultCompact(1.5000))
        assertEquals("3.25×", formatMultCompact(3.254))
        assertEquals("12.3%", formatRiskPercent(12.34))
        assertEquals("1.25%", formatRiskPercent(1.25))
        assertEquals("<0.01%", formatRiskPercent(0.001))
        assertEquals("0%", formatRiskPercent(0.0))
    }

    @Test
    fun `SettingsRepository remembers every setting, login, balance, auto config, and dice state`() {
        val customSettings = MultiplierSettings(
            houseEdgePercent = 1.5,
            customMultiplierOverride = true,
            lockedMultiplier = 3.5,
            betStepEnabled = false,
            betStepFactor = 1.7,
            instantBet = true,
            animationsEnabled = false,
            showLiveStats = false,
            suggestionEnabled = true,
            suggestionStreakTarget = 12,
            soundVolume = 0.45f,
            winSound = WinSoundOption.COIN,
            lossSound = LossSoundOption.DROP,
            streakSound = StreakSoundOption.SIREN,
            streakVibrationEnabled = false,
            stopAutoBetOnStreakEnabled = true,
            stopAutoBetStreakTarget = 7,
            notifStatusIconEnabled = false,
            notifPanelEnabled = false,
            showFlatBustIn = false,
            smallWindowOnBack = true,
            floatingResetStatsEnabled = false,
            floatingIconShowWL = false,
            floatingIconShowBetProfit = false,
            floatingIconShowBalance = false,
            floatingHideInScreenshots = false
        )
        repo.saveMultiplierSettings(customSettings)

        val customAuto = AutoBetConfig(
            numberOfBets = 250,
            advancedEnabled = true,
            strategy = BotStrategy.MARTINGALE,
            onWinIncrease = true,
            onWinPercent = 15.0,
            onLossIncrease = true,
            onLossPercent = 100.0,
            stopOnProfit = 50.5,
            stopOnLoss = 25.25,
            switchConditionEveryNLosses = 3,
            resetOnProfitStep = false,
            maxConsecutiveLosses = 8
        )
        repo.saveAutoBetConfig(customAuto)

        repo.saveActiveCoin("BTC")
        repo.saveMirrorDomain("stake.bet")
        repo.saveApiToken("test-token-123")
        repo.saveApiUsername("alice_trader")
        repo.saveBalanceHidden(true)
        repo.saveStatsUiState(expanded = false, pinned = true)
        repo.saveLastBetState(
            betAmount = 0.00001234,
            multiplier = 3.25,
            target = 69.54,
            winChance = 30.46,
            condition = RollCondition.UNDER,
            betMode = BetMode.AUTO
        )
        val balMap = mapOf("INR" to 1234.56, "BTC" to 0.0055)
        repo.saveCachedBalances(balMap)

        val loadedSettings = repo.loadMultiplierSettings()
        assertEquals(false, loadedSettings.betStepEnabled)
        assertEquals(1.7, loadedSettings.betStepFactor, 0.001)
        assertTrue(loadedSettings.instantBet)
        assertFalse(loadedSettings.animationsEnabled)
        assertFalse(loadedSettings.showLiveStats)
        assertTrue(loadedSettings.suggestionEnabled)
        assertEquals(12, loadedSettings.suggestionStreakTarget)
        assertEquals(0.45f, loadedSettings.soundVolume, 0.001f)
        assertEquals(WinSoundOption.COIN, loadedSettings.winSound)
        assertEquals(LossSoundOption.DROP, loadedSettings.lossSound)
        assertEquals(StreakSoundOption.SIREN, loadedSettings.streakSound)
        assertFalse(loadedSettings.streakVibrationEnabled)
        assertTrue(loadedSettings.stopAutoBetOnStreakEnabled)
        assertEquals(7, loadedSettings.stopAutoBetStreakTarget)
        assertFalse(loadedSettings.notifStatusIconEnabled)
        assertFalse(loadedSettings.notifPanelEnabled)
        assertFalse(loadedSettings.showFlatBustIn)
        assertTrue(loadedSettings.smallWindowOnBack)
        assertFalse(loadedSettings.floatingResetStatsEnabled)
        assertFalse(loadedSettings.floatingIconShowWL)
        assertFalse(loadedSettings.floatingIconShowBetProfit)
        assertFalse(loadedSettings.floatingIconShowBalance)
        assertFalse(loadedSettings.floatingHideInScreenshots)

        val loadedAuto = repo.loadAutoBetConfig()
        assertEquals(250, loadedAuto.numberOfBets)
        assertTrue(loadedAuto.advancedEnabled)
        assertEquals(BotStrategy.MARTINGALE, loadedAuto.strategy)
        assertEquals(15.0, loadedAuto.onWinPercent, 0.001)
        assertEquals(100.0, loadedAuto.onLossPercent, 0.001)
        assertEquals(50.5, loadedAuto.stopOnProfit, 0.001)
        assertEquals(25.25, loadedAuto.stopOnLoss, 0.001)
        assertEquals(3, loadedAuto.switchConditionEveryNLosses)
        assertEquals(8, loadedAuto.maxConsecutiveLosses)

        assertEquals("BTC", repo.loadActiveCoin())
        assertEquals("stake.bet", repo.loadMirrorDomain())
        assertEquals("test-token-123", repo.loadApiToken())
        assertEquals("alice_trader", repo.loadApiUsername())
        assertTrue(repo.loadBalanceHidden())
        assertFalse(repo.loadStatsExpanded())
        assertTrue(repo.loadStatsPinned())
        assertEquals(0.00001234, repo.loadLastBetAmount(), 0.000000001)
        assertEquals(3.25, repo.loadLastMultiplier(2.0), 0.001)
        assertEquals(RollCondition.UNDER, repo.loadLastCondition())
        assertEquals(BetMode.AUTO, repo.loadLastBetMode())
        assertEquals(1234.56, repo.loadCachedBalances()["INR"] ?: 0.0, 0.001)
        assertEquals(0.0055, repo.loadCachedBalances()["BTC"] ?: 0.0, 0.000001)

        // Simulate per-roll single-coin save and fresh app restart
        repo.saveCachedBalance("INR", 99.75)
        repo.saveCachedBalance("INR", Double.NaN) // Must be ignored
        val restartedRepo = SettingsRepository(app)
        assertEquals(99.75, restartedRepo.loadCachedBalances()["INR"] ?: 0.0, 0.001)
        assertEquals(0.0055, restartedRepo.loadCachedBalances()["BTC"] ?: 0.0, 0.000001)
    }

    @Test
    fun `ProfitGraphBitmapRenderer draws idle, positive, negative, and mixed curves`() {
        val idleBmp = ProfitGraphBitmapRenderer.render(
            values = listOf(0.0),
            profitText = "+0.00 INR",
            isPositive = true,
            wins = 0,
            losses = 0,
            curStreak = 0,
            maxStreak = 0
        )
        assertEquals(720, idleBmp.width)
        assertEquals(260, idleBmp.height)

        val mixedBmp = ProfitGraphBitmapRenderer.render(
            values = listOf(0.0, -1.5, 2.0, -0.5, 4.25),
            profitText = "+4.25 INR",
            isPositive = true,
            wins = 3,
            losses = 2,
            curStreak = 1,
            maxStreak = 2
        )
        assertEquals(720, mixedBmp.width)
        assertEquals(260, mixedBmp.height)

        // Headerless transparent-outer graph adapts cleanly for Light & Dark notification themes
        val lightBmp = ProfitGraphBitmapRenderer.render(
            values = listOf(0.0, -0.5, 1.25),
            widthPx = 720,
            heightPx = 190,
            showHeader = false,
            palette = ProfitGraphPalette.light()
        )
        assertEquals(720, lightBmp.width)
        assertEquals(190, lightBmp.height)
        assertEquals(0, android.graphics.Color.alpha(lightBmp.getPixel(0, 0)))

        val darkBmp = ProfitGraphBitmapRenderer.render(
            values = listOf(0.0, 0.5, -1.25),
            widthPx = 720,
            heightPx = 190,
            showHeader = false,
            palette = ProfitGraphPalette.dark()
        )
        assertEquals(0, android.graphics.Color.alpha(darkBmp.getPixel(0, 0)))

        // Full-session downsampling keeps start (0.0), deepest trough, highest peak, and exact end point
        val longSeries = MutableList(1500) { idx ->
            when (idx) {
                0 -> 0.0
                200 -> -18.5
                900 -> 24.75
                1499 -> 4.90
                else -> (idx * 0.003)
            }
        }
        val sampled = ProfitGraphBitmapRenderer.downsampleSeries(longSeries, maxPoints = 240)
        assertTrue(sampled.size <= 240)
        assertEquals(0.0, sampled.first(), 0.0001)
        assertEquals(4.90, sampled.last(), 0.0001)
        assertEquals(-18.5, sampled.minOrNull() ?: 0.0, 0.0001)
        assertEquals(24.75, sampled.maxOrNull() ?: 0.0, 0.0001)
    }

    @Test
    fun `BackgroundBotService notification shows public lock screen graph, Stop Autobet button, and icon toggle`() {
        val payloadWithIcon = BackgroundStatsPayload(
            profitText = "+12.50",
            isPositive = true,
            wageredText = "120.00",
            balanceText = "512.50",
            betAmountText = "₹2.50",
            coinCode = "INR",
            wins = 14,
            losses = 9,
            curStreak = 2,
            maxStreak = 5,
            profitHistory = listOf(0.0, -2.0, 4.0, 12.5),
            showStatusIcon = true
        )
        val notifOn = BackgroundBotService.buildStatsNotification(app, payloadWithIcon)
        assertEquals(Notification.VISIBILITY_PUBLIC, notifOn.visibility)
        assertEquals("stake_bg_live_v2", notifOn.channelId)
        assertEquals(BackgroundBotService.CHANNEL_ID, notifOn.channelId)
        assertNotNull(notifOn.publicVersion)
        assertEquals(Notification.VISIBILITY_PUBLIC, notifOn.publicVersion.visibility)
        assertTrue((notifOn.flags and Notification.FLAG_ONGOING_EVENT) != 0)
        assertEquals(R.drawable.ic_stat_s_logo, notifOn.smallIcon.resId)
        assertEquals("Stake • +12.50 INR", notifOn.extras.getString(Notification.EXTRA_TITLE))
        assertTrue(notifOn.extras.getString(Notification.EXTRA_TEXT).orEmpty().contains("14W/9L"))
        assertTrue(notifOn.extras.getString(Notification.EXTRA_TEXT).orEmpty().contains("Bet ₹2.50"))
        assertNotNull(notifOn.contentView)
        assertNotNull(notifOn.bigContentView)
        assertEquals(1, notifOn.actions?.size)
        assertEquals("Stop Autobet", notifOn.actions?.first()?.title?.toString())

        val payloadNoIcon = payloadWithIcon.copy(showStatusIcon = false)
        val notifOff = BackgroundBotService.buildStatsNotification(app, payloadNoIcon)
        assertEquals("stake_bg_quiet_v2", notifOff.channelId)
        assertEquals(BackgroundBotService.CHANNEL_QUIET_ID, notifOff.channelId)
        assertNotNull(notifOff.publicVersion)
        assertEquals(R.drawable.ic_stat_transparent, notifOff.smallIcon.resId)
        assertEquals(Notification.VISIBILITY_PUBLIC, notifOff.visibility)
        assertEquals("Stop Autobet", notifOff.actions?.first()?.title?.toString())

        val notifPaused = BackgroundBotService.buildStatsNotification(
            app,
            payloadWithIcon.copy(isAutoRunning = false)
        )
        assertEquals(Notification.VISIBILITY_PUBLIC, notifPaused.visibility)
        assertEquals(0, notifPaused.flags and Notification.FLAG_ONGOING_EVENT)
        assertEquals("Start Autobet", notifPaused.actions?.first()?.title?.toString())

        val roundTrip = BackgroundBotService.payloadFromIntent(
            Intent().apply {
                putExtra(BackgroundBotService.EXTRA_PROFIT_TEXT, "+7.77")
                putExtra(BackgroundBotService.EXTRA_BET_AMOUNT_TEXT, "₹0.16")
                putExtra(BackgroundBotService.EXTRA_WINS, 5)
                putExtra(BackgroundBotService.EXTRA_LOSSES, 3)
                putExtra(BackgroundBotService.EXTRA_CUR_STREAK, 1)
                putExtra(BackgroundBotService.EXTRA_MAX_STREAK, 4)
                putExtra(BackgroundBotService.EXTRA_SHOW_STATUS_ICON, false)
                putExtra(BackgroundBotService.EXTRA_IS_AUTO_RUNNING, false)
                putExtra(BackgroundBotService.EXTRA_PROFIT_HISTORY, doubleArrayOf(0.0, 3.0, 7.77))
            }
        )
        assertEquals("+7.77", roundTrip.profitText)
        assertEquals("₹0.16", roundTrip.betAmountText)
        assertEquals(5, roundTrip.wins)
        assertEquals(4, roundTrip.maxStreak)
        assertFalse(roundTrip.showStatusIcon)
        assertFalse(roundTrip.isAutoRunning)
        assertEquals(3, roundTrip.profitHistory.size)
    }

    @Test
    fun `DiceViewModel handles stepping, disable toggle, settings, resetStats, and persistence`() {
        val vm = DiceViewModel(app)

        // Starts at 0.00 and jumps to 0.01 on doubleBet
        assertEquals(0.0, vm.uiState.value.betAmount, 0.0001)
        vm.doubleBet()
        assertEquals(0.01, vm.uiState.value.betAmount, 0.0001)

        // Small step factor (1.25x) must NOT stall at 0.01
        vm.updateBetStepFactor(1.25)
        vm.doubleBet()
        assertEquals(0.02, vm.uiState.value.betAmount, 0.0001)

        // Disable 2x button blocks doubleBet
        vm.updateBetStepEnabled(false)
        vm.doubleBet()
        assertEquals(0.02, vm.uiState.value.betAmount, 0.0001)

        // Re-enable and double
        vm.updateBetStepEnabled(true)
        vm.updateBetStepFactor(2.0)
        vm.doubleBet()
        assertEquals(0.04, vm.uiState.value.betAmount, 0.0001)

        // Halve cleanly all the way down to zero (and stay at zero instead of jumping back up)
        vm.halveBet()
        assertEquals(0.02, vm.uiState.value.betAmount, 0.0001)
        vm.halveBet()
        assertEquals(0.01, vm.uiState.value.betAmount, 0.0001)
        vm.halveBet()
        assertEquals(0.0, vm.uiState.value.betAmount, 0.0001)
        vm.halveBet()
        assertEquals(0.0, vm.uiState.value.betAmount, 0.0001)

        // Quick multiplier updates live multiplier & win chance
        vm.applyQuickMultiplier(4.0)
        assertEquals(4.0, vm.uiState.value.multiplier, 0.001)

        // Roll condition toggle flips OVER <-> UNDER
        val beforeCond = vm.uiState.value.rollCondition
        vm.toggleRollCondition()
        assertTrue(beforeCond != vm.uiState.value.rollCondition)

        // Suggestion overlay & streak target clamp 1..99
        vm.toggleSuggestionOverlay()
        assertTrue(vm.uiState.value.settings.suggestionEnabled)
        vm.updateSuggestionStreakTarget(150)
        assertEquals(99, vm.uiState.value.settings.suggestionStreakTarget)
        vm.updateSuggestionStreakTarget(0)
        assertEquals(1, vm.uiState.value.settings.suggestionStreakTarget)
        vm.disableSuggestionOverlay()
        assertFalse(vm.uiState.value.settings.suggestionEnabled)

        // Strategy persistence
        vm.applyBotStrategy(BotStrategy.MARTINGALE)
        assertEquals(BotStrategy.MARTINGALE, repo.loadAutoBetConfig().strategy)
        assertTrue(repo.loadAutoBetConfig().advancedEnabled)

        // UI toggles persist
        vm.toggleStatsExpanded()
        vm.toggleStatsPinned()
        vm.toggleBalanceHidden()
        vm.toggleInstantBet()
        vm.toggleAnimations()
        vm.updateSoundVolume(0.7f)
        assertEquals(0.7f, repo.loadMultiplierSettings().soundVolume, 0.001f)
        vm.toggleMute()
        assertEquals(0.0f, repo.loadMultiplierSettings().soundVolume, 0.001f)

        // Switching coin formats 8-decimal crypto cleanly
        vm.selectCoin(SupportedCoins.BTC)
        assertEquals("0.00000000", vm.uiState.value.betAmountText)
        vm.doubleBet()
        assertEquals("0.00000001", vm.uiState.value.betAmountText)

        // resetStats clears streaks including maxConsecutiveLosses
        vm.resetStats()
        assertEquals(0, vm.uiState.value.consecutiveLosses)
        assertEquals(0, vm.uiState.value.maxConsecutiveLosses)
        assertEquals(0, vm.uiState.value.sessionWins)
        assertEquals(0, vm.uiState.value.sessionLosses)
        assertEquals(0.0, vm.uiState.value.sessionProfit, 0.0001)

        // stopAutoBet must not display any in-app statusBanner notification
        vm.dismissBanner()
        vm.stopAutoBet()
        assertFalse(vm.uiState.value.isAutoRunning)
        assertEquals(null, vm.uiState.value.statusBanner)
        assertTrue(vm.uiState.value.notifications.isEmpty())

        // Creating a fresh ViewModel restores saved state, with betAmount always reset to 0!
        val restored = DiceViewModel(app)
        assertEquals("BTC", restored.uiState.value.activeCoin.code)
        assertEquals(0.0, restored.uiState.value.betAmount, 0.0000000001)
        assertEquals("0.00000000", restored.uiState.value.betAmountText)
        assertEquals(BotStrategy.MARTINGALE, restored.uiState.value.autoConfig.strategy)
        assertTrue(restored.uiState.value.balanceHidden)
        assertTrue(restored.uiState.value.settings.instantBet)
        assertFalse(restored.uiState.value.settings.animationsEnabled)
        val floatingState = restored.currentFloatingWindowState()
        assertEquals("0 / 0", "${floatingState.curStreak} / ${floatingState.maxStreak}")
        assertEquals("2×", floatingState.betStepLabel)
        assertTrue(floatingState.flatBustLabel.startsWith("F "))
        assertEquals("0.00000000", floatingState.betAmountEditableText)
        assertFalse(floatingState.isRolling)
    }

    @Test
    fun testDisplayCurrencyAndExchangeRatesPersistenceAndFormatting() {
        val sampleRates = ExchangeRates(
            usdPrices = mapOf(
                "USD" to 1.0,
                "USDC" to 1.0,
                "USDT" to 1.0,
                "BTC" to 90000.0,
                "ETH" to 3000.0
            ),
            usdToInr = 92.0,
            usdtToUsd = 1.0,
            updatedAtMs = 1700000000000L
        )

        // JSON persistence round-trip via SettingsRepository
        repo.saveExchangeRates(sampleRates)
        val loadedRates = repo.loadExchangeRates()
        assertTrue(loadedRates.hasRates)
        assertEquals(92.0, loadedRates.usdToInr, 0.0001)
        assertEquals(90000.0, loadedRates.usdPrices["BTC"] ?: 0.0, 0.0001)
        assertEquals(1700000000000L, loadedRates.updatedAtMs)

        // Exact Stake screenshot sequence: 0.00008192 -> 0.00016384 -> 0.00032768 -> 0.00065536 USDC
        assertEquals("0.00008192 USDC", formatCoinExactWithCode(0.00008192, SupportedCoins.USDC))
        assertEquals("₹0.01", formatDisplayAmount(loadedRates.convert(0.00008192, SupportedCoins.USDC, DisplayCurrency.INR)!!, DisplayCurrency.INR))
        assertEquals("₹0.02", formatDisplayAmount(loadedRates.convert(0.00016384, SupportedCoins.USDC, DisplayCurrency.INR)!!, DisplayCurrency.INR))
        assertEquals("₹0.03", formatDisplayAmount(loadedRates.convert(0.00032768, SupportedCoins.USDC, DisplayCurrency.INR)!!, DisplayCurrency.INR))
        assertEquals("₹0.06", formatDisplayAmount(loadedRates.convert(0.00065536, SupportedCoins.USDC, DisplayCurrency.INR)!!, DisplayCurrency.INR))

        // Reverse conversion INR -> BTC & USDT display formatting
        val btcFromInr = loadedRates.convertToCoin(82800.0, DisplayCurrency.INR, SupportedCoins.BTC)!!
        assertEquals(82800.0 / (90000.0 * 92.0), btcFromInr, 1e-10)
        assertEquals("$90000.00", formatDisplayAmount(loadedRates.convert(1.0, SupportedCoins.BTC, DisplayCurrency.USD)!!, DisplayCurrency.USD))
        assertEquals("90000.00 USDT", formatDisplayAmount(loadedRates.convert(1.0, SupportedCoins.BTC, DisplayCurrency.USDT)!!, DisplayCurrency.USDT, includeCode = true))

        // DisplayCurrency setting persists across ViewModel restarts
        val vm = DiceViewModel(app)
        vm.updateDisplayCurrency(DisplayCurrency.USDT)
        assertEquals(DisplayCurrency.USDT, repo.loadMultiplierSettings().displayCurrency)
        val reloadedVm = DiceViewModel(app)
        assertEquals(DisplayCurrency.USDT, reloadedVm.uiState.value.settings.displayCurrency)
        assertTrue(reloadedVm.uiState.value.exchangeRates.hasRates)

        // Fiat bet entry updates underlying crypto amount with 8 decimals
        reloadedVm.selectCoin(SupportedCoins.USDC)
        reloadedVm.updateDisplayCurrency(DisplayCurrency.INR)
        reloadedVm.onFiatBetAmountChanged("9.20")
        assertEquals(0.1, reloadedVm.uiState.value.betAmount, 1e-6)
        assertEquals("9.20", reloadedVm.uiState.value.betFiatText)
        assertTrue(reloadedVm.uiState.value.isEditingFiatBet)
        // Double clears fiat editing text so input tracks exact computed fiat
        reloadedVm.doubleBet()
        assertEquals(0.2, reloadedVm.uiState.value.betAmount, 1e-6)
        assertFalse(reloadedVm.uiState.value.isEditingFiatBet)
    }

    @Test
    fun testApiTokenNotStoredInPlaintextAndMigratesLegacy() {
        val regularPrefs = app.getSharedPreferences("stake_dicebot_prefs", Application.MODE_PRIVATE)
        val authPrefs = app.getSharedPreferences(SecureTokenStore.AUTH_PREFS_NAME, Application.MODE_PRIVATE)

        // Saving a token never stores plaintext in regular preferences
        repo.saveApiToken("super-secret-token-xyz")
        assertFalse(regularPrefs.contains("api_token"))
        assertFalse(regularPrefs.all.values.any { it.toString().contains("super-secret-token-xyz") })
        assertFalse(authPrefs.all.values.any { it.toString().contains("super-secret-token-xyz") })
        assertEquals("super-secret-token-xyz", repo.loadApiToken())

        // Legacy plaintext token gets migrated out of regular preferences immediately on load
        SecureTokenStore.resetTestFallback()
        regularPrefs.edit().putString("api_token", "legacy-token-999").commit()
        assertTrue(regularPrefs.contains("api_token"))
        val migrated = repo.loadApiToken()
        assertEquals("legacy-token-999", migrated)
        assertFalse(regularPrefs.contains("api_token"))
        assertEquals("legacy-token-999", repo.loadApiToken())
    }

    @Test
    fun testFloatingWindowDockEdgeResizeAndLayouts() {
        val inflater = android.view.LayoutInflater.from(app)
        val expanded = inflater.inflate(R.layout.overlay_small_window, null)
        assertTrue(expanded is DraggableOverlayRoot)
        assertNotNull(expanded.findViewById(R.id.floating_top_bar))
        assertNotNull(expanded.findViewById(R.id.floating_btn_reset_stats))
        assertNotNull(expanded.findViewById(R.id.floating_bust_badge))
        assertNotNull(expanded.findViewById(R.id.floating_flat_bust_badge))
        assertNotNull(expanded.findViewById(R.id.floating_bet_box))
        assertNotNull(expanded.findViewById(R.id.floating_bet_edit_input))
        assertNotNull(expanded.findViewById(R.id.floating_bet_edit_done))
        val manualBtn = expanded.findViewById<android.view.View>(R.id.floating_btn_manual_bet)
        val autoBtn = expanded.findViewById<android.view.View>(R.id.floating_btn_primary)
        assertNotNull(manualBtn)
        assertNotNull(autoBtn)
        val manualLp = manualBtn.layoutParams as android.widget.LinearLayout.LayoutParams
        val autoLp = autoBtn.layoutParams as android.widget.LinearLayout.LayoutParams
        assertEquals(manualLp.weight, autoLp.weight, 0.001f)

        val resizeLeft = expanded.findViewById<android.view.View>(R.id.floating_resize_left)
        val resizeRight = expanded.findViewById<android.view.View>(R.id.floating_resize_right)
        assertNotNull(resizeLeft)
        assertNotNull(resizeRight)
        // Invisible touch zones without arrow ImageView graphics
        assertFalse(resizeLeft is android.widget.ImageView)
        assertFalse(resizeRight is android.widget.ImageView)

        val logoBubble = inflater.inflate(R.layout.overlay_mini_pill, null)
        assertNotNull(logoBubble.findViewById(R.id.mini_logo_ring))
        assertNotNull(logoBubble.findViewById(R.id.mini_logo_image))
        assertNotNull(logoBubble.findViewById(R.id.mini_logo_wl_text))
        assertNotNull(logoBubble.findViewById(R.id.mini_logo_bet_profit_text))
        assertNotNull(logoBubble.findViewById(R.id.mini_logo_balance_text))

        // Width clamping protects against shrinking below minimum or exceeding screen width
        assertEquals(400, FloatingWindowService.clampWindowWidth(200, 400, 900))
        assertEquals(900, FloatingWindowService.clampWindowWidth(1200, 400, 900))
        assertEquals(650, FloatingWindowService.clampWindowWidth(650, 400, 900))

        // Edge-swipe detection docks cleanly on left/right edges or strong flicks, never in center
        val screenW = 1080
        val winW = 700
        assertEquals(
            DockSide.NONE,
            FloatingWindowService.detectDockEdge(
                windowX = 190,
                windowWidth = winW,
                screenWidth = screenW,
                fingerRawX = 540f,
                velocityX = 0f,
                density = 2.5f
            )
        )
        assertEquals(
            DockSide.LEFT,
            FloatingWindowService.detectDockEdge(
                windowX = -90,
                windowWidth = winW,
                screenWidth = screenW,
                fingerRawX = 140f,
                velocityX = 0f,
                density = 2.5f
            )
        )
        assertEquals(
            DockSide.RIGHT,
            FloatingWindowService.detectDockEdge(
                windowX = 480,
                windowWidth = winW,
                screenWidth = screenW,
                fingerRawX = 950f,
                velocityX = 0f,
                density = 2.5f
            )
        )
        assertEquals(
            DockSide.RIGHT,
            FloatingWindowService.detectDockEdge(
                windowX = 350,
                windowWidth = winW,
                screenWidth = screenW,
                fingerRawX = 800f,
                velocityX = 3000f,
                density = 2.5f
            )
        )
    }

    @Test
    fun testProfitAndBalanceConsistencyFixes() {
        // 1. Signed display formatting never clamps negative profit to 0.00
        assertEquals("-₹4.90", formatSignedDisplayAmount(-4.90, DisplayCurrency.INR, includePlus = true))
        assertEquals("-₹4.90", formatSignedDisplayAmount(-4.90, DisplayCurrency.INR, includePlus = false))
        assertEquals("+₹4.90", formatSignedDisplayAmount(4.90, DisplayCurrency.INR, includePlus = true))
        assertEquals("₹4.90", formatSignedDisplayAmount(4.90, DisplayCurrency.INR, includePlus = false))
        assertEquals("+₹0.00", formatSignedDisplayAmount(-0.0001, DisplayCurrency.INR, includePlus = true))
        assertEquals("₹0.00", formatSignedDisplayAmount(-0.0, DisplayCurrency.INR, includePlus = false))

        // Raw coin profit puts sign before symbol and never prints -₹0.00 or ₹-4.90
        assertEquals("-₹4.90", SupportedCoins.formatProfit(-4.90, SupportedCoins.INR, includePlus = true))
        assertEquals("+₹4.90", SupportedCoins.formatProfit(4.90, SupportedCoins.INR, includePlus = true))
        assertEquals("₹0.00", SupportedCoins.formatProfit(-0.001, SupportedCoins.INR, includePlus = false))
        assertEquals("+₹0.00", SupportedCoins.formatProfit(-0.001, SupportedCoins.INR, includePlus = true))

        // 2. BigDecimal exact math avoids IEEE-754 drift across many rolls
        var runningBal = 10.0
        var runningProfit = 0.0
        repeat(1000) { i ->
            val payout = if (i % 2 == 0) 0.02 else 0.0
            val profit = DiceViewModel.exactSubtract(payout, 0.01)
            runningBal = DiceViewModel.exactAdd(runningBal, profit)
            runningProfit = DiceViewModel.exactAdd(runningProfit, profit)
        }
        assertEquals(10.0, runningBal, 0.0)
        assertEquals(0.0, runningProfit, 0.0)

        var wagered = 0.0
        repeat(100) { wagered = DiceViewModel.exactAdd(wagered, 0.01) }
        assertEquals(1.0, wagered, 0.0)

        // 3. Stale balance snapshots are rejected after mutations, coin switches, or while rolling
        assertTrue(DiceViewModel.shouldApplyBalanceSnapshot(5L, 5L, "INR", "INR", isRolling = false))
        assertFalse(DiceViewModel.shouldApplyBalanceSnapshot(4L, 5L, "INR", "INR", isRolling = false))
        assertFalse(DiceViewModel.shouldApplyBalanceSnapshot(5L, 5L, "INR", "BTC", isRolling = false))
        assertFalse(DiceViewModel.shouldApplyBalanceSnapshot(5L, 5L, "INR", "INR", isRolling = true))

        // 4. Floating window keeps negative converted profit signed even when balance is hidden
        val vm = DiceViewModel(app)
        val rates = ExchangeRates(
            usdPrices = mapOf("USD" to 1.0, "USDC" to 1.0, "USDT" to 1.0),
            usdToInr = 85.0,
            usdtToUsd = 1.0,
            updatedAtMs = 1700000000000L
        )
        val baseState = DiceUiState(
            activeCoin = SupportedCoins.USDC,
            balances = mapOf("USDC" to 10.0),
            sessionProfit = -0.10,
            sessionWagered = 0.50,
            balanceHidden = false,
            settings = MultiplierSettings(displayCurrency = DisplayCurrency.INR),
            exchangeRates = rates
        )
        val shown = vm.buildFloatingWindowState(baseState)
        assertEquals("₹850.00", shown.balanceText)
        assertEquals("-₹8.50", shown.profitText)
        assertFalse(shown.isPositive)
        assertEquals("₹42.50", shown.wageredText)

        val hidden = vm.buildFloatingWindowState(baseState.copy(balanceHidden = true))
        assertEquals("••••••", hidden.balanceText)
        assertEquals("-₹8.50", hidden.profitText)
        assertEquals("₹42.50", hidden.wageredText)

        // 5. Switching to a different coin clears session stats cleanly
        vm.selectCoin(SupportedCoins.INR)
        assertEquals("INR", vm.uiState.value.activeCoin.code)
        assertEquals(0.0, vm.uiState.value.sessionProfit, 0.0)
        assertEquals(0.0, vm.uiState.value.sessionWagered, 0.0)
        assertEquals(0, vm.uiState.value.sessionWins)
        assertEquals(0, vm.uiState.value.sessionLosses)
        assertEquals(listOf(0.0), vm.uiState.value.profitHistory)

        vm.selectCoin(SupportedCoins.USDC)
        assertEquals("USDC", vm.uiState.value.activeCoin.code)
        assertEquals(0.0, vm.uiState.value.sessionProfit, 0.0)
        assertEquals(0.0, vm.uiState.value.sessionWagered, 0.0)
        assertEquals(listOf(0.0), vm.uiState.value.profitHistory)
    }

    @Test
    fun testExactBigDecimalParsingPayoutFallbackAndCacheRoundTrip() {
        val json = org.json.JSONObject(
            """{"num":0.00000001,"str":"39.981234567891","sci":"1.98e-4","empty":null}"""
        )
        assertEquals(
            0,
            java.math.BigDecimal("0.00000001")
                .compareTo(StakeApiClient.parseFlexibleBigDecimal(json, "num"))
        )
        assertEquals(
            0,
            java.math.BigDecimal("39.981234567891")
                .compareTo(StakeApiClient.parseFlexibleBigDecimal(json, "str"))
        )
        assertEquals(
            0,
            java.math.BigDecimal("0.000198")
                .compareTo(StakeApiClient.parseFlexibleBigDecimal(json, "sci"))
        )
        assertEquals(
            0,
            java.math.BigDecimal.ZERO
                .compareTo(StakeApiClient.parseFlexibleBigDecimal(json, "empty"))
        )

        // Explicit payout=0 on loss must stay 0 even if multiplier is passed
        assertEquals(
            0,
            java.math.BigDecimal.ZERO.compareTo(
                StakeApiClient.resolvePayoutExact(
                    amountExact = java.math.BigDecimal("0.01"),
                    payoutFromJson = java.math.BigDecimal.ZERO,
                    payoutMultiplierExact = java.math.BigDecimal("2.0"),
                    payoutFieldPresent = true
                )
            )
        )
        // Missing/null payout on a winning response falls back to amount * payoutMultiplier
        assertEquals(
            0,
            java.math.BigDecimal("0.0198").compareTo(
                StakeApiClient.resolvePayoutExact(
                    amountExact = java.math.BigDecimal("0.01"),
                    payoutFromJson = java.math.BigDecimal.ZERO,
                    payoutMultiplierExact = java.math.BigDecimal("1.98"),
                    payoutFieldPresent = false
                )
            )
        )

        // Exact BigDecimal balance cache round-trips full precision without Double loss
        val exactVal = java.math.BigDecimal("123.456789012345")
        repo.saveCachedBalanceExact("INR", exactVal)
        assertEquals(0, exactVal.compareTo(repo.loadCachedBalancesExact()["INR"]!!))

        // Fractional payouts across 1,000 rolls keep (endBalance - startBalance == sessionProfit) exactly
        val startBal = java.math.BigDecimal("35.08")
        var curBal = startBal
        var sessionProfit = java.math.BigDecimal.ZERO
        val bet = java.math.BigDecimal("0.01")
        val winPayout = java.math.BigDecimal("0.0198")
        repeat(1000) { i ->
            val payout = if (i % 2 == 0) winPayout else java.math.BigDecimal.ZERO
            val profit = DiceViewModel.normalizeScale(payout.subtract(bet))
            curBal = DiceViewModel.normalizeScale(curBal.add(profit))
            sessionProfit = DiceViewModel.normalizeScale(sessionProfit.add(profit))
        }
        assertEquals(0, curBal.subtract(startBal).compareTo(sessionProfit))
        assertEquals(0, java.math.BigDecimal("-0.1").compareTo(sessionProfit))
    }

    @Test
    fun testStablecoinEightDecimalsAndAnchoredSessionBalance() {
        // 1. All crypto coins including stablecoins use 8 decimals; only pure fiat (INR/USD/EUR) uses 2
        val pureFiat = setOf("INR", "USD", "EUR")
        for (coin in SupportedCoins.all) {
            if (coin.code in pureFiat) {
                assertEquals("${coin.code} should use 2 decimals", 2, coin.decimals)
                assertEquals(0.01, SupportedCoins.minUnit(coin), 0.0)
                assertEquals("0.00", SupportedCoins.formatAmount(0.0, coin, includeSymbol = false))
            } else {
                assertEquals("${coin.code} should use 8 decimals", 8, coin.decimals)
                assertEquals(0.00000001, SupportedCoins.minUnit(coin), 0.0)
                assertEquals("0.00000000", SupportedCoins.formatAmount(0.0, coin, includeSymbol = false))
            }
        }
        assertEquals("0.00008192", SupportedCoins.formatAmount(0.00008192, SupportedCoins.USDT, includeSymbol = false))
        assertEquals("0.00008192", SupportedCoins.formatAmount(0.00008192, SupportedCoins.USDC, includeSymbol = false))
        assertEquals("0.00008192", SupportedCoins.formatAmount(0.00008192, SupportedCoins.BUSD, includeSymbol = false))
        assertEquals("0.00008192", SupportedCoins.formatAmount(0.00008192, SupportedCoins.DAI, includeSymbol = false))

        // 2. With DisplayCurrency.OFF, stablecoins keep 8 digits in ViewModel bet stepping
        val vm = DiceViewModel(app)
        vm.updateSettings(vm.uiState.value.settings.copy(displayCurrency = DisplayCurrency.OFF))
        for (stable in listOf(SupportedCoins.USDT, SupportedCoins.USDC, SupportedCoins.BUSD, SupportedCoins.DAI)) {
            vm.selectCoin(stable)
            assertEquals("0.00000000", vm.uiState.value.betAmountText)
            vm.doubleBet()
            assertEquals("0.00000001", vm.uiState.value.betAmountText)
            vm.halveBet()
            assertEquals("0.00000000", vm.uiState.value.betAmountText)
        }
        vm.selectCoin(SupportedCoins.INR)
        assertEquals("0.00", vm.uiState.value.betAmountText)

        // 3. Base balance + session profit strictly anchors expected balance (1000 + 4 = 1004)
        val expected = DiceViewModel.computeExpectedSessionBalance(
            baseBalance = java.math.BigDecimal("1000"),
            sessionProfit = java.math.BigDecimal("4")
        )
        assertEquals(0, java.math.BigDecimal("1004").compareTo(expected))

        // 4. Reject lagging server snapshots inside cooldown window; accept exact match or post-cooldown update
        assertFalse(
            DiceViewModel.shouldAcceptServerBalanceSnapshot(
                requestVersion = 3L,
                currentVersion = 3L,
                requestCoinCode = "INR",
                currentCoinCode = "INR",
                isRolling = false,
                hasSessionBets = true,
                msSinceLastRoll = 100L,
                serverBalance = java.math.BigDecimal("1000"),
                expectedLocalBalance = expected
            )
        )
        assertFalse(
            DiceViewModel.shouldAcceptServerBalanceSnapshot(
                requestVersion = 3L,
                currentVersion = 3L,
                requestCoinCode = "INR",
                currentCoinCode = "INR",
                isRolling = false,
                hasSessionBets = true,
                msSinceLastRoll = 1500L,
                serverBalance = java.math.BigDecimal("996"),
                expectedLocalBalance = expected
            )
        )
        assertTrue(
            DiceViewModel.shouldAcceptServerBalanceSnapshot(
                requestVersion = 3L,
                currentVersion = 3L,
                requestCoinCode = "INR",
                currentCoinCode = "INR",
                isRolling = false,
                hasSessionBets = true,
                msSinceLastRoll = 100L,
                serverBalance = java.math.BigDecimal("1004"),
                expectedLocalBalance = expected
            )
        )
        assertTrue(
            DiceViewModel.shouldAcceptServerBalanceSnapshot(
                requestVersion = 3L,
                currentVersion = 3L,
                requestCoinCode = "INR",
                currentCoinCode = "INR",
                isRolling = false,
                hasSessionBets = true,
                msSinceLastRoll = DiceViewModel.BALANCE_SYNC_SETTLE_COOLDOWN_MS,
                serverBalance = java.math.BigDecimal("1002"),
                expectedLocalBalance = expected
            )
        )
    }

    @Test
    fun testCryptoFiatFloatingBalanceLogoAndNoCryptoTextSymbol() {
        // 1. Only pure fiat keeps text symbols; all crypto coins (and DisplayCurrency.USDT) have empty symbol
        assertEquals("₹", SupportedCoins.INR.symbol)
        assertEquals("$", SupportedCoins.USD.symbol)
        assertEquals("€", SupportedCoins.EUR.symbol)
        assertEquals("₹", DisplayCurrency.INR.symbol)
        assertEquals("$", DisplayCurrency.USD.symbol)
        assertEquals("", DisplayCurrency.USDT.symbol)
        assertEquals("₹10.00", SupportedCoins.formatAmount(10.0, SupportedCoins.INR))
        assertEquals("$10.00", SupportedCoins.formatAmount(10.0, SupportedCoins.USD))
        assertEquals("€10.00", SupportedCoins.formatAmount(10.0, SupportedCoins.EUR))

        val pureFiat = setOf("INR", "USD", "EUR")
        for (coin in SupportedCoins.all) {
            if (coin.code !in pureFiat) {
                assertEquals("${coin.code} should have no text symbol", "", coin.symbol)
                assertEquals("0.00008192", SupportedCoins.formatAmount(0.00008192, coin))
                assertEquals("-0.00008192", SupportedCoins.formatProfit(-0.00008192, coin, includePlus = true))
            }
        }

        // 2. Floating window & icon balance shows logo($value) ONLY for crypto when fiat value is enabled & visible
        val vm = DiceViewModel(app)
        val rates = ExchangeRates(
            usdPrices = mapOf("USD" to 1.0, "USDC" to 1.0, "USDT" to 1.0, "BTC" to 90000.0),
            usdToInr = 85.0,
            usdtToUsd = 1.0,
            updatedAtMs = 1700000000000L
        )
        val cryptoFiatState = vm.buildFloatingWindowState(
            DiceUiState(
                activeCoin = SupportedCoins.USDC,
                balances = mapOf("USDC" to 10.0),
                sessionProfit = -0.10,
                sessionWagered = 0.50,
                balanceHidden = false,
                settings = MultiplierSettings(displayCurrency = DisplayCurrency.INR),
                exchangeRates = rates
            )
        )
        assertEquals("USDC", cryptoFiatState.balanceCoinCode)
        assertTrue(cryptoFiatState.showBalanceCoinLogo)
        assertEquals("₹850.00", cryptoFiatState.balanceText)
        assertEquals("₹850.00", cryptoFiatState.compactBalanceText)
        assertEquals("-₹8.50", cryptoFiatState.profitText)
        assertEquals("₹42.50", cryptoFiatState.wageredText)

        // Crypto with DisplayCurrency.OFF -> logo + numeric balance, no brackets, no text symbol
        val cryptoOffState = vm.buildFloatingWindowState(
            DiceUiState(
                activeCoin = SupportedCoins.BTC,
                balances = mapOf("BTC" to 0.0001),
                settings = MultiplierSettings(displayCurrency = DisplayCurrency.OFF),
                exchangeRates = rates
            )
        )
        assertEquals("BTC", cryptoOffState.balanceCoinCode)
        assertTrue(cryptoOffState.showBalanceCoinLogo)
        assertEquals("0.00010000", cryptoOffState.balanceText)
        assertEquals("0.00010000", cryptoOffState.compactBalanceText)

        // Crypto with balance hidden -> no logo, masked balance
        val cryptoHiddenState = vm.buildFloatingWindowState(
            DiceUiState(
                activeCoin = SupportedCoins.USDC,
                balances = mapOf("USDC" to 10.0),
                balanceHidden = true,
                settings = MultiplierSettings(displayCurrency = DisplayCurrency.INR),
                exchangeRates = rates
            )
        )
        assertFalse(cryptoHiddenState.showBalanceCoinLogo)
        assertEquals("••••••", cryptoHiddenState.balanceText)

        // Pure fiat (INR, USD, EUR) -> no crypto coin logo, symbol + balance only
        val inrOffState = vm.buildFloatingWindowState(
            DiceUiState(
                activeCoin = SupportedCoins.INR,
                balances = mapOf("INR" to 850.0),
                settings = MultiplierSettings(displayCurrency = DisplayCurrency.OFF),
                exchangeRates = rates
            )
        )
        assertFalse(inrOffState.showBalanceCoinLogo)
        assertEquals("₹850.00", inrOffState.balanceText)

        val fiatConvertedState = vm.buildFloatingWindowState(
            DiceUiState(
                activeCoin = SupportedCoins.INR,
                balances = mapOf("INR" to 850.0),
                settings = MultiplierSettings(displayCurrency = DisplayCurrency.USD),
                exchangeRates = rates
            )
        )
        assertFalse(fiatConvertedState.showBalanceCoinLogo)
        assertEquals("$10.00", fiatConvertedState.balanceText)

        val euroState = vm.buildFloatingWindowState(
            DiceUiState(
                activeCoin = SupportedCoins.EUR,
                balances = mapOf("EUR" to 50.0),
                settings = MultiplierSettings(displayCurrency = DisplayCurrency.OFF),
                exchangeRates = rates
            )
        )
        assertFalse(euroState.showBalanceCoinLogo)
        assertEquals("€50.00", euroState.balanceText)

        // 3. CoinBadgeBitmapRenderer renders and caches exact vector marks for all 25 coins
        for (coin in SupportedCoins.all) {
            val bmp = com.example.service.CoinBadgeBitmapRenderer.getBitmap(coin.code, 64)
            assertEquals(64, bmp.width)
            assertEquals(64, bmp.height)
        }
        val btcBmp1 = com.example.service.CoinBadgeBitmapRenderer.getBitmap("BTC", 64)
        val btcBmp2 = com.example.service.CoinBadgeBitmapRenderer.getBitmap("btc", 64)
        assertTrue(btcBmp1 === btcBmp2)

        // 4. Overlay XML layouts contain the new coin logo ImageViews beside balance TextViews
        val inflater = android.view.LayoutInflater.from(app)
        val smallWin = inflater.inflate(R.layout.overlay_small_window, null)
        assertNotNull(smallWin.findViewById(R.id.floating_balance_pill))
        assertNotNull(smallWin.findViewById(R.id.floating_balance_coin_icon))
        assertNotNull(smallWin.findViewById(R.id.floating_balance_text))

        val miniPill = inflater.inflate(R.layout.overlay_mini_pill, null)
        assertNotNull(miniPill.findViewById(R.id.mini_logo_balance_container))
        assertNotNull(miniPill.findViewById(R.id.mini_logo_balance_coin_icon))
        assertNotNull(miniPill.findViewById(R.id.mini_logo_balance_text))
    }

    @Test
    fun testDualBetButtonsSettingPersistence() {
        val defaultSettings = repo.loadMultiplierSettings()
        assertFalse(defaultSettings.dualBetButtonsInMain)

        val vm = DiceViewModel(app)
        assertFalse(vm.uiState.value.settings.dualBetButtonsInMain)

        vm.updateSettings(vm.uiState.value.settings.copy(dualBetButtonsInMain = true))
        assertTrue(vm.uiState.value.settings.dualBetButtonsInMain)
        assertTrue(repo.loadMultiplierSettings().dualBetButtonsInMain)

        val reloadedVm = DiceViewModel(app)
        assertTrue(reloadedVm.uiState.value.settings.dualBetButtonsInMain)
    }

    @Test
    fun testTargetProfitOffsetAndPersistence() {
        // Defaults are disabled and 0
        val defaultSettings = repo.loadMultiplierSettings()
        assertFalse(defaultSettings.targetProfitEnabled)
        assertEquals(0.0, defaultSettings.targetProfitAmount, 0.0)
        assertEquals(0.0, defaultSettings.effectiveTargetProfitOffset(), 0.0)

        // Persistence round-trip via DiceViewModel & SettingsRepository
        val vm = DiceViewModel(app)
        val enabledSettings = vm.uiState.value.settings.copy(
            targetProfitEnabled = true,
            targetProfitAmount = 100.0
        )
        vm.updateSettings(enabledSettings)
        val loaded = repo.loadMultiplierSettings()
        assertTrue(loaded.targetProfitEnabled)
        assertEquals(100.0, loaded.targetProfitAmount, 0.0001)
        assertEquals(100.0, loaded.effectiveTargetProfitOffset(), 0.0001)

        // Disabled setting returns 0 offset even if amount is set
        val disabledWithAmount = loaded.copy(targetProfitEnabled = false, targetProfitAmount = 50.0)
        assertEquals(0.0, disabledWithAmount.effectiveTargetProfitOffset(), 0.0)

        // History shifting respects scale and target offset
        val shifted = com.example.model.adjustedProfitHistory(
            rawHistory = listOf(0.0, 0.5, 1.5),
            targetOffset = 100.0,
            displayScale = 80.0
        )
        assertEquals(listOf(-100.0, -60.0, 20.0), shifted)

        // Floating window displays profit minus target without changing real balance
        val baseState = DiceUiState(
            activeCoin = SupportedCoins.INR,
            balances = mapOf("INR" to 500.0),
            sessionProfit = 0.0,
            profitHistory = listOf(0.0),
            settings = enabledSettings.copy(displayCurrency = DisplayCurrency.OFF)
        )
        val atZero = vm.buildFloatingWindowState(baseState)
        assertEquals("₹500.00", atZero.balanceText)
        assertEquals("-₹100.00", atZero.profitText)
        assertFalse(atZero.isPositive)
        assertEquals(listOf(-100.0), atZero.profitHistory)

        val atForty = vm.buildFloatingWindowState(
            baseState.copy(sessionProfit = 40.0, profitHistory = listOf(0.0, 40.0))
        )
        assertEquals("₹500.00", atForty.balanceText)
        assertEquals("-₹60.00", atForty.profitText)
        assertFalse(atForty.isPositive)
        assertEquals(listOf(-100.0, -60.0), atForty.profitHistory)

        val pastTarget = vm.buildFloatingWindowState(
            baseState.copy(sessionProfit = 125.0, profitHistory = listOf(0.0, 40.0, 125.0))
        )
        assertEquals("₹500.00", pastTarget.balanceText)
        assertEquals("+₹25.00", pastTarget.profitText)
        assertTrue(pastTarget.isPositive)
        assertEquals(listOf(-100.0, -60.0, 25.0), pastTarget.profitHistory)

        // Reloaded ViewModel preserves Target Profit settings
        val reloadedVm = DiceViewModel(app)
        assertTrue(reloadedVm.uiState.value.settings.targetProfitEnabled)
        assertEquals(100.0, reloadedVm.uiState.value.settings.targetProfitAmount, 0.0001)
    }

    @Test
    fun testEdgeDockLogoRecoveryGuard() {
        // Newly added logo bubble has isAttachedToWindow == false until the next traversal;
        // it must NOT be torn down and recreated until an unexpected detach actually occurs.
        assertFalse(
            FloatingWindowService.shouldRecreateLogoBubble(
                isDocked = true,
                isSwitching = false,
                detachedUnexpectedly = false
            )
        )
        assertFalse(
            FloatingWindowService.shouldRecreateLogoBubble(
                isDocked = true,
                isSwitching = true,
                detachedUnexpectedly = true
            )
        )
        assertFalse(
            FloatingWindowService.shouldRecreateLogoBubble(
                isDocked = false,
                isSwitching = false,
                detachedUnexpectedly = true
            )
        )
        assertTrue(
            FloatingWindowService.shouldRecreateLogoBubble(
                isDocked = true,
                isSwitching = false,
                detachedUnexpectedly = true
            )
        )

        // End-to-end Robolectric check: start FloatingWindowService with Target Profit enabled,
        // dock to edge, pump main looper, push live AutoBet updates, and confirm logo stays visible.
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
        FloatingWindowService.updateState(
            com.example.service.FloatingWindowState(
                balanceText = "₹500.00",
                compactBalanceText = "₹500.00",
                betAmountText = "₹1.00",
                profitText = "-₹100.00",
                isPositive = false,
                profitHistory = listOf(-100.0),
                isAutoRunning = true
            )
        )
        val controller = org.robolectric.Robolectric.buildService(FloatingWindowService::class.java)
            .create()
        val service = controller.get()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        val expandedField = FloatingWindowService::class.java.getDeclaredField("expandedView")
        expandedField.isAccessible = true
        val expandedView = expandedField.get(service) as android.view.View
        expandedView.findViewById<android.view.View>(R.id.floating_btn_minimize).performClick()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        val logoField = FloatingWindowService::class.java.getDeclaredField("logoBubbleView")
        logoField.isAccessible = true
        val logoBubble = logoField.get(service) as? android.view.View
        assertNotNull("Docked logo bubble must remain present after docking with Target Profit enabled", logoBubble)
        assertEquals(android.view.View.VISIBLE, logoBubble!!.visibility)
        assertEquals(1f, logoBubble.alpha, 0.001f)
        val profitView = logoBubble.findViewById<android.widget.TextView>(R.id.mini_logo_bet_profit_text)
        assertTrue(profitView.text.toString().contains("-₹100.00"))
        val logoImg = logoBubble.findViewById<android.widget.ImageView>(R.id.mini_logo_image)
        assertEquals(android.view.View.VISIBLE, logoImg.visibility)
        assertEquals(1f, logoImg.alpha, 0.001f)

        // Rapid AutoBet updates while docked with Target Profit crossing from negative to positive
        FloatingWindowService.updateState(
            com.example.service.FloatingWindowState(
                balanceText = "₹540.00",
                compactBalanceText = "₹540.00",
                betAmountText = "₹2.00",
                profitText = "-₹60.00",
                isPositive = false,
                wins = 2,
                losses = 1,
                profitHistory = listOf(-100.0, -60.0),
                isAutoRunning = true
            )
        )
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(logoField.get(service) === logoBubble)
        assertEquals(android.view.View.VISIBLE, logoBubble.visibility)
        assertTrue(profitView.text.toString().contains("-₹60.00"))

        FloatingWindowService.updateState(
            com.example.service.FloatingWindowState(
                balanceText = "₹625.00",
                compactBalanceText = "₹625.00",
                betAmountText = "₹1.00",
                profitText = "+₹25.00",
                isPositive = true,
                wins = 5,
                losses = 1,
                profitHistory = listOf(-100.0, -60.0, 25.0),
                isAutoRunning = false
            )
        )
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(logoField.get(service) === logoBubble)
        assertEquals(android.view.View.VISIBLE, logoBubble.visibility)
        assertTrue(profitView.text.toString().contains("+₹25.00"))

        controller.destroy()
    }
}



