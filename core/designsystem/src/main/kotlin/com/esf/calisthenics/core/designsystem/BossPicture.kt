package com.esf.calisthenics.core.designsystem

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.esf.calisthenics.core.domain.story.Boss
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The colour of the room of an opponent: it fills the place of the picture until that is read. */
val Boss.glow: Color
    get() = when (this) {
        Boss.WARDEN -> Color(0xFFE09A3E)
        Boss.COLOSSUS -> Color(0xFF4CC9C9)
        Boss.RUNNER -> Color(0xFFFF7A33)
        Boss.KEEPER -> Color(0xFF93A7F5)
    }

private val Boss.file: Int
    get() = when (this) {
        Boss.WARDEN -> R.drawable.gate_warden
        Boss.COLOSSUS -> R.drawable.gate_colossus
        Boss.RUNNER -> R.drawable.gate_runner
        Boss.KEEPER -> R.drawable.gate_keeper
    }

/** What the picture shows, for a screen reader. */
val Boss.seen: String
    get() = when (this) {
        Boss.WARDEN -> "A giant of cracked stone in an iron helm pushes two iron doors apart, a round vault behind it"
        Boss.COLOSSUS -> "A dark giant with a bronze mask and a crown of fins stands in green water below a stair"
        Boss.RUNNER -> "A runner of burning coal falls to ash as it runs through a hall of fire"
        Boss.KEEPER -> "A tall robe with a lantern in its hood holds two heavy chains in a blue tower"
    }

/**
 * The picture of an opponent, filling its place. Read in the background and only as large as it is shown, so the page stays
 * smooth. [met] false: still in the dark, without colour.
 */
@Composable
fun BossPicture(boss: Boss, modifier: Modifier = Modifier, met: Boolean = true) {
    BoxWithConstraints(modifier.background(Color(0xFF0B0D14)).semantics { contentDescription = if (met) boss.seen else "${boss.title}, still in the dark" }) {
        val context = LocalContext.current
        val need = maxOf(constraints.maxWidth, constraints.maxHeight.takeIf { constraints.hasBoundedHeight } ?: 0)
        val picture by produceState<ImageBitmap?>(null, boss, need) {
            value = withContext(Dispatchers.IO) {
                // A phone without memory for it keeps the dark place: the words around it say it all.
                runCatching {
                    val o = BitmapFactory.Options().apply { inScaled = false; inSampleSize = if (need in 1..SIZE / 2) (SIZE / need).takeHighestOneBit() else 1 }
                    BitmapFactory.decodeResource(context.resources, boss.file, o)?.asImageBitmap()
                }.getOrNull()
            }
        }
        picture?.let {
            Image(
                it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -0.3f), // a wide place keeps the head
                colorFilter = if (met) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f); for (i in 0..2) for (j in 0..2) this[i, j] *= 0.34f }),
            )
        } ?: Box(Modifier.fillMaxSize().background(boss.glow.copy(alpha = 0.10f)))
    }
}

/** The side of the pictures, in pixels. */
private const val SIZE = 1080
