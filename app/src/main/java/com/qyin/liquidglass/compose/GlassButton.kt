/* Copyright (c) 2026 Qyin24 | SPDX-License-Identifier: MIT */
package com.qyin.liquidglass.compose

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.qyin.liquidglass.*

/** Use a content description on the icon or a visible text label. Host retains the real action. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: GlassStyle = remember { GlassStyle() },
    backdrop: GlassLens.Backdrop? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val state = rememberGlass(GlassMotion.BUTTON, style)
    val motion = state.motion
    val source = remember { MutableInteractionSource() }
    Box(modifier.defaultMinSize(48.dp, 48.dp)
        .drawWithContent {
            state.frame
            val x = size.width * motion.dx
            val y = size.width * motion.dy
            state.lens.draw(drawContext.canvas.nativeCanvas, center.x+x, center.y+y,
                size.width, size.height, motion.sx, motion.sy, motion.pressure, motion.dx*4,
                motion.dy*4, motion.pulse, GlassLens.BUTTON, style, density, backdrop)
            withTransform({ translate(x,y); scale(motion.glyph, motion.glyph, center) }) {
                this@drawWithContent.drawContent()
            }
        }
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            try {
                awaitEachGesture {
                    val down = awaitFirstDown(false, PointerEventPass.Initial)
                    motion.begin(state.style.reduced()); state.wake()
                    var moved = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val c = event.changes.firstOrNull { it.id == down.id }
                        if (c == null || event.changes.size > 1 || c.isConsumed) {
                            c?.consume(); state.cancel(); break
                        }
                        val delta = c.position-down.position
                        val inside = c.position.x >= 0 && c.position.x < size.width &&
                            c.position.y >= 0 && c.position.y < size.height
                        moved = moved || delta.getDistance() > viewConfiguration.touchSlop
                        if (!c.pressed) {
                            if (moved || !inside) c.consume()
                            motion.end(!moved && inside, moved || !inside, state.style)
                            state.wake(); break
                        }
                        val w = size.width.coerceAtLeast(1).toDouble()
                        motion.drag(delta.x/w, delta.y/w, state.style); state.wake()
                        if (moved && kotlin.math.abs(delta.x) > kotlin.math.abs(delta.y)) c.consume()
                        val last = awaitPointerEvent(PointerEventPass.Final)
                        if (last.changes.any { it.isConsumed } && moved &&
                            kotlin.math.abs(delta.y) >= kotlin.math.abs(delta.x)) { state.cancel(); break }
                    }
                }
            } finally { state.cancel() }
        }
        .glassFocus(style,enabled,false)
        .combinedClickable(interactionSource=source, indication=null, enabled=enabled,
            role=Role.Button, onLongClick=onLongClick, onClick={
                if (!motion.held() && motion.press.t == 0.0) {
                    motion.begin(style.reduced()); motion.end(true,false,style); state.wake()
                }
                onClick()
            }), contentAlignment=Alignment.Center) { content() }
}
