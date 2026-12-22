package co.humanome.app.quiz

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import co.humanome.app.body.BodyController
import co.humanome.app.body.BodyScene
import co.humanome.app.body.Pins
import co.humanome.app.body.Surround
import co.humanome.app.body.Tone
import co.humanome.app.body.Vec
import co.humanome.app.data.Atlas
import kotlin.math.max

/** One round being played: the question on the body, the answer given, and what came of it. */
class QuizRound(val launch: QuizLaunch, private val atlas: Atlas, private val log: StudyLog, val controller: BodyController) {
    sealed interface Phase {
        data object Asking : Phase

        /** Find it: a part (or a point on a bone) is aimed at, not yet chosen. */
        class Aimed(val hit: BodyScene.Hit) : Phase
        class Answered(val right: Boolean, val said: String?) : Phase
        data object Done : Phase
    }

    class Result(val structure: Int, val right: Boolean)

    private val builder = QuizBuilder(atlas)
    val questions: List<QuizQuestion> = builder.round(launch, log.saved.misses.keys)
    var index by mutableIntStateOf(0)
        private set
    var phase by mutableStateOf<Phase>(if (questions.isEmpty()) Phase.Done else Phase.Asking)
        private set
    val results = mutableStateListOf<Result>()
    var ready by mutableStateOf(false)
        private set
    private var away: Set<Int> = emptySet()
    private val out: Set<Int> = atlas.leftOut(questions.map { it.structure })

    val question: QuizQuestion get() = questions[index]
    val structure: Atlas.Structure get() = atlas.structures[question.structure]
    val rightCount: Int get() = results.count { it.right }
    val missed: List<Int> get() = results.filter { !it.right }.map { it.structure }

    init {
        controller.onPick = ::tapped
    }

    fun start() {
        if (questions.isNotEmpty()) show()
    }

    private fun vec(p: List<Float>) = Vec(p[0], p[1], p[2])

    private fun show() {
        away = emptySet()
        val at = index
        // Vessels, nerves, muscles and organs are read against the bones.
        val want = if (structure.s == "skin") setOf("skin") else setOf(structure.s, "skeleton")
        controller.body.prepare(want) {
            if (index != at) return@prepare
            controller.body.show(want)
            controller.body.hide(out)
            controller.body.pin(null)
            ready = true
            pose()
        }
    }

    /** Shows the question as its level asks it. */
    private fun pose() {
        val body = controller.body
        val pin = structure.pin
        if (pin != null) {
            body.isolate(pin.context.toSet())
            body.light(emptyMap(), Surround.Solid)
            val named = launch.level == QuizLevel.Name
            body.bounds(pin.context)?.let { controller.frame(it.center, it.radius, if (named) vec(pin.dir) else Vec(0.25f, 0.12f, 1f)) }
            if (named) mark(listOf(vec(pin.at)), Tone.Target)
            return
        }
        body.isolate(null)
        if (launch.level == QuizLevel.Name) {
            body.light(question.light.associateWith { Tone.Target }, Surround.Ghost)
            controller.frame(question.light, 2.4f, 0.13f)
            return
        }
        body.light(emptyMap(), Surround.Solid)
        val region = launch.set?.region.orEmpty()
        if (launch.level == QuizLevel.Find && region.size > 1) {
            body.isolate(region.toSet())
            controller.frame(region, 1.1f, 0.1f)
        } else {
            controller.home()
        }
    }

    private fun mark(at: List<Vec>, tone: Tone) {
        val around = structure.pin?.let { controller.body.bounds(it.context)?.radius } ?: 0.2f
        controller.body.pin(Pins(at, max(0.0018f, around * 0.02f), tone.color ?: 0))
    }

    private fun tapped(hit: BodyScene.Hit?) {
        if (launch.level != QuizLevel.Find || !ready || !(phase is Phase.Asking || phase is Phase.Aimed)) return
        if (hit == null) {
            phase = Phase.Asking
            controller.body.pin(null)
            controller.body.light(emptyMap(), Surround.Solid)
            return
        }
        phase = Phase.Aimed(hit)
        if (structure.pin != null) mark(listOf(hit.at), Tone.Target) else controller.body.light(mapOf(hit.part to Tone.Target), Surround.Solid)
    }

    /** Takes what is aimed at off the body, to reach what lies under it. */
    fun hideAimed() {
        val aimed = phase as? Phase.Aimed ?: return
        away = away + aimed.hit.part
        phase = Phase.Asking
        controller.body.pin(null)
        controller.body.light(emptyMap(), Surround.Solid)
        controller.body.hide(away + out)
    }

    fun chooseAimed() {
        val hit = (phase as? Phase.Aimed)?.hit ?: return
        val at = floatArrayOf(hit.at.x, hit.at.y, hit.at.z)
        val right = builder.isRight(question, hit.part, at)
        val pin = structure.pin
        val said = if (right) null else pin?.let { QuizBuilder.neighbour(it, at) } ?: atlas.parts[hit.part].l
        judge(right, said, if (right || pin != null) null else hit.part)
    }

    fun choose(option: Int) {
        if (phase !is Phase.Asking) return
        val right = option == question.answer
        judge(right, if (right) null else question.options[option], null)
    }

    fun giveUp() = judge(false, null, null)

    private fun judge(right: Boolean, said: String?, wrong: Int?) {
        if (phase is Phase.Answered || phase is Phase.Done) return
        results += Result(question.structure, right)
        log.answered(structure.id, right)
        phase = Phase.Answered(right, said)
        val body = controller.body
        body.hide(out)
        val pin = structure.pin
        if (pin != null) {
            mark((listOf(pin.at) + pin.also).map(::vec), Tone.Right)
            body.bounds(pin.context)?.let { controller.frame(it.center, it.radius, vec(pin.dir)) }
            return
        }
        val tones = question.light.associateWith { Tone.Right } + if (wrong != null) mapOf(wrong to Tone.Wrong) else emptyMap()
        body.isolate(null)
        body.light(tones, Surround.Ghost)
        controller.frame(tones.keys, 2.2f, 0.13f)
    }

    fun next() {
        if (index + 1 >= questions.size) {
            val set = launch.set
            if (set != null && !launch.sample) log.finished(set.id, launch.level, rightCount, questions.size)
            phase = Phase.Done
            return
        }
        index += 1
        phase = Phase.Asking
        show()
    }
}
