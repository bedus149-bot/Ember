package com.ember.battery.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** Process-wide live state shared by the service, the UI, the AOD and widgets. */
object BatteryRepo {

    private const val LIVE_WINDOW_MS = 15 * 60_000L

    private val _snapshot = MutableStateFlow<BatterySnapshot?>(null)
    val snapshot: StateFlow<BatterySnapshot?> = _snapshot.asStateFlow()

    private val _live = MutableStateFlow<List<BatterySnapshot>>(emptyList())
    /** Last 15 minutes of readings for live charts. */
    val live: StateFlow<List<BatterySnapshot>> = _live.asStateFlow()

    private val _estimates = MutableStateFlow(Estimates.EMPTY)
    val estimates: StateFlow<Estimates> = _estimates.asStateFlow()

    @Volatile var screenOn: Boolean = true

    fun publish(s: BatterySnapshot) {
        _snapshot.value = s
        val list = _live.value
        if (list.isNotEmpty() && s.timestamp - list.last().timestamp < 1_500) return
        _live.value = (list + s).filter { s.timestamp - it.timestamp <= LIVE_WINDOW_MS }
    }

    suspend fun refreshEstimates(context: Context): Estimates = withContext(Dispatchers.IO) {
        val settings = Prefs.get(context).current()
        val db = HistoryDb.get(context)
        val (design, source) = Estimator.designCapacity(
            settings.designCapacityOverride, BatteryReader.designCapacityMah(context)
        )
        val e = Estimator.compute(
            sessions = db.sessionsSince(System.currentTimeMillis() - 10 * HistoryDb.DAY),
            health = db.healthPoints(),
            snapshot = _snapshot.value ?: BatteryReader.read(context, settings.dualCell),
            designMah = design,
            designSource = source,
        )
        _estimates.value = e
        e
    }
}
