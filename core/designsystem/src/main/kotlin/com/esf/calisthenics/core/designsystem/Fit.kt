package com.esf.calisthenics.core.designsystem

import android.os.Build
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp

/** Lines and buttons wider than this are hard to read and to reach, on a tablet or a phone on its side. */
val PageWidth = 640.dp

/**
 * [share] of the height of the screen, never under [min] or over [max]. For pictures: they leave room for the button under
 * them on a small phone or one on its side, and use the space of a big one.
 */
@Composable
fun shareOfHeight(share: Float, min: Dp, max: Dp): Dp = (LocalConfiguration.current.screenHeightDp * share).dp.coerceIn(min, max)

/** One line that gets smaller until it fits its place: a number or a word cut in two reads wrong ("12" for 1200). */
@Composable
fun LineText(
    text: String, modifier: Modifier = Modifier, fontSize: TextUnit, color: Color = Color.Unspecified, fontWeight: FontWeight? = null,
    style: TextStyle = LocalTextStyle.current,
) {
    var scale by remember(text, LocalDensity.current, LocalConfiguration.current) { mutableFloatStateOf(1f) }
    Text(
        text, modifier, fontSize = fontSize * scale, color = color, fontWeight = fontWeight, style = style, maxLines = 1, softWrap = false,
        onTextLayout = { if (it.hasVisualOverflow && scale > 0.5f) scale *= 0.92f },
    )
}

/** Room for one thing beside another: false on a narrow phone, sooner with large text. */
@Composable
fun isNarrow(): Boolean = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 300

/**
 * Closes the keyboard and leaves the text box. Before Android 9, Android gives a focus that is cleared back to the first
 * text box at once, and the keyboard with it, so there the keyboard is only hidden.
 */
@Composable
fun closeKeyboard(): () -> Unit {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    return {
        keyboard?.hide()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) focus.clearFocus()
    }
}
