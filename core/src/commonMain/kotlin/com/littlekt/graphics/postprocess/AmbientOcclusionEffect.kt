package com.littlekt.graphics.postprocess

import com.littlekt.graphics.Camera
import com.littlekt.graphics.Color
import com.littlekt.graphics.EmptyTexture
import com.littlekt.graphics.webgpu.*

/**
 * Darkens creases, corners & contact points with screen space ambient occlusion read from the
 * scene depth alone. Each frame, [renderOcclusion] gathers the occlusion of every pixel from a
 * hemisphere of [sampleCount] samples around its normal, rebuilt from the depth, into [target].
 * Then the [PostProcessor] runs this effect, which blurs [target] with a 4x4 blur that keeps depth
 * edges sharp and darkens the image with it. Run it on the HDR image, before a [FogEffect] & the
 * [com.littlekt.graphics.Tonemapper]. Works with perspective & orthographic cameras.
 *
 * It darkens all light in the image, not only ambient light, so keep [intensity] subtle in bright
 * scenes.
 *
 * ```
 * val ao = AmbientOcclusionEffect(device)
 * postProcessor.effects += listOf(ao, tonemapper)
 *
 * // each frame, after the scene pass
 * ao.renderOcclusion(commandEncoder, depthTarget.depthView, camera, width, height)
 * postProcessor.process(commandEncoder, hdrTarget.view, width, height)
 * ```
 *
 * @param depthSampleCount the sample count of the scene depth texture
 * @author Colton Daily
 * @date 12/2/2026
 */
