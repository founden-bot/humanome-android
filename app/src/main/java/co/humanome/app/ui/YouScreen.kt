package co.humanome.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import co.humanome.app.AppModel
import co.humanome.app.BuildConfig
import co.humanome.app.ProReason
import co.humanome.app.R
import co.humanome.app.data.Site
import co.humanome.app.data.tr
import co.humanome.app.pro.Pro
import kotlinx.coroutines.launch

/** Pro, the account, and everything the app owes its reader: sources, privacy, terms, help. */
@Composable
fun YouScreen(app: AppModel) {
    val context = LocalContext.current
    val pro = app.pro
    var erasing by remember { mutableStateOf(false) }
    var sources by rememberSaveable { mutableStateOf(false) }
    if (sources) return SourcesPage { sources = false }

    @Composable
    fun row(text: String, color: Color = ink.text, onClick: () -> Unit) = ListRow(onClick) {
        Text(text, Modifier.weight(1f), color = color, style = type.bodyLarge)
        Sign(R.drawable.ic_right, tint = ink.quiet, size = 18.dp)
    }
    Column(Modifier.widthIn(max = 760.dp).fillMaxSize().verticalScroll(rememberScrollState())) {
        TopLine(tr("You"), onBack = null)
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
            Card(padding = 18.dp) {
                Text(if (pro.isOn) tr("You have Pro") else tr("Humanome Pro"), style = type.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    if (pro.isOn) pro.status else tr("Every quiz and level, {0} tutor questions a day, no limit on parts.", app.atlas.rules.proQuestionsPerDay),
                    Modifier.padding(top = 4.dp, bottom = 14.dp), color = ink.quiet, style = type.bodyMedium,
                )
                if (pro.store != null) QuietButton(tr("Manage or cancel"), Modifier.fillMaxWidth()) { Pro.manage(context) } else if (!pro.isOn) MainButton(tr("See Pro"), Modifier.testTag("see-pro")) { app.proPage = ProReason.Plain }
            }
        }
        Group(tr("Humanome account")) {
            if (app.tutor.signedIn) {
                ListRow({ app.tutor.signOut() }) {
                    Text(tr("Signed in"), Modifier.weight(1f), style = type.bodyLarge)
                    Text(tr("Sign out"), color = ink.brand, style = type.bodyLarge)
                }
            } else {
                row(tr("Sign in")) { app.signIn = true }
            }
        }
        Group(tr("Your data"), tr("Questions go to Humanome and are answered by Claude, an AI model made by Anthropic. Scores and study days stay on this device.")) {
            ListRow({ app.tutor.agree(!app.tutor.agreed) }) {
                Text(tr("Tutor questions"), Modifier.weight(1f), style = type.bodyLarge)
                Switch(app.tutor.agreed, { app.tutor.agree(it) }, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = ink.fill, uncheckedTrackColor = ink.line, uncheckedBorderColor = ink.line, uncheckedThumbColor = ink.quiet))
            }
            if (app.log.saved.answered > 0) {
                Line()
                row(tr("Erase my study history"), ink.wrong) { erasing = true }
            }
        }
        Group(tr("About")) {
            row(tr("Sources and credits")) { sources = true }
            Line()
            row(tr("Help")) { context.open(Site.SUPPORT) }
            Line()
            row(tr("Privacy policy")) { context.open(Site.PRIVACY) }
            Line()
            row(tr("Terms of use")) { context.open(Site.TERMS) }
            Line()
            row(tr("Medical disclaimer")) { context.open(Site.DISCLAIMER) }
        }
        Text(tr("Version {0}", BuildConfig.VERSION_NAME), Modifier.padding(start = 20.dp, bottom = 24.dp), color = ink.quiet, style = type.bodySmall)
    }
    if (erasing) AlertDialog(
        { erasing = false }, containerColor = ink.card, title = { Text(tr("Erase your study history?")) },
        text = { Text(tr("Your scores, misses and study days go from this device. They cannot be brought back.")) },
        confirmButton = {
            TextLink(tr("Erase"), color = ink.wrong) {
                app.log.erase()
                erasing = false
            }
        },
        dismissButton = { TextLink(tr("Keep it"), color = ink.text) { erasing = false } },
    )
}

/** Where the body and the words come from, with the licences they carry. */
@Composable
private fun SourcesPage(close: () -> Unit) = Sheet(tr("Sources and credits"), close) {
    val context = LocalContext.current
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(top = 8.dp)) {
        @Composable
        fun source(title: String, text: String, links: List<Pair<String, String>> = emptyList()) = Group(title) {
            Column(Modifier.padding(16.dp)) {
                Text(text, style = type.bodyMedium)
                for ((label, address) in links) TextLink(label, color = ink.quiet) { context.open(address) }
            }
        }
        source(
            tr("The 3D body"),
            tr("Z-Anatomy, an open atlas of human anatomy (z-anatomy.com), built on BodyParts3D by the Database Center for Life Science in Japan. Used under CC BY-SA 4.0 (creativecommons.org/licenses/by-sa/4.0). Humanome changed its colors, simplified and compressed its geometry and grouped its parts."),
        )
        source(tr("Descriptions of parts"), tr("Opening text of English Wikipedia articles, under CC BY-SA 4.0, shortened. Each part links to its page on humanome.co, which names the article."))
        source(tr("Quizzes and conditions"), tr("Written by Humanome."))
        source(tr("The tutor"), tr("Answers are written by Claude, an AI model made by Anthropic. They can be wrong."))
        Text(
            tr("Humanome is for learning. It is not a medical device and does not diagnose or treat. For your own health, ask a clinician."),
            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp), color = ink.quiet, style = type.bodyMedium,
        )
    }
}

/** For people who already have an account on humanome.co: it brings the Pro they hold there into the app. */
@Composable
fun SignInScreen(app: AppModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val ready = !working && "@" in email && password.isNotEmpty()
    fun go() {
        if (!ready) return
        working = true
        scope.launch {
            problem = app.tutor.signIn(email, password)
            working = false
            if (problem == null) app.signIn = false
        }
    }
    Sheet(tr("Sign in"), { app.signIn = false }) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            OutlinedTextField(
                email, { email = it }, Modifier.fillMaxWidth().testTag("email").semantics { contentType = ContentType.Username }, label = { Text(tr("Email")) }, singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            )
            OutlinedTextField(
                password, { password = it }, Modifier.fillMaxWidth().testTag("password").semantics { contentType = ContentType.Password }, label = { Text(tr("Password")) }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { go() }),
            )
            Text(problem ?: tr("Use the account you have on humanome.co. If it has Pro, Pro opens here too."), color = if (problem != null) ink.wrong else ink.quiet, style = type.bodyMedium)
            MainButton(if (working) tr("Signing in") else tr("Sign in"), Modifier.testTag("sign-in"), enabled = ready) { go() }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.Center, Alignment.CenterVertically) {
                TextLink(tr("Forgot your password?")) { context.open(Site.FORGOT) }
            }
        }
    }
}
