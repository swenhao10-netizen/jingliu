package com.novi.cleanfeed.rules

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** 三站共用的屏蔽规则：内置分类词表 + 自定义 + 白名单 + 已停用。 */
object Rules {
    val CAT_KEYS = listOf("ad", "sale", "money", "bait", "emotion", "health", "meta", "fan", "meme", "classic")

    lateinit var prefs: SharedPreferences
    private lateinit var appContext: Context
    private val catCache = HashMap<String, Pair<String, List<String>>>()

    @Volatile private var words: List<Pair<String, String>> = emptyList() // norm -> 原词
    @Volatile private var regexes: List<Pair<Regex, String>> = emptyList()
    @Volatile private var authors: List<String> = emptyList()
    @Volatile private var whites: List<String> = emptyList()

    fun init(ctx: Context) {
        appContext = ctx.applicationContext
        prefs = ctx.getSharedPreferences("cleanfeed", Context.MODE_PRIVATE)
        rebuild()
    }

    private val NORM_RE = Regex("[\\s\\u200b\\u00a0·.\\-_|｜*~～!！?？,，。、:：;；\"“”'‘’()（）【】\\[\\]<>《》#/\\\\]")
    fun norm(s: String?): String = (s ?: "").lowercase().replace(NORM_RE, "")

    fun catName(k: String): String = loadCat(k).first
    fun catWords(k: String): List<String> = loadCat(k).second

    private fun loadCat(k: String): Pair<String, List<String>> = catCache.getOrPut(k) {
        val text = try {
            appContext.assets.open("words/$k.txt").bufferedReader().readText()
        } catch (e: Exception) { "" }
        val lines = text.split("\n").map { it.trim() }
        val name = lines.firstOrNull { it.startsWith("# ") }?.removePrefix("# ") ?: k
        name to lines.filter { it.isNotEmpty() && !it.startsWith("#") }
    }

    fun catOn(k: String) = prefs.getBoolean("cat_$k", true)
    fun disabled(): Set<String> = prefs.getStringSet("disabled", emptySet()) ?: emptySet()

    /** 当前生效的全部规则（原样字符串），也给抖音网页用。 */
    fun activeRules(): List<String> {
        val off = disabled()
        val out = LinkedHashSet<String>()
        for (k in CAT_KEYS) if (catOn(k)) catWords(k).forEach { if (it !in off) out += it }
        prefs.getString("custom", "")!!.split("\n").map { it.trim() }.forEach { if (it.isNotEmpty() && it !in off) out += it }
        return out.toList()
    }

    fun whiteList(): List<String> = prefs.getString("white", "")!!.split("\n").map { it.trim() }.filter { it.isNotEmpty() }

    fun rebuild() {
        val w = ArrayList<Pair<String, String>>()
        val r = ArrayList<Pair<Regex, String>>()
        val a = ArrayList<String>()
        for (l in activeRules()) {
            if (l.startsWith("!") || l.startsWith("#")) continue
            val re = ruleRegex(l)
            if (re != null) {
                r += re to l
            } else if (isRegexRule(l)) {
                continue
            } else if (l.startsWith("@") && l.length > 1) {
                a += norm(l.substring(1))
            } else {
                val n = norm(l)
                if (n.isNotEmpty()) w += n to l
            }
        }
        words = w; regexes = r; authors = a
        whites = whiteList().map { norm(it) }.filter { it.isNotEmpty() }
    }

    private fun isRegexRule(l: String) = l.length > 2 && l.startsWith("/") && l.lastIndexOf('/') > 0

    fun ruleRegex(l: String): Regex? {
        if (!isRegexRule(l)) return null
        return runCatching { Regex(l.substring(1, l.lastIndexOf('/')), RegexOption.IGNORE_CASE) }.getOrNull()
    }

    /** 命中返回规则原文，否则 null。title 和 text 分开传，按匹配范围设置决定看哪些。 */
    fun check(title: String?, text: String?, author: String?, isComment: Boolean = false): String? {
        val scope = prefs.getString("scope", "card")
        val body = when {
            isComment -> text ?: ""
            scope == "title" -> title ?: ""
            else -> (title ?: "") + " " + (text ?: "")
        }
        val nAll = norm(body)
        val nAuthor = norm(author)
        if (whites.any { nAll.contains(it) || (nAuthor.isNotEmpty() && nAuthor.contains(it)) }) return null
        if (nAuthor.isNotEmpty()) authors.firstOrNull { nAuthor.contains(it) }?.let { return "@$it" }
        words.firstOrNull { nAll.contains(it.first) }?.let { return it.second }
        regexes.firstOrNull { it.first.containsMatchIn(body) }?.let { return it.second }
        return null
    }

    // ---- 统计 ----
    @Synchronized
    fun record(site: String, rule: String, snippet: String) {
        try {
            val hits = JSONObject(prefs.getString("hits", "{}")!!)
            hits.put(rule, hits.optInt(rule, 0) + 1)
            val log = JSONArray(prefs.getString("log", "[]")!!)
            val nl = JSONArray()
            nl.put("[$site] $rule｜${snippet.replace(Regex("\\s+"), " ").take(60)}")
            for (i in 0 until minOf(log.length(), 79)) nl.put(log.getString(i))
            prefs.edit()
                .putString("hits", hits.toString())
                .putString("log", nl.toString())
                .putInt("blockedTotal", prefs.getInt("blockedTotal", 0) + 1)
                .apply()
        } catch (_: Exception) { }
    }

    fun hits(): List<Pair<String, Int>> = try {
        val o = JSONObject(prefs.getString("hits", "{}")!!)
        o.keys().asSequence().map { it to o.optInt(it) }.sortedByDescending { it.second }.toList()
    } catch (e: Exception) { emptyList() }

    fun log(): List<String> = try {
        val a = JSONArray(prefs.getString("log", "[]")!!)
        (0 until a.length()).map { a.getString(it) }
    } catch (e: Exception) { emptyList() }

    fun disable(rule: String) {
        val s = HashSet(disabled()); s += rule
        prefs.edit().putStringSet("disabled", s).apply(); rebuild()
    }

    fun clearStats() { prefs.edit().putString("hits", "{}").putString("log", "[]").putInt("blockedTotal", 0).apply() }

    /** 给抖音/登录网页注入的配置 */
    fun webConfigJson(): String {
        val o = JSONObject()
        o.put("rules", JSONArray(activeRules()))
        o.put("white", JSONArray(whiteList()))
        o.put("scope", prefs.getString("scope", "card"))
        o.put("adapt", true)
        o.put("dark", prefs.getBoolean("dark", true))
        o.put("noApp", true)
        o.put("skip", prefs.getBoolean("skip", true))
        o.put("dyDm", prefs.getBoolean("dyDm", false))
        o.put("minDur", 0)
        o.put("font", 100)
        return o.toString()
    }
}
