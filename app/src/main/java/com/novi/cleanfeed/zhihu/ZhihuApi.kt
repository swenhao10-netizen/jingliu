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

data class ZContent(val html: String, val voted: Boolean, val voteup: Int, val comments: Int)
data class ZCollection(val id: String, val title: String, val faved: Boolean)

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

    private fun headers(url: String, body: String? = null): Map<String, String> {
        val dc0 = Http.cookie("https://www.zhihu.com", "d_c0")
        val path = "/" + url.substringAfter("//").substringAfter('/')
        val src = listOfNotNull(ZSE93, path, dc0?.takeIf { it.isNotBlank() }, body?.takeIf { it.isNotEmpty() }).joinToString("+")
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

    private fun filterItems(list: List<ZItem>, record: Boolean): List<ZItem> = list.filter {
        val minVote = Rules.prefs.getInt("zhMinVote", 0)
        val why = Rules.check(it.title, it.excerpt, it.author)
            ?: if (Rules.prefs.getBoolean("zhHideArticle", false) && it.type == "article") "隐藏文章" else null
            ?: if (minVote > 0 && it.type == "answer" && it.voteup in 0 until minVote) "赞同<$minVote" else null
        if (why != null && record) Rules.record("知乎", why, it.title)
        why == null
    }

    private fun parseFeedPage(o: JSONObject, record: Boolean = true): ZPage<ZItem> {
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
        return ZPage(filterItems(out, record), next)
    }

    suspend fun recommend(next: String?): ZPage<ZItem> =
        parseFeedPage(get(next ?: "https://www.zhihu.com/api/v3/feed/topstory/recommend?desktop=true&limit=10"))

    /** 关注流：关注的人的动态（发布/赞同），接口是 moments，不是 feed/topstory/follow */
    suspend fun following(next: String?, record: Boolean = true): ZPage<ZItem> =
        parseFeedPage(get(next ?: "https://www.zhihu.com/api/v3/moments?limit=10&desktop=true"), record)

    /** 话题精选：按话题词逐个搜索聚合，按赞同排序；复用已验通的 search 解析，不依赖话题 ID */
    val topicWords = listOf("计算机网络", "Linux", "Java", "人工智能", "搞钱副业", "心理学", "历史", "健身增肌", "AIGC短视频")

    suspend fun topics(next: String?): ZPage<ZItem> {
        if (next != null) return ZPage(emptyList(), null)
        val all = ArrayList<ZItem>()
        for (w in topicWords) {
            try { all.addAll(search(w, null).items) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { /* 单个话题失败不拖垮整页 */ }
        }
        if (all.isEmpty()) throw RuntimeException("话题加载失败")
        val dedup = all.distinctBy { it.type + it.id }.sortedByDescending { it.voteup }
        return ZPage(dedup, null)
    }

    suspend fun hot(): ZPage<ZItem> =
        parseFeedPage(get("https://www.zhihu.com/api/v3/feed/topstory/hot-lists/total?limit=50&mobile=true")).let { ZPage(it.items, null) }

    suspend fun questionAnswers(qid: String, next: String?): ZPage<ZItem> =
        parseFeedPage(get(next ?: "https://www.zhihu.com/api/v4/questions/$qid/feeds?limit=10"))

    suspend fun search(q: String, next: String?, record: Boolean = true): ZPage<ZItem> {
        val url = next ?: ("https://www.zhihu.com/api/v4/search_v3?gk_version=gz-gaokao&t=general&q=" + URLEncoder.encode(q, "UTF-8") +
            "&correction=1&offset=0&limit=20&search_source=Normal&show_all_topics=0")
        return parseFeedPage(get(url), record)
    }

    /** 回答/文章正文 HTML + 赞同状态 */
    suspend fun content(item: ZItem): ZContent {
        val url = when (item.type) {
            "article" -> "https://www.zhihu.com/api/v4/articles/${item.id}?include=content,voteup_count,comment_count,voting"
            else -> "https://www.zhihu.com/api/v4/answers/${item.id}?include=content,voteup_count,comment_count,relationship.voting"
        }
        val o = get(url)
        val voting = o.optJSONObject("relationship")?.optInt("voting", 0) ?: o.optInt("voting", 0)
        return ZContent(o.optString("content"), voting == 1, o.optInt("voteup_count", item.voteup), o.optInt("comment_count", item.comments))
    }

    private suspend fun write(method: String, url: String, body: String, type: String, mobile: Boolean = false): JSONObject {
        if (!loggedIn()) throw RuntimeException("先在设置里登录知乎")
        val h = if (mobile) mobileHeaders(url, body) else headers(url, body)
        val o = Http.send(method, url, body, type, h)
        o.optJSONObject("error")?.let { throw RuntimeException(it.optString("message", "操作失败")) }
        return o
    }

    /** 赞同 / 取消赞同，返回最新赞同数 */
    suspend fun vote(item: ZItem, up: Boolean): Int {
        val o = if (item.type == "article") write("POST", "https://www.zhihu.com/api/v4/articles/${item.id}/voters", "{\"voting\":${if (up) 1 else 0}}", "application/json")
        else write("POST", "https://www.zhihu.com/api/v4/answers/${item.id}/voters", "{\"type\":\"${if (up) "up" else "neutral"}\"}", "application/json")
        return o.optInt("voteup_count", -1)
    }

    // 收藏走移动端接口（同 Zhihu++）
    private const val ZSE93_API = "101_1_1.0"
    private fun mobileHeaders(url: String, body: String? = null): Map<String, String> {
        val h = mutableMapOf(
            "User-Agent" to "com.zhihu.android/Futureve/11.12.0 Mozilla/5.0 (Linux; Android 15; Pixel 8 Build/AP2A.240905.003; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/128.0.0.0 Mobile Safari/537.36",
            "x-api-version" to "3.1.8", "x-app-version" to "11.12.0",
            "x-app-za" to "OS=Android&Release=15&VersionName=11.12.0&VersionCode=41208&Product=com.zhihu.android&DeviceType=AndroidPhone",
        )
        val dc0 = Http.cookie("https://www.zhihu.com", "d_c0")
        if (!dc0.isNullOrBlank()) {
            val path = "/" + url.substringAfter("//").substringAfter('/')
            val src = listOfNotNull(ZSE93_API, path, dc0, body?.takeIf { it.isNotEmpty() }).joinToString("+")
            h["x-zse-93"] = ZSE93_API
            h["x-zse-96"] = "2.0_" + ZseSigner.encryptZseV4(md5(src))
        }
        return h
    }

    suspend fun collections(item: ZItem): List<ZCollection> {
        val type = if (item.type == "article") "article" else "answer"
        val url = "https://api.zhihu.com/collections/contents/$type/${item.id}?limit=50"
        val o = Http.getJson(url, mobileHeaders(url))
        o.optJSONObject("error")?.let { throw RuntimeException(it.optString("message", "加载收藏夹失败")) }
        val arr = o.optJSONArray("data") ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it) }.map { ZCollection(it.optString("id"), it.optString("title"), it.optBoolean("is_favorited")) }
    }

    suspend fun setCollection(item: ZItem, cid: String, add: Boolean) {
        val type = if (item.type == "article") "article" else "answer"
        write("PUT", "https://api.zhihu.com/collections/contents/$type/${item.id}", "${if (add) "add" else "remove"}_collections=$cid", "application/x-www-form-urlencoded", mobile = true)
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
        val nx = paging?.takeIf { !it.optBoolean("is_end", false) }?.optString("next")?.takeIf { it.isNotBlank() }?.replace("http://", "https://")
        return ZPage(out, nx)
    }
}
