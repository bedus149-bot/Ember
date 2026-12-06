package com.ember.battery.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ember.battery.data.AlertStyle
import com.ember.battery.data.AodCatalog
import com.ember.battery.data.AodMainValue
import com.ember.battery.data.AodTrigger
import com.ember.battery.data.HistoryDb
import com.ember.battery.data.Prefs
import com.ember.battery.data.Settings
import com.ember.battery.data.TempUnit
import com.ember.battery.data.ThemeMode
import com.ember.battery.data.WidgetMode
import com.ember.battery.ui.components.BatteryGauge
import com.ember.battery.ui.components.SectionCard
import com.ember.battery.ui.components.SettingAction
import com.ember.battery.ui.components.SettingChoice
import com.ember.battery.ui.components.SettingSlider
import com.ember.battery.ui.components.SettingSwitch
import com.ember.battery.ui.components.clockFontFamily
import com.ember.battery.widget.EmberWidgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val prefs = remember_prefs(ctx)
    val s by prefs.settings.collectAsState(initial = Settings())
    val scope = rememberCoroutineScope()
    fun set(t: (Settings) -> Settings) { scope.launch { prefs.update(t) } }

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 8.dp))

        SectionCard("General") {
            SettingChoice("Theme", ThemeMode.entries, s.themeMode,
                { it.name.lowercase().replaceFirstChar(Char::uppercase) }, { v -> set { it.copy(themeMode = v) } },
                Icons.Filled.DarkMode)
            SettingChoice("Temperature unit", TempUnit.entries, s.tempUnit,
                { if (it == TempUnit.CELSIUS) "Celsius (°C)" else "Fahrenheit (°F)" }, { v -> set { it.copy(tempUnit = v) } },
                Icons.Filled.Thermostat)
            SettingSwitch("24-hour clock", s.use24h, { v -> set { it.copy(use24h = v) } })
            SettingSwitch("Dual-cell battery", s.dualCell, { v -> set { it.copy(dualCell = v) } },
                "Doubles the current reading on phones that report only half of it")
            SettingSlider("Design capacity (0 = auto)", s.designCapacityOverride, 0..10000, 50,
                { if (it == 0) "Auto" else "$it mAh" }) { v -> set { it.copy(designCapacityOverride = v) } }
        }

        SectionCard("Charge & discharge alerts") {
            SettingSwitch("Charge limit alert", s.chargeLimitEnabled, { v -> set { it.copy(chargeLimitEnabled = v) } },
                icon = Icons.Filled.BatteryFull)
            if (s.chargeLimitEnabled) SettingSlider("Alert at", s.chargeLimit, 50..100, 1, { "$it%" }) { v -> set { it.copy(chargeLimit = v) } }
            SettingSwitch("Discharge limit alert", s.dischargeLimitEnabled, { v -> set { it.copy(dischargeLimitEnabled = v) } },
                icon = Icons.Filled.BatteryAlert)
            if (s.dischargeLimitEnabled) SettingSlider("Alert at", s.dischargeLimit, 5..50, 1, { "$it%" }) { v -> set { it.copy(dischargeLimit = v) } }
            SettingChoice("Alert style", AlertStyle.entries, s.alertStyle,
                { if (it == AlertStyle.STANDARD) "Standard notification" else "Looping alarm until you tap Stop" },
                { v -> set { it.copy(alertStyle = v) } })
        }

        SectionCard("Notifications") {
            SettingSwitch("Charge summary", s.notifyChargeSummary, { v -> set { it.copy(notifyChargeSummary = v) } },
                "After each charge: gained %, time, rate and peak power")
            SettingSwitch("Overnight report", s.notifyOvernight, { v -> set { it.copy(notifyOvernight = v) } },
                "Battery used while the screen was off overnight")
            SettingSwitch("High temperature alert", s.notifyTemperature, { v -> set { it.copy(notifyTemperature = v) } })
            if (s.notifyTemperature) SettingSlider("Alert above", s.temperatureThresholdC, 35..50, 1, { "$it °C" }) { v -> set { it.copy(temperatureThresholdC = v) } }
            SettingSwitch("Health estimate ready", s.notifyHealthReady, { v -> set { it.copy(notifyHealthReady = v) } })
        }

        AodSection(s, ::set)

        SectionCard("Home-screen widgets") {
            Text(
                "Add Ember Compact, Overview or Dashboard from your launcher's widget picker.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SettingChoice("Widget mode", WidgetMode.entries, s.widgetMode,
                {
                    when (it) {
                        WidgetMode.SMART -> "Smart (time left / time to full)"
                        WidgetMode.TIME -> "Time"
                        WidgetMode.RATE -> "Rate"
                        WidgetMode.HEALTH -> "Health"
                    }
                },
                { v ->
                    scope.launch {
                        prefs.update { it.copy(widgetMode = v) }
                        runCatching { EmberWidgets.updateAll(ctx) }
                    }
                }, Icons.Filled.Layers)
        }

        SectionCard("Permissions & data") {
            SettingAction("Battery optimization", "Let Ember run reliably in the background", Icons.Filled.BatterySaver) {
                val pm = ctx.getSystemService(PowerManager::class.java)
                val intent = if (!pm.isIgnoringBatteryOptimizations(ctx.packageName))
                    Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
                else Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                runCatching { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            SettingAction("Clear charge history", "Deletes all recorded sessions, samples and health data") {
                scope.launch {
                    withContext(Dispatchers.IO) { HistoryDb.get(ctx).clearAll() }
                    prefs.update { it.copy(healthReadyNotified = false) }
                }
            }
        }
    }
}

