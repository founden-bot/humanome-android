package co.humanome.app

import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import co.humanome.app.body.BodyStage
import co.humanome.app.data.tr
import co.humanome.app.ui.ConsentSheet
import co.humanome.app.ui.ExploreScreen
import co.humanome.app.ui.HumanomeTheme
import co.humanome.app.ui.LibraryScreen
import co.humanome.app.ui.Page
import co.humanome.app.ui.PracticeScreen
import co.humanome.app.ui.ProScreen
import co.humanome.app.ui.QuizScreen
import co.humanome.app.ui.Sign
import co.humanome.app.ui.SignInScreen
import co.humanome.app.ui.YouScreen
import co.humanome.app.ui.ink

class MainActivity : ComponentActivity() {
    private val app get() = (application as Humanome).model

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HumanomeTheme {
                val model = (application as Humanome).model
                if (model == null) Box(Modifier.fillMaxSize().background(ink.stage)) else {
                    LaunchedEffect(model) { model.demo(intent) }
                    Root(model)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        app?.run {
            val still = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            explore.controller.still = still
            pro.refresh()
        }
    }
}

private class Place(val tab: Tab, val label: String, val icon: Int)

private fun places() = listOf(
    Place(Tab.Body, tr("Body"), R.drawable.ic_body),
    Place(Tab.Practice, tr("Practice"), R.drawable.ic_practice),
    Place(Tab.Library, tr("Library"), R.drawable.ic_library),
    Place(Tab.You, tr("You"), R.drawable.ic_you),
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Root(app: AppModel) {
    val ground = ink.stage.toArgb()
    SideEffect {
        app.stage.ground(ground)
        if (app.quiz == null) app.stage.show(app.explore.controller)
    }
    val places = remember { places() }
    val density = LocalDensity.current
    // Measured: beside a camera cut-out the rail is wider than its own 80 dp.
    var rail by remember { mutableStateOf(80.dp) }
    BoxWithConstraints(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        val wide = maxWidth >= 720.dp
        val context = LocalContext.current
        val surface = remember { BodyStage.Surface(context, app.stage) }
        LifecycleResumeEffect(surface) {
            app.stage.resume(surface)
            onPauseOrDispose { app.stage.pause(surface) }
        }
        AndroidView({ surface }, Modifier.fillMaxSize())
        if (!app.explore.ready) CircularProgressIndicator(Modifier.align(Alignment.Center), color = ink.brand)
        val quiz = app.quiz
        if (quiz == null) {
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    NavigationRail(Modifier.fillMaxHeight().onSizeChanged { rail = with(density) { it.width.toDp() } }, containerColor = ink.card) {
                        for (p in places) {
                            NavigationRailItem(app.tab == p.tab, { app.tab = p.tab }, { Sign(p.icon, tint = if (app.tab == p.tab) ink.brand else ink.quiet, size = 23.dp) }, Modifier.testTag("tab-${p.tab}"), label = { Text(p.label) })
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxHeight()) { Screen(app, true, rail) }
                }
            } else {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0),
                    bottomBar = {
                        NavigationBar(containerColor = ink.card, tonalElevation = 0.dp) {
                            for (p in places) {
                                NavigationBarItem(app.tab == p.tab, { app.tab = p.tab }, { Sign(p.icon, tint = if (app.tab == p.tab) ink.brand else ink.quiet, size = 23.dp) }, Modifier.testTag("tab-${p.tab}"), label = { Text(p.label) })
                            }
                        }
                    },
                ) { around -> Box(Modifier.fillMaxSize()) { Screen(app, false, around.calculateBottomPadding()) } }
            }
        } else {
            QuizScreen(app, quiz, wide)
        }
        Over(app.tutor.awaitingConsent != null) { ConsentSheet(app) }
        Over(app.proPage != null) { ProScreen(app) }
        Over(app.signIn) { SignInScreen(app) }
    }
}

/** One of the four places. `bar` is what the navigation covers: the bar's height below, or the rail's width beside. */
@Composable
private fun Screen(app: AppModel, wide: Boolean, bar: Dp) {
    if (app.tab == Tab.Body) return ExploreScreen(app, wide, bar)
    Page(Modifier.padding(bottom = if (wide) 0.dp else bar)) {
        when (app.tab) {
            Tab.Practice -> PracticeScreen(app)
            Tab.Library -> LibraryScreen(app)
            else -> YouScreen(app)
        }
    }
}

/** A page over everything, rising in and sinking out. It keeps its last look while it leaves. */
@Composable
private fun Over(open: Boolean, content: @Composable () -> Unit) = AnimatedVisibility(
    open, enter = fadeIn() + slideInVertically { it / 8 }, exit = fadeOut() + slideOutVertically { it / 8 },
) { content() }
