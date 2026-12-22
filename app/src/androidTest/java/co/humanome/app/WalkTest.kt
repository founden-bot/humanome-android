package co.humanome.app

import android.content.Intent
import android.graphics.Point
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import co.humanome.app.data.Words
import co.humanome.app.data.tr
import java.io.File

/** The app as a person uses it, from the first screen to the last, with a picture of each. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class WalkTest {
    private val on = InstrumentationRegistry.getInstrumentation()
    private val phone = UiDevice.getInstance(on)
    private val app = "co.humanome.app"
    private val shots = File(on.targetContext.getExternalFilesDir(null), "shots").also { it.mkdirs() }

    @Before
    fun wake() {
        phone.wakeUp()
    }

    private fun open(vararg extras: Pair<String, String>) {
        phone.pressHome()
        val intent = on.context.packageManager.getLaunchIntentForPackage(app)!!.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
        for ((k, v) in extras) if (v == "true") intent.putExtra(k, true) else intent.putExtra(k, v)
        on.context.startActivity(intent)
        find(By.res("search"), 40)
        Thread.sleep(4000)
    }

    private fun find(what: BySelector, seconds: Long = 15): UiObject2 {
        val found = phone.wait(Until.findObject(what), seconds * 1000)
        if (found == null) shot("missing")
        assertNotNull("$what", found)
        return found!!
    }

    private fun tap(tag: String, seconds: Long = 15) {
        find(By.res(tag), seconds).click()
        Thread.sleep(700)
    }

    private fun shot(name: String) {
        Thread.sleep(900)
        phone.takeScreenshot(File(shots, "$name.png"))
    }

    @Test
    fun a_bodyAndPart() {
        open()
        shot("body")
        // The middle of the chest is always body.
        val stage = find(By.descStartsWith("3D body"))
        val at = stage.visibleBounds.let { Point(it.centerX(), (it.top + it.height() * 0.33).toInt()) }
        phone.click(at.x, at.y)
        find(By.res("part-title"), 12)
        shot("tapped")
        tap("close-part")
        tap("search")
        find(By.res("search-field")).text = "femur"
        shot("search")
        find(By.textStartsWith("Femur")).click()
        find(By.res("part-title"))
        Thread.sleep(2500)
        shot("femur")
    }

    @Test
    fun b_layers() {
        open()
        tap("layers")
        shot("layers")
        tap("layer-muscular")
        phone.pressBack()
        Thread.sleep(2500)
        shot("muscles")
        tap("layers")
        tap("layer-muscular")
        tap("layer-skin")
        tap("layer-cardiovascular")
        phone.pressBack()
        Thread.sleep(2500)
        shot("skin")
    }

    @Test
    fun c_quiz() {
        open()
        tap("tab-Practice")
        shot("practice")
        find(By.res("start-first").clickable(true), 8).click()
        for (n in 1..10) {
            find(By.res("option-0"), 25)
            Thread.sleep(1800)
            if (n == 1) shot("quiz")
            tap("option-0")
            find(By.res("verdict"))
            if (n == 1) shot("quiz-answer")
            tap("next")
        }
        find(By.res("score"))
        shot("score")
        tap("close-score")
        find(By.res("tab-Practice"))
        shot("practice-after")
    }

    @Test
    fun d_findIt() {
        open("pro" to "true")
        tap("tab-Practice")
        find(By.res("search-field")).text = "heart"
        Thread.sleep(800)
        // The list is still settling after the words typed, so what was found is looked for again at the press.
        // A press that landed while the list still moved opened nothing: the level showing is what ends this.
        for (go in 1..5) {
            runCatching { phone.wait(Until.findObject(By.res("set-heart")), 5000).click() }
            if (phone.wait(Until.hasObject(By.res("level-find")), 4000)) break
        }
        tap("level-find")
        find(By.res("show-me"), 25)
        Thread.sleep(2500)
        shot("find")
        val stage = find(By.descStartsWith("3D body")).visibleBounds
        phone.click(stage.centerX(), (stage.top + stage.height() * 0.36).toInt())
        find(By.res("choose"), 12)
        shot("aimed")
        tap("choose")
        find(By.res("verdict"))
        Thread.sleep(1500)
        shot("find-answer")
    }

    @Test
    fun e_library() {
        open()
        tap("tab-Library")
        shot("library")
        find(By.res("search-field")).text = "stroke"
        Thread.sleep(700)
        find(By.text("Stroke")).click()
        shot("condition")
        tap("see-condition")
        Thread.sleep(3000)
        shot("condition-body")
    }

    @Test
    fun f_proAndYou() {
        open()
        tap("tab-You")
        shot("you")
        tap("see-pro")
        Thread.sleep(4000)
        shot("pro")
        tap("back")
        find(By.text("Sign in")).click()
        find(By.res("email"))
        shot("sign-in")
    }

    @Test
    fun g_tutor() {
        open()
        find(By.res("ask")).text = "How does blood flow through the heart?"
        Thread.sleep(400)
        tap("send-question")
        find(By.res("agree"))
        shot("consent")
        tap("agree")
        val answered = phone.wait(Until.hasObject(By.res("answer")), 60_000)
        Thread.sleep(3500)
        shot("answer")
        assertTrue("no answer", answered)
        // It stands under the answer and its follow-ups, which a phone shows by scrolling.
        for (go in 1..6) if (!phone.hasObject(By.text("Report"))) {
            val panel = find(By.scrollable(true)).visibleBounds
            phone.swipe(panel.centerX(), panel.bottom - 40, panel.centerX(), panel.top + 40, 20)
            Thread.sleep(500)
        }
        find(By.text("Report")).click()
        find(By.res("send-report"))
        shot("report")
    }

    /** The external genitals: a switch under the layers, and a part opened by its name brings them. */
    @Test
    fun j_onAsk() {
        open()
        fun switch() {
            tap("layers")
            for (go in 1..4) if (!phone.hasObject(By.res("layer-genitals"))) {
                phone.swipe(phone.displayWidth / 2, (phone.displayHeight * 0.85).toInt(), phone.displayWidth / 2, (phone.displayHeight * 0.45).toInt(), 20)
                Thread.sleep(1000)
            }
            // The sheet opens to its full height first: a press while it still moves lands beside the switch.
            var at = find(By.res("layer-genitals")).visibleBounds
            for (go in 1..10) {
                Thread.sleep(700)
                val now = find(By.res("layer-genitals")).visibleBounds
                if (now == at) break
                at = now
            }
            shot("ask-before")
            tap("layer-genitals")
            Thread.sleep(1000)
            shot("ask-after")
            if (phone.displayWidth > phone.displayHeight) {
                val said = StringBuilder("screen ${phone.displayWidth}x${phone.displayHeight} pressed ${at}")
                for (id in listOf("layer-skin", "layer-organs", "layer-sheets", "layer-genitals")) said.append(" $id=${phone.findObject(By.res(id))?.visibleBounds}")
                for ((n, y) in listOf(0.79 to 0.79, 0.655 to 0.655, 0.13 to 0.13)) {
                    phone.click((phone.displayWidth * 0.704).toInt(), (phone.displayHeight * y).toInt())
                    Thread.sleep(1200)
                    shot("ask-raw-${(n * 100).toInt()}")
                }
                android.util.Log.i("WALK", said.toString())
                throw AssertionError(said.toString())
            }
        }
        // Back takes a sheet at its full height down to half first.
        fun close() {
            for (go in 1..3) if (!phone.hasObject(By.res("layers"))) {
                phone.pressBack()
                Thread.sleep(1200)
            }
        }
        switch()
        assertTrue("the switch is on", phone.hasObject(By.res("layer-genitals").hasDescendant(By.checked(true))))
        shot("ask-switch")
        close()
        shot("ask-on")
        switch()
        close()
        shot("ask-off")
        tap("search")
        find(By.res("search-field")).text = "testis"
        find(By.textStartsWith("Testis")).click()
        find(By.res("part-title"))
        Thread.sleep(2500)
        shot("ask-part")
        tap("close-part")
        Thread.sleep(1500)
        shot("ask-closed")
    }

    /** The pictures the store shows: closer than a student starts, and each with the layers its line is about. */
    @Test
    fun h_store() {
        // Head to waist, clear of the search bar: a tablet on its side has less height for it.
        val upper = "frame" to if (phone.displayWidth > phone.displayHeight) "0,1.39,0,0.277" else "0,1.33,0,0.2"
        open("layers" to "skeleton,cardiovascular,organs", upper)
        shot("store-body")
        open("layers" to "skeleton,muscular", upper)
        shot("store-muscles")
        phone.executeShellCommand("cmd uimode night yes")
        Thread.sleep(1500)
        open("layers" to "skeleton,nervous", upper)
        shot("store-nerves")
        phone.executeShellCommand("cmd uimode night no")
    }

    /** The store's seven pictures in the language the app is in (tools/store-lane.sh goes through them). */
    @Test
    fun i_pictures() {
        h_store()
        open()
        fun said(english: String) = Words.current?.words?.get(english) ?: english
        tap("search")
        find(By.res("search-field")).text = said("Femur (left)").substringBefore(" (")
        find(By.text(said("Femur (left)"))).click()
        find(By.res("part-title"))
        Thread.sleep(2500)
        shot("femur")
        open()
        tap("tab-Library")
        // In small letters, so the words typed are never taken for the condition itself.
        find(By.res("search-field")).text = said("Stroke").lowercase()
        Thread.sleep(700)
        find(By.text(said("Stroke"))).click()
        tap("see-condition")
        Thread.sleep(3000)
        shot("condition-body")
        open()
        find(By.res("ask")).text = tr("How does blood flow through the heart?")
        Thread.sleep(400)
        tap("send-question")
        tap("agree")
        assertTrue("no answer", phone.wait(Until.hasObject(By.res("answer")), 60_000))
        Thread.sleep(3500)
        shot("answer")
        // Last: a round goes on where it was when the app is opened again.
        open()
        tap("tab-Practice")
        find(By.res("start-first").clickable(true), 8).click()
        find(By.res("option-0"), 25)
        Thread.sleep(2500)
        shot("quiz")
    }
}
