package com.google.android.filament

/**
 * Tells when a frame is really drawn. SceneView leaves a frame out while the graphics chip is still busy with the ones before,
 * and says nothing about it. This is in Filament's own package because only there a [Renderer] can be made.
 */
internal class WatchedRenderer(renderer: Renderer, private val onDraw: () -> Unit) : Renderer(renderer.engine, renderer.nativeObject) {
    override fun beginFrame(swapChain: SwapChain, frameTimeNanos: Long): Boolean =
        super.beginFrame(swapChain, frameTimeNanos).also { if (it) onDraw() }
}