class AmbientOcclusionEffect(device: Device, depthSampleCount: Int = 1) :
    ShaderPostEffect(
        device,
        """
        fn effect(uv: vec2f) -> vec4f {
            let color = textureSampleLevel(source, source_sampler, uv, 0.0);
            let size = vec2i(textureDimensions(post_texture_0));
            let center = clamp(vec2i(uv * vec2f(size)), vec2i(0), size - vec2i(1));
            let center_depth = textureLoad(post_texture_0, center, 0).g;
            let tolerance = post.params[0].x * center_depth;
            var total = 0.0;
            var weight = 0.0;
            for (var y = -2; y < 2; y++) {
                for (var x = -2; x < 2; x++) {
                    let coord = clamp(center + vec2i(x, y), vec2i(0), size - vec2i(1));
                    let value = textureLoad(post_texture_0, coord, 0);
                    let w = select(0.0, 1.0, abs(value.g - center_depth) <= tolerance);
                    total += value.r * w;
                    weight += w;
                }
            }
            let ao = total / max(weight, 1.0);
            if (post.params[0].y > 0.5) {
                return vec4f(vec3f(ao), color.a);
            }
            return vec4f(color.rgb * ao, color.a);
        }
        """,
        paramCount = 2,
        label = "ambient occlusion effect",
        textureCount = 1,
    ) {

    private val occlusion =
        ShaderPostEffect(
            device,
            """
            fn ao_position(uv: vec2f) -> vec3f {
                return post_view_position(uv, min(post_load_depth_0(uv), 1.0));
            }

            fn effect(uv: vec2f) -> vec4f {
                let depth = post_load_depth_0(uv);
                if (depth >= 1.0) {
                    return vec4f(1.0, 60000.0, 0.0, 1.0);
                }
                let p = post_view_position(uv, depth);
                let distance = -p.z;
                let max_distance = post.params[1].x;
                if (distance >= max_distance) {
                    return vec4f(1.0, min(distance, 60000.0), 0.0, 1.0);
                }
                let tx = vec2f(post.texel.x, 0.0);
                let ty = vec2f(0.0, post.texel.y);
                let right = ao_position(uv + tx);
                let left = ao_position(uv - tx);
                let down = ao_position(uv + ty);
                let up = ao_position(uv - ty);
                let dx = select(p - left, right - p, abs(right.z - p.z) < abs(p.z - left.z));
                let dy = select(p - up, down - p, abs(down.z - p.z) < abs(p.z - up.z));
                var n = normalize(cross(dy, dx));
                let is_perspective = post.camera.projection[3].w < 0.5;
                let to_camera = select(vec3f(0.0, 0.0, 1.0), -p, is_perspective);
                if (dot(n, to_camera) < 0.0) {
                    n = -n;
                }
                let helper = select(vec3f(0.0, 0.0, 1.0), vec3f(1.0, 0.0, 0.0), abs(n.z) > 0.999);
                let t = normalize(cross(helper, n));
                let b = cross(n, t);

                let pixel = vec2u(uv * post.resolution);
                let xy = pixel.x ^ pixel.y;
                let bayer = ((xy & 1u) << 3u) | ((pixel.y & 1u) << 2u) | (xy & 2u) | ((pixel.y & 2u) >> 1u);
                let noise = (f32(bayer) + 0.5) / 16.0;

                let radius = post.params[0].x;
                let bias = post.params[0].z;
                let count = clamp(i32(post.params[0].w), 1, $MAX_SAMPLES);
                let n_count = f32(count);
                var occluded = 0.0;
                for (var i = 0; i < count; i++) {
                    let fi = f32(i) + 0.5;
                    let h = fi / n_count;
                    let sin_t = sqrt(h);
                    let cos_t = sqrt(1.0 - h);
                    let phi = fi * 2.39996323 + noise * 6.28318531;
                    let r = fract(fi * 0.7548777 + noise);
                    let scale = mix(0.1, 1.0, r * r);
                    let k = vec3f(cos(phi) * sin_t, sin(phi) * sin_t, cos_t) * scale;
                    let s = p + (t * k.x + b * k.y + n * k.z) * radius;
                    let clip = post.camera.projection * vec4f(s, 1.0);
                    if (clip.w <= 0.0) {
                        continue;
                    }
                    let suv = vec2f(clip.x / clip.w * 0.5 + 0.5, 0.5 - clip.y / clip.w * 0.5);
                    if (any(suv < vec2f(0.0)) || any(suv > vec2f(1.0))) {
                        continue;
                    }
                    let scene = ao_position(suv).z;
                    let range = smoothstep(0.0, 1.0, radius / max(abs(p.z - scene), 0.0001));
                    occluded += select(0.0, range, scene >= s.z + bias);
                }
                var ao = clamp(1.0 - occluded / n_count * post.params[0].y, 0.0, 1.0);
                ao = mix(ao, 1.0, smoothstep(max_distance * 0.75, max_distance, distance));
                return vec4f(ao, distance, 0.0, 1.0);
            }
            """,
            paramCount = 5,
            label = "ambient occlusion",
            depthTextureCount = 1,
            depthSampleCount = depthSampleCount,
        )

    private val emptySource =
        EmptyTexture(device, TextureFormat.RGBA8_UNORM, 1, 1, usage = TextureUsage.TEXTURE)

    /** The format of [target]: occlusion in red & view distance in green. */
    val format: TextureFormat = TextureFormat.RG16_FLOAT

    /** The target the occlusion is gathered into by [renderOcclusion], before it is blurred. */
    val target: EmptyTexture =
        EmptyTexture(
            device,
            format,
            1,
            1,
            usage = TextureUsage.TEXTURE or TextureUsage.RENDER_ATTACHMENT,
        )

    private var passDescriptor: RenderPassDescriptor? = null
    private var passView: TextureView? = null

    /** How far around each pixel, in world units, geometry can occlude it. */
    var radius: Float
        get() = occlusion.getParam(0)
        set(value) = occlusion.setParam(0, value)

    /** How dark fully occluded pixels get. `1` makes them black. */
    var intensity: Float
        get() = occlusion.getParam(1)
        set(value) = occlusion.setParam(1, value)

    /**
     * How far, in world units, geometry must be in front of a sample to occlude it. Raise it if
     * flat surfaces get blotchy.
     */
    var bias: Float
        get() = occlusion.getParam(2)
        set(value) = occlusion.setParam(2, value)

    /** How many samples each pixel takes, from `1` to [MAX_SAMPLES]. More is smoother & slower. */
    var sampleCount: Int
        get() = occlusion.getParam(3).toInt()
        set(value) = occlusion.setParam(3, value.coerceIn(1, MAX_SAMPLES).toFloat())

    /** The view distance occlusion fades out by, in world units. */
    var maxDistance: Float
        get() = occlusion.getParam(4)
        set(value) = occlusion.setParam(4, value)

    /**
     * How different in distance, as a fraction of a pixel's distance, its neighbors can be and
     * still be blurred with it. Lower keeps edges sharper.
     */
    var blurDepthTolerance: Float
        get() = getParam(0)
        set(value) = setParam(0, value)

    /** Shows only the blurred occlusion in white & black, to tune it. */
    var showOcclusion: Boolean
        get() = getParam(1) > 0.5f
        set(value) = setParam(1, if (value) 1f else 0f)

    init {
        radius = 0.75f
        intensity = 1.5f
        bias = 0.03f
        sampleCount = 16
        maxDistance = 80f
        blurDepthTolerance = 0.05f
        showOcclusion = false
        setTexture(0, target.view)
    }

    /**
     * Gathers the occlusion of the scene into [target], resized to [width] by [height] when needed.
     * Call it each frame after the scene pass and before the [PostProcessor] runs this effect.
     *
     * @param depth the scene depth with only the depth aspect, such as
     *   [com.littlekt.graphics.EmptyTexture.depthView]
     * @param camera the camera the scene was drawn with
     * @param width the width of the scene in pixels
     * @param height the height of the scene in pixels
     */
    fun renderOcclusion(
        commandEncoder: CommandEncoder,
        depth: TextureView,
        camera: Camera,
        width: Int,
        height: Int,
    ) {
        if (!enabled) return
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        target.resize(w, h)
        setTexture(0, target.view)
        occlusion.setDepthTexture(0, depth)
        occlusion.setCamera(camera)
        val pass = commandEncoder.beginRenderPass(getPassDescriptor())
        occlusion.render(pass, emptySource.view, format, w, h)
        pass.end()
        pass.release()
    }

    private fun getPassDescriptor(): RenderPassDescriptor {
        val view = target.view
        val current = passDescriptor
        if (current != null && passView === view) return current
        passView = view
        return RenderPassDescriptor(
                listOf(
                    RenderPassColorAttachmentDescriptor(
                        view = view,
                        loadOp = LoadOp.CLEAR,
                        storeOp = StoreOp.STORE,
                        clearColor = Color.WHITE,
                    )
                ),
                label = "ambient occlusion pass",
            )
            .also { passDescriptor = it }
    }

    override fun release() {
        super.release()
        occlusion.release()
        target.release()
        emptySource.release()
    }

    companion object {
        /** The most samples [sampleCount] can be set to. */
        const val MAX_SAMPLES = 64
    }
}
