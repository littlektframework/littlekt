package com.littlekt.graphics.g3d.material

/**
 * How an [EffectMaterial] fades by the angle between the surface and the view, raised to
 * [EffectMaterial.fresnelPower].
 *
 * @author Colton Daily
 * @date 12/2/2026
 */
enum class EffectFresnelMode {
    /** No fading by view angle. */
    NONE,

    /** Fades out toward the silhouette, such as for soft shells & glows without hard edges. */
    FADE_EDGES,

    /** Fades out toward the center, leaving a bright rim, such as for auras & magic shields. */
    BRIGHTEN_EDGES,
}
