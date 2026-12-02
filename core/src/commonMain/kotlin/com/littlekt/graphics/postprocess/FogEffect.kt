package com.littlekt.graphics.postprocess

import com.littlekt.graphics.Color
import com.littlekt.graphics.MutableColor
import com.littlekt.graphics.webgpu.Device

/**
 * Fades the scene into a fog [color] by its distance from the camera, thickest near the ground
 * with height fog that thins out above [baseHeight]. It reads the scene depth, so set it with
 * [setDepthTexture] and the camera with [setCamera] each frame. Run it on the HDR image, before a
 * [com.littlekt.graphics.Tonemapper]. Works with perspective & orthographic cameras.
 *
 * ```
 * val fog = FogEffect(device)
 * postProcessor.effects += listOf(fog, tonemapper)
 *
 * // each frame, after the scene pass
 * fog.setDepthTexture(0, depthTarget.depthView)
 * fog.setCamera(camera)
 * postProcessor.process(commandEncoder, hdrTarget.view, width, height)
 * ```
 *
 * @param depthSampleCount the sample count of the scene depth texture
 * @author Colton Daily
 * @date 12/2/2026
 */
class FogEffect(device: Device, depthSampleCount: Int = 1) :
    ShaderPostEffect(
        device,
        """
        fn fog_height(y: f32, falloff: f32) -> f32 {
            return exp(clamp(-falloff * (y - post.params[1].w), -80.0, 30.0));
        }

        fn effect(uv: vec2f) -> vec4f {
            let color = textureSampleLevel(source, source_sampler, uv, 0.0);
            let depth = min(post_load_depth_0(uv), 1.0);
            let world = post_world_position(uv, depth);
            let is_perspective = post.camera.projection[3].w < 0.5;
            let origin = select(post_world_position(uv, 0.0), post.camera.position.xyz, is_perspective);
            let to_point = world - origin;
            let distance = length(to_point);
            let dir = to_point / max(distance, 0.00001);
            let start = min(max(post.params[1].x, 0.0), distance);
            let start_y = origin.y + dir.y * start;
            let t = distance - start;
            let falloff = max(post.params[1].z, 0.0001);
            let k = falloff * dir.y;
            let start_height = fog_height(start_y, falloff);
            var height = start_height * t;
            if (abs(k * t) > 0.0001) {
                height = (start_height - fog_height(start_y + dir.y * t, falloff)) / k;
            }
            let amount = post.params[0].w * t + post.params[1].y * height;
            let sky = select(1.0, post.params[2].y, depth >= 1.0);
            let fog = min(1.0 - exp(-max(amount, 0.0)), post.params[2].x) * sky;
            return vec4f(mix(color.rgb, post.params[0].xyz, fog), color.a);
        }
        """,
        paramCount = 10,
        label = "fog effect",
        depthTextureCount = 1,
        depthSampleCount = depthSampleCount,
    ) {
    private val colorValue = MutableColor()

    /** The color the scene fades into, in linear HDR color. */
    var color: Color
        get() = colorValue
        set(value) {
            colorValue.r = value.r
            colorValue.g = value.g
            colorValue.b = value.b
            setParam(0, value.r)
            setParam(1, value.g)
            setParam(2, value.b)
        }

    /** How quickly the fog thickens with distance past [startDistance], at any height. */
    var density: Float
        get() = getParam(3)
        set(value) = setParam(3, value)

    /** The distance from the camera, in world units, that the fog starts at. */
    var startDistance: Float
        get() = getParam(4)
        set(value) = setParam(4, value)

    /** How thick the height fog is at [baseHeight]. `0` turns the height fog off. */
    var heightDensity: Float
        get() = getParam(5)
        set(value) = setParam(5, value)

    /** How quickly the height fog thins out going up from [baseHeight]. */
    var heightFalloff: Float
        get() = getParam(6)
        set(value) = setParam(6, value)

    /** The world height the height fog has [heightDensity] at, thicker below & thinner above. */
    var baseHeight: Float
        get() = getParam(7)
        set(value) = setParam(7, value)

    /** The most the fog covers the scene, from `0` to `1`. Below `1` keeps far shapes visible. */
    var maxOpacity: Float
        get() = getParam(8)
        set(value) = setParam(8, value)

    /**
     * How much fog covers pixels with nothing drawn, such as the sky, from `0` to `1`. They are
     * fogged as if at the far plane.
     */
    var skyAmount: Float
        get() = getParam(9)
        set(value) = setParam(9, value)

    init {
        color = Color(0.03f, 0.035f, 0.045f)
        density = 0.025f
        startDistance = 4f
        heightDensity = 0.08f
        heightFalloff = 0.6f
        baseHeight = 0f
        maxOpacity = 0.95f
        skyAmount = 1f
    }
}
