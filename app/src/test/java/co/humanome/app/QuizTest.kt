package co.humanome.app

import co.humanome.app.data.Atlas
import co.humanome.app.data.Words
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

    /** The stores' age ratings rest on this: the external genitals are drawn when someone asks for them, never before. */
    @Test
    fun theExternalGenitalsAreDrawnOnlyWhenAskedFor() {
        fun part(key: String) = atlas.partIndex.getValue(key)
        val testis = part("Testis.l")
        val usual = atlas.leftOut(open = null)
        assertTrue(listOf("Glans penis", "Testis.l", "Testis.r", "Urogenital region.l").all { part(it) in usual })
        assertFalse(part("Prostate") in usual || part("Urinary bladder") in usual)
        assertEquals(usual, atlas.leftOut(open = part("Prostate")))
        assertTrue(atlas.leftOut(open = testis).isEmpty())
        // An organ someone asks about is lit whole, and brings nothing else with it.
        assertFalse(atlas.leftOut(null, atlas.affects.getValue("reproductive").parts).any { it in atlas.affects.getValue("reproductive").parts })
        assertTrue(testis in atlas.leftOut(null, atlas.affects.getValue("bladder").parts))
        for (set in atlas.sets) for (level in builder.levels(set)) {
            val asked = builder.round(QuizLaunch(set, level, false), random = Random(3)).map { it.structure }
            val needs = asked.any { s -> atlas.structures[s].allParts.any { it in usual } }
            assertEquals("${set.id} ${level.id}", if (needs) emptySet<Int>() else usual, atlas.leftOut(asked))
        }
        assertEquals(usual, atlas.leftOut(atlas.sets.first { it.id == "major-bones" }.items))
        assertTrue(atlas.leftOut(atlas.sets.first { it.id == "male-reproductive" }.items).isEmpty())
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

    /** Every language the app declares holds every text, and asks fair quizzes in it. */
    @Test
    fun everyLanguageIsWhole() {
        val languages = Regex("android:name=\"(\\w\\w)").findAll(File("src/main/res/xml/languages.xml").readText()).map { it.groupValues[1] }.filter { it != "en" }.toList()
        assertEquals(6, languages.size)
        for (language in languages) {
            assertTrue(language, File("src/main/res/values-$language/strings.xml").readText().contains(">$language<"))
            val words = Words.parse(File("src/main/assets/text-$language.json").readText())
            val said = Atlas.parse(File("src/main/assets/atlas.json").readText())
            val english = said.parts.map { it.t } + said.structures.mapNotNull { it.f } + said.conditions.map { it.t } + said.sets.flatMap { listOf(it.title, it.blurb) } + said.parts.map { it.l } + said.structures.map { it.n }
            val lost = english.distinct().filter { it !in words.words }
            assertTrue("$language lacks ${lost.size}: ${lost.take(3)}", lost.isEmpty())
            for (text in words.ui.entries + words.words.entries) {
                assertFalse("$language: ${text.key}", text.value.isBlank())
                assertEquals("$language: ${text.key}", places(text.key), places(text.value))
            }
            said.speak(words)
            val builder = QuizBuilder(said)
            for (set in said.sets) for (level in builder.levels(set)) {
                assertEquals("$language ${set.id}", QuizBuilder(atlas).levels(atlas.sets.first { it.id == set.id }), builder.levels(set))
                for (q in builder.round(QuizLaunch(set, level, false), random = Random(5))) {
                    val s = said.structures[q.structure]
                    if (level == QuizLevel.Find) continue
                    assertEquals("$language ${set.id} ${q.options}", 4, q.options.toSet().size)
                    assertEquals(s.n, q.options[q.answer])
                    if (level == QuizLevel.Describe) assertFalse("$language tells ${s.n}", s.clue.orEmpty().any { it.a == null && Regex("(?<!\\p{L})${Regex.escape(s.n)}(?!\\p{L})", RegexOption.IGNORE_CASE).containsMatchIn(it.t) })
                }
            }
            // Found by its name in English and in Latin as well as in the app's own language.
            for (query in listOf("femur", "vagus", said.structures.first { it.id == "heart" }.n)) assertTrue("$language $query", said.search(query).isNotEmpty())
            if (language == "fr") assertTrue("coeur", said.search("coeur").isNotEmpty())
            if (language == "de") assertTrue("fuss", said.search("fussknochen").isNotEmpty())
        }
    }

    private fun places(text: String) = Regex("\\{\\d\\}").findAll(text).map { it.value }.sorted().toList()

    private companion object {
        val atlas: Atlas = Atlas.parse(File("src/main/assets/atlas.json").readText())
    }
}
