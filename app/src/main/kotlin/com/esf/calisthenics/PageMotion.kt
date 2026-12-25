package com.esf.calisthenics

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.PageWidth

/**
 * How pages move. Tabs lie side by side, in the order of the bar. A page opened from another one comes over it from the
 * right and leaves the same way. Pages slide and never fade: the 3D athlete is drawn on its own surface, which can't fade.
 */
internal object PageMotion {
    private val glide: FiniteAnimationSpec<IntOffset> = spring(dampingRatio = 0.9f, stiffness = 380f, visibilityThreshold = IntOffset(1, 1))

    /** [step] is 1 when the new page lies to the right, -1 to the left. */
    fun sideIn(step: Int): EnterTransition = slideInHorizontally(glide) { it * step }
    fun sideOut(step: Int): ExitTransition = slideOutHorizontally(glide) { -it * step }

    fun side(step: Int): ContentTransform = sideIn(step) togetherWith sideOut(step)

    val overIn: EnterTransition = slideInHorizontally(glide) { it }
    val overOut: ExitTransition = slideOutHorizontally(glide) { it }

    /** The page underneath moves a little along, so that the new one looks nearer. */
    val underIn: EnterTransition = slideInHorizontally(glide) { -it / 4 }
    val underOut: ExitTransition = slideOutHorizontally(glide) { -it / 4 }

    /** Which way from one tab to another, or null when one of the two isn't a tab. */
    fun step(tabs: List<String>, from: String?, to: String?): Int? {
        val a = tabs.indexOf(from)
        val b = tabs.indexOf(to)
        return if (a < 0 || b < 0 || a == b) null else if (b > a) 1 else -1
    }
}

/**
 * A page of the app. It has its own background, as it slides over another one. On a tablet or a phone on its side its lines
 * keep a readable width in the middle; a page that uses the whole screen in its own way says [full].
 */
internal fun NavGraphBuilder.page(route: String, full: Boolean = false, content: @Composable (NavBackStackEntry) -> Unit) = composable(route) { entry ->
    Box(Modifier.fillMaxSize().background(EsfColors.Background), contentAlignment = Alignment.TopCenter) {
        Box(if (full) Modifier.fillMaxSize() else Modifier.widthIn(max = PageWidth).fillMaxSize()) { content(entry) }
    }
}
