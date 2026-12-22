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
import android.graphics.BitmapFactory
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
    val title: String = "Stake • Live AutoBet",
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
 * Foreground service keeping Stake AutoBet active in the background (including screen-off)
 * with a music-player-style live stats card featuring the circular S logo, profit graph,
 * and direct STOP control in both the notification shade and lock screen.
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
                "stake:background_bot_wakelock"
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
        const val CHANNEL_ID = "stake_bg_live_v2"
        const val CHANNEL_QUIET_ID = "stake_bg_quiet_v2"
        private const val LEGACY_CHANNEL_ID = "stake_bg_live_v1"
        private const val LEGACY_CHANNEL_QUIET_ID = "stake_bg_quiet_v1"
        const val NOTIFICATION_ID = 4102

        const val ACTION_START = "com.example.stake.ACTION_START_BG"
        const val ACTION_UPDATE = "com.example.stake.ACTION_UPDATE_BG"
        const val ACTION_STOP = "com.example.stake.ACTION_STOP_BG"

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
                // Delete legacy low/min channels so upgraded devices get lock-screen-visible channels
                runCatching { mgr.deleteNotificationChannel(LEGACY_CHANNEL_ID) }
                runCatching { mgr.deleteNotificationChannel(LEGACY_CHANNEL_QUIET_ID) }

                val liveChannel = NotificationChannel(
                    CHANNEL_ID,
                    "Stake Live AutoBet",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Live AutoBet stats, profit graph, and Stop button on lock screen & panel"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(false)
                    setShowBadge(false)
                }
                val quietChannel = NotificationChannel(
                    CHANNEL_QUIET_ID,
                    "Stake Panel (No Status Icon)",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps AutoBet stats visible on lock screen & panel without status bar icon"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(false)
                    setShowBadge(false)
                }
                mgr.createNotificationChannel(liveChannel)
                mgr.createNotificationChannel(quietChannel)
            }
        }

        internal fun payloadFromIntent(intent: Intent?): BackgroundStatsPayload {
            if (intent == null) return BackgroundStatsPayload()
            val historyArray = intent.getDoubleArrayExtra(EXTRA_PROFIT_HISTORY)
            return BackgroundStatsPayload(
                title = intent.getStringExtra(EXTRA_TITLE) ?: "Stake • Live AutoBet",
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

        private fun buildCoreNotification(
            context: Context,
            payload: BackgroundStatsPayload,
            channelId: String,
            smallIconRes: Int,
            priority: Int,
            largeLogo: Bitmap?,
            graphBitmap: Bitmap,
            openPending: PendingIntent,
            stopPending: PendingIntent
        ): Notification {
            val accentColor = if (payload.isPositive) 0xFF00E701.toInt() else 0xFFFF4B6B.toInt()
            val profitLabel = "${payload.profitText} ${payload.coinCode}"
            val compactStats = "${payload.wins}W/${payload.losses}L • Grey ${payload.curStreak} (Max ${payload.maxStreak}) • Bal ${payload.balanceText}"
            val expandedStats = "${payload.wins}W / ${payload.losses}L • Grey ${payload.curStreak} (Max ${payload.maxStreak}) • Bal ${payload.balanceText} • Wag ${payload.wageredText}"

            val compactViews = RemoteViews(context.packageName, R.layout.notif_autobet_compact).apply {
                setImageViewResource(R.id.notif_compact_logo, R.drawable.dicebot_logo)
                setTextColor(R.id.notif_live_dot, accentColor)
                setTextViewText(R.id.notif_compact_title, "Stake")
                setTextViewText(R.id.notif_compact_profit, profitLabel)
                setTextColor(R.id.notif_compact_profit, accentColor)
                setTextViewText(R.id.notif_compact_stats, compactStats)
                setOnClickPendingIntent(R.id.notif_compact_stop, stopPending)
            }

            val expandedViews = RemoteViews(context.packageName, R.layout.notif_autobet_expanded).apply {
                setImageViewResource(R.id.notif_exp_logo, R.drawable.dicebot_logo)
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
                .setLargeIcon(largeLogo)
                .setColor(0xFF13181C.toInt())
                .setContentTitle("Stake • $profitLabel")
                .setContentText(compactStats)
                .setSubText("Live AutoBet")
                .setCustomContentView(compactViews)
                .setCustomBigContentView(expandedViews)
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSound(null)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setPriority(priority)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setContentIntent(openPending)
                .addAction(0, "Stop Autobet", stopPending)
                .build()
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
            val largeLogo: Bitmap? = runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.dicebot_logo)
            }.getOrNull()

            val channelId = if (payload.showStatusIcon) CHANNEL_ID else CHANNEL_QUIET_ID
            val smallIconRes = if (payload.showStatusIcon) R.drawable.ic_stat_s_logo else R.drawable.ic_stat_transparent
            val priority = if (payload.showStatusIcon) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_LOW

            val publicVersion = buildCoreNotification(
                context = context,
                payload = payload,
                channelId = channelId,
                smallIconRes = smallIconRes,
                priority = priority,
                largeLogo = largeLogo,
                graphBitmap = graphBitmap,
                openPending = openPending,
                stopPending = stopPending
            )

            return NotificationCompat.Builder(context, channelId)
                .setSmallIcon(smallIconRes)
                .setLargeIcon(largeLogo)
                .setColor(0xFF13181C.toInt())
                .setContentTitle(publicVersion.extras.getString(Notification.EXTRA_TITLE))
                .setContentText(publicVersion.extras.getString(Notification.EXTRA_TEXT))
                .setSubText("Live AutoBet")
                .setCustomContentView(publicVersion.contentView)
                .setCustomBigContentView(publicVersion.bigContentView)
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPublicVersion(publicVersion)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSound(null)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setPriority(priority)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setContentIntent(openPending)
                .addAction(0, "Stop Autobet", stopPending)
                .build()
                .apply {
                    flags = flags or Notification.FLAG_ONGOING_EVENT or Notification.FLAG_NO_CLEAR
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
