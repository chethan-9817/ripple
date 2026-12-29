package com.example.ripple.ui.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ripple.model.AppPermission
import com.example.ripple.model.PermissionItem
import com.example.ripple.ui.name.NameAction
import com.example.ripple.ui.name.NameViewModel
import com.example.ripple.ui.permissions.PermissionsAction
import com.example.ripple.ui.permissions.PermissionsViewModel
import com.example.ripple.ui.screens.LoginScreen
import com.example.ripple.ui.screens.NameScreen
import com.example.ripple.ui.screens.PermissionsScreen
import com.example.ripple.ui.signin.SignInAction
import com.example.ripple.ui.signin.SignInError
import com.example.ripple.ui.signin.SignInViewModel

@Composable
internal fun SignInPage() {
    val model = koinViewModel<SignInViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalActivity.current ?: LocalContext.current
    val note = when (state.error) {
        null -> "ONE ACCOUNT  /  NO PASSWORD NEEDED"
        SignInError.OFFLINE -> "OFFLINE  /  CONNECT AND TRY AGAIN"
        SignInError.REJECTED -> "SIGN-IN REFUSED  /  TRY AGAIN"
        SignInError.UNAVAILABLE -> "SIGN-IN IS NOT AVAILABLE YET"
        SignInError.FAILED -> "SIGN-IN FAILED  /  TRY AGAIN"
    }
    val button = if (state.loading) "Signing in…" else "Continue with Google  →"
    LoginScreen(button, note, bad = state.error != null, enabled = !state.loading) { model.onAction(SignInAction.SignIn(context)) }
}

@Composable
internal fun NamePage() {
    val model = koinViewModel<NameViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    NameScreen(
        state.name, { model.onAction(NameAction.NameChanged(it)) }, "You can change it later in Profile.", state.canContinue, null,
    ) { model.onAction(NameAction.Save) }
}

@Composable
internal fun PermissionsPage() {
    val model = koinViewModel<PermissionsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        model.onAction(PermissionsAction.Refresh)
        model.onAction(PermissionsAction.Continue)
    }
    PermissionsScreen(
        state.items.map(::permissionRow), null, { model.onAction(PermissionsAction.Continue) },
    ) {
        val missing = state.items.missing()
        if (missing.isEmpty()) model.onAction(PermissionsAction.Continue) else launcher.launch(missing)
    }
}

private fun permissionRow(item: PermissionItem): Triple<String, String, String> = when (item.permission) {
    AppPermission.BLUETOOTH -> Triple("⌁", "Bluetooth", "Connect to compatible devices nearby.")
    AppPermission.NEARBY_WIFI -> Triple("◎", "Nearby devices", "Find people over Wi-Fi too.")
    AppPermission.LOCATION -> Triple("◎", "Location", "Enable nearby discovery on this device.")
    AppPermission.LOCAL_NETWORK -> Triple("◉", "Local network", "Reach devices on the same network.")
    AppPermission.NOTIFICATIONS -> Triple("✦", "Notifications", "Know when a message arrives.")
}

private fun List<PermissionItem>.missing(): Array<String> =
    filterNot { it.granted }.flatMap { it.androidPermissions }.toTypedArray()

/** Asks for the permissions the mesh still needs. */
@Composable
internal fun rememberAskForMesh(): () -> Unit {
    val model = koinViewModel<PermissionsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val ask = rememberAsk { model.onAction(PermissionsAction.Refresh) }
    return { ask(state.items.filter { it.permission.neededByMesh }.missing()) }
}

@Composable
internal fun rememberAskForCamera(onAnswer: () -> Unit): () -> Unit {
    val ask = rememberAsk(onAnswer)
    return { ask(arrayOf(Manifest.permission.CAMERA)) }
}

/**
 * Asks for permissions. Android stops showing its question after two refusals, and then this opens the app's
 * settings page. "May explain" being false both before and after a refusal means no question was shown.
 */
@Composable
private fun rememberAsk(onAnswer: () -> Unit): (Array<String>) -> Unit {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var couldExplain by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        val refused = answers.filterValues { !it }.keys
        if (refused.isNotEmpty() && !couldExplain && !activity.canExplain(refused)) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        }
        onAnswer()
    }
    return { permissions ->
        couldExplain = activity.canExplain(permissions.toList())
        if (permissions.isEmpty()) onAnswer() else launcher.launch(permissions)
    }
}

private fun Activity?.canExplain(permissions: Collection<String>): Boolean =
    this != null && permissions.any { shouldShowRequestPermissionRationale(it) }
