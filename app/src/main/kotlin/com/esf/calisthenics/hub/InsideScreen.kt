package com.esf.calisthenics.hub

import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.esf.calisthenics.core.designsystem.EsfCard
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.InsideArt
import com.esf.calisthenics.core.designsystem.LineText
import com.esf.calisthenics.core.designsystem.LocalReducedMotion
import com.esf.calisthenics.core.designsystem.isNarrow
import com.esf.calisthenics.core.designsystem.shareOfHeight
import com.esf.calisthenics.core.domain.body.InsideBody
import com.esf.calisthenics.core.domain.body.InsideDepth
import com.esf.calisthenics.core.domain.body.InsideLayer
import kotlinx.coroutines.launch
import kotlin.math.abs

private val Dark = Color(0xFF07090F)

/** From the skin to the cell: what training usually changes at five depths, next to the athlete's own weeks. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun InsidePage(layers: List<InsideLayer>, start: Int = 0, onBack: () -> Unit) {
    if (layers.isEmpty()) return
    val pager = rememberPagerState(start) { layers.size }
    val still = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val picture = remember { BringIntoViewRequester() }
    fun go(to: Int) { scope.launch { picture.bringIntoView(); if (still) pager.scrollToPage(to) else pager.animateScrollToPage(to, animationSpec = tween(650)) } }
    // Never taller than wide: the whole width of the picture stays in view, so its size stays true.
    val tall = shareOfHeight(0.40f, 190.dp, min(460.dp, LocalConfiguration.current.screenWidthDp.dp - 40.dp))
    // The next picture is made while this one is being read.
    LaunchedEffect(pager.settledPage, layers) {
        for (i in listOf(pager.settledPage, pager.settledPage + 1)) layers.getOrNull(i)?.let { InsideArt.picture(it.depth, it.richness) }
    }
    Screen("Inside you", "From skin to cell", onBack) {
        Box(Modifier.fillMaxWidth().bringIntoViewRequester(picture).height(tall).clip(RoundedCornerShape(22.dp)).background(Dark)) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
                View(layers[i], Modifier.graphicsLayer {
                    if (still) return@graphicsLayer
                    // Both pages stay in the middle. Going deeper, this one grows past the eye and shows the next one behind it.
                    val away = pager.currentPage - i + pager.currentPageOffsetFraction
                    translationX = away * size.width
                    val scale = 1 + 1.5f * away.coerceAtLeast(0f)
                    scaleX = scale; scaleY = scale
                    alpha = (1 - abs(away) * 1.15f).coerceIn(0f, 1f)
                })
            }
        }
        val at = pager.currentPage
        val layer = layers[at]
        val d = layer.depth
        Scale(layers, at) { go(it) }
        Text(d.place.uppercase(), color = EsfColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
        Text(d.headline, color = EsfColors.OnBackground, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Black, modifier = Modifier.semantics { heading() })
        Text(d.story, color = EsfColors.OnBackground, modifier = Modifier.padding(top = 6.dp))
        EsfCard(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Text(layer.title, color = EsfColors.Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(layer.yours, modifier = Modifier.padding(top = 2.dp))
            Weeks(layer)
            Text("Usually starts after ${d.usually}", fontWeight = FontWeight.Bold)
            Text(d.studied, color = EsfColors.TextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Text(InsideBody.ESTIMATE + " The pictures are drawings.", color = EsfColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
        EsfCard(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Text("What helps", fontWeight = FontWeight.Bold)
            Text(d.helps, modifier = Modifier.padding(top = 2.dp))
        }
        FlowRow(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val next = layers.getOrNull(at + 1)
            Button(onClick = { go(if (next == null) 0 else at + 1) }, Modifier.heightIn(min = 50.dp)) { Text(if (next == null) "Back to the start" else "Deeper: ${next.depth.place.lowercase()}", fontWeight = FontWeight.Bold) }
            if (at > 0) OutlinedButton(onClick = { go(at - 1) }, Modifier.heightIn(min = 50.dp)) { Text("Zoom out") }
        }
    }
}

@Composable
private fun View(layer: InsideLayer, modifier: Modifier) {
    val d = layer.depth
    val image by produceState(InsideArt.ready(d, layer.richness), layer) {
        if (value == null || value?.width != InsideArt.SIZE) {
            value = InsideArt.picture(d, layer.richness, InsideArt.QUICK)
            value = InsideArt.picture(d, layer.richness)
        }
    }
    Box(modifier.fillMaxSize().clipToBounds().semantics { contentDescription = "${describe(d)} The picture is about ${d.size} wide." }) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium) }
        Text(
            "About ${d.size} wide", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp).clip(RoundedCornerShape(10.dp)).background(Dark.copy(alpha = 0.82f)).padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

private fun describe(d: InsideDepth) = when (d) {
    InsideDepth.TENDON -> "Drawing of a tendon: pale bundles of collagen wound like ropes."
    InsideDepth.FIBRES -> "Drawing of muscle fibres: long striped cylinders with thin red blood vessels on them, one cut across."
    InsideDepth.HEART -> "Drawing of heart muscle: an open blood vessel full of red cells in front of striped muscle."
    InsideDepth.NERVE -> "Drawing of a nerve ending: branches with small shining buttons on a muscle fibre."
    InsideDepth.POWER -> "Drawing of mitochondria: green capsules, some cut open, with golden folds inside."
}

/** Five steps from the skin to the cell, each with the true width of its picture. */
@Composable
private fun Scale(layers: List<InsideLayer>, at: Int, onPick: (Int) -> Unit) {
    val line = EsfColors.TextMuted; val now = EsfColors.Accent; val ground = EsfColors.Background
    // The picture says the unit too.
    val narrow = isNarrow()
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text("Skin", Modifier.weight(1f), color = EsfColors.TextMuted, fontSize = 13.sp)
        Text("Cell", color = EsfColors.TextMuted, fontSize = 13.sp)
    }
    Row(Modifier.fillMaxWidth()) {
        layers.forEachIndexed { i, l ->
            Column(
                Modifier.weight(1f).heightIn(min = 48.dp).selectable(i == at, role = Role.Tab) { onPick(i) }.semantics(mergeDescendants = true) { contentDescription = l.depth.place },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(Modifier.fillMaxWidth().height(26.dp)) {
                    val y = size.height / 2
                    drawLine(line.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
                    if (i <= at) drawLine(now, Offset(0f, y), Offset(if (i == at) center.x else size.width, y), 3.dp.toPx())
                    // Smaller and smaller, like what is seen.
                    val r = (8.5f - i * 1.1f).dp.toPx()
                    if (i == at) drawCircle(now.copy(alpha = 0.28f), r + 4.dp.toPx())
                    drawCircle(if (i <= at) now else line, r)
                    if (i > at) drawCircle(ground, r - 2.dp.toPx())
                }
                LineText(if (narrow) l.depth.size.removeSuffix(" mm") else l.depth.size, Modifier.padding(horizontal = 2.dp), fontSize = 12.sp, color = if (i == at) EsfColors.OnBackground else EsfColors.TextMuted, fontWeight = if (i == at) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

/** Half a year of weeks: the ones trained, and the span in which studies saw the first change. */
@Composable
private fun Weeks(layer: InsideLayer) {
    val d = layer.depth
    val mine = EsfColors.Accent; val span = EsfColors.Cyan; val empty = EsfColors.TextMuted.copy(alpha = 0.28f)
    Spacer(Modifier.height(10.dp))
    Canvas(Modifier.fillMaxWidth().height(24.dp).semantics { contentDescription = "${layer.trained} trained weeks. Studies usually saw the first change after ${d.usually}." }) {
        val n = 26; val gap = 2.dp.toPx(); val w = (size.width - gap * (n - 1)) / n
        for (i in 0 until n) drawRoundRect(if (i < layer.trained) mine else empty, Offset(i * (w + gap), 0f), Size(w, 14.dp.toPx()), CornerRadius(2.dp.toPx()))
        val from = (d.from - 1) * (w + gap)
        drawRoundRect(span, Offset(from, 19.dp.toPx()), Size((d.to - d.from + 1) * (w + gap) - gap, 4.dp.toPx()), CornerRadius(2.dp.toPx()))
    }
    Legend(mine, span)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(mine: Color, span: Color) = FlowRow(Modifier.padding(top = 4.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    for ((color, words) in listOf(mine to "Your trained weeks", span to "First change in studies")) Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.padding(end = 6.dp).size(12.dp, 8.dp)) { drawRoundRect(color, cornerRadius = CornerRadius(2.dp.toPx())) }
        Text(words, color = EsfColors.TextMuted, fontSize = 12.sp)
    }
}
