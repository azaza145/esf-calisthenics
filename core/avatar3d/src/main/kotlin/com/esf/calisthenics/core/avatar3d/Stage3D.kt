package com.esf.calisthenics.core.avatar3d

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.RememberObserver
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Skybox
import com.google.android.filament.Texture
import io.github.sceneview.SceneView
import io.github.sceneview.model.Model
import io.github.sceneview.model.ModelInstance
import io.github.sceneview.model.model
import io.github.sceneview.node.Node
import io.github.sceneview.safeDestroy
import io.github.sceneview.safeDestroyMaterialInstance
import io.github.sceneview.safeDestroyMaterialLoader
import io.github.sceneview.safeDestroyModelLoader
import io.github.sceneview.safeDestroySkybox
import io.github.sceneview.safeDestroyTexture
import io.github.sceneview.utils.OpenGL

/**
 * The parts of the 3D view that are slow to make and the same for every athlete: the Filament engine, its loaders
 * and the materials with their compiled shaders. One set lives as long as the app does, so only the first 3D
 * athlete waits for the shaders.
 *
 * Everything that belongs to one athlete is freed through [AthleteResources] when its screen closes, because the
 * engine no longer dies with the screen. Main thread only.
 */
internal class Stage3D private constructor(context: Context) {
    private val eglContext = SceneView.createEglContext()
    val engine = SceneView.createEngine(eglContext)
    val materialLoader = SceneView.createMaterialLoader(engine, context)
    val modelLoader = SceneView.createModelLoader(engine, context)
    val environmentLoader = SceneView.createEnvironmentLoader(engine, context)
    /** Shared because its light texture is never freed by SceneView. Each view adds its own [Skybox]. */
    val environment = SceneView.createEnvironment(environmentLoader)
    val animeMaterials by lazy(LazyThreadSafetyMode.NONE) { AnimeMaterials.load(context, engine) }

    /** True once an athlete has been drawn, so the shaders are compiled. See [Reveal]. */
    var warm = false

    private fun destroy() {
        environmentLoader.destroyEnvironment(environment)
        environmentLoader.destroy()
        engine.safeDestroyModelLoader(modelLoader)
        engine.safeDestroyMaterialLoader(materialLoader)
        // The engine frees whatever is left, such as the anime materials.
        engine.safeDestroy()
        OpenGL.destroyEglContext(eglContext)
    }

    companion object {
        private val main = Handler(Looper.getMainLooper())
        private var current: Stage3D? = null
        private var users = 0
        private var watchingMemory = false

        /** Starts the engine before the first view needs it. */
        fun start(context: Context) {
            if (current != null) return
            GpuProbe.markStarting(context)
            stage(context.applicationContext)
            GpuProbe.markStarted(context)
        }

        private fun acquire(context: Context): Stage3D = stage(context.applicationContext).also { users++ }

        private fun stage(app: Context): Stage3D {
            val stage = current ?: run {
                val startedAt = SystemClock.elapsedRealtime()
                Stage3D(app).also {
                    current = it
                    // Filament's own thread can begin now, while the athlete is still being made.
                    it.engine.flush()
                    Log.i("Avatar3D", "3D engine started in ${SystemClock.elapsedRealtime() - startedAt} ms")
                }
            }
            watchMemory(app)
            return stage
        }

        private fun release() {
            users--
        }

        /** Gives the memory back when the system asks for it and no athlete is on screen. */
        private fun watchMemory(app: Context) {
            if (watchingMemory) return
            watchingMemory = true
            app.registerComponentCallbacks(object : ComponentCallbacks2 {
                override fun onConfigurationChanged(newConfig: Configuration) = Unit

                @Deprecated("Deprecated in Java")
                override fun onLowMemory() = drop()

                @Suppress("DEPRECATION")
                override fun onTrimMemory(level: Int) {
                    // Merely leaving the app (UI_HIDDEN) keeps the engine, so coming back stays fast.
                    if (level != ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN && level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) drop()
                }
            })
        }

        private fun drop() {
            if (users > 0) return
            current?.destroy() ?: return
            current = null
            Log.i("Avatar3D", "3D engine stopped to free memory")
        }
    }

    /** Holds the shared stage for one view. The stage cannot be dropped before the view's own resources are freed. */
    class Lease(context: Context) : RememberObserver {
        val stage = acquire(context)
        private var held = true

        override fun onRemembered() = Unit
        override fun onForgotten() = end()
        override fun onAbandoned() = end()

        private fun end() {
            if (!held) return
            held = false
            // After the frees posted by this view, see [AthleteResources].
            main.post { main.post { release() } }
        }
    }

    /**
     * Everything made for one athlete, or for the floor and lights around them. Remember it next to what it owns.
     *
     * The free is posted, so it runs once the view has let go of its scene and renderer.
     */
    class AthleteResources(private val stage: Stage3D) : RememberObserver {
        private val nodes = mutableListOf<Node>()
        private val models = mutableListOf<Model>()
        private val materials = mutableListOf<MaterialInstance>()
        private val textures = mutableListOf<Texture>()
        private val skyboxes = mutableListOf<Skybox>()
        private var freed = false

        fun <T : Node> node(n: T): T = n.also { nodes += it }
        fun model(m: ModelInstance): ModelInstance = m.also { models += it.model }
        fun material(m: MaterialInstance): MaterialInstance = m.also { materials += it }
        fun texture(t: Texture): Texture = t.also { textures += it }
        fun skybox(s: Skybox): Skybox = s.also { skyboxes += it }

        override fun onRemembered() = Unit
        override fun onForgotten() { main.post { free() } }
        override fun onAbandoned() { main.post { free() } }

        /** Users before what they use: shapes, then models, then materials, then textures. */
        private fun free() {
            if (freed) return
            freed = true
            val engine = stage.engine
            nodes.asReversed().forEach { it.destroy() }
            models.forEach { stage.modelLoader.destroyModel(it) }
            // The loader ignores materials it did not make itself (the anime ones), so the engine frees those. One that is
            // left alive still points at its texture, and Filament aborts the app when that texture is gone.
            materials.forEach {
                stage.materialLoader.destroyMaterialInstance(it)
                engine.safeDestroyMaterialInstance(it)
            }
            textures.forEach { engine.safeDestroyTexture(it) }
            skyboxes.forEach { engine.safeDestroySkybox(it) }
            nodes.clear(); models.clear(); materials.clear(); textures.clear(); skyboxes.clear()
        }
    }
}
