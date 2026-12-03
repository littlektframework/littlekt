package com.littlekt.graphics.g3d.shader.blocks

import com.littlekt.graphics.shader.builder.*
import com.littlekt.graphics.util.BindingUsage
import com.littlekt.graphics.webgpu.MemoryAccessMode

object CommonShaderBlocks {
    val JointsStruct =
        shaderStruct("Joints") {
            mapOf(
                "matrices" to
                    ShaderStructParameterType.array(ShaderStructParameterType.WgslType.mat4x4f)
            )
        }

    fun Joints(group: Int, binding: Int) =
        shaderBlock("Joints") {
            include(JointsStruct)
            bindGroup(group, BindingUsage.SKIN) {
                bind(
                    binding,
                    "skin_joints",
                    JointsStruct,
                    ShaderBindingType.Storage(MemoryAccessMode.READ),
                )
            }
        }

    fun SkinFunctions() =
        shaderBlock("SkinFunctions") {
            body {
                """
              fn sample_joint(frame : f32, next : f32, blend : f32, index : u32) -> mat4x4f {
                let current = skin_joints.matrices[u32(frame) + index];
                if (blend <= 0.0) {
                  return current;
                }
                let following = skin_joints.matrices[u32(next) + index];
                return current * (1.0 - blend) + following * blend;
              }

              fn get_joint_matrix(model : Model, joint : i32) -> mat4x4f {
                let index = u32(joint);
                let pose = sample_joint(model.skin.x, model.skin.y, model.skin.z, index);
                let fade = model.skin.w;
                if (fade <= 0.0) {
                  return pose;
                }
                let previous = sample_joint(model.skin_fade.x, model.skin_fade.y, model.skin_fade.z, index);
                return pose * (1.0 - fade) + previous * fade;
              }

              fn get_skin_matrix(input : VertexInput) -> mat4x4f {
                let model = models[input.instance_index];
                let skin_matrix = get_joint_matrix(model, input.joints.x) * input.weights.x +
                                  get_joint_matrix(model, input.joints.y) * input.weights.y +
                                  get_joint_matrix(model, input.joints.z) * input.weights.z +
                                  get_joint_matrix(model, input.joints.w) * input.weights.w;
                return model.transform * skin_matrix;
              }
            """
                    .trimIndent()
            }
        }

    fun Skin(group: Int, binding: Int) =
        shaderBlock("Skin") {
            include(Joints(group, binding))
            include(SkinFunctions())
        }

    val CameraStruct =
        shaderStruct("Camera") {
            mapOf(
                "proj" to ShaderStructParameterType.WgslType.mat4x4f,
                "inverse_projection" to ShaderStructParameterType.WgslType.mat4x4f,
                "view" to ShaderStructParameterType.WgslType.mat4x4f,
                "position" to ShaderStructParameterType.WgslType.vec3f,
                "time" to ShaderStructParameterType.WgslType.f32,
                "output_size" to ShaderStructParameterType.WgslType.vec2f,
                "z_near" to ShaderStructParameterType.WgslType.f32,
                "z_far" to ShaderStructParameterType.WgslType.f32,
                "cutout" to ShaderStructParameterType.WgslType.vec4f,
                "cutout_params" to ShaderStructParameterType.WgslType.vec4f,
            )
        }

    fun Camera(group: Int, binding: Int) =
        shaderBlock("Camera") {
            include(CameraStruct)
            bindGroup(group, BindingUsage.CAMERA) {
                bind(binding, "camera", CameraStruct, ShaderBindingType.Uniform)
            }
        }

    val ModelStruct =
        shaderStruct("Model") {
            mapOf(
                "transform" to ShaderStructParameterType.WgslType.mat4x4f,
                "color" to ShaderStructParameterType.WgslType.vec4f,
                "skin" to ShaderStructParameterType.WgslType.vec4f,
                "skin_fade" to ShaderStructParameterType.WgslType.vec4f,
            )
        }

    fun Model(group: Int, binding: Int) =
        shaderBlock("Model") {
            include(ModelStruct)
            bindGroup(group, BindingUsage.MODEL) {
                bindArray(
                    binding,
                    "models",
                    ModelStruct,
                    ShaderBindingType.Storage(MemoryAccessMode.READ),
                )
            }
        }

    val LightStruct =
        shaderStruct("Light") {
            mapOf(
                "position" to ShaderStructParameterType.WgslType.vec3f,
                "range" to ShaderStructParameterType.WgslType.f32,
                "color" to ShaderStructParameterType.WgslType.vec3f,
                "intensity" to ShaderStructParameterType.WgslType.f32,
                "direction" to ShaderStructParameterType.WgslType.vec3f,
                "shadow_index" to ShaderStructParameterType.WgslType.i32,
                "spot_scale" to ShaderStructParameterType.WgslType.f32,
                "spot_offset" to ShaderStructParameterType.WgslType.f32,
                "padding" to ShaderStructParameterType.WgslType.vec2f,
                "bounds_min" to ShaderStructParameterType.WgslType.vec3f,
                "bounded" to ShaderStructParameterType.WgslType.f32,
                "bounds_max" to ShaderStructParameterType.WgslType.vec3f,
                "bounds_padding" to ShaderStructParameterType.WgslType.f32,
            )
        }

