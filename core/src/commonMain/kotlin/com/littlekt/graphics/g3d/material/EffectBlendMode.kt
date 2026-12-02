package com.littlekt.graphics.g3d.material

/**
 * How an [EffectMaterial] is blended with what is behind it.
 *
 * @author Colton Daily
 * @date 12/2/2026
 */
enum class EffectBlendMode {
    /** Adds light, such as for slashes, fire & magic. Draw order doesn't matter. */
    ADDITIVE,

    /** Standard transparency, such as for smoke, dust & dark magic. Drawn back to front. */
    ALPHA,
}
