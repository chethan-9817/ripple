package com.example.ripple.ui.app

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import com.journeyapps.barcodescanner.BarcodeView
import com.journeyapps.barcodescanner.DefaultDecoderFactory

/** The QR code for [text], one text per row with # for a dark square. */
internal fun qrRows(text: String): List<String> {
    if (text.isEmpty()) return emptyList()
    val code = Encoder.encode(text, ErrorCorrectionLevel.M).matrix
    return List(code.height) { y -> String(CharArray(code.width) { x -> if (code.get(x, y).toInt() == 1) '#' else '.' }) }
}

internal class CameraAccess(val allowed: Boolean, val ask: () -> Unit)

/** Asks for the camera once when the page opens. */
@Composable
internal fun rememberCamera(): CameraAccess {
    val context = LocalContext.current
    val check = { ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED }
    var allowed by remember { mutableStateOf(check()) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val ask = rememberAskForCamera { allowed = check() }
    // The user may come back from the app's settings page.
    LifecycleResumeEffect(Unit) {
        allowed = check()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        if (!allowed && !asked) {
            asked = true
            ask()
        }
    }
    return CameraAccess(allowed, ask)
}

/** The camera picture. Each QR code it sees goes to [onCode]. */
@Composable
internal fun CameraView(onCode: (String) -> Unit) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onCode)
    val view = remember {
        BarcodeView(context).apply {
            // Unlike the default surface, a texture follows the rounded corners.
            setUseTextureView(true)
            decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE))
            decodeContinuous { latest(it.text) }
        }
    }
    LifecycleResumeEffect(view) {
        view.resume()
        onPauseOrDispose { view.pause() }
    }
    AndroidView({ view }, Modifier.fillMaxSize().clip(RoundedCornerShape(11.dp)))
}
