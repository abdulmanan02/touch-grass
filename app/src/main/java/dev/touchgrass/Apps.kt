package dev.touchgrass

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.telecom.TelecomManager
import dev.touchgrass.logic.SafetyRules

data class InstalledApp(val pkg: String, val label: String)

object Apps {
    fun isInstalled(c: Context, pkg: String) = c.packageManager.getLaunchIntentForPackage(pkg) != null

    fun label(c: Context, pkg: String): String = try {
        c.packageManager.getApplicationInfo(pkg, 0).loadLabel(c.packageManager).toString()
    } catch (_: PackageManager.NameNotFoundException) { pkg }

    /** This phone's own dialer, settings and home screen, whatever they're called. */
    fun protectedPackages(c: Context): Set<String> {
        val pm = c.packageManager
        fun handlers(i: Intent) = pm.queryIntentActivities(i, 0).map { it.activityInfo.packageName }
        return (handlers(Intent(Settings.ACTION_SETTINGS)) +
            listOfNotNull(pm.resolveActivity(Intent(Intent.ACTION_DIAL), 0)?.activityInfo?.packageName) +
            handlers(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)) +
            listOfNotNull(c.getSystemService(TelecomManager::class.java)?.defaultDialerPackage) +
            c.packageName).toSet()
    }

    /** Everything launchable that is allowed to be covered. */
    fun choosable(c: Context): List<InstalledApp> {
        val pm = c.packageManager; val blocked = protectedPackages(c)
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .distinctBy { it.activityInfo.packageName }
            .filterNot { SafetyRules.isProtected(it.activityInfo.packageName, blocked) }
            .map { InstalledApp(it.activityInfo.packageName, it.activityInfo.applicationInfo.loadLabel(pm).toString()) }
            .sortedBy { it.label.lowercase() }
    }
}
