package co.humanome.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import co.humanome.app.AppModel
import co.humanome.app.R
import co.humanome.app.body.Cover
import co.humanome.app.data.Atlas
import co.humanome.app.data.Site
import co.humanome.app.data.Words
import co.humanome.app.data.tr
import co.humanome.app.quiz.QuizLevel
import kotlin.math.roundToInt

private val PANEL = 390.dp

/** The body, with search and layers above it and the open part or the tutor below it (beside it on a wide screen). */
@Composable
fun ExploreScreen(app: AppModel, wide: Boolean, bar: Dp) {
    val explore = app.explore
    var searching by rememberSaveable { mutableStateOf(false) }
    var layers by rememberSaveable { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val touch = LocalHapticFeedback.current
    var below by remember { mutableIntStateOf(0) }
    var above by remember { mutableIntStateOf(0) }
    val beside = with(density) { bar.toPx().roundToInt() }
    // Read here, not in the effect: an effect alone does not run again when a measured height changes.
    val cover = if (wide) Cover(left = beside, right = with(density) { PANEL.toPx().roundToInt() }, top = above, bottom = above / 3) else Cover(top = above, bottom = below)
    SideEffect { explore.controller.cover = cover }
    LaunchedEffect(explore.part) { if (explore.part != null) touch.performHapticFeedback(HapticFeedbackType.ContextClick) }
    BackHandler(app.tutor.isOpen || explore.part != null || explore.litTitle != null) {
        if (app.tutor.isOpen) app.tutor.isOpen = false else {
            explore.clear()
            explore.home()
        }
    }
    if (wide) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Box(Modifier.fillMaxSize().turnsBody(explore.controller) { beside })
                Controls(app, { above = it }, { searching = true }, { layers = true })
            }
            Column(Modifier.width(PANEL).fillMaxHeight().background(ink.card).statusBarsPadding().navigationBarsPadding().imePadding()) {
                val i = explore.part
                Box(Modifier.weight(1f)) {
                    if (i != null && !app.tutor.isOpen) {
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp)) { PartCard(app, i, full = true) }
                    } else {
                        ChatPanel(app, closes = i != null)
                    }
                }
                Box(Modifier.padding(14.dp).clip(RoundedCornerShape(25.dp)).background(ink.patch)) { AskBar(app) { typing = it } }
            }
        }
    } else {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().turnsBody(explore.controller) { 0 })
            Controls(app, { above = it }, { searching = true }, { layers = true })
            val keys = with(density) { WindowInsets.ime.getBottom(this).toDp() }
            Column(
                Modifier.align(Alignment.BottomCenter).padding(bottom = maxOf(bar, keys)).onSizeChanged { below = it.height + with(density) { bar.roundToPx() } }
                    .padding(horizontal = 10.dp).padding(bottom = 8.dp).widthIn(max = 620.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val i = explore.part
                val lit = explore.litTitle
                if (app.tutor.isOpen) {
                    val tall by animateDpAsState(if (typing) 220.dp else 360.dp, label = "chat")
                    Box(Modifier.fillMaxWidth().height(tall).floating(RoundedCornerShape(26.dp))) { ChatPanel(app, closes = true) }
                } else if (i != null) {
                    Box(Modifier.fillMaxWidth().floating(RoundedCornerShape(26.dp)).padding(18.dp)) { PartCard(app, i, full = false) }
                } else if (lit != null) {
                    Row(Modifier.fillMaxWidth().floating(RoundedCornerShape(20.dp)).padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(lit, Modifier.weight(1f).padding(vertical = 10.dp), style = type.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        IconButton({
                            explore.clear()
                            explore.home()
                        }) { Sign(R.drawable.ic_close, size = 18.dp, label = tr("Stop highlighting")) }
                    }
                }
                Box(Modifier.fillMaxWidth().floating(RoundedCornerShape(26.dp))) { AskBar(app) { typing = it } }
            }
        }
    }
    if (searching) SearchSheet(app) { searching = false }
    if (layers) LayersSheet(app) { layers = false }
}

