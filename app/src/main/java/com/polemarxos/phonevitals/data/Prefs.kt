package com.polemarxos.phonevitals.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.polemarxos.phonevitals.core.AlertConfig

class Prefs(context: Context) {
    private val sp: SharedPreferences = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun b(k: String, d: Boolean) = sp.getBoolean(k, d)
    private fun i(k: String, d: Int) = sp.getInt(k, d)
    private fun setB(k: String, v: Boolean) = sp.edit { putBoolean(k, v) }
    private fun setI(k: String, v: Int) = sp.edit { putInt(k, v) }

    /** The background logger should run. */
    var logging: Boolean get() = b("logging", true); set(v) = setB("logging", v)
    var intervalMin: Int get() = i("intervalMin", 1).coerceIn(1, 10); set(v) = setI("intervalMin", v)
    var retentionDays: Int get() = i("retentionDays", 30); set(v) = setI("retentionDays", v)
    var startAtBoot: Boolean get() = b("startAtBoot", true); set(v) = setB("startAtBoot", v)

    var alertHot: Boolean get() = b("alertHot", true); set(v) = setB("alertHot", v)
    var hotC: Int get() = i("hotC", 42); set(v) = setI("hotC", v)
    var alertChargingHot: Boolean get() = b("alertChargingHot", true); set(v) = setB("alertChargingHot", v)
    var chargingHotC: Int get() = i("chargingHotC", 40); set(v) = setI("chargingHotC", v)
    var alertTarget: Boolean get() = b("alertTarget", false); set(v) = setB("alertTarget", v)
    var targetPct: Int get() = i("targetPct", 80); set(v) = setI("targetPct", v)

    var alertAppHeat: Boolean get() = b("alertAppHeat", true); set(v) = setB("alertAppHeat", v)
    var appHeatC: Int get() = i("appHeatC", 40); set(v) = setI("appHeatC", v)
    var appHeatMin: Int get() = i("appHeatMin", 10); set(v) = setI("appHeatMin", v)

    var overlay: Boolean get() = b("overlay", true); set(v) = setB("overlay", v)
    var overlayX: Int get() = i("overlayX", 24); set(v) = setI("overlayX", v)
    var overlayY: Int get() = i("overlayY", 160); set(v) = setI("overlayY", v)
    /** What the overlay shows (keys of [com.polemarxos.phonevitals.core.OvItem]). */
    var ovItems: Set<com.polemarxos.phonevitals.core.OvItem>
        get() = com.polemarxos.phonevitals.core.OvItem.parse(sp.getString("ovItems", null))
        set(v) = sp.edit { putString("ovItems", com.polemarxos.phonevitals.core.OvItem.join(v)) }
    var ovLayout: Int get() = i("ovLayout", 0); set(v) = setI("ovLayout", v)
    var ovShortLabels: Boolean get() = b("ovShort", false); set(v) = setB("ovShort", v)
    /** 0 top left, 1 top centre, 2 top right, 3 bottom left, 4 bottom right, 5 where it was dragged ([overlayX], [overlayY]). */
    var ovPos: Int get() = i("ovPos", 5); set(v) = setI("ovPos", v)
    var ovTextColor: Int get() = i("ovText", 0xFFFFFFFF.toInt()); set(v) = setI("ovText", v)
    var ovBgColor: Int get() = i("ovBg", 0xFF101521.toInt()); set(v) = setI("ovBg", v)
    /** Background opacity, 0–100 %. */
    var ovBgAlpha: Int get() = i("ovBgAlpha", 70); set(v) = setI("ovBgAlpha", v)
    var ovTextSp: Int get() = i("ovTextSp", 11); set(v) = setI("ovTextSp", v)
    /** 0 monospace, 1 normal, 2 bold. */
    var ovFont: Int get() = i("ovFont", 0); set(v) = setI("ovFont", v)
    var ovRefreshSec: Int get() = i("ovRefresh", 2).coerceIn(1, 10); set(v) = setI("ovRefresh", v)
    /** Text turns yellow/red when the battery gets hot. */
    var ovWarn: Boolean get() = b("ovWarn", true); set(v) = setB("ovWarn", v)
    /** Taps go through the overlay to the app below (it can't be dragged then). */
    var ovTouchThrough: Boolean get() = b("ovThrough", false); set(v) = setB("ovThrough", v)
    /** Hide the overlay while PhoneVitals itself is open (the Overlay tab has a preview). */
    var ovHideInApp: Boolean get() = b("ovHideInApp", true); set(v) = setB("ovHideInApp", v)

