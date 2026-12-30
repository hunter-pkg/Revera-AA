package com.music.spotui.data.api

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** Translates lyric fragments in batches through Google's public endpoint. */
object LyricTranslate {
    private const val TAG = "LyricTranslate"

    data class Result(val lines: List<String>, val sourceLanguage: String?)

    fun translateLines(lines: List<String>, targetLang: String): Result? =
        translateLines(lines, targetLang, ::translateText)

    internal fun translateLines(
        lines: List<String>, targetLang: String, request: (String, String) -> Response?,
    ): Result? {
        if (lines.isEmpty()) return Result(emptyList(), null)
        // Google's auto detection can classify the whole song as Russian and echo its English
        // verses unchanged. Keep Cyrillic locally and translate the other fragments in one batch.
        if (translatorTag(targetLang) == "ru" && lines.any { CYRILLIC.containsMatchIn(it) }) {
            val spans = lines.map { line ->
                NON_CYRILLIC.findAll(line).mapNotNull { match ->
                    val start = match.value.indexOfFirst { it.isLetter() }
                    val end = match.value.indexOfLast { it.isLetter() }
                    if (start < 0) null else (match.range.first + start)..(match.range.first + end)
                }.toList()
            }
            val fragments = lines.indices.flatMap { i -> spans[i].map { lines[i].substring(it) } }.distinct()
            if (fragments.isEmpty()) return Result(lines, "ru")
            val response = request(fragments.joinToString("\n"), targetLang) ?: return null
            val translated = response.text.trimEnd('\r', '\n').split("\n").map { it.trim() }
            // A response with lost boundaries cannot be safely placed under timed lyric lines.
            if (translated.size != fragments.size || translated.any { it.isBlank() }) return null
            val byFragment = fragments.zip(translated).toMap()
            return Result(lines.mapIndexed { i, line ->
                val result = StringBuilder(line)
                for (span in spans[i].asReversed()) {
                    result.replace(span.first, span.last + 1, byFragment.getValue(line.substring(span)))
                }
                result.toString()
            }, response.sourceLanguage)
        }
        val idx = lines.indices.filter { lines[it].isNotBlank() && lines[it].trim() != "♪" }
        if (idx.isEmpty()) return Result(lines.map { "" }, null)
        val response = request(idx.joinToString("\n") { lines[it].trim() }, targetLang) ?: return null
        val parts = response.text.trimEnd('\r', '\n').split("\n").map { it.trim() }
        if (parts.size != idx.size || parts.any { it.isBlank() }) return null
        val out = MutableList(lines.size) { "" }
        idx.forEachIndexed { j, lineIdx -> out[lineIdx] = parts[j] }
        return Result(out, response.sourceLanguage)
    }

    internal fun hasChanges(original: List<String>, translated: List<String>): Boolean =
        original.size == translated.size && original.indices.any { i ->
            original[i].trim().let { it.isNotEmpty() && it != "♪" &&
                translated[i].isNotBlank() && it != translated[i].trim() }
        }

    private val CYRILLIC = Regex("[\\u0400-\\u052F\\u2DE0-\\u2DFF\\uA640-\\uA69F]")
    private val NON_CYRILLIC = Regex("[^\\u0400-\\u052F\\u2DE0-\\u2DFF\\uA640-\\uA69F]+")
    internal data class Response(val text: String, val sourceLanguage: String?)

    /**
     * The target as the translator names it: the app's languages carry regions ("pt-BR", "fr-CA",
     * "zh-TW") it mostly does not take; only Chinese and Portuguese keep theirs.
     */
    internal fun translatorTag(tag: String): String {
        val t = tag.replace('_', '-')
        val lang = t.substringBefore('-').lowercase()
        val region = t.substringAfter('-', "").uppercase()
        return when (lang) {
            "zh" -> if (region == "TW" || region == "HK" || region == "HANT") "zh-TW" else "zh-CN"
            "pt" -> if (region == "PT") "pt-PT" else "pt"
            "in" -> "id"
            else -> lang
        }
    }

    private const val MAX_RESPONSE_BYTES = 1024 * 1024

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(com.music.spotui.data.DataSaver.interceptor)
            .build()
    }

    private fun translateText(text: String, targetLang: String): Response? = runCatching {
        val q = URLEncoder.encode(text, "UTF-8")
        val tl = URLEncoder.encode(translatorTag(targetLang), "UTF-8")
        val req = Request.Builder()
            .url("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$tl&dt=t&q=$q")
            .header("User-Agent", "Mozilla/5.0")
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            if (resp.body.contentLength() > MAX_RESPONSE_BYTES) throw IOException("Translate response too large")
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            resp.body.byteStream().use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_RESPONSE_BYTES) throw IOException("Translate response too large")
                    out.write(buf, 0, n)
                }
            }
            val responseBody = out.toByteArray().decodeToString()
            val root = JSONArray(responseBody)
            val chunks = root.optJSONArray(0)
                ?: return null
            val translated = buildString {
                for (i in 0 until chunks.length()) {
                    val piece = chunks.optJSONArray(i)?.optString(0) ?: continue
                    append(piece)
                }
            }.ifBlank { return null }
            Response(translated, root.optString(2).ifBlank { null })
        }
    }.getOrElse {
        Log.e(TAG, "translate failed", it)
        null
    }
}
