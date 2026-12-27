package com.novi.cleanfeed.bili

import com.novi.cleanfeed.net.DESKTOP_UA
import com.novi.cleanfeed.net.Http
import com.novi.cleanfeed.rules.Rules
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class BVideo(
    val bvid: String,
    val aid: Long,
    val cid: Long,
    val title: String,
    val cover: String,
    val owner: String,
    val view: Long,
    val duration: Int,
    val desc: String = "",
    val like: Long = -1,
    val fav: Long = -1,
)

data class BReply(val uname: String, val message: String, val like: Int, val avatar: String)

data class BDetail(val video: BVideo, val desc: String, val like: Long, val coin: Long, val fav: Long, val reply: Long, val pubdate: Long)

/** B站网页接口。签名算法 WBI 参考 PiliPlus（GPL-3.0）与 bilibili-API-collect。 */
object BiliApi {
    private val HEADERS = mapOf("User-Agent" to DESKTOP_UA, "Referer" to "https://www.bilibili.com/")
    private val MIXIN = intArrayOf(46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35, 27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13)
    private var mixinKey: String? = null
    private var mixinDay = -1

    private fun md5(s: String): String = MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20").replace("%7E", "~")

    private suspend fun key(): String {
        val day = (System.currentTimeMillis() / 86_400_000L).toInt()
        mixinKey?.let { if (day == mixinDay) return it }
        val nav = Http.getJson("https://api.bilibili.com/x/web-interface/nav", HEADERS)
        val img = nav.getJSONObject("data").getJSONObject("wbi_img")
        fun name(u: String) = u.substringAfterLast('/').substringBefore('.')
        val orig = name(img.getString("img_url")) + name(img.getString("sub_url"))
        val k = String(CharArray(32) { orig[MIXIN[it]] })
        mixinKey = k; mixinDay = day
        return k
    }

    suspend fun signedUrl(base: String, params: Map<String, Any>): String = signed(base, params)

    private suspend fun signed(base: String, params: Map<String, Any>): String {
        val p = params.toMutableMap()
        p["wts"] = System.currentTimeMillis() / 1000
        val q = p.keys.sorted().joinToString("&") { k -> enc(k) + "=" + enc(p[k].toString().filterNot { it in "!'()*" }) }
        return "$base?$q&w_rid=${md5(q + key())}"
    }

    private suspend fun ensureBuvid() {
        if (Http.cookie("https://www.bilibili.com", "buvid3") == null) {
            runCatching { Http.getJson("https://api.bilibili.com/x/frontend/finger/spi", HEADERS) }.onSuccess {
                val d = it.optJSONObject("data") ?: return@onSuccess
                val cm = android.webkit.CookieManager.getInstance()
                cm.setCookie("https://www.bilibili.com", "buvid3=${d.optString("b_3")}; domain=.bilibili.com; path=/")
                cm.setCookie("https://www.bilibili.com", "buvid4=${d.optString("b_4")}; domain=.bilibili.com; path=/")
            }
        }
    }

    fun fixUrl(u: String): String = when {
        u.startsWith("//") -> "https:$u"
        u.startsWith("http://") -> "https://" + u.removePrefix("http://")
        else -> u
    }

    fun parseDuration(s: String): Int {
        val parts = s.split(":").mapNotNull { it.trim().toIntOrNull() }
        return parts.fold(0) { acc, v -> acc * 60 + v }
    }

    private fun stripTags(s: String) = s.replace(Regex("<[^>]+>"), "").replace("&quot;", "\"").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")

    private fun fromCard(o: JSONObject): BVideo? {
        val bvid = o.optString("bvid")
        if (bvid.isEmpty()) return null
        val owner = o.optJSONObject("owner")
        val stat = o.optJSONObject("stat")
        return BVideo(
            bvid = bvid,
            aid = o.optLong("id", o.optLong("aid")),
            cid = o.optLong("cid"),
            title = stripTags(o.optString("title")),
            cover = fixUrl(o.optString("pic")),
            owner = owner?.optString("name") ?: o.optString("author"),
            view = stat?.optLong("view") ?: o.optLong("play"),
            duration = if (o.opt("duration") is String) parseDuration(o.optString("duration")) else o.optInt("duration"),
            desc = o.optString("desc", o.optString("description")),
            like = stat?.optLong("like", -1) ?: o.optLong("like", -1),
            fav = stat?.optLong("favorite", -1) ?: o.optLong("favorites", -1),
        )
    }

