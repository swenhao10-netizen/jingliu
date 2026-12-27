package com.novi.cleanfeed.daily

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.novi.cleanfeed.bili.BVideo
import com.novi.cleanfeed.bili.BiliApi
import com.novi.cleanfeed.bili.BiliPlayer
import com.novi.cleanfeed.rules.Rules
import com.novi.cleanfeed.zhihu.ZItem
import com.novi.cleanfeed.zhihu.ZhihuApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.ln

class Pick(val cat: Int, val score: Double, val reason: String, val z: ZItem? = null, val b: BVideo? = null, val w: WItem? = null) {
    val key get() = z?.let { "z" + it.type + it.id } ?: b?.let { "b" + it.bvid } ?: ("w" + w!!.src + w.id)
    val src get() = if (z != null) "知乎" else if (b != null) "B站" else w!!.src
}

private fun <T> mix(groups: Collection<List<T>>): List<T> {
    val its = groups.map { it.iterator() }
    val out = ArrayList<T>()
    while (its.any { it.hasNext() }) its.forEach { if (it.hasNext()) out += it.next() }
    return out
}

object Daily {
    val CATS = listOf("AI", "计算机", "产品与工具", "其他")
    private val CAT_KEYS = listOf(
        listOf("ai", "人工智能", "大模型", "llm", "agent", "智能体", "rag", "aigc", "gpt", "claude", "deepseek", "提示词", "机器学习", "深度学习", "神经网络", "生成式"),
        listOf("java", "python", "linux", "网络", "编程", "算法", "计算机", "代码", "数据库", "后端", "前端", "操作系统", "tcp", "http", "服务器", "开发者", "程序员", "kotlin", "安卓", "android", "git"),
        listOf("产品", "创业", "独立开发", "效率", "工具", "副业", "软件推荐", "app", "笔记", "notion", "自动化"),
    )
    private val WORDS = listOf(
        listOf("大模型 Agent", "AIGC 教程"),
        listOf("Java", "Linux", "计算机网络"),
        listOf("独立开发", "效率工具"),
        listOf("心理学", "历史", "健身"),
    )
    private val DEF_QUOTA = listOf(6, 6, 4, 4)
    fun quota(i: Int) = Rules.prefs.getInt("dailyQ$i", DEF_QUOTA[i])
    fun setQuota(i: Int, v: Int) = Rules.prefs.edit().putInt("dailyQ$i", v).apply()

    val picks = mutableStateListOf<Pick>()
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var day by mutableStateOf("")

    private val p get() = Rules.prefs
    private fun today() = LocalDate.now().toString()

    fun classify(text: String): Int {
        val t = text.lowercase()
        CAT_KEYS.forEachIndexed { i, ks -> if (ks.any { k -> if (k == "ai" || k == "app") Regex("(^|[^a-z])$k([^a-z]|$)").containsMatchIn(t) else t.contains(k) }) return i }
        return 3
    }

    private fun scoreZ(z: ZItem): Pair<Double, String>? {
        if (z.type == "question") return null
        if (z.voteup < 50) return null
        val s = ln(z.voteup + 1.0) + (z.excerpt.length.coerceAtMost(200) / 100.0)
        return s to "赞同 ${fmt(z.voteup.toLong())}"
    }

    private fun scoreB(v: BVideo, follow: Boolean): Pair<Double, String>? {
        if (v.duration in 1 until 180) return null
        if (follow) return (6.0 + ln(v.view + 1.0) / 4) to "关注的 UP"
        if (v.view < 5000) return null
        val favRate = if (v.fav >= 0) v.fav.toDouble() / v.view else -1.0
        val likeRate = if (v.like >= 0) v.like.toDouble() / v.view else -1.0
        return when {
            favRate >= 0 -> {
                if (favRate < 0.01) return null
                (ln(v.view + 1.0) / 2 + favRate * 100) to "收藏率 ${"%.1f".format(favRate * 100)}%"
            }
            likeRate >= 0 -> (ln(v.view + 1.0) / 2 + likeRate * 40) to "点赞率 ${"%.1f".format(likeRate * 100)}%"
            else -> ln(v.view + 1.0) / 2 to "播放 ${fmt(v.view)}"
        }
    }

