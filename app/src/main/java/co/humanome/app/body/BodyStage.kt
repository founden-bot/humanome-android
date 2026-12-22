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
 * What the app's body is drawn on, behind every screen. The explorer and a quiz each have a controller, and the last one
 * shown has the stage. Android may close the app's window and make a new one while the app itself lives on (memory ran
 * short, or it was left with Back): each window brings a surface of its own, and the one in front has the stage.
 */
class BodyStage {
    /**
     * One window's surface, with a renderer of its own: it draws on a thread of its own, and what it hands the graphics
     * chip exists for that surface alone.
     */
    class Surface(context: Context, private val stage: BodyStage) : GLSurfaceView(context) {
        internal val renderer = BodyRenderer()

        init {
            setEGLContextClientVersion(3)
            setEGLConfigChooser(Smooth())
            preserveEGLContextOnPause = true
            setRenderer(renderer)
            renderMode = RENDERMODE_WHEN_DIRTY
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w <= 0 || h <= 0) return
            val scale = reduced(w, h)
            holder.setFixedSize((w * scale).roundToInt(), (h * scale).roundToInt())
            stage.fit(this)
        }
    }

    private var front: Surface? = null
    private var ground = 0xFFECEFF4.toInt()

    var width = 0
        private set
    var height = 0
        private set
    var current: BodyController? = null
        private set

    /** The window of this surface has come to the front. */
    fun resume(surface: Surface) {
        front = surface
        surface.onResume()
        fit(surface)
    }

    /** The window of this surface has gone from the front. */
    fun pause(surface: Surface) = surface.onPause()

    private fun fit(surface: Surface) {
        if (surface !== front || surface.width <= 0 || surface.height <= 0) return
        if (surface.width == width && surface.height == height) {
            current?.redraw()
            return
        }
        width = surface.width
        height = surface.height
        current?.sized()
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
        val surface = front ?: return
        val scale = reduced(width, height)
        val left = (cover.left * scale).roundToInt()
        val wide = ((width - cover.left - cover.right) * scale).roundToInt()
        surface.renderer.frame = Frame(painting, viewProjection, eye, orbit.right, orbit.up, intArrayOf(left, 0, wide, (height * scale).roundToInt()), ground)
        surface.requestRender()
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

    private companion object {
        /** A phone's densest screen has far more dots than an eye can tell apart on a turning body. */
        fun reduced(width: Int, height: Int) = min(1f, 1080f / min(width, height))
    }
}
