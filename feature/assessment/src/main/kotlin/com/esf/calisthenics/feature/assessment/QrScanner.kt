package com.esf.calisthenics.feature.assessment

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.esf.calisthenics.core.designsystem.EsfColors
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.Executors

/** The camera, looking for a QR code. The pictures are read on the phone and forgotten. [onText] comes once for each new code. */
@Composable
fun QrScanner(modifier: Modifier, onText: (String) -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    if (!granted) {
        Text("The camera reads the code on this phone. Nothing is saved or sent.", color = EsfColors.TextMuted)
        Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Allow camera") }
        return
    }
    val owner = LocalLifecycleOwner.current
    val give by rememberUpdatedState(onText)
    var error by remember { mutableStateOf<String?>(null) }
    val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    DisposableEffect(Unit) {
        val executor = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var frames: ImageAnalysis? = null
        var gone = false
        future.addListener({
            if (!gone) runCatching {
                val p = future.get(); provider = p
                val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                // A result has over a hundred little squares in a row: the usual 640 × 480 is too coarse to tell them apart.
                val sharp = ResolutionSelector.Builder().setResolutionStrategy(ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()
                val analysis = ImageAnalysis.Builder().setResolutionSelector(sharp).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                frames = analysis
                val reader = QRCodeReader()
                var last: String? = null
                analysis.setAnalyzer(executor) { proxy ->
                    val text = proxy.use { reader.read(it) }
                    if (text != null && text != last) { last = text; main.execute { if (!gone) give(text) } }
                }
                val selector = if (p.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                p.unbindAll()
                p.bindToLifecycle(owner, selector, preview, analysis)
            }.onFailure { error = "Camera unavailable: ${it.message}" }
        }, main)
        onDispose { gone = true; frames?.clearAnalyzer(); provider?.unbindAll(); executor.shutdown() }
    }
    AndroidView({ view }, modifier)
    error?.let { Text(it, color = EsfColors.Loss) }
}

/** The text of the QR code in the brightness of this picture, whichever way up it is. */
private fun QRCodeReader.read(proxy: ImageProxy): String? = runCatching {
    val plane = proxy.planes[0]
    val bytes = ByteArray(plane.buffer.remaining()).also { plane.buffer.get(it) }
    decodeQr(bytes, plane.rowStride, proxy.width, proxy.height)
}.getOrNull()

/** Throws when there is no code. The last row can be shorter than [stride]. */
internal fun QRCodeReader.decodeQr(brightness: ByteArray, stride: Int, width: Int, height: Int): String {
    val whole = if (brightness.size >= stride * height) brightness else brightness.copyOf(stride * height)
    val source = PlanarYUVLuminanceSource(whole, stride, height, 0, 0, width, height, false)
    return decode(BinaryBitmap(HybridBinarizer(source)), mapOf(DecodeHintType.TRY_HARDER to true)).text
}