    /** 过滤：屏蔽词 + 最短时长 + 最少播放 */
    fun filter(list: List<BVideo>): List<BVideo> {
        val minDur = Rules.prefs.getInt("biliMinDur", 0)
        val minPlay = Rules.prefs.getInt("biliMinPlay", 0)
        val minLike = Rules.prefs.getInt("biliMinLikePermille", 0)
        return list.filter { v ->
            val why = Rules.check(v.title, v.desc, v.owner)
                ?: if (minDur > 0 && v.duration in 1 until minDur) "时长<${minDur}秒" else null
                ?: if (minPlay > 0 && v.view in 0 until minPlay.toLong()) "播放<$minPlay" else null
                ?: if (minLike > 0 && v.view > 1000 && v.like >= 0 && v.like * 1000 < v.view * minLike) "点赞率低" else null
            if (why != null) Rules.record("B站", why, v.title)
            why == null
        }
    }

    suspend fun recommend(freshIdx: Int): List<BVideo> {
        ensureBuvid()
        val url = signed(
            "https://api.bilibili.com/x/web-interface/wbi/index/top/feed/rcmd",
            mapOf("ps" to 20, "fresh_idx" to freshIdx, "fresh_idx_1h" to freshIdx, "fresh_type" to 4, "feed_version" to "V8", "brush" to freshIdx),
        )
        val items = Http.getJson(url, HEADERS).optJSONObject("data")?.optJSONArray("item") ?: return emptyList()
        return filter((0 until items.length()).mapNotNull { i -> items.getJSONObject(i).takeIf { it.optString("goto") == "av" }?.let { fromCard(it) } })
    }

    suspend fun popular(pn: Int): List<BVideo> {
        ensureBuvid()
        val list = Http.getJson("https://api.bilibili.com/x/web-interface/popular?ps=20&pn=$pn", HEADERS).optJSONObject("data")?.optJSONArray("list") ?: return emptyList()
        return filter((0 until list.length()).mapNotNull { fromCard(list.getJSONObject(it)) })
    }

    suspend fun search(keyword: String, page: Int): List<BVideo> {
        ensureBuvid()
        val url = signed("https://api.bilibili.com/x/web-interface/wbi/search/type", mapOf("search_type" to "video", "keyword" to keyword, "page" to page))
        val res = Http.getJson(url, HEADERS).optJSONObject("data")?.optJSONArray("result") ?: return emptyList()
        return filter((0 until res.length()).mapNotNull { fromCard(res.getJSONObject(it)) })
    }

    suspend fun followVideos(): List<BVideo> {
        ensureBuvid()
        val items = Http.getJson("https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/all?type=video&timezone_offset=-480", HEADERS)
            .optJSONObject("data")?.optJSONArray("items") ?: return emptyList()
        val out = ArrayList<BVideo>()
        for (i in 0 until items.length()) {
            val m = items.getJSONObject(i).optJSONObject("modules") ?: continue
            val a = m.optJSONObject("module_dynamic")?.optJSONObject("major")?.optJSONObject("archive") ?: continue
            val bvid = a.optString("bvid"); if (bvid.isEmpty()) continue
            out += BVideo(
                bvid = bvid, aid = a.optString("aid").toLongOrNull() ?: 0, cid = 0,
                title = a.optString("title"), cover = fixUrl(a.optString("cover")),
                owner = m.optJSONObject("module_author")?.optString("name").orEmpty(),
                view = parseCount(a.optJSONObject("stat")?.optString("play").orEmpty()),
                duration = parseDuration(a.optString("duration_text")), desc = a.optString("desc"),
            )
        }
        return filter(out)
    }

    private fun parseCount(s: String): Long {
        val t = s.trim()
        return when {
            t.endsWith("万") -> ((t.dropLast(1).toDoubleOrNull() ?: 0.0) * 10000).toLong()
            t.endsWith("亿") -> ((t.dropLast(1).toDoubleOrNull() ?: 0.0) * 100000000).toLong()
            else -> t.toLongOrNull() ?: 0
        }
    }

