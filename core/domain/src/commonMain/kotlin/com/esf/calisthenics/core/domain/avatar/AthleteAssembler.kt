package com.esf.calisthenics.core.domain.avatar

import com.esf.calisthenics.core.model.AthleteLook
import com.esf.calisthenics.core.model.HairCut
import com.esf.calisthenics.core.model.Headwear
import com.esf.calisthenics.core.model.Top
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Puts one athlete together as a GLB file in memory: face, hair and clothes on one skeleton, with the age and weight
 * shapes as morph targets on every piece. The face shapes are worked into the points, so they cost nothing to draw.
 *
 * Materials are named after what they paint: [BODY], [FACE] (the front of the head, in close-up), [EYES], [HAIR], [CROP] (short hair), [BROWS] and [LASHES] get their picture from the
 * app, clothes have their colour in the file.
 */
class AthleteAssembler(private val p: AthleteParts) {
    private val bodyPoints = p.body.size / 3

    fun build(look: AthleteLook, female: Boolean): ByteArray {
        val shapes = LookEngine.face(look.face, female)
        // The body with this face.
        val base = p.body.copyOf()
        val moved = FloatArray(base.size)
        shapes.forEach { (name, w) ->
            val s = p.faceShapes[name] ?: return@forEach
            s.index.forEachIndexed { i, v -> for (k in 0..2) moved[v * 3 + k] += s.offset[i * 3 + k] * w }
        }
        for (i in base.indices) base[i] += moved[i]

        val top = look.top.part?.let { p.parts[it] }
        val bottom = p.parts[look.bottom.part]
        val head = look.head.part?.let { p.parts[it] }
        val scarf = look.head == Headwear.HEADSCARF
        val shoes = if (look.shoes) p.parts["wear_shoes"] else null
        // Skin under cloth is left out, so it can never show through.
        val hidden = ByteArray((bodyPoints + 7) / 8)
        fun hide(bits: ByteArray?) { bits?.forEachIndexed { i, x -> hidden[i] = (hidden[i].toInt() or x.toInt()).toByte() } }
        hide(top?.hides); hide(bottom?.hides); hide(head?.hides)
        hide(if (look.bottom.long) shoes?.hidesLow else shoes?.hides)

        val g = Glb(p)
        val body = p.parts.getValue("body")
        val skin = tucked(base, body, listOfNotNull(top, bottom), hidden)
        g.mesh(BODY, body, position(body, skin), morphs(body), listOf(g.textured(BODY, 0.7f), g.textured(FACE, 1f, detail = true)), skip = { a, b, c -> bit(hidden, body.ref[a * 3]) && bit(hidden, body.ref[b * 3]) && bit(hidden, body.ref[c * 3]) })
        val eyes = p.parts.getValue("eyes")
        g.mesh(EYES, eyes, ownPosition(eyes, shapes), eyes.own!!.take(p.ageShapes.size), listOf(g.textured(EYES, 0.12f)))
        fun add(name: String, part: AthleteParts.Part?, materials: List<Int?>, at: FloatArray? = null, skip: (Int, Int, Int) -> Boolean = { _, _, _ -> false }) {
            if (part != null) g.mesh(name, part, at ?: position(part, moved, part.position), morphs(part), materials, skip)
        }
        add(BROWS, p.parts[browPart(look)], listOf(g.textured(BROWS, 0.8f, "BLEND")))
        add(LASHES, p.parts[lashPart(female)], listOf(g.textured(LASHES, 0.8f, "BLEND")))
        shortHair(look)?.let { h -> p.parts["crop"]?.let { scalp ->
            val fur = layers(scalp, position(scalp, moved, scalp.position), h)
            g.mesh(CROP, fur.part, fur.part.position, morphs(fur.part), listOf(g.textured(CROP, 0.9f, "MASK")), tones = fur.tones)
        } }
        hairPart(look)?.let { if (look.hair == HairCut.BUN) bun else p.parts[it] }?.let { part ->
            add(HAIR, part, listOf(g.textured(HAIR, 0.62f, "MASK")), underBand(overClothes(position(part, moved, part.position), look.top), head.takeIf { look.head == Headwear.HEADBAND }, moved))
        }

        fun cloth(i: Int) = LookEngine.clothColors[i.coerceIn(LookEngine.clothColors.indices)]
        fun fabric(rgb: Int) = g.plain("MI_Cloth", rgb, 0.85f)
        val accent = fabric(cloth(look.accent))
        val topMain = fabric(cloth(look.topColor))
        // Zones: 0 main, 1 accent, 2 zip or sock, 3 the hood, which a headscarf replaces.
        add("top", top, listOf(topMain, accent, g.plain("MI_Zip", 0x9A9CA4, 0.4f), topMain.takeUnless { scarf }))
        // A tight long sleeve is worn inside the trousers.
        val under = if (top != null && bottom != null && look.top != Top.LONG_SLEEVE) underTop(position(bottom, moved, bottom.position), position(top, moved, top.position)) else null
        // The part right above the hem stays, a little closer to the body.
        val waist = if (bottom != null && under != null) position(bottom, moved, bottom.position).also { at ->
            for (i in under.above.indices) {
                val fit = under.outside[i] * (under.above[i] / 0.04f + 1.5f).coerceIn(0f, 1f)
                val deep = maxOf((under.above[i] / HEM + 1f).coerceIn(0f, 6f) * 0.008f, fit)
                val x = at[i * 3]; val z = at[i * 3 + 2] - under.middle
                val out = hypot(x, z).coerceAtLeast(0.01f)
                at[i * 3] -= x / out * deep; at[i * 3 + 2] -= z / out * deep
            }
        } else null
        add("bottom", bottom, listOf(fabric(cloth(look.bottomColor)), accent, null, null), waist) { a, b, c ->
            under != null && under.above[a] > HEM && under.above[b] > HEM && under.above[c] > HEM
        }
        add("head", head, List(4) { fabric(cloth(look.headColor)) }, if (scarf && head != null) overTop(head, moved, look.top) else null)
        val sole = if (look.shoeColor == LookEngine.WHITE) 0xDCDDE2 else 0xF4F4F6
        add("shoes", shoes, listOf(fabric(cloth(look.shoeColor)), fabric(sole), if (look.bottom.long) null else fabric(0xE4E5EA), null))
        return g.bytes()
    }

