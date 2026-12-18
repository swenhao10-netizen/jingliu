package com.novi.cleanfeed.bili

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.novi.cleanfeed.Nav
import com.novi.cleanfeed.Screen
import com.novi.cleanfeed.net.Http
import com.novi.cleanfeed.ui.Accent
import com.novi.cleanfeed.ui.ErrorBox
import com.novi.cleanfeed.ui.Loading
import com.novi.cleanfeed.ui.Sub
import com.novi.cleanfeed.ui.fmtCount
import com.novi.cleanfeed.ui.fmtDur
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.graphics.Brush
import com.novi.cleanfeed.ui.BiliPink
import com.novi.cleanfeed.ui.Card
import com.novi.cleanfeed.ui.Card2
import com.novi.cleanfeed.ui.Refreshable
import com.novi.cleanfeed.ui.Segments
import com.novi.cleanfeed.ui.SearchingBar
import com.novi.cleanfeed.ui.SiteHeader
import com.novi.cleanfeed.ui.glass
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 一个可翻页的视频列表的状态，切 Tab 不丢。 */
class BiliFeed(val loader: suspend (page: Int) -> List<BVideo>) {
    val items = mutableStateListOf<BVideo>()
    var page by mutableIntStateOf(0)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    private val seen = HashSet<String>()

    suspend fun more() {
        if (loading) return
        loading = true; error = null
        try {
            var got = 0
            var tries = 0
            // 过滤后可能一页不剩，多拉几页
            while (got < 6 && tries < 4) {
                page++; tries++
                val list = loader(page).filter { seen.add(it.bvid) }
                items.addAll(list); got += list.size
            }
        } catch (e: Exception) {
            error = e.message ?: "加载失败"
        } finally { loading = false }
    }

    suspend fun refresh() { items.clear(); seen.clear(); page = 0; more() }
}

object BiliState {
    val rcmd = BiliFeed { BiliApi.recommend(it) }
    val hot = BiliFeed { BiliApi.popular(it) }
    var search: BiliFeed? by mutableStateOf(null)
    var searchWord by mutableStateOf("")
    var tab by mutableIntStateOf(0)
}

@Composable
fun BiliHome() {
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        SiteHeader("B站", BiliPink, "搜索视频、UP主") { w ->
            BiliState.searchWord = w
            val f = BiliFeed { BiliApi.search(w, it) }
            BiliState.search = f
            scope.launch { f.more() }
        }
        val s = BiliState.search
        if (s != null) {
            BackHandler { BiliState.search = null }
            SearchingBar(BiliState.searchWord, BiliPink) { BiliState.search = null }
            VideoGrid(s)
        } else {
            Segments(listOf("推荐", "热门"), BiliState.tab, BiliPink) { BiliState.tab = it }
            VideoGrid(if (BiliState.tab == 0) BiliState.rcmd else BiliState.hot)
        }
    }
}

@Composable
fun VideoGrid(feed: BiliFeed) {
    val scope = rememberCoroutineScope()
    val state = rememberLazyGridState()
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(feed) { if (feed.items.isEmpty()) feed.more() }
    LaunchedEffect(feed, state) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= feed.items.size - 6 && !feed.loading && feed.error == null && feed.items.isNotEmpty()) feed.more()
        }
    }
    Refreshable(refreshing, { scope.launch { refreshing = true; feed.refresh(); refreshing = false } }) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = state,
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 110.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(feed.items, key = { it.bvid }) { v -> VideoTile(v) }
            item(span = { GridItemSpan(2) }) {
                when {
                    feed.loading && !refreshing -> Loading()
                    feed.error != null -> ErrorBox(feed.error!!, { scope.launch { feed.more() } })
                }
            }
        }
    }
}