    val GlobalLightsStruct =
        shaderStruct("GlobalLights") {
            mapOf(
                "ambient" to ShaderStructParameterType.WgslType.vec3f,
                "dir_color" to ShaderStructParameterType.WgslType.vec3f,
                "dir_intensity" to ShaderStructParameterType.WgslType.f32,
                "dir_direction" to ShaderStructParameterType.WgslType.vec3f,
                "light_count" to ShaderStructParameterType.WgslType.u32,
                "lights" to ShaderStructParameterType.array(LightStruct),
            )
        }

    fun Lights(group: Int, binding: Int) =
        shaderBlock("Lights") {
            include(LightStruct)
            include(GlobalLightsStruct)
            bindGroup(group, BindingUsage.LIGHT) {
                bind(
                    binding,
                    "global_lights",
                    GlobalLightsStruct,
                    ShaderBindingType.Storage(MemoryAccessMode.READ),
                )
            }
        }

    fun TileFunctions(
        tileCountX: Int = CommonSubShaderFunctions.DEFAULT_TILE_COUNT_X,
        tileCountY: Int = CommonSubShaderFunctions.DEFAULT_TILE_COUNT_Y,
        tileCountZ: Int = CommonSubShaderFunctions.DEFAULT_TILE_COUNT_Z,
    ) =
        shaderBlock("TileFunctions") {
            body {
                """
            const tile_count = vec3(${tileCountX}u, ${tileCountY}u, ${tileCountZ}u);

            fn linear_depth(depth_sample : f32) -> f32 {
              let depth_range = 2.0 * depth_sample - 1.0;
              let linear = 2.0 * camera.z_far * camera.z_near / (camera.z_far + camera.z_near - depth_range * (camera.z_far - camera.z_near));
              return linear;
            }
            
            fn get_tile(frag_coord : vec4f) -> vec3u {
              let sliceScale = f32(tile_count.z) / log2(camera.z_far / camera.z_near);
              let sliceBias = -(f32(tile_count.z) * log2(camera.z_near) / log2(camera.z_far / camera.z_near));
              let zTile = u32(max(log2(linear_depth(frag_coord.z)) * sliceScale + sliceBias, 0.0));
            
              return vec3<u32>(u32(frag_coord.x / (camera.output_size.x / f32(tile_count.x))),
                               u32(frag_coord.y / (camera.output_size.y / f32(tile_count.y))),
                               zTile);
            }
            
            fn get_cluster_index(frag_coord : vec4f) -> u32 {
              let tile = get_tile(frag_coord);
              return tile.x +
                     tile.y * tile_count.x +
                     tile.z * tile_count.x * tile_count.y;
            }
        """
                    .trimIndent()
            }
        }

    val ClusterBoundsStruct =
        shaderStruct("ClusterBounds") {
            mapOf(
                "minAABB" to ShaderStructParameterType.WgslType.vec3f,
                "maxAABB" to ShaderStructParameterType.WgslType.vec3f,
            )
        }

    fun ClustersStruct(boundsArrayLength: Int) =
        shaderStruct("Clusters") {
            mapOf(
                "bounds" to ShaderStructParameterType.array(ClusterBoundsStruct, boundsArrayLength)
            )
        }

    val ClusterLightsStruct =
        shaderStruct("ClusterLights") {
            mapOf(
                "offset" to ShaderStructParameterType.WgslType.u32,
                "count" to ShaderStructParameterType.WgslType.u32,
            )
        }

    fun ClusterLightGroupStruct(lightsArrayLength: Int, atomicOffset: Boolean) =
        shaderStruct("ClusterLightGroup") {
            mapOf(
                "offset" to
                    if (atomicOffset) ShaderStructParameterType.WgslType.atomic.u32
                    else ShaderStructParameterType.WgslType.u32,
                "lights" to ShaderStructParameterType.array(ClusterLightsStruct, lightsArrayLength),
                "indices" to ShaderStructParameterType.array(ShaderStructParameterType.WgslType.u32),
            )
        }

