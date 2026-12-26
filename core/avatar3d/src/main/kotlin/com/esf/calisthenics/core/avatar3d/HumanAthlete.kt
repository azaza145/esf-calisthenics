package com.esf.calisthenics.core.avatar3d

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Color
import com.esf.calisthenics.core.designsystem.avatar.AvatarPalette
import com.esf.calisthenics.core.domain.avatar.AthleteAssembler
import com.esf.calisthenics.core.domain.avatar.AvatarPose
import com.esf.calisthenics.core.domain.avatar.AvatarRig
import com.esf.calisthenics.core.domain.avatar.AvatarSpec
import com.esf.calisthenics.core.domain.avatar.HeldPose
import com.esf.calisthenics.core.domain.avatar.HumanPoser
import com.esf.calisthenics.core.domain.avatar.Joint
import com.esf.calisthenics.core.domain.avatar.Mat4
import com.esf.calisthenics.core.domain.avatar.MoveMotion
import com.esf.calisthenics.core.domain.avatar.V3
import com.google.android.filament.Engine
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.android.TextureHelper
import io.github.sceneview.math.Position
import io.github.sceneview.math.Scale
import io.github.sceneview.model.ModelInstance
import io.github.sceneview.node.ModelNode
import io.github.sceneview.node.Node
import kotlin.math.pow
import kotlin.math.sin

/**
 * A lifelike athlete on a humanoid skeleton: the realistic one is put together by [RealAthlete], the anime one is a
 * Quaternius "Universal Base Character" (CC0). The skeleton is posed into the athlete's best skill and reshaped from their scores by
 * [HumanPoser]; skin tone, shorts/top colour and hair come from their look.
 */