@Composable
private fun BoxScope.Controls(app: AppModel, onHeight: (Int) -> Unit, search: () -> Unit, layers: () -> Unit) {
    val explore = app.explore
    Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.weight(1f, fill = false).widthIn(max = 460.dp).fillMaxWidth().testTag("search").onSizeChanged { onHeight(it.height * 2) }.height(48.dp).floating(CircleShape).clickable(onClickLabel = tr("Search the body"), onClick = search).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Sign(R.drawable.ic_search, tint = ink.quiet)
            Text(tr("Search {0} parts", count(app.atlas.parts.size)), Modifier.padding(start = 10.dp), color = ink.quiet, style = type.bodyLarge, maxLines = 1)
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FloatingButton(tr("Layers"), R.drawable.ic_layers, "layers", layers)
            AnimatedVisibility(explore.moved, enter = fadeIn() + scaleIn(initialScale = 0.85f), exit = fadeOut() + scaleOut(targetScale = 0.85f)) {
                FloatingButton(tr("Back to the whole body"), R.drawable.ic_home, "home") { explore.home() }
            }
            AnimatedVisibility(explore.hidden.isNotEmpty(), enter = fadeIn() + scaleIn(initialScale = 0.85f), exit = fadeOut() + scaleOut(targetScale = 0.85f)) {
                FloatingButton(tr("Show hidden parts"), R.drawable.ic_eye, "unhide") { explore.unhide() }
            }
        }
    }
}

@Composable
private fun AskBar(app: AppModel, onTyping: (Boolean) -> Unit) {
    var question by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val part = app.explore.part?.let { app.atlas.parts[it] }
    val ready = question.trim().length >= 2 && !app.tutor.thinking
    fun send() {
        if (!ready) return
        val q = question
        question = ""
        focus.clearFocus()
        app.tutor.send(q, part)
    }
    val hint = if (part != null && !app.tutor.isOpen) {
        val name = Atlas.unsided(part.l)
        if (name.length > 22) tr("Ask about this part") else tr("Ask about the {0}", Words.inside(name))
    } else if (app.tutor.messages.isEmpty()) tr("Ask about the body") else tr("Ask a follow-up")
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).padding(vertical = 13.dp)) {
            if (question.isEmpty()) Text(hint, color = ink.quiet, style = type.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                question, { question = it.take(500) }, Modifier.fillMaxWidth().testTag("ask").onFocusChanged { onTyping(it.isFocused) }, maxLines = 4,
                textStyle = type.bodyLarge.copy(color = ink.text), cursorBrush = SolidColor(ink.brand),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }),
            )
        }
        Box(
            Modifier.padding(start = 8.dp).testTag("send-question").size(40.dp).alpha(if (ready) 1f else 0.35f).clip(CircleShape).background(ink.fill).clickable(ready, tr("Send")) { send() },
            contentAlignment = Alignment.Center,
        ) { Sign(R.drawable.ic_send, tint = Color.White, label = tr("Send")) }
    }
}

