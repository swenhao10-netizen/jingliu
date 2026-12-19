package com.novi.cleanfeed.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

/** 知行同款磨砂玻璃：玻璃“透过去”看到的那层背景。 */
val LocalBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/**
 * 真玻璃：模糊 + 透镜折射背后的背景，再叠一层淡淡的底色。
 * Android 12 以下没有模糊，库会自动退回半透明。
 */
@Composable
fun Modifier.glass(shape: Shape = RoundedCornerShape(16.dp), tint: Color? = null, blurDp: Float = 16f, lensDp: Float = 12f): Modifier {
    val backdrop = LocalBackdrop.current
    val fill = tint ?: if (Theme.dark) Color(0x4D1C1C24) else Color(0x80FFFFFF)
    if (backdrop == null) return this.clip(shape).background(Card)
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(blurDp.dp.toPx())
            if (lensDp > 0f) lens(lensDp.dp.toPx(), (lensDp * 2).dp.toPx())
        },
        onDrawSurface = { drawRect(fill) },
    )
}

/** 背景：有自定义图就铺图（压一层暗/亮保证字清楚），没有就画主题色光斑。 */
@Composable
fun GlassBackdrop(modifier: Modifier = Modifier) {
    val path = Theme.bgPath
    val dark = Theme.dark
    val bmp = remember(path) {
        path?.let { runCatching { BitmapFactory.decodeFile(it, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap() }.getOrNull() }
    }
    Box(modifier.fillMaxSize()) {
        if (Theme.immersive) {
            Box(Modifier.fillMaxSize().background(Color.Black))
        } else if (bmp != null) {
            Image(bitmap = bmp, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(if (dark) Color(0x80000000) else Color(0x59FFFFFF)))
        } else {
            if (dark) {
                Box(Modifier.fillMaxSize().background(Color.Black))
            } else {
                val pl = Theme.palette
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(pl.c[0])
                    val w = size.width; val h = size.height
                    listOf(
                        Triple(pl.c[2].copy(alpha = 0.22f), Offset(w * 0.05f, h * 0.06f), w * 0.95f),
                        Triple(pl.c[3].copy(alpha = 0.18f), Offset(w * 1.0f, h * 0.42f), w * 0.85f),
                        Triple(pl.c[4].copy(alpha = 0.16f), Offset(w * 0.25f, h * 0.98f), w * 0.95f),
                    ).forEach { (c, center, r) ->
                        drawCircle(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), center = center, radius = r), radius = r, center = center)
                    }
                }
            }
            }
        }
    }
}
