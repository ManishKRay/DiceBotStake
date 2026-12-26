package com.example.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

data class FloatingRollBadge(
    val text: String,
    val isWin: Boolean
)

data class FloatingWindowState(
    val balanceText: String = "0.00 INR",
    val compactBalanceText: String = "0.00 INR",
    val balanceCoinCode: String = "INR",
    val showBalanceCoinLogo: Boolean = false,
    val betAmountText: String = "0.00",
    val betAmountEditableText: String = "0.00",
    val betStepLabel: String = "2×",
    val betStepEnabled: Boolean = true,
    val profitText: String = "+0.00",
    val isPositive: Boolean = true,
    val wageredText: String = "0.00",
    val wins: Int = 0,
    val losses: Int = 0,
    val curStreak: Int = 0,
    val maxStreak: Int = 0,
    val bustLabel: String = "B 0",
    val bustAlert: Boolean = false,
    val flatBustLabel: String = "F 0",
    val flatBustAlert: Boolean = false,
    val recentRolls: List<FloatingRollBadge> = emptyList(),
    val profitHistory: List<Double> = listOf(0.0),
    val isAutoRunning: Boolean = false,
    val isRolling: Boolean = false,
    val isAutoMode: Boolean = true,
    val showResetStatsButton: Boolean = true,
    val iconShowWL: Boolean = true,
    val iconShowBetProfit: Boolean = true,
    val iconShowBalance: Boolean = true,
    val hideInScreenshots: Boolean = true
)

sealed interface FloatingWindowAction {
    data object ManualBetClick : FloatingWindowAction
    data object ToggleAutoClick : FloatingWindowAction
    data object ResetStatsClick : FloatingWindowAction
    data object HalveBet : FloatingWindowAction
    data object DoubleBet : FloatingWindowAction
    data class SetBetAmount(val rawText: String) : FloatingWindowAction
}

enum class DockSide {
    NONE,
    LEFT,
    RIGHT
}

/**
 * Interactive floating small window overlay (SYSTEM_ALERT_WINDOW) that stays on top of other
 * apps: drag anywhere (no extra drag bar needed), swipe toward either edge to dock as a compact
 * Stake S logo with live W/L, tap to reopen, drag either bottom corner to resize freely, tap Bet
 * Amount to edit inline, and trigger Manual Bet or Start/Stop Auto directly.
 */
