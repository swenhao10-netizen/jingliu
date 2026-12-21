package com.novi.cleanfeed.daily

import com.novi.cleanfeed.net.DESKTOP_UA
import com.novi.cleanfeed.net.Http
import com.novi.cleanfeed.rules.Rules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.math.ln

class WItem(val src: String, val id: String, val title: String, val desc: String, val author: String, val url: String, val n: Long)

object WebSrc {
    val EXTRA = listOf("gh" to "GitHub 新项目", "hn" to "Hacker News · Show HN", "v2" to "V2EX · 分享创造")
    fun on(k: String) = Rules.prefs.getBoolean("src_$k", false)
    fun set(k: String, v: Boolean) = Rules.prefs.edit().putBoolean("src_$k", v).apply()

    private val client by lazy { Http.client.newBuilder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS).build() }

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(url).header("User-Agent", DESKTOP_UA).build()).execute().use { r ->
            if (!r.isSuccessful) throw RuntimeException("HTTP ${r.code}")
            r.body?.string() ?: ""
        }
    }

    suspend fun helloGithub(): List<WItem> {
        val a = JSONObject(get("https://api.hellogithub.com/v1/?sort_by=featured&page=1")).optJSONArray("data") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
            WItem("HelloGitHub", o.optString("item_id"), o.optString("full_name") + "：" + o.optString("title"), o.optString("summary"), o.optString("author"),
                "https://hellogithub.com/repository/" + o.optString("item_id"), o.optLong("clicks_total"))
        }
    }

    suspend fun github(): List<WItem> {
        val since = LocalDate.now().minusDays(7)
        val out = ArrayList<WItem>()
        listOf("llm", "ai-agent").forEach { t ->
            val a = JSONObject(get("https://api.github.com/search/repositories?q=topic:$t+created:>$since&sort=stars&per_page=15")).optJSONArray("items") ?: return@forEach
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out += WItem("GitHub", o.optString("full_name"), o.optString("full_name"), o.optString("description"), o.optJSONObject("owner")?.optString("login") ?: "", o.optString("html_url"), o.optLong("stargazers_count"))
            }
        }
        return out
    }

    suspend fun hn(): List<WItem> {
        val t = System.currentTimeMillis() / 1000 - 3 * 86400
        val a = JSONObject(get("https://hn.algolia.com/api/v1/search?tags=show_hn&numericFilters=points%3E30,created_at_i%3E$t&hitsPerPage=40")).optJSONArray("hits") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
            val id = o.optString("objectID")
            val u = o.optString("url").takeIf { it.startsWith("http") } ?: "https://news.ycombinator.com/item?id=$id"
            WItem("HN", id, o.optString("title").removePrefix("Show HN: "), "", o.optString("author"), u, o.optLong("points"))
        }
    }

    suspend fun v2ex(): List<WItem> {
        val a = JSONArray(get("https://www.v2ex.com/api/topics/show.json?node_name=create"))
        return (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optInt("replies") >= 5 }.map { o ->
            WItem("V2EX", o.optString("id"), o.optString("title"), o.optString("content").take(200), o.optJSONObject("member")?.optString("username") ?: "", o.optString("url"), o.optLong("replies"))
        }
    }

    fun score(w: WItem): Pair<Double, String> = when (w.src) {
        "GitHub" -> (ln(w.n + 1.0) + 2) to "★ ${w.n}"
        "HN" -> ln(w.n + 1.0) + 1 to "${w.n} 分"
        "V2EX" -> ln(w.n + 1.0) + 3 to "${w.n} 回复"
        else -> (ln(w.n + 1.0) / 2 + 3) to "${w.n} 次浏览"
    }
}
