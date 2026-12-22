package com.minispro.core.runtime

/**
 * Process-wide compile-time feature gates for MinisPro experimental subsystems.
 *
 * Flipping a flag to `true` re-enables the preserved implementation without
 * losing any architecture, core state machine, or UI code.
 */
object FeatureFlags {
    /**
     * Temporarily disabled on 2026-12-23 pending a full visual-action loop and
     * headless virtual display (SurfaceFlinger ID / non-mirror overlay) redesign.
     * Implementation stays preserved in `:minispro-core/skydive` and `app/.../skydive`.
     */
    const val SKYDIVE_ENABLED: Boolean = false
}
