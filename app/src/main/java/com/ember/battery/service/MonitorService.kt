package com.ember.battery.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.ember.battery.aod.AodActivity
import com.ember.battery.aod.AodState
import com.ember.battery.data.AodTrigger
import com.ember.battery.data.AlertStyle
import com.ember.battery.data.BatteryReader
import com.ember.battery.data.BatteryRepo
import com.ember.battery.data.BatterySnapshot
import com.ember.battery.data.Estimator
import com.ember.battery.data.HealthPoint
import com.ember.battery.data.HistoryDb
import com.ember.battery.data.Prefs
import com.ember.battery.data.Sample
import com.ember.battery.data.Session
import com.ember.battery.data.Settings
import com.ember.battery.data.formatDuration
import com.ember.battery.data.symbol
import com.ember.battery.data.toUnit
import com.ember.battery.widget.EmberWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Foreground service that samples the battery, records charge/discharge sessions with
 * screen-on/off attribution, raises alerts, launches the always-on display and refreshes widgets.
 */
class MonitorService : Service() {

    @OptIn(ExperimentalCoroutinesApi::class)
    private val serial = Dispatchers.Default.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + serial)

    private lateinit var db: HistoryDb
    private lateinit var prefs: Prefs
    @Volatile private var settings = Settings()

    // session tracking
    private var session: Session? = null
    private var lastTickTs = 0L
    private var lastLevel = -1
    private var lastSampleTs = 0L
    private var lastSessionSaveTs = 0L
    private var lastWidgetTs = 0L
    private var lastWidgetLevel = -1
    private var lastEstimateTs = 0L
    private var lastNotifText = ""

    // alert state
    private var chargeLimitFired = false
    private var dischargeLimitFired = false
    private var hotSince = 0L
    private var tempAlerted = false
    private var aodShownThisSession = false

    // overnight tracking
    private var screenOffSince = 0L
    private var screenOffLevel = -1
    private var screenOffWasPlugged = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action ?: return
            scope.launch {
                when (action) {
                    Intent.ACTION_SCREEN_ON -> onScreen(true)
                    Intent.ACTION_SCREEN_OFF -> onScreen(false)
                    Intent.ACTION_USER_PRESENT -> AodState.suppressUntilUnlock = false
                    Intent.ACTION_POWER_CONNECTED -> {
                        tick()
                        maybeLaunchAod(fromLock = false)
                    }
                    Intent.ACTION_POWER_DISCONNECTED -> {
                        tick()
                        AodState.closeRequested.value = true
                    }
                    Intent.ACTION_BATTERY_CHANGED -> tick(intent)
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        db = HistoryDb.get(this)
        prefs = Prefs.get(this)
        Notifier.createChannels(this)
        val pm = getSystemService(PowerManager::class.java)
        BatteryRepo.screenOn = pm.isInteractive

        startInForeground("Ember is monitoring your battery", "")

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        scope.launch { prefs.settings.collectLatest { settings = it } }
        scope.launch {
            settings = prefs.current()
            session = db.openSession()
            db.prune()
            while (true) {
                tick()
                delay(10_000)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        runCatching { unregisterReceiver(receiver) }
        scope.cancel()
        super.onDestroy()
    }

    private fun startInForeground(title: String, text: String) {
        val n = Notifier.builder(this, Notifier.CH_MONITOR, title, text)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        ServiceCompat.startForeground(this, Notifier.ID_MONITOR, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    }

    // ------------------------------------------------------------------ sampling

    private suspend fun tick(intent: Intent? = null) {
        val s = settings
        val snap = BatteryReader.read(this, s.dualCell, intent ?: BatteryReader.stickyIntent(this))
        BatteryRepo.publish(snap)
        val now = snap.timestamp

        trackSession(snap, now)

        if (now - lastSampleTs >= 60_000) {
            lastSampleTs = now
            db.insertSample(
                Sample(now, snap.level, snap.currentMa, snap.voltageMv, snap.temperatureC, snap.isPlugged, BatteryRepo.screenOn)
            )
        }

        checkLimits(snap, s)
        checkTemperature(snap, s, now)

        if (now - lastEstimateTs >= 120_000) {
            lastEstimateTs = now
            BatteryRepo.refreshEstimates(this)
        }
        updateOngoing(snap, s)

        if (snap.level != lastWidgetLevel || now - lastWidgetTs >= 5 * 60_000) {
            lastWidgetLevel = snap.level
            lastWidgetTs = now
            runCatching { EmberWidgets.updateAll(this@MonitorService) }
        }
        lastTickTs = now
    }

    private fun trackSession(snap: BatterySnapshot, now: Long) {
        var cur = session
        if (cur == null || cur.charging != snap.isPlugged) {
            cur?.let { closeSession(it, snap, now) }
            cur = Session(
                charging = snap.isPlugged,
                startTs = now,
                endTs = null,
                startLevel = snap.level,
                endLevel = snap.level,
                startCounterUah = snap.chargeCounterUah,
            )
            cur = cur.copy(id = db.insertSession(cur))
            chargeLimitFired = false
            dischargeLimitFired = false
            aodShownThisSession = false
            if (!snap.isPlugged) AlarmPlayer.stop(this)
            lastLevel = snap.level
            lastTickTs = now
        }

        val dt = if (lastTickTs > 0) (now - lastTickTs).coerceIn(0, 120_000) else 0
        val moved = if (lastLevel < 0) 0 else if (cur.charging) snap.level - lastLevel else lastLevel - snap.level
        val delta = max(moved, 0).toFloat()
        cur = if (BatteryRepo.screenOn) {
            cur.copy(screenOnMs = cur.screenOnMs + dt, screenOnDelta = cur.screenOnDelta + delta)
        } else {
            cur.copy(screenOffMs = cur.screenOffMs + dt, screenOffDelta = cur.screenOffDelta + delta)
        }
        cur = cur.copy(
            endLevel = snap.level,
            endCounterUah = snap.chargeCounterUah ?: cur.endCounterUah,
            peakWatt = max(cur.peakWatt, abs(snap.wattage)),
            maxTempC = max(cur.maxTempC, snap.temperatureC),
        )
        lastLevel = snap.level
        session = cur
        if (now - lastSessionSaveTs >= 60_000 || moved != 0) {
            lastSessionSaveTs = now
            db.updateSession(cur)
        }
    }

    private fun closeSession(old: Session, snap: BatterySnapshot, now: Long) {
        val closed = old.copy(endTs = now, endLevel = if (old.charging) max(old.endLevel, snap.level) else old.endLevel)
        db.updateSession(closed)
        if (closed.charging) onChargeSessionEnded(closed)
    }

    private fun onChargeSessionEnded(s: Session) {
        val st = settings
        val gained = s.endLevel - s.startLevel
        if (st.notifyChargeSummary && gained >= 1 && s.durationMs >= 60_000) {
            val rate = s.ratePerHour.toInt()
            val text = buildString {
                append("+$gained% in ${formatDuration(s.durationMs)} · $rate%/h")
                if (s.peakWatt > 0.1f) append(" · peak ${"%.1f".format(s.peakWatt)} W")
            }
            Notifier.post(this, Notifier.ID_SUMMARY,
                Notifier.builder(this, Notifier.CH_SUMMARY, "Charged ${s.startLevel}% → ${s.endLevel}%", text))
        }

        val (design, _) = Estimator.designCapacity(st.designCapacityOverride, BatteryReader.designCapacityMah(this))
        val cap = Estimator.capacityFromSession(s, design) ?: return
        db.insertHealth(HealthPoint(System.currentTimeMillis(), cap, design ?: cap))
        if (st.notifyHealthReady && !st.healthReadyNotified && design != null) {
            val pct = (cap * 100f / design).toInt()
            Notifier.post(this, Notifier.ID_HEALTH, Notifier.builder(this, Notifier.CH_HEALTH,
                "Battery health estimate ready",
                "Your battery holds about $pct% of its design capacity. Tap to see the details."))
            scope.launch { prefs.update { it.copy(healthReadyNotified = true) } }
        }
    }

    // ------------------------------------------------------------------ alerts

    private fun checkLimits(snap: BatterySnapshot, s: Settings) {
        val alarm = s.alertStyle == AlertStyle.ALARM
        if (s.chargeLimitEnabled && snap.isPlugged && snap.level >= s.chargeLimit && !chargeLimitFired) {
            chargeLimitFired = true
            Notifier.limitAlert(this, "Battery charge limit reached",
                "Your set charging limit of ${s.chargeLimit}% has been reached. Unplug to protect battery health.", alarm)
        }
        if (s.dischargeLimitEnabled && !snap.isPlugged && snap.level <= s.dischargeLimit && !dischargeLimitFired) {
            dischargeLimitFired = true
            Notifier.limitAlert(this, "Battery discharge limit reached",
                "Your set discharging limit of ${s.dischargeLimit}% has been reached. Time to charge.", alarm)
        }
        // Alarms stop by themselves once the condition resolves.
        if (AlarmPlayer.isPlaying) {
            val chargeResolved = chargeLimitFired && !snap.isPlugged
            val dischargeResolved = dischargeLimitFired && snap.isPlugged
            if (chargeResolved || dischargeResolved) AlarmPlayer.stop(this)
        }
    }

    private fun checkTemperature(snap: BatterySnapshot, s: Settings, now: Long) {
        if (!s.notifyTemperature) return
        val t = snap.temperatureC
        if (t >= s.temperatureThresholdC) {
            if (hotSince == 0L) hotSince = now
            if (!tempAlerted && now - hotSince >= 3 * 60_000) {
                tempAlerted = true
                val shown = "%.0f%s".format(t.toUnit(s.tempUnit), s.tempUnit.symbol())
                Notifier.post(this, Notifier.ID_TEMPERATURE, Notifier.builder(this, Notifier.CH_TEMPERATURE,
                    "Battery is hot ($shown)",
                    "Heat speeds up battery wear. If you can, unplug the charger, take off the case or close demanding apps."))
            }
        } else if (t < s.temperatureThresholdC - 2) {
            hotSince = 0L
            tempAlerted = false
        }
    }

    // ------------------------------------------------------------------ screen + overnight + AOD

    private suspend fun onScreen(on: Boolean) {
        tick()
        BatteryRepo.screenOn = on
        val snap = BatteryRepo.snapshot.value ?: return
        val now = System.currentTimeMillis()
        if (!on) {
            screenOffSince = now
            screenOffLevel = snap.level
            screenOffWasPlugged = snap.isPlugged
            maybeLaunchAod(fromLock = true)
        } else if (screenOffSince > 0) {
            maybeOvernightReport(screenOffSince, now, screenOffLevel, snap)
            screenOffSince = 0
        }
    }

    private fun maybeOvernightReport(from: Long, to: Long, fromLevel: Int, snap: BatterySnapshot) {
        val s = settings
        if (!s.notifyOvernight || screenOffWasPlugged || snap.isPlugged) return
        if (to - from < 3 * 3_600_000L) return
        val endHour = Calendar.getInstance().apply { timeInMillis = to }.get(Calendar.HOUR_OF_DAY)
        if (endHour !in 4..12) return
        val used = (fromLevel - snap.level).coerceAtLeast(0)
        val hours = (to - from) / 3_600_000f
        val rate = used / hours
        val fmt = SimpleDateFormat(if (s.use24h) "HH:mm" else "h:mm a", Locale.getDefault())
        val title = if (used == 0) "No battery used overnight" else "$used% battery used overnight"
        val usual = BatteryRepo.estimates.value.drain.screenOff
        val text = buildString {
            append("$fromLevel% → ${snap.level}% from ${fmt.format(Date(from))} to ${fmt.format(Date(to))} · ${"%.1f".format(rate)}%/h")
            if (usual != null && rate > usual * 1.5f && used >= 3) append("\nFaster than your usual screen-off drain.")
        }
        Notifier.post(this, Notifier.ID_OVERNIGHT, Notifier.builder(this, Notifier.CH_OVERNIGHT, title, text))
    }

    private fun maybeLaunchAod(fromLock: Boolean) {
        val s = settings
        val snap = BatteryRepo.snapshot.value ?: return
        if (!s.aodEnabled || !snap.isPlugged) return
        if (!AndroidSettings.canDrawOverlays(this)) return
        val launch = when (s.aodTrigger) {
            AodTrigger.CHARGING_START -> !fromLock && !aodShownThisSession
            AodTrigger.LOCK_WHILE_CHARGING_ONCE -> fromLock && !aodShownThisSession
            AodTrigger.LOCK_WHILE_CHARGING_ALWAYS -> fromLock
        }
        if (!launch) return
        aodShownThisSession = true
        AodState.closeRequested.value = false
        launchAod()
    }

    private fun launchAod() {
        val intent = Intent(this, AodActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        if (!getSystemService(PowerManager::class.java).isInteractive) {
            val pi = android.app.PendingIntent.getActivity(
                this, 20, intent,
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val n = Notifier.builder(this, Notifier.CH_AOD, "Ember", "Charging display")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setFullScreenIntent(pi, true)
                .setTimeoutAfter(20_000)
            Notifier.post(this, Notifier.ID_AOD, n)
        }
        runCatching { startActivity(intent) }
    }

    private fun updateOngoing(snap: BatterySnapshot, s: Settings) {
        val e = BatteryRepo.estimates.value
        val status = when {
            snap.isCharging -> "Charging"
            snap.isPlugged -> "Plugged in"
            else -> "On battery"
        }
        val title = "${snap.level}% · $status"
        val temp = "%.0f%s".format(snap.temperatureC.toUnit(s.tempUnit), s.tempUnit.symbol())
        val tail = when {
            snap.isPlugged && e.timeToFullMs != null -> " · Full in ${formatDuration(e.timeToFullMs)}"
            !snap.isPlugged && e.remainingOverallMs != null -> " · ${formatDuration(e.remainingOverallMs)} left"
            else -> ""
        }
        val text = "${"%+d".format(snap.currentMa)} mA · ${"%.2f".format(snap.wattage)} W · $temp$tail"
        if (title + text == lastNotifText) return
        lastNotifText = title + text
        val n = Notifier.builder(this, Notifier.CH_MONITOR, title, text)
            .setOngoing(true).setAutoCancel(false).setOnlyAlertOnce(true).setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        Notifier.post(this, Notifier.ID_MONITOR, n)
    }

    companion object {
        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, MonitorService::class.java))
            }
        }
    }
}
