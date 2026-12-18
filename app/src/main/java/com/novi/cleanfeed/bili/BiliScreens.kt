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
import com.novi.cleanfeed.ui.SearchBar
import com.novi.cleanfeed.ui.Sub
import com.novi.cleanfeed.ui.TabRowSimple
import com.novi.cleanfeed.ui.fmtCount
import com.novi.cleanfeed.ui.fmtDur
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
        SearchBar("搜索B站视频", onSearch = { w ->
            BiliState.searchWord = w
            val f = BiliFeed { BiliApi.search(w, it) }
            BiliState.search = f
            scope.launch { f.more() }
        })
        val s = BiliState.search
        if (s != null) {
            BackHandler { BiliState.search = null }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("「${BiliState.searchWord}」的结果", color = Sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("✕ 关闭", color = Accent, fontSize = 13.sp, modifier = Modifier.clickable { BiliState.search = null })
            }
            VideoList(s)
        } else {
            TabRowSimple(listOf("推荐", "热门"), BiliState.tab) { BiliState.tab = it }
            VideoList(if (BiliState.tab == 0) BiliState.rcmd else BiliState.hot)
        }
    }
}

@Composable
fun VideoList(feed: BiliFeed) {
    val scope = rememberCoroutineScope()
    val state = rememberLazyListState()
    LaunchedEffect(feed) { if (feed.items.isEmpty()) feed.more() }
    LaunchedEffect(feed, state) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= feed.items.size - 4 && !feed.loading && feed.error == null && feed.items.isNotEmpty()) feed.more()
        }
    }
    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
        item {
            Text("↻ 换一批", color = Accent, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().clickable { scope.launch { feed.refresh() } }.padding(horizontal = 14.dp, vertical = 6.dp))
        }
        itemsIndexed(feed.items, key = { _, v -> v.bvid }) { _, v -> VideoCard(v) }
        item {
            when {
                feed.loading -> Loading()
                feed.error != null -> ErrorBox(feed.error!!, { scope.launch { feed.more() } })
            }
        }
    }
}

@Composable
fun VideoCard(v: BVideo) {
    Row(
        Modifier.fillMaxWidth().clickable { Nav.go(Screen.BiliVideo(v)) }.padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.width(150.dp).aspectRatio(16f / 10f).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2A2A))) {
            AsyncImage(model = v.cover + "@320w_200h_1c.webp", contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (v.duration > 0) Text(
                fmtDur(v.duration), color = Color.White, fontSize = 11.sp,
                modifier = Modifier.align(Alignment.BottomEnd).background(Color(0x99000000), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
        Column(Modifier.weight(1f).height(94.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(v.title, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
            Column {
                Text(v.owner, color = Sub, fontSize = 12.sp, maxLines = 1)
                Text("▶ " + fmtCount(v.view), color = Sub, fontSize = 12.sp)
            }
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
            Text("‹", color = Color.White, fontSize = 30.sp, modifier = Modifier.align(Alignment.TopStart).clickable { Nav.back() }.padding(horizontal = 12.dp))
        }
        val state = rememberLazyListState()
        LaunchedEffect(state) {
            snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
                if (detail != null && last >= replies.size - 3 && replies.isNotEmpty()) loadReplies()
            }
        }
        LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
            item {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(detail?.video?.title ?: v0.title, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                    val d = detail
                    if (d != null) {
                        val date = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(d.pubdate * 1000))
                        Text("${d.video.owner} · ▶ ${fmtCount(d.video.view)} · $date", color = Sub, fontSize = 12.sp)
                        Text("👍 ${fmtCount(d.like)}   🪙 ${fmtCount(d.coin)}   ⭐ ${fmtCount(d.fav)}   💬 ${fmtCount(d.reply)}", color = Sub, fontSize = 12.sp)
                        if (d.desc.isNotBlank() && d.desc != "-") Text(d.desc, fontSize = 13.sp, color = Color(0xFFBDBDBD), maxLines = 6, overflow = TextOverflow.Ellipsis)
                    }
                    error?.let { ErrorBox(it, { scope.launch { error = null; Nav.back(); Nav.go(Screen.BiliVideo(v0)) } }) }
                    Spacer(Modifier.height(6.dp))
                    Text("评论（已过滤）", color = Accent, fontSize = 14.sp)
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
