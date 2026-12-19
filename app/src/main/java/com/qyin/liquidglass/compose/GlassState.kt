/* Copyright (c) 2026 Qyin24 | SPDX-License-Identifier: MIT */
package com.qyin.liquidglass.compose

import androidx.compose.runtime.*
import com.qyin.liquidglass.*
import kotlinx.coroutines.channels.Channel

/** Only the draw pass observes frames. Recomposition keeps velocity and active pointer state. */
internal class GlassState(kind: Int, val current: State<GlassStyle>) {
    val motion = GlassMotion(kind)
    val lens = GlassLens()
    val requests = Channel<Unit>(Channel.CONFLATED)
    var frame by mutableIntStateOf(0)
    val style get() = current.value
    fun wake() { requests.trySend(Unit) }
    fun cancel() {
        if (motion.held()) {
            motion.end(false, true, style)
            wake()
        }
    }
    suspend fun run() {
        for (ignored in requests) {
            do {
                val more = withFrameNanos { motion.frame(it, style) }
                frame++
            } while (more)
        }
    }
}
@Composable
internal fun rememberGlass(kind: Int, style: GlassStyle): GlassState {
    val current = rememberUpdatedState(style)
    val state = remember(kind) { GlassState(kind, current) }
    LaunchedEffect(state) { state.run() }
    DisposableEffect(state) {
        onDispose { state.lens.release(); state.requests.close() }
    }
    return state
}
