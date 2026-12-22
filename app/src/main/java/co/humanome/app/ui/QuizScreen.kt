package co.humanome.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import co.humanome.app.AppModel
import co.humanome.app.ProReason
import co.humanome.app.R
import co.humanome.app.body.Cover
import co.humanome.app.data.tr
import co.humanome.app.quiz.QuizBuilder
import co.humanome.app.quiz.QuizLaunch
import co.humanome.app.quiz.QuizLevel
import co.humanome.app.quiz.QuizRound
import co.humanome.app.quiz.QuizRound.Phase
import co.humanome.app.quiz.Rating
import kotlinx.coroutines.delay

/** A round on the 3D body, from its first question to its score. */
@Composable
fun QuizScreen(app: AppModel, round: QuizRound, wide: Boolean) {
    BackHandler { app.endQuiz() }
    if (round.phase is Phase.Done) return ScoreScreen(app, round)
    val density = LocalDensity.current
    val touch = LocalHapticFeedback.current
    var above by remember { mutableIntStateOf(0) }
    var below by remember { mutableIntStateOf(0) }
    LaunchedEffect(round.phase) {
        when (val p = round.phase) {
            is Phase.Answered -> touch.performHapticFeedback(if (p.right) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
            is Phase.Aimed -> touch.performHapticFeedback(HapticFeedbackType.ContextClick)
            else -> Unit
        }
    }
    val cover = if (wide) Cover(right = with(density) { 400.dp.roundToPx() }, top = above, bottom = above / 3) else Cover(top = above, bottom = below)
    SideEffect { round.controller.cover = cover }
    if (wide) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Box(Modifier.fillMaxSize().turnsBody(round.controller) { 0 })
                Header(app, round, Modifier.onSizeChanged { above = it.height })
            }
            Column(Modifier.width(400.dp).fillMaxHeight().background(ink.card).statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(22.dp)) { Question(app, round, true) }
        }
    } else {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().turnsBody(round.controller) { 0 })
            Header(app, round, Modifier.onSizeChanged { above = it.height })
            Box(
                Modifier.align(Alignment.BottomCenter).onSizeChanged { below = it.height }.navigationBarsPadding().padding(start = 10.dp, end = 10.dp, bottom = 8.dp, top = 6.dp)
                    .widthIn(max = 620.dp).fillMaxWidth().floating(RoundedCornerShape(26.dp)).padding(18.dp),
            ) { Question(app, round, false) }
        }
    }
}