    private fun bit(bits: ByteArray, i: Int) = (bits[i shr 3].toInt() shr (i and 7)) and 1 == 1

    /**
     * Skin under cloth goes in a little, except at the hems, so that it doesn't show through where the body bends.
     * Skin further from a hem is added to [hidden], also where shirt and trousers only cover it together.
     */
    private fun tucked(base: FloatArray, body: AthleteParts.Part, clothes: List<AthleteParts.Part>, hidden: ByteArray): FloatArray {
        val covered = BooleanArray(bodyPoints)
        clothes.forEach { c -> c.ref.forEachIndexed { i, v -> if (c.weight[i] > 0f) covered[v] = true } }
        val inside = covered.copyOf()
        val normal = FloatArray(base.size)
        body.zones.forEach { z ->
            for (t in z.triangles.indices step 3) {
                val a = body.ref[z.triangles[t] * 3]; val b = body.ref[z.triangles[t + 1] * 3]; val c = body.ref[z.triangles[t + 2] * 3]
                if (!covered[a] || !covered[b] || !covered[c]) { inside[a] = false; inside[b] = false; inside[c] = false }
                fun side(v: Int, k: Int) = base[v * 3 + k] - base[a * 3 + k]
                for (k in 0..2) {
                    val m = (k + 1) % 3; val n = (k + 2) % 3
                    val d = side(b, m) * side(c, n) - side(b, n) * side(c, m)
                    normal[a * 3 + k] += d; normal[b * 3 + k] += d; normal[c * 3 + k] += d
                }
            }
        }
        val deep = inside.copyOf()
        body.zones.forEach { z ->
            for (t in z.triangles.indices step 3) {
                val a = body.ref[z.triangles[t] * 3]; val b = body.ref[z.triangles[t + 1] * 3]; val c = body.ref[z.triangles[t + 2] * 3]
                if (!inside[a] || !inside[b] || !inside[c]) { deep[a] = false; deep[b] = false; deep[c] = false }
            }
        }
        for (v in deep.indices) if (deep[v]) hidden[v shr 3] = (hidden[v shr 3].toInt() or (1 shl (v and 7))).toByte()
        val out = base.copyOf()
        for (v in 0 until bodyPoints) if (inside[v]) {
            val i = v * 3
            val length = sqrt(normal[i] * normal[i] + normal[i + 1] * normal[i + 1] + normal[i + 2] * normal[i + 2])
            if (length > 0f) for (k in 0..2) out[i + k] -= normal[i + k] / length * TUCK
        }
        return out
    }

