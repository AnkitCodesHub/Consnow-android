package com.Consnow.core.permissions

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.Consnow.core.datastore.PrefsFlagStore

/**
 * What the app needs from Android, and whether it has it. No UI here, so the nav host and
 * MainActivity can ask the same questions.
 */
object AppPermissions {
    private const val PRIMED_KEY = "permissions_primed"

    /** The priming screen was finished or skipped once on this phone. */
    fun isPrimed(context: Context) = PrefsFlagStore(context, PRIMED_KEY).isSet()
    fun markPrimed(context: Context) = PrefsFlagStore(context, PRIMED_KEY).set()

    fun activityGranted(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    fun notificationsGranted(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun batteryUnrestricted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun allGranted(context: Context) = activityGranted(context) && notificationsGranted(context) && batteryUnrestricted(context)

    /** Runtime permissions still missing, in the order Home asks for them. */
    fun missingRuntime(context: Context): List<String> = buildList {
        if (!activityGranted(context)) add(Manifest.permission.ACTIVITY_RECOGNITION)
        if (!notificationsGranted(context)) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    @SuppressLint("BatteryLife") // Consnow must keep counting steps and reporting status in the background
    fun batteryIntent(context: Context) =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).setData(Uri.parse("package:${context.packageName}"))
}