@Composable
private fun remember_prefs(ctx: android.content.Context): Prefs = androidx.compose.runtime.remember { Prefs.get(ctx) }

@Composable
private fun AodSection(s: Settings, set: ((Settings) -> Settings) -> Unit) {
    val ctx = LocalContext.current
    val canOverlay = AndroidSettings.canDrawOverlays(ctx)
    SectionCard("Always-on display", "Shown on the lock screen while charging") {
        SettingSwitch("Enable always-on display", s.aodEnabled, { v -> set { it.copy(aodEnabled = v) } })
        if (!canOverlay) {
            SettingAction("Allow display over other apps", "Required for the lock-screen display") {
                runCatching {
                    ctx.startActivity(
                        Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        }
        SettingChoice("Show when", AodTrigger.entries, s.aodTrigger,
            {
                when (it) {
                    AodTrigger.CHARGING_START -> "Once when charging starts"
                    AodTrigger.LOCK_WHILE_CHARGING_ONCE -> "Once when the screen locks while charging"
                    AodTrigger.LOCK_WHILE_CHARGING_ALWAYS -> "Every time the screen locks while charging"
                }
            }, { v -> set { it.copy(aodTrigger = v) } })
        SettingChoice("Main value", AodMainValue.entries, s.aodMainValue,
            { when (it) { AodMainValue.WATTAGE -> "Wattage"; AodMainValue.CURRENT -> "Current"; AodMainValue.ESTIMATE -> "Time to full" } },
            { v -> set { it.copy(aodMainValue = v) } })
        SettingSwitch("Hide clock", s.aodHideClock, { v -> set { it.copy(aodHideClock = v) } })
        SettingSwitch("Show temperature & voltage", s.aodShowDetails, { v -> set { it.copy(aodShowDetails = v) } })
        SettingSwitch("Torch shortcut", s.aodShowTorch, { v -> set { it.copy(aodShowTorch = v) } })
        SettingSwitch("Camera shortcut", s.aodShowCamera, { v -> set { it.copy(aodShowCamera = v) } })
        SettingSwitch("Burn-in protection", s.aodBurnInProtection, { v -> set { it.copy(aodBurnInProtection = v) } },
            "Shifts the content slightly every minute")
        SettingSlider("Dim after (0 = never)", s.aodDimAfterSec, 0..300, 5, { if (it == 0) "Never" else "${it}s" }) { v -> set { it.copy(aodDimAfterSec = v) } }
        SettingSlider("Hide after (0 = never)", s.aodHideAfterSec, 0..300, 5, { if (it == 0) "Never" else "${it}s" }) { v -> set { it.copy(aodHideAfterSec = v) } }

        Text("Clock font", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp, top = 12.dp))
        Column(Modifier.padding(horizontal = 8.dp)) {
            AodCatalog.fonts.forEach { f ->
                val sel = f.id == s.aodClockFont
                Row(
                    Modifier.fillMaxWidth().clickable { set { it.copy(aodClockFont = f.id) } }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(f.label, style = TextStyle(fontFamily = clockFontFamily(f.id), fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurface))
                    if (sel) Text("Selected", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        Text("Gauge color", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp, top = 12.dp))
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AodCatalog.colors.chunked(7).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { c ->
                        val sel = c.id == s.aodColor
                        Box(
                            Modifier.size(34.dp)
                                .background(Color(c.argb), CircleShape)
                                .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                .clickable { set { it.copy(aodColor = c.id) } }
                        )
                    }
                }
            }
        }

        Text("Gauge style", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp, top = 4.dp))
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AodCatalog.styles.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { st ->
                        val sel = st.id == s.aodStyle
                        Box(
                            Modifier
                                .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                .clickable { set { it.copy(aodStyle = st.id) } }
                                .padding(6.dp)
                        ) {
                            BatteryGauge(
                                level = 70, style = st,
                                color = Color(AodCatalog.color(s.aodColor).argb),
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                size = 64.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}
