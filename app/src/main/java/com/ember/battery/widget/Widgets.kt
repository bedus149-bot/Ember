package com.ember.battery.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import androidx.glance.GlanceId
import androidx.glance.LocalContext
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.layout.height
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider
import com.ember.battery.MainActivity
import com.ember.battery.data.BatteryReader
import com.ember.battery.data.BatteryRepo
import com.ember.battery.data.BatterySnapshot
import com.ember.battery.data.Estimates
import com.ember.battery.data.Prefs
import com.ember.battery.data.Settings
import com.ember.battery.data.TempUnit
import com.ember.battery.data.WidgetMode
import com.ember.battery.data.formatDuration
import com.ember.battery.data.symbol
import com.ember.battery.data.toUnit
import kotlin.math.abs

object EmberWidgets {
    suspend fun updateAll(context: Context) {
        CompactWidget().updateAll(context)
        OverviewWidget().updateAll(context)
        DashboardWidget().updateAll(context)
    }
}

private data class WData(val snap: BatterySnapshot, val est: Estimates, val settings: Settings)

private suspend fun load(context: Context): WData {
    val settings = Prefs.get(context).current()
    val snap = BatteryRepo.snapshot.value ?: BatteryReader.read(context, settings.dualCell)
    var est = BatteryRepo.estimates.value
    if (est === Estimates.EMPTY) est = BatteryRepo.refreshEstimates(context)
    return WData(snap, est, settings)
}

// Warm clay/cream (light) and charcoal (dark) palette, matching the app theme.
private val bg = ColorProvider(day = Color(0xFFFAF9F5), night = Color(0xFF262624))
private val card = ColorProvider(day = Color(0xFFF0EEE6), night = Color(0xFF30302E))
private val fg = ColorProvider(day = Color(0xFF141413), night = Color(0xFFF5F4EE))
private val dim = ColorProvider(day = Color(0xFF5E5D59), night = Color(0xFFC2C0B6))
private val accent = ColorProvider(day = Color(0xFFC15F3C), night = Color(0xFFD97757))

private fun status(s: BatterySnapshot) = when {
    s.isCharging -> "Charging"
    s.isPlugged -> "Plugged in"
    else -> "On battery"
}

/** Smart mode picks the most useful estimate for the current state. */
private fun mainLine(d: WData): Pair<String, String> {
    val s = d.snap
    val e = d.est
    return when (d.settings.widgetMode) {
        WidgetMode.TIME -> (if (s.isPlugged) "Full in" else "Left") to
            formatDuration((if (s.isPlugged) e.timeToFullMs else e.remainingOverallMs) ?: 0L)
        WidgetMode.RATE -> (if (s.isPlugged) "Charge rate" else "Drain rate") to
            ((if (s.isPlugged) e.charge.overall else e.drain.overall)?.let { "%.1f%%/h".format(it) } ?: "--")
        WidgetMode.HEALTH -> "Health" to (e.health.percent?.let { "%.0f%%".format(it) } ?: "--")
        WidgetMode.SMART -> if (s.isPlugged) {
            "Full in" to formatDuration(e.timeToFullMs ?: 0L)
        } else {
            "Left" to formatDuration(e.remainingOverallMs ?: 0L)
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: GlanceModifier = GlanceModifier) {
    Column(modifier.background(card).cornerRadius(16.dp).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(label, style = TextStyle(color = dim, fontSize = 11.sp))
        Text(value, style = TextStyle(color = fg, fontSize = 16.sp, fontWeight = FontWeight.Medium))
    }
}

@Composable
private fun CompactContent(d: WData) {
    val (label, value) = mainLine(d)
    Row(
        GlanceModifier.fillMaxSize().background(bg).cornerRadius(24.dp).padding(12.dp)
            .clickable(actionStartActivity(Intent(LocalContext.current, MainActivity::class.java))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${d.snap.level}%", style = TextStyle(color = accent, fontSize = 28.sp, fontWeight = FontWeight.Bold))
        Spacer(GlanceModifier.width(12.dp))
        Column {
            Text(label, style = TextStyle(color = dim, fontSize = 11.sp))
            Text(value, style = TextStyle(color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium))
        }
    }
}

@Composable
private fun OverviewContent(d: WData) {
    val s = d.snap
    val unit: TempUnit = d.settings.tempUnit
    val (label, value) = mainLine(d)
    Column(
        GlanceModifier.fillMaxSize().background(bg).cornerRadius(24.dp).padding(14.dp)
            .clickable(actionStartActivity(Intent(LocalContext.current, MainActivity::class.java))),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${s.level}%", style = TextStyle(color = accent, fontSize = 36.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.width(12.dp))
            Column {
                Text(status(s), style = TextStyle(color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium))
                Text("%.0f%s".format(s.temperatureC.toUnit(unit), unit.symbol()), style = TextStyle(color = dim, fontSize = 12.sp))
            }
        }
        Spacer(GlanceModifier.height(10.dp))
        Row(GlanceModifier.fillMaxWidth()) {
            Stat(label, value, GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(8.dp))
            Stat("Health", d.est.health.percent?.let { "%.0f%%".format(it) } ?: "--", GlanceModifier.defaultWeight())
        }
    }
}

@Composable
private fun DashboardContent(d: WData) {
    val s = d.snap
    val unit = d.settings.tempUnit
    val (label, value) = mainLine(d)
    Column(
        GlanceModifier.fillMaxSize().background(bg).cornerRadius(24.dp).padding(14.dp)
            .clickable(actionStartActivity(Intent(LocalContext.current, MainActivity::class.java))),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${s.level}%", style = TextStyle(color = accent, fontSize = 36.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.width(12.dp))
            Column {
                Text(status(s), style = TextStyle(color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium))
                Text("$label $value", style = TextStyle(color = dim, fontSize = 12.sp))
            }
        }
        Spacer(GlanceModifier.height(10.dp))
        Row(GlanceModifier.fillMaxWidth()) {
            Stat("Temp", "%.0f%s".format(s.temperatureC.toUnit(unit), unit.symbol()), GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(8.dp))
            Stat("Voltage", "%.2f V".format(s.voltageMv / 1000f), GlanceModifier.defaultWeight())
        }
        Spacer(GlanceModifier.height(8.dp))
        Row(GlanceModifier.fillMaxWidth()) {
            Stat("Current", "${s.currentMa} mA", GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(8.dp))
            Stat("Power", "%.1f W".format(abs(s.wattage)), GlanceModifier.defaultWeight())
        }
    }
}

class CompactWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Single
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent { CompactContent(d) }
    }
}

class OverviewWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Single
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent { OverviewContent(d) }
    }
}

class DashboardWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Single
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent { DashboardContent(d) }
    }
}

class CompactWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CompactWidget()
}

class OverviewWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OverviewWidget()
}

class DashboardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DashboardWidget()
}
