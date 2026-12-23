package com.example.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

data class FloatingRollBadge(
    val text: String,
    val isWin: Boolean
)

data class FloatingWindowState(
    val balanceText: String = "0.00 INR",
    val betAmountText: String = "0.00",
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
    val recentRolls: List<FloatingRollBadge> = emptyList(),
    val profitHistory: List<Double> = listOf(0.0),
    val isAutoRunning: Boolean = false,
    val isAutoMode: Boolean = true
)

sealed interface FloatingWindowAction {
    data object PrimaryBetClick : FloatingWindowAction
    data object HalveBet : FloatingWindowAction
    data object DoubleBet : FloatingWindowAction
}

/**
 * Interactive floating small window overlay (SYSTEM_ALERT_WINDOW) that stays on top of other
 * apps, supports dragging, minimizing to a compact pill, live profit graph updates, Start/Stop
 * AutoBet, and direct ½ / 2× bet controls.
 */
class FloatingWindowService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var expandedView: View? = null
    private var miniPillView: View? = null
    private var expandedParams: WindowManager.LayoutParams? = null
    private var miniParams: WindowManager.LayoutParams? = null
    private var isMinimized: Boolean = false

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
            stopSelf()
            return START_NOT_STICKY
        }
        if (!canDrawOverlay(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (expandedView == null && miniPillView == null) {
            showExpanded()
        } else if (isMinimized) {
            switchToExpanded()
        }
        bindState(_windowState.value)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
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

    @SuppressLint("InflateParams")
    private fun showExpanded() {
        removeAllViews()
        isMinimized = false
        val wm = windowManager ?: return
        val density = resources.displayMetrics.density
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_small_window, null)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (110 * density).toInt()
        }

        view.findViewById<View>(R.id.floating_btn_expand)?.setOnClickListener {
            val open = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            runCatching { startActivity(open) }
            stopSelf()
        }
        view.findViewById<View>(R.id.floating_btn_minimize)?.setOnClickListener {
            switchToMiniPill()
        }
        view.findViewById<View>(R.id.floating_btn_close)?.setOnClickListener {
            stopSelf()
        }
        view.findViewById<View>(R.id.floating_btn_primary)?.setOnClickListener {
            _actions.tryEmit(FloatingWindowAction.PrimaryBetClick)
        }
        view.findViewById<View>(R.id.floating_btn_halve)?.setOnClickListener {
            _actions.tryEmit(FloatingWindowAction.HalveBet)
        }
        view.findViewById<View>(R.id.floating_btn_double)?.setOnClickListener {
            _actions.tryEmit(FloatingWindowAction.DoubleBet)
        }

        attachDragListener(
            dragHandle = view.findViewById(R.id.floating_drag_bar),
            targetView = view,
            params = params,
            onTap = null
        )

        expandedView = view
        expandedParams = params
        runCatching { wm.addView(view, params) }
        bindState(_windowState.value)
    }

    @SuppressLint("InflateParams")
    private fun switchToMiniPill() {
        val wm = windowManager ?: return
        val prevX = expandedParams?.x ?: 24
        val prevY = expandedParams?.y ?: 180
        removeAllViews()
        isMinimized = true

        val view = LayoutInflater.from(this).inflate(R.layout.overlay_mini_pill, null)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prevX
            y = prevY
        }

        attachDragListener(
            dragHandle = view,
            targetView = view,
            params = params,
            onTap = { switchToExpanded() }
        )

        miniPillView = view
        miniParams = params
        runCatching { wm.addView(view, params) }
        bindState(_windowState.value)
    }

    private fun switchToExpanded() {
        val prevX = miniParams?.x
        val prevY = miniParams?.y
        showExpanded()
        if (prevX != null && prevY != null) {
            expandedParams?.let { p ->
                val dm = resources.displayMetrics
                val maxX = (dm.widthPixels - (276 * dm.density).toInt()).coerceAtLeast(0)
                val maxY = (dm.heightPixels - (280 * dm.density).toInt()).coerceAtLeast(0)
                p.x = prevX.coerceIn(0, maxX)
                p.y = prevY.coerceIn(0, maxY)
                expandedView?.let { v ->
                    runCatching { windowManager?.updateViewLayout(v, p) }
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragListener(
        dragHandle: View?,
        targetView: View,
        params: WindowManager.LayoutParams,
        onTap: (() -> Unit)?
    ) {
        dragHandle ?: return
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        dragHandle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 6 || abs(dy) > 6) moved = true
                    params.x = (initialX + dx).coerceAtLeast(0)
                    params.y = (initialY + dy).coerceAtLeast(0)
                    runCatching { windowManager?.updateViewLayout(targetView, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) onTap?.invoke()
                    true
                }
                else -> false
            }
        }
    }

    private fun bindState(state: FloatingWindowState) {
        val profitColor = if (state.isPositive) Color.parseColor("#00E701") else Color.parseColor("#FF4B6B")
        val mutedColor = Color.parseColor("#B1BAD3")
        val winBgColor = Color.parseColor("#00E701")
        val lossBgColor = Color.parseColor("#2F4553")

        miniPillView?.let { pill ->
            pill.findViewById<TextView>(R.id.mini_pill_dot)?.setTextColor(
                if (state.isAutoRunning) profitColor else mutedColor
            )
            pill.findViewById<TextView>(R.id.mini_pill_profit)?.apply {
                text = state.profitText
                setTextColor(profitColor)
            }
        }

        expandedView?.let { view ->
            view.findViewById<TextView>(R.id.floating_streak_badge)?.apply {
                text = "${state.curStreak} / ${state.maxStreak}"
                setTextColor(if (state.curStreak >= 5) Color.parseColor("#FF4B6B") else Color.WHITE)
            }
            view.findViewById<TextView>(R.id.floating_balance_text)?.text = state.balanceText
            view.findViewById<TextView>(R.id.floating_bust_badge)?.apply {
                text = state.bustLabel
                setTextColor(
                    if (state.bustAlert) Color.parseColor("#FF4B6B") else Color.parseColor("#00E701")
                )
            }

            val rollIds = listOf(
                R.id.floating_roll_0,
                R.id.floating_roll_1,
                R.id.floating_roll_2,
                R.id.floating_roll_3,
                R.id.floating_roll_4
            )
            val displayRolls = state.recentRolls.takeLast(5)
            rollIds.forEachIndexed { idx, id ->
                val tv = view.findViewById<TextView>(id) ?: return@forEachIndexed
                val badge = displayRolls.getOrNull(idx)
                val bg = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 6f * resources.displayMetrics.density
                    setColor(
                        when {
                            badge == null -> Color.parseColor("#0F212E")
                            badge.isWin -> winBgColor
                            else -> lossBgColor
                        }
                    )
                }
                tv.background = bg
                if (badge == null) {
                    tv.text = "—"
                    tv.setTextColor(mutedColor)
                } else {
                    tv.text = badge.text
                    tv.setTextColor(if (badge.isWin) Color.parseColor("#051B0B") else Color.WHITE)
                }
            }

            val bmp = ProfitGraphBitmapRenderer.render(
                values = state.profitHistory,
                widthPx = 520,
                heightPx = 132,
                showHeader = false,
                palette = ProfitGraphPalette.stakeFloatingCard()
            )
            view.findViewById<ImageView>(R.id.floating_graph)?.setImageBitmap(bmp)

            view.findViewById<TextView>(R.id.floating_profit_text)?.apply {
                text = "Profit ${state.profitText}"
                setTextColor(profitColor)
            }
            view.findViewById<TextView>(R.id.floating_wagered_text)?.text = "Wag ${state.wageredText}"
            view.findViewById<TextView>(R.id.floating_wins_text)?.text = "Wins ${state.wins}"
            view.findViewById<TextView>(R.id.floating_losses_text)?.text = "Losses ${state.losses}"

            view.findViewById<TextView>(R.id.floating_btn_primary)?.apply {
                when {
                    !state.isAutoMode -> {
                        text = "Bet"
                        setBackgroundResource(R.drawable.bg_floating_primary_btn)
                    }
                    state.isAutoRunning -> {
                        text = "■  Stop Autobet"
                        setBackgroundResource(R.drawable.bg_notif_stop_btn)
                    }
                    else -> {
                        text = "▶  Start Autobet"
                        setBackgroundResource(R.drawable.bg_floating_primary_btn)
                    }
                }
            }

            view.findViewById<TextView>(R.id.floating_bet_amount_text)?.text = "Bet ${state.betAmountText}"
            view.findViewById<TextView>(R.id.floating_btn_double)?.apply {
                text = if (state.betStepEnabled) state.betStepLabel else "Off"
                alpha = if (state.betStepEnabled) 1f else 0.4f
                isEnabled = state.betStepEnabled
            }
        }
    }

    private fun removeAllViews() {
        val wm = windowManager
        expandedView?.let { v -> runCatching { wm?.removeView(v) } }
        miniPillView?.let { v -> runCatching { wm?.removeView(v) } }
        expandedView = null
        miniPillView = null
    }

    companion object {
        const val ACTION_SHOW = "com.example.stake.ACTION_SHOW_FLOATING"
        const val ACTION_STOP = "com.example.stake.ACTION_STOP_FLOATING"

        private val _isShowing = MutableStateFlow(false)
        val isShowing: StateFlow<Boolean> = _isShowing.asStateFlow()

        private val _windowState = MutableStateFlow(FloatingWindowState())
        val windowState: StateFlow<FloatingWindowState> = _windowState.asStateFlow()

        private val _actions = MutableSharedFlow<FloatingWindowAction>(extraBufferCapacity = 4)
        val actions: SharedFlow<FloatingWindowAction> = _actions.asSharedFlow()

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