internal class HumanAthlete private constructor(
    val node: Node,
    private val body: Body,
    private val engine: Engine,
    private val joints: IntArray,
    private val poser: HumanPoser,
    private val result: HumanPoser.Result,
    private var scales: Map<String, Pair<Float, Float>>,
    private val spec: AvatarSpec,
    /** Outline and aura copies of the body (anime look), posed with the same joints. */
    private val hulls: List<IntArray> = emptyList(),
    private val auraMis: List<com.google.android.filament.MaterialInstance> = emptyList(),
    private val glowMis: List<com.google.android.filament.MaterialInstance> = emptyList(),
    private val auraBase: Float = 0f,
    private val auraWidth: Float = 0f,
    /** Outline and aura nodes, which keep the size and place of the body. */
    private val hullNodes: List<Body> = emptyList(),
    /** Renderables with the age and weight morph targets (realistic body only). */
    private val morphs: IntArray = IntArray(0),
    /** Size at the reference height, and the foot or hand that stays where it is when the height changes. */
    private val size: Float,
    private val anchor: V3,
    private val modelAnchor: V3,
) {
    /** SceneView sends every joint to Filament's own thread again on each frame, with [still] only the first time. */
    private class Body(instance: ModelInstance) : ModelNode(instance, autoAnimate = false) {
        var still = false
        private var sent = false

        override fun onFrame(frameTimeNanos: Long) {
            if (still && sent) return
            super.onFrame(frameTimeNanos)
            sent = true
        }
    }

    private var shown: com.esf.calisthenics.core.domain.avatar.BodyShape? = null

    /** True while nobody can see the athlete move. */
    var still = false
        set(value) {
            field = value
            (hullNodes + body).forEach { it.still = value }
        }

    init {
        reshape(spec.shape)
        // Upside down or stretched out, a shirt is far from where it is on the standing body the engine knows.
        if (spec.pose != AvatarPose.STANDING) {
            val at = result.world.indices.map { result.position(it) }
            val low = V3(at.minOf { it.x }, at.minOf { it.y }, at.minOf { it.z })
            val high = V3(at.maxOf { it.x }, at.maxOf { it.y }, at.maxOf { it.z })
            makeRoom((low + high) * 0.5f, (high - low) * 0.5f + V3(REACH, REACH, REACH))
        }
    }

    /** Gives the body another build without loading anything, so that it can follow a slider. */
    fun reshape(shape: com.esf.calisthenics.core.domain.avatar.BodyShape) {
        if (shape == shown) return
        shown = shape
        val rm = engine.renderableManager
        morphs.forEach { rm.setMorphWeights(rm.getInstance(it), shape.weights(), 0) }
        if (morphs.isEmpty()) {
            scales = HumanPoser.bodyScales(spec.copy(shape = shape))
            val tm = engine.transformManager
            poser.locals(result.delta, scales).forEachIndexed { i, m ->
                tm.setTransform(tm.getInstance(joints[i]), m)
                hulls.forEach { h -> tm.setTransform(tm.getInstance(h[i]), m) }
            }
        }
        val k = size * shape.height
        (hullNodes + body).forEach {
            it.scale = Scale(k)
            it.position = Position(anchor.x - modelAnchor.x * k, anchor.y - modelAnchor.y * k, anchor.z - modelAnchor.z * k)
        }
    }

    /** Size of one model metre in the scene. */
    val metre: Float get() = body.scale.y

    /** The movement of an exercise for this body, or null when it can only be drawn. */
    fun motion(exerciseId: String): MoveMotion? = MoveMotion.of(exerciseId, poser, scales)?.also {
        // The engine only knows the size of the standing body: without more room, a jump or a plank could lose its shadow.
        makeRoom(V3(0f, 0f, 0f), V3(ROOM, ROOM, ROOM))
    }

    /** Tells the engine where the body, hair and clothes can be. What it believes to be out of view is not drawn. */
    private fun makeRoom(center: V3, half: V3) {
        val rm = engine.renderableManager
        val box = com.google.android.filament.Box(center.x, center.y, center.z, half.x, half.y, half.z)
        body.modelInstance.entities.filter { rm.hasComponent(it) }.forEach { rm.setAxisAlignedBoundingBox(rm.getInstance(it), box) }
    }

    private val head = poser.indexOf("Head")
    private val headAtRest by lazy { Mat4.inverse(poser.rest()[head]) }

    /** Puts the body in one moment of an exercise, on a floor at height 0. */
    fun show(moment: MoveMotion.Frame) {
        val tm = engine.transformManager
        moment.local.forEachIndexed { i, m ->
            tm.setTransform(tm.getInstance(joints[i]), m)
            hulls.forEach { h -> tm.setTransform(tm.getInstance(h[i]), m) }
        }
        // The engine reads the joints before this moment is set: without this the hands trail one picture behind the body.
        (hullNodes + body).forEach { it.modelInstance.animator.updateBoneMatrices() }
        val at = moment.offset * metre
        // The anime hair is a model of its own that follows the head.
        val headFollow = Mat4.mul(moment.world[head], headAtRest)
        (hullNodes + body).forEach { n ->
            n.position = Position(at.x, at.y, at.z)
            n.childNodes.filterIsInstance<ModelNode>().forEach { hair -> tm.setTransform(tm.getInstance(hair.modelInstance.root), headFollow) }
        }
    }

    private val chest = poser.indexOf("spine_03")
    /** 0..1 power-up burst (aura flare + hair glow), driven by [Avatar3DView]. */
    var powerUp = 0f
    val anime: Boolean get() = hulls.isNotEmpty()

    /**
     * Highest point of the posed body in scene units (null when unknown), so crowns sit just above the real head
     * instead of above the rig's larger stylised head. The head bone sits at the skull base; the crown of the head
     * is about 1.5 head-bone lengths (neck → head) above it on the realistic body.
     */
    val topY: Float? get() {
        val sc = body.scale.y
        val head = poser.indexOf("Head"); val neck = poser.indexOf("neck_01")
        if (head < 0 || neck < 0) return null
        val hp = result.position(head); val np = result.position(neck)
        val skull = hp + (hp - np) * 1.5f
        val joints = result.world.indices.map { result.position(it).y }
        val top = maxOf(joints.maxOrNull() ?: hp.y, skull.y)
        return body.position.y + top * sc
    }

    /** Middle of the face in scene units, for close-ups. */
    val face: V3? get() {
        val head = poser.indexOf("Head"); val neck = poser.indexOf("neck_01")
        if (head < 0 || neck < 0) return null
        val at = result.position(head) + (result.position(head) - result.position(neck)) * 0.45f
        val at0 = body.position
        return V3(at0.x + at.x * body.scale.x, at0.y + at.y * body.scale.y, at0.z + at.z * body.scale.z)
    }

    /** Idle breathing: the chest swells a little. */
    fun animate(t: Double) {
        if (auraMis.isNotEmpty()) {
            val c = AvatarPalette.tierColor(spec.tier)
            val strength = auraBase + powerUp * 1.4f + (if (auraBase > 0f) 0.12f * sin(t * 2.3).toFloat() else 0f)
            auraMis.forEach {
                it.setParameter("time", t.toFloat())
                it.setParameter("width", auraWidth * (1f + powerUp * 1.6f))
                it.setParameter("color", lin(c.red), lin(c.green), lin(c.blue), strength.coerceAtLeast(0f))
            }
        }
        glowMis.forEach { it.setParameter("glow", powerUp) }
        if (chest < 0) return
        val b = 1f + 0.018f * sin(t * 2 * Math.PI / 3.6).toFloat()
        val base = scales["spine_03"] ?: (1f to 1f)
        val r = poser.solveLocalFor(chest, result, scales + ("spine_03" to (base.first * b to base.second)))
        val tm = engine.transformManager
        r.forEach { (i, m) ->
            tm.setTransform(tm.getInstance(joints[i]), m)
            hulls.forEach { h -> tm.setTransform(tm.getInstance(h[i]), m) }
        }
    }

    companion object {
        private const val DIR = "athlete"
        /** Half the space a moving body may take up, in model metres. */
        private const val ROOM = 2.8f
        /** How far skin, hair and cloth can be from the nearest joint, in model metres. */
        private const val REACH = 0.5f
        // Filled by [prepare] on a background thread, read on the main thread.
        private val bitmapCache = java.util.concurrent.ConcurrentHashMap<String, Bitmap>()
        /** Whether the toon shader must flip V for this asset's UVs (gltfio convention). */
        private const val FLIP_V = false

        /** Everything about the look that is plain image work. Call it off the main thread before [create] to avoid a freeze. */
        fun prepare(context: Context, s: AvatarSpec) {
            val look = lookOf(s)
            if (look == null) RealAthlete.prepare(context, s) else bodyTexture(context, s, look, isFemale(s))
        }

        /** [prepare] for the athlete of this phone, who may already be painted there. True when there is something to [keep]. */
        fun restore(context: Context, s: AvatarSpec): Boolean {
            if (lookOf(s) != null) { prepare(context, s); return false }
            RealAthlete.restore(context, s)
            return true
        }

        fun keep(context: Context, s: AvatarSpec) = RealAthlete.keep(context, s)

        fun startEditing(context: Context, s: AvatarSpec) {
            if (lookOf(s) == null) RealAthlete.startEditing(context, s)
        }

        private fun lookOf(s: AvatarSpec) = if (s.prefs.anime) com.esf.calisthenics.core.domain.avatar.AnimeEngine.look(s) else null

        private fun isFemale(s: AvatarSpec) = AvatarPalette.isFemale(s)

        private fun bodyTexture(context: Context, s: AvatarSpec, look: com.esf.calisthenics.core.domain.avatar.AnimeLook, female: Boolean): Bitmap {
            // Skin tone and outfit colour: recolour the body texture (grey cloth areas take the outfit colour).
            val skinTone = AvatarPalette.skin(s)
            val outfit = AvatarPalette.outfit3D(s)
            val sex = if (female) "female" else "male"
            val key = "$sex-${skinTone.value}-${outfit.value}"
            val plain = bitmapCache.getOrPut(key) { recolour(context, sex, skinTone, outfit) }
            return bitmapCache.getOrPut("$key-anime-${look.code}-${look.accessory}-${look.browAngle}") {
                AnimeFace.paint(plain, look, android.graphics.Color.rgb(skinTone.red, skinTone.green, skinTone.blue), female)
            }
        }

        /** Everything it makes is handed to [res], which frees it when the athlete leaves the screen. */
        fun create(context: Context, stage: Stage3D, res: Stage3D.AthleteResources, s: AvatarSpec, dx: Float): HumanAthlete {
            val engine = stage.engine
            val loader = stage.modelLoader
            val anime = lookOf(s)
            // Read only for an anime athlete, because it takes time.
            val mats = if (anime != null) stage.animeMaterials else null
            val look = if (mats != null) anime else null
            val female = isFemale(s)
            // Realistic look: MakeHuman (CC0) body, face, hair and clothes, put together for this athlete.
            // Anime look: the Quaternius body, whose UV layout the anime face painter and the hair models expect.
            val real = if (look == null) RealAthlete.prepare(context, s) else null
            val bodyInstance = res.model(
                if (real != null) loader.createModelInstance(real.model())
                else loader.createModelInstance("$DIR/athlete_${if (female) "female" else "male"}.glb"),
            )
            val body = Body(bodyInstance)
            val tm = engine.transformManager

            // Skeleton as the poser needs it: names, parents, rest locals, armature transform.
            val joints = bodyInstance.getJointsAt(0)
            val asset = bodyInstance.asset
            val idx = joints.withIndex().associate { (i, e) -> e to i }
            val names = joints.map { asset.getName(it) ?: "" }
            val parents = IntArray(joints.size) { i -> idx[tm.getParent(tm.getInstance(joints[i]))] ?: -1 }
            val restLocal = joints.map { tm.getTransform(tm.getInstance(it), FloatArray(16)) }
            val topParent = tm.getParent(tm.getInstance(joints[parents.indexOfFirst { it < 0 }]))
            val armature = if (topParent != 0) relativeTo(tm, topParent, bodyInstance.root) else Mat4.identity()
            val poser = HumanPoser(names, parents, restLocal, armature)

            val rig = AvatarRig.skeleton(s)
            // The realistic body carries age and weight in morph targets; the anime body in its bones.
            val rm = engine.renderableManager
            val morphs = bodyInstance.entities
                .filter { rm.hasComponent(it) && rm.getMorphTargetCount(rm.getInstance(it)) == s.shape.weights().size }.toIntArray()
            val scales = HumanPoser.bodyScales(s, morphed = morphs.isNotEmpty())
            // Skills are held the way they are in Train.
            val held = HeldPose.of(s.pose, poser, scales)
            val result = held?.result ?: poser.solve(rig, scales)
            result.local.forEachIndexed { i, m -> tm.setTransform(tm.getInstance(joints[i]), m) }

            // Size and place the model on the rig: shoulders-to-ankles height, anchored at feet or hands.
            val rest = poser.rest()
            fun mp(w: List<FloatArray>, n: String) = poser.indexOf(n).let { V3(w[it][12], w[it][13], w[it][14]) }
            val standRig = AvatarRig.skeleton(AvatarPose.STANDING, AvatarRig.shoulderHalf(s), AvatarRig.hipHalf(s))
            val rigH = standRig[Joint.SH_R].y - standRig[Joint.FT_R].y
            val modelH = mp(rest, "upperarm_l").y - mp(rest, "foot_l").y
            val height = 1f + (Math.floorMod(s.seed / 7, 9) - 4) * 0.006f
            val sc = rigH / modelH * height
            val onHands = s.pose != AvatarPose.STANDING
            val modelAnchor = if (held != null) held.hold else if (onHands) (mp(result.world, "hand_l") + mp(result.world, "hand_r")) * 0.5f
            else (mp(result.world, "foot_l") + mp(result.world, "foot_r")) * 0.5f
            // The middle of the drawn bar, or the point of the pole or the floor between the hands.
            val drawn = if (held == null) null else {
                val hands = (rig[Joint.HA_L] + rig[Joint.HA_R]) * 0.5f
                val bar = rig.props.firstOrNull()?.let { (it.a + it.b) * 0.5f }
                if (bar == null) V3(hands.x, 0f, hands.z) else if (s.pose == AvatarPose.HUMAN_FLAG) V3(bar.x, hands.y, bar.z) else bar
            }
            val rigAnchor = if (drawn != null) drawn else if (onHands) (rig[Joint.HA_L] + rig[Joint.HA_R]) * 0.5f else (rig[Joint.FT_L] + rig[Joint.FT_R]) * 0.5f
            val anchor = V3(rigAnchor.x + dx, rigAnchor.y, rigAnchor.z)
            body.isShadowCaster = true
            body.isShadowReceiver = true

            val sampler = TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.REPEAT)
                .apply { anisotropy = 4f }
            fun texture(bmp: Bitmap, format: Texture.InternalFormat = Texture.InternalFormat.SRGB8_A8): Texture {
                val tex = res.texture(
                    Texture.Builder().width(bmp.width).height(bmp.height).levels(0xff)
                        .sampler(Texture.Sampler.SAMPLER_2D).format(format).build(engine),
                )
                TextureHelper.setBitmap(engine, tex, 0, bmp)
                tex.generateMipmaps(engine)
                return tex
            }
            val holder = res.node(Node(engine))
            if (real != null) {
                // Everything sits on the skeleton of the body, so there is nothing else to pose.
                val made = real.pictures.mapValues { (_, p) -> texture(p) }
                val pores = texture(real.pores, Texture.InternalFormat.RGBA8)
                val shine = texture(real.shine, Texture.InternalFormat.RGBA8)
                bodyInstance.materialInstances.forEach { mi ->
                    made[mi.name]?.let { mi.setParameter("baseColorMap", it, sampler) }
                    if (mi.name == AthleteAssembler.FACE) {
                        mi.setParameter("normalMap", pores, sampler)
                        mi.setParameter("metallicRoughnessMap", shine, sampler)
                    }
                    real.tints[mi.name]?.let { mi.setParameter("baseColorFactor", it[0], it[1], it[2], 1f) }
                }
                // Brows and lashes are see-through sheets, but their shadow would be the whole sheet.
                bodyInstance.entities.filter { asset.getName(it) == AthleteAssembler.BROWS || asset.getName(it) == AthleteAssembler.LASHES }
                    .forEach { if (rm.hasComponent(it)) rm.setCastShadows(rm.getInstance(it), false) }
                holder.addChildNode(body)
                return HumanAthlete(
                    holder, body, engine, joints, poser, result, scales, s, morphs = morphs, size = sc, anchor = anchor, modelAnchor = modelAnchor,
                )
            }
            val tex = texture(bodyTexture(context, s, look!!, female))
            val hairC = AvatarPalette.hairColor(s)
            val tierC = AvatarPalette.tierColor(s.tier)
            val rim = floatArrayOf(lin(tierC.red), lin(tierC.green), lin(tierC.blue))
            // Anime hair is vivid: the natural colour pushed toward the archetype colour.
            val animeHair = look.let { l ->
                val p = Color(l.primary.toInt())
                fun m(a: Float, b: Float) = lin(a * 0.55f + b * 0.45f).coerceAtLeast(0.03f)
                floatArrayOf(m(hairC.red, p.red), m(hairC.green, p.green), m(hairC.blue, p.blue))
            }
            val glowMis = mutableListOf<com.google.android.filament.MaterialInstance>()
            if (mats != null) AnimeMaterials.apply(engine, bodyInstance) { n ->
                when {
                    n.startsWith("MI_Superhero") -> res.material(mats.toon(tex, sampler, floatArrayOf(1f, 1f, 1f), rim, FLIP_V))
                    n.startsWith("MI_Hair") -> res.material(mats.toon(null, null, animeHair, rim, false)).also { glowMis += it }
                    else -> res.material(mats.toon(null, null, floatArrayOf(0.85f, 0.85f, 0.88f), rim, false))
                }
            } else bodyInstance.materialInstances.forEach { mi ->
                val n = mi.name ?: ""
                when {
                    n.startsWith("MI_Superhero") -> mi.setParameter("baseColorMap", tex, sampler)
                    n.startsWith("MI_Hair") -> mi.setParameter("baseColorFactor", lin(hairC.red) * 3.5f, lin(hairC.green) * 3.5f, lin(hairC.blue) * 3.5f, 1f)
                }
            }

            // Hair (and sometimes a beard) follow the posed head.
            val head = poser.indexOf("Head")
            val headFollow = Mat4.mul(result.world[head], Mat4.inverse(rest[head]))
            hairFiles(s, female).forEach { file ->
                val hi = res.model(loader.createModelInstance("$DIR/$file"))
                val hn = ModelNode(hi, autoAnimate = false)
                if (mats != null) AnimeMaterials.apply(engine, hi) { res.material(mats.toon(null, null, animeHair, rim, false)).also { glowMis += it } }
                else hi.materialInstances.forEach { mi -> mi.setParameter("baseColorFactor", lin(hairC.red) * 3.5f, lin(hairC.green) * 3.5f, lin(hairC.blue) * 3.5f, 1f) }
                body.addChildNode(hn)
                tm.setTransform(tm.getInstance(hi.root), headFollow)
                hn.isShadowCaster = true
            }

            holder.addChildNode(body)
            if (mats == null) return HumanAthlete(
                holder, body, engine, joints, poser, result, scales, s, morphs = morphs, size = sc, anchor = anchor, modelAnchor = modelAnchor,
            )

            // Anime: an ink-outline copy and a ki-aura copy of the posed body (inverted hulls).
            val file = "$DIR/athlete_${if (female) "female" else "male"}.glb"
            val auraMis = mutableListOf<com.google.android.filament.MaterialInstance>()
            val hulls = mutableListOf<IntArray>()
            val hullNodes = mutableListOf<Body>()
            val outlineW = rigH * 0.0045f
            val auraW = rigH * (0.018f + 0.008f * look.aura)
            val auraBase = when (look.aura) { 0 -> 0f; 1 -> 0.35f; 2 -> 0.6f; else -> 0.9f }
            fun hull(mi: () -> com.google.android.filament.MaterialInstance) {
                val inst = res.model(loader.createModelInstance(file))
                val node = Body(inst)
                val hj = inst.getJointsAt(0)
                result.local.forEachIndexed { i, m -> tm.setTransform(tm.getInstance(hj[i]), m) }
                AnimeMaterials.apply(engine, inst) { mi() }
                node.isShadowCaster = false
                node.isShadowReceiver = false
                hairFiles(s, female).forEach { f ->
                    val h = res.model(loader.createModelInstance("$DIR/$f"))
                    val hn = ModelNode(h, autoAnimate = false)
                    AnimeMaterials.apply(engine, h) { mi() }
                    node.addChildNode(hn)
                    tm.setTransform(tm.getInstance(h.root), headFollow)
                    hn.isShadowCaster = false
                }
                holder.addChildNode(node)
                hulls += hj
                hullNodes += node
            }
            hull { res.material(mats.outline(outlineW)) }
            hull { res.material(mats.aura(rim, auraBase, auraW)).also { auraMis += it } }
            return HumanAthlete(
                holder, body, engine, joints, poser, result, scales, s, hulls, auraMis, glowMis, auraBase, auraW,
                hullNodes, morphs, sc, anchor, modelAnchor,
            )
        }

        private fun hairFiles(s: AvatarSpec, female: Boolean): List<String> {
            val hair = when (s.prefs.hair.coerceIn(0, 4)) {
                0 -> if (female) "hair_buzzedfemale.glb" else "hair_buzzed.glb"
                1 -> "hair_simpleparted.glb"
                2 -> "hair_long.glb"
                3 -> "hair_buns.glb"
                else -> if (female) "hair_buzzedfemale.glb" else "hair_buzzed.glb"
            }
            val beard = !female && Math.floorMod(s.seed, 3) == 0
            return listOfNotNull(hair, if (beard) "hair_beard.glb" else null)
        }

        /** World transform of [entity] relative to [root] (both in one hierarchy). */
        private fun relativeTo(tm: com.google.android.filament.TransformManager, entity: Int, root: Int): FloatArray {
            val w = tm.getWorldTransform(tm.getInstance(entity), FloatArray(16))
            val r = tm.getWorldTransform(tm.getInstance(root), FloatArray(16))
            return Mat4.mul(Mat4.inverse(r), w)
        }

        /**
         * Tints the body texture: skin to the athlete's tone, cloth to the outfit colour. Shading comes from each
         * pixel's luminance.
         */
        private fun recolour(context: Context, sex: String, skin: Color, outfit: Color): Bitmap {
            val base = context.assets.open("$DIR/${sex}_skin.jpg").use { BitmapFactory.decodeStream(it) }
            val maskBmp = context.assets.open("$DIR/${sex}_mask.png").use { BitmapFactory.decodeStream(it) }
            val w = base.width; val h = base.height
            val px = IntArray(w * h).also { base.getPixels(it, 0, w, 0, 0, w, h) }
            val mw = maskBmp.width; val mh = maskBmp.height
            val mask = IntArray(mw * mh).also { maskBmp.getPixels(it, 0, mw, 0, 0, mw, mh) }
            fun maskAt(i: Int): Int { val x = (i % w) * mw / w; val y = (i / w) * mh / h; return mask[y * mw + x] }
            fun isCloth(i: Int): Boolean = (maskAt(i) and 0xff) > 127
            fun lum(c: Int) = (0.2126f * ((c shr 16) and 0xff) + 0.7152f * ((c shr 8) and 0xff) + 0.0722f * (c and 0xff)) / 255f
            var sumS = 0f; var nS = 0; var sumC = 0f; var nC = 0
            for (i in px.indices step 7) when {
                isCloth(i) -> { sumC += lum(px[i]); nC++ }
                else -> { sumS += lum(px[i]); nS++ }
            }
            val meanS = if (nS > 0) sumS / nS else 0.5f
            val meanC = if (nC > 0) sumC / nC else 0.5f
            for (i in px.indices) {
                val c = px[i]
                val cloth = isCloth(i)
                val tint = if (cloth) outfit else skin
                val k = (lum(c) / if (cloth) meanC else meanS).coerceIn(0f, 1.8f)
                // Keep a little of the painted hue on skin (lips, cheeks, brows), none on cloth.
                val keep = if (cloth) 0f else 0.18f
                fun ch(t: Float, o: Int) = ((t * k * (1 - keep) + o / 255f * (t / 0.62f) * keep) * 255f).coerceIn(0f, 255f).toInt()
                px[i] = (0xff shl 24) or (ch(tint.red, (c shr 16) and 0xff) shl 16) or (ch(tint.green, (c shr 8) and 0xff) shl 8) or ch(tint.blue, c and 0xff)
            }
            return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        }

        private fun lin(c: Float) = c.toDouble().pow(2.2).toFloat()
    }
}
