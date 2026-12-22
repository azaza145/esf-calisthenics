package com.esf.calisthenics.core.avatar3d

import android.content.Context
import com.google.android.filament.Engine
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import io.github.sceneview.model.ModelInstance
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The three anime materials, compiled from the `.mat` files in core/avatar3d/materials with Filament matc 1.56.0
 * (the Filament version SceneView 2.3.0 ships) into `.filamat` files under assets/materials.
 */
internal class AnimeMaterials private constructor(val toon: Material, val outline: Material, val aura: Material) {

    /** Key light direction used by the toon ramp: the same sun as the realistic scene. */
    var lightDir = floatArrayOf(0.55f, -1.0f, -0.7f)

    fun toon(texture: Texture?, sampler: TextureSampler?, color: FloatArray, rim: FloatArray, flipV: Boolean): MaterialInstance =
        toon.createInstance().apply {
            if (texture != null && sampler != null) {
                setParameter("baseColorMap", texture, sampler); setParameter("useMap", 1f)
            } else {
                setParameter("baseColorMap", placeholder ?: return@apply, TextureSampler()); setParameter("useMap", 0f)
            }
            setParameter("baseColorFactor", color[0], color[1], color[2], 1f)
            setParameter("flipV", if (flipV) 1f else 0f)
            setParameter("lightDir", lightDir[0], lightDir[1], lightDir[2])
            setParameter("shadowTint", 0.62f, 0.56f, 0.78f)
            setParameter("rimColor", rim[0], rim[1], rim[2])
            setParameter("rimStrength", 1f)
            setParameter("glow", 0f)
        }

    fun outline(width: Float): MaterialInstance = outline.createInstance().apply {
        setParameter("color", 0.05f, 0.04f, 0.09f, 1f)
        setParameter("width", width)
    }

    fun aura(rgb: FloatArray, strength: Float, width: Float): MaterialInstance = aura.createInstance().apply {
        setParameter("color", rgb[0], rgb[1], rgb[2], strength)
        setParameter("width", width)
        setParameter("time", 0f)
    }

    /** 1×1 white texture for primitives without a colour map (samplers must always be bound). */
    var placeholder: Texture? = null
        private set

    companion object {
        private val cache = HashMap<Engine, AnimeMaterials?>()

        fun get(context: Context, engine: Engine): AnimeMaterials? = cache.getOrPut(engine) {
            runCatching {
                fun load(name: String): Material {
                    val bytes = context.assets.open("materials/$name.filamat").use { it.readBytes() }
                    val buf = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.flip() }
                    return Material.Builder().payload(buf, buf.remaining()).build(engine)
                }
                AnimeMaterials(load("anime_toon"), load("anime_outline"), load("anime_aura")).also { m ->
                    val t = Texture.Builder().width(1).height(1).levels(1).sampler(Texture.Sampler.SAMPLER_2D)
                        .format(Texture.InternalFormat.SRGB8_A8).build(engine)
                    val px = ByteBuffer.allocateDirect(4).put(byteArrayOf(-1, -1, -1, -1)).also { it.flip() }
                    t.setImage(engine, 0, Texture.PixelBufferDescriptor(px, Texture.Format.RGBA, Texture.Type.UBYTE))
                    m.placeholder = t
                }
            }.onFailure { android.util.Log.w("AnimeMaterials", "Anime materials unavailable, realistic look", it) }.getOrNull()
        }

        /** Every primitive of every renderable in [instance] gets [pick]'s material instance. */
        fun apply(engine: Engine, instance: ModelInstance, pick: (oldName: String) -> MaterialInstance?) {
            val rm = engine.renderableManager
            instance.entities.forEach { e ->
                if (!rm.hasComponent(e)) return@forEach
                val ri = rm.getInstance(e)
                for (p in 0 until rm.getPrimitiveCount(ri)) {
                    val old = rm.getMaterialInstanceAt(ri, p).name ?: ""
                    pick(old)?.let { rm.setMaterialInstanceAt(ri, p, it) }
                }
            }
        }
    }
}
