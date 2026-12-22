package co.humanome.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import co.humanome.app.AppModel
import co.humanome.app.R
import co.humanome.app.data.Atlas
import co.humanome.app.data.Words
import co.humanome.app.data.tr
import co.humanome.app.quiz.QuizBuilder
import co.humanome.app.quiz.QuizLaunch
import co.humanome.app.quiz.QuizLevel
import kotlin.math.roundToInt

fun percent(share: Double): Int = (share * 100).roundToInt()

/** Every quiz, grouped as the site groups them, with what this student has done so far. */
@Composable
fun PracticeScreen(app: AppModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    val atlas = app.atlas
    chosen?.let { id ->
        atlas.sets.firstOrNull { it.id == id }?.let { return SetPage(app, it) { chosen = null } }
    }
    Column(Modifier.widthIn(max = 760.dp)) {
        TopLine(tr("Practice"), onBack = null)
        SearchField(query, tr("Cranial nerves, forearm, skull"), Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) { query = it }
        LazyColumn(Modifier.fillMaxSize(), list) {
            if (query.isBlank()) {
                item { Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Today(app) } }
                for (section in atlas.sections) {
                    val sets = atlas.sets.filter { it.section == section.id }
                    if (sets.isEmpty()) continue
                    title(section.title)
                    items(sets, key = { "${section.id}-${it.id}" }) { SetRow(app, it) { chosen = it.id } }
                }
            } else {
                val words = Atlas.fold(query).split(' ').filter { it.isNotEmpty() }
                val found = atlas.sets.filter { s -> Atlas.fold(s.title + " " + s.blurb).let { text -> words.all { it in text } } }
                if (found.isEmpty()) item { NothingFound(query) }
                items(found) { SetRow(app, it) { chosen = it.id } }
            }
            end()
        }
    }
}

@Composable
private fun SetRow(app: AppModel, set: Atlas.QuizSet, open: () -> Unit) = ListRow(open, Modifier.background(ink.card).testTag("set-${set.id}")) {
    Column(Modifier.weight(1f).padding(end = 10.dp)) {
        Text(set.title, style = type.bodyLarge, fontWeight = FontWeight.Medium)
        Text(tr("{0} structures", set.items.size), color = ink.quiet, style = type.bodyMedium)
    }
    val best = app.log.best(set.id)
    if (best != null) {
        Ring(best, 38.dp, 3.5.dp, if (best >= 0.7) ink.right else ink.brand) { Text("${percent(best)}", style = type.labelMedium, fontWeight = FontWeight.SemiBold) }
    } else if (!set.isFree && !app.pro.isOn) {
        ProMark()
    }
}

@Composable
private fun Today(app: AppModel) {
    val saved = app.log.saved
    if (saved.answered == 0) {
        val first = app.atlas.sets.firstOrNull { it.isFree } ?: return
        Card(padding = 18.dp) {
            Text(tr("Start with {0}", Words.inside(first.title)), style = type.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(tr("Parts light up on the 3D body. You name them."), Modifier.padding(top = 4.dp, bottom = 14.dp), color = ink.quiet, style = type.bodyMedium)
            MainButton(tr("Start"), Modifier.testTag("start-first")) { app.practise(first, QuizLevel.Name) }
        }
        return
    }
    Card(padding = 18.dp) {
        val streak = app.log.streak()
        Row(Modifier.fillMaxWidth()) {
            for ((n, label) in listOf("$streak" to if (streak == 1) tr("day in a row") else tr("days in a row"), count(saved.answered) to tr("answered"), "${percent(saved.right.toDouble() / saved.answered)}%" to tr("right"))) {
                Column(Modifier.weight(1f)) {
                    Text(n, style = type.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Text(label, color = ink.quiet, style = type.bodySmall)
                }
            }
        }
        if (saved.misses.size >= QuizBuilder.MINIMUM) {
            MainButton(tr("Review {0} you missed", saved.misses.size), Modifier.padding(top = 16.dp)) {
                app.play(QuizLaunch(null, QuizLevel.Name, sample = false, only = app.atlas.structures.indices.filter { app.atlas.structures[it].id in saved.misses }))
            }
        }
    }
}

private fun how(level: QuizLevel) = when (level) {
    QuizLevel.Name -> tr("A structure lights up. Pick its name.")
    QuizLevel.Find -> tr("You get the name. Tap it on the body.")
    QuizLevel.Describe -> tr("Read what it does. Pick what it is.")
}

/** One quiz: how it can be asked, and what it covers. */
@Composable
private fun SetPage(app: AppModel, set: Atlas.QuizSet, close: () -> Unit) {
    val builder = remember { QuizBuilder(app.atlas) }
    val atlas = app.atlas
    Sheet(set.title, close) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(set.blurb, color = ink.quiet, style = type.bodyMedium)
            for (level in builder.levels(set)) {
                val label = atlas.levels.firstOrNull { it.id == level.id }?.label ?: continue
                Card(Modifier.testTag("level-${level.id}"), onClick = { app.practise(set, level) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(label, style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(how(level), Modifier.padding(top = 3.dp), color = ink.quiet, style = type.bodyMedium)
                        }
                        val best = app.log.best(set.id, level)
                        if (best != null) {
                            Text("${percent(best)}%", color = if (best >= 0.7) ink.right else ink.quiet, style = type.bodyMedium, fontWeight = FontWeight.SemiBold)
                        } else if (!app.opens(set, level)) {
                            Text(tr("Try {0}", atlas.rules.sample), color = ink.brand, style = type.bodyMedium)
                        }
                        Sign(R.drawable.ic_right, Modifier.padding(start = 8.dp), ink.quiet, 18.dp)
                    }
                }
            }
            if (!app.pro.isOn && !set.isFree) Text(tr("Without Pro you get the same {0} questions of this quiz each time.", atlas.rules.sample), color = ink.quiet, style = type.bodySmall)
            Text(tr("What it covers"), Modifier.padding(top = 8.dp), style = type.titleMedium, fontWeight = FontWeight.SemiBold)
            val names = set.items.map { atlas.structures[it].n }
            Text(names.take(40).joinToString(", ") + if (names.size > 40) tr(", and {0} more", names.size - 40) else "", color = ink.quiet, style = type.bodyMedium)
        }
    }
}