    suspend fun detail(bvid: String): BDetail {
        val d = Http.getJson("https://api.bilibili.com/x/web-interface/view?bvid=$bvid", HEADERS).getJSONObject("data")
        val stat = d.getJSONObject("stat")
        val v = BVideo(
            bvid = bvid, aid = d.optLong("aid"), cid = d.optLong("cid"), title = d.optString("title"),
            cover = d.optString("pic").replace("http://", "https://"), owner = d.optJSONObject("owner")?.optString("name") ?: "",
            view = stat.optLong("view"), duration = d.optInt("duration"),
        )
        return BDetail(v, d.optString("desc"), stat.optLong("like"), stat.optLong("coin"), stat.optLong("favorite"), stat.optLong("reply"), d.optLong("pubdate"))
    }

    /** 返回 MP4 直链（登录后清晰度更高）。 */
    suspend fun playUrl(bvid: String, cid: Long): String {
        val loggedIn = Http.cookie("https://www.bilibili.com", "SESSDATA") != null
        val url = signed(
            "https://api.bilibili.com/x/player/wbi/playurl",
            mapOf("bvid" to bvid, "cid" to cid, "qn" to if (loggedIn) 80 else 64, "fnval" to 1, "fnver" to 0, "fourk" to 0, "platform" to "html5", "high_quality" to 1),
        )
        val d = Http.getJson(url, HEADERS).getJSONObject("data")
        return d.getJSONArray("durl").getJSONObject(0).getString("url")
    }

    suspend fun replies(aid: Long, pn: Int): List<BReply> {
        val d = Http.getJson("https://api.bilibili.com/x/v2/reply?type=1&oid=$aid&sort=1&ps=20&pn=$pn", HEADERS).optJSONObject("data") ?: return emptyList()
        val arr = d.optJSONArray("replies") ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it) }.map {
            BReply(
                it.optJSONObject("member")?.optString("uname") ?: "",
                it.optJSONObject("content")?.optString("message") ?: "",
                it.optInt("like"),
                it.optJSONObject("member")?.optString("avatar")?.replace("http://", "https://") ?: "",
            )
        }.filter { r ->
            val why = Rules.check(null, r.message, r.uname, isComment = true)
            if (why != null) Rules.record("B站评论", why, r.message)
            why == null
        }
    }

    val playHeaders get() = HEADERS
}

data class BQuality(val qn: Int, val name: String)
data class BPlay(val url: String, val qn: Int, val qualities: List<BQuality>)
data class BSubtitle(val name: String, val url: String)
data class BSubLine(val from: Float, val to: Float, val text: String)
data class BDanmaku(val time: Float, val mode: Int, val color: Int, val text: String)
data class BRelation(val like: Boolean, val coin: Int, val fav: Boolean)
data class BFolder(val id: Long, val title: String, val faved: Boolean)

/** 播放器相关：画质、字幕、弹幕、三连。接口参考 PiliPlus / bilibili-API-collect。 */
object BiliPlayer {
    private const val MP4_MAX_QN = 80
    fun mp4Qualities(qs: List<BQuality>) = qs.filter { it.qn <= MP4_MAX_QN }

    private val H get() = BiliApi.playHeaders
    private fun csrf() = Http.cookie("https://www.bilibili.com", "bili_jct")
    fun loggedIn() = Http.cookie("https://www.bilibili.com", "SESSDATA") != null

    suspend fun play(bvid: String, cid: Long, qn: Int): BPlay {
        val url = BiliApi.signedUrl(
            "https://api.bilibili.com/x/player/wbi/playurl",
            mapOf("bvid" to bvid, "cid" to cid, "qn" to qn.coerceAtMost(MP4_MAX_QN), "fnval" to 1, "fnver" to 0, "fourk" to 0, "platform" to "html5", "high_quality" to 1),
        )
        val d = Http.getJson(url, H).getJSONObject("data")
        val aq = d.optJSONArray("accept_quality")
        val ad = d.optJSONArray("accept_description")
        val qs = mp4Qualities(if (aq != null) (0 until aq.length()).map { BQuality(aq.getInt(it), ad?.optString(it) ?: aq.getInt(it).toString()) } else emptyList())
        return BPlay(d.getJSONArray("durl").getJSONObject(0).getString("url"), d.optInt("quality", qn), qs)
    }

