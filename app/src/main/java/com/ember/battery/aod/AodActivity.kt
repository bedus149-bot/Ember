package com.ember.battery.aod

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ember.battery.data.AodMainValue
import com.ember.battery.data.AodCatalog
import com.ember.battery.data.BatteryRepo
import com.ember.battery.data.Prefs
import com.ember.battery.data.Settings
import com.ember.battery.data.formatDuration
import com.ember.battery.ui.components.BatteryGauge
import com.ember.battery.ui.components.clockFontFamily
import com.ember.battery.ui.theme.EmberTheme
import com.ember.battery.data.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Shared AOD flags. */
object AodState {
    @Volatile var visible = false
    @Volatile var suppressUntilUnlock = false
    val closeRequested = MutableStateFlow(false)
}

class AodActivity : ComponentActivity() {

    private var torchOn = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true)
        if (android.os.Build.VERSION.SDK_INT >= 27) setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        AodState.visible = true
        setContent {
            EmberTheme(ThemeMode.DARK) {
                val settings by Prefs.get(this).settings.collectAsState(initial = Settings())
                val closing by AodState.closeRequested.collectAsState()
                LaunchedEffect(closing) { if (closing) finishAndRemoveTask() }
                AodScreen(
                    settings = settings,
                    onTorch = ::toggleTorch,
                    onCamera = ::openCamera,
                    onDismiss = {
                        AodState.suppressUntilUnlock = true
                        runCatching { (getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager).requestDismissKeyguard(this@AodActivity, null) }
                        finishAndRemoveTask()
                    },
                )
            }
        }
    }

    private fun toggleTorch() {
        runCatching {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull() ?: return
            torchOn = !torchOn
            cm.setTorchMode(id, torchOn)
        }
    }

    private fun openCamera() {
        runCatching {
            startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            runCatching { startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        finishAndRemoveTask()
    }

    override fun onDestroy() {
        if (torchOn) toggleTorch()
        AodState.visible = false
        super.onDestroy()
    }
}

@Composable
private fun AodScreen(settings: Settings, onTorch: () -> Unit, onCamera: () -> Unit, onDismiss: () -> Unit) {
    val snap by BatteryRepo.snapshot.collectAsState()
    val est by BatteryRepo.estimates.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val openedAt = remember { System.currentTimeMillis() }
    var lastTouch by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var shift by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = System.currentTimeMillis()
            if (settings.aodBurnInProtection && (now / 1000) % 60L == 0L) shift = (shift + 1) % 4
        }
    }

    val idle = (now - lastTouch) / 1000
    val hidden = settings.aodHideAfterSec > 0 && idle >= settings.aodHideAfterSec
    val dimmed = settings.aodDimAfterSec > 0 && idle >= settings.aodDimAfterSec
    val alpha = when { hidden -> 0f; dimmed -> 0.35f; else -> 1f }

    val style = AodCatalog.style(settings.aodStyle)
    val color = Color(AodCatalog.color(settings.aodColor).argb)
    val font: FontFamily = clockFontFamily(settings.aodClockFont)
    val offsets = listOf(0 to 0, 10 to 6, -10 to 12, 6 to -8)
    val (dx, dy) = offsets[shift]

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {
                val t = System.currentTimeMillis()
                if (t - openedAt < 2000) return@clickable
                if (hidden || dimmed) lastTouch = t else onDismiss()
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.offset(dx.dp, dy.dp).alpha(alpha),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (!settings.aodHideClock) {
                val timeFmt = SimpleDateFormat(if (settings.use24h) "HH:mm" else "h:mm", Locale.getDefault())
                Text(
                    timeFmt.format(Date(now)),
                    style = TextStyle(fontFamily = font, fontSize = 72.sp, color = Color.White, textAlign = TextAlign.Center),
                )
                val dateText = runCatching { SimpleDateFormat(settings.dateFormat, Locale.getDefault()).format(Date(now)) }
                    .getOrDefault("")
                Text(dateText, style = TextStyle(fontSize = 16.sp, color = Color(0xFFB0B0B0)))
                Spacer(Modifier.height(28.dp))
            }

            val s = snap
            val main = when (settings.aodMainValue) {
                AodMainValue.WATTAGE -> s?.let { "%.1f W".format(kotlin.math.abs(it.wattage)) } ?: "--"
                AodMainValue.CURRENT -> s?.let { "${kotlin.math.abs(it.currentMa)} mA" } ?: "--"
                AodMainValue.ESTIMATE -> formatDuration(est.timeToFullMs ?: 0L)
            }
            BatteryGauge(
                level = s?.level ?: 0,
                style = style,
                color = color,
                trackColor = Color(0xFF2A2A2A),
                size = 240.dp,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${s?.level ?: 0}%", style = TextStyle(fontFamily = font, fontSize = 52.sp, color = Color.White))
                    Text(main, style = TextStyle(fontSize = 20.sp, color = color))
                }
            }

            if (settings.aodShowDetails && s != null) {
                Spacer(Modifier.height(20.dp))
                Text(
                    "%.1f°C  ·  %.2f V".format(s.temperatureC, s.voltageMv / 1000f),
                    style = TextStyle(fontSize = 14.sp, color = Color(0xFF9A9A9A)),
                )
            }
        }

        if (settings.aodShowTorch || settings.aodShowCamera) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp).alpha(alpha),
                horizontalArrangement = Arrangement.spacedBy(48.dp),
            ) {
                if (settings.aodShowTorch) ShortcutButton({ onTorch() }) {
                    Icon(Icons.Filled.FlashlightOn, "Torch", tint = Color.White)
                }
                if (settings.aodShowCamera) ShortcutButton({ onCamera() }) {
                    Icon(Icons.Filled.CameraAlt, "Camera", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun ShortcutButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(56.dp).background(Color(0xFF1F1F1F), CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}
