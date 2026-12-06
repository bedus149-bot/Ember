package com.ember.battery.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Power
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ember.battery.data.AodCatalog
import com.ember.battery.data.BatteryRepo
import com.ember.battery.data.BatterySnapshot
import com.ember.battery.data.Confidence
import com.ember.battery.data.Estimates
import com.ember.battery.data.Prefs
import com.ember.battery.data.RateEstimate
import com.ember.battery.data.Settings
import com.ember.battery.data.formatDuration
import com.ember.battery.data.symbol
import com.ember.battery.data.toUnit
import com.ember.battery.ui.components.BatteryGauge
import com.ember.battery.ui.components.MetricTile
import com.ember.battery.ui.components.SectionCard
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs

@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val snap by BatteryRepo.snapshot.collectAsState()
    val est by BatteryRepo.estimates.collectAsState()
    val settings by Prefs.get(ctx).settings.collectAsState(initial = Settings())
    val s = snap

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Ember", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 8.dp))

        if (s == null) {
            Text("Reading battery…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }

        SectionCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                BatteryGauge(
                    level = s.level,
                    style = AodCatalog.style("SOLID_ARC_R"),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${s.level}%", style = MaterialTheme.typography.displayMedium)
                        Text(statusText(s), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricTile("Current", "${s.currentMa} mA", Icons.Filled.ElectricBolt, Modifier.weight(1f))
            MetricTile("Power", "%.2f W".format(abs(s.wattage)), Icons.Filled.Bolt, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricTile("Voltage", "%.2f V".format(s.voltageMv / 1000f), Icons.Filled.Power, Modifier.weight(1f))
            MetricTile(
                "Temperature",
                "%.1f%s".format(s.temperatureC.toUnit(settings.tempUnit), settings.tempUnit.symbol()),
                Icons.Filled.Thermostat, Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricTile("Health", s.healthStatus, Icons.Filled.Favorite, Modifier.weight(1f))
            MetricTile("Cycles", s.cycleCount?.toString() ?: "N/A", Icons.Filled.Loop, Modifier.weight(1f),
                caption = if (s.cycleCount == null) "Not reported by this phone" else null)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricTile("Type", s.technology, Icons.Filled.Science, Modifier.weight(1f))
            MetricTile("Source", plugText(s), Icons.Filled.Memory, Modifier.weight(1f))
        }

        EstimateCards(s, est)
        HealthCard(est)
        Spacer(Modifier.height(8.dp))
    }
}

private fun statusText(s: BatterySnapshot) = when {
    s.isCharging -> "Charging"
    s.isPlugged -> "Plugged in"
    else -> "Discharging"
}

private fun plugText(s: BatterySnapshot) = when (s.plug) {
    com.ember.battery.data.PlugType.AC -> "AC"
    com.ember.battery.data.PlugType.USB -> "USB"
    com.ember.battery.data.PlugType.WIRELESS -> "Wireless"
    com.ember.battery.data.PlugType.DOCK -> "Dock"
    com.ember.battery.data.PlugType.NONE -> "Battery"
}

@Composable
private fun EstimateCards(s: BatterySnapshot, e: Estimates) {
    if (s.isPlugged) {
        SectionCard("Charging", rateSubtitle(e.charge)) {
            Line("Time to full", formatDuration(e.timeToFullMs ?: 0L))
            Line("Charge rate", e.charge.overall?.let { "%.1f %%/h".format(it) } ?: "Calibrating")
        }
    } else {
        SectionCard("Battery remaining", rateSubtitle(e.drain)) {
            Line("Overall", formatDuration(e.remainingOverallMs ?: 0L))
            Line("Screen on", formatDuration(e.remainingScreenOnMs ?: 0L))
            Line("Screen off", formatDuration(e.remainingScreenOffMs ?: 0L))
        }
        SectionCard("Battery drain", "Recent unplugged sessions") {
            Line("Overall", e.drain.overall?.let { "%.1f %%/h".format(it) } ?: "Calibrating")
            Line("Screen on", e.drain.screenOn?.let { "%.1f %%/h".format(it) } ?: "--")
            Line("Screen off", e.drain.screenOff?.let { "%.1f %%/h".format(it) } ?: "--")
        }
    }
}

private fun rateSubtitle(r: RateEstimate) = r.confidence.label +
    if (r.confidence == Confidence.COLLECTING) " — keep using your phone normally" else ""

@Composable
private fun HealthCard(e: Estimates) {
    val h = e.health
    SectionCard("Battery health", h.confidenceLabel) {
        Text(
            h.percent?.let { "%.0f%%".format(it) } ?: "--",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(8.dp))
        Line("Estimated capacity", h.capacityMah?.let { "$it mAh" } ?: "--")
        Line("Design capacity", h.designMah?.let { "$it mAh" } ?: "Unknown")
        Line("Design source", h.designSource)
        Text(
            "Estimated from your charging sessions (charge gained vs. capacity counter), not read from hardware. " +
                "Charge from a low level to at least 15% higher for a reading.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}
