package com.esf.calisthenics.core.avatar3d

import android.content.res.AssetManager
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import com.esf.calisthenics.core.domain.body.MuscleMesh
import com.esf.calisthenics.core.domain.body.Orbit
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One picture of the muscle atlas. */
data class MuscleScene(
    val orbit: Orbit = Orbit(),
    /** Colour laid over a muscle: red, green, blue and how much of it, 0..1. */
    val tints: Map<String, FloatArray> = emptyMap(),
    /** 1: all muscles. 2 and 3: without the ones above. 4: bones. */
    val depth: Int = 1,
    val chosen: String? = null,
) {
    /** The muscles above the chosen one are seen through. */
    internal fun through(p: MuscleMesh.Part, mesh: MuscleMesh): Boolean =
        p.muscle && p.layer >= depth && chosen != null && p.layer < (mesh.part(chosen)?.layer ?: 0)

    internal fun shown(p: MuscleMesh.Part, mesh: MuscleMesh): Boolean = !p.muscle || p.id == chosen || p.layer >= depth && !through(p, mesh)

    fun hit(mesh: MuscleMesh, x: Float, y: Float, aspect: Float): String? =
        mesh.hit(orbit.eye, orbit.ray(x, y, aspect)) { shown(it, mesh) }?.takeIf { it.muscle }?.id
}

/**
 * Draws the muscles with its own small OpenGL program instead of Filament: one file, two shaders, no material to compile, so
 * the first picture comes at once and it also works on phones where the 3D athlete is slow. It draws only when something
 * changed. Everything here runs on one thread of its own, and nothing ever waits for it.
 */
internal class MuscleGl(private val assets: AssetManager, private val mesh: MuscleMesh, private val onReady: () -> Unit, private val onFailed: (String) -> Unit) {
    private val thread = HandlerThread("muscles").apply { start() }
    private val handler = Handler(thread.looper)
    @Volatile private var scene = MuscleScene()

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var surface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var config: EGLConfig? = null
    private var program = 0
    private val at = HashMap<String, Int>()
    private var width = 0
    private var height = 0
    private var first = true
    private val drawing = Runnable { guarded { draw() } }

    fun attach(texture: SurfaceTexture, w: Int, h: Int) = handler.post { guarded { start(texture); width = w; height = h; draw() } }
    fun resize(w: Int, h: Int) = handler.post { guarded { width = w; height = h; draw() } }
    fun show(s: MuscleScene) { scene = s; handler.removeCallbacks(drawing); handler.post(drawing) }

    /** The surface goes away: [after] runs once nothing draws on it any more. */
    fun detach(after: () -> Unit) {
        handler.post { runCatching { stop() }; after(); thread.quitSafely() }
    }

    private fun guarded(work: () -> Unit) = try { work() } catch (e: Exception) { Log.w("MuscleGl", "The muscles can't be drawn", e); onFailed(e.message ?: "OpenGL") }

    private fun check(ok: Boolean, what: String) { if (!ok) error("$what failed (${EGL14.eglGetError()}, ${if (program != 0) GLES30.glGetError() else 0})") }

