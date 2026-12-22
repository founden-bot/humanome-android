package co.humanome.app.body

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

class Vec(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec) = Vec(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec) = Vec(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = Vec(x * k, y * k, z * k)
    fun cross(o: Vec) = Vec(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun dot(o: Vec) = x * o.x + y * o.y + z * o.z
    val length: Float get() = sqrt(dot(this))
    fun unit(): Vec = this * (1 / max(length, 1e-9f))
}

class Bounds(val center: Vec, val radius: Float)

fun radians(degrees: Float): Float = degrees * PI.toFloat() / 180

/**
 * Where the camera is: a turntable around a point, eased toward its goal so every move, a drag or a jump to a part, is the
 * same smooth motion. The numbers are the iPhone app's.
 */
class Orbit(val target: Vec, val yaw: Float, val pitch: Float, val distance: Float) {
    fun copy(target: Vec = this.target, yaw: Float = this.yaw, pitch: Float = this.pitch, distance: Float = this.distance) = Orbit(target, yaw, pitch, distance)

    /** From the point looked at to the eye. */
    val direction: Vec get() = Vec(sin(yaw) * cos(pitch), sin(pitch), cos(yaw) * cos(pitch))
    val right: Vec get() = (direction * -1f).cross(UP).unit()
    val up: Vec get() = right.cross(direction * -1f)

    /** The same view, reached from `from` the short way round. */
    fun near(from: Orbit): Orbit {
        var y = yaw
        while (y - from.yaw > PI) y -= 2 * PI.toFloat()
        while (y - from.yaw < -PI) y += 2 * PI.toFloat()
        return copy(yaw = y)
    }

    fun eased(goal: Orbit, k: Float) = Orbit(
        target + (goal.target - target) * k,
        yaw + (goal.yaw - yaw) * k,
        pitch + (goal.pitch - pitch) * k,
        distance * (goal.distance / distance).pow(k),
    )

    fun isNear(o: Orbit) = (target - o.target).length < 0.0004f && abs(yaw - o.yaw) < 0.0008f && abs(pitch - o.pitch) < 0.0008f && abs(distance / o.distance - 1) < 0.0008f

    companion object {
        val UP = Vec(0f, 1f, 0f)
        val home = Orbit(Vec(0f, 0.865f, 0.012f), 0.32f, 0.06f, 3.55f)

        fun framing(center: Vec, radius: Float, aspect: Float, fov: Float, from: Orbit, direction: Vec? = null): Orbit {
            val half = radians(fov) / 2
            val narrow = min(half, atan(tan(half) * max(aspect, 0.2f)))
            val distance = (radius / sin(narrow) * 1.22f).coerceIn(0.16f, 6.5f)
            var yaw = from.yaw
            var pitch = from.pitch
            if (direction != null) {
                val n = direction.unit()
                yaw = atan2(n.x, n.z)
                pitch = asin(n.y).coerceIn(-1.35f, 1.35f)
            } else if (center.z < -0.045f && radius < 0.3f) {
                // A part on the back of the body is looked at from behind.
                yaw = if (center.x >= 0) PI.toFloat() - 0.35f else -PI.toFloat() + 0.35f
                pitch = 0.05f
            } else if (radius < 0.3f) {
                yaw = (center.x * 5).coerceIn(-0.75f, 0.75f) + 0.12f
                pitch = 0.05f
            }
            return Orbit(center, yaw, pitch, distance).near(from)
        }
    }
}
