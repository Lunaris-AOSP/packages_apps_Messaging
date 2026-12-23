/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.messaging.ui.common

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class SwipeState(private val scope: CoroutineScope) {
    var offset by mutableFloatStateOf(0f)
        private set

    var dragging by mutableStateOf(false)
        private set

    private var origin = 0f
    private var distance = 0f
    private var animation: Job? = null

    fun direction(threshold: Float): Int =
        when {
            threshold <= 0f -> 0
            offset >= threshold -> 1
            offset <= -threshold -> -1
            else -> 0
        }

    fun start() {
        animation?.cancel()
        origin = offset
        distance = 0f
        dragging = true
    }

    fun drag(delta: Float, limit: Float) {
        distance += delta
        val raw = origin + distance
        val magnitude =
            abs(raw).coerceAtMost(limit) + (abs(raw) - limit).coerceAtLeast(0f) * 0.18f
        offset = if (raw < 0) -magnitude else magnitude
    }

    fun settle(target: Float = 0f, velocity: Float = 0f, onSettled: () -> Unit = {}) {
        animation?.cancel()
        dragging = false
        animation =
            scope.launch {
                animate(
                    offset,
                    target,
                    initialVelocity = velocity,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                ) { value, _ ->
                    offset = value
                }
                onSettled()
            }
    }
}

@Composable
fun rememberSwipeState(): SwipeState {
    val scope = rememberCoroutineScope()
    return remember(scope) { SwipeState(scope) }
}

fun Modifier.swipeable(
    state: SwipeState,
    threshold: () -> Float,
    enabled: Boolean,
    onRelease: (direction: Int, velocity: Float) -> Unit,
): Modifier =
    if (!enabled) this
    else
        pointerInput(state) {
            val tracker = VelocityTracker()
            detectHorizontalDragGestures(
                onDragStart = {
                    state.start()
                    tracker.resetTracking()
                },
                onDragEnd = {
                    onRelease(state.direction(threshold()), tracker.calculateVelocity().x)
                },
                onDragCancel = { state.settle() },
                onHorizontalDrag = { change, delta ->
                    change.consume()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    state.drag(delta, threshold() * 1.25f)
                },
            )
        }
