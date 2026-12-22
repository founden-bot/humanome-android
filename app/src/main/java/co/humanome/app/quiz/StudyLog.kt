package co.humanome.app.quiz

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate

/** What a student has practised, kept on this device: best scores, the structures missed, and the days studied. */
class StudyLog(file: File) {
    constructor(context: Context) : this(File(context.filesDir, "study-log.json"))

    @Serializable
    data class Best(val right: Int, val asked: Int, val rounds: Int) {
        val share: Double get() = if (asked == 0) 0.0 else right.toDouble() / asked
    }

    /**
     * `best`: "set|level" to its best round. `misses`: structure id to the times it still has to be answered right (a miss
     * sets two, each right answer takes one away).
     */
    @Serializable
    data class Saved(
        val best: Map<String, Best> = emptyMap(),
        val misses: Map<String, Int> = emptyMap(),
        val days: List<String> = emptyList(),
        val answered: Int = 0,
        val right: Int = 0,
    )

    private val store = AtomicFile(file)
    private val json = Json { ignoreUnknownKeys = true }

    var saved by mutableStateOf(runCatching { json.decodeFromString(Saved.serializer(), store.readFully().decodeToString()) }.getOrDefault(Saved()))
        private set

    private fun save(now: Saved) {
        saved = now
        val out = runCatching { store.startWrite() }.getOrNull() ?: return
        try {
            out.write(json.encodeToString(Saved.serializer(), now).toByteArray())
            store.finishWrite(out)
        } catch (_: java.io.IOException) {
            store.failWrite(out)
        }
    }

    fun answered(structure: String, right: Boolean, today: LocalDate = LocalDate.now()) {
        val left = saved.misses[structure]
        val misses = when {
            !right -> saved.misses + (structure to 2)
            left == null -> saved.misses
            left > 1 -> saved.misses + (structure to left - 1)
            else -> saved.misses - structure
        }
        val day = today.toString()
        save(
            saved.copy(
                misses = misses,
                days = if (saved.days.lastOrNull() == day) saved.days else saved.days + day,
                answered = saved.answered + 1,
                right = saved.right + if (right) 1 else 0,
            ),
        )
    }

    fun finished(set: String, level: QuizLevel, right: Int, asked: Int) {
        val key = "$set|${level.id}"
        val had = saved.best[key]
        val round = Best(right, asked, 1)
        val best = if (had == null || round.share >= had.share) round else had
        save(saved.copy(best = saved.best + (key to best.copy(rounds = (had?.rounds ?: 0) + 1))))
    }

    fun best(set: String, level: QuizLevel): Double? = saved.best["$set|${level.id}"]?.share

    /** The best score of a set at any level. */
    fun best(set: String): Double? = QuizLevel.entries.mapNotNull { best(set, it) }.maxOrNull()

    /** Days in a row up to today, or up to yesterday while today is still open. */
    fun streak(today: LocalDate = LocalDate.now()): Int {
        val days = saved.days.toSet()
        var d = if (today.toString() in days) today else today.minusDays(1)
        var n = 0
        while (d.toString() in days) {
            n++
            d = d.minusDays(1)
        }
        return n
    }

    fun erase() = save(Saved())
}
