package com.littlekt.graphics.g3d

import com.littlekt.math.MutableVec3f

/**
 * A dithered hole cut through whatever stands between the camera and [target], such as the walls in
 * front of a hero, set on [PBREnvironment.occlusionCutout]. Only materials made with
 * `occlusionCutout` set are cut, only where they are nearer the camera than [target], and their
 * shadows stay. Ease [strength] in and out instead of toggling it so the hole opens and closes
 * smoothly.
 *
 * ```
 * val wall = LayeredMaterial(device, layers, occlusionCutout = true)
 * environment.occlusionCutout.apply {
 *     target.set(hero.x, hero.y + 1.2f, hero.z)
 *     strength = if (hidden) 1f else 0f
 * }
 * ```
 *
 * @author Colton Daily
 * @date 12/3/2026
 */
class OcclusionCutout {
    /** The world position the hole is cut around. */
    val target: MutableVec3f = MutableVec3f()

    /** The radius of the hole, as a fraction of the view's height. */
    var radius: Float = 0.14f

    /** How much of [radius] fades from open to solid, from `0` for a hard edge to `1`. */
    var softness: Float = 0.6f

    /** How far in front of [target], in world units, surfaces start being cut. */
    var margin: Float = 0.6f

    /** How far past [margin], in world units, the cut takes to open fully. */
    var depthFade: Float = 1f

    /** How open the hole is, from `0` for closed to `1` for fully open. */
    var strength: Float = 0f
}
