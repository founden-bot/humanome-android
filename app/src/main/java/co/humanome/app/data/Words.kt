package co.humanome.app.data

import android.content.res.AssetManager
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The app's words in the person's language. The code and atlas.json are written in English, and the English text is the
 * key: text-<language>.json, made by ios/i18n/build.py for both apps, holds the rest. What it lacks stays English.
 */
@Serializable
class Words(
    /** What the app itself says. Apart from the atlas's words: "Body" is a tab here and a part of a vertebra there. */
    val ui: Map<String, String>,
    val words: Map<String, String>,
    /** A structure's clue, by structure: text a quiz shows, then text it hides, in turn. */
    val clues: Map<String, List<String>>,
    /** The Latin of a name, by its English name, where it says something the translated name does not. */
    val latin: Map<String, String>,
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** Null in English. */
        @Volatile
        var current: Words? = null

        fun parse(text: String): Words = json.decodeFromString(serializer(), text)

        fun load(assets: AssetManager, language: String): Words? =
            if (language == "en") null else parse(assets.open("text-$language.json").use { it.readBytes().decodeToString() })

        /** A name inside an English sentence starts small; other languages keep it as it is written. */
        fun inside(name: String): String = if (current == null) name.replaceFirstChar { it.lowercase() } else name
    }
}

/** The text in the person's language, with `{0}`, `{1}` filled in. */
fun tr(english: String, vararg values: Any?): String {
    var text = Words.current?.ui?.get(english) ?: english
    values.forEachIndexed { i, value -> text = text.replace("{$i}", value.toString()) }
    return text
}
