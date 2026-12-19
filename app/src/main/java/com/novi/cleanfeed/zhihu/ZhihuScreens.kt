package com.novi.cleanfeed.zhihu

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.novi.cleanfeed.Nav
import com.novi.cleanfeed.Screen
import com.novi.cleanfeed.ui.Accent
import com.novi.cleanfeed.ui.ErrorBox
import com.novi.cleanfeed.ui.Loading
import com.novi.cleanfeed.ui.Sub
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.novi.cleanfeed.ui.Card
import com.novi.cleanfeed.ui.EmptyHint
import com.novi.cleanfeed.ui.Pill
import com.novi.cleanfeed.ui.Refreshable
import com.novi.cleanfeed.ui.SearchingBar
import com.novi.cleanfeed.ui.Segments
import com.novi.cleanfeed.ui.SiteHeader
import com.novi.cleanfeed.ui.TopBack
import com.novi.cleanfeed.ui.ZhihuBlue
import com.novi.cleanfeed.ui.glass
import com.novi.cleanfeed.ui.Body
import com.novi.cleanfeed.ui.Collapsible
import com.novi.cleanfeed.ui.HeaderOverlay
import com.novi.cleanfeed.ui.Theme
import com.novi.cleanfeed.rules.Rules
import androidx.compose.foundation.layout.navigationBarsPadding
import kotlinx.coroutines.launch

class ZFeed(val loader: suspend (next: String?) -> ZPage<ZItem>) {
    val items = mutableStateListOf<ZItem>()
    var next: String? = null
    var end by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    private val seen = HashSet<String>()

    suspend fun more() {
        if (loading || end) return
        loading = true; error = null
        try {
            var got = 0; var tries = 0
            while (got < 5 && tries < 4 && !end) {
                tries++
                val p = loader(next)
                val fresh = p.items.filter { seen.add(it.type + it.id) }
                items.addAll(fresh); got += fresh.size
                next = p.next
                if (p.next == null) end = true
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "加载失败" } finally { loading = false }
    }

    suspend fun refresh() { items.clear(); seen.clear(); next = null; end = false; more() }
}

object ZhihuState {
    val follow = ZFeed { ZhihuApi.follow(it) }
    val rcmd = ZFeed { ZhihuApi.recommend(it) }
    val hot = ZFeed { if (it == null) ZhihuApi.hot() else ZPage(emptyList(), null) }
    // 话题订阅：只拉定好的话题，别的不要
    val topics = listOf("计算机网络", "Linux", "Java", "人工智能", "心理学", "历史", "健身")
    var topicIdx by mutableIntStateOf(0)
    val topicFeeds = topics.map { w -> ZFeed { ZhihuApi.topic(w, it) } }
    var search: ZFeed? by mutableStateOf(null)
    var word by mutableStateOf("")
    var tab by mutableIntStateOf(0) // 0关注 1话题 2推荐 3热榜，默认关注流
}

@Composable
fun ZhihuHome() {
    val scope = rememberCoroutineScope()
    val s = ZhihuState.search
    if (s != null) BackHandler { ZhihuState.search = null }
    HeaderOverlay(header = {
        SiteHeader("知乎", ZhihuBlue, "搜索问题、回答") { w ->
            ZhihuState.word = w
            val f = ZFeed { ZhihuApi.search(w, it) }
            ZhihuState.search = f
            scope.launch { f.more() }
        }
        if (s != null) SearchingBar(ZhihuState.word, ZhihuBlue) { ZhihuState.search = null }
        else {
            Segments(listOf("关注", "话题", "推荐", "热榜"), ZhihuState.tab, ZhihuBlue) { ZhihuState.tab = it }
            if (ZhihuState.tab == 1) Segments(ZhihuState.topics, ZhihuState.topicIdx, ZhihuBlue) { ZhihuState.topicIdx = it }
        }
    }) { top ->
        when {
            s != null -> ZList(s, top = top)
            ZhihuState.tab == 0 -> ZList(ZhihuState.follow, top = top)
            ZhihuState.tab == 1 -> ZList(ZhihuState.topicFeeds[ZhihuState.topicIdx], top = top)
            ZhihuState.tab == 2 -> ZList(ZhihuState.rcmd, top = top)
            else -> ZList(ZhihuState.hot, ranked = true, top = top)
        }
    }
}

@Composable
fun ZList(feed: ZFeed, ranked: Boolean = false, top: androidx.compose.ui.unit.Dp = 0.dp) {
    val scope = rememberCoroutineScope()
    // 按 feed 区分滚动位置，切话题时不会带着上一个的位置
    val state = remember(feed) { androidx.compose.foundation.lazy.LazyListState() }
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(feed) { if (feed.items.isEmpty()) feed.more() }
    LaunchedEffect(feed, state) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= feed.items.size - 3 && !feed.loading && feed.error == null && feed.items.isNotEmpty()) feed.more()
        }
    }
    Refreshable(refreshing, { scope.launch { refreshing = true; feed.refresh(); refreshing = false } }) {
        LazyColumn(
            state = state,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = top + 8.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(feed.items, key = { _, it -> it.type + it.id }) { i, it -> ZCard(it, if (ranked) i + 1 else 0) }
            item {
                when {
                    feed.loading && !refreshing -> Loading()
                    feed.error != null -> ErrorBox(feed.error!!, { scope.launch { feed.more() } }) {
                        if (!ZhihuApi.loggedIn()) Pill("登录知乎", ZhihuBlue, { Nav.go(Screen.Login(0)) }, filled = true)
                    }
                    feed.end && feed.items.isNotEmpty() -> EmptyHint("没有更多了")
                }
            }
        }
    }
}

