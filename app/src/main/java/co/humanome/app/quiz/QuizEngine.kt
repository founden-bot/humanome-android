package co.humanome.app.quiz

import co.humanome.app.data.Atlas
import kotlin.math.sqrt
import kotlin.random.Random

enum class QuizLevel(val id: String) { Name("name"), Find("find"), Describe("describe") }

/** One round about to start. `only` holds structures to ask instead of the set's: a review of misses. */
class QuizLaunch(val set: Atlas.QuizSet?, val level: QuizLevel, val sample: Boolean, val only: List<Int> = emptyList()) {
    val title: String get() = set?.title ?: "Review your misses"
}

/**
 * `options` holds four names, for the levels that offer them. `light` holds the parts that light as the answer (one side
 * of a pair, all of a group), and a tap on any part in `accept` is right.
 */
class QuizQuestion(val structure: Int, val options: List<String>, val answer: Int, val light: List<Int>, val accept: Set<Int>)

/** Builds rounds by the site's own rules (src/lib/atlas/quiz.ts): fair wrong answers that never overlap the right one. */
class QuizBuilder(private val atlas: Atlas) {
    private val telling: List<Set<String>> by lazy { atlas.structures.map { words(it.n) } }

    fun levels(set: Atlas.QuizSet): List<QuizLevel> = QuizLevel.entries.filter { eligible(set, it).size >= MINIMUM }

    /** The set's items a level can ask, as positions in the set. */
    fun eligible(set: Atlas.QuizSet, level: QuizLevel): List<Int> = set.items.indices.filter { i ->
        val s = atlas.structures[set.items[i]]
        when (level) {
            QuizLevel.Name -> true
            QuizLevel.Find -> s.pin != null || s.allParts.isNotEmpty()
            QuizLevel.Describe -> s.clue != null && (set.near?.getOrNull(i)?.size ?: 0) >= 3
        }
    }

    fun size(set: Atlas.QuizSet, level: QuizLevel): Int = eligible(set, level).size

    fun round(launch: QuizLaunch, misses: Set<String> = emptySet(), random: Random = Random.Default): List<QuizQuestion> {
        val set = launch.set ?: return review(launch.only, random)
        var places = eligible(set, launch.level)
        val limit = if (set.exam) atlas.rules.exam else atlas.rules.round
        if (launch.sample) {
            // The sample is the same five every time: a taste of the set, not a way through it.
            places = places.take(atlas.rules.sample)
        } else {
            places = places.shuffled(random)
            // What was missed before comes back first, up to a third of the round.
            val missed = places.filter { atlas.structures[set.items[it]].id in misses }.take(limit / 3)
            places = (missed + places.filter { it !in missed }).take(limit).shuffled(random)
        }
        return places.mapNotNull { question(set.items[it], set, it, launch.level, random) }
    }

    /** Missed structures from any set, asked by name among their own system. */
    private fun review(ids: List<Int>, random: Random): List<QuizQuestion> = ids.shuffled(random).take(atlas.rules.round).mapNotNull { i ->
        val s = atlas.structures[i]
        val home = atlas.sets.filter { !it.exam && i in it.items }.minByOrNull { it.items.size }
        val pool = home?.items ?: atlas.structures.indices.filter { atlas.structures[it].s == s.s && atlas.structures[it].pin == null }
        named(i, pool, random)
    }

    private fun question(i: Int, set: Atlas.QuizSet, place: Int, level: QuizLevel, random: Random): QuizQuestion? = when (level) {
        QuizLevel.Name -> named(i, if (set.exam) set.items.filter { atlas.structures[it].s == atlas.structures[i].s } else set.items, random)
        QuizLevel.Find -> QuizQuestion(i, emptyList(), -1, lit(i, random), atlas.structures[i].allParts.toSet())
        QuizLevel.Describe -> {
            val name = atlas.structures[i].n
            val wrong = set.near?.getOrNull(place).orEmpty().filter { it != name }.shuffled(random).take(3)
            if (wrong.size == 3) choice(i, wrong, random) else null
        }
    }