@Composable
private fun Header(app: AppModel, round: QuizRound, modifier: Modifier) = Row(
    modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    FloatingButton(tr("Close quiz"), R.drawable.ic_close, "close-quiz") { app.endQuiz() }
    Column(Modifier.weight(1f).floating(RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text(round.launch.title, Modifier.weight(1f), style = type.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(tr("{0} of {1}", round.index + 1, round.questions.size), color = ink.quiet, style = type.bodyMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (i in round.questions.indices) {
                val color = round.results.getOrNull(i)?.let { if (it.right) ink.right else ink.wrong } ?: ink.text.copy(alpha = if (i == round.index) 0.5f else 0.14f)
                Box(Modifier.weight(1f).height(4.dp).background(color, CircleShape))
            }
        }
    }
}

@Composable
private fun Question(app: AppModel, round: QuizRound, wide: Boolean) {
    val s = round.structure
    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val phase = round.phase
        if (phase is Phase.Answered) {
            Row {
                Sign(if (phase.right) R.drawable.ic_ok else R.drawable.ic_wrong, tint = if (phase.right) ink.right else ink.wrong, size = 27.dp, label = if (phase.right) tr("Right") else tr("Not quite"))
                Column(Modifier.padding(start = 12.dp)) {
                    Text(s.n, Modifier.testTag("verdict"), style = type.titleLarge, fontWeight = FontWeight.SemiBold)
                    s.e?.let { Text(it, color = ink.quiet, style = type.bodyMedium) }
                    phase.said?.let { Text(tr("You chose {0}", it), color = ink.quiet, style = type.bodyMedium) }
                }
            }
            s.f?.let { Text(it, style = type.bodyMedium, maxLines = if (wide) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis) }
            MainButton(if (round.index + 1 == round.questions.size) tr("See your score") else tr("Next"), Modifier.testTag("next")) { round.next() }
            return@Column
        }
        when (round.launch.level) {
            QuizLevel.Name -> Text(if (s.pin == null) tr("What is lit?") else tr("What does the pin mark?"), style = type.titleLarge, fontWeight = FontWeight.SemiBold)
            QuizLevel.Find -> Column {
                Text(tr("Find"), color = ink.quiet, style = type.bodyMedium)
                Text(s.n, style = type.headlineSmall, fontWeight = FontWeight.SemiBold)
            }
            QuizLevel.Describe -> Text(
                buildAnnotatedString {
                    for (run in s.clue.orEmpty()) if (run.a == null) append(run.t) else withStyle(SpanStyle(ink.brand, fontWeight = FontWeight.Bold)) { append("_____") }
                },
                Modifier.heightIn(max = if (wide) 320.dp else 150.dp).verticalScroll(rememberScrollState()), style = type.bodyMedium,
            )
        }
        if (round.launch.level == QuizLevel.Find) {
            if (phase is Phase.Aimed) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuietButton(tr("Hide it"), Modifier.weight(1f)) { round.hideAimed() }
                    MainButton(tr("Choose this"), Modifier.weight(1f).testTag("choose")) { round.chooseAimed() }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Tap it on the body. Drag to turn, pinch to zoom."), Modifier.weight(1f).padding(end = 10.dp), color = ink.quiet, style = type.bodyMedium)
                    QuietButton(tr("Show me"), Modifier.testTag("show-me"), enabled = round.ready) { round.giveUp() }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                round.question.options.forEachIndexed { i, name ->
                    Box(
                        Modifier.testTag("option-$i").fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(ink.patch).clickable(round.ready) { round.choose(i) }.heightIn(min = 48.dp).padding(horizontal = 15.dp, vertical = 10.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) { Text(name, style = type.bodyLarge) }
                }
            }
        }
    }
}

/** The score, what to look at again, and the next thing worth doing. */
@Composable
private fun ScoreScreen(app: AppModel, round: QuizRound) = Page {
    val atlas = app.atlas
    val builder = remember { QuizBuilder(atlas) }
    val total = round.questions.size
    val share = if (total == 0) 0.0 else round.rightCount.toDouble() / total
    val set = round.launch.set
    val activity = LocalActivity.current
    LaunchedEffect(round) {
        // After the score has been read, so the store's sheet does not cover it.
        delay(2500)
        if (activity != null) Rating.ask(activity, app.log.saved.best.values.sumOf { it.rounds }, share)
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.align(Alignment.End)) { FloatingButton(tr("Close"), R.drawable.ic_close, "close-score") { app.endQuiz() } }
            Ring(share, 136.dp, 11.dp, if (share >= 0.7) ink.right else ink.brand) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${round.rightCount}", Modifier.testTag("score"), style = type.displayMedium, fontWeight = FontWeight.SemiBold)
                    Text(tr("of {0}", total), color = ink.quiet, style = type.bodyMedium)
                }
            }
            Text(round.launch.title, style = type.headlineSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            val missed = round.missed
            Text(if (missed.isEmpty()) tr("Every one right.") else if (missed.size == 1) tr("One to look at again.") else tr("{0} to look at again.", missed.size), color = ink.quiet, style = type.bodyLarge)
            if (set != null && round.launch.sample && !app.pro.isOn) {
                Card(padding = 18.dp) {
                    Text(tr("That was {0} of {1} structures", total, builder.size(set, round.launch.level)), style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(tr("Pro opens the whole quiz, and all {0} quizzes at every level.", atlas.sets.size), Modifier.padding(top = 4.dp, bottom = 14.dp), color = ink.quiet, style = type.bodyMedium)
                    MainButton(tr("See Pro"), Modifier.testTag("see-pro")) {
                        app.proPage = when (round.launch.level) {
                            QuizLevel.Name -> ProReason.Quizzes
                            QuizLevel.Find -> ProReason.Find
                            QuizLevel.Describe -> ProReason.Describe
                        }
                    }
                }
            } else if (set != null) {
                MainButton(tr("Another round")) { app.play(QuizLaunch(set, round.launch.level, sample = false)) }
                val next = builder.levels(set).firstOrNull { it != round.launch.level && app.log.best(set.id, it) == null }
                val label = atlas.levels.firstOrNull { it.id == next?.id }?.label
                if (next != null && label != null) QuietButton(tr("Try {0}", label), Modifier.fillMaxWidth()) { app.practise(set, next) }
            } else {
                MainButton(tr("Done")) { app.endQuiz() }
            }
            if (missed.isNotEmpty()) Column(Modifier.fillMaxWidth()) {
                Text(tr("Look at these again"), Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp), style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                Card(padding = 0.dp) {
                    missed.forEachIndexed { n, i ->
                        val s = atlas.structures[i]
                        if (n > 0) Line()
                        ListRow({
                            app.endQuiz()
                            s.r?.let(app::show)
                        }) {
                            Column(Modifier.weight(1f)) {
                                Text(s.n, style = type.bodyLarge)
                                s.e?.let { Text(it, color = ink.quiet, style = type.bodyMedium) }
                            }
                            Sign(R.drawable.ic_right, tint = ink.quiet, size = 18.dp)
                        }
                    }
                }
            }
        }
    }
}