    private fun fmt(n: Long) = if (n >= 10000) "%.1f万".format(n / 10000.0) else n.toString()

    enum class Cache { SAVED, BUILD }
    fun cacheState(savedDay: String?, today: String) = if (savedDay == today) Cache.SAVED else Cache.BUILD

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    fun ensure() {
        if (day == today() || loading) return
        when (cacheState(p.getString("dailyDay", ""), today())) {
            Cache.SAVED -> { runCatching { load(JSONArray(p.getString("dailyPicks", "[]"))) }; day = today() }
            Cache.BUILD -> refresh()
        }
    }

    fun refresh(): Job = job?.takeIf { it.isActive } ?: scope.launch { build() }.also { job = it }

    private suspend fun build() {
        loading = true; error = null
        try {
            val out = withContext(Dispatchers.Default) { collect() }
            picks.clear(); picks.addAll(out); day = today()
        } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "生成失败" } finally { loading = false }
    }

    private suspend fun collect(): List<Pick> {
        val seen = JSONArray(p.getString("dailySeen", "[]")).let { a -> (0 until a.length()).map { a.getString(it) }.toHashSet() }
        val zq = kotlinx.coroutines.sync.Semaphore(2)
        val bq = kotlinx.coroutines.sync.Semaphore(2)
        val pool = coroutineScope {
            val jobs = ArrayList<kotlinx.coroutines.Deferred<List<Pick>>>()
            jobs += async { zq.withPermit { safe { zhFollow() } } }
            if (BiliPlayer.loggedIn()) jobs += async { bq.withPermit { safe { BiliApi.followVideos(record = false).mapNotNull { v -> scoreB(v, true)?.let { (s, r) -> Pick(classify(v.title + " " + v.desc), s, r, b = v) } } } } }
            jobs += async { safe { webPicks(WebSrc.helloGithub()) } }
            if (WebSrc.on("gh")) jobs += async { safe { webPicks(WebSrc.github(), 0) } }
            if (WebSrc.on("hn")) jobs += async { safe { webPicks(WebSrc.hn()) } }
            if (WebSrc.on("v2")) jobs += async { safe { webPicks(WebSrc.v2ex()) } }
            WORDS.forEachIndexed { ci, ws -> ws.forEach { w ->
                jobs += async { zq.withPermit { safe { zhSearch(w, ci) } } }
                for (pg in 1..2) jobs += async { bq.withPermit { safe { BiliApi.search(w, pg, record = false).mapNotNull { v -> scoreB(v, false)?.let { (s, r) -> Pick(ci, s, r, b = v) } } } } }
            } }
            jobs.awaitAll().flatten()
        }
        val uniq = pool.filter { it.key !in seen }.groupBy { it.key }.map { (_, v) -> v.maxBy { it.score } }
        val total = CATS.indices.sumOf { quota(it) }
        val chosen = LinkedHashSet<Pick>()
        for (ci in CATS.indices) {
            val bySrc = uniq.filter { it.cat == ci }.groupBy { it.src }.values.map { l -> l.sortedByDescending { it.score } }
            chosen += mix(bySrc).take(quota(ci))
        }
        val rest = uniq.filter { it !in chosen }.groupBy { it.src }.values.map { l -> l.sortedByDescending { it.score } }
        mix(rest).forEach { if (chosen.size < total) chosen += it }
        val out = mix(chosen.groupBy { it.src }.values.map { l -> l.sortedByDescending { it.score } })
        if (out.isEmpty()) throw RuntimeException(if (pool.isEmpty()) "知乎和 B 站都没拉到内容，检查网络或登录" else "今天没有够格的新内容")
        save(out, seen)
        return out
    }

    private fun webPicks(list: List<WItem>, cat: Int? = null) = list.filter { Rules.check(it.title, it.desc, it.author) == null }.map { web(it, cat) }

    private fun web(w: WItem, cat: Int? = null): Pick {
        val (sc, r) = WebSrc.score(w)
        return Pick(cat ?: classify(w.title + " " + w.desc).let { if (it == 3 && w.src != "V2EX") 0 else it }, sc, r, w = w)
    }

    private suspend fun zhSearch(w: String, ci: Int): List<Pick> {
        val out = ArrayList<Pick>()
        var next: String? = null
        repeat(2) {
            val pg = ZhihuApi.search(w, next, record = false)
            pg.items.forEach { z -> scoreZ(z)?.let { (s, r) -> out += Pick(ci, s, r, z = z) } }
            next = pg.next ?: return out
        }
        return out
    }

    private suspend fun zhFollow(): List<Pick> {
        if (!ZhihuApi.loggedIn()) return emptyList()
        val out = ArrayList<Pick>()
        var next: String? = null
        repeat(2) {
            val pg = ZhihuApi.following(next, record = false)
            pg.items.forEach { z -> scoreZ(z)?.let { (s, r) -> out += Pick(classify(z.title + " " + z.excerpt), s + 2, "关注的人 · $r", z = z) } }
            next = pg.next ?: return out
        }
        return out
    }

    private suspend fun <T> safe(f: suspend () -> List<T>): List<T> = try { f() } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }

    fun dismiss(pk: Pick) { picks.remove(pk); save(picks.toList(), null) }

    private fun save(list: List<Pick>, seen: HashSet<String>?) {
        val arr = JSONArray()
        list.forEach { pk ->
            val o = JSONObject().put("cat", pk.cat).put("score", pk.score).put("reason", pk.reason)
            pk.z?.let { z -> o.put("z", JSONObject().put("type", z.type).put("id", z.id).put("qid", z.questionId).put("title", z.title).put("excerpt", z.excerpt).put("author", z.author).put("vote", z.voteup).put("cm", z.comments)) }
            pk.b?.let { b -> o.put("b", JSONObject().put("bvid", b.bvid).put("aid", b.aid).put("cid", b.cid).put("title", b.title).put("cover", b.cover).put("owner", b.owner).put("view", b.view).put("dur", b.duration).put("desc", b.desc).put("like", b.like).put("fav", b.fav)) }
            pk.w?.let { w -> o.put("w", JSONObject().put("src", w.src).put("id", w.id).put("title", w.title).put("desc", w.desc).put("author", w.author).put("url", w.url).put("n", w.n)) }
            arr.put(o)
        }
        val e = p.edit().putString("dailyDay", today()).putString("dailyPicks", arr.toString())
        if (seen != null) {
            val all = (seen.toList() + list.map { it.key }).takeLast(600)
            e.putString("dailySeen", JSONArray(all).toString())
        }
        e.apply()
    }

    private fun load(arr: JSONArray) {
        val out = ArrayList<Pick>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val z = o.optJSONObject("z")?.let { ZItem(it.getString("type"), it.getString("id"), it.optString("qid"), it.optString("title"), it.optString("excerpt"), it.optString("author"), it.optInt("vote"), it.optInt("cm")) }
            val b = o.optJSONObject("b")?.let { BVideo(it.getString("bvid"), it.optLong("aid"), it.optLong("cid"), it.optString("title"), it.optString("cover"), it.optString("owner"), it.optLong("view"), it.optInt("dur"), it.optString("desc"), it.optLong("like", -1), it.optLong("fav", -1)) }
            val w = o.optJSONObject("w")?.let { WItem(it.optString("src"), it.optString("id"), it.optString("title"), it.optString("desc"), it.optString("author"), it.optString("url"), it.optLong("n")) }
            if (z == null && b == null && w == null) continue
            out += Pick(o.optInt("cat", 3), o.optDouble("score"), o.optString("reason"), z, b, w)
        }
        picks.clear(); picks.addAll(out)
    }
}
