package com.ember.battery.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ChargeStatus { CHARGING, DISCHARGING, FULL, NOT_CHARGING, UNKNOWN }
enum class PlugType { AC, USB, WIRELESS, DOCK, NONE }

data class BatterySnapshot(
    val timestamp: Long,
    val level: Int,
    val status: ChargeStatus,
    val plug: PlugType,
    /** Positive while charging, negative while discharging. */
    val currentMa: Int,
    val voltageMv: Int,
    val temperatureC: Float,
    val healthStatus: String,
    val technology: String,
    val cycleCount: Int?,
    val chargeCounterUah: Long?,
) {
    val isPlugged: Boolean get() = plug != PlugType.NONE
    val isCharging: Boolean get() = status == ChargeStatus.CHARGING || (isPlugged && currentMa > 0)
    val wattage: Float get() = currentMa * voltageMv / 1_000_000f
}

object BatteryReader {

    fun stickyIntent(context: Context): Intent? =
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

    fun read(context: Context, dualCell: Boolean, intent: Intent? = stickyIntent(context)): BatterySnapshot {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val i = intent

        val rawLevel = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val level = if (rawLevel >= 0 && scale > 0) (rawLevel * 100f / scale).roundToInt()
        else bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

        val status = when (i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> ChargeStatus.CHARGING
            BatteryManager.BATTERY_STATUS_DISCHARGING -> ChargeStatus.DISCHARGING
            BatteryManager.BATTERY_STATUS_FULL -> ChargeStatus.FULL
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> ChargeStatus.NOT_CHARGING
            else -> ChargeStatus.UNKNOWN
        }

        val plug = when (i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) {
            BatteryManager.BATTERY_PLUGGED_AC -> PlugType.AC
            BatteryManager.BATTERY_PLUGGED_USB -> PlugType.USB
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> PlugType.WIRELESS
            8 /* BATTERY_PLUGGED_DOCK, API 33 */ -> PlugType.DOCK
            else -> PlugType.NONE
        }

        // CURRENT_NOW is specified in microamps, but some vendors report milliamps.
        var current = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        if (current == Int.MIN_VALUE) current = 0
        var currentMa = if (abs(current) > 20_000) current / 1000 else current
        // Vendors also disagree on the sign; normalize to + while charging, - otherwise.
        val charging = status == ChargeStatus.CHARGING || status == ChargeStatus.FULL && plug != PlugType.NONE
        if (charging && currentMa < 0) currentMa = -currentMa
        if (!charging && plug == PlugType.NONE && currentMa > 0) currentMa = -currentMa
        if (dualCell) currentMa *= 2

        val voltage = i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val voltageMv = if (voltage in 1..20) voltage * 1000 else voltage
        val temp = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f

        val health = when (i?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Failure"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unknown"
        }
        val tech = i?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.takeIf { it.isNotBlank() } ?: "Unknown"

        val cycles = if (Build.VERSION.SDK_INT >= 34) {
            i?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)?.takeIf { it >= 0 }
        } else null

        val counter = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            .takeIf { it > 0 && it != Int.MIN_VALUE }?.toLong()

        return BatterySnapshot(
            timestamp = System.currentTimeMillis(),
            level = level.coerceIn(0, 100),
            status = status,
            plug = plug,
            currentMa = currentMa,
            voltageMv = voltageMv,
            temperatureC = temp,
            healthStatus = health,
            technology = tech,
            cycleCount = cycles,
            chargeCounterUah = counter,
        )
    }

    /** Rated design capacity in mAh, from the platform power profile when the device exposes it. */
    fun designCapacityMah(context: Context): Int? = try {
        val cls = Class.forName("com.android.internal.os.PowerProfile")
        val profile = cls.getConstructor(Context::class.java).newInstance(context)
        val cap = cls.getMethod("getBatteryCapacity").invoke(profile) as Double
        cap.roundToInt().takeIf { it in 500..30_000 }
    } catch (t: Throwable) {
        null
    }
}

fun Float.toUnit(unit: TempUnit): Float = if (unit == TempUnit.FAHRENHEIT) this * 9f / 5f + 32f else this
fun TempUnit.symbol(): String = if (this == TempUnit.FAHRENHEIT) "°F" else "°C"

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "--"
    val totalMin = ms / 60_000
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        totalMin < 1 -> "< 1m"
        h == 0L -> "${m}m"
        h >= 48 -> "${h / 24}d ${h % 24}h"
        else -> "${h}h ${m}m"
    }
}
