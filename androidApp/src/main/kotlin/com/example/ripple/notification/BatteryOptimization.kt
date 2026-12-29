package com.example.ripple.notification

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings

/** Mesh runs longer in the background if the user exempts the app from battery optimisation. */
object BatteryOptimization {
    fun isExempt(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) == true

    /** Opens the system list, where the user can exempt the app. */
    fun settingsIntent(): Intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
}
