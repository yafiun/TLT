package com.tlt.translator.data

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

data class PersistedState(
    val pages: List<PageImage> = emptyList(),
    val comicType: ComicType = ComicType.MANHUA,
    val scriptMode: ScriptMode = ScriptMode.SIDE_BY_SIDE,
    val tone: TranslationTone = TranslationTone.NATURAL,
    val glossary: String = "",
    val apiKey: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val scriptOutput: String = "",
)

/**
 * Small private preference store. The app opts out of Android backup
 * (`allowBackup=false`), so the Gemini key stays in this app's private data
 * directory and is never uploaded to a backup or sent anywhere except Google's
 * Gemini endpoint.
 */
class AppPreferences(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("tlt_prefs", Context.MODE_PRIVATE)

    fun load(): PersistedState {
        // The model is always gemini-3-flash-preview, matching TLT.html; no
        // premium-model id or old thinking setting is read from storage.
        return PersistedState(
            pages = loadPages(),
            comicType = ComicType.fromWire(prefs.getString(KEY_COMIC_TYPE, null)),
            scriptMode = ScriptMode.fromWire(prefs.getString(KEY_SCRIPT_MODE, null)),
            tone = TranslationTone.fromWire(prefs.getString(KEY_TONE, null)),
            glossary = prefs.getString(KEY_GLOSSARY, "").orEmpty(),
            apiKey = prefs.getString(KEY_API_KEY, "").orEmpty(),
            themeMode = ThemeMode.fromName(prefs.getString(KEY_THEME_MODE, null)),
            scriptOutput = prefs.getString(KEY_SCRIPT_OUTPUT, "").orEmpty(),
        )
    }

    fun saveApiKey(apiKey: String) {
        prefs.edit { putString(KEY_API_KEY, apiKey) }
    }


    fun saveComicType(comicType: ComicType) {
        prefs.edit { putString(KEY_COMIC_TYPE, comicType.wireValue) }
    }

    fun saveScriptMode(scriptMode: ScriptMode) {
        prefs.edit { putString(KEY_SCRIPT_MODE, scriptMode.wireValue) }
    }

    fun saveTone(tone: TranslationTone) {
        prefs.edit { putString(KEY_TONE, tone.wireValue) }
    }

    fun saveGlossary(glossary: String) {
        prefs.edit { putString(KEY_GLOSSARY, glossary) }
    }

    fun saveThemeMode(themeMode: ThemeMode) {
        prefs.edit { putString(KEY_THEME_MODE, themeMode.name) }
    }

    fun saveOutput(output: String) {
        prefs.edit { putString(KEY_SCRIPT_OUTPUT, output) }
    }

    fun savePages(pages: List<PageImage>) {
        val array = JSONArray()
        for (page in pages) {
            array.put(
                JSONObject()
                    .put("id", page.id)
                    .put("uri", page.uri.toString())
                    .put("name", page.name)
                    .put("size", page.sizeBytes)
                    .put("mime", page.mimeType ?: JSONObject.NULL),
            )
        }
        prefs.edit { putString(KEY_PAGES, array.toString()) }
    }

    private fun loadPages(): List<PageImage> = runCatching {
        val array = JSONArray(prefs.getString(KEY_PAGES, "[]"))
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val uriString = item.optString("uri")
                if (uriString.isBlank()) continue
                val mime = if (item.has("mime") && !item.isNull("mime")) {
                    item.optString("mime").takeIf { it.isNotBlank() }
                } else {
                    null
                }
                add(
                    PageImage(
                        id = item.optString("id").takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
                        uri = Uri.parse(uriString),
                        name = item.optString("name").takeIf { it.isNotBlank() } ?: "Page.jpg",
                        sizeBytes = item.optLong("size", 0L).coerceAtLeast(0L),
                        mimeType = mime,
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    private companion object {
        const val KEY_PAGES = "pages"
        const val KEY_COMIC_TYPE = "comic_type"
        const val KEY_SCRIPT_MODE = "script_mode"
        const val KEY_TONE = "tone"
        const val KEY_GLOSSARY = "glossary"
        const val KEY_API_KEY = "api_key"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_SCRIPT_OUTPUT = "script_output"
    }
}
