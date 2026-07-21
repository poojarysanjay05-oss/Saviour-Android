package com.expensetracker.saviour.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset

/**
 * Saviour motion system — Material 3 Expressive style.
 *
 * Material 3 Expressive (2025) introduces a richer motion vocabulary built
 * around two spring families:
 *
 *  • Spatial springs — used for movement, size, position. These are slightly
 *    bouncy (damping 0.7) to give physical heft.
 *
 *  • Effect springs — used for fades, color shifts, alpha changes. These are
 *    critically damped (damping 1.0) so nothing wobbles back into place.
 *
 * Each family has three speeds (Fast / Default / Slow) covering most cases.
 *
 * Additionally provides Emphasized easing curves and standard durations for
 * tween-based animations where springs aren't appropriate (e.g. crossfades).
 */
object Motion {

    // ---------- Spatial springs (translation, size, scale) ----------

    /** Quick reactive movement — e.g. button press, ripple-driven scale. */
    val springSpatialFast: SpringSpec<Float> = spring(dampingRatio = 0.7f, stiffness = 1400f)

    /** Default content motion — staged entrances, sheet slides. */
    val springSpatialDefault: SpringSpec<Float> = spring(dampingRatio = 0.7f, stiffness = 700f)

    /** Slow, deliberate motion — large hero element transitions. */
    val springSpatialSlow: SpringSpec<Float> = spring(dampingRatio = 0.7f, stiffness = 380f)

    /** IntOffset variants (needed by slideInVertically / slideOutVertically). */
    val springSpatialDefaultIO: SpringSpec<IntOffset> = spring(dampingRatio = 0.7f, stiffness = 700f)
    val springSpatialFastIO: SpringSpec<IntOffset>    = spring(dampingRatio = 0.7f, stiffness = 1400f)

    // ---------- Effects springs (alpha, color) ----------

    /** Quick fade / colour shift. */
    val springEffectsFast: SpringSpec<Float> = spring(dampingRatio = 1f, stiffness = 1600f)

    /** Default effect transition. */
    val springEffectsDefault: SpringSpec<Float> = spring(dampingRatio = 1f, stiffness = 800f)

    /** Slow, considered effect transition — used for important reveals. */
    val springEffectsSlow: SpringSpec<Float> = spring(dampingRatio = 1f, stiffness = 400f)

    // ---------- Chat bubble entrance (iMessage-style) ----------

    /**
     * User's sent bubble — a pronounced, bouncy spring so the bubble visibly
     * pops out of the composer. Mirrors the iOS spring(response 0.42,
     * dampingFraction 0.60): damping 0.6 with a low stiffness for the same
     * slow, springy overshoot.
     */
    val springBubbleUser: SpringSpec<Float> = spring(dampingRatio = 0.6f, stiffness = 220f)

    /**
     * Assistant's reply bubble — a smooth, critically-damped settle with no
     * overshoot, so replies arrive calmly instead of bouncing in. Mirrors the
     * iOS easeOut(0.25) entrance, expressed as Material spring physics.
     */
    val springBubbleAssistant: SpringSpec<Float> = spring(dampingRatio = 1f, stiffness = 700f)

    // ---------- Emphasized easings (for tweens) ----------

    /** Emphasized — for major focal motion (M3 Expressive standard curve). */
    val emphasized: CubicBezierEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Emphasized accelerate — for exits. */
    val emphasizedAccelerate: CubicBezierEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** Emphasized decelerate — for entrances. */
    val emphasizedDecelerate: CubicBezierEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    // ---------- Duration tokens (ms) ----------

    const val durationShort1   = 50
    const val durationShort2   = 100
    const val durationShort3   = 150
    const val durationShort4   = 200
    const val durationMedium1  = 250
    const val durationMedium2  = 300
    const val durationMedium3  = 350
    const val durationMedium4  = 400
    const val durationLong1    = 450
    const val durationLong2    = 500
    const val durationLong3    = 550
    const val durationLong4    = 600
    const val durationExtraLong1 = 700
    const val durationExtraLong2 = 800

    // ---------- Pre-baked common tweens ----------

    val fadeIn200: TweenSpec<Float>  = tween(durationShort4, easing = emphasizedDecelerate)
    val fadeIn300: TweenSpec<Float>  = tween(durationMedium2, easing = emphasizedDecelerate)
    val fadeOut250: TweenSpec<Float> = tween(durationMedium1, easing = emphasizedAccelerate)
    val crossfade400: TweenSpec<Float> = tween(durationMedium4, easing = emphasized)
}
