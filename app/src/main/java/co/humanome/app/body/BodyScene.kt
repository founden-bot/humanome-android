package co.humanome.app.body

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

enum class Tone(val color: Int?) { Natural(null), Target(0x12B5D9), Right(0x1FA971), Wrong(0xE23B4E) }

/** How the parts that are not lit are drawn while something is. */
enum class Surround { Ghost, Solid }

/** What one layer draws: runs of indices (first, count) seen whole, as a ghost, and as the see-through skin. */
class LayerDraw(val mesh: SystemMesh, val solid: IntArray, val ghost: IntArray, val skin: IntArray)

/** Marks on a bone: where, how large, and in what colour. */
class Pins(val at: List<Vec>, val size: Float, val color: Int)

/** Everything the renderer needs of a body but the camera. `looks` holds four bytes a part: its colour and its own glow. */
class Painting(val layers: List<LayerDraw>, val looks: ByteArray, val pins: Pins?)

/**
 * The 3D body: which layers are drawn, which parts are lit, and what is hidden. One per place that shows a body (the
 * explorer, a quiz round); the meshes are shared.
 */
class BodyScene(private val library: BodyLibrary, private val partCount: Int, private val scope: CoroutineScope) {
    /** Told after every change of what is drawn. */
    var onChange: () -> Unit = {}

    private var visible: Set<String> = emptySet()
    private var hidden: Set<Int> = emptySet()
    private var only: Set<Int>? = null
    private var lit: Map<Int, Tone> = emptyMap()
    private var surround = Surround.Solid
    private var pins: Pins? = null
    private var stale = true
    private var made: Painting? = null

    /** The fascia, pleura and omentum wrap what a student came to see, so they are drawn only when asked for. */
    var showsSheets = false
        set(value) {
            if (field != value) {
                field = value
                changed()
            }
        }

    /** Reads what a set of layers needs off the main thread, then calls back on it. */
    fun prepare(systems: Set<String>, done: () -> Unit) {
        if (systems.all { library.ready(it) != null }) return done()
        scope.launch {
            withContext(Dispatchers.IO) { systems.forEach { library.mesh(it) } }
            done()
        }
    }

    private fun changed() {
        stale = true
        onChange()
    }

    fun show(systems: Set<String>) {
        visible = systems
        changed()
    }

    fun light(parts: Map<Int, Tone>, surround: Surround) {
        lit = parts
        this.surround = if (parts.isEmpty()) Surround.Solid else surround
        changed()
    }

    fun hide(parts: Set<Int>) {
        hidden = parts
        changed()
    }

    /** Draws these parts and nothing else (null: everything). */
    fun isolate(parts: Set<Int>?) {
        only = parts
        changed()
    }

    fun pin(pins: Pins?) {
        this.pins = pins
        changed()
    }

    private enum class Pass { Out, Solid, Ghost, Skin }

    private fun pass(p: PartMesh): Pass {
        val tone = lit[p.index]
        return when {
            p.index in hidden || only?.contains(p.index) == false -> Pass.Out
            p.isSheet && !showsSheets && tone == null && only == null -> Pass.Out
            tone != null -> Pass.Solid
            surround == Surround.Ghost -> Pass.Ghost
            p.system == "skin" -> Pass.Skin
            else -> Pass.Solid
        }
    }

    /** Neighbouring parts drawn the same way become one run, so a whole layer is one call to the graphics chip. */
    private class Runs {
        private val out = ArrayList<Int>()
        fun add(first: Int, count: Int) {
            if (out.isNotEmpty() && out[out.size - 2] + out.last() == first) out[out.size - 1] += count else {
                out += first
                out += count
            }
        }

        fun toArray() = out.toIntArray()
    }

    fun painting(): Painting {
        made?.takeIf { !stale }?.let { return it }
        val looks = ByteArray(LOOK_WIDTH * ((partCount + LOOK_WIDTH - 1) / LOOK_WIDTH) * 4)
        val layers = visible.mapNotNull { library.ready(it) }.map { mesh ->
            val runs = Pass.entries.map { Runs() }
            for (p in mesh.parts) {
                val how = pass(p)
                if (how == Pass.Out) continue
                runs[how.ordinal].add(p.first, p.count)
                val tone = lit[p.index]
                val color = tone?.color ?: p.color
                val glow = when (tone) {
                    null -> if (p.system == "nervous") 0.2f else 0.05f
                    Tone.Natural -> 0.24f
                    else -> 0.34f
                }
                val at = p.index * 4
                looks[at] = (color shr 16).toByte()
                looks[at + 1] = (color shr 8).toByte()
                looks[at + 2] = color.toByte()
                looks[at + 3] = (glow * 255).toInt().toByte()
            }
            LayerDraw(mesh, runs[Pass.Solid.ordinal].toArray(), runs[Pass.Ghost.ordinal].toArray(), runs[Pass.Skin.ordinal].toArray())
        }
        return Painting(layers, looks, pins).also {
            made = it
            stale = false
        }
    }

    // Where things are

