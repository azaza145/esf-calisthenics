package com.esf.calisthenics.core.designsystem

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

/** The phone's own camera app, writing straight into the app's private folder. [seconds] null = no limit. */
private class CaptureVideo(private val seconds: Int?) : ActivityResultContract<Uri, Boolean>() {
    override fun createIntent(context: Context, input: Uri) = Intent(MediaStore.ACTION_VIDEO_CAPTURE)
        .putExtra(MediaStore.EXTRA_OUTPUT, input)
        .putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 1)
        .apply { if (seconds != null) putExtra(MediaStore.EXTRA_DURATION_LIMIT, seconds) }
        .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)

    override fun parseResult(resultCode: Int, intent: Intent?) = resultCode == Activity.RESULT_OK
}

/**
 * Returns a function that records a video into a file. Because the app declares the camera permission, Android refuses
 * to open even the phone's own camera app until that permission is granted, so it is asked for first.
 * The file is remembered while the camera app is open, also if Android closes this app in the meantime.
 * [onDone] gets the file, or null with a message to show.
 */
@Composable
fun rememberVideoCapture(seconds: Int?, onDone: (File?, String?) -> Unit): (File) -> Unit {
    val context = LocalContext.current
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(CaptureVideo(seconds)) { ok ->
        val file = pending?.let(::File)
        pending = null
        if (ok && file != null && file.length() > 0) onDone(file, null) else onDone(null, "No video saved. Try again.")
    }
    fun open(path: String) {
        val file = File(path)
        file.parentFile?.mkdirs()
        try {
            camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
        } catch (e: ActivityNotFoundException) {
            onDone(null, "No camera app on this phone.")
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pending?.let(::open)
        else onDone(null, "Recording needs the camera permission. You can allow it in the phone's settings, under Apps.")
    }
    return { file ->
        pending = file.absolutePath
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) open(file.absolutePath)
        else permission.launch(Manifest.permission.CAMERA)
    }
}
