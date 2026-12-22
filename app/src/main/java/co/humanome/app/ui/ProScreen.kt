package co.humanome.app.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import co.humanome.app.AppModel
import co.humanome.app.ProReason
import co.humanome.app.R
import co.humanome.app.data.Site
import co.humanome.app.data.tr
import co.humanome.app.pro.Pro

/** What Pro opens, what it costs, and how it ends. */
@Composable
fun ProScreen(app: AppModel) {
    val pro = app.pro
    val rules = app.atlas.rules
    val reason = remember { app.proPage ?: ProReason.Plain }
    val context = LocalContext.current
    val close = {
        pro.note = null
        app.proPage = null
    }
    Sheet(tr("Humanome Pro"), close) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(22.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Text(
                when (reason) {
                    ProReason.Parts -> tr("You've opened {0} parts in the last {1} days, which is what the free app holds.", rules.freeParts, rules.windowDays)
                    ProReason.Questions -> tr("You've used your free questions.")
                    ProReason.Find -> tr("Find it asks you to tap the structure yourself.")
                    ProReason.Describe -> tr("Describe it gives you the function, and you name the structure.")
                    ProReason.Quizzes -> tr("The full quiz is part of Pro.")
                    ProReason.Plain -> tr("For the course, the lab practical and the exam.")
                },
                color = ink.quiet, style = type.bodyLarge,
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (gain in listOf(
                    tr("All {0} quizzes, {1} structures", app.atlas.sets.size, count(rules.quizStructures)),
                    tr("Find it and Describe it, like a real lab practical"),
                    tr("Up to {0} tutor questions a day", rules.proQuestionsPerDay),
                    tr("Every part of the body, with no monthly limit"),
                )) Row {
                    Sign(R.drawable.ic_check, Modifier.padding(top = 2.dp), ink.brand)
                    Text(gain, Modifier.padding(start = 12.dp), style = type.bodyLarge)
                }
            }
            if (pro.isOn) {
                Card(padding = 18.dp) {
                    Text(tr("You have Pro"), style = type.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(pro.status, Modifier.padding(top = 4.dp, bottom = 14.dp), color = ink.quiet, style = type.bodyMedium)
                    if (pro.store != null) QuietButton(tr("Manage or cancel"), Modifier.fillMaxWidth().padding(bottom = 10.dp)) { Pro.manage(context) }
                    MainButton(tr("Start studying"), onClick = close)
                }
            } else {
                Plans(app)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    if (!app.tutor.signedIn) TextLink(tr("I have Pro on humanome.co"), Modifier.testTag("pro-sign-in")) {
                        close()
                        app.signIn = true
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextLink(tr("Terms of use"), color = ink.quiet) { context.open(Site.TERMS) }
                TextLink(tr("Privacy policy"), color = ink.quiet) { context.open(Site.PRIVACY) }
            }
        }
    }
}

@Composable
private fun Plans(app: AppModel) {
    val pro = app.pro
    val screen = LocalActivity.current
    var chosen by rememberSaveable { mutableStateOf(Pro.Plan.Yearly) }
    val year = pro.offers[Pro.Plan.Yearly]
    val month = pro.offers[Pro.Plan.Monthly]
    if (year == null || month == null) {
        if (!pro.loadFailed) return Box(Modifier.fillMaxWidth().heightIn(min = 150.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = ink.brand) }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("Google Play didn't answer. Check your connection and try again."), style = type.bodyMedium)
            QuietButton(tr("Try again"), Modifier.fillMaxWidth()) { pro.load() }
        }
        return
    }
    val saves = ((1 - year.micros.toDouble() / (month.micros * 12)) * 100).toInt()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PlanRow(tr("Yearly"), tr("{0} a year", year.price), tr("{0} a month, billed once a year", year.perMonth), if (saves >= 5) tr("Save {0}%", saves) else null, chosen == Pro.Plan.Yearly) { chosen = Pro.Plan.Yearly }
        PlanRow(tr("Monthly"), tr("{0} a month", month.price), null, null, chosen == Pro.Plan.Monthly) { chosen = Pro.Plan.Monthly }
    }
    val offer = if (chosen == Pro.Plan.Yearly) year else month
    MainButton(if (pro.buying) tr("Opening Google Play") else tr("Subscribe for {0}", if (offer === year) tr("{0} a year", offer.price) else tr("{0} a month", offer.price)), Modifier.testTag("subscribe"), enabled = !pro.buying) {
        if (screen != null) pro.buy(offer, screen)
    }
    pro.note?.let { Text(it, Modifier.fillMaxWidth(), style = type.bodyMedium, textAlign = TextAlign.Center) }
    Text(
        tr("Renews automatically at the same price until you cancel. Cancel any time in Google Play, under Subscriptions."),
        Modifier.fillMaxWidth(), color = ink.quiet, style = type.bodySmall, textAlign = TextAlign.Center,
    )
}

@Composable
private fun PlanRow(title: String, price: String, detail: String?, saves: String?, on: Boolean, choose: () -> Unit) = Surface(
    selected = on, onClick = choose, shape = RoundedCornerShape(16.dp), color = ink.card, contentColor = ink.text, border = BorderStroke(if (on) 2.dp else 1.dp, if (on) ink.brand else ink.line),
) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(on, null, colors = RadioButtonDefaults.colors(selectedColor = ink.brand, unselectedColor = ink.quiet))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, style = type.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(price, style = type.bodyLarge)
            if (detail != null) Text(detail, color = ink.quiet, style = type.bodySmall)
        }
        if (saves != null) Text(saves, color = ink.right, style = type.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}
