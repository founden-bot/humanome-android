package co.humanome.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The app's colours, from the site's own: one crimson for what can be pressed, neutral ink for everything read. */
@Immutable
class Ink(
    val brand: Color, val right: Color, val wrong: Color, val stage: Color, val page: Color, val card: Color,
    val line: Color, val quiet: Color, val text: Color, val float: Color,
) {
    /** Behind white text, the same in light and dark. */
    val fill = Color(0xFFD42A40)

    /** A pressable patch on a card. */
    val patch = text.copy(alpha = 0.07f)
}

private val light = Ink(
    brand = Color(0xFFD42A40), right = Color(0xFF16835A), wrong = Color(0xFFC22A3D), stage = Color(0xFFECEFF4), page = Color(0xFFF5F6F8),
    card = Color.White, line = Color(0xFFDDE1E8), quiet = Color(0xFF5A6474), text = Color(0xFF11161D), float = Color(0xF5FFFFFF),
)
private val dark = Ink(
    brand = Color(0xFFFF6171), right = Color(0xFF37C98B), wrong = Color(0xFFFF6171), stage = Color(0xFF12161D), page = Color(0xFF12161D),
    card = Color(0xFF1C222C), line = Color(0xFF2D3542), quiet = Color(0xFFA5AFBF), text = Color(0xFFF2F4F7), float = Color(0xF51F2631),
)

private val LocalInk = staticCompositionLocalOf { light }

val ink: Ink
    @Composable get() = LocalInk.current

val type
    @Composable get() = MaterialTheme.typography

@Composable
fun HumanomeTheme(content: @Composable () -> Unit) {
    val night = isSystemInDarkTheme()
    val ink = if (night) dark else light
    val scheme = (if (night) darkColorScheme() else lightColorScheme()).copy(
        primary = ink.brand, onPrimary = Color.White, background = ink.page, onBackground = ink.text, surface = ink.page, onSurface = ink.text,
        surfaceContainer = ink.card, surfaceContainerLow = ink.page, surfaceContainerHigh = ink.card, surfaceContainerHighest = ink.card,
        onSurfaceVariant = ink.quiet, outline = ink.quiet, outlineVariant = ink.line, error = ink.wrong, secondaryContainer = ink.brand.copy(alpha = 0.12f),
        onSecondaryContainer = ink.brand,
    )
    // Words that name no colour take the ink's: Compose's own default is black, which cannot be read on a dark card.
    CompositionLocalProvider(LocalInk provides ink, LocalContentColor provides ink.text) { MaterialTheme(colorScheme = scheme, content = content) }
}

@Composable
fun Sign(@DrawableRes icon: Int, modifier: Modifier = Modifier, tint: Color = ink.text, size: Dp = 20.dp, label: String? = null) =
    Icon(painterResource(icon), label, modifier.size(size), tint)

/** The one filled button a screen has. */
@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick, modifier.fillMaxWidth().heightIn(min = 50.dp), enabled, RoundedCornerShape(15.dp),
    ButtonDefaults.buttonColors(ink.fill, Color.White, ink.fill.copy(alpha = 0.4f), Color.White.copy(alpha = 0.8f)),
) { Text(text, fontWeight = FontWeight.SemiBold, style = type.bodyLarge) }

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick, modifier.heightIn(min = 50.dp), enabled, RoundedCornerShape(15.dp),
    ButtonDefaults.buttonColors(ink.patch, ink.text, ink.patch, ink.text.copy(alpha = 0.4f)),
) { Text(text, fontWeight = FontWeight.SemiBold, style = type.bodyLarge) }

/** A small button among others in a row. */
@Composable
fun Chip(text: String?, @DrawableRes icon: Int? = null, modifier: Modifier = Modifier, label: String? = null, onClick: () -> Unit) = Button(
    onClick, modifier.heightIn(min = 40.dp), shape = RoundedCornerShape(12.dp),
    colors = ButtonDefaults.buttonColors(ink.patch, ink.text), contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp),
) {
    if (icon != null) Sign(icon, size = 17.dp, label = label)
    if (text != null) Text(text, Modifier.padding(start = if (icon != null) 7.dp else 0.dp), fontWeight = FontWeight.Medium, style = type.bodyMedium, maxLines = 1)
}

/** A line of text that is pressed. */
@Composable
fun TextLink(text: String, modifier: Modifier = Modifier, color: Color = ink.brand, enabled: Boolean = true, onClick: () -> Unit) = Text(
    text, modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled, onClick = onClick).padding(horizontal = 6.dp, vertical = 12.dp),
    color = if (enabled) color else ink.quiet, style = type.bodyMedium, fontWeight = FontWeight.Medium,
)

/** The surface of everything that floats over the body. */
@Composable
fun Modifier.floating(shape: Shape): Modifier = shadow(10.dp, shape, ambientColor = Color(0x33000000), spotColor = Color(0x44000000)).background(ink.float, shape).clip(shape)

/** A round control that floats over the body. */
@Composable
fun FloatingButton(label: String, @DrawableRes icon: Int, tag: String = "", onClick: () -> Unit) = Box(
    Modifier.testTag(tag).size(48.dp).floating(CircleShape).clickable(onClickLabel = label, onClick = onClick),
    contentAlignment = Alignment.Center,
) { Sign(icon, label = label) }

@Composable
fun Card(modifier: Modifier = Modifier, padding: Dp = 16.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val body: @Composable () -> Unit = { Column(Modifier.fillMaxWidth().padding(padding), content = content) }
    if (onClick == null) Surface(modifier, shape, ink.card, ink.text, content = body) else Surface(onClick, modifier, shape = shape, color = ink.card, contentColor = ink.text, content = body)
}

/** The small Pro mark beside what Pro opens. */
@Composable
fun ProMark() = Text(
    "Pro", Modifier.background(ink.brand.copy(alpha = 0.12f), CircleShape).padding(horizontal = 9.dp, vertical = 3.dp),
    color = ink.brand, style = type.labelMedium, fontWeight = FontWeight.SemiBold,
)

/** A share of a whole as a ring. */
@Composable
fun Ring(value: Double, size: Dp, width: Dp, tint: Color, content: @Composable () -> Unit) {
    val drawn by animateFloatAsState(value.toFloat().coerceIn(0f, 1f), label = "ring")
    val track = ink.text.copy(alpha = 0.10f)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size - width)) {
            drawCircle(track, style = Stroke(width.toPx()))
            if (drawn > 0) drawArc(tint, -90f, 360 * drawn, false, style = Stroke(width.toPx(), cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun Dot(color: Color, size: Dp = 14.dp) = Box(Modifier.size(size).background(color, CircleShape))

/** A pressable line in a list. */
@Composable
fun ListRow(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(
    modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically, content = content,
)

val outline: BorderStroke
    @Composable get() = BorderStroke(1.dp, ink.line)