    private fun named(i: Int, pool: List<Int>, random: Random): QuizQuestion? {
        val wrong = distractors(i, pool, random).toMutableList()
        if (wrong.size < 3) {
            val s = atlas.structures[i]
            val wide = atlas.structures.indices.filter { atlas.structures[it].s == s.s && (atlas.structures[it].pin == null) == (s.pin == null) }
            for (n in distractors(i, wide, random)) if (wrong.size < 3 && n !in wrong) wrong += n
        }
        return if (wrong.size == 3) choice(i, wrong, random) else null
    }

    private fun choice(i: Int, wrong: List<String>, random: Random): QuizQuestion {
        val name = atlas.structures[i].n
        val options = (wrong + name).shuffled(random)
        return QuizQuestion(i, options, options.indexOf(name), lit(i, random), atlas.structures[i].allParts.toSet())
    }

    private fun lit(i: Int, random: Random): List<Int> {
        val s = atlas.structures[i]
        s.pin?.let { return listOf(it.part) }
        return listOfNotNull(s.left, s.right).filter { it.isNotEmpty() }.randomOrNull(random) ?: s.mid.orEmpty()
    }

    /**
     * Three wrong names: up to two that share a telling word ("Vastus lateralis" for "Vastus medialis"), the rest at
     * random. A whole and a piece of it are never offered against each other, since both would be right.
     */
    fun distractors(target: Int, pool: List<Int>, random: Random): List<String> {
        val t = atlas.structures[target]
        val own = t.allParts.toSet()
        val want = telling[target]
        val candidates = pool.filter { i ->
            val s = atlas.structures[i]
            when {
                i == target || s.n == t.n -> false
                t.pin != null && s.pin != null -> true
                else -> s.allParts.none { it in own }
            }
        }.shuffled(random)
        val picked = ArrayList<String>()
        val near = candidates.map { it to telling[it].count { w -> w in want } }.filter { it.second > 0 }.sortedByDescending { it.second }
        for ((i, _) in near) if (picked.size < 2 && atlas.structures[i].n !in picked) picked += atlas.structures[i].n
        for (i in candidates) if (picked.size < 3 && atlas.structures[i].n !in picked) picked += atlas.structures[i].n
        return picked
    }

    fun isRight(q: QuizQuestion, part: Int, point: FloatArray?): Boolean {
        val pin = atlas.structures[q.structure].pin ?: return part in q.accept
        return point != null && part == pin.part && hits(pin, point)
    }

    companion object {
        const val MINIMUM = 4

        private val filler = setOf(
            "of", "the", "and", "to", "for", "with", "muscle", "muscles", "bone", "bones", "artery", "arteries",
            "vein", "veins", "nerve", "nerves", "branch", "branches", "left", "right",
        )
        private val notWord = Regex("[^a-z0-9]+")

        fun words(name: String): Set<String> = name.lowercase().split(notWord).filter { it.length > 2 && it !in filler }.toSet()

        private fun nearest(points: List<List<Float>>, at: FloatArray): Float = points.minOfOrNull { p ->
            val x = p[0] - at[0]
            val y = p[1] - at[1]
            val z = p[2] - at[2]
            sqrt(x * x + y * y + z * z)
        } ?: Float.POSITIVE_INFINITY

        /** A bone marking is found within its reach, when no other marking of the bone lies nearer. */
        fun hits(pin: Atlas.Pin, at: FloatArray): Boolean {
            val own = nearest(listOf(pin.at) + pin.also, at)
            return own <= pin.reach && pin.rivals.all { nearest(it.points, at) >= own }
        }

        /** What a wrong tap on the bone landed on, if it is a marking. */
        fun neighbour(pin: Atlas.Pin, at: FloatArray): String? =
            pin.rivals.map { Triple(it.name, nearest(it.points, at), it.reach) }.filter { it.second <= it.third }.minByOrNull { it.second }?.first
    }
}
