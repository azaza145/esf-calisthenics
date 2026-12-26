package com.esf.calisthenics.core.avatar3d

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.util.Log

/**
 * Decides whether this device can run the Filament avatar without a native abort.
 *
 * Filament aborts the whole process (SIGABRT, not a Java exception) when a shader fails to link. That happens on
 * software GPUs such as SwiftShader (cloud emulators, some cheap TV boxes): "Vertex shader active uniforms exceed
 * GL_MAX_VERTEX_UNIFORM_VECTORS (256)". So we check the real GPU once with a tiny off-screen context, and we also
 * keep a crash guard: if the app died while the 3D view was starting, the next launch uses the 2D view.
 */
internal object GpuProbe {
    private const val PREFS = "avatar3d"
    private const val KEY_STARTING = "starting"
    private const val KEY_DISABLED = "disabled"
    private const val KEY_STARTED_AT = "started_at"
    private const val KEY_STRIKES = "strikes"
    private const val KEY_VERSION = "version"

    data class Gpu(val renderer: String, val maxVertexUniformVectors: Int)

    @Volatile private var cached: Gpu? = null

    /** One at a time, so that a screen waits for a check that is already running. */
    @Synchronized
    fun gpu(): Gpu? = cached ?: runCatching { query() }.onFailure { Log.w("Avatar3D", "GPU probe failed", it) }
        .getOrNull()?.also { cached = it }

    fun softwareRenderer(renderer: String): Boolean {
        val r = renderer.lowercase()
        return listOf("swiftshader", "llvmpipe", "softpipe", "software").any { it in r }
    }

    /** Set by [Avatar3D.allowSoftwareGpu]. */
    @Volatile var softwareAllowed = false

    fun gpuOk(g: Gpu?): Boolean = g != null && (softwareAllowed || !softwareRenderer(g.renderer)) && g.maxVertexUniformVectors >= 256

    /**
     * True only when the 3D view really crashed the app before. A force-stop, a reinstall or swiping the app away
     * while the 3D view was starting must not switch the realistic athlete off for good:
     * - Android 11+: the system's exit record must say the last process died of a native crash after the 3D start.
     * - Older Android: two unfinished starts in a row are needed.
     * Every new app version gets a fresh chance, since an update may contain the fix.
     */
    @Synchronized
    fun crashedBefore(context: Context): Boolean = crashed ?: readCrash(context).also { crashed = it }

    /** Read once: a second look, while the 3D view is starting, would take that start for an old one and end the guard. */
    private var crashed: Boolean? = null

    private fun readCrash(context: Context): Boolean {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val version = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
        }.getOrDefault(0L)
        if (p.getLong(KEY_VERSION, -1L) != version) {
            p.edit().clear().putLong(KEY_VERSION, version).apply()
            return false
        }
        if (p.getBoolean(KEY_STARTING, false)) {
            val startedAt = p.getLong(KEY_STARTED_AT, 0L)
            val nativeCrash = if (Build.VERSION.SDK_INT >= 30) {
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                runCatching {
                    am?.getHistoricalProcessExitReasons(context.packageName, 0, 1)?.firstOrNull()
                        ?.let { it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE && it.timestamp >= startedAt }
                }.getOrNull() ?: false
            } else {
                p.getInt(KEY_STRIKES, 0) + 1 >= 2
            }
            val e = p.edit().putBoolean(KEY_STARTING, false)
            if (nativeCrash) {
                Log.w("Avatar3D", "The 3D view crashed the app last time; using the 2D avatar on this device")
                e.putBoolean(KEY_DISABLED, true)
            } else if (Build.VERSION.SDK_INT < 30) {
                e.putInt(KEY_STRIKES, p.getInt(KEY_STRIKES, 0) + 1)
            }
            e.apply()
        }
        return p.getBoolean(KEY_DISABLED, false)
    }

    fun markStarting(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_STARTING, true).putLong(KEY_STARTED_AT, System.currentTimeMillis()).commit()

    fun markStarted(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_STARTING, false).putInt(KEY_STRIKES, 0).apply()

    private fun query(): Gpu? {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) return null
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null
        // Never eglTerminate here: the default display is shared with the UI renderer (HWUI) and Filament in this
        // process, and terminating it can stall every window. We only create and destroy our own context.
        run {
            val attribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, 0x40 /* EGL_OPENGL_ES3_BIT_KHR */,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, count, 0) || count[0] == 0) return null
            val config = configs[0] ?: return null
            val ctx = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
            if (ctx == EGL14.EGL_NO_CONTEXT) return null
            val surface = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
            try {
                if (surface == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(display, surface, surface, ctx)) return null
                val renderer = GLES20.glGetString(GLES20.GL_RENDERER).orEmpty()
                val max = IntArray(1).also { GLES20.glGetIntegerv(GLES20.GL_MAX_VERTEX_UNIFORM_VECTORS, it, 0) }[0]
                Log.i("Avatar3D", "GPU: $renderer, max vertex uniform vectors $max")
                return Gpu(renderer, max)
            } finally {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                EGL14.eglDestroyContext(display, ctx)
            }
        }
    }
}