    /** Where the points of a bottom, [b], are compared with the hem of a top, [t]: a waistband there would show through the shirt. */
    private fun underTop(b: FloatArray, t: FloatArray): UnderTop {
        val sides = 36
        val middle = t.indices.filter { it % 3 == 2 }.let { z -> z.sumOf { t[it].toDouble() } / z.size }.toFloat()
        fun turn(x: Float, z: Float) = (atan2(x, z - middle) / (2 * PI.toFloat()) + 0.5f) * sides
        fun side(x: Float, z: Float) = turn(x, z).toInt().coerceIn(0, sides - 1)
        val low = FloatArray(sides) { Float.MAX_VALUE }
        for (i in t.indices step 3) side(t[i], t[i + 2]).let { low[it] = minOf(low[it], t[i + 1]) }
        // A side with few points can miss the hem, its neighbours don't.
        val hem = FloatArray(sides) { minOf(low[it], low[(it + 1) % sides], low[(it + sides - 1) % sides]) }
        val near = FloatArray(sides) { Float.MAX_VALUE }
        for (i in t.indices step 3) side(t[i], t[i + 2]).let {
            if (t[i + 1] < hem[it] + 0.04f) near[it] = minOf(near[it], hypot(t[i], t[i + 2] - middle))
        }
        val above = FloatArray(b.size / 3)
        val outside = FloatArray(b.size / 3)
        for (p in above.indices) {
            val x = b[p * 3]; val z = b[p * 3 + 2]
            above[p] = b[p * 3 + 1] - hem[side(x, z)]
            // Between the middles of two sides, so that the waist stays round.
            val at = turn(x, z) - 0.5f + sides
            val first = near[at.toInt() % sides]; val second = near[(at.toInt() + 1) % sides]
            val part = at - at.toInt()
            val room = if (first == Float.MAX_VALUE || second == Float.MAX_VALUE) minOf(first, second) else first + (second - first) * part
            if (room != Float.MAX_VALUE) outside[p] = (hypot(x, z - middle) - room + 0.004f).coerceAtLeast(0f)
        }
        return UnderTop(above, outside, middle)
    }

    /** For each point of the bottom: metres above the top's hem, and metres to go in to fit under it. */
    private class UnderTop(val above: FloatArray, val outside: FloatArray, val middle: Float)

    /** Each point of [part] moved like the body points it hangs on. */
    private fun follow(part: AthleteParts.Part, body: FloatArray, out: FloatArray = FloatArray(part.position.size)): FloatArray {
        for (i in part.ref.indices) {
            val w = part.weight[i]
            if (w == 0f) continue
            val v = i / 3 * 3; val r = part.ref[i] * 3
            for (k in 0..2) out[v + k] += body[r + k] * w
        }
        return out
    }

    private fun position(body: AthleteParts.Part, base: FloatArray) = follow(body, base)
    private fun position(part: AthleteParts.Part, moved: FloatArray, at: FloatArray) = follow(part, moved, at.copyOf())
    private fun morphs(part: AthleteParts.Part) = p.ageShapes.map { follow(part, it) }

    private fun ownPosition(part: AthleteParts.Part, shapes: Map<String, Float>): FloatArray {
        val out = part.position.copyOf()
        p.faceShapes.keys.forEachIndexed { i, name ->
            val w = shapes[name] ?: return@forEachIndexed
            val d = part.own!![p.ageShapes.size + i]
            for (k in out.indices) out[k] += d[k] * w
        }
        return out
    }

    private val neck = p.parts.getValue("wear_headband").position.let { h -> h.filterIndexed { i, _ -> i % 3 == 1 }.average().toFloat() - 0.20f }

    /** Short hair as thin layers on the scalp: each layer only keeps the strands of [SkinPainter.strands] that reach it. */
    private class Fur(val part: AthleteParts.Part, val tones: ByteArray)

