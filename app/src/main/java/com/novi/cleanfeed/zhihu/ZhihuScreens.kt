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
        } catch (e: Exception) { error = e.message ?: "加载失败" } finally { loading = false }
    }

    suspend fun refresh() { items.clear(); seen.clear(); next = null; end = false; more() }
}

object ZhihuState {
    val rcmd = ZFeed { ZhihuApi.recommend(it) }
    val hot = ZFeed { if (it == null) ZhihuApi.hot() else ZPage(emptyList(), null) }
    var search: ZFeed? by mutableStateOf(null)
    var word by mutableStateOf("")
    var tab by mutableIntStateOf(0)
}

@Composable
fun ZhihuHome() {
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        SiteHeader("知乎", ZhihuBlue, "搜索问题、回答") { w ->
            ZhihuState.word = w
            val f = ZFeed { ZhihuApi.search(w, it) }
            ZhihuState.search = f
            scope.launch { f.more() }
        }
        val s = ZhihuState.search
        if (s != null) {
            BackHandler { ZhihuState.search = null }
            SearchingBar(ZhihuState.word, ZhihuBlue) { ZhihuState.search = null }
            ZList(s)
        } else {
            Segments(listOf("推荐", "热榜"), ZhihuState.tab, ZhihuBlue) { ZhihuState.tab = it }
            if (ZhihuState.tab == 0) ZList(ZhihuState.rcmd) else ZList(ZhihuState.hot, ranked = true)
        }
    }
}

@Composable
fun ZList(feed: ZFeed, ranked: Boolean = false) {
    val scope = rememberCoroutineScope()
    val state = rememberLazyListState()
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
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 110.dp),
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
            if (it.excerpt.isNotBlank()) Text(it.excerpt, fontSize = 14.sp, color = Color(0xFFB8B8BC), maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp)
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
    var html by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    val comments = remember { mutableStateListOf<ZComment>() }
    var cNext by remember { mutableStateOf<String?>(null) }
    var cEnd by remember { mutableStateOf(false) }
    var cLoading by remember { mutableStateOf(false) }

    suspend fun loadContent() {
        error = null
        try { html = ZhihuApi.content(item) } catch (e: Exception) { error = e.message ?: "加载失败" }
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

    Column(Modifier.fillMaxSize()) {
        BackRow(item.title)
        Segments(listOf("正文", "评论"), tab, ZhihuBlue) { tab = it; if (it == 1 && comments.isEmpty()) scope.launch { loadComments() } }
        if (tab == 0) {
            val h = html
            when {
                error != null -> ErrorBox(error!!, { scope.launch { loadContent() } })
                h == null -> Loading()
                else -> {
                    val page = """
                        <html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                        <style>
                        body{background:transparent;color:#e4e4e6;font-size:17px;line-height:1.85;padding:4px 16px 48px;margin:0;word-break:break-word;font-family:sans-serif}
                        img{max-width:100%;height:auto;border-radius:6px}
                        figure{margin:12px 0}a{color:#4fc3f7}blockquote{border-left:3px solid #444;margin:8px 0;padding-left:10px;color:#aaa}
                        pre,code{background:#222;white-space:pre-wrap}
                        .author{color:#9e9e9e;font-size:13px;margin:8px 0 12px}
                        </style></head><body>
                        <div class="author">${item.author}${if (item.voteup > 0) " · ${item.voteup} 赞同" else ""}</div>
                        ${h.replace(Regex("src=\"data:[^\"]*\""), "").replace("data-actualsrc=", "src=").replace("data-original=", "data-o=")}
                        </body></html>
                    """.trimIndent()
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
        } else {
            val state = rememberLazyListState()
            LaunchedEffect(state) {
                snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
                    if (last >= comments.size - 3 && comments.isNotEmpty()) loadComments()
                }
            }
            LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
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
}
