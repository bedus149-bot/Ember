package com.ember.battery.ui.screens

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ember.battery.data.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class AppUse(val label: String, val ms: Long)

fun hasUsageAccess(context: Context): Boolean {
    val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = if (Build.VERSION.SDK_INT >= 29) {
        ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
    } else {
        @Suppress("DEPRECATION")
        ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
    }
    return mode == AppOpsManager.MODE_ALLOWED
}

@Composable
fun AppsScreen(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(hasUsageAccess(ctx)) }
    var days by remember { mutableStateOf(1) }
    var apps by remember { mutableStateOf<List<AppUse>>(emptyList()) }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) granted = hasUsageAccess(ctx) }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(granted, days) {
        if (!granted) return@LaunchedEffect
        apps = withContext(Dispatchers.IO) {
            val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val end = System.currentTimeMillis()
            val stats = usm.queryAndAggregateUsageStats(end - days * 86_400_000L, end)
            val pm = ctx.packageManager
            stats.values
                .filter { it.totalTimeInForeground > 60_000 && it.packageName != ctx.packageName }
                .sortedByDescending { it.totalTimeInForeground }
                .take(40)
                .map {
                    val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(it.packageName, 0)).toString() }
                        .getOrDefault(it.packageName)
                    AppUse(label, it.totalTimeInForeground)
                }
        }
    }

    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("App usage", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 8.dp))
        if (!granted) {
            Text(
                "Allow Usage Access to see which apps keep your screen on and drain the battery the most.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) {
                Text("Grant usage access")
            }
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1 to "Today", 7 to "7 days").forEach { (d, l) ->
                FilterChip(selected = days == d, onClick = { days = d }, label = { Text(l) })
            }
        }
        val max = (apps.maxOfOrNull { it.ms } ?: 1L).toFloat()
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(apps) { a ->
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(a.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(formatDuration(a.ms), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    LinearProgressIndicator(
                        progress = { a.ms / max },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
            }
        }
    }
}