    private fun layers(scalp: AthleteParts.Part, at: FloatArray, hair: ShortHair): Fur {
        val n = scalp.points
        val out = FloatArray(at.size)
        val tri = scalp.zones.first().triangles
        for (i in tri.indices step 3) {
            val a = tri[i] * 3; val b = tri[i + 1] * 3; val c = tri[i + 2] * 3
            val ux = at[b] - at[a]; val uy = at[b + 1] - at[a + 1]; val uz = at[b + 2] - at[a + 2]
            val vx = at[c] - at[a]; val vy = at[c + 1] - at[a + 1]; val vz = at[c + 2] - at[a + 2]
            val x = uy * vz - uz * vy; val y = uz * vx - ux * vz; val z = ux * vy - uy * vx
            for (v in intArrayOf(a, b, c)) { out[v] += x; out[v + 1] += y; out[v + 2] += z }
        }
        val low = (0 until n).minOf { at[it * 3 + 1] }; val high = (0 until n).maxOf { at[it * 3 + 1] }
        val position = FloatArray(at.size * LAYERS); val uv = FloatArray(n * 2 * LAYERS)
        val tones = ByteArray(n * 4 * LAYERS)
        val ref = IntArray(n * 3 * LAYERS) { scalp.ref[it % (n * 3)] }; val weight = FloatArray(n * 3 * LAYERS) { scalp.weight[it % (n * 3)] }
        for (i in 0 until n) {
            val l = sqrt(out[i * 3] * out[i * 3] + out[i * 3 + 1] * out[i * 3 + 1] + out[i * 3 + 2] * out[i * 3 + 2]).coerceAtLeast(1e-9f)
            val nx = out[i * 3] / l; val ny = out[i * 3 + 1] / l; val nz = out[i * 3 + 2] / l
            // Hair lies away from the crown.
            val cu = scalp.uv!![i * 2] - 0.5f; val cv = scalp.uv[i * 2 + 1] - 0.5f
            val away = hypot(cu, cv).coerceAtLeast(1e-4f)
            var dx = cu / away; var dz = cv / away; var dy = 0f
            val flat = dx * nx + dz * nz
            dx -= nx * flat; dy -= ny * flat; dz -= nz * flat
            val dl = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f)
            val up = (at[i * 3 + 1] - low) / (high - low)
            val top = ((up - hair.fadeFrom) / 0.45f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
            val full = (scalp.shade[i].toInt() and 0xff) / 255f
            val length = hair.sides + (hair.top - hair.sides) * top
            for (k in 0 until LAYERS) {
                val t = (k + 0.5f) / LAYERS
                val v = k * n + i
                val rise = length * (0.35f + 0.65f * full) * t; val lean = rise * hair.lean * t
                position[v * 3] = at[i * 3] + nx * rise + dx / dl * lean
                position[v * 3 + 1] = at[i * 3 + 1] + ny * rise + dy / dl * lean
                position[v * 3 + 2] = at[i * 3 + 2] + nz * rise + dz / dl * lean
                uv[v * 2] = cu * hair.tiles; uv[v * 2 + 1] = cv * hair.tiles
                val light = (255 * (0.45f + 0.55f * t)).toInt().toByte()
                for (c in 0..2) tones[v * 4 + c] = light
                // Thinner and shorter towards the hairline.
                val dense = (full * (hair.sideDensity + (1 - hair.sideDensity) * top)).coerceIn(0f, 1f)
                tones[v * 4 + 3] = (255 * dense * (CUTOFF / (CUTOFF + (1f - CUTOFF) * t))).toInt().toByte()
            }
        }
        val triangles = IntArray(tri.size * LAYERS) { tri[it % tri.size] + it / tri.size * n }
        return Fur(AthleteParts.Part(CROP, position, ref, weight, uv, ByteArray(n * LAYERS), listOf(AthleteParts.Zone(0, triangles)), null, null, null), tones)
    }

    /** Long hair falls over the back of the clothes instead of through them. */
    private fun overClothes(at: FloatArray, top: Top): FloatArray {
        for (i in at.indices step 3) {
            val t = ((neck + 0.03f - at[i + 1]) / 0.09f).coerceIn(0f, 1f)
            if (at[i + 2] < 0.02f) at[i + 2] -= top.thick * t * t * (3 - 2 * t)
        }
        return at
    }

    /** The ponytail coiled into a knot that stays on the head in every position. */
    private val bun: AthleteParts.Part? by lazy { p.parts[HairCut.PONYTAIL.part]?.let(::coil) }

    private fun coil(hair: AthleteParts.Part): AthleteParts.Part {
        val at = hair.position.copyOf()
        // The tail is every piece of the hair that reaches far below the top of the head.
        val piece = IntArray(hair.points) { it }
        fun root(i: Int): Int { var r = i; while (piece[r] != r) { piece[r] = piece[piece[r]]; r = piece[r] }; return r }
        hair.zones.forEach { z -> for (i in z.triangles.indices step 3) for (k in 1..2) piece[root(z.triangles[i + k])] = root(z.triangles[i]) }
        val top = at.indices.filter { it % 3 == 1 }.maxOf { at[it] }
        val lowest = FloatArray(hair.points) { Float.MAX_VALUE }
        for (i in 0 until hair.points) root(i).let { lowest[it] = minOf(lowest[it], at[i * 3 + 1]) }
        val tail = (0 until hair.points).filter { lowest[root(it)] < top - 0.24f }
        if (tail.isEmpty()) return hair
        val tie = tail.maxBy { at[it * 3 + 1] }
        val high = at[tie * 3 + 1]; val length = high - tail.minOf { at[it * 3 + 1] }
        fun along(i: Int) = ((high - at[i * 3 + 1]) / length).coerceIn(0f, 1f)
        // Middle of the tail at each height.
        val steps = 12
        val middle = Array(steps + 1) { k ->
            val near = tail.filter { kotlin.math.abs(along(it) * steps - k) <= 1f }
            near.map { at[it * 3] }.average().toFloat() to near.map { at[it * 3 + 2] }.average().toFloat()
        }
        val start = middle[0]
        val ref = hair.ref.copyOf(); val weight = hair.weight.copyOf()
        tail.forEach { i ->
            val t = along(i); val v = i * 3
            val k = (t * steps).toInt().coerceAtMost(steps - 1); val f = t * steps - k
            val u = (at[v] - (middle[k].first + (middle[k + 1].first - middle[k].first) * f)) * 0.5f
            val w = (at[v + 2] - (middle[k].second + (middle[k + 1].second - middle[k].second) * f)) * 0.5f
            val turn = 2 * PI.toFloat() * 1.7f * t
            val r = 0.036f - 0.027f * t + u
            val x = start.first + sin(turn) * r
            val y = high - 0.034f + cos(turn) * r
            val z = start.second + 0.002f - 0.014f * t + w
            val s = (t / 0.08f).coerceIn(0f, 1f)
            at[v] += (x - at[v]) * s; at[v + 1] += (y - at[v + 1]) * s; at[v + 2] += (z - at[v + 2]) * s
            for (n in 0..2) { ref[v + n] = hair.ref[tie * 3 + n]; weight[v + n] = hair.weight[tie * 3 + n] }
        }
        return AthleteParts.Part(hair.name, at, ref, weight, hair.uv, hair.shade, hair.zones, hair.hides, hair.hidesLow, hair.own)
    }

