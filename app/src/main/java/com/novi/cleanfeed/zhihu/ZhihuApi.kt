package com.novi.cleanfeed.zhihu

import com.novi.cleanfeed.net.DESKTOP_UA
import com.novi.cleanfeed.net.Http
import com.novi.cleanfeed.rules.Rules
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest

data class ZItem(
    val type: String, // answer / article / question
    val id: String,
    val questionId: String,
    val title: String,
    val excerpt: String,
    val author: String,
    val voteup: Int,
    val comments: Int,
)

data class ZComment(val author: String, val content: String, val like: Int)

class ZPage<T>(val items: List<T>, val next: String?)

/**
 * 知乎网页接口。签名方式（x-zse-96）来自 zly2006/zhihu-plus-plus（AGPL-3.0）。
 * 需要在“登录知乎”里登录一次，接口才能用。
 */
object ZhihuApi {
    private const val ZSE93 = "101_3_3.0"

    private fun md5(s: String) = MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    fun loggedIn() = Http.cookie("https://www.zhihu.com", "z_c0") != null

    private fun headers(url: String): Map<String, String> {
        val dc0 = Http.cookie("https://www.zhihu.com", "d_c0")
        val path = "/" + url.substringAfter("//").substringAfter('/')
        val src = listOfNotNull(ZSE93, path, dc0?.takeIf { it.isNotBlank() }).joinToString("+")
        val h = mutableMapOf(
            "User-Agent" to DESKTOP_UA,
            "Referer" to "https://www.zhihu.com/",
            "x-zse-93" to ZSE93,
            "x-zse-96" to "2.0_" + ZseSigner.encryptZseV4(md5(src)),
            "x-requested-with" to "fetch",
        )
        Http.cookie("https://www.zhihu.com", "_xsrf")?.let { h["x-xsrftoken"] = it }
        return h
    }

    private suspend fun get(url: String): JSONObject {
        val o = Http.getJson(url, headers(url))
        o.optJSONObject("error")?.let { e ->
            val msg = e.optString("message")
            throw RuntimeException(if (e.optBoolean("need_login") || msg.contains("登录")) "需要先登录知乎（设置 → 登录知乎）" else msg)
        }
        return o
    }

    fun stripHtml(s: String) = s.replace(Regex("<[^>]+>"), "").replace("&quot;", "\"").replace("&amp;", "&")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").trim()

    private fun parseTarget(t: JSONObject): ZItem? {
        val type = t.optString("type")
        val q = t.optJSONObject("question")
        val title = t.optString("title").ifBlank { q?.optString("title").orEmpty() }.ifBlank { q?.optString("name").orEmpty() }
            .ifBlank { t.optJSONObject("title_area")?.optString("text").orEmpty() }
        val excerpt = t.optString("excerpt").ifBlank { t.optJSONObject("excerpt_area")?.optString("text").orEmpty() }
        var qid = q?.optString("id").orEmpty()
        var id = t.optString("id")
        if (id.isBlank()) {
            val link = t.optJSONObject("link")?.optString("url").orEmpty()
            Regex("question/(\\d+)").find(link)?.let { qid = it.groupValues[1]; id = qid }
        }
        if (type == "question") qid = id
        if (title.isBlank() || id.isBlank()) return null
        val realType = when {
            type == "answer" || type == "article" || type == "question" -> type
            qid.isNotBlank() -> "question"
            else -> return null
        }
        return ZItem(
            type = realType, id = id, questionId = qid, title = stripHtml(title), excerpt = stripHtml(excerpt),
            author = t.optJSONObject("author")?.optString("name").orEmpty(),
            voteup = t.optInt("voteup_count", t.optInt("vote_count", 0)), comments = t.optInt("comment_count", 0),
        )
    }

    private fun filterItems(list: List<ZItem>): List<ZItem> = list.filter {
        val why = Rules.check(it.title, it.excerpt, it.author)
        if (why != null) Rules.record("知乎", why, it.title)
        why == null
    }

    private fun parseFeedPage(o: JSONObject): ZPage<ZItem> {
        val arr = o.optJSONArray("data")
        val out = ArrayList<ZItem>()
        if (arr != null) for (i in 0 until arr.length()) {
            val it = arr.getJSONObject(i)
            val kind = it.optString("type")
            if (kind.contains("advert") || kind.contains("ad_")) continue
            val t = it.optJSONObject("target") ?: it.optJSONObject("object") ?: continue
            parseTarget(t)?.let(out::add)
        }
        val paging = o.optJSONObject("paging")
        val next = paging?.takeIf { !it.optBoolean("is_end", false) }?.optString("next")?.takeIf { it.isNotBlank() }?.replace("http://", "https://")
        return ZPage(filterItems(out), next)
    }

    suspend fun recommend(next: String?): ZPage<ZItem> =
        parseFeedPage(get(next ?: "https://www.zhihu.com/api/v3/feed/topstory/recommend?desktop=true&limit=10"))

    suspend fun hot(): ZPage<ZItem> =
        parseFeedPage(get("https://www.zhihu.com/api/v3/feed/topstory/hot-lists/total?limit=50&mobile=true")).let { ZPage(it.items, null) }

    suspend fun questionAnswers(qid: String, next: String?): ZPage<ZItem> =
        parseFeedPage(get(next ?: "https://www.zhihu.com/api/v4/questions/$qid/feeds?limit=10"))

    suspend fun search(q: String, next: String?): ZPage<ZItem> {
        val url = next ?: ("https://www.zhihu.com/api/v4/search_v3?gk_version=gz-gaokao&t=general&q=" + URLEncoder.encode(q, "UTF-8") +
            "&correction=1&offset=0&limit=20&search_source=Normal&show_all_topics=0")
        return parseFeedPage(get(url))
    }

    /** 回答/文章正文 HTML */
    suspend fun content(item: ZItem): String {
        val url = when (item.type) {
            "article" -> "https://www.zhihu.com/api/v4/articles/${item.id}?include=content"
            else -> "https://www.zhihu.com/api/v4/answers/${item.id}?include=content,voteup_count,comment_count"
        }
        return get(url).optString("content")
    }

    suspend fun comments(item: ZItem, next: String?): ZPage<ZComment> {
        val kind = if (item.type == "article") "articles" else "answers"
        val o = get(next ?: "https://www.zhihu.com/api/v4/comment_v5/$kind/${item.id}/root_comment?order_by=score&limit=20")
        val arr = o.optJSONArray("data")
        val out = ArrayList<ZComment>()
        if (arr != null) for (i in 0 until arr.length()) {
            val c = arr.getJSONObject(i)
            val cm = ZComment(c.optJSONObject("author")?.optString("name").orEmpty(), stripHtml(c.optString("content")), c.optInt("like_count"))
            val why = Rules.check(null, cm.content, cm.author, isComment = true)
            if (why != null) Rules.record("知乎评论", why, cm.content) else out += cm
        }
        val paging = o.optJSONObject("paging")
        val nx = paging?.takeIf { !it.optBoolean("is_end", false) }?.optString("next")?.takeIf { it.isNotBlank() }
        return ZPage(out, nx)
    }
}