    fun ClusterBounds(
        group: Int,
        binding: Int,
        tileCountX: Int = CommonSubShaderFunctions.DEFAULT_TILE_COUNT_X,
        tileCountY: Int = CommonSubShaderFunctions.DEFAULT_TILE_COUNT_Y,
        tileCountZ: Int = CommonSubShaderFunctions.DEFAULT_TILE_COUNT_Z,
        access: MemoryAccessMode = MemoryAccessMode.READ,
    ): ShaderBlock {
        val totalTiles = tileCountX * tileCountY * tileCountZ
        return shaderBlock("ClusterBounds") {
            include(ClusterBoundsStruct)
            include(ClustersStruct(totalTiles))
            bindGroup(group, BindingUsage.CLUSTER_BOUNDS) {
                bind(
                    binding,
                    "clusters",
                    ClustersStruct(totalTiles),
                    ShaderBindingType.Storage(access),
                )
            }
        }
    }

    fun ClusterLights(
        group: Int,
        binding: Int,
        tileCountX: Int = CommonSubShaderFunctions.DEFAULT_TILE_COUNT_X,
        tileCountY: Int = CommonSubShaderFunctions.DEFAULT_TILE_COUNT_Y,
        tileCountZ: Int = CommonSubShaderFunctions.DEFAULT_TILE_COUNT_Z,
        access: MemoryAccessMode = MemoryAccessMode.READ,
    ): ShaderBlock {
        val totalTiles = tileCountX * tileCountY * tileCountZ
        val clusterLightGroupStruct =
            ClusterLightGroupStruct(totalTiles, access != MemoryAccessMode.READ)
        return shaderBlock("ClusterLights") {
            include(ClusterLightsStruct)
            include(clusterLightGroupStruct)
            bindGroup(group, BindingUsage.CLUSTER_LIGHTS) {
                bind(
                    binding,
                    "clusterLights",
                    clusterLightGroupStruct,
                    ShaderBindingType.Storage(access),
                )
            }
        }
    }

    /**
     * Declares `fn occlusion_cutout(frag_coord: vec4f, world_pos: vec3f)`, which discards the
     * fragments of a dithered hole around the camera's
     * [com.littlekt.graphics.g3d.OcclusionCutout] target that are in front of it. Requires the
     * [Camera] block.
     */
    fun OcclusionCutoutFunctions() =
        shaderBlock("OcclusionCutoutFunctions") {
            body {
                """
        fn occlusion_dither(p: vec2f) -> f32 {
            var bayer = array<f32, 16>(0.0, 8.0, 2.0, 10.0, 12.0, 4.0, 14.0, 6.0, 3.0, 11.0, 1.0, 9.0, 15.0, 7.0, 13.0, 5.0);
            let i = (u32(p.y) % 4u) * 4u + u32(p.x) % 4u;
            return (bayer[i] + 0.5) / 16.0;
        }

        fn occlusion_cutout(frag_coord: vec4f, world_pos: vec3f) {
            let strength = camera.cutout_params.w;
            if (strength <= 0.0) {
                return;
            }
            let target_pos = camera.cutout.xyz;
            let margin = camera.cutout_params.y;
            let depth = distance(camera.position, target_pos) - margin - distance(camera.position, world_pos);
            if (depth <= 0.0) {
                return;
            }
            let clip = camera.proj * camera.view * vec4f(target_pos, 1.0);
            if (clip.w <= 0.0) {
                return;
            }
            let ndc = clip.xy / clip.w;
            let center = vec2f((ndc.x * 0.5 + 0.5) * camera.output_size.x, (0.5 - ndc.y * 0.5) * camera.output_size.y);
            let radius = max(camera.cutout.w * camera.output_size.y, 1.0);
            let softness = clamp(camera.cutout_params.x, 0.001, 1.0);
            let edge = 1.0 - smoothstep(1.0 - softness, 1.0, distance(frag_coord.xy, center) / radius);
            let near = smoothstep(0.0, max(camera.cutout_params.z, 0.001), depth);
            if (edge * near * strength > occlusion_dither(frag_coord.xy)) {
                discard;
            }
        }
        """
                    .trimIndent()
            }
        }

    fun ColorConversionFunctions(useApproximateSrgb: Boolean = true, gamma: Float = 2.2f) =
        shaderBlock("ColorConversionFunctions") {
            body {
                """
        fn linear_to_sRGB(linear : vec3f) -> vec3f {
            ${
                if (useApproximateSrgb) {
                    """
                    let INV_GAMMA = 1.0 / $gamma;
                    return pow(linear, vec3(INV_GAMMA));
                """.trimIndent()
                } else {
                    """
                    let low = linear * 12.92;
                    let high = (pow(abs(linear), vec3(1.0/2.4)) * 1.055) - vec3(0.055);
                    return select(high, low, linear <= vec3(0.0031308));
                """.trimIndent()
                }
            }
        }
        """
                    .trimIndent()
            }
        }

    object CommonSubShaderFunctions {
        const val DEFAULT_TILE_COUNT_X = 32
        const val DEFAULT_TILE_COUNT_Y = 18
        const val DEFAULT_TILE_COUNT_Z = 48
    }
}