    private fun start(texture: SurfaceTexture) {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1), "EGL")
        // Smooth edges where the chip can do it.
        config = listOf(4 to 24, 0 to 24, 0 to 16).firstNotNullOfOrNull { (samples, depth) ->
            val found = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
            val wish = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, ES3, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, depth, EGL14.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL14.EGL_SAMPLES, samples, EGL14.EGL_NONE,
            )
            if (EGL14.eglChooseConfig(display, wish, 0, found, 0, 1, n, 0) && n[0] > 0) found[0] else null
        }
        check(config != null, "A picture with depth")
        context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        check(context != EGL14.EGL_NO_CONTEXT, "OpenGL ES 3")
        surface = EGL14.eglCreateWindowSurface(display, config, texture, intArrayOf(EGL14.EGL_NONE), 0)
        check(surface != EGL14.EGL_NO_SURFACE && EGL14.eglMakeCurrent(display, surface, surface, context), "The surface")
        build()
    }

    private fun shader(kind: Int, file: String): Int {
        val id = GLES30.glCreateShader(kind)
        GLES30.glShaderSource(id, assets.open("anatomy/$file").bufferedReader().use { it.readText() })
        GLES30.glCompileShader(id)
        val ok = IntArray(1); GLES30.glGetShaderiv(id, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) error("$file: ${GLES30.glGetShaderInfoLog(id)}")
        return id
    }

    private fun build() {
        program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, shader(GLES30.GL_VERTEX_SHADER, "muscles.vert"))
        GLES30.glAttachShader(program, shader(GLES30.GL_FRAGMENT_SHADER, "muscles.frag"))
        GLES30.glLinkProgram(program)
        val ok = IntArray(1); GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) error("Link: ${GLES30.glGetProgramInfoLog(program)}")
        GLES30.glUseProgram(program)
        for (u in listOf("uClip", "uTurn", "uLow", "uSize", "uEye", "uTint", "uKind")) at[u] = GLES30.glGetUniformLocation(program, u)
        val buffers = IntArray(2); GLES30.glGenBuffers(2, buffers, 0)
        fun part(from: Int, to: Int): ByteBuffer = ByteBuffer.allocateDirect(to - from).order(ByteOrder.nativeOrder()).put(mesh.bytes, from, to - from).apply { flip() }
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buffers[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, mesh.trianglesAt - mesh.pointsAt, part(mesh.pointsAt, mesh.trianglesAt), GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, buffers[1])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, mesh.bytes.size - mesh.trianglesAt, part(mesh.trianglesAt, mesh.bytes.size), GLES30.GL_STATIC_DRAW)
        repeat(5) { GLES30.glEnableVertexAttribArray(it) }
        GLES30.glUniform3fv(at.getValue("uLow"), 1, mesh.low, 0)
        GLES30.glUniform1f(at.getValue("uSize"), mesh.size)
        check(GLES30.glGetError() == GLES30.GL_NO_ERROR, "The body")
    }

    private fun draw() {
        if (surface == EGL14.EGL_NO_SURFACE || width == 0 || height == 0) return
        val s = scene
        GLES30.glViewport(0, 0, width, height)
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glDepthMask(true)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUniformMatrix4fv(at.getValue("uClip"), 1, false, s.orbit.clip(width / height.toFloat()), 0)
        GLES30.glUniformMatrix3fv(at.getValue("uTurn"), 1, false, s.orbit.turn(), 0)
        GLES30.glUniform3fv(at.getValue("uEye"), 1, s.orbit.eye, 0)
        val tints = FloatArray(mesh.parts.size * 4)
        for (p in mesh.parts) s.tints[p.id]?.copyInto(tints, p.index * 4)
        GLES30.glUniform4fv(at.getValue("uTint"), mesh.parts.size, tints, 0)
        for (p in mesh.parts) if (s.shown(p, mesh)) draw(p, if (p.muscle) 0 else 2)
        // What is seen through comes last, over the rest.
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFuncSeparate(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        for (p in mesh.parts) if (s.through(p, mesh)) draw(p, 1)
        s.chosen?.let(mesh::part)?.let { GLES30.glDepthFunc(GLES30.GL_GREATER); draw(it, 3) }
        val swapped = EGL14.eglSwapBuffers(display, surface)
        if (swapped && first) { first = false; onReady() }
    }

    private fun draw(p: MuscleMesh.Part, kind: Int) {
        val from = p.firstPoint * MuscleMesh.STRIDE
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_UNSIGNED_SHORT, true, MuscleMesh.STRIDE, from)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_UNSIGNED_BYTE, true, MuscleMesh.STRIDE, from + 6)
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_BYTE, true, MuscleMesh.STRIDE, from + 8)
        GLES30.glVertexAttribPointer(3, 1, GLES30.GL_UNSIGNED_BYTE, false, MuscleMesh.STRIDE, from + 11)
        GLES30.glVertexAttribPointer(4, 2, GLES30.GL_SHORT, false, MuscleMesh.STRIDE, from + 12)
        GLES30.glUniform1i(at.getValue("uKind"), kind)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, p.triangles * 3, GLES30.GL_UNSIGNED_SHORT, p.firstTriangle * 6)
    }

    private fun stop() {
        if (display == EGL14.EGL_NO_DISPLAY) return
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
        // The program and the buffers go with their context. The display is shared with the rest of the app: it stays.
        if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
        EGL14.eglReleaseThread()
        surface = EGL14.EGL_NO_SURFACE; context = EGL14.EGL_NO_CONTEXT; display = EGL14.EGL_NO_DISPLAY
    }

    private companion object { const val ES3 = 0x40 }
}
