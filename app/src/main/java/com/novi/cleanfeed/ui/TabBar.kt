package com.novi.cleanfeed.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 底栏占的高度（抖音页给视频让位用） */
val TAB_BAR_SPACE = 74.dp

private val BarFill = Color(0xB3121216)
private val BarLine = Color(0x1FFFFFFF)
private val IconDim = Color(0xA6FFFFFF)

/**
 * 深色悬浮 TabBar：深色磨砂填充、浅色线性图标、低对比细描边；
 * 选中项变成带文字的浅色小胶囊。
 */
@Composable
fun FloatingTabBar(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 22.dp, end = 22.dp, bottom = 10.dp)) {
        Row(
            Modifier.fillMaxWidth().height(58.dp)
                .glass(shape, BarFill)
                .border(1.dp, BarLine, shape)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            tabs.forEachIndexed { i, name ->
                val on = i == selected
                val w by animateFloatAsState(if (on) 1.9f else 1f, spring(dampingRatio = 0.8f, stiffness = 500f), label = "tabw")
                Row(
                    Modifier.weight(w).fillMaxHeight().clip(RoundedCornerShape(24.dp))
                        .background(if (on) Color(0x2EFFFFFF) else Color.Transparent)
                        .then(if (on) Modifier.border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(24.dp)) else Modifier)
                        .clickable(remember { MutableInteractionSource() }, null) { onSelect(i) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TabIcon(i, if (on) Color.White else IconDim)
                    AnimatedVisibility(on, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                        Text(name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(start = 7.dp))
                    }
                }
            }
        }
    }
}

/** 线性图标：0 知乎（文章）1 B站（电视）2 抖音（音符）3 设置（齿轮） */
@Composable
private fun TabIcon(kind: Int, c: Color) {
    Canvas(Modifier.size(22.dp)) {
        val s = size.width
        val st = Stroke(width = s * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (kind) {
            0 -> article(s, c, st)
            1 -> tv(s, c, st)
            2 -> note(s, c, st)
            else -> gear(s, c, st)
        }
    }
}

private fun DrawScope.article(s: Float, c: Color, st: Stroke) {
    drawRoundRect(c, Offset(s * .16f, s * .1f), Size(s * .68f, s * .8f), CornerRadius(s * .14f), style = st)
    listOf(.34f, .5f, .66f).forEachIndexed { i, y ->
        drawLine(c, Offset(s * .32f, s * y), Offset(s * (if (i == 2) .54f else .68f), s * y), st.width, StrokeCap.Round)
    }
}

private fun DrawScope.tv(s: Float, c: Color, st: Stroke) {
    drawRoundRect(c, Offset(s * .08f, s * .26f), Size(s * .84f, s * .62f), CornerRadius(s * .14f), style = st)
    drawLine(c, Offset(s * .32f, s * .08f), Offset(s * .44f, s * .24f), st.width, StrokeCap.Round)
    drawLine(c, Offset(s * .68f, s * .08f), Offset(s * .56f, s * .24f), st.width, StrokeCap.Round)
    drawLine(c, Offset(s * .36f, s * .5f), Offset(s * .36f, s * .6f), st.width, StrokeCap.Round)
    drawLine(c, Offset(s * .64f, s * .5f), Offset(s * .64f, s * .6f), st.width, StrokeCap.Round)
}

private fun DrawScope.note(s: Float, c: Color, st: Stroke) {
    drawCircle(c, s * .15f, Offset(s * .34f, s * .74f), style = st)
    val p = Path().apply {
        moveTo(s * .49f, s * .74f); lineTo(s * .49f, s * .1f)
        cubicTo(s * .55f, s * .26f, s * .7f, s * .3f, s * .82f, s * .32f)
    }
    drawPath(p, c, style = st)
}

private fun DrawScope.gear(s: Float, c: Color, st: Stroke) {
    val cx = s / 2; val cy = s / 2
    val p = Path()
    val n = 8
    for (k in 0 until n * 2) {
        val a = Math.PI * k / n
        val r = if (k % 2 == 0) s * .42f else s * .33f
        val a1 = a - Math.PI / (n * 2) * 0.55; val a2 = a + Math.PI / (n * 2) * 0.55
        val x1 = cx + r * Math.cos(a1).toFloat(); val y1 = cy + r * Math.sin(a1).toFloat()
        val x2 = cx + r * Math.cos(a2).toFloat(); val y2 = cy + r * Math.sin(a2).toFloat()
        if (k == 0) p.moveTo(x1, y1) else p.lineTo(x1, y1)
        p.lineTo(x2, y2)
    }
    p.close()
    drawPath(p, c, style = st)
    drawCircle(c, s * .12f, Offset(cx, cy), style = st)
}
