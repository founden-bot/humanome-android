package co.humanome.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import co.humanome.app.AppModel
import co.humanome.app.ProReason
import co.humanome.app.R
import co.humanome.app.Tutor
import co.humanome.app.Tutor.Message
import co.humanome.app.data.Atlas
import co.humanome.app.data.Site
import co.humanome.app.data.Words
import co.humanome.app.data.tr
import kotlinx.coroutines.launch

private fun starters() = listOf(tr("How does blood flow through the heart?"), tr("What does the liver do?"), tr("Why does a pinched nerve hurt?"), tr("What happens in the body during a stroke?"))

/** The conversation with the tutor. Each answer lights the organs it is about on the body beside it. */
@Composable
fun ChatPanel(app: AppModel, closes: Boolean) {
    val tutor = app.tutor
    val list = rememberLazyListState()
    // An answer is read from its start, so the question that asked it goes to the top.
    LaunchedEffect(tutor.messages.size) {
        val at = tutor.messages.indexOfLast { it is Message.Question }
        if (at >= 0) list.animateScrollToItem(at)
    }
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Ask"), Modifier.weight(1f), style = type.titleMedium, fontWeight = FontWeight.SemiBold)
            if (tutor.messages.isNotEmpty()) TextLink(tr("New chat"), enabled = !tutor.thinking) {
                tutor.startOver()
                app.explore.clear()
                app.explore.home()
            }
            if (closes) IconButton({ tutor.isOpen = false }, Modifier.testTag("close-chat")) { Sign(R.drawable.ic_down, label = tr("Close chat")) }
        }
        HorizontalDivider(color = ink.line)
        LazyColumn(Modifier.weight(1f), list, PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (tutor.messages.isEmpty() && !tutor.thinking) {
                item { Text(tr("Ask anything about the body. The answer lights up the parts it is about."), color = ink.quiet, style = type.bodyMedium) }
                items(starters()) { q ->
                    Text(q, Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(ink.patch).clickable { tutor.send(q) }.padding(14.dp), style = type.bodyMedium)
                }
            }
            items(tutor.messages) { MessageView(app, it) }
            if (tutor.thinking) item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = ink.brand, strokeWidth = 2.5.dp)
                    Text(tr("Looking at the body"), Modifier.padding(start = 12.dp), color = ink.quiet, style = type.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun MessageView(app: AppModel, message: Message) = when (message) {
    is Message.Question -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Text(message.text, Modifier.background(ink.patch, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp), style = type.bodyMedium, fontWeight = FontWeight.Medium)
    }
    is Message.Reply -> AnswerView(app, message.answer)
    is Message.Failed -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(message.why, style = type.bodyMedium)
        Chip(tr("Try again")) { app.tutor.retry(message) }
    }
    is Message.Wall -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tr("You've used your free questions"), style = type.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(tr("Pro answers up to {0} a day, and opens every quiz.", app.atlas.rules.proQuestionsPerDay), color = ink.quiet, style = type.bodyMedium)
        MainButton(tr("See Pro")) { app.proPage = ProReason.Questions }
        if (!app.tutor.signedIn) TextLink(tr("I have a Humanome account")) { app.signIn = true }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnswerView(app: AppModel, a: Tutor.Answer) {
    var reporting by rememberSaveable { mutableStateOf(false) }
    val atlas = app.atlas
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectionContainer { Text(a.text, Modifier.testTag("answer"), style = type.bodyMedium.copy(lineHeight = type.bodyMedium.fontSize * 1.55f)) }
        val organs = a.highlight.mapNotNull { id -> atlas.affects[id]?.let { id to it.label } }
        if (organs.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) { for ((id, label) in organs) Chip(label, R.drawable.ic_focus) { app.explore.light(listOf(id)) } }
        }
        // The follow-ups this app can open: a condition it holds, or a part of the body.
        for (s in a.suggestions) {
            val condition = atlas.conditions.firstOrNull { s.kind == "condition" && it.id == s.id }
            val organ = s.kind == "organ" && (s.id in atlas.partIndex || s.id in atlas.affects) && a.highlight != listOf(s.id)
            if (condition == null && !organ) continue
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable {
                val part = atlas.partIndex[s.id]
                when {
                    condition != null -> app.tutor.send(tr("What happens in the body with {0}?", Words.inside(condition.n)))
                    part != null -> app.show(part)
                    else -> app.explore.light(listOf(s.id))
                }
            }.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title(atlas, s), Modifier.weight(1f), color = ink.brand, style = type.bodyMedium)
                Sign(R.drawable.ic_go, tint = ink.brand, size = 17.dp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!a.urgent) Text(tr("AI answer, for learning only"), color = ink.quiet, style = type.bodySmall)
            TextLink(tr("Report"), Modifier.padding(start = if (a.urgent) 0.dp else 8.dp), color = ink.quiet) { reporting = true }
        }
    }
    if (reporting) ReportDialog(app, a) { reporting = false }
}