    /** A headband presses the hair under it flat, or strands would stick out through it. */
    private fun underBand(at: FloatArray, band: AthleteParts.Part?, moved: FloatArray): FloatArray {
        if (band == null) return at
        val b = position(band, moved, band.position)
        val midZ = b.indices.filter { it % 3 == 2 }.let { z -> (z.minOf { b[it] } + z.maxOf { b[it] }) / 2 }
        val sides = 48
        fun side(x: Float, z: Float) = ((atan2(x, z) / (2 * PI.toFloat()) + 0.5f) * sides).toInt().coerceIn(0, sides - 1)
        val low = FloatArray(sides) { Float.MAX_VALUE }; val high = FloatArray(sides) { -Float.MAX_VALUE }; val near = FloatArray(sides) { Float.MAX_VALUE }
        for (i in b.indices step 3) {
            val s = side(b[i], b[i + 2] - midZ)
            if (b[i + 1] < low[s]) low[s] = b[i + 1]
            if (b[i + 1] > high[s]) high[s] = b[i + 1]
            near[s] = minOf(near[s], hypot(b[i], b[i + 2] - midZ))
        }
        // The tightest place of the band around each side, because it leans and is not round.
        val out = FloatArray(sides) { minOf(near[it], near[(it + 1) % sides], near[(it + sides - 1) % sides]) }
        for (i in at.indices step 3) {
            val s = side(at[i], at[i + 2] - midZ)
            if (out[s] == Float.MAX_VALUE || low[s] == Float.MAX_VALUE) continue
            val away = maxOf(low[s] - at[i + 1], at[i + 1] - high[s], 0f)
            // Flat under the band, back to its full volume 2 cm above and below it.
            val room = out[s] - 0.003f + 0.05f * (away / 0.02f) * (away / 0.02f)
            val r = hypot(at[i], at[i + 2] - midZ)
            if (r > room) { at[i] *= room / r; at[i + 2] = midZ + (at[i + 2] - midZ) * room / r }
        }
        return at
    }

    /** The headscarf lies on top of thick clothes. */
    private fun overTop(part: AthleteParts.Part, moved: FloatArray, top: Top): FloatArray {
        val at = position(part, moved, part.position)
        if (top.thick < 0.01f) return at
        for (i in at.indices step 3) {
            val t = ((neck - at[i + 1]) / 0.06f).coerceIn(0f, 1f)
            val r = sqrt(at[i] * at[i] + at[i + 2] * at[i + 2]).coerceAtLeast(0.01f)
            val out = 0.018f * t
            at[i] += at[i] / r * out; at[i + 2] += at[i + 2] / r * out; at[i + 1] += out * 0.8f
        }
        return at
    }

    companion object {
        const val BODY = "MI_Body"
        const val FACE = "MI_Face"
        const val EYES = "MI_Eyes"
        const val HAIR = "MI_Hair"
        const val CROP = "MI_Crop"
        const val BROWS = "MI_Brows"
        const val LASHES = "MI_Lashes"

        fun browPart(look: AthleteLook) = "brow${look.brows.coerceIn(1, LookEngine.BROWS).toString().padStart(2, '0')}"
        fun lashPart(female: Boolean) = if (female) "lash02" else "lash01"
        /** The hair model that is really worn: none under a headscarf. */
        fun hairPart(look: AthleteLook) = look.hair.part.takeIf { look.head != Headwear.HEADSCARF }

        /** Whether short hair stands on the scalp, also at the edge of a combed cut. */
        fun hasCrop(look: AthleteLook) = shortHair(look) != null

        /** Lengths in metres. Below [fadeFrom] (0 neck, 1 crown) hair has the length and density of the sides. */
        private class ShortHair(val top: Float, val sides: Float, val sideDensity: Float, val fadeFrom: Float, val lean: Float, val tiles: Float = 9f)

        private fun shortHair(look: AthleteLook): ShortHair? = if (look.head == Headwear.HEADSCARF) null else when (look.hair) {
            HairCut.BUZZ -> ShortHair(0.004f, 0.004f, 0.9f, 0.35f, 0.5f)
            // A headband presses it flat.
            HairCut.FADE -> ShortHair(if (look.head == Headwear.HEADBAND) 0.004f else 0.013f, 0.002f, 0.36f, 0.34f, 0.9f)
            HairCut.SLICK, HairCut.TEXTURED -> ShortHair(0.004f, 0.004f, 1f, 0f, 0.8f)
            else -> null
        }

        private const val LAYERS = 9
        /** A picture point is drawn where its alpha is above this. */
        const val CUTOFF = 0.42f

        /** How deep skin goes under cloth, and how much of the trousers stays under a hem, in metres. */
        private const val TUCK = 0.005f
        private const val HEM = 0.012f

        /** The strand pictures are dark so that they can hold highlights; this brings them back to the chosen colour. */
        const val HAIR_GAIN = 5.5f
        const val BROW_GAIN = 5f
        const val CROP_GAIN = 1.6f

        /** Linear red, green and blue of an sRGB colour. */
        fun tint(rgb: Int, gain: Float = 1f): FloatArray = FloatArray(3) { (((rgb shr (16 - 8 * it)) and 0xff) / 255f).pow(2.2f) * gain }
    }
}

