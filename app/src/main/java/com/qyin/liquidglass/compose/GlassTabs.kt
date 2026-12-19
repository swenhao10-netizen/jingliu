/* Copyright (c) 2026 Qyin24 | SPDX-License-Identifier: MIT */
package com.qyin.liquidglass.compose

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.*
import com.qyin.liquidglass.*

private class Slots(n: Int) {
    val left=FloatArray(n)
    val width=FloatArray(n)
}

/** The host supplies label content and independent actions. Slot numbers include actions. */
@Composable
fun GlassTabs(
    count: Int, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier,
    actions: Set<Int> = emptySet(), enabled: (Int) -> Boolean = { true },
    width: (Int) -> Dp = { Dp.Unspecified }, style: GlassStyle = remember { GlassStyle() },
    backdrop: GlassLens.Backdrop? = null, content: @Composable (Int) -> Unit
) {
    require(count>0 && selected in 0 until count && selected !in actions)
    val state=rememberGlass(GlassMotion.TABS,style)
    val strip=remember(state){ GlassStrip(state.motion,state.lens) }
    val slots=remember(count){ Slots(count) }
    DisposableEffect(strip){ onDispose { strip.release() } }
    fun sync() {
        strip.resize(count)
        for (i in 0 until count) strip.slot(i,slots.left[i],slots.width[i],enabled(i),i in actions)
        strip.sync(selected)
    }
    SideEffect { sync(); state.wake() }
    Row(modifier.defaultMinSize(minHeight=56.dp).height(IntrinsicSize.Min)
        .selectableGroup()
        .drawWithContent {
            state.frame
            val canvas=drawContext.canvas.nativeCanvas
            sync()
            strip.draw(canvas,size.width,size.height,density,style,backdrop)
            drawContent()
            strip.highlight(canvas,style) { this@drawWithContent.drawContent() }
        }
        .glassDrag(state,true,count,begin={ x,_,_,_ ->
            sync()
            strip.begin(x,selected,style)
        },move={ x,dx -> strip.move(x,dx) },finish={ x,_,_,valid ->
            sync()
            val pick=strip.finish(x,valid,selected,style)
            if (pick>=0 && pick!=selected && pick !in actions && enabled(pick)) onSelect(pick)
            strip.sync(selected)
        }),
        verticalAlignment=Alignment.CenterVertically
    ) {
        repeat(count) { i ->
            val fixed=width(i)
            val space=if (fixed.isSpecified) Modifier.width(fixed) else Modifier.weight(1f)
            val interactive=if (i in actions) Modifier else Modifier
                .glassFocus(style,enabled(i),false)
                .selectable(selected==i,interactionSource=remember { MutableInteractionSource() },
                    indication=null,enabled=enabled(i),role=Role.Tab) {
                    if (i!=selected) onSelect(i)
                }
            Box(space.fillMaxHeight().onPlaced {
                val x=it.positionInParent().x
                val w=it.size.width.toFloat()
                if (slots.left[i]!=x || slots.width[i]!=w) {
                    slots.left[i]=x; slots.width[i]=w
                    sync(); state.wake()
                }
            }.then(interactive),contentAlignment=Alignment.Center) { content(i) }
        }
    }
}