/** The open part: what it is, and what to do with it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PartCard(app: AppModel, index: Int, full: Boolean) {
    val part = app.atlas.parts[index]
    val explore = app.explore
    val context = LocalContext.current
    var more by remember(index) { mutableStateOf(false) }
    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row {
            Column(Modifier.weight(1f)) {
                Text(part.l, Modifier.testTag("part-title"), style = type.titleLarge, fontWeight = FontWeight.SemiBold)
                part.latin?.let { Text(it, style = type.bodyMedium, fontStyle = FontStyle.Italic) }
                Text(listOfNotNull(part.c, app.atlas.system(part.s)?.label).joinToString(" · "), color = ink.quiet, style = type.bodyMedium)
            }
            Box(Modifier.size(40.dp).clip(CircleShape).background(ink.patch).testTag("close-part").clickable(onClickLabel = tr("Close")) { explore.clear() }, contentAlignment = Alignment.Center) {
                Sign(R.drawable.ic_close, size = 17.dp, label = tr("Close"))
            }
        }
        val open = full || more
        Text(part.t, if (full) Modifier else Modifier.heightIn(max = 260.dp).then(if (more) Modifier.verticalScroll(rememberScrollState()) else Modifier), style = type.bodyMedium, maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
        if (open) {
            @Composable
            fun relation(label: String, parts: List<Int>) = Column {
                Text(label, Modifier.padding(bottom = 6.dp), color = ink.quiet, style = type.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (i in parts) Chip(app.atlas.parts[i].l) { explore.open(i, bring = true) } }
            }
            part.pl?.let { label -> if (part.pi != null) relation(label, listOf(part.pi)) }
            if (part.o != null) relation(tr("Other side"), listOf(part.o))
            part.cl?.let { label -> if (part.ci != null) relation(label, part.ci.take(if (full) 24 else 4)) }
            if (part.u != null && part.h != null) TextLink(tr("Text from Wikipedia, CC BY-SA 4.0"), color = ink.quiet) { context.open(Site.HOME + part.h) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(if (explore.focused) tr("Whole body") else tr("Focus"), if (explore.focused) R.drawable.ic_body else R.drawable.ic_focus) { explore.toggleFocus() }
                app.atlas.quizzes(index, 1).firstOrNull()?.let { quiz -> Chip(tr("Quiz"), R.drawable.ic_practice) { app.practise(quiz, QuizLevel.Name) } }
                Chip(null, R.drawable.ic_eye_off, label = tr("Hide")) { explore.hidePart() }
            }
            if (!full) Chip(null, if (more) R.drawable.ic_down else R.drawable.ic_up, label = if (more) tr("Less") else tr("More")) { more = !more }
        }
    }
}

/** Which systems are drawn. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun LayersSheet(app: AppModel, close: () -> Unit) {
    val explore = app.explore
    @Composable
    fun row(id: String, label: String, color: Color?, on: Boolean, change: (Boolean) -> Unit) = ListRow({ change(!on) }, Modifier.testTag("layer-$id")) {
        if (color != null) Dot(color, 16.dp)
        Text(label, Modifier.weight(1f).padding(start = if (color != null) 14.dp else 0.dp), style = type.bodyLarge)
        Switch(on, change, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = ink.fill, uncheckedTrackColor = ink.line, uncheckedBorderColor = ink.line, uncheckedThumbColor = ink.quiet))
    }
    // Clear of the status bar: a sheet that reaches it changes its height to make room, in the middle of the drag that took
    // it there, and Material 3 1.5.0 then takes every later press for the start of a drag (AnchoredDraggableState keeps
    // its dragTarget), so no switch answers.
    ModalBottomSheet(close, Modifier.statusBarsPadding(), containerColor = ink.page) {
        Column(Modifier.semantics { testTagsAsResourceId = true }.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Group(null) {
                app.atlas.systems.forEachIndexed { n, s ->
                    if (n > 0) Line()
                    row(s.id, s.label, Color(s.color), s.id in explore.systems) { explore.set(s.id, it) }
                }
            }
            Group(null, tr("The sheets that wrap muscles and organs. Off, so you see what lies under them.")) {
                row("sheets", tr("Fascia and membranes"), null, explore.sheets) { explore.showSheets(it) }
            }
            Group(null, tr("Off until you turn them on, open one of these parts, or play a quiz that asks for them.")) {
                row("genitals", tr("External genitals"), null, explore.genitals) { explore.showGenitals(it) }
            }
            QuietButton(tr("Reset the body"), Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                explore.resetLayers()
                close()
            }
        }
    }
}

private val first = listOf("heart", "brain", "liver", "stomach", "kidneys", "lungs")

/** Finding a part by any of its names. */
@Composable
private fun SearchSheet(app: AppModel, close: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val found = remember(query) { app.atlas.search(query) }
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { field.requestFocus() }
    Sheet(tr("Search"), close) {
        Column {
            SearchField(query, tr("Femur, vagus nerve, calf muscle"), Modifier.padding(horizontal = 16.dp).focusRequester(field)) { query = it }
            LazyColumn(Modifier.fillMaxSize()) {
                if (query.isBlank()) {
                    title(tr("Start with"))
                    items(first.filter { it in app.atlas.affects }) { id ->
                        ListRow({
                            close()
                            app.explore.light(listOf(id))
                        }) { Text(app.atlas.affects.getValue(id).label, style = type.bodyLarge) }
                    }
                } else if (found.isEmpty()) {
                    item { NothingFound(query) }
                } else {
                    item { Spacer(Modifier.height(8.dp)) }
                    items(found) { i ->
                        PartRow(app, i) {
                            close()
                            app.show(i)
                        }
                    }
                }
                end()
            }
        }
    }
}
