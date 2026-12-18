package com.novi.cleanfeed.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

/** 知行同款磨砂玻璃：玻璃“透过去”看到的那层背景。 */
val LocalBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/**
 * 真玻璃：模糊 + 透镜折射背后的渐变，再叠一层淡淡的底色。
 * Android 12 以下没有模糊，库会自动退回半透明。
 */
@Composable
fun Modifier.glass(shape: Shape = RoundedCornerShape(16.dp), tint: Color? = null, blurDp: Float = 16f, lensDp: Float = 12f): Modifier {
    val backdrop = LocalBackdrop.current
    val fill = tint ?: Color(0x4D1C1C24)
    if (backdrop == null) return this.clip(shape).background(Card)
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(blurDp.dp.toPx())
            lens(lensDp.dp.toPx(), (lensDp * 2).dp.toPx())
        },
        onDrawSurface = { drawRect(fill) },
    )
}

/** 玻璃背景：深色底 + 三团大色块（青、紫、粉），透过毛玻璃看是柔和的光斑。 */
@Composable
fun GlassBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        drawRect(Color(0xFF0C0D12))
        val w = size.width; val h = size.height
        listOf(
            Triple(Color(0x664FC3F7), Offset(w * 0.05f, h * 0.06f), w * 0.95f),
            Triple(Color(0x667A5CFF), Offset(w * 1.0f, h * 0.42f), w * 0.85f),
            Triple(Color(0x55FB7299), Offset(w * 0.25f, h * 0.98f), w * 0.95f),
        ).forEach { (c, center, r) ->
            drawCircle(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), center = center, radius = r), radius = r, center = center)
        }
    }
}
