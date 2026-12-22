package co.humanome.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import co.humanome.app.body.BodyController
import co.humanome.app.body.Surround
import co.humanome.app.body.Tone
import co.humanome.app.body.Vec
import co.humanome.app.data.Atlas

/** The explorer's state: which layers are drawn, the part that is open, and what is lit. */
class ExploreModel(private val atlas: Atlas, val controller: BodyController) {
    /** Asked before a part opens; it answers no when a free reader has used the month's parts. */
    var mayOpen: (String) -> Boolean = { true }

    private val usual = atlas.systems.filter { it.on }.map { it.id }.toSet()

    var systems by mutableStateOf(usual)
        private set
    var ready by mutableStateOf(false)
        private set
    var part by mutableStateOf<Int?>(null)
        private set

    /** The rest of the body is faded so the open part stands out. */
    var focused by mutableStateOf(false)
        private set
    var hidden by mutableStateOf<Set<Int>>(emptySet())
        private set

    /** What the lit organs are called, while a condition or an answer lights them. */
    var litTitle by mutableStateOf<String?>(null)
        private set
    var moved by mutableStateOf(false)
        private set
    var sheets by mutableStateOf(false)
        private set

    /** The external genitals are drawn whatever is open or lit. */
    var genitals by mutableStateOf(false)
        private set

    /** Where the store pictures start, set by a test before or after the body has come up. */
    var demoFrame: List<Float>? = null
        set(value) {
            field = value
            if (ready) frameDemo()
        }

    private fun frameDemo() = demoFrame?.let { controller.frame(Vec(it[0], it[1], it[2]), it[3]) }

    private var lit: List<Int> = emptyList()

    /** The lit parts are organs someone asked about, not a whole system. */
    private var litLocal = false

    init {
        controller.onMoved = { moved = it }
        controller.onPick = { hit ->
            if (hit != null) open(hit.part, bring = false) else if (part != null || litTitle != null) clear()
        }
    }

    fun start() = draw()

    private fun draw(then: () -> Unit = {}) {
        val want = systems
        controller.body.prepare(want) {
            if (want != systems) return@prepare
            controller.body.show(want)
            style()
            if (!ready) {
                ready = true
                frameDemo()
            }
            then()
        }
    }

    // Layers

    fun set(system: String, on: Boolean) {
        systems = if (on) systems + system else if (systems.size > 1) systems - system else systems
        forgetHiddenPart()
        draw()
    }

    fun show(ids: Set<String>) {
        systems = ids
        forgetHiddenPart()
        draw()
    }

    private fun forgetHiddenPart() {
        val p = part ?: return
        if (atlas.parts[p].s !in systems) {
            part = null
            focused = false
        }
    }

    fun showSheets(on: Boolean) {
        sheets = on
        controller.body.showsSheets = on
    }

    fun showGenitals(on: Boolean) {
        genitals = on
        style()
    }

    fun resetLayers() {
        systems = usual
        hidden = emptySet()
        showSheets(false)
        genitals = false
        clear()
        draw()
        controller.home()
    }

    // Parts

    /** Opens a part. `bring` moves the camera to it and fades the rest, for a part reached by name. */
    fun open(i: Int, bring: Boolean) {
        val p = atlas.parts[i]
        if (!mayOpen(p.k)) return
        litTitle = null
        lit = emptyList()
        part = i
        if (bring) focused = true
        hidden = hidden - i
        systems = systems + p.s
        draw { if (bring && part == i) controller.frame(listOf(i), 2.1f, 0.09f) }
    }

    fun toggleFocus() {
        val p = part ?: return
        focused = !focused
        style()
        if (focused) controller.frame(listOf(p), 2.1f, 0.09f) else controller.home()
    }

    fun hidePart() {
        val p = part ?: return
        hidden = hidden + p
        part = null
        focused = false
        style()
    }

    fun unhide() {
        hidden = emptySet()
        style()
    }

    fun clear() {
        part = null
        focused = false
        litTitle = null
        lit = emptyList()
        style()
    }

    fun home() = controller.home()

    // Organs an answer or a condition lights

    fun light(affects: List<String>, title: String? = null) {
        val known = affects.mapNotNull { atlas.affects[it] }
        if (known.isEmpty()) return
        // A whole system beside a named organ would bury the organ.
        val local = known.filter { it.local }
        val use = local.ifEmpty { known }
        val parts = use.flatMap { it.parts }
        part = null
        focused = true
        lit = parts
        litLocal = local.isNotEmpty()
        litTitle = title ?: use.joinToString(", ") { it.label }
        systems = systems + parts.map { atlas.parts[it].s }
        draw { if (lit === parts) controller.frame(parts, 1.5f, 0.2f) }
    }

    private fun style() {
        val p = part
        controller.body.hide(if (genitals) hidden else hidden + atlas.leftOut(p, if (litLocal) lit else emptyList()))
        if (p != null) {
            controller.body.light(mapOf(p to Tone.Target), if (focused) Surround.Ghost else Surround.Solid)
        } else {
            controller.body.light(lit.associateWith { Tone.Natural }, Surround.Ghost)
        }
    }
}
