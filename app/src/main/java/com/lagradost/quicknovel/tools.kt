package com.lagradost.quicknovel

import android.net.Uri
import com.lagradost.quicknovel.MainActivity.Companion.app
import java.util.*
import org.jsoup.Jsoup
import org.jsoup.nodes.Document


//suspend fun jConnect(
//    url: String,
//    params: Map<String, String> = mapOf(),
//    method: String = "GET"
//): Document? {
//    val head = mapOf(
//        "Accept" to "*/*",
//        "Accept-Encoding" to "gzip, deflate",
//        "User-Agent" to USER_AGENT
//    )
//    return try {
//        val res = app.custom(method, url = url, headers = head, params = params)
//        if (res.code == 200) Jsoup.parse(res.text) else null
//    } catch (e: Exception) {
//        null
//    }
//}

private val NON_DOT_DIGIT_REGEX = Regex("[^.0-9]")
private val NON_DIGIT_REGEX = Regex("[^0-9]")
private val LINE_BREAK_TAB_REGEX = Regex("[\\n\\t\\r]")
private val TAB_CR_REGEX = Regex("[\\t\\r]")
private val MULTI_SPACE_REGEX = Regex("[ ]{2,}")
private val SENTENCE_BREAK_REGEX = Regex("(\\. )")
private val SINGLE_NEWLINE_REGEX = Regex("\\n{1}")
private val MULTI_NEWLINE_REGEX = Regex("\\n{3,}")

fun String.toRate(maxRate: Int = 10): Int {
    return this
        .replace(NON_DOT_DIGIT_REGEX, "")
        .toFloatOrNull()
        ?.times(1000 / maxRate)
        ?.toInt() ?: 0
}

fun String.toVote(): Int {
    val k = this.contains("K", true)
    return this
        .replace(NON_DOT_DIGIT_REGEX, "")
        .toFloatOrNull()
        ?.times(if (k) 1000 else 1)
        ?.toInt() ?: 0
}

fun String.toChapters(): String = this.replace(NON_DIGIT_REGEX, "")


fun String.clean(): String {
    return this
        .replace(LINE_BREAK_TAB_REGEX, "")
        .replace(MULTI_SPACE_REGEX, " ")
}

fun String.synopsis(): String {
    return this
        .replace(SENTENCE_BREAK_REGEX, ".\n\n")
        .replace(TAB_CR_REGEX, "")
        .replace(SINGLE_NEWLINE_REGEX, "\n\n")
        .replace(MULTI_NEWLINE_REGEX, "\n\n")
        .replace(MULTI_SPACE_REGEX, " ")
}

fun String.toUrl(): Uri? = runCatching { Uri.parse(this) }.getOrNull()
fun String.toUrlBuilder(): Uri.Builder? = toUrl()?.buildUpon()
fun String.toUrlBuilderSafe(): Uri.Builder = toUrl()?.buildUpon()!!
fun Uri.Builder.ifCase(case: Boolean, action: Uri.Builder.() -> Uri.Builder) = when {
    case -> action(this)
    else -> this
}

fun Uri.Builder.addPath(vararg path: String) =
    path.fold(this) { builder, s ->
        builder.appendPath(s)
    }

fun Uri.Builder.add(vararg query: Pair<String, Any>) =
    query.fold(this) { builder, s ->
        builder.appendQueryParameter(s.first, s.second.toString())
    }

fun Uri.Builder.add(key: String, value: Any): Uri.Builder =
    appendQueryParameter(key, value.toString())
