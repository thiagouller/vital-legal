package dev.vital.umapalavra

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class SavedWord(val en: String, val pt: String, val at: Long)

/**
 * As palavras que a pessoa guardou. Ficam em SharedPreferences porque são
 * poucas centenas de linhas e porque o teclado precisa ler isso de forma
 * síncrona, sem subir banco nenhum dentro do processo do IME.
 */
object Vocabulary {

    private const val FILE = "uma_palavra_vocab"
    private const val KEY_WORDS = "words"
    private const val KEY_TRANSLATE_ON = "translate_on"
    private const val LIMIT = 1000

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun all(ctx: Context): List<SavedWord> {
        val raw = prefs(ctx).getString(KEY_WORDS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val en = o.optString("en")
                    if (en.isNotEmpty()) {
                        add(SavedWord(en, o.optString("pt"), o.optLong("at")))
                    }
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun write(ctx: Context, words: List<SavedWord>) {
        val arr = JSONArray()
        words.take(LIMIT).forEach {
            arr.put(JSONObject().put("en", it.en).put("pt", it.pt).put("at", it.at))
        }
        prefs(ctx).edit().putString(KEY_WORDS, arr.toString()).apply()
    }

    private fun same(a: String, b: String) =
        a.trim().lowercase(Locale.US) == b.trim().lowercase(Locale.US)

    fun contains(ctx: Context, en: String): Boolean =
        all(ctx).any { same(it.en, en) }

    /** Guarda, ou tira se já estava guardada. Devolve o estado depois da ação. */
    fun toggle(ctx: Context, en: String, pt: String): Boolean {
        val words = all(ctx).toMutableList()
        val at = words.indexOfFirst { same(it.en, en) }
        return if (at >= 0) {
            words.removeAt(at)
            write(ctx, words)
            false
        } else {
            words.add(0, SavedWord(en.trim(), pt.trim(), System.currentTimeMillis()))
            write(ctx, words)
            true
        }
    }

    fun clear(ctx: Context) = prefs(ctx).edit().remove(KEY_WORDS).apply()

    /** Em português, para o WordPicker não repetir o que a pessoa já tem. */
    fun knownPt(ctx: Context): Set<String> =
        all(ctx).mapNotNull { it.pt.ifEmpty { null } }.toSet()

    fun isTranslationOn(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_TRANSLATE_ON, true)

    fun setTranslationOn(ctx: Context, on: Boolean) =
        prefs(ctx).edit().putBoolean(KEY_TRANSLATE_ON, on).apply()
}
