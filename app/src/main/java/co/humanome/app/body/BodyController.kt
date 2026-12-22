package co.humanome.app.body

import android.opengl.Matrix
import android.view.Choreographer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/**
 * Turns touches into camera moves and picks, and eases every move. It draws only while something moves, so a still body
 * costs no battery.
 */
class BodyController(private val stage: BodyStage, library: BodyLibrary, partCount: Int, private val scope: CoroutineScope, private val density: Float) {
    val body = BodyScene(library, partCount, scope).also { it.onChange = ::redraw }

    /** A touch on the body: the part under it and the point on its surface, or null beside the body. */
    var onPick: (BodyScene.Hit?) -> Unit = {}

    /** Whether the camera has been moved away from where the app last put it. */
    var onMoved: (Boolean) -> Unit = {}

    /** The phone asks for less motion: the camera then jumps. */
    var still = false

    var cover = Cover()
        set(new) {
            val old = field
            if (new == old) return
            field = new
            // What is framed is framed again once the space around it is known or changes shape. A card that opens below
            // only moves the body up (see `shift`), so the body keeps its size under a student's finger.
            if (new.top != old.top || new.left != old.left || new.right != old.right || old.bottom == 0) framed?.let { goal = it().near(current) }
            wake()
        }
        set(value) {
            if (field == value) return
            field = value
            framed?.let { goal = it().near(current) }
            wake()
        }

    private var current = Orbit.home
    private var goal = Orbit.home
    private var shift = 0f
    private var framed: (() -> Orbit)? = ::homeOrbit
    private var touching = false
    private var ticking = false
    private var last = 0L
    private var pick: Job? = null

    // Framing

    private val width: Float get() = max(1, stage.width - cover.left - cover.right).toFloat()
    private val height: Float get() = max(1, stage.height).toFloat()
    private val clear: Float get() = max(0.25f, (height - cover.top - cover.bottom) / height)

    /** The lens and shape of the part of the view nothing covers. */
    private val lens: Float get() = Math.toDegrees(2.0 * atan(tan(radians(FOV) / 2) * clear)).toFloat()
    private val aspect: Float get() = width / (height * clear)

    private fun homeOrbit(): Orbit {
        val half = tan(radians(lens) / 2)
        // The whole figure, 1.72 tall and about 0.62 wide with its arms, with a little air around it.
        return Orbit.home.copy(distance = max(0.93f / half, 0.36f / (half * aspect)))
    }

    fun home() = go(::homeOrbit)

    fun frame(center: Vec, radius: Float, direction: Vec? = null) {
        val from = goal
        go { Orbit.framing(center, radius, aspect, lens, from, direction) }
    }

    /** Frames parts with room around them, so a student sees where on the body they are. */
    fun frame(parts: Collection<Int>, room: Float = 1.9f, least: Float = 0.1f) {
        val b = body.bounds(parts) ?: return home()
        frame(b.center, if (b.radius > 0.6f) b.radius else max(least, b.radius * room))
    }

    private fun go(to: () -> Orbit) {
        framed = to
        goal = to().near(current)
        if (still) current = goal
        onMoved(false)
        wake()
    }

    fun sized() {
        framed?.let {
            goal = it().near(current)
            current = goal
            shift = wantedShift()
        }
        redraw()
    }

    // Motion

    private val tick = Choreographer.FrameCallback(::tick)

    private fun wake() {
        if (ticking) return
        ticking = true
        last = 0
        Choreographer.getInstance().postFrameCallback(tick)
    }

    private fun wantedShift() = (cover.bottom - cover.top) / 2f / height

    private fun tick(now: Long) {
        val dt = if (last == 0L) 1 / 60f else ((now - last) / 1e9f).coerceIn(0.001f, 0.05f)
        last = now
        current = current.eased(goal, 1 - exp(-dt * if (touching) 26f else 7.5f))
        val want = wantedShift()
        shift += (want - shift) * (1 - exp(-dt * 9))
        if (!touching && current.isNear(goal) && abs(want - shift) < 0.0005f) {
            current = goal
            shift = want
            ticking = false
        }
        redraw()
        if (ticking) Choreographer.getInstance().postFrameCallback(tick)
    }

    private class View(val eye: Vec, val matrix: FloatArray)

    /** The camera now. `shift` moves the subject up the screen to clear what covers it below. */
    private fun view(): View {
        val drop = current.up * (2 * current.distance * tan(radians(FOV) / 2) * shift)
        val at = current.target - drop
        val eye = at + current.direction * current.distance
        val look = FloatArray(16)
        val project = FloatArray(16)
        val both = FloatArray(16)
        Matrix.setLookAtM(look, 0, eye.x, eye.y, eye.z, at.x, at.y, at.z, 0f, 1f, 0f)
        Matrix.perspectiveM(project, 0, FOV, width / height, max(0.01f, current.distance * 0.04f), 30f)
        Matrix.multiplyMM(both, 0, project, 0, look, 0)
        return View(eye, both)
    }

    fun redraw() {
        if (stage.current !== this) return
        val v = view()
        stage.draw(this, body.painting(), v.matrix, v.eye, current, cover)
    }

    // Touches (points in the surface's own pixels)

    private fun moved() {
        framed = null
        onMoved(true)
        wake()
    }

    fun touch(down: Boolean) {
        touching = down
        wake()
    }

    fun turn(x: Float, y: Float) {
        val per = 3.4f / min(width, height)
        goal = goal.copy(yaw = goal.yaw - x * per, pitch = (goal.pitch + y * per).coerceIn(-1.45f, 1.45f))
        moved()
    }

    /** It coasts to a stop after a flick. */
    fun fling(x: Float, y: Float) = turn(x * 0.10f, y * 0.05f)

    fun move(x: Float, y: Float) {
        val per = 2 * goal.distance * tan(radians(FOV) / 2) / height
        val to = goal.target - goal.right * (x * per) + goal.up * (y * per)
        goal = goal.copy(target = Vec(to.x.coerceIn(-0.7f, 0.7f), to.y.coerceIn(-0.05f, 1.8f), to.z.coerceIn(-0.4f, 0.4f)))
        moved()
    }

    fun zoom(by: Float) {
        goal = goal.copy(distance = (goal.distance / max(0.2f, by)).coerceIn(0.12f, 7f))
        moved()
    }

    fun tap(x: Float, y: Float) {
        val eye = view().eye
        val half = tan(radians(FOV) / 2)
        val forward = current.direction * -1f
        val right = current.right
        val up = current.up
        fun ray(px: Float, py: Float): Vec {
            val u = ((px - cover.left) / width * 2 - 1) * half * width / height
            val v = (1 - py / height * 2) * half
            return (forward + right * u + up * v).unit()
        }
        // A finger is wider than a nerve: the point itself first, then a small ring around it.
        val rays = listOf(ray(x, y)) + (0 until 8).map { ray(x + 11 * density * cos(it * PI / 4).toFloat(), y + 11 * density * sin(it * PI / 4).toFloat()) }
        pick?.cancel()
        pick = scope.launch {
            val hit = withContext(Dispatchers.Default) { rays.firstNotNullOfOrNull { body.hit(eye, it) } }
            onPick(hit)
        }
    }

    companion object {
        const val FOV = 32f
    }
}
