package dev.touchgrass

import android.app.*
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import dev.touchgrass.fx.Scene
import dev.touchgrass.logic.*
import kotlinx.coroutines.flow.MutableStateFlow

/** Looks at the foreground app about once a second and feeds the overlay. */
class WatchService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val tracker = ForegroundTracker()
    private lateinit var engine: UsageEngine
    private lateinit var usageStats: UsageStatsManager
    private lateinit var power: PowerManager
    private lateinit var keyguard: KeyguardManager
    private lateinit var notifications: NotificationManager
    private var protectedApps = emptySet<String>()
    private var eventsFrom = 0L
    private var lastSave = 0L
    private var lastTestMode = false
    private var lastNotification = ""
    private var labelFor: Pair<String, String>? = null
    private val loop = object : Runnable {
        override fun run() {
            val busy = try { tick() } catch (e: SecurityException) {
                Log.w(TAG, "usage access missing", e); Overlay.setLive(this@WatchService, null); false
            }
            handler.postDelayed(this, if (busy) 400 else 1000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        usageStats = getSystemService(UsageStatsManager::class.java)
        power = getSystemService(PowerManager::class.java)
        keyguard = getSystemService(KeyguardManager::class.java)
        notifications = getSystemService(NotificationManager::class.java)
        engine = UsageEngine(Store.loadUsage())
        protectedApps = Apps.protectedPackages(this)
        lastTestMode = Store.settings.value.isTestMode(System.currentTimeMillis())
        eventsFrom = System.currentTimeMillis() - 60 * 60_000L // enough to learn what's open right now
        createChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Always enter the foreground first: Android kills the app if this is skipped.
        val n = notification(IDLE_TEXT)
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIFICATION, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTIFICATION, n)
        lastNotification = IDLE_TEXT

        when (intent?.action) {
            ACTION_SNOOZE -> {
                Overlay.clearAll(this)
                Store.update { it.copy(snoozedUntil = System.currentTimeMillis() + it.snoozeMinutes * Settings.MINUTE) }
            }
            ACTION_KILL -> {
                Overlay.clearAll(this)
                Store.update { it.copy(enabled = false) }
            }
        }
        handler.removeCallbacks(loop)
        if (!Store.settings.value.enabled) { stopSelf(); return START_NOT_STICKY }
        handler.post(loop)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        Overlay.setLive(this, null)
        Store.saveUsage(engine.snapshot())
        super.onDestroy()
    }

    /** @return true while a watched app is open, to poll faster and clear quickly on exit */
    private fun tick(): Boolean {
        val now = System.currentTimeMillis()
        val settings = Store.settings.value
        if (!settings.enabled) { stopSelf(); return false }

        val testMode = settings.isTestMode(now)
        if (testMode != lastTestMode) { engine.reset(); Overlay.heal(); lastTestMode = testMode }

        val inUse = power.isInteractive && !keyguard.isKeyguardLocked
        if (inUse) readEvents(now)
        val pkg = tracker.current(now).takeIf { inUse }
        val timing = pkg?.takeUnless { SafetyRules.isProtected(it, protectedApps) }?.let { settings.timing(it, now) }

        val snoozed = settings.isSnoozed(now)
        val used = engine.tick(now, pkg.takeIf { timing != null }, timing?.breakMs ?: 0, counting = !snoozed)
        if (now - lastSave !in 0..10_000) { Store.saveUsage(engine.snapshot()); lastSave = now }

        lastCheck.value = now
        if (pkg == null || timing == null) {
            if (pkg != null && pkg != packageName && !SafetyRules.isProtected(pkg, protectedApps))
                lastSeen.value = "${Apps.label(this, pkg)} was open, but it isn't on your list."
            Overlay.setLive(this, null)
            notify(if (snoozed) "Snoozed" else IDLE_TEXT)
            return false
        }

        val severity = Escalation.severity(used, timing.limitMs, timing.fullDamageMs)
        if (severity == 0f) Overlay.heal()
        // No visible notification means no kill switch, so no effects either.
        val allowed = !snoozed && killSwitchVisible(this) && !Overlay.inCall(this)
        val name = labelFor?.takeIf { it.first == pkg }?.second ?: Apps.label(this, pkg).also { labelFor = pkg to it }
        val minutes = (used / Settings.MINUTE).toInt()
        val scene = if (severity == 0f || !allowed) null else Scene(
            Escalation.levels(severity, settings), severity, name, minutes.coerceAtLeast(1),
            settings.customRoasts, settings.onlyCustomRoasts, settings.sound, settings.vibration,
        )
        Overlay.setLive(this, scene)
        lastSeen.value = "$name: ${clock(used)} used of a ${clock(timing.limitMs)} limit. " + when {
            snoozed -> "Hidden: snoozed."
            severity == 0f -> "Effects start at the limit."
            Overlay.isShowing -> "Effects were showing."
            !killSwitchVisible(this) -> "Hidden: notifications are off."
            Overlay.inCall(this) -> "Hidden: the phone reported a call."
            !Permissions.overlay(this) -> "Hidden: display over other apps is off."
            else -> "Hidden: every effect is off, or the phone refused to draw."
        }
        notify(when {
            snoozed -> "Snoozed"
            severity > 0 -> "Over the limit in $name. Tap Snooze or Stop to clear the screen."
            else -> "$name: $minutes min so far"
        })
        return true
    }

    private fun readEvents(now: Long) {
        val events = usageStats.queryEvents(eventsFrom, now + 1) ?: return
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> tracker.onResumed(e.packageName, e.className)
                // STOPPED is ignored on purpose: it can arrive late, from an old copy of the screen now open.
                UsageEvents.Event.ACTIVITY_PAUSED ->
                    tracker.onPaused(e.packageName, e.className, e.timeStamp)
            }
            if (e.timeStamp >= eventsFrom) eventsFrom = e.timeStamp // re-reads the last event, which is harmless
        }
        if (eventsFrom > now + 1) eventsFrom = now // the clock was set back
    }

    private fun notify(text: String) {
        if (text == lastNotification) return
        lastNotification = text
        notifications.notify(NOTIFICATION, notification(text))
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        fun action(label: String, action: String) = Notification.Action.Builder(
            null, label, PendingIntent.getForegroundService(this, 0, Intent(this, WatchService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE),
        ).build()
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_grass)
            .setContentTitle("Touch Grass is watching")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(action("Snooze ${Store.settings.value.snoozeMinutes} min", ACTION_SNOOZE))
            .addAction(action("Stop", ACTION_KILL))
            .build()
    }

    companion object {
        private const val TAG = "TouchGrass"
        private const val CHANNEL = "watching"
        private const val NOTIFICATION = 1
        private const val IDLE_TEXT = "Snooze or stop effects from here"
        const val ACTION_SNOOZE = "dev.touchgrass.SNOOZE"
        const val ACTION_KILL = "dev.touchgrass.KILL"

        /** For the status shown in the app: when we last looked, and what we last saw. */
        val lastCheck = MutableStateFlow(0L)
        val lastSeen = MutableStateFlow("")

        private fun clock(ms: Long) = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

        fun createChannel(c: Context) {
            c.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Watching and kill switch", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { setSound(null, null); enableVibration(false); setShowBadge(false) },
            )
        }

        fun killSwitchVisible(c: Context): Boolean {
            val nm = c.getSystemService(NotificationManager::class.java)
            return nm.areNotificationsEnabled() &&
                nm.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
        }

        fun startIfEnabled(c: Context) {
            if (!Store.settings.value.enabled || !Permissions.canWatch(c)) return
            try { c.startForegroundService(Intent(c, WatchService::class.java)) }
            catch (e: ForegroundServiceStartNotAllowedException) { Log.w(TAG, "start refused in background", e) }
        }
    }
}
