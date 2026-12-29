package com.example.ripple.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.ripple.domain.PermissionSource
import com.example.ripple.model.AppPermission
import com.example.ripple.model.PermissionItem

class AndroidPermissionSource(private val context: Context) : PermissionSource {
    override fun read(): List<PermissionItem> = buildList {
        val sdk = Build.VERSION.SDK_INT
        if (sdk >= Build.VERSION_CODES.S) {
            item(
                AppPermission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT,
            )
        }
        if (sdk >= Build.VERSION_CODES.TIRAMISU) {
            item(AppPermission.NEARBY_WIFI, Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            // Android 12 asks for both together. Discovery needs the precise one.
            item(
                AppPermission.LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            )
        }
        if (sdk >= ANDROID_17) item(AppPermission.LOCAL_NETWORK, ACCESS_LOCAL_NETWORK)
        if (sdk >= Build.VERSION_CODES.TIRAMISU) {
            item(AppPermission.NOTIFICATIONS, Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun MutableList<PermissionItem>.item(permission: AppPermission, vararg names: String) {
        val granted = names.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        add(PermissionItem(permission, granted, names.toList()))
    }

    private companion object {
        const val ANDROID_17 = 37
        const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
    }
}
