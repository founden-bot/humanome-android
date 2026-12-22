package co.humanome.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import co.humanome.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Calls to the site's own routes. It names itself, keeps the site's cookies (which hold the free questions, a sign-in and
 * a purchase's access) and never sends anything the person did not ask it to.
 */
class Site(context: Context) {
    class Answer(val status: Int, val json: JSONObject)

    private val jar: SharedPreferences = context.getSharedPreferences("site", Context.MODE_PRIVATE)

    suspend fun send(method: String, path: String, body: JSONObject? = null): Answer = withContext(Dispatchers.IO) {
        val c = URL(HOME + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", AGENT)
            c.setRequestProperty("Origin", HOME)
            c.setRequestProperty("Accept", "application/json")
            cookies().takeIf { it.isNotEmpty() }?.let { c.setRequestProperty("Cookie", it) }
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val status = c.responseCode
            c.headerFields.filterKeys { it.equals("set-cookie", ignoreCase = true) }.values.flatten().forEach(::keep)
            val text = (if (status >= 400) c.errorStream else c.inputStream)?.use { it.readBytes().decodeToString() }.orEmpty()
            // Only the service's own words count: a page answered in a route's place says nothing.
            Answer(status, runCatching { JSONObject(text) }.getOrDefault(JSONObject()))
        } finally {
            c.disconnect()
        }
    }

    @Synchronized
    private fun cookies(): String {
        val now = System.currentTimeMillis()
        return jar.all.mapNotNull { (name, stored) ->
            val (until, value) = (stored as? String)?.split('|', limit = 2)?.takeIf { it.size == 2 } ?: return@mapNotNull null
            if ((until.toLongOrNull() ?: 0) > now) "$name=$value" else null
        }.joinToString("; ")
    }

    @Synchronized
    private fun keep(header: String) {
        val bits = header.split(';')
        val name = bits[0].substringBefore('=').trim()
        val value = bits[0].substringAfter('=', "").trim()
        if (name.isEmpty()) return
        fun attribute(key: String) = bits.drop(1).map { it.trim() }.firstOrNull { it.startsWith("$key=", ignoreCase = true) }?.substringAfter('=')
        val now = System.currentTimeMillis()
        val until = attribute("max-age")?.toLongOrNull()?.let { now + it * 1000 }
            ?: attribute("expires")?.let(::date)
            // A cookie with no end lasts as long as a browser session: a day here, since an app has no such end.
            ?: (now + 86_400_000L)
        jar.edit { if (until <= now || value.isEmpty()) remove(name) else putString(name, "$until|$value") }
    }

    private fun date(text: String): Long? = runCatching {
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply { timeZone = TimeZone.getTimeZone("GMT") }.parse(text.replace('-', ' '))?.time
    }.getOrNull()

    /** Ends the sign-in on this device, whatever the service answered. */
    @Synchronized
    fun forgetSession() = jar.edit { jar.all.keys.filter { it.contains("session") }.forEach { remove(it) } }

    companion object {
        const val HOME = "https://humanome.co"
        const val TERMS = "$HOME/legal/terms"
        const val PRIVACY = "$HOME/legal/privacy"
        const val DISCLAIMER = "$HOME/legal/disclaimer"
        const val SUPPORT = "$HOME/contact"
        const val FORGOT = "$HOME/forgot-password"
        const val AGENT = "HumanomeApp/${BuildConfig.VERSION_NAME} (Android)"
    }
}
