package co.humanome.app

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import co.humanome.app.body.BodyController
import co.humanome.app.body.BodyLibrary
import co.humanome.app.body.BodyStage
import co.humanome.app.data.Atlas
import co.humanome.app.data.Site
import co.humanome.app.data.Words
import co.humanome.app.pro.Pro
import co.humanome.app.quiz.QuizLaunch
import co.humanome.app.quiz.QuizLevel
import co.humanome.app.quiz.QuizRound
import co.humanome.app.quiz.StudyLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class Humanome : Application() {
    /** Null for the moment it takes to read the atlas at the first start. */
    var model by mutableStateOf<AppModel?>(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var language = ""

    override fun onCreate() {
        super.onCreate()
        open()
    }

    /** The app's language can be changed in the device's settings while the app is still in memory. */
    override fun onConfigurationChanged(now: Configuration) {
        super.onConfigurationChanged(now)
        open()
    }

    private fun open() {
        // Android picks the app's best language for this person's settings, as it does for any resource.
        val now = getString(R.string.language)
        if (now == language) return
        language = now
        model?.pro?.close()
        model = null
        scope.launch {
            val atlas = withContext(Dispatchers.IO) {
                Words.current = Words.load(assets, now)
                Atlas.load(assets)
            }
            if (language == now) model = AppModel(this@Humanome, atlas, scope)
        }
    }
}

enum class Tab { Body, Practice, Library, You }

/** Why the Pro page opened: it says what the person was reaching for. */
enum class ProReason { Quizzes, Find, Describe, Parts, Questions, Plain }

/** What the whole app shares, and the moves that cross its tabs. */
class AppModel(context: Context, val atlas: Atlas, val scope: CoroutineScope) {
    var tab by mutableStateOf(Tab.Body)
    var proPage by mutableStateOf<ProReason?>(null)
    var quiz by mutableStateOf<QuizRound?>(null)
    var signIn by mutableStateOf(false)

    private val density = context.resources.displayMetrics.density
    private val library = BodyLibrary(context.assets, atlas)
    private val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)
    private val allowance = PartAllowance(prefs)

    val stage = BodyStage()
    val site = Site(context)
    val log = StudyLog(context)
    val tutor = Tutor(site, prefs, scope)
    val pro = Pro(context, site, scope)
    val explore = ExploreModel(atlas, controller())

    init {
        explore.mayOpen = { key ->
            (pro.isOn || allowance.open(key, atlas.rules.freeParts, atlas.rules.windowDays)).also { if (!it) proPage = ProReason.Parts }
        }
        tutor.onAnswer = { explore.light(it.highlight) }
        tutor.onAllowance = { pro.web = it }
        pro.onClaimed = { tutor.refresh() }
        pro.start()
        scope.launch { tutor.refresh() }
        explore.start()
    }

    private fun controller() = BodyController(stage, library, atlas.parts.size, scope, density)

    /** The screen tests open the app in a known state. */
    fun demo(intent: Intent) {
        if (!BuildConfig.DEBUG) return
        intent.getStringExtra("layers")?.let { explore.show(it.split(',').toSet()) }
        intent.getStringExtra("frame")?.split(',')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 4 }?.let { explore.demoFrame = it }
        if (intent.getBooleanExtra("pro", false)) pro.demo = true
    }

    /** Opens a part on the 3D body from anywhere in the app. */
    fun show(part: Int) {
        tab = Tab.Body
        tutor.isOpen = false
        explore.open(part, bring = true)
    }

    fun show(condition: Atlas.Condition) {
        tab = Tab.Body
        tutor.isOpen = false
        explore.light(condition.a, condition.n)
    }

    fun ask(question: String) {
        tab = Tab.Body
        tutor.send(question)
    }

    /** Whether a quiz is open to this person in full. */
    fun opens(set: Atlas.QuizSet, level: QuizLevel) = pro.isOn || (set.isFree && level == QuizLevel.Name)

    /** Starts a quiz: whole where it is open to this person, its five-question sample where it is Pro. */
    fun practise(set: Atlas.QuizSet, level: QuizLevel) = play(QuizLaunch(set, level, sample = !opens(set, level)))

    fun play(launch: QuizLaunch) {
        quiz = QuizRound(launch, atlas, log, controller()).also {
            stage.show(it.controller)
            it.start()
        }
    }

    fun endQuiz() {
        quiz = null
        stage.show(explore.controller)
    }
}

/** The parts a free reader has opened in the last weeks, counted once each. Pro has no count. */
class PartAllowance(private val prefs: android.content.SharedPreferences) {
    /** Both sides of a pair are one part. */
    private fun same(k: String) = if (k.endsWith(".l") || k.endsWith(".r")) k.dropLast(2) else k

    fun open(part: String, limit: Int, days: Int): Boolean {
        val now = System.currentTimeMillis()
        val opened = prefs.getStringSet(KEY, emptySet()).orEmpty()
            .mapNotNull { e -> e.substringBefore('|').toLongOrNull()?.let { it to e.substringAfter('|') } }
            .filter { it.first > now - days * 86_400_000L }
        val k = same(part)
        if (opened.any { it.second == k }) return true
        if (opened.size >= limit) return false
        prefs.edit { putStringSet(KEY, (opened + (now to k)).map { "${it.first}|${it.second}" }.toSet()) }
        return true
    }

    private companion object {
        const val KEY = "parts.opened"
    }
}
