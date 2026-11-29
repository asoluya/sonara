// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package com.sonara.app.ui.navigation

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.min

private val momentumRecoverSpring = spring<Float>(
    dampingRatio = 0.88f,
    stiffness = 360f,
    visibilityThreshold = 0.0005f,
)

@Stable
internal class MomentumBackState {
    private val animProgress = Animatable(0f, visibilityThreshold = 0.0005f)

    val progress: Float
        get() = animProgress.value
    var gestureProgress by mutableFloatStateOf(0f)
        private set
    var isSwiping by mutableStateOf(false)
        private set

    internal suspend fun reset() {
        animProgress.snapTo(0f)
        gestureProgress = 0f
        isSwiping = false
    }

    internal fun begin() {
        isSwiping = true
    }

    internal suspend fun update(event: BackEventCompat, maxProgress: Float) {
        val p = min(event.progress, maxProgress).coerceIn(0f, 1f)
        animProgress.snapTo(p)
        gestureProgress = p
    }

    internal fun commit() {
        // Nothing animates here: the gesture progress stays frozen at the
        // release value, and the page's own fade-out (AuraShell) multiplies
        // on top of the gesture alpha (see momentumBackFade), so the fade
        // continues from exactly where the finger left it. reset() runs
        // once the page has been removed from the stack.
    }

    internal suspend fun recoverAfterCancel() {
        try {
            animProgress.animateTo(0f, momentumRecoverSpring)
        } finally {
            gestureProgress = 0f
            isSwiping = false
        }
    }
}

@Composable
internal fun rememberMomentumPredictiveBack(
    enabled: Boolean,
    onBack: () -> Unit,
    maxProgress: Float = 0.9f,
    resetDelayMillis: Long = 280L
): MomentumBackState {
    val state = remember { MomentumBackState() }
    val latestOnBack by rememberUpdatedState(onBack)

    PredictiveBackHandler(enabled = enabled) { events ->
        state.begin()
        var committed = false
        try {
            events.collect { event -> state.update(event, maxProgress.coerceIn(0.1f, 1f)) }
            committed = true
            state.commit()
            latestOnBack()
        } catch (_: CancellationException) {
            withContext(NonCancellable) {
                if (!committed) state.recoverAfterCancel()
            }
        } finally {
            if (!committed && !state.isSwiping) {
                withContext(NonCancellable) { state.reset() }
            }
        }
    }
    LaunchedEffect(enabled) {
        if (!enabled) {
            delay(resetDelayMillis)
            state.reset()
        }
    }
    return state
}

internal fun Modifier.momentumBackFade(state: MomentumBackState): Modifier {
    // Gesture state is read in the draw phase: per-frame swipe updates
    // invalidate only this layer, not the page composition (which would
    // re-record the page backdrop that feeds the glass chrome on every
    // gesture frame). r15: the gesture drives alpha only — drag further,
    // fade further; no displacement, scale, rotation or corner growth
    // follows the finger any more.
    return graphicsLayer {
        alpha = if (state.isSwiping) 1f - state.progress.coerceIn(0f, 1f) else 1f
    }
}
