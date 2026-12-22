package co.humanome.app

import co.humanome.app.data.Atlas
import co.humanome.app.quiz.QuizBuilder
import co.humanome.app.quiz.QuizLaunch
import co.humanome.app.quiz.QuizLevel
import co.humanome.app.quiz.Rating
import co.humanome.app.quiz.StudyLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

class QuizTest {
    private val builder = QuizBuilder(atlas)

    @Test
    fun everyQuizCanBeAskedAtEveryLevelItOffers() {
        for (set in atlas.sets) for (level in builder.levels(set)) for (sample in listOf(false, true)) {
            val round = builder.round(QuizLaunch(set, level, sample), random = Random(7))
            val limit = if (sample) atlas.rules.sample else if (set.exam) atlas.rules.exam else atlas.rules.round
            assertEquals("${set.id} ${level.id} $sample", minOf(limit, builder.size(set, level)), round.size)
            for (q in round) {
                assertTrue("${set.id} lights nothing", q.light.isNotEmpty())
                if (level == QuizLevel.Find) continue
                val name = atlas.structures[q.structure].n
                assertEquals(4, q.options.toSet().size)
                assertEquals(name, q.options[q.answer])
            }
        }
    }

    @Test
    fun aWrongNameIsNeverPartOfTheRightOne() {
        val random = Random(11)
        for (set in atlas.sets.filter { !it.exam }) for (i in set.items) {
            val own = atlas.structures[i].allParts.toSet()
            if (atlas.structures[i].pin != null) continue
            for (name in builder.distractors(i, set.items, random)) {
                val clear = set.items.filter { atlas.structures[it].n == name }.any { j -> atlas.structures[j].allParts.none { it in own } }
                assertTrue("$name beside ${atlas.structures[i].n}", clear)
            }
        }
    }

    @Test
    fun theSampleIsTheSameFive() {
        val set = atlas.sets.first { !it.isFree }
        val a = builder.round(QuizLaunch(set, QuizLevel.Name, true), random = Random(1)).map { it.structure }
        val b = builder.round(QuizLaunch(set, QuizLevel.Name, true), random = Random(2)).map { it.structure }
        assertEquals(a, b)
    }

    @Test
    fun aMarkingIsFoundWhereItIs() {
        val pinned = atlas.structures.filter { it.pin != null }
        assertTrue(pinned.isNotEmpty())
        for (s in pinned) assertTrue(s.n, QuizBuilder.hits(s.pin!!, s.pin.at.toFloatArray()))
    }

    @Test
    fun searchFindsTheMuscleBeforeItsFascia() {
        for ((query, start) in listOf("femur" to "Femur", "vagus" to "Vagus", "biceps brachii" to "Long head of biceps brachii", "aorta" to "A")) {
            val first = atlas.search(query).firstOrNull()?.let { atlas.parts[it].l }.orEmpty()
            assertTrue("$query gives $first", first.startsWith(start) && !first.contains("fascia", ignoreCase = true))
        }
        assertTrue(atlas.search("zzzz").isEmpty())
    }

    @Test
    fun aRatingIsAskedOnlyAfterDoingWellAndSeldom() {
        val day = 86_400_000L
        val now = 1_800_000_000_000L
        assertTrue(Rating.isTime(3, 0.8, 0, now))
        assertTrue(!Rating.isTime(2, 1.0, 0, now))
        assertTrue(!Rating.isTime(9, 0.7, 0, now))
        assertTrue(!Rating.isTime(9, 1.0, now - 119 * day, now))
        assertTrue(Rating.isTime(9, 1.0, now - 121 * day, now))
    }

    @Test
    fun theLogKeepsMissesScoresAndDays() {
        val file = File.createTempFile("log", ".json").also { it.delete() }
        val log = StudyLog(file)
        val day = LocalDate.of(2026, 12, 22)
        log.answered("heart", false, day.minusDays(1))
        log.answered("heart", true, day)
        assertEquals(1, log.saved.misses["heart"])
        log.answered("heart", true, day)
        assertFalse("heart" in log.saved.misses)
        assertEquals(2, log.streak(day))
        assertEquals(2, log.streak(day.plusDays(1)))
        assertEquals(0, log.streak(day.plusDays(2)))
        log.finished("bones", QuizLevel.Name, 7, 10)
        log.finished("bones", QuizLevel.Name, 4, 10)
        assertEquals(0.7, log.best("bones")!!, 0.0001)
        assertEquals(2, log.saved.best["bones|name"]!!.rounds)
    }

    private companion object {
        val atlas: Atlas = Atlas.parse(File("src/main/assets/atlas.json").readText())
    }
}