class FloatingWindowService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var expandedView: DraggableOverlayRoot? = null
    private var logoBubbleView: View? = null
    private var expandedParams: WindowManager.LayoutParams? = null
    private var logoParams: WindowManager.LayoutParams? = null
    private var snapAnimator: ValueAnimator? = null
    private var betPulseAnimator: ValueAnimator? = null
    private var isDockedAsLogo: Boolean = false
    private var isSwitchingLogoBubble: Boolean = false
    private var logoDetachedUnexpectedly: Boolean = false
    private var isLogoRecreatePosted: Boolean = false
    private var isEditingBet: Boolean = false
    private var lastGraphKey: String = ""
    private var lastGraphRenderMs: Long = 0L
    private var pendingGraphJob: Job? = null
    private var lastRollsKey: List<FloatingRollBadge>? = null
    private var lastLogoKey: String = ""
    private var lastLogoCoinKey: String = ""
    private var lastExpandedCoinKey: String = ""
    private var lastLogoMeasuredW: Int = -1
    private var lastLogoAnyVisible: Boolean? = null
    private val rollBadgeDrawables = arrayOfNulls<GradientDrawable>(5)

    private val prefs by lazy {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun density(): Float = resources.displayMetrics.density
    private fun screenWidth(): Int = resources.displayMetrics.widthPixels
    private fun screenHeight(): Int = resources.displayMetrics.heightPixels

    private fun minWidthPx(): Int = (206f * density()).toInt()
    private fun defaultWidthPx(): Int = (284f * density()).toInt()
    private fun maxWidthPx(): Int =
        (screenWidth() - (12f * density()).toInt()).coerceAtMost((400f * density()).toInt()).coerceAtLeast(minWidthPx())

    private fun savedWidthPx(): Int {
        val raw = prefs.getInt(KEY_WIDTH_PX, defaultWidthPx())
        return clampWindowWidth(raw, minWidthPx(), maxWidthPx())
    }

    private fun savedGraphExtraPx(): Int = prefs.getInt(KEY_GRAPH_EXTRA_PX, 0)
        .coerceIn((-16f * density()).toInt(), (72f * density()).toInt())

    override fun onCreate() {
        super.onCreate()
        if (!canDrawOverlay(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        _isShowing.value = true
        showExpanded()
        scope.launch {
            _windowState.collect { st ->
                bindState(st)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            prefs.edit().putBoolean(KEY_WAS_ACTIVE, false).apply()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!canDrawOverlay(this)) {
            prefs.edit().putBoolean(KEY_WAS_ACTIVE, false).apply()
            stopSelf()
            return START_NOT_STICKY
        }
        val wasRestartedBySystem = (intent == null)
        if (wasRestartedBySystem && !prefs.getBoolean(KEY_WAS_ACTIVE, false)) {
            stopSelf()
            return START_NOT_STICKY
        }
        prefs.edit().putBoolean(KEY_WAS_ACTIVE, true).apply()
        if (expandedView == null && logoBubbleView == null) {
            if (wasRestartedBySystem && prefs.getBoolean(KEY_WAS_DOCKED, false)) {
                val dockRight = prefs.getBoolean(KEY_DOCK_RIGHT, true)
                val savedY = prefs.getInt(KEY_POS_Y, (110f * density()).toInt())
                switchToLogoBubble(dockOnRight = dockRight, targetY = savedY)
            } else {
                showExpanded()
            }
        } else if (isDockedAsLogo && !wasRestartedBySystem) {
            switchToExpanded()
        } else if (isDockedAsLogo) {
            logoBubbleView?.let { bubble ->
                if (shouldRecreateLogoBubble(isDockedAsLogo, isSwitchingLogoBubble, logoDetachedUnexpectedly)) {
                    val dockRight = prefs.getBoolean(KEY_DOCK_RIGHT, true)
                    val savedY = prefs.getInt(KEY_POS_Y, (110f * density()).toInt())
                    switchToLogoBubble(dockOnRight = dockRight, targetY = savedY)
                } else {
                    ensureLogoVisibleAndInBounds(bubble)
                }
            }
        }
        bindState(_windowState.value)
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val d = density()
        logoBubbleView?.let { bubble ->
            if (shouldRecreateLogoBubble(isDockedAsLogo, isSwitchingLogoBubble, logoDetachedUnexpectedly)) {
                val dockRight = prefs.getBoolean(KEY_DOCK_RIGHT, true)
                val savedY = prefs.getInt(KEY_POS_Y, (110f * d).toInt())
                switchToLogoBubble(dockOnRight = dockRight, targetY = savedY)
            } else {
                ensureLogoVisibleAndInBounds(bubble, forceRelayout = true)
            }
        }
        expandedView?.let { view ->
            expandedParams?.let { lp ->
                val clampedW = clampWindowWidth(lp.width, minWidthPx(), maxWidthPx())
                val maxX = (screenWidth() - clampedW).coerceAtLeast(0)
                val maxY = (screenHeight() - (160f * d).toInt()).coerceAtLeast(24)
                lp.width = clampedW
                lp.x = lp.x.coerceIn(0, maxX)
                lp.y = lp.y.coerceIn((24f * d).toInt(), maxY)
                lp.alpha = 1f
                view.visibility = View.VISIBLE
                view.alpha = 1f
                runCatching { windowManager?.updateViewLayout(view, lp) }
                view.invalidate()
            }
        }
    }

    override fun onDestroy() {
        exitBetEditMode(applyValue = false)
        snapAnimator?.cancel()
        pendingGraphJob?.cancel()
        pendingGraphJob = null
        scope.cancel()
        removeAllViews()
        _isShowing.value = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    @SuppressLint("InflateParams", "ClickableViewAccessibility")
    private fun showExpanded(anchorX: Int? = null, anchorY: Int? = null) {
        exitBetEditMode(applyValue = false)
        snapAnimator?.cancel()
        removeAllViews()
        isDockedAsLogo = false
        val wm = windowManager ?: return
        val d = density()
        val widthPx = savedWidthPx()
        val graphExtraPx = savedGraphExtraPx()
        val root = LayoutInflater.from(this).inflate(R.layout.overlay_small_window, null) as DraggableOverlayRoot

        val defaultX = prefs.getInt(KEY_POS_X, (16f * d).toInt())
        val defaultY = prefs.getInt(KEY_POS_Y, (110f * d).toInt())
        val maxX = (screenWidth() - widthPx).coerceAtLeast(0)
        val maxY = (screenHeight() - (220f * d).toInt()).coerceAtLeast(0)

        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        val initialFlags = if (_windowState.value.hideInScreenshots) {
            baseFlags or WindowManager.LayoutParams.FLAG_SECURE
        } else {
            baseFlags
        }
        val params = WindowManager.LayoutParams(
            widthPx,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            initialFlags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (anchorX ?: defaultX).coerceIn(0, maxX)
            y = (anchorY ?: defaultY).coerceIn((28f * d).toInt(), maxY)
            alpha = 1f
        }
        prefs.edit().putBoolean(KEY_WAS_DOCKED, false).apply()

        val resizeLeft = root.findViewById<View>(R.id.floating_resize_left)
        val resizeRight = root.findViewById<View>(R.id.floating_resize_right)
        val betTextView = root.findViewById<TextView>(R.id.floating_bet_amount_text)
        val betEditContainer = root.findViewById<View>(R.id.floating_bet_edit_container)
        val betEditInput = root.findViewById<EditText>(R.id.floating_bet_edit_input)
        val betEditDone = root.findViewById<View>(R.id.floating_bet_edit_done)

        root.findViewById<View>(R.id.floating_btn_expand)?.setOnClickListener {
            exitBetEditMode(applyValue = false)
            prefs.edit().putBoolean(KEY_WAS_ACTIVE, false).apply()
            val open = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            runCatching { startActivity(open) }
            stopSelf()
        }
        root.findViewById<View>(R.id.floating_btn_minimize)?.setOnClickListener {
            exitBetEditMode(applyValue = false)
            val dockRight = (params.x + params.width / 2f) >= (screenWidth() / 2f)
            val targetY = params.y
            root.post {
                if (expandedView === root && !isDockedAsLogo) {
                    switchToLogoBubble(dockOnRight = dockRight, targetY = targetY)
                }
            }
        }
        root.findViewById<View>(R.id.floating_btn_reset_stats)?.setOnClickListener {
            _actions.tryEmit(FloatingWindowAction.ResetStatsClick)
        }
        root.findViewById<View>(R.id.floating_btn_close)?.setOnClickListener {
            exitBetEditMode(applyValue = false)
            prefs.edit().putBoolean(KEY_WAS_ACTIVE, false).apply()
            stopSelf()
        }
        root.findViewById<View>(R.id.floating_btn_manual_bet)?.setOnClickListener { btn ->
            if (isEditingBet) exitBetEditMode(applyValue = true)
            if (!_windowState.value.isAutoRunning && !_windowState.value.isRolling) {
                btn.animate().cancel()
                btn.scaleX = 0.93f
                btn.scaleY = 0.93f
                btn.animate().scaleX(1f).scaleY(1f).setDuration(140L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
                _actions.tryEmit(FloatingWindowAction.ManualBetClick)
            }
        }
        root.findViewById<View>(R.id.floating_btn_primary)?.setOnClickListener {
            if (isEditingBet) exitBetEditMode(applyValue = true)
            _actions.tryEmit(FloatingWindowAction.ToggleAutoClick)
        }
        root.findViewById<View>(R.id.floating_btn_halve)?.setOnClickListener {
            if (isEditingBet) exitBetEditMode(applyValue = false)
            _actions.tryEmit(FloatingWindowAction.HalveBet)
        }
        root.findViewById<View>(R.id.floating_btn_double)?.setOnClickListener {
            if (isEditingBet) exitBetEditMode(applyValue = false)
            _actions.tryEmit(FloatingWindowAction.DoubleBet)
        }

        // Inline Bet Amount editing on click
        betTextView?.setOnClickListener {
            if (!_windowState.value.isAutoRunning) {
                enterBetEditMode()
            }
        }
        betEditDone?.setOnClickListener {
            exitBetEditMode(applyValue = true)
        }
        betEditInput?.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_GO) {
                exitBetEditMode(applyValue = true)
                true
            } else {
                false
            }
        }

        // Let corner resize handles and active bet EditText receive touches exclusively
        root.shouldIgnoreIntercept = { ev ->
            isPointInsideView(resizeLeft, ev.rawX, ev.rawY) ||
                isPointInsideView(resizeRight, ev.rawX, ev.rawY) ||
                (isEditingBet && isPointInsideView(betEditContainer, ev.rawX, ev.rawY))
        }

        // Press & drag from ANY point on the window; swipe to left/right edge to dock as S logo + W/L
        var dragStartX = 0
        var dragStartY = 0
        root.onDragStart = {
            if (isEditingBet) exitBetEditMode(applyValue = false)
            snapAnimator?.cancel()
            dragStartX = params.x
            dragStartY = params.y
        }
        root.onDragMove = { dx, dy, rawX, _ ->
            val minX = -(params.width * 0.45f).toInt()
            val maxDragX = screenWidth() - (params.width * 0.55f).toInt()
            val topLimit = (20f * d).toInt()
            val bottomLimit = (screenHeight() - (120f * d).toInt()).coerceAtLeast(topLimit)
            params.x = (dragStartX + dx).coerceIn(minX, maxDragX)
            params.y = (dragStartY + dy).coerceIn(topLimit, bottomLimit)

            val dockPreview = detectDockEdge(
                windowX = params.x,
                windowWidth = params.width,
                screenWidth = screenWidth(),
                fingerRawX = rawX,
                velocityX = 0f,
                density = d
            )
            root.alpha = if (dockPreview != DockSide.NONE) 0.72f else 1f
            runCatching { wm.updateViewLayout(root, params) }
        }
        root.onDragEnd = { rawX, _, velocityX ->
            root.alpha = 1f
            val dockSide = detectDockEdge(
                windowX = params.x,
                windowWidth = params.width,
                screenWidth = screenWidth(),
                fingerRawX = rawX,
                velocityX = velocityX,
                density = d
            )
            if (dockSide != DockSide.NONE) {
                val dockRight = dockSide == DockSide.RIGHT
                val targetY = params.y
                root.post {
                    if (expandedView === root && !isDockedAsLogo) {
                        switchToLogoBubble(
                            dockOnRight = dockRight,
                            targetY = targetY
                        )
                    }
                }
            } else {
                val clampedX = params.x.coerceIn(0, (screenWidth() - params.width).coerceAtLeast(0))
                val clampedY = params.y.coerceIn((24f * d).toInt(), (screenHeight() - (160f * d).toInt()).coerceAtLeast(24))
                animateWindowX(root, params, clampedX)
                params.y = clampedY
                prefs.edit()
                    .putInt(KEY_POS_X, clampedX)
                    .putInt(KEY_POS_Y, clampedY)
                    .apply()
            }
        }

        // Dual corner resize handlers (bottom-left & bottom-right)
        attachResizeListener(root, params, resizeRight, fromLeft = false)
        attachResizeListener(root, params, resizeLeft, fromLeft = true)

        expandedView = root
        expandedParams = params
        applyProportionalSizing(root, widthPx, graphExtraPx)
        val attached = runCatching { wm.addView(root, params) }.isSuccess
        if (!attached) {
            expandedView = null
            expandedParams = null
            stopSelf()
            return
        }
        bindState(_windowState.value)
    }

    private fun enterBetEditMode() {
        val root = expandedView ?: return
        val params = expandedParams ?: return
        val betTextView = root.findViewById<TextView>(R.id.floating_bet_amount_text) ?: return
        val betEditContainer = root.findViewById<View>(R.id.floating_bet_edit_container) ?: return
        val betEditInput = root.findViewById<EditText>(R.id.floating_bet_edit_input) ?: return

        isEditingBet = true
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        runCatching { windowManager?.updateViewLayout(root, params) }

        betTextView.visibility = View.GONE
        betEditContainer.visibility = View.VISIBLE
        betEditInput.setText(_windowState.value.betAmountEditableText)
        betEditInput.requestFocus()
        betEditInput.selectAll()
        betEditInput.postDelayed({
            runCatching {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(betEditInput, InputMethodManager.SHOW_IMPLICIT)
            }
        }, 80L)
    }

    private fun exitBetEditMode(applyValue: Boolean) {
        val root = expandedView
        val params = expandedParams
        if (!isEditingBet) return
        isEditingBet = false

        val betTextView = root?.findViewById<TextView>(R.id.floating_bet_amount_text)
        val betEditContainer = root?.findViewById<View>(R.id.floating_bet_edit_container)
        val betEditInput = root?.findViewById<EditText>(R.id.floating_bet_edit_input)

        if (applyValue && betEditInput != null) {
            val raw = betEditInput.text?.toString().orEmpty().trim()
            if (raw.isNotEmpty()) {
                _actions.tryEmit(FloatingWindowAction.SetBetAmount(raw))
            } else {
                _actions.tryEmit(FloatingWindowAction.SetBetAmount("0"))
            }
        }

        betEditInput?.let { input ->
            runCatching {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.hideSoftInputFromWindow(input.windowToken, 0)
            }
            input.clearFocus()
        }
        betEditContainer?.visibility = View.GONE
        betTextView?.visibility = View.VISIBLE

        if (root != null && params != null) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
            runCatching { windowManager?.updateViewLayout(root, params) }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachResizeListener(
        root: DraggableOverlayRoot,
        params: WindowManager.LayoutParams,
        handle: View?,
        fromLeft: Boolean
    ) {
        handle ?: return
        var startRawX = 0f
        var startRawY = 0f
        var startWidth = 0
        var startRightEdge = 0
        var startGraphExtra = 0

        handle.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (isEditingBet) exitBetEditMode(applyValue = false)
                    snapAnimator?.cancel()
                    startRawX = ev.rawX
                    startRawY = ev.rawY
                    startWidth = params.width
                    startRightEdge = params.x + params.width
                    startGraphExtra = savedGraphExtraPx()
                    root.alpha = 0.96f
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - startRawX).toInt()
                    val dy = (ev.rawY - startRawY).toInt()
                    val rawWidth = if (fromLeft) startWidth - dx else startWidth + dx
                    val newWidth = clampWindowWidth(rawWidth, minWidthPx(), maxWidthPx())
                    val newGraphExtra = (startGraphExtra + (dy * 0.65f).toInt())
                        .coerceIn((-16f * density()).toInt(), (72f * density()).toInt())

                    params.width = newWidth
                    if (fromLeft) {
                        params.x = (startRightEdge - newWidth).coerceAtLeast(0)
                    } else {
                        val maxX = (screenWidth() - newWidth).coerceAtLeast(0)
                        params.x = params.x.coerceIn(0, maxX)
                    }

                    applyProportionalSizing(root, newWidth, newGraphExtra)
                    runCatching { windowManager?.updateViewLayout(root, params) }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    root.alpha = 1f
                    val finalGraphExtra = currentGraphExtraPx(root, params.width)
                    prefs.edit()
                        .putInt(KEY_WIDTH_PX, params.width)
                        .putInt(KEY_GRAPH_EXTRA_PX, finalGraphExtra)
                        .putInt(KEY_POS_X, params.x.coerceAtLeast(0))
                        .apply()
                    bindState(_windowState.value)
                    true
                }
                else -> false
            }
        }
    }

    private fun currentGraphExtraPx(root: View, widthPx: Int): Int {
        val d = density()
        val scale = (widthPx.toFloat() / defaultWidthPx().toFloat()).coerceIn(0.72f, 1.45f)
        val baseGraphH = (64f * d * scale).roundToInt()
        val actualH = root.findViewById<View>(R.id.floating_graph)?.layoutParams?.height ?: baseGraphH
        return (actualH - baseGraphH).coerceIn((-16f * d).toInt(), (72f * d).toInt())
    }

    private fun applyProportionalSizing(root: View, widthPx: Int, graphExtraPx: Int) {
        val d = density()
        val scale = (widthPx.toFloat() / defaultWidthPx().toFloat()).coerceIn(0.72f, 1.45f)

        root.findViewById<View>(R.id.floating_top_bar)?.layoutParams?.let { lp ->
            lp.height = (26f * d * scale).roundToInt().coerceIn((22f * d).toInt(), (34f * d).toInt())
            root.findViewById<View>(R.id.floating_top_bar)?.layoutParams = lp
        }
        val headerBadgeH = (30f * d * scale).roundToInt().coerceIn((24f * d).toInt(), (38f * d).toInt())
        listOf(R.id.floating_streak_badge, R.id.floating_balance_pill, R.id.floating_bust_group).forEach { id ->
            root.findViewById<View>(id)?.let { v ->
                v.layoutParams.height = headerBadgeH
                v.requestLayout()
            }
        }
        root.findViewById<ImageView>(R.id.floating_balance_coin_icon)?.let { icon ->
            val iconSize = (14f * d * scale).roundToInt().coerceIn((11f * d).toInt(), (18f * d).toInt())
            icon.layoutParams.width = iconSize
            icon.layoutParams.height = iconSize
            icon.requestLayout()
        }
        root.findViewById<View>(R.id.floating_rolls_row)?.let { row ->
            row.layoutParams.height = (22f * d * scale).roundToInt().coerceIn((18f * d).toInt(), (30f * d).toInt())
            row.requestLayout()
        }
        root.findViewById<View>(R.id.floating_graph)?.let { graph ->
            val targetH = ((64f * d * scale).roundToInt() + graphExtraPx)
                .coerceIn((44f * d).toInt(), (150f * d).toInt())
            graph.layoutParams.height = targetH
            graph.requestLayout()
        }
        root.findViewById<View>(R.id.floating_actions_row)?.let { row ->
            row.layoutParams.height = (38f * d * scale).roundToInt().coerceIn((31f * d).toInt(), (48f * d).toInt())
            row.requestLayout()
        }
        val actionSp = (12f * scale).coerceIn(10f, 15f)
        root.findViewById<TextView>(R.id.floating_btn_manual_bet)?.setTextSize(TypedValue.COMPLEX_UNIT_SP, actionSp)
        root.findViewById<TextView>(R.id.floating_btn_primary)?.setTextSize(TypedValue.COMPLEX_UNIT_SP, actionSp)

        root.findViewById<View>(R.id.floating_bet_row)?.let { row ->
            row.layoutParams.height = (34f * d * scale).roundToInt().coerceIn((28f * d).toInt(), (44f * d).toInt())
            row.requestLayout()
        }

        // Crisp proportional text scaling
        root.findViewById<TextView>(R.id.floating_balance_text)?.setTextSize(
            TypedValue.COMPLEX_UNIT_SP,
            (11f * scale).coerceIn(9f, 14f)
        )
        root.findViewById<TextView>(R.id.floating_streak_badge)?.setTextSize(
            TypedValue.COMPLEX_UNIT_SP,
            (10f * scale).coerceIn(8.5f, 12.5f)
        )
        val bustSp = (10f * scale).coerceIn(8.5f, 12.5f)
        root.findViewById<TextView>(R.id.floating_bust_badge)?.setTextSize(TypedValue.COMPLEX_UNIT_SP, bustSp)
        root.findViewById<TextView>(R.id.floating_flat_bust_badge)?.setTextSize(TypedValue.COMPLEX_UNIT_SP, bustSp)
        root.findViewById<TextView>(R.id.floating_profit_text)?.setTextSize(
            TypedValue.COMPLEX_UNIT_SP,
            (10.5f * scale).coerceIn(9f, 13.5f)
        )
        root.findViewById<TextView>(R.id.floating_wagered_text)?.setTextSize(
            TypedValue.COMPLEX_UNIT_SP,
            (10f * scale).coerceIn(8.5f, 12.5f)
        )
        root.findViewById<TextView>(R.id.floating_wins_text)?.setTextSize(
            TypedValue.COMPLEX_UNIT_SP,
            (10.5f * scale).coerceIn(9f, 13f)
        )
        root.findViewById<TextView>(R.id.floating_losses_text)?.setTextSize(
            TypedValue.COMPLEX_UNIT_SP,
            (10f * scale).coerceIn(8.5f, 12.5f)
        )
        root.findViewById<TextView>(R.id.floating_bet_amount_text)?.setTextSize(
            TypedValue.COMPLEX_UNIT_SP,
            (11f * scale).coerceIn(9f, 13f)
        )
        val rollSp = (9.5f * scale).coerceIn(8f, 12f)
        listOf(
            R.id.floating_roll_0,
            R.id.floating_roll_1,
            R.id.floating_roll_2,
            R.id.floating_roll_3,
            R.id.floating_roll_4
        ).forEach { id ->
            root.findViewById<TextView>(id)?.setTextSize(TypedValue.COMPLEX_UNIT_SP, rollSp)
        }
    }

    @SuppressLint("InflateParams", "ClickableViewAccessibility")
    private fun switchToLogoBubble(dockOnRight: Boolean, targetY: Int) {
        if (isSwitchingLogoBubble) return
        val wm = windowManager ?: return
        isSwitchingLogoBubble = true
        try {
            exitBetEditMode(applyValue = false)
            snapAnimator?.cancel()
            val prevExpanded = expandedView
            val prevBubble = logoBubbleView

            val d = density()
            val edgeInset = (4f * d).toInt()
            val sw = screenWidth().coerceAtLeast((100f * d).toInt())
            val sh = screenHeight().coerceAtLeast((100f * d).toInt())

            val view = LayoutInflater.from(this).inflate(R.layout.overlay_mini_pill, null)
            // Clip the Stake S logo cleanly into a circle only once laid out (never 0x0!)
            view.findViewById<ImageView>(R.id.mini_logo_image)?.apply {
                visibility = View.VISIBLE
                alpha = 1f
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(v: View, outline: Outline) {
                        if (v.width > 0 && v.height > 0) {
                            outline.setOval(0, 0, v.width, v.height)
                        }
                    }
                }
                clipToOutline = (width > 0 && height > 0)
                addOnLayoutChangeListener { v, left, top, right, bottom, _, _, _, _ ->
                    val hasSize = (right - left) > 0 && (bottom - top) > 0
                    if (v.clipToOutline != hasSize) {
                        v.clipToOutline = hasSize
                    }
                    if (hasSize) {
                        v.invalidateOutline()
                    }
                }
            }
            // Reset logo bind caches before populating the newly inflated bubble
            lastLogoKey = ""
            lastLogoCoinKey = ""
            lastLogoMeasuredW = -1
            lastLogoAnyVisible = null

            val initialState = _windowState.value
            // Populate visible stat lines BEFORE measuring so width/height match enabled info accurately
            bindLogoBubble(view, initialState)
            lastLogoKey = logoStateKey(initialState)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(sw, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(sh, View.MeasureSpec.AT_MOST)
            )
            val estW = view.measuredWidth.coerceAtLeast((48f * d).toInt())
            val estH = view.measuredHeight.coerceAtLeast((48f * d).toInt())
            lastLogoMeasuredW = estW
            val startX = if (dockOnRight) (sw - estW - edgeInset).coerceAtLeast(0) else edgeInset
            val safeY = targetY.coerceIn((36f * d).toInt(), (sh - estH - (48f * d).toInt()).coerceAtLeast(36))

            val miniBaseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
            val miniFlags = if (initialState.hideInScreenshots) {
                miniBaseFlags or WindowManager.LayoutParams.FLAG_SECURE
            } else {
                miniBaseFlags
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayWindowType(),
                miniFlags,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = startX
                y = safeY
                alpha = 1f
            }
            view.visibility = View.VISIBLE
            view.alpha = 1f

            view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    if (v === logoBubbleView) {
                        logoDetachedUnexpectedly = false
                        v.post {
                            if (logoBubbleView === v && isDockedAsLogo) {
                                ensureLogoVisibleAndInBounds(v, forceRelayout = false)
                            }
                        }
                    }
                }

                override fun onViewDetachedFromWindow(v: View) {
                    if (v === logoBubbleView && isDockedAsLogo && !isSwitchingLogoBubble) {
                        logoDetachedUnexpectedly = true
                    }
                }
            })

            val touchSlop = ViewConfiguration.get(this).scaledTouchSlop.coerceAtLeast(8)
            var initialX = 0
            var initialY = 0
            var downRawX = 0f
            var downRawY = 0f
            var moved = false

            view.setOnTouchListener { _, ev ->
                val currentW = view.width.takeIf { it > 0 } ?: estW
                val currentH = view.height.takeIf { it > 0 } ?: estH
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        snapAnimator?.cancel()
                        initialX = params.x
                        initialY = params.y
                        downRawX = ev.rawX
                        downRawY = ev.rawY
                        moved = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (ev.rawX - downRawX).toInt()
                        val dy = (ev.rawY - downRawY).toInt()
                        if (!moved && hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                            moved = true
                        }
                        params.x = (initialX + dx).coerceIn(0, (screenWidth() - currentW).coerceAtLeast(0))
                        params.y = (initialY + dy).coerceIn(
                            (32f * d).toInt(),
                            (screenHeight() - currentH - (32f * d).toInt()).coerceAtLeast(32)
                        )
                        runCatching { wm.updateViewLayout(view, params) }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (!moved) {
                            view.post {
                                if (logoBubbleView === view && isDockedAsLogo) {
                                    switchToExpanded()
                                }
                            }
                        } else {
                            val snapRight = (params.x + currentW / 2f) >= (screenWidth() / 2f)
                            val targetX = if (snapRight) {
                                (screenWidth() - currentW - edgeInset).coerceAtLeast(0)
                            } else {
                                edgeInset
                            }
                            prefs.edit()
                                .putBoolean(KEY_DOCK_RIGHT, snapRight)
                                .putInt(KEY_POS_Y, params.y)
                                .apply()
                            animateWindowX(view, params, targetX)
                        }
                        true
                    }
                    else -> false
                }
            }

            // Add the new logo bubble BEFORE removing the expanded window so there is never a blank gap
            val attached = runCatching { wm.addView(view, params) }.isSuccess
            if (!attached) {
                if (prevExpanded == null && prevBubble == null) {
                    stopSelf()
                }
                return
            }

            isDockedAsLogo = true
            logoDetachedUnexpectedly = false
            isLogoRecreatePosted = false
            logoBubbleView = view
            logoParams = params
            expandedView = null
            expandedParams = null
            clearExpandedCaches()

            prevExpanded?.let { old -> runCatching { wm.removeView(old) } }
            prevBubble?.let { old -> if (old !== view) runCatching { wm.removeView(old) } }

            prefs.edit()
                .putBoolean(KEY_WAS_DOCKED, true)
                .putBoolean(KEY_DOCK_RIGHT, dockOnRight)
                .putInt(KEY_POS_Y, safeY)
                .apply()

            // Re-verify position and visibility once attached & laid out on the next frame
            view.post {
                if (logoBubbleView === view && isDockedAsLogo) {
                    ensureLogoVisibleAndInBounds(view, forceRelayout = false)
                }
            }
        } finally {
            isSwitchingLogoBubble = false
        }
    }

    private fun switchToExpanded() {
        val dockRight = prefs.getBoolean(KEY_DOCK_RIGHT, true)
        val prevY = logoParams?.y ?: prefs.getInt(KEY_POS_Y, (110f * density()).toInt())
        val widthPx = savedWidthPx()
        val margin = (8f * density()).toInt()
        val openX = if (dockRight) {
            (screenWidth() - widthPx - margin).coerceAtLeast(0)
        } else {
            margin
        }
        showExpanded(anchorX = openX, anchorY = prevY)
    }

    private fun animateWindowX(view: View, params: WindowManager.LayoutParams, targetX: Int) {
        snapAnimator?.cancel()
        val startX = params.x
        if (startX == targetX) return
        snapAnimator = ValueAnimator.ofInt(startX, targetX).apply {
            duration = 170L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                runCatching { windowManager?.updateViewLayout(view, params) }
            }
            start()
        }
    }

    private fun isPointInsideView(view: View?, rawX: Float, rawY: Float): Boolean {
        view ?: return false
        if (view.visibility != View.VISIBLE) return false
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        val hitPad = (8f * density()).toInt()
        val rect = Rect(
            loc[0] - hitPad,
            loc[1] - hitPad,
            loc[0] + view.width + hitPad,
            loc[1] + view.height + hitPad
        )
        return rect.contains(rawX.toInt(), rawY.toInt())
    }

    private fun bindLogoBubble(bubble: View, state: FloatingWindowState) {
        val d = density()
        val runningColor = Color.parseColor("#1475E1")
        val stoppedColor = Color.parseColor("#6B7A88")
        val profitColor = if (state.isPositive) Color.parseColor("#00E701") else Color.parseColor("#FF4B6B")
        val isActive = state.isAutoRunning || state.isRolling

        // Circular Stake logo border: Blue when running, Grey when stopped (no separate green dot)
        val ringView = bubble.findViewById<View>(R.id.mini_logo_ring)
        val ringDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#FF0E1821"))
            setStroke((2.5f * d).toInt().coerceAtLeast(2), if (isActive) runningColor else stoppedColor)
        }
        ringView?.background = ringDrawable

        val wlView = bubble.findViewById<TextView>(R.id.mini_logo_wl_text)
        val betProfitView = bubble.findViewById<TextView>(R.id.mini_logo_bet_profit_text)
        val balContainer = bubble.findViewById<View>(R.id.mini_logo_balance_container)
        val balCoinIcon = bubble.findViewById<ImageView>(R.id.mini_logo_balance_coin_icon)
        val balView = bubble.findViewById<TextView>(R.id.mini_logo_balance_text)
        val statsContainer = bubble.findViewById<View>(R.id.mini_logo_stats_container)

        wlView?.apply {
            visibility = if (state.iconShowWL) View.VISIBLE else View.GONE
            if (state.iconShowWL) {
                text = "${state.wins}W/${state.losses}L"
            }
        }
        betProfitView?.apply {
            visibility = if (state.iconShowBetProfit) View.VISIBLE else View.GONE
            if (state.iconShowBetProfit) {
                val betPart = state.betAmountText
                val sep = " | "
                val profitPart = state.profitText
                val ssb = SpannableStringBuilder(betPart + sep + profitPart)
                ssb.setSpan(
                    ForegroundColorSpan(Color.WHITE),
                    0,
                    betPart.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                ssb.setSpan(
                    ForegroundColorSpan(Color.parseColor("#8196A8")),
                    betPart.length,
                    betPart.length + sep.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                ssb.setSpan(
                    ForegroundColorSpan(profitColor),
                    betPart.length + sep.length,
                    ssb.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                text = ssb
            }
        }
        balContainer?.visibility = if (state.iconShowBalance) View.VISIBLE else View.GONE
        if (state.iconShowBalance) {
            if (state.showBalanceCoinLogo) {
                val coinKey = "${state.balanceCoinCode}|${state.showBalanceCoinLogo}"
                balCoinIcon?.apply {
                    if (coinKey != lastLogoCoinKey) {
                        lastLogoCoinKey = coinKey
                        val iconPx = (10f * d * 2f).roundToInt().coerceIn(48, 96)
                        setImageBitmap(CoinBadgeBitmapRenderer.getBitmap(state.balanceCoinCode, iconPx))
                        contentDescription = "${state.balanceCoinCode} logo"
                    }
                    visibility = View.VISIBLE
                }
            } else {
                lastLogoCoinKey = ""
                balCoinIcon?.visibility = View.GONE
            }
            balView?.text = state.compactBalanceText
        }

        val anyVisible = state.iconShowWL || state.iconShowBetProfit || state.iconShowBalance
        if (anyVisible != lastLogoAnyVisible) {
            lastLogoAnyVisible = anyVisible
            statsContainer?.visibility = if (anyVisible) View.VISIBLE else View.GONE
            if (anyVisible) {
                bubble.setBackgroundResource(R.drawable.bg_floating_window)
                val padH = (6f * d).toInt()
                val padV = (5f * d).toInt()
                bubble.setPadding(padH, padV, padH, padV)
            } else {
                bubble.background = null
                bubble.setPadding(0, 0, 0, 0)
            }
        }
    }

    private fun logoStateKey(state: FloatingWindowState): String {
        val isActive = state.isAutoRunning || state.isRolling
        return "$isActive|${state.wins}|${state.losses}|${state.betAmountText}|${state.profitText}|${state.compactBalanceText}|${state.balanceCoinCode}|${state.showBalanceCoinLogo}|${state.iconShowWL}|${state.iconShowBetProfit}|${state.iconShowBalance}"
    }

    private fun bindState(state: FloatingWindowState) {
        val profitColor = if (state.isPositive) Color.parseColor("#00E701") else Color.parseColor("#FF4B6B")
        val winBgColor = Color.parseColor("#00E701")
        val lossBgColor = Color.parseColor("#2F4553")

        logoBubbleView?.let { bubble ->
            if (shouldRecreateLogoBubble(isDockedAsLogo, isSwitchingLogoBubble, logoDetachedUnexpectedly)) {
                if (!isLogoRecreatePosted) {
                    isLogoRecreatePosted = true
                    val dockRight = prefs.getBoolean(KEY_DOCK_RIGHT, true)
                    val savedY = prefs.getInt(KEY_POS_Y, (110f * density()).toInt())
                    scope.launch {
                        isLogoRecreatePosted = false
                        if (isDockedAsLogo && logoDetachedUnexpectedly) {
                            switchToLogoBubble(dockOnRight = dockRight, targetY = savedY)
                        }
                    }
                }
                return
            }
            syncScreenshotFlag(bubble, logoParams, state.hideInScreenshots)
            val logoKey = logoStateKey(state)
            if (logoKey != lastLogoKey) {
                val prevAny = lastLogoAnyVisible
                lastLogoKey = logoKey
                bindLogoBubble(bubble, state)
                val needsVisibilityFix = bubble.visibility != View.VISIBLE || bubble.alpha < 1f
                if (needsVisibilityFix || prevAny != lastLogoAnyVisible || !state.isAutoRunning) {
                    ensureLogoVisibleAndInBounds(bubble, forceRelayout = false)
                } else {
                    // Only invoke WindowManager layout IPC during AutoBet if bubble width actually changed
                    bubble.measure(
                        View.MeasureSpec.makeMeasureSpec(screenWidth(), View.MeasureSpec.AT_MOST),
                        View.MeasureSpec.makeMeasureSpec(screenHeight(), View.MeasureSpec.AT_MOST)
                    )
                    val measuredW = bubble.measuredWidth.coerceAtLeast((48f * density()).toInt())
                    if (measuredW != lastLogoMeasuredW) {
                        lastLogoMeasuredW = measuredW
                        ensureLogoVisibleAndInBounds(bubble, forceRelayout = false)
                    }
                }
            } else {
                // Keep logo explicitly visible and inside bounds even without state changes
                if (bubble.visibility != View.VISIBLE || bubble.alpha < 1f) {
                    ensureLogoVisibleAndInBounds(bubble, forceRelayout = true)
                }
            }
        }

        expandedView?.let { view ->
            // Always update balance + profit + stats FIRST so they stay perfectly in lockstep with zero delay
            val balCoinIcon = view.findViewById<ImageView>(R.id.floating_balance_coin_icon)
            val balTextView = view.findViewById<TextView>(R.id.floating_balance_text)
            if (state.showBalanceCoinLogo) {
                val coinKey = "${state.balanceCoinCode}|${state.showBalanceCoinLogo}"
                balCoinIcon?.apply {
                    if (coinKey != lastExpandedCoinKey) {
                        lastExpandedCoinKey = coinKey
                        val iconPx = (14f * density() * 2f).roundToInt().coerceIn(56, 112)
                        setImageBitmap(CoinBadgeBitmapRenderer.getBitmap(state.balanceCoinCode, iconPx))
                        contentDescription = "${state.balanceCoinCode} logo"
                    }
                    visibility = View.VISIBLE
                }
            } else {
                lastExpandedCoinKey = ""
                balCoinIcon?.visibility = View.GONE
            }
            balTextView?.text = state.balanceText
            view.findViewById<TextView>(R.id.floating_profit_text)?.apply {
                text = "Profit ${state.profitText}"
                setTextColor(profitColor)
            }
            view.findViewById<TextView>(R.id.floating_wagered_text)?.text = "Wag ${state.wageredText}"
            view.findViewById<TextView>(R.id.floating_wins_text)?.text = "Wins ${state.wins}"
            view.findViewById<TextView>(R.id.floating_losses_text)?.text = "Losses ${state.losses}"

            syncScreenshotFlag(view, expandedParams, state.hideInScreenshots)
            view.findViewById<TextView>(R.id.floating_streak_badge)?.apply {
                text = "${state.curStreak}/${state.maxStreak}"
                setTextColor(if (state.curStreak >= 5) Color.parseColor("#FF4B6B") else Color.WHITE)
            }
            view.findViewById<TextView>(R.id.floating_bust_badge)?.apply {
                text = state.bustLabel
                setTextColor(
                    if (state.bustAlert) Color.parseColor("#FF4B6B") else Color.parseColor("#00E701")
                )
            }
            view.findViewById<TextView>(R.id.floating_flat_bust_badge)?.apply {
                text = state.flatBustLabel
                setTextColor(
                    if (state.flatBustAlert) Color.parseColor("#FF4B6B") else Color.parseColor("#00E701")
                )
            }

            val displayRolls = state.recentRolls.takeLast(5)
            if (displayRolls != lastRollsKey) {
                lastRollsKey = displayRolls
                val rollIds = listOf(
                    R.id.floating_roll_0,
                    R.id.floating_roll_1,
                    R.id.floating_roll_2,
                    R.id.floating_roll_3,
                    R.id.floating_roll_4
                )
                rollIds.forEachIndexed { idx, id ->
                    val tv = view.findViewById<TextView>(id) ?: return@forEachIndexed
                    val badge = displayRolls.getOrNull(idx)
                    val bg = rollBadgeDrawables[idx] ?: GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 6f * density()
                        rollBadgeDrawables[idx] = this
                        tv.background = this
                    }
                    bg.setColor(
                        when {
                            badge == null -> Color.parseColor("#0F212E")
                            badge.isWin -> winBgColor
                            else -> lossBgColor
                        }
                    )
                    if (badge == null) {
                        tv.text = "—"
                        tv.setTextColor(Color.parseColor("#B1BAD3"))
                    } else {
                        tv.text = badge.text
                        tv.setTextColor(if (badge.isWin) Color.parseColor("#051B0B") else Color.WHITE)
                    }
                }
            }

            val graphView = view.findViewById<ImageView>(R.id.floating_graph)
            val targetW = ((expandedParams?.width ?: defaultWidthPx()) * 2).coerceIn(320, 900)
            val targetH = ((graphView?.layoutParams?.height ?: (64f * density()).toInt()) * 2).coerceIn(100, 320)
            val graphKey = "${state.profitHistory.size}|${state.profitHistory.lastOrNull()}|$targetW|$targetH"
            if (graphKey != lastGraphKey) {
                val nowMs = System.currentTimeMillis()
                val shouldRenderNow = !state.isAutoRunning ||
                    state.profitHistory.size <= 1 ||
                    (nowMs - lastGraphRenderMs) >= 250L
                if (shouldRenderNow) {
                    pendingGraphJob?.cancel()
                    pendingGraphJob = null
                    lastGraphKey = graphKey
                    lastGraphRenderMs = nowMs
                    val bmp = ProfitGraphBitmapRenderer.render(
                        values = state.profitHistory,
                        widthPx = targetW,
                        heightPx = targetH,
                        showHeader = false,
                        palette = ProfitGraphPalette.stakeFloatingCard()
                    )
                    graphView?.setImageBitmap(bmp)
                } else if (pendingGraphJob == null) {
                    val waitMs = (250L - (nowMs - lastGraphRenderMs)).coerceIn(40L, 250L)
                    pendingGraphJob = scope.launch {
                        delay(waitMs)
                        pendingGraphJob = null
                        val latest = _windowState.value
                        val viewNow = expandedView ?: return@launch
                        val gv = viewNow.findViewById<ImageView>(R.id.floating_graph) ?: return@launch
                        val w = ((expandedParams?.width ?: defaultWidthPx()) * 2).coerceIn(320, 900)
                        val h = ((gv.layoutParams?.height ?: (64f * density()).toInt()) * 2).coerceIn(100, 320)
                        lastGraphKey = "${latest.profitHistory.size}|${latest.profitHistory.lastOrNull()}|$w|$h"
                        lastGraphRenderMs = System.currentTimeMillis()
                        val bmp = ProfitGraphBitmapRenderer.render(
                            values = latest.profitHistory,
                            widthPx = w,
                            heightPx = h,
                            showHeader = false,
                            palette = ProfitGraphPalette.stakeFloatingCard()
                        )
                        gv.setImageBitmap(bmp)
                    }
                }
            }

            // Optional Reset Stats button in top bar
            view.findViewById<View>(R.id.floating_btn_reset_stats)?.visibility =
                if (state.showResetStatsButton) View.VISIBLE else View.GONE

            // Equal-size Manual Bet button (always "Bet" — NO 3 dots, smooth pulse animation while rolling)
            view.findViewById<TextView>(R.id.floating_btn_manual_bet)?.apply {
                text = "Bet"
                isEnabled = !state.isAutoRunning
                updateManualBetAnimation(this, isRolling = state.isRolling && !state.isAutoRunning, isAutoRunning = state.isAutoRunning)
            }
            view.findViewById<TextView>(R.id.floating_btn_primary)?.apply {
                if (state.isAutoRunning) {
                    text = "Stop Auto"
                    setBackgroundResource(R.drawable.bg_notif_stop_btn)
                } else {
                    text = "Start Auto"
                    setBackgroundResource(R.drawable.bg_floating_primary_btn)
                }
            }

            // Don't overwrite text while user is actively typing inside the inline EditText
            if (!isEditingBet) {
                view.findViewById<TextView>(R.id.floating_bet_amount_text)?.text = "Bet ${state.betAmountText}"
            }
            view.findViewById<TextView>(R.id.floating_btn_double)?.apply {
                text = if (state.betStepEnabled) state.betStepLabel else "Off"
                alpha = if (state.betStepEnabled) 1f else 0.4f
                isEnabled = state.betStepEnabled
            }
        }
    }

    private fun ensureLogoVisibleAndInBounds(bubble: View, forceRelayout: Boolean = false) {
        val d = density()
        val edgeInset = (4f * d).toInt()
        bubble.visibility = View.VISIBLE
        bubble.alpha = 1f
        bubble.findViewById<ImageView>(R.id.mini_logo_image)?.apply {
            visibility = View.VISIBLE
            alpha = 1f
            val hasSize = width > 0 && height > 0
            if (clipToOutline != hasSize) {
                clipToOutline = hasSize
            }
            if (hasSize) invalidateOutline()
            invalidate()
        }
        logoParams?.let { lp ->
            bubble.measure(
                View.MeasureSpec.makeMeasureSpec(screenWidth(), View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(screenHeight(), View.MeasureSpec.AT_MOST)
            )
            val measuredW = bubble.measuredWidth.coerceAtLeast((48f * d).toInt())
            lastLogoMeasuredW = measuredW
            val measuredH = bubble.measuredHeight.coerceAtLeast((48f * d).toInt())
            val dockRight = prefs.getBoolean(KEY_DOCK_RIGHT, true)
            val targetX = if (dockRight) {
                (screenWidth() - measuredW - edgeInset).coerceAtLeast(0)
            } else {
                lp.x.coerceIn(0, (screenWidth() - measuredW).coerceAtLeast(0))
            }
            val safeY = lp.y.coerceIn(
                (32f * d).toInt(),
                (screenHeight() - measuredH - (32f * d).toInt()).coerceAtLeast(32)
            )
            val changed = (lp.x != targetX || lp.y != safeY || lp.alpha != 1f)
            lp.x = targetX
            lp.y = safeY
            lp.alpha = 1f
            if (changed || forceRelayout) {
                runCatching { windowManager?.updateViewLayout(bubble, lp) }
                bubble.invalidate()
            }
        }
    }

    private fun syncScreenshotFlag(
        view: View,
        params: WindowManager.LayoutParams?,
        hide: Boolean
    ) {
        params ?: return
        val hasFlag = (params.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        if (hasFlag == hide) return
        params.flags = if (hide) {
            params.flags or WindowManager.LayoutParams.FLAG_SECURE
        } else {
            params.flags and WindowManager.LayoutParams.FLAG_SECURE.inv()
        }
        params.alpha = 1f
        runCatching { windowManager?.updateViewLayout(view, params) }
        view.requestLayout()
        view.invalidate()
    }

    private fun updateManualBetAnimation(btn: View, isRolling: Boolean, isAutoRunning: Boolean) {
        if (isAutoRunning) {
            betPulseAnimator?.cancel()
            betPulseAnimator = null
            btn.animate().cancel()
            btn.alpha = 0.45f
            btn.scaleX = 1f
            btn.scaleY = 1f
            return
        }
        if (isRolling) {
            if (betPulseAnimator?.isRunning != true) {
                betPulseAnimator = ValueAnimator.ofFloat(1f, 0.78f).apply {
                    duration = 280L
                    repeatMode = ValueAnimator.REVERSE
                    repeatCount = ValueAnimator.INFINITE
                    interpolator = DecelerateInterpolator()
                    addUpdateListener { anim ->
                        val v = anim.animatedValue as Float
                        btn.alpha = v
                        val s = 0.96f + (v - 0.78f) * (0.04f / 0.22f)
                        btn.scaleX = s
                        btn.scaleY = s
                    }
                    start()
                }
            }
        } else {
            betPulseAnimator?.cancel()
            betPulseAnimator = null
            btn.animate().cancel()
            btn.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(110L).start()
        }
    }

    private fun clearExpandedCaches() {
        betPulseAnimator?.cancel()
        betPulseAnimator = null
        pendingGraphJob?.cancel()
        pendingGraphJob = null
        lastGraphKey = ""
        lastGraphRenderMs = 0L
        lastRollsKey = null
        lastExpandedCoinKey = ""
        for (i in rollBadgeDrawables.indices) rollBadgeDrawables[i] = null
    }

    private fun removeAllViews() {
        val prevSwitching = isSwitchingLogoBubble
        isSwitchingLogoBubble = true
        try {
            clearExpandedCaches()
            lastLogoKey = ""
            lastLogoCoinKey = ""
            lastLogoMeasuredW = -1
            lastLogoAnyVisible = null
            logoDetachedUnexpectedly = false
            isLogoRecreatePosted = false
            val wm = windowManager
            expandedView?.let { v -> runCatching { wm?.removeView(v) } }
            logoBubbleView?.let { v -> runCatching { wm?.removeView(v) } }
            expandedView = null
            logoBubbleView = null
            expandedParams = null
            logoParams = null
        } finally {
            isSwitchingLogoBubble = prevSwitching
        }
    }

    companion object {
        const val ACTION_SHOW = "com.example.stake.ACTION_SHOW_FLOATING"
        const val ACTION_STOP = "com.example.stake.ACTION_STOP_FLOATING"

        private const val PREFS_NAME = "stake_floating_prefs"
        private const val KEY_WIDTH_PX = "floating_width_px"
        private const val KEY_GRAPH_EXTRA_PX = "floating_graph_extra_px"
        private const val KEY_POS_X = "floating_pos_x"
        private const val KEY_POS_Y = "floating_pos_y"
        private const val KEY_DOCK_RIGHT = "floating_dock_right"
        private const val KEY_WAS_ACTIVE = "floating_was_active"
        private const val KEY_WAS_DOCKED = "floating_was_docked"

        private val _isShowing = MutableStateFlow(false)
        val isShowing: StateFlow<Boolean> = _isShowing.asStateFlow()

        private val _windowState = MutableStateFlow(FloatingWindowState())
        val windowState: StateFlow<FloatingWindowState> = _windowState.asStateFlow()

        private val _actions = MutableSharedFlow<FloatingWindowAction>(extraBufferCapacity = 16)
        val actions: SharedFlow<FloatingWindowAction> = _actions.asSharedFlow()

        internal fun shouldRecreateLogoBubble(
            isDocked: Boolean,
            isSwitching: Boolean,
            detachedUnexpectedly: Boolean
        ): Boolean = isDocked && !isSwitching && detachedUnexpectedly

        internal fun clampWindowWidth(rawWidthPx: Int, minWidthPx: Int, maxWidthPx: Int): Int {
            val safeMax = maxWidthPx.coerceAtLeast(minWidthPx)
            return rawWidthPx.coerceIn(minWidthPx, safeMax)
        }

        internal fun detectDockEdge(
            windowX: Int,
            windowWidth: Int,
            screenWidth: Int,
            fingerRawX: Float,
            velocityX: Float,
            density: Float
        ): DockSide {
            val edgeOverlapPx = (24f * density)
            val fingerEdgePx = (24f * density)
            val gentleFlickPx = (850f * density)
            val strongFlickPx = (1450f * density)

            val leftHit = windowX <= -edgeOverlapPx ||
                fingerRawX <= fingerEdgePx ||
                (velocityX < -gentleFlickPx && windowX < screenWidth * 0.28f) ||
                velocityX < -strongFlickPx
            val rightHit = (windowX + windowWidth) >= (screenWidth + edgeOverlapPx) ||
                fingerRawX >= (screenWidth - fingerEdgePx) ||
                (velocityX > gentleFlickPx && (windowX + windowWidth) > screenWidth * 0.72f) ||
                velocityX > strongFlickPx

            return when {
                leftHit && !rightHit -> DockSide.LEFT
                rightHit && !leftHit -> DockSide.RIGHT
                leftHit && rightHit -> {
                    val center = windowX + windowWidth / 2f
                    if (center < screenWidth / 2f) DockSide.LEFT else DockSide.RIGHT
                }
                else -> DockSide.NONE
            }
        }

        fun canDrawOverlay(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else {
                true
            }
        }

        fun updateState(state: FloatingWindowState) {
            _windowState.value = state
        }

        fun show(context: Context, state: FloatingWindowState) {
            _windowState.value = state
            if (!canDrawOverlay(context)) return
            val intent = Intent(context, FloatingWindowService::class.java).setAction(ACTION_SHOW)
            runCatching { context.startService(intent) }
        }

        fun dismiss(context: Context) {
            if (!_isShowing.value) return
            val intent = Intent(context, FloatingWindowService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }
    }
}