/** The service names its follow-ups in English; in another language the app's own name for the same thing is shown. */
private fun title(atlas: Atlas, s: Tutor.Suggestion): String =
    if (Words.current == null) s.label else atlas.conditions.firstOrNull { it.id == s.id }?.n ?: atlas.affects[s.id]?.label ?: atlas.partIndex[s.id]?.let { atlas.parts[it].l } ?: s.label

private fun reasons() = listOf("wrong" to tr("It is wrong"), "harmful" to tr("It could harm someone"), "offensive" to tr("It is offensive"), "other" to tr("Something else"))

/** Telling the people behind Humanome about an answer, without leaving the app. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ReportDialog(app: AppModel, a: Tutor.Answer, close: () -> Unit) {
    var reason by rememberSaveable { mutableStateOf("wrong") }
    var words by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var done by rememberSaveable { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Dialog(close) {
        Card(Modifier.semantics { testTagsAsResourceId = true }, padding = 22.dp) {
            Text(if (done) tr("Thank you") else tr("Report this answer"), style = type.titleLarge, fontWeight = FontWeight.SemiBold)
            if (done) {
                Text(tr("It is with the people who look after the tutor."), Modifier.padding(top = 6.dp, bottom = 18.dp), color = ink.quiet, style = type.bodyMedium)
                MainButton(tr("Close"), onClick = close)
                return@Card
            }
            Column(Modifier.padding(vertical = 10.dp)) {
                for ((id, label) in reasons()) Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).selectable(reason == id) { reason = id }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(reason == id, null, colors = RadioButtonDefaults.colors(selectedColor = ink.brand))
                    Text(label, Modifier.padding(start = 12.dp), style = type.bodyLarge)
                }
            }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(ink.patch).padding(14.dp)) {
                if (words.isEmpty()) Text(tr("What is wrong with it? (optional)"), color = ink.quiet, style = type.bodyMedium)
                BasicTextField(words, { words = it.take(1000) }, Modifier.fillMaxWidth().heightIn(min = 60.dp), textStyle = type.bodyMedium.copy(color = ink.text), cursorBrush = SolidColor(ink.brand))
            }
            Text(if (failed) tr("It didn't arrive. Check your connection and try again.") else tr("The question and the answer are sent with it."), Modifier.padding(vertical = 12.dp), color = if (failed) ink.wrong else ink.quiet, style = type.bodySmall)
            MainButton(if (sending) tr("Sending") else tr("Send"), Modifier.testTag("send-report"), enabled = !sending) {
                sending = true
                scope.launch {
                    done = app.tutor.report(a, reason, words)
                    failed = !done
                    sending = false
                }
            }
        }
    }
}

/** Asked once, before the first question leaves the device. */
@Composable
fun ConsentSheet(app: AppModel) {
    val context = LocalContext.current
    Sheet(tr("Before your first question"), { app.tutor.awaitingConsent = null }) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(tr("Your question is sent to Humanome and answered by an AI model, Claude, made by Anthropic. The part you have open is sent with it."), style = type.bodyLarge)
            Text(tr("Please leave out names and personal health details."), style = type.bodyLarge)
            Text(tr("Answers are for learning. They can be wrong and are not medical advice. For your own health, ask a clinician."), style = type.bodyLarge)
            TextLink(tr("Read the privacy policy")) { context.open(Site.PRIVACY) }
            MainButton(tr("Agree and ask"), Modifier.testTag("agree")) { app.tutor.agree(true) }
            QuietButton(tr("Not now"), Modifier.fillMaxWidth()) { app.tutor.awaitingConsent = null }
        }
    }
}
