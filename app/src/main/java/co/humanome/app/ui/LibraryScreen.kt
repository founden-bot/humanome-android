package co.humanome.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import co.humanome.app.AppModel
import co.humanome.app.data.Atlas
import co.humanome.app.data.Words
import co.humanome.app.data.tr

/** The reference: every part by system, and the conditions the body can show. */
@Composable
fun LibraryScreen(app: AppModel) {
    val atlas = app.atlas
    var query by rememberSaveable { mutableStateOf("") }
    var system by rememberSaveable { mutableStateOf<String?>(null) }
    var condition by rememberSaveable { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    atlas.conditions.firstOrNull { it.id == condition }?.let { return ConditionPage(app, it) { condition = null } }
    system?.let(atlas::system)?.let { return SystemPage(app, it) { system = null } }

    @Composable
    fun row(c: Atlas.Condition) = ListRow({ condition = c.id }, Modifier.background(ink.card).testTag("condition-${c.id}")) { Text(c.n, style = type.bodyLarge) }
    Column(Modifier.widthIn(max = 760.dp)) {
        TopLine(tr("Library"), onBack = null)
        SearchField(query, tr("Parts and conditions"), Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) { query = it }
        LazyColumn(Modifier.fillMaxSize(), list) {
            if (query.isBlank()) {
                title(tr("Body systems"))
                items(atlas.systems) { s ->
                    ListRow({ system = s.id }, Modifier.background(ink.card).testTag("system-${s.id}")) {
                        Dot(Color(s.color), 16.dp)
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(s.label, style = type.bodyLarge)
                            Text(tr("{0} parts", atlas.parts.count { it.s == s.id }), color = ink.quiet, style = type.bodyMedium)
                        }
                    }
                }
                for ((category, conditions) in atlas.conditions.groupBy { it.c }) {
                    title(category)
                    items(conditions) { row(it) }
                }
            } else {
                val want = Atlas.fold(query.trim())
                val conditions = atlas.conditions.filter { want in Atlas.fold(it.n + " " + it.m.orEmpty()) }
                val parts = atlas.search(query)
                if (conditions.isEmpty() && parts.isEmpty()) item { NothingFound(query) }
                items(conditions) { row(it) }
                items(parts) { i -> PartRow(app, i) { app.show(i) } }
            }
            end()
        }
    }
}

/** A system's parts, A to Z. */
@Composable
private fun SystemPage(app: AppModel, system: Atlas.BodySystem, close: () -> Unit) {
    val atlas = app.atlas
    val letters = remember(system.id) {
        atlas.parts.indices.filter { atlas.parts[it].s == system.id }.sortedBy { Atlas.fold(atlas.parts[it].l) }.groupBy { Atlas.fold(atlas.parts[it].l).take(1).uppercase() }
    }
    Sheet(system.label, close) {
        LazyColumn(Modifier.fillMaxSize()) {
            item { Text(system.blurb, Modifier.padding(horizontal = 20.dp), color = ink.quiet, style = type.bodyMedium) }
            for ((letter, parts) in letters) {
                title(letter)
                items(parts, key = { it }) { i -> PartRow(app, i) { app.show(i) } }
            }
            end()
        }
    }
}

@Composable
private fun ConditionPage(app: AppModel, c: Atlas.Condition, close: () -> Unit) = Sheet(c.n, close) {
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        c.m?.let { Text(it, color = ink.quiet, style = type.bodyMedium) }
        Text(c.t, style = type.bodyLarge)
        MainButton(tr("See it on the body"), Modifier.testTag("see-condition")) { app.show(c) }
        QuietButton(tr("Ask about it"), Modifier.fillMaxWidth()) { app.ask(tr("What happens in the body with {0}?", Words.inside(c.n))) }
        if (!c.g.isNullOrEmpty()) Card {
            Text(tr("Common signs"), Modifier.padding(bottom = 6.dp), style = type.titleMedium, fontWeight = FontWeight.SemiBold)
            for (sign in c.g.orEmpty()) Text(sign, Modifier.padding(vertical = 4.dp), style = type.bodyMedium)
        }
        Text(tr("For learning only. This is not medical advice; for your own health, ask a clinician."), color = ink.quiet, style = type.bodySmall)
    }
}
