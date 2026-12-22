package co.humanome.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import co.humanome.app.AppModel
import co.humanome.app.R
import co.humanome.app.data.tr

/** A whole screen over the body: opaque to the eye and to a finger. */
@Composable
fun Page(modifier: Modifier = Modifier, color: Color = ink.page, content: @Composable () -> Unit) =
    Box(modifier.fillMaxSize().background(color).pointerInput(Unit) {}) { content() }

@Composable
fun TopLine(title: String, back: Int = R.drawable.ic_back, label: String = tr("Back"), onBack: (() -> Unit)?) = Row(
    Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 60.dp).padding(start = if (onBack == null) 20.dp else 6.dp, end = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (onBack != null) IconButton(onBack, Modifier.testTag("back")) { Sign(back, label = label) }
    Text(title, Modifier.padding(start = if (onBack == null) 0.dp else 6.dp), style = if (onBack == null) type.headlineMedium else type.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** A page that rises over the app and is closed from its corner. */
@Composable
fun Sheet(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(onBack = onClose)
    Page {
        Column(Modifier.imePadding()) {
            TopLine(title, R.drawable.ic_close, tr("Close"), onClose)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 620.dp).fillMaxWidth()) { content() }
            }
        }
    }
}

@Composable
fun SearchField(text: String, hint: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) = Row(
    modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(ink.patch).padding(start = 16.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Sign(R.drawable.ic_search, tint = ink.quiet)
    Box(Modifier.weight(1f).padding(horizontal = 10.dp)) {
        if (text.isEmpty()) Text(hint, color = ink.quiet, style = type.bodyLarge, maxLines = 1)
        BasicTextField(
            text, onChange, Modifier.fillMaxWidth().testTag("search-field"), singleLine = true, textStyle = type.bodyLarge.copy(color = ink.text), cursorBrush = SolidColor(ink.brand),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search), keyboardActions = KeyboardActions(),
        )
    }
    if (text.isNotEmpty()) IconButton({ onChange("") }) { Sign(R.drawable.ic_close, tint = ink.quiet, size = 18.dp, label = tr("Clear")) }
}

@Composable
fun NothingFound(query: String) = Column(Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(tr("Nothing found for “{0}”", query.trim()), style = type.titleMedium, fontWeight = FontWeight.SemiBold)
    Text(tr("Check the spelling, or try another name for it."), Modifier.padding(top = 4.dp), color = ink.quiet, style = type.bodyMedium)
}

@Composable
fun PartRow(app: AppModel, index: Int, onClick: () -> Unit) {
    val p = app.atlas.parts[index]
    ListRow(onClick) {
        Dot(Color(app.atlas.system(p.s)?.color ?: 0xFF888888.toInt()), 10.dp)
        Column(Modifier.padding(start = 14.dp)) {
            Text(p.l, style = type.bodyLarge)
            p.c?.let { Text(it, color = ink.quiet, style = type.bodyMedium) }
        }
    }
}

/** A titled group of lines on one card. */
@Composable
fun Group(title: String?, footer: String? = null, content: @Composable () -> Unit) = Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 18.dp)) {
    if (title != null) Text(title, Modifier.padding(start = 4.dp, bottom = 8.dp), color = ink.quiet, style = type.titleSmall)
    Card(padding = 0.dp) { content() }
    if (footer != null) Text(footer, Modifier.padding(start = 4.dp, top = 8.dp), color = ink.quiet, style = type.bodySmall)
}

@Composable
fun Line() = HorizontalDivider(Modifier.padding(start = 16.dp), color = ink.line)

fun LazyListScope.title(text: String) = item(key = "title-$text", contentType = "title") {
    Text(text, Modifier.padding(start = 20.dp, top = 18.dp, bottom = 8.dp), color = ink.quiet, style = type.titleSmall)
}

fun LazyListScope.end() = item(key = "end") { Spacer(Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 20.dp)) }

fun Context.open(address: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // A device without a browser has nowhere to show it.
    }
}

fun count(n: Int): String = java.text.NumberFormat.getIntegerInstance().format(n)
