package com.esf.calisthenics.core.avatar3d

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.esf.calisthenics.core.domain.body.FlatBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The two flat pictures of the body, read once and kept. */
object FlatBodies {
    private val kept = arrayOfNulls<FlatBody>(2)

    suspend fun load(context: Context, back: Boolean): FlatBody = kept[if (back) 1 else 0] ?: withContext(Dispatchers.IO) {
        val names = context.assets.open("anatomy/names.txt").use { it.reader().readText() }.lines().filter { it.isNotBlank() }
        val picture = context.assets.open("anatomy/${if (back) "back" else "front"}.png").use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false }) }!!
        val points = IntArray(picture.width * picture.height)
        picture.getPixels(points, 0, picture.width, 0, 0, picture.width, picture.height)
        FlatBody(picture.width, picture.height, points, names).also { kept[if (back) 1 else 0] = it }
    }
}

/** The body from the front or the back with a colour on each muscle. A tap calls [onMuscle] with the muscle under the finger. */
@Composable
fun MuscleMap(back: Boolean, tints: Map<String, FloatArray>, modifier: Modifier = Modifier, onMuscle: ((String?) -> Unit)? = null) {
    val context = LocalContext.current
    val picture by produceState<Pair<FlatBody, ImageBitmap>?>(null, back, tints) {
        value = runCatching {
            val body = FlatBodies.load(context, back)
            withContext(Dispatchers.Default) { body to Bitmap.createBitmap(body.paint(tints::get), body.width, body.height, Bitmap.Config.ARGB_8888).asImageBitmap() }
        }.getOrNull()
    }
    val touched by rememberUpdatedState(onMuscle)
    Box(modifier, contentAlignment = Alignment.Center) {
        // Its own shape, so that a tap lands on the muscle that is seen there.
        val shape = Modifier.aspectRatio(0.5f, matchHeightConstraintsFirst = true)
        picture?.let { (body, image) ->
            Image(
                image, contentDescription = null, contentScale = ContentScale.Fit,
                modifier = if (onMuscle == null) shape else shape.pointerInput(body) {
                    detectTapGestures { touched?.invoke(body.at(it.x / size.width, it.y / size.height)) }
                },
            )
        }
    }
}
