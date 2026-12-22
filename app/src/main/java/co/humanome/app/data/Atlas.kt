package co.humanome.app.data

import android.content.res.AssetManager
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
    val structures: List<Structure>,
    val sections: List<Section>,
    val levels: List<Level>,
    val sets: List<QuizSet>,
    val affects: Map<String, Affect>,
    val conditions: List<Condition>,
    val rules: Rules,
) {
    @Serializable
    data class BodySystem(val id: String, val label: String, val blurb: String, val swatch: String, val on: Boolean) {
        val color: Int get() = 0xFF000000.toInt() or (swatch.removePrefix("#").toIntOrNull(16) ?: 0x888888)
    }

    /** One named part of the 3D body. `k` is the model's own name, the part's identity everywhere. */
    @Serializable
    class Part(
        val k: String,
        val l: String,
        val s: String,
        val c: String? = null,
        val t: String,
        val u: String? = null,
        val w: String? = null,
        val o: Int? = null,
        val pl: String? = null,
        val pi: Int? = null,
        val cl: String? = null,
        val ci: List<Int>? = null,
        val h: String? = null,
        val n: List<String>? = null,
    )

    @Serializable
    class ClueRun(val t: String, val a: String? = null)

    @Serializable
    class Rival(val name: String, val points: List<List<Float>>, val reach: Float)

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
        val n: String,
        val s: String,
        val left: List<Int>? = null,
        val right: List<Int>? = null,
        val mid: List<Int>? = null,
        val r: Int? = null,
        val e: String? = null,
        val f: String? = null,
        val clue: List<ClueRun>? = null,
        val pin: Pin? = null,
    ) {
        val allParts: List<Int> get() = left.orEmpty() + right.orEmpty() + mid.orEmpty()
    }

    @Serializable
    class Section(val id: String, val title: String)

    @Serializable
    class Level(val id: String, val label: String, val blurb: String, val tier: String)

    @Serializable
    class QuizSet(
        val id: String,
        val title: String,
        val blurb: String,
        val section: String,
        val tier: String,
        val exam: Boolean = false,
        val items: List<Int>,
        val region: List<Int>? = null,
        val near: List<List<String>>? = null,
    ) {
        val isFree: Boolean get() = tier == "free"
    }

    @Serializable
    class Affect(val label: String, val local: Boolean, val parts: List<Int>)

    @Serializable
    class Condition(
        val id: String,
        val n: String,
        val m: String? = null,
        val c: String,
        val t: String,
        val a: List<String>,
        val g: List<String>? = null,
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
    private val folded: List<String> = parts.map { fold((listOf(it.l) + it.n.orEmpty() + listOfNotNull(it.c, it.w)).joinToString(" | ")) }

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

        fun fold(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(marks, "").lowercase()

        fun parse(text: String): Atlas = json.decodeFromString(serializer(), text)

        fun load(assets: AssetManager): Atlas = parse(assets.open("atlas.json").use { it.readBytes().decodeToString() })
    }
}
