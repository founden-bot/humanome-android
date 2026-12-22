package co.humanome.app.body

import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLExt
import android.opengl.GLSurfaceView
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import kotlin.math.min
import kotlin.math.roundToInt

/** What covers the surface at its sides (nothing is drawn there) and above and below the body (it is drawn on, but clear of it). */
data class Cover(val left: Int = 0, val top: Int = 0, val right: Int = 0, val bottom: Int = 0)

/**
 * The one surface the app draws a body on, behind every screen. The explorer and a quiz each have a controller; the last
 * one shown has the surface.
 */
class BodyStage {
    private var view: GLSurfaceView? = null
    private val renderer = BodyRenderer()
    private var scale = 1f
    private var ground = 0xFFECEFF4.toInt()

    var width = 0
        private set
    var height = 0
        private set
    var current: BodyController? = null
        private set

    fun surface(context: Context): GLSurfaceView = GLSurfaceView(context).also {
        it.setEGLContextClientVersion(3)
        it.setEGLConfigChooser(Smooth())
        it.preserveEGLContextOnPause = true
        it.setRenderer(renderer)
        it.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        it.importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        it.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ -> sized(r - l, b - t) }
        view = it
    }

    private fun sized(w: Int, h: Int) {
        if (w <= 0 || h <= 0 || (w == width && h == height)) return
        width = w
        height = h
        // A phone's densest screen has far more dots than an eye can tell apart on a turning body.
        scale = min(1f, 1080f / min(w, h))
        view?.holder?.setFixedSize((w * scale).roundToInt(), (h * scale).roundToInt())
        current?.sized()
    }

    fun pause() = view?.onPause()

    fun resume() {
        view?.onResume()
        current?.redraw()
    }

    fun ground(color: Int) {
        if (ground == color) return
        ground = color
        current?.redraw()
    }

    fun show(controller: BodyController) {
        if (current === controller) return
        current = controller
        controller.sized()
    }

    fun draw(from: BodyController, painting: Painting, viewProjection: FloatArray, eye: Vec, orbit: Orbit, cover: Cover) {
        if (from !== current || width == 0) return
        val left = (cover.left * scale).roundToInt()
        val wide = ((width - cover.left - cover.right) * scale).roundToInt()
        renderer.frame = Frame(painting, viewProjection, eye, orbit.right, orbit.up, intArrayOf(left, 0, wide, (height * scale).roundToInt()), ground)
        view?.requestRender()
    }

    /** Smooth edges (four samples a dot) where the graphics chip offers them, plain ones where it does not. */
    private class Smooth : GLSurfaceView.EGLConfigChooser {
        override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
            for (samples in intArrayOf(4, 2, 0)) for (depth in intArrayOf(24, 16)) {
                val want = intArrayOf(
                    EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, depth,
                    EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
                    EGL10.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL10.EGL_SAMPLES, samples, EGL10.EGL_NONE,
                )
                val found = arrayOfNulls<EGLConfig>(1)
                val count = IntArray(1)
                if (egl.eglChooseConfig(display, want, found, 1, count) && count[0] > 0) found[0]?.let { return it }
            }
            error("no OpenGL ES 3 surface")
        }
    }
}
