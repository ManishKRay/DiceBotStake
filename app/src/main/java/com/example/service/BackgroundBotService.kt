package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class BackgroundStatsPayload(
    val title: String = "DiceBotStake • Live AutoBet",
    val profitText: String = "+0.00",
    val isPositive: Boolean = true,
    val wageredText: String = "0.00",
    val balanceText: String = "0.00",
    val coinCode: String = "INR",
    val wins: Int = 0,
    val losses: Int = 0,
    val curStreak: Int = 0,
    val maxStreak: Int = 0,
    val profitHistory: List<Double> = listOf(0.0),
    val showStatusIcon: Boolean = true
)

/**
 * Foreground service with a partial CPU wake lock so DiceBotStake stays active in the background
 * (including screen-off) and displays a music-player-style live stats card with small dot indicator,
 * live profit graph, and direct STOP button in both the notification shade and lock screen.
 */
class BackgroundBotService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels(this)
        acquireWakeLock()
        _isRunning.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannels(this)
        when (intent?.action) {
            ACTION_STOP -> {
                val fromUser = intent.getBooleanExtra(EXTRA_FROM_USER_BUTTON, false)
                if (fromUser) {
                    _stopRequests.tryEmit(Unit)
                }
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                val payload = payloadFromIntent(intent)
                val notification = buildStatsNotification(this, payload)
                val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                mgr.notify(NOTIFICATION_ID, notification)
                return START_STICKY
            }
            else -> {
                val payload = payloadFromIntent(intent)
                val notification = buildStatsNotification(this, payload)
                val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                } else {
                    0
                }
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        _isRunning.value = false
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "dicebotstake:background_bot_wakelock"
            ).apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            wakeLock?.let {
                if (it.isHeld) it.release()
            }
        }
        wakeLock = null
    }

    companion object {
        const val CHANNEL_ID = "dicebotstake_bg_live_v2"
        const val CHANNEL_QUIET_ID = "dicebotstake_bg_quiet_v2"
        const val STREAK_CHANNEL_ID = "dicebotstake_streak_v3"
        const val STREAK_CHANNEL_QUIET_ID = "dicebotstake_streak_quiet_v2"
        const val NOTIFICATION_ID = 4102
        const val STREAK_NOTIFICATION_ID = 4205

        const val ACTION_START = "com.example.dicebotstake.ACTION_START_BG"
        const val ACTION_UPDATE = "com.example.dicebotstake.ACTION_UPDATE_BG"
        const val ACTION_STOP = "com.example.dicebotstake.ACTION_STOP_BG"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_PROFIT_TEXT = "extra_profit_text"
        const val EXTRA_IS_POSITIVE = "extra_is_positive"
        const val EXTRA_WAGERED_TEXT = "extra_wagered_text"
        const val EXTRA_BALANCE_TEXT = "extra_balance_text"
        const val EXTRA_COIN_CODE = "extra_coin_code"
        const val EXTRA_WINS = "extra_wins"
        const val EXTRA_LOSSES = "extra_losses"
        const val EXTRA_CUR_STREAK = "extra_cur_streak"
        const val EXTRA_MAX_STREAK = "extra_max_streak"
        const val EXTRA_PROFIT_HISTORY = "extra_profit_history"
        const val EXTRA_SHOW_STATUS_ICON = "extra_show_status_icon"
        const val EXTRA_FROM_USER_BUTTON = "extra_from_user_button"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _stopRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val stopRequests: SharedFlow<Unit> = _stopRequests.asSharedFlow()

        private fun createNotificationChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val liveChannel = NotificationChannel(
                    CHANNEL_ID,
                    "DiceBotStake Live AutoBet",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Music-player-style live AutoBet stats, profit graph, and Stop button"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setShowBadge(false)
                }
                val quietChannel = NotificationChannel(
                    CHANNEL_QUIET_ID,
                    "DiceBotStake Panel (No Status Icon)",
                    NotificationManager.IMPORTANCE_MIN
                ).apply {
                    description = "Keeps AutoBet stats in the notification panel without a status bar dot"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setShowBadge(false)
                }
                val defaultSoundUri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
                val streakAudioAttrs = android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val streakChannel = NotificationChannel(
                    STREAK_CHANNEL_ID,
                    "Grey Streak Alert",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Sound alert when consecutive grey losses reach your target"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    enableVibration(true)
                    setSound(defaultSoundUri, streakAudioAttrs)
                }
                val streakQuietChannel = NotificationChannel(
                    STREAK_CHANNEL_QUIET_ID,
                    "Grey Streak Alert (Quiet)",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Quiet grey loss streak alert without status bar dot"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setShowBadge(false)
                }
                mgr.createNotificationChannel(liveChannel)
                mgr.createNotificationChannel(quietChannel)
                mgr.createNotificationChannel(streakChannel)
                mgr.createNotificationChannel(streakQuietChannel)
            }
        }

        internal fun payloadFromIntent(intent: Intent?): BackgroundStatsPayload {
            if (intent == null) return BackgroundStatsPayload()
            val historyArray = intent.getDoubleArrayExtra(EXTRA_PROFIT_HISTORY)
            return BackgroundStatsPayload(
                title = intent.getStringExtra(EXTRA_TITLE) ?: "DiceBotStake • Live AutoBet",
                profitText = intent.getStringExtra(EXTRA_PROFIT_TEXT) ?: "+0.00",
                isPositive = intent.getBooleanExtra(EXTRA_IS_POSITIVE, true),
                wageredText = intent.getStringExtra(EXTRA_WAGERED_TEXT) ?: "0.00",
                balanceText = intent.getStringExtra(EXTRA_BALANCE_TEXT) ?: "0.00",
                coinCode = intent.getStringExtra(EXTRA_COIN_CODE) ?: "INR",
                wins = intent.getIntExtra(EXTRA_WINS, 0),
                losses = intent.getIntExtra(EXTRA_LOSSES, 0),
                curStreak = intent.getIntExtra(EXTRA_CUR_STREAK, 0),
                maxStreak = intent.getIntExtra(EXTRA_MAX_STREAK, 0),
                profitHistory = historyArray?.toList()?.takeIf { it.isNotEmpty() } ?: listOf(0.0),
                showStatusIcon = intent.getBooleanExtra(EXTRA_SHOW_STATUS_ICON, true)
            )
        }

        internal fun buildStatsNotification(
            context: Context,
            payload: BackgroundStatsPayload
        ): Notification {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPending = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val stopIntent = Intent(context, BackgroundBotService::class.java).apply {
                action = ACTION_STOP
                putExtra(EXTRA_FROM_USER_BUTTON, true)
            }
            val stopPending = PendingIntent.getService(
                context,
                1,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val graphBitmap: Bitmap = ProfitGraphBitmapRenderer.render(
                values = payload.profitHistory,
                profitText = "${payload.profitText} ${payload.coinCode}",
                isPositive = payload.isPositive,
                wins = payload.wins,
                losses = payload.losses,
                curStreak = payload.curStreak,
                maxStreak = payload.maxStreak
            )

            val channelId = if (payload.showStatusIcon) CHANNEL_ID else CHANNEL_QUIET_ID
            val smallIconRes = if (payload.showStatusIcon) R.drawable.ic_stat_dot else R.drawable.ic_stat_transparent
            val priority = if (payload.showStatusIcon) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MIN
            val accentColor = if (payload.isPositive) 0xFF00E701.toInt() else 0xFFFF4B6B.toInt()
            val profitLabel = "${payload.profitText} ${payload.coinCode}"
            val compactStats = "${payload.wins}W/${payload.losses}L • Grey ${payload.curStreak} (Max ${payload.maxStreak}) • Bal ${payload.balanceText}"
            val expandedStats = "${payload.wins}W / ${payload.losses}L • Grey ${payload.curStreak} (Max ${payload.maxStreak}) • Bal ${payload.balanceText} • Wag ${payload.wageredText}"

            val compactViews = RemoteViews(context.packageName, R.layout.notif_autobet_compact).apply {
                setTextColor(R.id.notif_live_dot, accentColor)
                setTextViewText(R.id.notif_compact_title, "DiceBotStake")
                setTextViewText(R.id.notif_compact_profit, profitLabel)
                setTextColor(R.id.notif_compact_profit, accentColor)
                setTextViewText(R.id.notif_compact_stats, compactStats)
                setOnClickPendingIntent(R.id.notif_compact_stop, stopPending)
            }

            val expandedViews = RemoteViews(context.packageName, R.layout.notif_autobet_expanded).apply {
                setTextColor(R.id.notif_exp_dot, accentColor)
                setTextViewText(R.id.notif_exp_title, payload.title)
                setTextViewText(R.id.notif_exp_profit, profitLabel)
                setTextColor(R.id.notif_exp_profit, accentColor)
                setTextViewText(R.id.notif_exp_stats, expandedStats)
                setImageViewBitmap(R.id.notif_exp_graph, graphBitmap)
                setOnClickPendingIntent(R.id.notif_exp_stop, stopPending)
            }

            return NotificationCompat.Builder(context, channelId)
                .setSmallIcon(smallIconRes)
                .setColor(0xFF1475E1.toInt())
                .setContentTitle("DiceBotStake • $profitLabel")
                .setContentText(compactStats)
                .setSubText("Live AutoBet")
                .setCustomContentView(compactViews)
                .setCustomBigContentView(expandedViews)
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setUsesChronometer(true)
                .setPriority(priority)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .setContentIntent(openPending)
                .addAction(0, "Stop Autobet", stopPending)
                .build()
        }

        fun showGreyStreakNotification(
            context: Context,
            streak: Int,
            target: Int,
            showStatusIcon: Boolean = true
        ) {
            runCatching {
                createNotificationChannels(context)
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val channelId = if (showStatusIcon) STREAK_CHANNEL_ID else STREAK_CHANNEL_QUIET_ID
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
                    .setSmallIcon(if (showStatusIcon) R.drawable.ic_stat_dot else R.drawable.ic_stat_transparent)
                    .setColor(0xFFFF4B6B.toInt())
                    .setContentTitle("Grey Streak Alert • $streak in a row")
                    .setContentText("Hit your $target grey loss streak target!")
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setPriority(if (showStatusIcon) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setAutoCancel(true)
                    .setContentIntent(pending)
                    .build()
                mgr.notify(STREAK_NOTIFICATION_ID, notification)
            }
        }

        private fun Intent.putPayload(payload: BackgroundStatsPayload): Intent {
            putExtra(EXTRA_TITLE, payload.title)
            putExtra(EXTRA_PROFIT_TEXT, payload.profitText)
            putExtra(EXTRA_IS_POSITIVE, payload.isPositive)
            putExtra(EXTRA_WAGERED_TEXT, payload.wageredText)
            putExtra(EXTRA_BALANCE_TEXT, payload.balanceText)
            putExtra(EXTRA_COIN_CODE, payload.coinCode)
            putExtra(EXTRA_WINS, payload.wins)
            putExtra(EXTRA_LOSSES, payload.losses)
            putExtra(EXTRA_CUR_STREAK, payload.curStreak)
            putExtra(EXTRA_MAX_STREAK, payload.maxStreak)
            putExtra(EXTRA_PROFIT_HISTORY, payload.profitHistory.toDoubleArray())
            putExtra(EXTRA_SHOW_STATUS_ICON, payload.showStatusIcon)
            return this
        }

        fun start(context: Context, payload: BackgroundStatsPayload = BackgroundStatsPayload()) {
            val intent = Intent(context, BackgroundBotService::class.java)
                .setAction(ACTION_START)
                .putPayload(payload)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun update(context: Context, payload: BackgroundStatsPayload) {
            if (!_isRunning.value) {
                // Direct notify fallback if running in background without bound UI
                runCatching {
                    createNotificationChannels(context)
                    val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    mgr.notify(NOTIFICATION_ID, buildStatsNotification(context, payload))
                }
                return
            }
            val intent = Intent(context, BackgroundBotService::class.java)
                .setAction(ACTION_UPDATE)
                .putPayload(payload)
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BackgroundBotService::class.java).apply {
                action = ACTION_STOP
                putExtra(EXTRA_FROM_USER_BUTTON, false)
            }
            runCatching { context.startService(intent) }
        }
    }
}