@Composable
fun ZCard(it: ZItem, rank: Int = 0) {
    Row(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).clickable {
            if (it.type == "question") Nav.go(Screen.ZQuestion(it)) else Nav.go(Screen.ZAnswer(it))
        }.padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (rank > 0) Text(
            rank.toString(), fontSize = 18.sp, fontWeight = FontWeight.Bold,
            color = when (rank) { 1 -> Color(0xFFFF5A4E); 2 -> Color(0xFFFF8A3D); 3 -> Color(0xFFFFB020); else -> Sub },
            modifier = Modifier.width(24.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(it.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp)
            if (it.author.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(18.dp).clip(CircleShape).background(ZhihuBlue.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                    Text(it.author.take(1), color = ZhihuBlue, fontSize = 10.sp)
                }
                Text("  " + it.author, color = Sub, fontSize = 12.sp, maxLines = 1)
            }
            if (it.excerpt.isNotBlank()) Text(it.excerpt, fontSize = 14.sp, color = Body, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp)
            val meta = buildList {
                if (it.voteup > 0) add("${it.voteup} 赞同")
                if (it.comments > 0) add("${it.comments} 评论")
                if (it.type == "article") add("文章")
                if (it.type == "question" && rank == 0) add("问题")
            }.joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, color = Sub, fontSize = 12.sp)
        }
    }
}

@Composable
fun BackRow(title: String) = TopBack(title) { Nav.back() }