/** Writes the glTF binary. */
private class Glb(private val p: AthleteParts) {
    private var bin = ByteArray(6_000_000)
    private var size = 0
    private val views = StringBuilder()
    private var viewCount = 0
    private val accessors = StringBuilder()
    private var accessorCount = 0
    private val materials = StringBuilder()
    private var materialCount = 0
    private val meshes = StringBuilder()
    private val nodes = StringBuilder()
    private var meshCount = 0

    private fun room(n: Int) { if (size + n > bin.size) bin = bin.copyOf(maxOf(bin.size * 2, size + n)) }
    private fun byte(v: Int) { bin[size++] = v.toByte() }
    private fun bytes(a: ByteArray, count: Int = a.size) { a.copyInto(bin, size, 0, count); size += count }
    private fun floats(a: FloatArray) {
        val to = bin
        var at = size
        for (v in a) {
            val i = v.toRawBits()
            to[at] = i.toByte(); to[at + 1] = (i shr 8).toByte(); to[at + 2] = (i shr 16).toByte(); to[at + 3] = (i shr 24).toByte()
            at += 4
        }
        size = at
    }

    private fun view(count: Int, bytes: Int, type: String, component: Int, extra: String = "", target: Int = 34962, write: () -> Unit): Int {
        while (size % 4 != 0) byte(0)
        room(bytes + 4)
        val start = size
        write()
        check(size - start == bytes)
        if (viewCount > 0) views.append(',')
        views.append("""{"buffer":0,"byteOffset":$start,"byteLength":$bytes${if (target > 0) ""","target":$target""" else ""}}""")
        if (accessorCount > 0) accessors.append(',')
        accessors.append("""{"bufferView":$viewCount,"componentType":$component,"count":$count,"type":"$type"$extra}""")
        viewCount++
        return accessorCount++
    }

    private fun vec3(a: FloatArray, bounds: Boolean): Int {
        val lo = FloatArray(3) { Float.MAX_VALUE }; val hi = FloatArray(3) { -Float.MAX_VALUE }
        if (bounds) for (k in 0..2) for (i in k until a.size step 3) { val v = a[i]; if (v < lo[k]) lo[k] = v; if (v > hi[k]) hi[k] = v }
        val extra = if (bounds) ""","min":[${lo.joinToString(",")}],"max":[${hi.joinToString(",")}]""" else ""
        return view(a.size / 3, a.size * 4, "VEC3", FLOAT, extra) { floats(a) }
    }

    private fun material(json: String): Int {
        if (materialCount > 0) materials.append(',')
        materials.append(json)
        return materialCount++
    }

    private fun factor(rgb: Int): String = AthleteAssembler.tint(rgb).joinToString(",", "[", ",1]")

    /** The picture is a placeholder that the app replaces, together with its tint; with [detail] also pores and shine. */
    fun textured(name: String, rough: Float, alpha: String = "OPAQUE", detail: Boolean = false): Int {
        val cut = if (alpha == "MASK") ""","alphaCutoff":${AthleteAssembler.CUTOFF}""" else ""
        val normal = if (detail) ""","normalTexture":{"index":0}""" else ""
        val shine = if (detail) ""","metallicRoughnessTexture":{"index":0}""" else ""
        return material(
            """{"name":"$name","doubleSided":${alpha != "OPAQUE"},"alphaMode":"$alpha"$cut$normal,"pbrMetallicRoughness":{"baseColorTexture":{"index":0}$shine,"metallicFactor":0,"roughnessFactor":$rough}}""",
        )
    }

    fun plain(name: String, rgb: Int, rough: Float): Int = material(
        """{"name":"$name","doubleSided":true,"pbrMetallicRoughness":{"baseColorFactor":${factor(rgb)},"metallicFactor":0,"roughnessFactor":$rough}}""",
    )