    suspend fun subtitles(bvid: String, cid: Long): List<BSubtitle> {
        val url = BiliApi.signedUrl("https://api.bilibili.com/x/player/wbi/v2", mapOf("bvid" to bvid, "cid" to cid))
        val arr = Http.getJson(url, H).optJSONObject("data")?.optJSONObject("subtitle")?.optJSONArray("subtitles") ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it) }.mapNotNull {
            val u = it.optString("subtitle_url")
            if (u.isBlank()) null else BSubtitle(it.optString("lan_doc", "字幕"), if (u.startsWith("//")) "https:$u" else u)
        }
    }

    suspend fun subtitleLines(url: String): List<BSubLine> {
        val body = Http.getJson(url, H).optJSONArray("body") ?: return emptyList()
        return (0 until body.length()).map { body.getJSONObject(it) }.map { BSubLine(it.optDouble("from").toFloat(), it.optDouble("to").toFloat(), it.optString("content")) }
    }

    /** 弹幕 XML（deflate 压缩），顺便过一遍屏蔽词。 */
    suspend fun danmaku(cid: Long): List<BDanmaku> = withContext(Dispatchers.IO) {
        val raw = Http.getBytes("https://api.bilibili.com/x/v1/dm/list.so?oid=$cid", H)
        val xml = try {
            val inf = Inflater(true); inf.setInput(raw)
            val out = ByteArrayOutputStream(); val buf = ByteArray(16384)
            while (!inf.finished()) { val n = inf.inflate(buf); if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break; out.write(buf, 0, n) }
            inf.end(); out.toString("UTF-8")
        } catch (e: Exception) { String(raw) }
        val useRules = Rules.prefs.getBoolean("dmRules", true)
        val re = Regex("<d p=\"([^\"]+)\">([^<]*)</d>")
        re.findAll(xml).mapNotNull { m ->
            val p = m.groupValues[1].split(",")
            val text = m.groupValues[2].replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
            if (useRules && Rules.check(null, text, null, isComment = true) != null) null
            else BDanmaku(p.getOrNull(0)?.toFloatOrNull() ?: 0f, p.getOrNull(1)?.toIntOrNull() ?: 1, p.getOrNull(3)?.toIntOrNull() ?: 0xFFFFFF, text)
        }.sortedBy { it.time }.toList()
    }

    suspend fun relation(aid: Long): BRelation {
        val d = Http.getJson("https://api.bilibili.com/x/web-interface/archive/relation?aid=$aid", H).optJSONObject("data") ?: return BRelation(false, 0, false)
        return BRelation(d.optBoolean("like"), d.optInt("coin"), d.optBoolean("favorite"))
    }

    private suspend fun post(url: String, form: Map<String, Any>): JSONObject {
        val c = csrf() ?: throw RuntimeException("先在设置里登录B站")
        val body = (form + ("csrf" to c)).entries.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value.toString(), "UTF-8")}" }
        val o = Http.send("POST", url, body, "application/x-www-form-urlencoded", H)
        if (o.optInt("code", 0) != 0) throw RuntimeException(o.optString("message", "失败"))
        return o
    }

    suspend fun like(aid: Long, on: Boolean) { post("https://api.bilibili.com/x/web-interface/archive/like", mapOf("aid" to aid, "like" to if (on) 1 else 2)) }
    suspend fun coin(aid: Long, n: Int) { post("https://api.bilibili.com/x/web-interface/coin/add", mapOf("aid" to aid, "multiply" to n, "select_like" to 0)) }

    suspend fun folders(aid: Long): List<BFolder> {
        val mid = Http.cookie("https://www.bilibili.com", "DedeUserID") ?: throw RuntimeException("先在设置里登录B站")
        val list = Http.getJson("https://api.bilibili.com/x/v3/fav/folder/created/list-all?type=2&rid=$aid&up_mid=$mid", H)
            .optJSONObject("data")?.optJSONArray("list") ?: return emptyList()
        return (0 until list.length()).map { list.getJSONObject(it) }.map { BFolder(it.optLong("id"), it.optString("title"), it.optInt("fav_state") == 1) }
    }

    suspend fun setFav(aid: Long, add: List<Long>, del: List<Long>) {
        post("https://api.bilibili.com/x/v3/fav/resource/deal", mapOf("rid" to aid, "type" to 2, "add_media_ids" to add.joinToString(","), "del_media_ids" to del.joinToString(",")))
    }
}