@Composable
fun ZhihuQuestionScreen(q: ZItem) {
    val feed = remember(q.questionId) { ZFeed { ZhihuApi.questionAnswers(q.questionId, it) } }
    Column(Modifier.fillMaxSize()) {
        BackRow(q.title)
        ZList(feed)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ZhihuAnswerScreen(item: ZItem) {
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var content by remember { mutableStateOf<ZContent?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    var voted by remember { mutableStateOf(false) }
    var votes by remember { mutableIntStateOf(item.voteup) }
    var showFav by remember { mutableStateOf(false) }
    val cols = remember { mutableStateListOf<ZCollection>() }
    val comments = remember { mutableStateListOf<ZComment>() }
    var cNext by remember { mutableStateOf<String?>(null) }
    var cEnd by remember { mutableStateOf(false) }
    var cLoading by remember { mutableStateOf(false) }
    fun toast(s: String) = android.widget.Toast.makeText(ctx, s, android.widget.Toast.LENGTH_SHORT).show()

    suspend fun loadContent() {
        error = null
        try { val c = ZhihuApi.content(item); content = c; voted = c.voted; votes = c.voteup } catch (e: Exception) { error = e.message ?: "加载失败" }
    }
    suspend fun loadComments() {
        if (cLoading || cEnd) return
        cLoading = true
        try {
            val p = ZhihuApi.comments(item, cNext)
            comments.addAll(p.items); cNext = p.next; if (p.next == null) cEnd = true
        } catch (_: Exception) { cEnd = true } finally { cLoading = false }
    }
    LaunchedEffect(item.id) { loadContent() }

    if (showFav) androidx.compose.material3.AlertDialog(
        onDismissRequest = { showFav = false },
        containerColor = Card,
        title = { Text("收藏到") },
        text = {
            Column {
                if (cols.isEmpty()) Text("加载中…（没有收藏夹的话先去知乎建一个）", color = Sub, fontSize = 13.sp)
                cols.forEachIndexed { i, c ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            scope.launch {
                                runCatching { ZhihuApi.setCollection(item, c.id, !c.faved); cols[i] = c.copy(faved = !c.faved) }
                                    .onFailure { toast(it.message ?: "收藏失败") }
                            }
                        }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (c.faved) "★" else "☆", color = if (c.faved) Color(0xFFFFB020) else Sub, fontSize = 18.sp)
                        Text("  " + c.title, fontSize = 15.sp)
                    }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { showFav = false }) { Text("完成", color = Accent) } },
    )

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        BackRow(item.title)
        Segments(listOf("正文", "评论"), tab, ZhihuBlue) { tab = it; if (it == 1 && comments.isEmpty()) scope.launch { loadComments() } }
        if (tab == 0) {
            val h = content?.html
            when {
                error != null -> ErrorBox(error!!, { scope.launch { loadContent() } })
                h == null -> Loading()
                else -> {
                    val dark = Theme.dark
                    val fs = Rules.prefs.getInt("zhFont", 17)
                    val fg = if (dark) "#e4e4e6" else "#1c1c1e"
                    val sub = if (dark) "#9e9e9e" else "#6e6e73"
                    val codeBg = if (dark) "rgba(255,255,255,.08)" else "rgba(0,0,0,.06)"
                    val page = """
                        <html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                        <style>
                        body{background:transparent;color:$fg;font-size:${fs}px;line-height:1.85;padding:4px 16px 110px;margin:0;word-break:break-word;font-family:sans-serif}
                        img{max-width:100%;height:auto;border-radius:8px}
                        figure{margin:12px 0}a{color:#1772f6}blockquote{border-left:3px solid $sub;margin:8px 0;padding-left:10px;color:$sub}
                        pre,code{background:$codeBg;white-space:pre-wrap;border-radius:4px}
                        .author{color:$sub;font-size:13px;margin:8px 0 12px}
                        </style></head><body>
                        <div class="author">${item.author}</div>
                        ${h.replace(Regex("src=\"data:[^\"]*\""), "").replace("data-actualsrc=", "src=").replace("data-original=", "data-o=")}
                        </body></html>
                    """.trimIndent()
                    androidx.compose.runtime.key(dark, fs) {
                        AndroidView(
                            factory = { c ->
                                WebView(c).apply {
                                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                    settings.javaScriptEnabled = false
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                                            runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(req.url.toString()))) }
                                            return true
                                        }
                                    }
                                    loadDataWithBaseURL("https://www.zhihu.com/", page, "text/html", "utf-8", null)
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        } else {
            val state = rememberLazyListState()
            LaunchedEffect(state) {
                snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
                    if (last >= comments.size - 3 && comments.isNotEmpty()) loadComments()
                }
            }
            LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 100.dp)) {
                itemsIndexed(comments) { _, c ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).glass(RoundedCornerShape(12.dp)).padding(12.dp)) {
                        Text(c.author, color = ZhihuBlue, fontSize = 12.sp)
                        Text(c.content, fontSize = 14.sp, lineHeight = 20.sp)
                        if (c.like > 0) Text("👍 ${c.like}", color = Sub, fontSize = 11.sp)
                    }
                }
                item {
                    when {
                        cLoading -> Loading()
                        comments.isEmpty() && cEnd -> EmptyHint("没有评论，或都被过滤了")
                    }
                }
            }
        }
    }
    // 底部玻璃操作条：赞同 / 收藏 / 评论
    Row(
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp).fillMaxWidth()
            .glass(RoundedCornerShape(26.dp)).padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            (if (voted) "▲ 已赞同 " else "▲ 赞同 ") + votes, color = if (voted) Color.White else ZhihuBlue, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (voted) ZhihuBlue else ZhihuBlue.copy(alpha = 0.14f)).clickable {
                val up = !voted
                scope.launch {
                    runCatching { val n = ZhihuApi.vote(item, up); voted = up; votes = if (n >= 0) n else votes + if (up) 1 else -1 }
                        .onFailure { toast(it.message ?: "操作失败") }
                }
            }.padding(horizontal = 16.dp, vertical = 9.dp),
        )
        Text("☆ 收藏", fontSize = 14.sp, modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
            if (!ZhihuApi.loggedIn()) { toast("先在设置里登录知乎"); return@clickable }
            cols.clear(); showFav = true
            scope.launch { runCatching { cols.addAll(ZhihuApi.collections(item)) }.onFailure { toast(it.message ?: "加载收藏夹失败"); showFav = false } }
        }.padding(horizontal = 14.dp, vertical = 9.dp))
        Text("💬 ${content?.comments ?: item.comments}", fontSize = 14.sp, modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
            tab = 1; if (comments.isEmpty()) scope.launch { loadComments() }
        }.padding(horizontal = 14.dp, vertical = 9.dp))
    }
    }
}
