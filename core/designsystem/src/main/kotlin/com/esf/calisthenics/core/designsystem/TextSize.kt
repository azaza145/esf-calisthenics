package com.esf.calisthenics.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * [size] in sp that stops growing at [maxScale] when the phone is set to very large text. Only for labels with a fixed
 * place, such as tabs, where bigger letters would be cut off. Everything that can wrap or scroll keeps the full size.
 */
@Composable
fun cappedSp(size: Float, maxScale: Float = 1.25f): TextUnit {
    val scale = LocalDensity.current.fontScale
    return (if (scale > maxScale) size * maxScale / scale else size).sp
}
