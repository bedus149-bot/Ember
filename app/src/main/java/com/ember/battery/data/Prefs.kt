package com.ember.battery.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class TempUnit { CELSIUS, FAHRENHEIT }
enum class AlertStyle { STANDARD, ALARM }
enum class AodTrigger { CHARGING_START, LOCK_WHILE_CHARGING_ONCE, LOCK_WHILE_CHARGING_ALWAYS }
enum class AodMainValue { WATTAGE, CURRENT, ESTIMATE }
enum class WidgetMode { SMART, TIME, RATE, HEALTH }

data class Settings(
    // general
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val tempUnit: TempUnit = TempUnit.CELSIUS,
    val dualCell: Boolean = false,
    val designCapacityOverride: Int = 0,
    val use24h: Boolean = false,
    val dateFormat: String = "EEE, d MMM",
    // limit alerts
    val chargeLimitEnabled: Boolean = false,
    val chargeLimit: Int = 80,
    val dischargeLimitEnabled: Boolean = false,
    val dischargeLimit: Int = 20,
    val alertStyle: AlertStyle = AlertStyle.STANDARD,
    // insight notifications
    val notifyChargeSummary: Boolean = true,
    val notifyOvernight: Boolean = true,
    val notifyTemperature: Boolean = true,
    val temperatureThresholdC: Int = 42,
    val notifyHealthReady: Boolean = true,
    val healthReadyNotified: Boolean = false,
    // always-on display
    val aodEnabled: Boolean = false,
    val aodTrigger: AodTrigger = AodTrigger.LOCK_WHILE_CHARGING_ALWAYS,
    val aodClockFont: String = AodCatalog.fonts.first().id,
    val aodHideClock: Boolean = false,
    val aodStyle: String = AodCatalog.styles.first().id,
    val aodColor: String = AodCatalog.colors.first().id,
    val aodMainValue: AodMainValue = AodMainValue.WATTAGE,
    val aodShowTorch: Boolean = true,
    val aodShowCamera: Boolean = true,
    val aodShowDetails: Boolean = true,
    val aodDimAfterSec: Int = 30,
    val aodHideAfterSec: Int = 0,
    val aodBurnInProtection: Boolean = true,
    // widgets
    val widgetMode: WidgetMode = WidgetMode.SMART,
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ember_settings")

class Prefs(private val context: Context) {

    private object K {
        val theme = stringPreferencesKey("theme")
        val tempUnit = stringPreferencesKey("temp_unit")
        val dualCell = booleanPreferencesKey("dual_cell")
        val designCap = intPreferencesKey("design_capacity")
        val use24h = booleanPreferencesKey("use_24h")
        val dateFormat = stringPreferencesKey("date_format")
        val chargeLimitOn = booleanPreferencesKey("charge_limit_on")
        val chargeLimit = intPreferencesKey("charge_limit")
        val dischargeLimitOn = booleanPreferencesKey("discharge_limit_on")
        val dischargeLimit = intPreferencesKey("discharge_limit")
        val alertStyle = stringPreferencesKey("alert_style")
        val nSummary = booleanPreferencesKey("notify_summary")
        val nOvernight = booleanPreferencesKey("notify_overnight")
        val nTemp = booleanPreferencesKey("notify_temp")
        val tempThreshold = intPreferencesKey("temp_threshold")
        val nHealth = booleanPreferencesKey("notify_health")
        val healthNotified = booleanPreferencesKey("health_notified")
        val aodOn = booleanPreferencesKey("aod_on")
        val aodTrigger = stringPreferencesKey("aod_trigger")
        val aodFont = stringPreferencesKey("aod_font")
        val aodHideClock = booleanPreferencesKey("aod_hide_clock")
        val aodStyle = stringPreferencesKey("aod_style")
        val aodColor = stringPreferencesKey("aod_color")
        val aodMain = stringPreferencesKey("aod_main")
        val aodTorch = booleanPreferencesKey("aod_torch")
        val aodCamera = booleanPreferencesKey("aod_camera")
        val aodDetails = booleanPreferencesKey("aod_details")
        val aodDim = intPreferencesKey("aod_dim")
        val aodHide = intPreferencesKey("aod_hide")
        val aodBurnIn = booleanPreferencesKey("aod_burn_in")
        val widgetMode = stringPreferencesKey("widget_mode")
    }

    private inline fun <reified T : Enum<T>> Preferences.enum(key: Preferences.Key<String>, def: T): T =
        this[key]?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: def

    val settings: Flow<Settings> = context.dataStore.data.map { p -> readFrom(p, Settings()) }

    suspend fun current(): Settings = settings.first()

    suspend fun update(transform: (Settings) -> Settings) {
        context.dataStore.edit { p ->
            val cur = readFrom(p, Settings())
            val n = transform(cur)
            p[K.theme] = n.themeMode.name
            p[K.tempUnit] = n.tempUnit.name
            p[K.dualCell] = n.dualCell
            p[K.designCap] = n.designCapacityOverride
            p[K.use24h] = n.use24h
            p[K.dateFormat] = n.dateFormat
            p[K.chargeLimitOn] = n.chargeLimitEnabled
            p[K.chargeLimit] = n.chargeLimit
            p[K.dischargeLimitOn] = n.dischargeLimitEnabled
            p[K.dischargeLimit] = n.dischargeLimit
            p[K.alertStyle] = n.alertStyle.name
            p[K.nSummary] = n.notifyChargeSummary
            p[K.nOvernight] = n.notifyOvernight
            p[K.nTemp] = n.notifyTemperature
            p[K.tempThreshold] = n.temperatureThresholdC
            p[K.nHealth] = n.notifyHealthReady
            p[K.healthNotified] = n.healthReadyNotified
            p[K.aodOn] = n.aodEnabled
            p[K.aodTrigger] = n.aodTrigger.name
            p[K.aodFont] = n.aodClockFont
            p[K.aodHideClock] = n.aodHideClock
            p[K.aodStyle] = n.aodStyle
            p[K.aodColor] = n.aodColor
            p[K.aodMain] = n.aodMainValue.name
            p[K.aodTorch] = n.aodShowTorch
            p[K.aodCamera] = n.aodShowCamera
            p[K.aodDetails] = n.aodShowDetails
            p[K.aodDim] = n.aodDimAfterSec
            p[K.aodHide] = n.aodHideAfterSec
            p[K.aodBurnIn] = n.aodBurnInProtection
            p[K.widgetMode] = n.widgetMode.name
        }
    }

    private fun readFrom(p: Preferences, d: Settings) = Settings(
        themeMode = p.enum(K.theme, d.themeMode),
        tempUnit = p.enum(K.tempUnit, d.tempUnit),
        dualCell = p[K.dualCell] ?: d.dualCell,
        designCapacityOverride = p[K.designCap] ?: d.designCapacityOverride,
        use24h = p[K.use24h] ?: d.use24h,
        dateFormat = p[K.dateFormat] ?: d.dateFormat,
        chargeLimitEnabled = p[K.chargeLimitOn] ?: d.chargeLimitEnabled,
        chargeLimit = p[K.chargeLimit] ?: d.chargeLimit,
        dischargeLimitEnabled = p[K.dischargeLimitOn] ?: d.dischargeLimitEnabled,
        dischargeLimit = p[K.dischargeLimit] ?: d.dischargeLimit,
        alertStyle = p.enum(K.alertStyle, d.alertStyle),
        notifyChargeSummary = p[K.nSummary] ?: d.notifyChargeSummary,
        notifyOvernight = p[K.nOvernight] ?: d.notifyOvernight,
        notifyTemperature = p[K.nTemp] ?: d.notifyTemperature,
        temperatureThresholdC = p[K.tempThreshold] ?: d.temperatureThresholdC,
        notifyHealthReady = p[K.nHealth] ?: d.notifyHealthReady,
        healthReadyNotified = p[K.healthNotified] ?: d.healthReadyNotified,
        aodEnabled = p[K.aodOn] ?: d.aodEnabled,
        aodTrigger = p.enum(K.aodTrigger, d.aodTrigger),
        aodClockFont = p[K.aodFont] ?: d.aodClockFont,
        aodHideClock = p[K.aodHideClock] ?: d.aodHideClock,
        aodStyle = p[K.aodStyle] ?: d.aodStyle,
        aodColor = p[K.aodColor] ?: d.aodColor,
        aodMainValue = p.enum(K.aodMain, d.aodMainValue),
        aodShowTorch = p[K.aodTorch] ?: d.aodShowTorch,
        aodShowCamera = p[K.aodCamera] ?: d.aodShowCamera,
        aodShowDetails = p[K.aodDetails] ?: d.aodShowDetails,
        aodDimAfterSec = p[K.aodDim] ?: d.aodDimAfterSec,
        aodHideAfterSec = p[K.aodHide] ?: d.aodHideAfterSec,
        aodBurnInProtection = p[K.aodBurnIn] ?: d.aodBurnInProtection,
        widgetMode = p.enum(K.widgetMode, d.widgetMode),
    )

    companion object {
        @Volatile private var instance: Prefs? = null
        fun get(context: Context): Prefs =
            instance ?: synchronized(this) {
                instance ?: Prefs(context.applicationContext).also { instance = it }
            }
    }
}
