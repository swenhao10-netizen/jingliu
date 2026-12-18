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
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
import com.novi.cleanfeed.ui.SearchBar
import com.novi.cleanfeed.ui.Sub
import com.novi.cleanfeed.ui.TabRowSimple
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
        SearchBar("搜索知乎", onSearch = { w ->
            ZhihuState.word = w
            val f = ZFeed { ZhihuApi.search(w, it) }
            ZhihuState.search = f
            scope.launch { f.more() }
        })
        val s = ZhihuState.search
        if (s != null) {
            BackHandler { ZhihuState.search = null }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("「${ZhihuState.word}」的结果", color = Sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("✕ 关闭", color = Accent, fontSize = 13.sp, modifier = Modifier.clickable { ZhihuState.search = null })
            }
            ZList(s)
        } else {
            TabRowSimple(listOf("推荐", "热榜"), ZhihuState.tab) { ZhihuState.tab = it }
            ZList(if (ZhihuState.tab == 0) ZhihuState.rcmd else ZhihuState.hot)
        }
    }
}

@Composable
fun ZList(feed: ZFeed, header: (@Composable () -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    val state = rememberLazyListState()
    LaunchedEffect(feed) { if (feed.items.isEmpty()) feed.more() }
    LaunchedEffect(feed, state) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= feed.items.size - 3 && !feed.loading && feed.error == null && feed.items.isNotEmpty()) feed.more()
        }
    }
    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
        header?.let { h -> item { h() } }
        item {
            Text("↻ 刷新", color = Accent, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().clickable { scope.launch { feed.refresh() } }.padding(horizontal = 14.dp, vertical = 6.dp))
        }
        itemsIndexed(feed.items, key = { _, it -> it.type + it.id }) { _, it -> ZCard(it) }
        item {
            when {
                feed.loading -> Loading()
                feed.error != null -> ErrorBox(feed.error!!, { scope.launch { feed.more() } }) {
                    if (!ZhihuApi.loggedIn()) Button(onClick = { Nav.go(Screen.Login(0)) }) { Text("登录知乎") }
                }
                feed.end && feed.items.isNotEmpty() -> Text("没有更多了", color = Sub, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(16.dp))
            }
        }
    }
}

@Composable
fun ZCard(it: ZItem) {
    Column(
        Modifier.fillMaxWidth().clickable {
            if (it.type == "question") Nav.go(Screen.ZQuestion(it)) else Nav.go(Screen.ZAnswer(it))
        }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(it.title, fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
        if (it.excerpt.isNotBlank()) Text(
            (if (it.author.isNotBlank()) it.author + "：" else "") + it.excerpt,
            fontSize = 14.sp, color = Color(0xFFBDBDBD), maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp,
        )
        val meta = buildList {
            if (it.voteup > 0) add("${it.voteup} 赞同")
            if (it.comments > 0) add("${it.comments} 评论")
            if (it.type == "article") add("文章")
        }.joinToString(" · ")
        if (meta.isNotEmpty()) Text(meta, color = Sub, fontSize = 12.sp)
    }
    HorizontalDivider(color = Color(0xFF2A2A2A))
}

@Composable
fun BackRow(title: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("‹", fontSize = 28.sp, modifier = Modifier.clickable { Nav.back() }.padding(horizontal = 10.dp))
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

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
        TabRowSimple(listOf("正文", "评论"), tab) { tab = it; if (it == 1 && comments.isEmpty()) scope.launch { loadComments() } }
        if (tab == 0) {
            val h = html
            when {
                error != null -> ErrorBox(error!!, { scope.launch { loadContent() } })
                h == null -> Loading()
                else -> {
                    val page = """
                        <html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                        <style>
                        body{background:#141414;color:#ddd;font-size:17px;line-height:1.8;padding:4px 14px 40px;margin:0;word-break:break-word;font-family:sans-serif}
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
                                setBackgroundColor(android.graphics.Color.parseColor("#141414"))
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
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(c.author, color = Sub, fontSize = 12.sp)
                        Text(c.content, fontSize = 14.sp, lineHeight = 20.sp)
                        if (c.like > 0) Text("👍 ${c.like}", color = Sub, fontSize = 11.sp)
                    }
                }
                item {
                    when {
                        cLoading -> Loading()
                        comments.isEmpty() && cEnd -> Text("没有评论，或都被过滤了", color = Sub, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
                    }
                }
            }
        }
    }
}
