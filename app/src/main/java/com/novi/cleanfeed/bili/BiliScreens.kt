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
import com.novi.cleanfeed.ui.Body
import com.novi.cleanfeed.ui.Collapsible
import com.novi.cleanfeed.ui.HeaderOverlay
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
                tries++
                val list = loader(page + 1).filter { seen.add(it.bvid) }
                page++
                items.addAll(list); got += list.size
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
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
    val s = BiliState.search
    if (s != null) BackHandler { BiliState.search = null }
    HeaderOverlay(header = {
        SiteHeader("B站", BiliPink, "搜索视频、UP主") { w ->
            BiliState.searchWord = w
            val f = BiliFeed { BiliApi.search(w, it) }
            BiliState.search = f
            scope.launch { f.more() }
        }
        if (s != null) SearchingBar(BiliState.searchWord, BiliPink) { BiliState.search = null }
        else Segments(listOf("推荐", "热门"), BiliState.tab, BiliPink) { BiliState.tab = it }
    }) { top ->
        VideoGrid(s ?: if (BiliState.tab == 0) BiliState.rcmd else BiliState.hot, top)
    }
}

@Composable
fun VideoGrid(feed: BiliFeed, top: androidx.compose.ui.unit.Dp = 0.dp) {
    val scope = rememberCoroutineScope()
    val state = remember(feed) { androidx.compose.foundation.lazy.grid.LazyGridState() }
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
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = top + 8.dp, bottom = 110.dp),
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

