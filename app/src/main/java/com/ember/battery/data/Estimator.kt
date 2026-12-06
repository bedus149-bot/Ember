package com.ember.battery.data

import kotlin.math.roundToInt

enum class Confidence(val label: String) {
    COLLECTING("Calibrating"),
    LOW("Early estimate"),
    MEDIUM("Good estimate"),
    HIGH("Strong estimate"),
}

data class RateEstimate(
    val overall: Float?,
    val screenOn: Float?,
    val screenOff: Float?,
    val evidenceMs: Long,
    val confidence: Confidence,
)

data class HealthEstimate(
    val percent: Float?,
    val capacityMah: Int?,
    val designMah: Int?,
    val designSource: String,
    val sessionsUsed: Int,
    val confidenceLabel: String,
)

data class Estimates(
    val drain: RateEstimate,
    val charge: RateEstimate,
    val remainingOverallMs: Long?,
    val remainingScreenOnMs: Long?,
    val remainingScreenOffMs: Long?,
    val timeToFullMs: Long?,
    val health: HealthEstimate,
) {
    companion object {
        val EMPTY = Estimates(
            RateEstimate(null, null, null, 0, Confidence.COLLECTING),
            RateEstimate(null, null, null, 0, Confidence.COLLECTING),
            null, null, null, null,
            HealthEstimate(null, null, null, "Unknown", 0, "Not enough data"),
        )
    }
}

object Estimator {

    private const val HOUR = 3_600_000f
    private const val MIN_SESSION_MS = 10 * 60_000L
    private const val MIN_STATE_MS = 15 * 60_000L

    fun designCapacity(overrideMah: Int, platform: Int?): Pair<Int?, String> = when {
        overrideMah > 0 -> overrideMah to "Manual override"
        platform != null -> platform to "Auto-detected"
        else -> null to "Unknown"
    }

    fun compute(
        sessions: List<Session>,
        health: List<HealthPoint>,
        snapshot: BatterySnapshot?,
        designMah: Int?,
        designSource: String,
        now: Long = System.currentTimeMillis(),
    ): Estimates {
        val recent = sessions.filter { (it.endTs ?: now) >= now - 10 * HistoryDb.DAY }
        val drain = rate(recent.filter { !it.charging })
        val charge = rate(recent.filter { it.charging })

        val level = snapshot?.level
        fun remaining(rate: Float?): Long? =
            if (level == null || rate == null || rate <= 0.05f) null else (level / rate * HOUR).toLong()

        val discharging = snapshot != null && !snapshot.isPlugged
        val remainingOverall = if (discharging) remaining(drain.overall) else null
        val remainingOn = if (discharging) remaining(drain.screenOn) else null
        val remainingOff = if (discharging) remaining(drain.screenOff) else null

        val healthEst = healthEstimate(health, designMah, designSource)
        val ttf = timeToFull(snapshot, charge.overall, healthEst.capacityMah ?: designMah)

        return Estimates(drain, charge, remainingOverall, remainingOn, remainingOff, ttf, healthEst)
    }

    private fun rate(list: List<Session>): RateEstimate {
        val usable = list.filter { it.durationMs >= MIN_SESSION_MS && it.deltaPercent > 0 }
        val totalMs = usable.sumOf { it.durationMs }
        val totalDelta = usable.sumOf { it.deltaPercent }
        val overall = if (totalMs >= MIN_SESSION_MS) totalDelta / (totalMs / HOUR) else null

        val onMs = list.sumOf { it.screenOnMs }
        val offMs = list.sumOf { it.screenOffMs }
        val onRate = if (onMs >= MIN_STATE_MS) list.sumOf { it.screenOnDelta.toDouble() }.toFloat() / (onMs / HOUR) else null
        val offRate = if (offMs >= MIN_STATE_MS) list.sumOf { it.screenOffDelta.toDouble() }.toFloat() / (offMs / HOUR) else null

        val hours = totalMs / HOUR
        val confidence = when {
            overall == null -> Confidence.COLLECTING
            hours < 2 -> Confidence.LOW
            hours < 8 -> Confidence.MEDIUM
            else -> Confidence.HIGH
        }
        return RateEstimate(overall, onRate?.takeIf { it > 0 }, offRate?.takeIf { it > 0 }, totalMs, confidence)
    }

    private fun timeToFull(s: BatterySnapshot?, chargeRate: Float?, capacityMah: Int?): Long? {
        if (s == null || !s.isPlugged || s.level >= 100) return null
        val remainingPct = 100 - s.level
        // Prefer the live current when it is meaningful; taper above 80% where charging slows down.
        if (capacityMah != null && s.currentMa > 80) {
            val belowTaper = (80 - s.level).coerceAtLeast(0)
            val aboveTaper = remainingPct - belowTaper
            val hoursFast = capacityMah * belowTaper / 100f / s.currentMa
            val hoursSlow = capacityMah * aboveTaper / 100f / (s.currentMa * 0.55f)
            return ((hoursFast + hoursSlow) * HOUR).toLong()
        }
        if (chargeRate != null && chargeRate > 0.5f) return (remainingPct / chargeRate * HOUR).toLong()
        return null
    }

    /** Capacity in mAh measured over one completed charging session, or null when it can't be measured. */
    fun capacityFromSession(s: Session, designMah: Int?): Int? {
        val start = s.startCounterUah ?: return null
        val end = s.endCounterUah ?: return null
        val gained = s.endLevel - s.startLevel
        if (gained < 15 || end <= start) return null
        val cap = ((end - start) / 1000f) / (gained / 100f)
        if (designMah != null && (cap < designMah * 0.4f || cap > designMah * 1.35f)) return null
        if (cap < 500 || cap > 30_000) return null
        return cap.roundToInt()
    }

    private fun healthEstimate(points: List<HealthPoint>, designMah: Int?, source: String): HealthEstimate {
        val lastFew = points.takeLast(7).map { it.capacityMah }.sorted()
        val median = if (lastFew.isEmpty()) null else lastFew[lastFew.size / 2]
        val pct = if (median != null && designMah != null && designMah > 0) median * 100f / designMah else null
        val label = when (points.size) {
            0 -> "Not enough data"
            1, 2 -> "Approximate"
            in 3..5 -> "Estimated"
            else -> "Verified"
        }
        return HealthEstimate(pct, median, designMah, source, points.size, label)
    }
}
