package co.humanome.app

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import co.humanome.app.data.Atlas
import co.humanome.app.data.Site
import co.humanome.app.data.tr
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** The tutor: questions go to Humanome's own service, which answers with text and the organs to light on the body. */
class Tutor(private val site: Site, private val prefs: SharedPreferences, private val scope: CoroutineScope) {
    data class Suggestion(val kind: String, val id: String, val label: String)

    class Answer(val question: String, val text: String, val highlight: List<String>, val suggestions: List<Suggestion>, val urgent: Boolean)

    sealed interface Message {
        class Question(val text: String) : Message
        class Reply(val answer: Answer) : Message

        /** It could not be answered: the question stays, to send again. */
        class Failed(val question: String, val why: String) : Message

        /** The free questions are used. */
        class Wall(val question: String) : Message
    }

    class Pending(val question: String, val part: Atlas.Part?)

    val messages = mutableStateListOf<Message>()
    var thinking by mutableStateOf(false)
        private set
    var signedIn by mutableStateOf(false)
        private set
    var isOpen by mutableStateOf(false)

    /** A question typed before the person has agreed to how questions are answered. */
    var awaitingConsent by mutableStateOf<Pending?>(null)

    var onAnswer: (Answer) -> Unit = {}
    var onAllowance: (webPro: Boolean) -> Unit = {}
    private val history = ArrayList<Pair<String, String>>()

    var agreed by mutableStateOf(prefs.getBoolean(AGREED, false))
        private set

    fun agree(yes: Boolean) {
        agreed = yes
        prefs.edit { putBoolean(AGREED, yes) }
        val p = awaitingConsent
        awaitingConsent = null
        if (yes && p != null) send(p.question, p.part)
    }

    fun send(raw: String, part: Atlas.Part? = null) {
        val question = raw.trim().take(500)
        if (question.length < 2 || thinking) return
        if (!agreed) {
            awaitingConsent = Pending(question, part)
            return
        }
        isOpen = true
        thinking = true
        messages += Message.Question(question)
        scope.launch {
            messages += try {
                ask(question, part)
            } catch (_: IOException) {
                Message.Failed(question, tr("No connection. The body and quizzes work offline; the tutor needs the internet."))
            }
            thinking = false
        }
    }

    private suspend fun ask(question: String, part: Atlas.Part?): Message {
        val body = JSONObject().put("question", question)
            .put("history", JSONArray(history.takeLast(6).map { JSONObject().put("role", it.first).put("content", it.second) }))
        if (part != null) body.put("contextPartKey", part.k).put("contextPartSystem", part.s).put("contextPartLabel", part.l)
        val a = site.send("POST", "/api/ask", body)
        read(a.json.optJSONObject("credits"))
        if (a.status == 402) {
            return if (a.json.optBoolean("proCapReached")) Message.Failed(question, tr("You've reached today's question limit. It starts fresh tomorrow.")) else Message.Wall(question)
        }
        if (a.status == 429) return Message.Failed(question, tr("That was a lot of questions at once. Give it a minute, then send it again."))
        val r = a.json.optJSONObject("result")
        val text = r?.optString("answer").orEmpty()
        if (r == null || text.isEmpty()) return Message.Failed(question, tr("The tutor couldn't answer just now."))
        val answer = Answer(
            question = question,
            text = text,
            highlight = r.optJSONArray("highlight").strings(),
            suggestions = r.optJSONArray("suggestions").objects().mapNotNull { s ->
                Suggestion(s.optString("kind"), s.optString("id"), s.optString("label")).takeIf { it.id.isNotEmpty() && it.label.isNotEmpty() }
            },
            urgent = r.optBoolean("urgent"),
        )
        history += "user" to question
        history += "assistant" to text.take(1500)
        onAnswer(answer)
        return Message.Reply(answer)
    }

    fun retry(m: Message.Failed) {
        messages.remove(m)
        if (messages.lastOrNull() is Message.Question) messages.removeAt(messages.lastIndex)
        send(m.question)
    }

    fun startOver() {
        messages.clear()
        history.clear()
    }

    /** Reads the allowance and, for someone signed in, whether their account has Pro. */
    suspend fun refresh() {
        try {
            val a = site.send("GET", "/api/chat-credits")
            if (a.status == 200) read(a.json)
        } catch (_: IOException) {
            // Offline: what is known stays.
        }
    }

    private fun read(credits: JSONObject?) {
        if (credits == null) return
        if (credits.has("authed")) signedIn = credits.optBoolean("authed")
        val pro = credits.optJSONObject("pro")
        if (pro != null) onAllowance(pro.optBoolean("active") && signedIn) else if (!signedIn) onAllowance(false)
    }

    /** Sends an answer a person finds wrong or harmful to the people behind Humanome. True once it has arrived. */
    suspend fun report(answer: Answer, reason: String, words: String): Boolean = try {
        val body = JSONObject().put("question", answer.question).put("answer", answer.text.take(4000)).put("reason", reason).put("words", words.take(1000)).put("app", Site.AGENT)
        site.send("POST", "/api/ask/report", body).json.optBoolean("ok")
    } catch (_: IOException) {
        false
    }

    /** Null when signed in, or what went wrong. */
    suspend fun signIn(email: String, password: String): String? = try {
        val a = site.send("POST", "/api/auth/sign-in/email", JSONObject().put("email", email.trim()).put("password", password))
        when (a.status) {
            200 -> {
                refresh()
                if (signedIn) null else tr("Signing in didn't work just now. Please try again.")
            }
            401 -> tr("That email and password don't match an account.")
            403 -> tr("Confirm your email first, with the link we sent you.")
            429 -> tr("Too many tries. Wait a minute, then try again.")
            else -> tr("Signing in didn't work just now. Please try again.")
        }
    } catch (_: IOException) {
        tr("No connection. Please try again when you're online.")
    }

    fun signOut() {
        scope.launch {
            try {
                site.send("POST", "/api/auth/sign-out", JSONObject())
            } catch (_: IOException) {
                // Signed out here all the same.
            }
            site.forgetSession()
            signedIn = false
            onAllowance(false)
            refresh()
        }
    }

    private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotEmpty() }

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private companion object {
        const val AGREED = "ask.agreed"
    }
}