    /** [materials] by zone; a zone without one is left out. */
    fun mesh(
        name: String, part: AthleteParts.Part, position: FloatArray, morphs: List<FloatArray>, materials: List<Int?>,
        skip: (Int, Int, Int) -> Boolean = { _, _, _ -> false }, tones: ByteArray? = null,
    ) {
        val n = part.points
        val weld = weld(part.position)
        val normal = normals(part, position, weld)
        val attributes = StringBuilder()
        attributes.append(""""POSITION":${vec3(position, true)},"NORMAL":${vec3(normal, false)}""")
        val uv = part.uv ?: FloatArray(n * 2)
        attributes.append(""","TEXCOORD_0":${view(n, n * 8, "VEC2", FLOAT) { floats(uv) }}""")
        val joints = ByteArray(n * 4); val weights = ByteArray(n * 4)
        skin(part, joints, weights)
        attributes.append(""","JOINTS_0":${view(n, n * 4, "VEC4", UBYTE) { bytes(joints) }}""")
        attributes.append(""","WEIGHTS_0":${view(n, n * 4, "VEC4", UBYTE, ""","normalized":true""") { bytes(weights) }}""")
        if (tones != null) {
            attributes.append(""","COLOR_0":${view(n, n * 4, "VEC4", UBYTE, ""","normalized":true""") { bytes(tones) }}""")
        } else if (part.uv == null) {
            attributes.append(""","COLOR_0":${view(n, n * 4, "VEC4", UBYTE, ""","normalized":true""") { part.shade.forEach { s -> repeat(3) { byte(s.toInt()) }; byte(255) } }}""")
        }
        val targets = morphs.joinToString(",") { d ->
            val at = FloatArray(d.size) { position[it] + d[it] }
            val dn = normals(part, at, weld)
            for (i in dn.indices) dn[i] -= normal[i]
            """{"POSITION":${vec3(d, true)},"NORMAL":${vec3(dn, false)}}"""
        }
        val prims = part.zones.mapNotNull { z ->
            val m = materials.getOrNull(z.id) ?: return@mapNotNull null
            val t = z.triangles
            val keep = ByteArray(t.size * 2)
            var kept = 0
            for (i in t.indices step 3) if (!skip(t[i], t[i + 1], t[i + 2])) for (k in 0..2) {
                keep[kept++] = t[i + k].toByte(); keep[kept++] = (t[i + k] shr 8).toByte()
            }
            if (kept == 0) return@mapNotNull null
            val a = view(kept / 2, kept, "SCALAR", USHORT, target = 34963) { bytes(keep, kept) }
            """{"attributes":{$attributes},"indices":$a,"material":$m,"targets":[$targets]}"""
        }
        if (prims.isEmpty()) return
        if (meshCount > 0) meshes.append(',')
        meshes.append("""{"name":"$name","primitives":[${prims.joinToString(",")}],"weights":[${morphs.joinToString(",") { "0" }}]}""")
        nodes.append(""",{"name":"$name","mesh":$meshCount,"skin":0}""")
        meshCount++
    }

    /** Points at the same place share one normal, so that texture seams don't show. */
    private fun weld(at: FloatArray): IntArray {
        fun q(v: Float) = ((v + 2f) * 20000f + 0.5f).toLong()
        val place = LongArray(at.size / 3) { i -> (q(at[i * 3]) shl 40) or (q(at[i * 3 + 1]) shl 20) or q(at[i * 3 + 2]) }
        // The first point at each place, in a table with room to spare: a map would make an object for every point.
        var slots = 16
        while (slots < place.size * 2) slots *= 2
        val first = IntArray(slots) { -1 }
        return IntArray(place.size) { i ->
            var s = ((place[i] * -7046029254386353131L) ushr 40).toInt() and (slots - 1)
            while (first[s] >= 0 && place[first[s]] != place[i]) s = (s + 1) and (slots - 1)
            if (first[s] < 0) first[s] = i
            first[s]
        }
    }

    private fun normals(part: AthleteParts.Part, at: FloatArray, weld: IntArray): FloatArray {
        val sum = FloatArray(at.size)
        part.zones.forEach { z ->
            val t = z.triangles
            for (i in t.indices step 3) {
                val a = t[i] * 3; val b = t[i + 1] * 3; val c = t[i + 2] * 3
                val ux = at[b] - at[a]; val uy = at[b + 1] - at[a + 1]; val uz = at[b + 2] - at[a + 2]
                val vx = at[c] - at[a]; val vy = at[c + 1] - at[a + 1]; val vz = at[c + 2] - at[a + 2]
                val x = uy * vz - uz * vy; val y = uz * vx - ux * vz; val zz = ux * vy - uy * vx
                for (k in 0..2) { val w = weld[t[i + k]] * 3; sum[w] += x; sum[w + 1] += y; sum[w + 2] += zz }
            }
        }
        return FloatArray(at.size).also { o ->
            for (i in weld.indices) {
                val w = weld[i] * 3
                val l = sqrt(sum[w] * sum[w] + sum[w + 1] * sum[w + 1] + sum[w + 2] * sum[w + 2])
                if (l > 1e-12f) for (k in 0..2) o[i * 3 + k] = sum[w + k] / l else o[i * 3 + 1] = 1f
            }
        }
    }