    fun resetOverlayStyle() = sp.edit {
        listOf("ovItems", "ovLayout", "ovShort", "ovPos", "ovText", "ovBg", "ovBgAlpha", "ovTextSp", "ovFont", "ovRefresh", "ovWarn", "ovThrough", "ovHideInApp").forEach { remove(it) }
    }

    /** Battery cells in series that Android reports as one (some Xiaomi phones): voltage, and so watts, × this. */
    var cells: Int get() = i("cells", 1).coerceIn(1, 2); set(v) = setI("cells", v)
    /** Unit of the phone's current: 0 = not known yet, 1 = µA, 2 = mA (learned from readings, or set by hand). */
    var currentUnit: Int get() = i("currentUnit", 0); set(v) = setI("currentUnit", v)
    /** The unit was chosen by hand in Settings (never changed by detection). */
    var currentUnitManual: Boolean get() = b("currentUnitManual", false); set(v) = setB("currentUnitManual", v)

    /** Extra notification refresh while the screen is on, in seconds; 0 = only with each reading. */
    var notifRefreshSec: Int get() = i("notifRefreshSec", 10); set(v) = setI("notifRefreshSec", v)

    /** Logging notification: 0 = shown, 1 = minimized (no status-bar icon), 2 = hidden (Android 13+). */
    var notifMode: Int get() = i("notifMode", 0).let { if (it == 2 && android.os.Build.VERSION.SDK_INT < 33) 1 else it }; set(v) = setI("notifMode", v)

    /** Upload benchmark results to the Agora server (anonymous). */
    var shareBench: Boolean get() = b("shareBench", true); set(v) = setB("shareBench", v)
    /** Random id of this install for the online ranking (made once, not tied to the phone or the person). */
    var benchId: String get() = sp.getString("benchId", "") ?: ""; set(v) = sp.edit { putString("benchId", v) }
    /** Start times of results already uploaded. */
    var benchUploaded: Set<String> get() = sp.getStringSet("benchUploaded", emptySet()) ?: emptySet(); set(v) = sp.edit { putStringSet("benchUploaded", v) }

    var checkUpdates: Boolean get() = b("checkUpdates", true); set(v) = setB("checkUpdates", v)
    /** The battery's capacity as last measured from charging (mAh); 0 = not measured yet. */
    var capacityEst: Int get() = i("capacityEst", 0); set(v) = setI("capacityEst", v)
    /** Battery design capacity typed by the user; 0 = use the value Android knows. */
    var designMah: Int get() = i("designMah", 0); set(v) = setI("designMah", v)
    /** The user said the HyperOS/MIUI autostart and battery steps are done. */
    var setupDismissed: Boolean get() = b("setupDismissed", false); set(v) = setB("setupDismissed", v)

    /** Thermal zone type used for the CPU / GPU temperature; "" = automatic. */
    var cpuSensor: String get() = sp.getString("cpuSensor", "") ?: ""; set(v) = sp.edit { putString("cpuSensor", v) }
    var gpuSensor: String get() = sp.getString("gpuSensor", "") ?: ""; set(v) = sp.edit { putString("gpuSensor", v) }

    val alertConfig get() = AlertConfig(alertHot, hotC.toFloat(), alertChargingHot, chargingHotC.toFloat(), alertTarget, targetPct)
}
