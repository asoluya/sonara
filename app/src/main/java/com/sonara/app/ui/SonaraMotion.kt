package com.sonara.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * r12: the app's single motion source — Coolapk-style physical springs.
 *
 * Displacement/scale motion is always a spring (under-damped, in three
 * weight classes calibrated on the verified bottom-bar indicator caliber,
 * spring(0.7, 380)): small elements track the finger closely, page-level
 * motion settles heavier. Gesture releases hand their velocity into the
 * spring (the animation APIs do this when the same Animatable/transition
 * continues — never restart a settled spec from zero velocity).
 * Opacity keeps short eased tweens (no steps, no linear curves), and
 * colors always stay on tweens: a spring overshoots a color into a wrong
 * hue. No new linear/匀速 specs may be introduced outside this file.
 *
 * Engine-intrinsic specs are deliberately NOT sourced from here: the
 * DampedDragAnimation internals, the predictive-back momentum spring,
 * the shared-element seamless spring, and the player morph axis (whose
 * value is gesture- and lyric-coupled) keep their own physics — see
 * R12.md for the per-site inventory.
 */
object SonaraMotion {
    /** The small-tier caliber as raw constants, for engines that take
     * damping/stiffness parameters instead of a spec (DampedDragAnimation). */
    const val SMALL_DAMPING: Float = 0.70f
    const val SMALL_STIFFNESS: Float = 380f

    /** Small elements: indicators, chips, toolbar chrome. The bottom-bar caliber. */
    fun <T> smallSpring(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = SMALL_DAMPING, stiffness = SMALL_STIFFNESS, visibilityThreshold = visibilityThreshold)

    /** Menus, cards, medium elements. */
    fun <T> standardSpring(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.78f, stiffness = 300f, visibilityThreshold = visibilityThreshold)

    /** Page-level slides and scales: heavier, settles cleanly. */
    fun <T> pageSpring(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.86f, stiffness = 210f, visibilityThreshold = visibilityThreshold)

    /** List item placement (reorder/insert): critically damped by design —
     * a bouncing placement reads as instability while dragging a list. */
    fun <T> placementSpring(): SpringSpec<T> =
        spring(dampingRatio = 1f, stiffness = 400f)

    /** Opacity-class motion: a short eased tween, never a step. */
    fun <T> fadeTween(durationMillis: Int = 180): TweenSpec<T> =
        tween(durationMillis = durationMillis, easing = FastOutSlowInEasing)

    /** Color-class motion: eased tween (springs would overshoot the hue). */
    fun <T> colorTween(durationMillis: Int = 320): TweenSpec<T> =
        tween(durationMillis = durationMillis, easing = FastOutSlowInEasing)
}
