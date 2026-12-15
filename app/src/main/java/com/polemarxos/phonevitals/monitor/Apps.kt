package com.polemarxos.phonevitals.monitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import com.polemarxos.phonevitals.data.Prefs
import java.util.concurrent.ConcurrentHashMap

/** App names and icons for package names, cached. */
object Apps {
    private val labels = ConcurrentHashMap<String, String>()
    private val icons = ConcurrentHashMap<String, Bitmap>()
    private val missing = ConcurrentHashMap.newKeySet<String>()

    fun label(ctx: Context, pkg: String): String = labels.getOrPut(pkg) {
        try {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }

    fun icon(ctx: Context, pkg: String): Bitmap? {
        icons[pkg]?.let { return it }
        if (pkg in missing) return null
        return try {
            ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).also { icons[pkg] = it }
        } catch (_: Exception) {
            missing += pkg; null
        }
    }
}

/** Starts the logger after a restart of the phone and after the app was updated. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val a = intent.action ?: return
        if (a != Intent.ACTION_BOOT_COMPLETED && a != Intent.ACTION_MY_PACKAGE_REPLACED && a != "android.intent.action.QUICKBOOT_POWERON") return
        val p = Prefs(context)
        val boot = a != Intent.ACTION_MY_PACKAGE_REPLACED
        if (p.logging && (!boot || p.startAtBoot)) LoggerService.start(context)
        if (p.overlay && Permissions.canOverlay(context) && (!boot || p.startAtBoot)) OverlayService.start(context)
    }
}
