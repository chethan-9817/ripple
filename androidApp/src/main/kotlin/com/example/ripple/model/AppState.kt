package com.example.ripple.model

/** One line on the permission screen. Each may cover several Android permissions. */
enum class AppPermission {
    BLUETOOTH,
    NEARBY_WIFI,

    /** Needed for discovery on Android 12 and older only. */
    LOCATION,
    LOCAL_NETWORK,
    NOTIFICATIONS;

    /** Mesh can start without notifications. */
    val neededByMesh: Boolean get() = this != NOTIFICATIONS
}

data class PermissionItem(
    val permission: AppPermission,
    val granted: Boolean,
    /** Pass these to the Android permission request. */
    val androidPermissions: List<String>,
)

enum class RadioBanner { NONE, PERMISSION_REQUIRED, RADIO_OFF, UNSUPPORTED }

enum class ScanResult { VERIFIED, CONTACT_ADDED, MISMATCH, OWN_CODE, NOT_A_RIPPLE_CODE }

enum class CertificateState { NONE, VALID, RENEW_SOON, EXPIRED }
