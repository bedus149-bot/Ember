package com.ember.battery.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ember.battery.data.BatteryRepo
import com.ember.battery.data.HealthPoint
import com.ember.battery.data.HistoryDb
import com.ember.battery.data.Prefs
import com.ember.battery.data.Sample
import com.ember.battery.data.Session
import com.ember.battery.data.Settings
import com.ember.battery.data.formatDuration
import com.ember.battery.data.symbol
import com.ember.battery.data.toUnit
import com.ember.battery.ui.components.BarChart
import com.ember.battery.ui.components.LineChart
import com.ember.battery.ui.components.SectionCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Live charts for the last 15 minutes of readings. */
@Composable
fun ChartsScreen(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val live by BatteryRepo.live.collectAsState()
    val settings by Prefs.get(ctx).settings.collectAsState(initial = Settings())
    val xs = live.map { it.timestamp }
    val unit = settings.tempUnit

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Live charts", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 8.dp))
        Text("Last 15 minutes", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        SectionCard("Current (mA)", live.lastOrNull()?.let { "Now ${it.currentMa} mA" }) {
            LineChart(xs, live.map { it.currentMa.toFloat() })
        }
        SectionCard("Power (W)", live.lastOrNull()?.let { "Now %.2f W".format(it.wattage) }) {
            LineChart(xs, live.map { it.wattage }, color = MaterialTheme.colorScheme.tertiary)
        }
        SectionCard("Voltage (V)", live.lastOrNull()?.let { "Now %.2f V".format(it.voltageMv / 1000f) }) {
            LineChart(xs, live.map { it.voltageMv / 1000f })
        }
        SectionCard("Temperature (${unit.symbol()})", live.lastOrNull()?.let { "Now %.1f%s".format(it.temperatureC.toUnit(unit), unit.symbol()) }) {
            LineChart(xs, live.map { it.temperatureC.toUnit(unit) }, color = MaterialTheme.colorScheme.error)
        }
    }
}

private enum class Range(val label: String, val ms: Long) {
    DAY("Last 24 hours", 24 * 3_600_000L),
    TEN_DAYS("Last 10 days", 10 * HistoryDb.DAY),
}

@Composable
fun HistoryScreen(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val est by BatteryRepo.estimates.collectAsState()
    var range by remember { mutableStateOf(Range.DAY) }
    var samples by remember { mutableStateOf<List<Sample>>(emptyList()) }
    var sessions by remember { mutableStateOf<List<Session>>(emptyList()) }
    var health by remember { mutableStateOf<List<HealthPoint>>(emptyList()) }

    LaunchedEffect(range, est) {
        withContext(Dispatchers.IO) {
            val db = HistoryDb.get(ctx)
            val since = System.currentTimeMillis() - range.ms
            samples = db.samplesSince(since)
            sessions = db.sessionsSince(since)
            health = db.healthPoints()
        }
    }

    val timeFmt = SimpleDateFormat(if (range == Range.DAY) "h:mm a" else "d MMM h:mm a", Locale.getDefault())
    val done = sessions.filter { it.endTs != null && it.durationMs >= 10 * 60_000L }.sortedBy { it.startTs }

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("History", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Range.entries.forEach { r ->
                FilterChip(selected = range == r, onClick = { range = r }, label = { Text(r.label) })
            }
        }

        SectionCard("Battery level", "%") {
            LineChart(samples.map { it.ts }, samples.map { it.level.toFloat() }, minY = 0f, maxY = 100f)
        }
        SectionCard("Power (W)", "Positive while charging") {
            LineChart(samples.map { it.ts }, samples.map { it.wattage }, color = MaterialTheme.colorScheme.tertiary)
        }
        SectionCard("Drain rate history", "%/hour per unplugged session") {
            BarChart(done.filter { !it.charging }.map { it.ratePerHour })
        }
        SectionCard("Charging rate history", "%/hour per charging session") {
            BarChart(done.filter { it.charging }.map { it.ratePerHour }, color = MaterialTheme.colorScheme.tertiary)
        }
        SectionCard("Battery health trend", "% of design capacity") {
            LineChart(health.map { it.ts }, health.map { it.percent }, emptyText = "Complete a charge of 15%+ to see a trend")
        }

        SectionCard("Sessions") {
            if (sessions.isEmpty()) {
                Text("No sessions in this range yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            sessions.forEach { s ->
                val title = if (s.charging) "Charged for ${formatDuration(s.durationMs)}" else "Used for ${formatDuration(s.durationMs)}"
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${s.startLevel}% → ${s.endLevel}% · ${timeFmt.format(Date(s.startTs))}" +
                            if (!s.charging && (s.screenOnMs > 0 || s.screenOffMs > 0))
                                "\nScreen on ${formatDuration(s.screenOnMs)} · off ${formatDuration(s.screenOffMs)}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