    fun bounds(parts: Collection<Int>): Bounds? {
        val want = parts.toHashSet()
        val lo = FloatArray(3) { Float.POSITIVE_INFINITY }
        val hi = FloatArray(3) { Float.NEGATIVE_INFINITY }
        for (system in visible) for (p in library.ready(system)?.parts.orEmpty()) {
            if (p.index !in want) continue
            for (a in 0..2) {
                lo[a] = min(lo[a], p.box[a])
                hi[a] = max(hi[a], p.box[a + 3])
            }
        }
        if (lo[0].isInfinite()) return null
        val l = Vec(lo[0], lo[1], lo[2])
        val h = Vec(hi[0], hi[1], hi[2])
        return Bounds((l + h) * 0.5f, (h - l).length / 2)
    }

    class Hit(val part: Int, val at: Vec)

    /**
     * The part a line of sight meets first, passing through what is see-through (a ghosted part, a covering sheet when
     * something lies behind it), as the site's explorer does.
     */
    fun hit(eye: Vec, ray: Vec): Hit? {
        var best: PartMesh? = null
        var bestAt = Float.POSITIVE_INFINITY
        var fallback: PartMesh? = null
        var fallbackAt = Float.POSITIVE_INFINITY
        for (system in visible) {
            val mesh = library.ready(system) ?: continue
            for (p in mesh.parts) {
                if (pass(p) == Pass.Out) continue
                val enters = enter(p.box, eye, ray)
                val through = p.isSheet || (surround == Surround.Ghost && lit[p.index] == null)
                if (enters >= if (through) min(bestAt, fallbackAt) else bestAt) continue
                val t = meet(mesh, p, eye, ray)
                if (through) {
                    if (t < fallbackAt) {
                        fallbackAt = t
                        fallback = p
                    }
                } else if (t < bestAt) {
                    bestAt = t
                    best = p
                }
            }
        }
        val part = best ?: fallback ?: return null
        return Hit(part.index, eye + ray * if (best != null) bestAt else fallbackAt)
    }

    /** How far along the ray it enters a box, or infinity when it misses it. */
    private fun enter(b: FloatArray, eye: Vec, ray: Vec): Float {
        var near = 0f
        var far = Float.POSITIVE_INFINITY
        for (a in 0..2) {
            val o = if (a == 0) eye.x else if (a == 1) eye.y else eye.z
            val d = if (a == 0) ray.x else if (a == 1) ray.y else ray.z
            if (d > -1e-9f && d < 1e-9f) {
                if (o < b[a] || o > b[a + 3]) return Float.POSITIVE_INFINITY
                continue
            }
            val t0 = (b[a] - o) / d
            val t1 = (b[a + 3] - o) / d
            near = max(near, min(t0, t1))
            far = min(far, max(t0, t1))
        }
        return if (near <= far) near else Float.POSITIVE_INFINITY
    }

    /** How far along the ray it meets a part's surface from the front (worked out in the file's own whole numbers). */
    private fun meet(m: SystemMesh, p: PartMesh, eye: Vec, ray: Vec): Float {
        val sx = 65535 / m.size[0]
        val sy = 65535 / m.size[1]
        val sz = 65535 / m.size[2]
        val ox = (eye.x - m.lo[0]) * sx
        val oy = (eye.y - m.lo[1]) * sy
        val oz = (eye.z - m.lo[2]) * sz
        val dx = ray.x * sx
        val dy = ray.y * sy
        val dz = ray.z * sz
        val v = m.vertices
        val ix = m.indices
        var best = Float.POSITIVE_INFINITY
        var i = p.first * 4
        val end = i + p.count * 4
        while (i < end) {
            val a = ix.getInt(i) * SystemMesh.STRIDE
            val b = ix.getInt(i + 4) * SystemMesh.STRIDE
            val c = ix.getInt(i + 8) * SystemMesh.STRIDE
            i += 12
            val ax = (v.getShort(a).toInt() and 0xFFFF).toFloat()
            val ay = (v.getShort(a + 2).toInt() and 0xFFFF).toFloat()
            val az = (v.getShort(a + 4).toInt() and 0xFFFF).toFloat()
            val e1x = (v.getShort(b).toInt() and 0xFFFF) - ax
            val e1y = (v.getShort(b + 2).toInt() and 0xFFFF) - ay
            val e1z = (v.getShort(b + 4).toInt() and 0xFFFF) - az
            val e2x = (v.getShort(c).toInt() and 0xFFFF) - ax
            val e2y = (v.getShort(c + 2).toInt() and 0xFFFF) - ay
            val e2z = (v.getShort(c + 4).toInt() and 0xFFFF) - az
            val px = dy * e2z - dz * e2y
            val py = dz * e2x - dx * e2z
            val pz = dx * e2y - dy * e2x
            val det = e1x * px + e1y * py + e1z * pz
            // A surface turned away from the eye is not the one touched.
            if (det <= 1e-6f) continue
            val tx = ox - ax
            val ty = oy - ay
            val tz = oz - az
            val u = tx * px + ty * py + tz * pz
            if (u < 0 || u > det) continue
            val qx = ty * e1z - tz * e1y
            val qy = tz * e1x - tx * e1z
            val qz = tx * e1y - ty * e1x
            val w = dx * qx + dy * qy + dz * qz
            if (w < 0 || u + w > det) continue
            val t = (e2x * qx + e2y * qy + e2z * qz) / det
            if (t > 0 && t < best) best = t
        }
        return best
    }

    companion object {
        const val LOOK_WIDTH = 64
    }
}
