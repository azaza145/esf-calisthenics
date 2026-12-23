package com.esf.calisthenics.hub

import android.content.Context
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/**
 * 9:16 share clip (Reels / Shorts / TikTok): the story card becomes a 5-second MP4 with a slow
 * "push-in" zoom, encoded on the phone by Media3 Transformer (hardware H.264).
 */
@UnstableApi
object ShareClip {
    suspend fun make(context: Context, storyPng: File): Uri? = withContext(Dispatchers.Main) {
        val out = File(File(context.cacheDir, "share").apply { mkdirs() }, "esf_story.mp4").apply { delete() }
        val zoom = MatrixTransformation { us ->
            val s = 1f + 0.08f * (us / 5_000_000f).coerceIn(0f, 1f)
            Matrix().apply { postScale(s, s) }
        }
        val item = EditedMediaItem.Builder(MediaItem.Builder().setUri(Uri.fromFile(storyPng)).setImageDurationMs(5_000).build())
            .setFrameRate(30)
            .setEffects(Effects(emptyList(), listOf(zoom, Presentation.createForWidthAndHeight(1080, 1920, Presentation.LAYOUT_SCALE_TO_FIT))))
            .build()
        val ok = suspendCancellableCoroutine { c ->
            val t = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, result: ExportResult) { if (c.isActive) c.resume(true) }
                    override fun onError(composition: Composition, result: ExportResult, e: ExportException) {
                        android.util.Log.w("ShareClip", "Export failed", e)
                        if (c.isActive) c.resume(false)
                    }
                })
                .build()
            c.invokeOnCancellation { t.cancel() }
            t.start(item, out.absolutePath)
        }
        if (ok && out.length() > 0) FileProvider.getUriForFile(context, context.packageName + ".fileprovider", out) else null
    }
}
