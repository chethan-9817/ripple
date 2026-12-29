package com.example.ripple

import com.example.ripple.domain.EnrollmentResult
import com.example.ripple.model.AppPermission
import com.example.ripple.model.CertificateState
import com.example.ripple.model.PermissionItem
import com.example.ripple.model.RadioBanner
import com.example.ripple.service.BackendException
import com.example.ripple.service.RadioState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class AccountTest {
    private val day = 24 * HOUR

    @Test
    fun enrollingSavesTheProfileWithoutAName() = runTest {
        val app = TestApp(this)
        assertEquals(CertificateState.NONE, app.enrollment.certificate.first())
        assertEquals(EnrollmentResult.SUCCESS, app.enrollment.enroll("token", "Google Name"))
        assertEquals(ME, app.profile.current()?.peerId)
        assertEquals("", app.profile.current()?.displayName)
        assertEquals("Google Name", app.enrollment.suggestedName)
        assertEquals(CertificateState.VALID, app.enrollment.certificate.first())
    }

    @Test
    fun failedEnrollmentSavesNothing() = runTest {
        val app = TestApp(this)
        app.backend.failure = BackendException.Reason.OFFLINE
        assertEquals(EnrollmentResult.OFFLINE, app.enrollment.enroll("token", null))
        assertNull(app.profile.current())
    }

    @Test
    fun certificateRenewsInItsLastWeek() = runTest {
        val app = TestApp(this)
        app.enrollment.enroll("token", null)
        app.enrollment.renewIfNeeded()
        assertEquals(0, app.backend.renewals)

        app.skew = 24 * day
        app.enrollment.renewIfNeeded()
        assertEquals(1, app.backend.renewals)
        assertEquals(CertificateState.VALID, app.enrollment.certificate.first())
    }

    @Test
    fun expiredCertificateIsShownUntilOnlineAgain() = runTest {
        val app = TestApp(this)
        app.enrollment.enroll("token", null)
        app.skew = 31 * day
        app.backend.failure = BackendException.Reason.OFFLINE
        app.enrollment.renewIfNeeded()
        assertEquals(CertificateState.EXPIRED, app.enrollment.certificate.first())

        app.backend.failure = null
        app.enrollment.renewIfNeeded()
        assertEquals(CertificateState.VALID, app.enrollment.certificate.first())
    }

    @Test
    fun meshStartsOnlyWithPermissionAndAnOpenApp() = runTest {
        val app = TestApp(this)
        app.permissionItems = listOf(
            PermissionItem(AppPermission.BLUETOOTH, false, emptyList()),
            PermissionItem(AppPermission.NOTIFICATIONS, false, emptyList()),
        )
        app.permissions.refresh()
        app.start()
        app.meshController.start()
        app.visibility.setForeground(true)
        app.settle()
        assertFalse(app.mesh.started)
        assertEquals(RadioBanner.PERMISSION_REQUIRED, app.meshController.banner.first())

        app.permissionItems = app.permissionItems.map { it.copy(granted = it.permission == AppPermission.BLUETOOTH) }
        app.permissions.refresh()
        app.settle()
        assertTrue(app.mesh.started)
        assertEquals(RadioBanner.NONE, app.meshController.banner.first())
        app.mesh.radioState.value = RadioState.RadioOff
        assertEquals(RadioBanner.RADIO_OFF, app.meshController.banner.first())
    }
}
