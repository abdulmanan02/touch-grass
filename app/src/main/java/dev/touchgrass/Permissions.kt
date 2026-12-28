package dev.touchgrass

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.util.Log

object Permissions {
    val isXiaomi = listOf(Build.MANUFACTURER, Build.BRAND).any { it.lowercase() in setOf("xiaomi", "redmi", "poco") }

    fun usage(c: Context) = c.getSystemService(AppOpsManager::class.java)
        .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED
    fun overlay(c: Context) = Settings.canDrawOverlays(c)
    fun notifications(c: Context) = WatchService.killSwitchVisible(c)
    fun battery(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    /** The three without which nothing can work or be stopped. */
    fun canWatch(c: Context) = usage(c) && overlay(c) && notifications(c)

    /** MIUI has no public API for this. Null means it can't be read, so the user has to confirm. */
    @SuppressLint("PrivateApi")
    fun autostart(c: Context): Boolean? = if (!isXiaomi) true else try {
        val result = Class.forName("android.miui.AppOpsUtils")
            .getMethod("getApplicationAutoStart", Context::class.java, String::class.java).invoke(null, c, c.packageName)
        (result as Int) == AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) { null } catch (e: LinkageError) { null }

    private fun self(c: Context) = Uri.parse("package:${c.packageName}")

    fun openUsage(c: Context) = open(c, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, self(c)), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    fun openOverlay(c: Context) = open(c, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, self(c)))
    fun openNotifications(c: Context) =
        open(c, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName))
    @SuppressLint("BatteryLife") // Personal app, never on the Play Store.
    fun openBattery(c: Context) = open(c, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, self(c)))
    fun openMiuiBattery(c: Context) = open(c, Intent().setComponent(
        ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
        .putExtra("package_name", c.packageName).putExtra("package_label", "Touch Grass"))
    fun openAutostart(c: Context) = open(c, Intent().setComponent(
        ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
        Intent("miui.intent.action.OP_AUTO_START"))
    fun openAppInfo(c: Context) = open(c, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, self(c)))

    /** First one that opens wins; app info is the fallback because every phone has it. */
    private fun open(c: Context, vararg intents: Intent) {
        for (i in intents.toList() + Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, self(c))) try {
            c.startActivity(i); return
        } catch (e: ActivityNotFoundException) { Log.i("TouchGrass", "no page for $i") }
        catch (e: SecurityException) { Log.i("TouchGrass", "not allowed to open $i") }
    }
}