    /** The four strongest bones of the body points each point hangs on. */
    private fun skin(part: AthleteParts.Part, joints: ByteArray, weights: ByteArray) {
        val sum = FloatArray(p.joints.size)
        val used = IntArray(12)
        val best = IntArray(4)
        for (i in 0 until part.points) {
            var n = 0
            for (r in 0..2) {
                val w = part.weight[i * 3 + r]
                if (w == 0f) continue
                val v = part.ref[i * 3 + r] * 4
                for (k in 0..3) {
                    val x = (p.bodyWeights[v + k].toInt() and 0xff) * w
                    if (x == 0f) continue
                    val j = p.bodyJoints[v + k].toInt()
                    if (sum[j] == 0f) used[n++] = j
                    sum[j] += x
                }
            }
            // Strongest first.
            var many = 0
            for (u in 0 until n) {
                var k = many
                while (k > 0 && sum[best[k - 1]] < sum[used[u]]) k--
                if (k == 4) continue
                if (many < 4) many++
                for (later in many - 1 downTo k + 1) best[later] = best[later - 1]
                best[k] = used[u]
            }
            var total = 0.0
            for (k in 0 until many) total += sum[best[k]]
            var left = 255
            for (k in 0 until many) {
                val j = best[k]
                val w = if (k == many - 1) left else (sum[j] / total * 255).toInt().coerceAtMost(left)
                joints[i * 4 + k] = j.toByte(); weights[i * 4 + k] = w.toByte()
                left -= w
            }
            for (k in 0 until n) sum[used[k]] = 0f
        }
    }

    fun bytes(): ByteArray {
        val ibm = view(p.joints.size, p.inverseBind.size, "MAT4", FLOAT, target = 0) { bytes(p.inverseBind) }
        // Placeholder picture.
        while (size % 4 != 0) byte(0)
        room(DOT.size + 8)
        val dot = size
        DOT.forEach { byte(it) }
        views.append(""",{"buffer":0,"byteOffset":$dot,"byteLength":${DOT.size}}""")
        while (size % 4 != 0) byte(0)
        val rig = 53
        val children = (listOf(p.rootNode) + (1..meshCount).map { rig + it }).joinToString(",")
        val json = """{"asset":{"version":"2.0","generator":"ESF athlete assembler"},"scene":0,"scenes":[{"nodes":[$rig]}],""" +
            """"nodes":[${p.skeletonJson},{"name":"Human.rig_export","children":[$children]}$nodes],""" +
            """"meshes":[$meshes],"materials":[$materials],"skins":[{"joints":[${p.joints.joinToString(",")}],"inverseBindMatrices":$ibm}],""" +
            """"images":[{"bufferView":$viewCount,"mimeType":"image/png"}],"samplers":[{"magFilter":9729,"minFilter":9987}],"textures":[{"source":0,"sampler":0}],""" +
            """"accessors":[$accessors],"bufferViews":[$views],"buffers":[{"byteLength":$size}]}"""
        val text = json.encodeToByteArray()
        val pad = (4 - text.size % 4) % 4
        val total = 12 + 8 + text.size + pad + 8 + size
        val out = ByteArray(total)
        var at = 0
        fun int(v: Int) { for (s in 0..3) out[at++] = (v shr (8 * s)).toByte() }
        int(0x46546C67); int(2); int(total)
        int(text.size + pad); int(0x4E4F534A)
        text.copyInto(out, at); at += text.size
        repeat(pad) { out[at++] = 0x20 }
        int(size); int(0x004E4942)
        bin.copyInto(out, at, 0, size)
        return out
    }

    private companion object {
        const val FLOAT = 5126
        const val UBYTE = 5121
        const val USHORT = 5123
        /** A white 1 x 1 PNG. */
        val DOT = intArrayOf(
            137, 80, 78, 71, 13, 10, 26, 10, 0, 0, 0, 13, 73, 72, 68, 82, 0, 0, 0, 1,
            0, 0, 0, 1, 8, 6, 0, 0, 0, 31, 21, 196, 137, 0, 0, 0, 13, 73, 68, 65,
            84, 120, 156, 99, 248, 255, 255, 255, 127, 0, 9, 251, 3, 253, 42, 134, 227, 138, 0, 0,
            0, 0, 73, 69, 78, 68, 174, 66, 96, 130,
        )
    }
}
