package com.ember.battery

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.ember.battery.data.Prefs
import com.ember.battery.data.Settings
import com.ember.battery.service.MonitorService
import com.ember.battery.ui.screens.AppsScreen
import com.ember.battery.ui.screens.ChartsScreen
import com.ember.battery.ui.screens.HistoryScreen
import com.ember.battery.ui.screens.HomeScreen
import com.ember.battery.ui.screens.SettingsScreen
import com.ember.battery.ui.theme.EmberTheme

private enum class Tab(val title: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.BatteryChargingFull),
    CHARTS("Live", Icons.Filled.BarChart),
    HISTORY("History", Icons.Filled.Timeline),
    APPS("Apps", Icons.Filled.Apps),
    SETTINGS("Settings", Icons.Filled.Settings),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        MonitorService.start(this)
        setContent {
            val settings by Prefs.get(this).settings.collectAsState(initial = Settings())
            EmberTheme(settings.themeMode) { EmberRoot() }
        }
    }

    override fun onStart() {
        super.onStart()
        MonitorService.start(this)
    }
}

@Composable
private fun EmberRoot() {
    var tab by rememberSaveable { mutableIntStateOf(0) }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(t.icon, t.title) },
                        label = { Text(t.title) },
                    )
                }
            }
        },
    ) { padding ->
        val m = Modifier.padding(padding)
        when (Tab.entries[tab]) {
            Tab.HOME -> HomeScreen(m)
            Tab.CHARTS -> ChartsScreen(m)
            Tab.HISTORY -> HistoryScreen(m)
            Tab.APPS -> AppsScreen(m)
            Tab.SETTINGS -> SettingsScreen(m)
        }
    }
}
