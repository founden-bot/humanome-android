package co.humanome.app.data

import android.content.res.AssetManager
import co.humanome.app.quiz.QuizBuilder
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json
import java.text.Normalizer

/**
 * The body's reference, exactly as the site and the iPhone app have it: atlas.json, exported from the site's own modules.
 * Nothing about anatomy is written in this app.
 */
@Serializable
class Atlas(
    val systems: List<BodySystem>,
    val parts: List<Part>,
    /** The external genitals: drawn only when asked for, see [leftOut]. */
    val onAsk: Set<Int>,
    val structures: List<Structure>,
    val sections: List<Section>,
    val levels: List<Level>,
    val sets: List<QuizSet>,
    val affects: Map<String, Affect>,
    val conditions: List<Condition>,
    val rules: Rules,
) {
    @Serializable
    data class BodySystem(val id: String, var label: String, var blurb: String, val swatch: String, val on: Boolean) {
        val color: Int get() = 0xFF000000.toInt() or (swatch.removePrefix("#").toIntOrNull(16) ?: 0x888888)
    }

    /** One named part of the 3D body. `k` is the model's own name, the part's identity everywhere. */
    @Serializable
    class Part(
        val k: String,
        var l: String,
        val s: String,
        var c: String? = null,
        var t: String,
        val u: String? = null,
        var w: String? = null,
        val o: Int? = null,
        var pl: String? = null,
        val pi: Int? = null,
        var cl: String? = null,
        val ci: List<Int>? = null,
        val h: String? = null,
        var n: List<String>? = null,
    ) {
        /** The Latin name, where the app's language has another one for it. */
        @Transient
        var latin: String? = null
    }

    @Serializable
    class ClueRun(val t: String, val a: String? = null)

    @Serializable
    class Rival(var name: String, val points: List<List<Float>>, val reach: Float)

    @Serializable
    class Pin(
        val part: Int,
        val context: List<Int>,
        val at: List<Float>,
        val also: List<List<Float>>,
        val dir: List<Float>,
        val reach: Float,
        val rivals: List<Rival>,
    )

    /** One thing a student names: a part, a pair, or several parts asked as one. */
    @Serializable
    class Structure(
        val id: String,
        var n: String,
        val s: String,
        val left: List<Int>? = null,
        val right: List<Int>? = null,
        val mid: List<Int>? = null,
        val r: Int? = null,
        var e: String? = null,
        var f: String? = null,
        var clue: List<ClueRun>? = null,
        val pin: Pin? = null,
    ) {
        val allParts: List<Int> get() = left.orEmpty() + right.orEmpty() + mid.orEmpty()
    }

    @Serializable
    class Section(val id: String, var title: String)

    @Serializable
    class Level(val id: String, var label: String, var blurb: String, val tier: String)

    @Serializable
    class QuizSet(
        val id: String,
        var title: String,
        var blurb: String,
        val section: String,
        val tier: String,
        val exam: Boolean = false,
        val items: List<Int>,
        val region: List<Int>? = null,
        var near: List<List<String>>? = null,
    ) {
        val isFree: Boolean get() = tier == "free"
    }

    @Serializable
    class Affect(var label: String, val local: Boolean, val parts: List<Int>)

    @Serializable
    class Condition(
        val id: String,
        var n: String,
        var m: String? = null,
        var c: String,
        var t: String,
        val a: List<String>,
        var g: List<String>? = null,
    )

    @Serializable
    class Rules(
        val round: Int,
        val exam: Int,
        val sample: Int,
        val freeParts: Int,
        val windowDays: Int,
        val freeQuestions: Int,
        val proQuestionsPerDay: Int,
        val quizStructures: Int,
    )

    @Transient
    val partIndex: Map<String, Int> = parts.withIndex().associate { it.value.k to it.index }

    /** Every name of a part in one line, as a search reads it. */
    @Transient
    private var folded: List<String> = wholes().let { of -> parts.mapIndexed { i, p -> names(p) + of[i].orEmpty() } }

    /** The telling words of each structure's English name, which a quiz's wrong answers are chosen by: it is equally hard in every language. */
    @Transient
    val telling: List<Set<String>> = structures.map { QuizBuilder.words(it.n) }

    /**
     * The whole a part belongs to, by its number: the heart is drawn as its chambers and valves, and a search for "heart"
     * has to find them. Only for wholes of three parts and more.
     */
    private fun wholes(): Map<Int, String> {
        val of = HashMap<Int, String>()
        for (s in structures) if (s.pin == null && s.allParts.size > 2) for (i in s.allParts) of[i] = of[i].orEmpty() + " | " + fold(listOfNotNull(s.n, s.e).joinToString(" | "))
        return of
    }

    private fun names(p: Part) = fold((listOf(p.l) + p.n.orEmpty() + listOfNotNull(p.c, p.w, p.latin)).joinToString(" | "))

    /** What a view of the body leaves out: the external genitals, unless one of them is open. One that is lit is drawn. */
    fun leftOut(open: Int?, lit: List<Int> = emptyList()): Set<Int> = if (open in onAsk) emptySet() else onAsk - lit.toSet()

    /**
     * The same for a quiz round. A round that asks for one of them shows them all from its first question, so the body
     * never gives an answer away.
     */
    fun leftOut(asking: List<Int>): Set<Int> = if (asking.any { s -> structures[s].allParts.any { it in onAsk } }) emptySet() else onAsk

    /** Puts everything it says into the words' language. What the words lack stays English. */
    fun speak(words: Words): Atlas {
        fun put(s: String) = words.words[s] ?: s
        fun fit(s: String?, set: (String) -> Unit) = s?.let { set(put(it)) }
        for (x in systems) {
            x.label = put(x.label)
            x.blurb = put(x.blurb)
        }
        for (p in parts) {
            p.latin = words.latin[unsided(p.l)]
            p.l = put(p.l)
            p.t = put(p.t)
            fit(p.c) { p.c = it }
            // Where a language has one word for both, the everyday name says nothing more.
            if (p.c.equals(unsided(p.l), true)) p.c = null
            fit(p.w) { p.w = it }
            fit(p.pl) { p.pl = it }
            fit(p.cl) { p.cl = it }
            p.n = p.n?.map(::put)
        }
        for (x in structures) {
            x.n = put(x.n)
            fit(x.e) { x.e = it }
            if (x.e.equals(x.n, true)) x.e = null
            fit(x.f) { x.f = it }
            words.clues[x.id]?.let { clue -> x.clue = clue.mapIndexed { i, t -> if (i % 2 == 0) ClueRun(t) else ClueRun("", t) }.filter { it.t.isNotEmpty() || it.a != null } }
            for (r in x.pin?.rivals.orEmpty()) r.name = put(r.name)
        }
        for (x in sections) x.title = put(x.title)
        for (x in levels) {
            x.label = put(x.label)
            x.blurb = put(x.blurb)
        }
        for (x in sets) {
            x.title = put(x.title)
            x.blurb = put(x.blurb)
            x.near = x.near?.map { it.map(::put) }
        }
        for (x in affects.values) x.label = put(x.label)
        for (x in conditions) {
            x.n = put(x.n)
            x.c = put(x.c)
            x.t = put(x.t)
            fit(x.m) { x.m = it }
            x.g = x.g?.map(::put)
        }
        // A search finds a part by its name in the app's language, in English and in Latin.
        val of = wholes()
        folded = folded.mapIndexed { i, english -> names(parts[i]) + of[i].orEmpty() + " | " + english }
        return this
    }

    fun system(id: String): BodySystem? = systems.firstOrNull { it.id == id }

    /** Parts whose names hold every word of the query, whole-name and word-start matches first. */
    fun search(query: String, limit: Int = 60): List<Int> {
        val q = fold(query).trim()
        val words = q.split(notWord).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val hits = ArrayList<Pair<Int, Int>>()
        for ((i, text) in folded.withIndex()) {
            if (!words.all { text.contains(it) }) continue
            var score = text.length / 8
            if (text.startsWith(q)) score -= 60
            if (text.contains(" | $q")) score -= 40
            if (words.all { text.startsWith(it) || text.contains(" $it") }) score -= 25
            // A student who types a muscle's name wants the muscle, not the sheet or the patch of skin over it.
            if (parts[i].s == "skin" || (text.contains("fascia") && !q.contains("fascia"))) score += 80
            hits += score to i
        }
        return hits.sortedWith(compareBy({ it.first }, { parts[it.second].l })).take(limit).map { it.second }
    }

    /** The quizzes a part is asked in, free ones first, then the shortest. */
    fun quizzes(part: Int, limit: Int = 3): List<QuizSet> =
        sets.filter { s -> !s.exam && s.items.any { part in structures[it].allParts } }
            .sortedWith(compareBy({ !it.isFree }, { it.items.size })).take(limit)

    companion object {
        private val notWord = Regex("[^\\p{L}\\p{N}]+")
        private val marks = Regex("\\p{M}+")
        private val json = Json { ignoreUnknownKeys = true }

        private val side = Regex("\\s*\\((left|right|izq\\.|der\\.|esq\\.|dir\\.|gauche|droite|sx|dx|links|rechts)\\)$")

        /** A name without the side it carries in brackets, "(left)" or "(links)". */
        fun unsided(name: String): String = name.replace(side, "")

        /** As people type it: without accents, and "coeur" for "cœur". */
        fun fold(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(marks, "").lowercase().replace("œ", "oe").replace("æ", "ae").replace("ß", "ss")

        fun parse(text: String): Atlas = json.decodeFromString(serializer(), text)

        fun load(assets: AssetManager): Atlas = parse(assets.open("atlas.json").use { it.readBytes().decodeToString() }).also { a -> Words.current?.let(a::speak) }
    }
}