@Composable
fun VideoTile(v: BVideo) {
    Column(Modifier.glass(RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)).clickable { Nav.go(Screen.BiliVideo(v)) }) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f).background(Card2)) {
            AsyncImage(model = v.cover + "@400w_250h_1c.webp", contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Row(
                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000))))
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("▶ " + fmtCount(v.view), color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                if (v.duration > 0) Text(fmtDur(v.duration), color = Color.White, fontSize = 11.sp)
            }
        }
        Column(Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
            Text(v.title, fontSize = 13.sp, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp)
            Text("UP · " + v.owner, color = Sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun BiliVideoScreen(v0: BVideo) {
    val ctx = LocalContext.current
    val activity = ctx as Activity
    val scope = rememberCoroutineScope()
    var detail by remember { mutableStateOf<BDetail?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var full by remember { mutableStateOf(false) }
    val replies = remember { mutableStateListOf<BReply>() }
    var rPage by remember { mutableIntStateOf(0) }
    var rLoading by remember { mutableStateOf(false) }

    val player = remember {
        val ds = OkHttpDataSource.Factory(Http.client).setDefaultRequestProperties(BiliApi.playHeaders)
        ExoPlayer.Builder(ctx).setMediaSourceFactory(DefaultMediaSourceFactory(ds)).build()
    }
    DisposableEffect(Unit) {
        onDispose {
            player.release()
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            WindowInsetsControllerCompat(activity.window, activity.window.decorView).show(WindowInsetsCompat.Type.systemBars())
        }
    }
    fun setFull(f: Boolean) {
        full = f
        val c = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        if (f) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            c.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    BackHandler(enabled = full) { setFull(false) }

    suspend fun loadReplies() {
        val d = detail ?: return
        if (rLoading) return
        rLoading = true
        try { rPage++; replies.addAll(BiliApi.replies(d.video.aid, rPage)) } catch (_: Exception) { } finally { rLoading = false }
    }

    LaunchedEffect(v0.bvid) {
        try {
            val d = BiliApi.detail(v0.bvid)
            detail = d
            val url = BiliApi.playUrl(d.video.bvid, d.video.cid)
            player.setMediaItem(MediaItem.fromUri(url))
            player.prepare()
            player.playWhenReady = true
            loadReplies()
        } catch (e: Exception) { error = e.message ?: "加载失败" }
    }

    val playerView: @Composable (Modifier) -> Unit = { m ->
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    this.player = player
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    setFullscreenButtonClickListener { setFull(it) }
                    setBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            modifier = m,
        )
    }

    if (full) {
        playerView(Modifier.fillMaxSize().background(Color.Black))
        return
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
            playerView(Modifier.fillMaxSize())
            Box(
                Modifier.align(Alignment.TopStart).padding(8.dp).size(36.dp).clip(CircleShape).background(Color(0x66000000)).clickable { Nav.back() },
                contentAlignment = Alignment.Center,
            ) { Text("‹", color = Color.White, fontSize = 26.sp) }
        }
        val state = rememberLazyListState()
        LaunchedEffect(state) {
            snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
                if (detail != null && last >= replies.size - 3 && replies.isNotEmpty()) loadReplies()
            }
        }
        LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
            item {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(detail?.video?.title ?: v0.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp)
                    val d = detail
                    if (d != null) {
                        val date = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(d.pubdate * 1000))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(26.dp).clip(CircleShape).background(BiliPink.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                                Text(d.video.owner.take(1), color = BiliPink, fontSize = 12.sp)
                            }
                            Text("  ${d.video.owner}", fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text("▶ ${fmtCount(d.video.view)} · $date", color = Sub, fontSize = 12.sp)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            listOf("👍" to d.like, "🪙" to d.coin, "⭐" to d.fav, "💬" to d.reply).forEach { (ic, n) ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(ic, fontSize = 18.sp)
                                    Text(fmtCount(n), color = Sub, fontSize = 11.sp)
                                }
                            }
                        }
                        if (d.desc.isNotBlank() && d.desc != "-") {
                            var open by remember { mutableStateOf(false) }
                            Text(
                                d.desc, fontSize = 13.sp, color = Color(0xFFBDBDBD), lineHeight = 19.sp,
                                maxLines = if (open) 50 else 3, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.glass(RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)).clickable { open = !open }.padding(10.dp).fillMaxWidth(),
                            )
                        }
                    }
                    error?.let { ErrorBox(it, { scope.launch { error = null; Nav.back(); Nav.go(Screen.BiliVideo(v0)) } }) }
                    Spacer(Modifier.height(6.dp))
                    Text("评论 · 已过滤", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            itemsIndexed(replies) { _, r ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(model = r.avatar, contentDescription = null, modifier = Modifier.size(32.dp).clip(CircleShape).background(Color(0xFF333333)))
                    Column(Modifier.weight(1f)) {
                        Text(r.uname, color = Sub, fontSize = 12.sp)
                        Text(r.message, fontSize = 14.sp, lineHeight = 20.sp)
                        if (r.like > 0) Text("👍 ${r.like}", color = Sub, fontSize = 11.sp)
                    }
                }
            }
            item { if (rLoading) Loading() }
        }
    }
}
