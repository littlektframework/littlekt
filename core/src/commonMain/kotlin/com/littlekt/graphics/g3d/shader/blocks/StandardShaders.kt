package com.littlekt.graphics.g3d.shader.blocks

import com.littlekt.graphics.VertexAttrUsage
import com.littlekt.graphics.VertexAttribute
import com.littlekt.graphics.g3d.shader.blocks.CommonShaderBlocks.Camera
import com.littlekt.graphics.g3d.shader.blocks.CommonShaderBlocks.CameraStruct
import com.littlekt.graphics.g3d.shader.blocks.CommonShaderBlocks.ClusterBounds
import com.littlekt.graphics.g3d.shader.blocks.CommonShaderBlocks.ClusterBoundsStruct
import com.littlekt.graphics.g3d.shader.blocks.CommonShaderBlocks.ClusterLightGroupStruct
import com.littlekt.graphics.g3d.shader.blocks.CommonShaderBlocks.ClusterLights
import com.littlekt.graphics.g3d.shader.blocks.CommonShaderBlocks.ClusterLightsStruct
import com.littlekt.graphics.g3d.shader.blocks.CommonShaderBlocks.ClustersStruct
import com.littlekt.graphics.g3d.shader.blocks.CommonShaderBlocks.CommonSubShaderFunctions
import com.littlekt.graphics.g3d.shader.blocks.CommonShaderBlocks.GlobalLightsStruct
import com.littlekt.graphics.g3d.shader.blocks.CommonShaderBlocks.LightStruct
import com.littlekt.graphics.g3d.shader.blocks.CommonShaderBlocks.Lights
import com.littlekt.graphics.g3d.shader.blocks.CommonShaderBlocks.TileFunctions
import com.littlekt.graphics.shader.builder.*
import com.littlekt.graphics.util.BindingUsage
import com.littlekt.graphics.webgpu.MemoryAccessMode
import kotlin.math.PI

object Standard {
    fun VertexInputStruct(attributes: List<VertexAttribute>): ShaderStruct {
        val inputs: MutableMap<String, ShaderStructParameterType> =
            attributes
                .associate { attribute ->
                    when (attribute.usage) {
                        VertexAttrUsage.POSITION ->
                            "position" to
                                ShaderStructParameterType.Location(
                                    attribute.shaderLocation,
                                    ShaderStructParameterType.WgslType.vec3f,
                                )

                        VertexAttrUsage.COLOR ->
                            "color" to
                                ShaderStructParameterType.Location(
                                    attribute.shaderLocation,
                                    ShaderStructParameterType.WgslType.vec4f,
                                )

                        VertexAttrUsage.NORMAL ->
                            "normal" to
                                ShaderStructParameterType.Location(
                                    attribute.shaderLocation,
                                    ShaderStructParameterType.WgslType.vec3f,
                                )

                        VertexAttrUsage.TANGENT ->
                            "tangent" to
                                ShaderStructParameterType.Location(
                                    attribute.shaderLocation,
                                    ShaderStructParameterType.WgslType.vec4f,
                                )

                        VertexAttrUsage.UV -> {
                            if (attribute.index == 0)
                                "uv" to
                                    ShaderStructParameterType.Location(
                                        attribute.shaderLocation,
                                        ShaderStructParameterType.WgslType.vec2f,
                                    )
                            else
                                "uv2" to
                                    ShaderStructParameterType.Location(
                                        attribute.shaderLocation,
                                        ShaderStructParameterType.WgslType.vec2f,
                                    )
                        }

                        VertexAttrUsage.JOINT ->
                            "joints" to
                                ShaderStructParameterType.Location(
                                    attribute.shaderLocation,
                                    ShaderStructParameterType.WgslType.vec4i,
                                )

                        VertexAttrUsage.WEIGHT ->
                            "weights" to
                                ShaderStructParameterType.Location(
                                    attribute.shaderLocation,
                                    ShaderStructParameterType.WgslType.vec4f,
                                )

                        else -> {
                            error(
                                "Unknown attribute usage type: ${attribute.usage}. If using custom attributes, then you must create your own input struct!"
                            )
                        }
                    }
                }
                .toMutableMap()

        inputs["instance_index"] =
            ShaderStructParameterType.BuiltIn.InstanceIndex(ShaderStructParameterType.WgslType.u32)

        return shaderStruct("VertexInput") { inputs }
    }

    fun VertexOutputStruct(attributes: List<VertexAttribute>): ShaderStruct {
        val input =
            mutableMapOf(
                "position" to
                    ShaderStructParameterType.BuiltIn.Position(
                        ShaderStructParameterType.WgslType.vec4f
                    ),
                "world_pos" to
                    ShaderStructParameterType.Location(0, ShaderStructParameterType.WgslType.vec3f),
                "view" to
                    ShaderStructParameterType.Location(1, ShaderStructParameterType.WgslType.vec3f),
                "uv" to
                    ShaderStructParameterType.Location(2, ShaderStructParameterType.WgslType.vec2f),
                "uv2" to
                    ShaderStructParameterType.Location(3, ShaderStructParameterType.WgslType.vec2f),
                "color" to
                    ShaderStructParameterType.Location(4, ShaderStructParameterType.WgslType.vec4f),
                "instance_color" to
                    ShaderStructParameterType.Location(5, ShaderStructParameterType.WgslType.vec4f),
                "normal" to
                    ShaderStructParameterType.Location(6, ShaderStructParameterType.WgslType.vec3f),
            )

        if (attributes.any { it.usage == VertexAttrUsage.TANGENT }) {
            input["tangent"] =
                ShaderStructParameterType.Location(7, ShaderStructParameterType.WgslType.vec3f)
            input["bitangent"] =
                ShaderStructParameterType.Location(8, ShaderStructParameterType.WgslType.vec3f)
        }

        return shaderStruct("VertexOutput") { input }
    }

    private fun vertexLayoutBlock(layout: List<VertexAttribute>) =
        shaderBlock("vertex_layout_block") {
            body {
                """
        %normal%
        ${
                if (layout.any { it.usage == VertexAttrUsage.NORMAL }) {
                    """
                output.normal = normalize((model_matrix * vec4(input.normal, 0.0)).xyz);
                """.trimIndent()
                } else {
                    """
                output.normal = normalize((model_matrix * vec4(0.0, 0.0, 1.0, 0.0)).xyz);
                """.trimIndent()
                }
            }
        %tangent%
        ${
                if (layout.any { it.usage == VertexAttrUsage.TANGENT }) {
                    """
                                output.tangent = normalize((model_matrix * vec4(input.tangent.xyz, 0.0)).xyz);
                                output.bitangent = cross(output.normal, output.tangent) * input.tangent.w;
                            """.trimIndent()
                } else ""
            }
        %color%
        ${
                if (layout.any { it.usage == VertexAttrUsage.COLOR }) {
                    """
                output.color = input.color;
                """.trimIndent()
                } else {
                    """
                output.color = vec4(1.0);
                """.trimIndent()
                }
            }
        %uv%
        ${
                if (layout.any { it.usage == VertexAttrUsage.UV && it.index == 0 }) {
                    """
                output.uv = input.uv;
                """.trimIndent()
                } else ""
            }
        %uv2%
        ${
                if (layout.any { it.usage == VertexAttrUsage.UV && it.index == 1 }) {
                    """
                output.uv2 = input.uv2;
                """.trimIndent()
                } else ""
            }
        %model_position%
        let model_pos = model_matrix * vec4(input.position, 1.0);
        %world_position%
        output.world_pos = model_pos.xyz;
        %instance_color%
        output.instance_color = models[input.instance_index].color;
        %view%
        output.view = camera.position - model_pos.xyz;
        %position%
        output.position = camera.proj * camera.view * model_pos;
        """
                    .trimIndent()
            }
        }

    fun VertexShader(layout: List<VertexAttribute>) = shader {
        val input = VertexInputStruct(layout)
        val output = VertexOutputStruct(layout)
        include(input)
        include(output)
        include(Camera(0, 0))
        include(CommonShaderBlocks.Model(1, 0))

        vertex {
            main(input = input, output = output) {
                before("vertex_layout_block", vertexLayoutBlock(layout))
                """
                    var output: VertexOutput;
                    %model%
                    let model_matrix = models[input.instance_index].transform;
                    %vertex_layout_block%
                    %output%
                    return output;
                """
                    .trimIndent()
            }
        }
    }

    fun SkinnedVertexShader(layout: List<VertexAttribute>, skinGroup: Int = 3) = shader {
        val input = VertexInputStruct(layout)
        val output = VertexOutputStruct(layout)
        include(input)
        include(output)
        include(Camera(0, 0))
        include(CommonShaderBlocks.Model(1, 0))
        include(CommonShaderBlocks.Skin(skinGroup, 0))

        vertex {
            main(input = input, output = output) {
                before("vertex_layout_block", vertexLayoutBlock(layout))
                """
                    var output: VertexOutput;
                    %model%
                    let model_matrix = get_skin_matrix(input);
                    %vertex_layout_block%
                    %output%
                    return output;
                """
                    .trimIndent()
            }
        }
    }

    object Unlit {
        val MaterialStruct =
            shaderStruct("Material") {
                mapOf(
                    "base_color_factor" to ShaderStructParameterType.WgslType.vec4f,
                    "alpha_cutoff" to ShaderStructParameterType.WgslType.f32,
                )
            }

        fun Material(group: Int) =
            shaderBlock("Material") {
                include(MaterialStruct)
                bindGroup(group, BindingUsage.MATERIAL) {
                    bind(0, "material", MaterialStruct, ShaderBindingType.Uniform)
                    bindTexture2d(1, "base_color_texture")
                    bindSampler(2, "base_color_sampler")
                }
            }

        val FragmentOutputStruct =
            shaderStruct("FragmentOutput") {
                mapOf(
                    "color" to
                        ShaderStructParameterType.Location(
                            0,
                            ShaderStructParameterType.WgslType.vec4f,
                        )
                )
            }

        fun FragmentShader(layout: List<VertexAttribute>, gammaCorrect: Boolean = true) = shader {
            val input = VertexOutputStruct(layout)
            val output = FragmentOutputStruct
            include(input)
            include(output)
            include(CommonShaderBlocks.ColorConversionFunctions())
            include(Material(2))

            fragment {
                main(input, output) {
                    """
                        var output: FragmentOutput;
                        %base_color%
                        let base_color_map = textureSample(base_color_texture, base_color_sampler, input.uv);
                        %alpha_cutoff%
                        if (base_color_map.a < material.alpha_cutoff) {
                          discard;
                        }
                        let base_color = input.color * material.base_color_factor * base_color_map * input.instance_color;
                        %color%
                        output.color = vec4(${if (gammaCorrect) "linear_to_sRGB(base_color.rgb)" else "base_color.rgb"}, base_color.a);
                        %output%
                        return output;
                    """
                        .trimIndent()
                }
            }
        }
    }

    /**
     * Shader blocks for [com.littlekt.graphics.g3d.material.EffectMaterial]: an unlit, transparent
     * surface shaped by a scrolling mask, distorted & eroded by a scrolling noise, colored by a
     * ramp and faded by a fresnel term.
     */
    object Effect {
        val MaterialStruct =
            shaderStruct("Material") {
                mapOf(
                    "color" to ShaderStructParameterType.WgslType.vec4f,
                    "edge_color" to ShaderStructParameterType.WgslType.vec4f,
                    "mask_uv" to ShaderStructParameterType.WgslType.vec4f,
                    "noise_uv" to ShaderStructParameterType.WgslType.vec4f,
                    "dissolve" to ShaderStructParameterType.WgslType.vec4f,
                    "params" to ShaderStructParameterType.WgslType.vec4f,
                )
            }

        fun Material(group: Int) =
            shaderBlock("Material") {
                include(MaterialStruct)
                bindGroup(group, BindingUsage.MATERIAL) {
                    bind(0, "material", MaterialStruct, ShaderBindingType.Uniform)
                    bindTexture2d(1, "base_color_texture")
                    bindSampler(2, "base_color_sampler")
                    bindTexture2d(3, "noise_texture")
                    bindSampler(4, "noise_sampler")
                    bindTexture2d(5, "ramp_texture")
                    bindSampler(6, "ramp_sampler")
                }
            }

        fun FragmentShader(layout: List<VertexAttribute>, gammaCorrect: Boolean = true) = shader {
            val input = VertexOutputStruct(layout)
            val output = Unlit.FragmentOutputStruct
            include(input)
            include(output)
            include(CommonShaderBlocks.ColorConversionFunctions())
            include(Material(2))

            fragment {
                main(input, output) {
                    """
                        var output: FragmentOutput;
                        %noise%
                        let mask_uv = input.uv * material.mask_uv.xy + material.mask_uv.zw;
                        let noise_uv = input.uv * material.noise_uv.xy + material.noise_uv.zw;
                        let noise = textureSample(noise_texture, noise_sampler, noise_uv).r;
                        let noise_offset = textureSample(noise_texture, noise_sampler, noise_uv + vec2(0.5, 0.5)).r;
                        let distortion = (vec2(noise, noise_offset) - vec2(0.5)) * 2.0 * material.dissolve.w;
                        %mask%
                        let mask_map = textureSample(base_color_texture, base_color_sampler, mask_uv + distortion);
                        let mask = clamp(mask_map.r * mask_map.a, 0.0, 1.0);
                        let ramp = textureSample(ramp_texture, ramp_sampler, vec2(mask, 0.5));
                        %erosion%
                        let erosion = clamp(material.dissolve.x + 1.0 - input.instance_color.a, 0.0, 1.0);
                        let softness = max(material.dissolve.y, 0.0001);
                        let threshold = mix(-softness, 1.0, erosion);
                        let visible = smoothstep(threshold, threshold + softness, noise);
                        let edge_start = threshold + softness;
                        let edge_band = 1.0 - smoothstep(edge_start, edge_start + max(material.dissolve.z, 0.0001), noise);
                        let edge = select(0.0, edge_band * smoothstep(0.0, softness, erosion), material.dissolve.z > 0.0) * material.edge_color.a;
                        %fresnel%
                        let n_dot_v = clamp(abs(dot(normalize(input.normal), normalize(input.view))), 0.0, 1.0);
                        let fresnel_power = max(material.params.y, 0.0001);
                        let fade = pow(max(n_dot_v, 0.0001), fresnel_power);
                        let rim = pow(max(1.0 - n_dot_v, 0.0001), fresnel_power);
                        let fresnel = select(select(1.0, fade, material.params.x > 0.5), rim, material.params.x > 1.5);
                        %color%
                        let base_rgb = ramp.rgb * material.color.rgb * input.color.rgb * input.instance_color.rgb;
                        let rgb = mix(base_rgb, material.edge_color.rgb, edge);
                        let alpha = mask * ramp.a * material.color.a * input.color.a * visible * fresnel;
                        %alpha_cutoff%
                        if (alpha <= material.params.z) {
                          discard;
                        }
                        output.color = vec4(${if (gammaCorrect) "linear_to_sRGB(rgb)" else "rgb"}, alpha);
                        %output%
                        return output;
                    """
                        .trimIndent()
                }
            }
        }
    }

    object PBR {

        val MaterialStruct =
            shaderStruct("Material") {
                mapOf(
                    "base_color_factor" to ShaderStructParameterType.WgslType.vec4f,
                    "metallic_roughness_factor" to ShaderStructParameterType.WgslType.vec2f,
                    "occlusion_strength" to ShaderStructParameterType.WgslType.f32,
                    "emissive_factor" to ShaderStructParameterType.WgslType.vec3f,
                    "alpha_cutoff" to ShaderStructParameterType.WgslType.f32,
                )
            }

        fun Material(group: Int) =
            shaderBlock("Material") {
                include(MaterialStruct)
                bindGroup(group, BindingUsage.MATERIAL) {
                    bind(0, "material", MaterialStruct, ShaderBindingType.Uniform)
                    bindTexture2d(1, "base_color_texture")
                    bindSampler(2, "base_color_sampler")
                    bindTexture2d(3, "normal_texture")
                    bindSampler(4, "normal_sampler")
                    bindTexture2d(5, "metallic_roughness_texture")
                    bindSampler(6, "metallic_roughness_sampler")
                    bindTexture2d(7, "occlusion_texture")
                    bindSampler(8, "occlusion_sampler")
                    bindTexture2d(9, "emissive_texture")
                    bindSampler(10, "emissive_sampler")
                }
            }

        val SurfaceInfoStruct =
            shaderStruct("SurfaceInfo") {
                mapOf(
                    "base_color" to ShaderStructParameterType.WgslType.vec4f,
                    "albedo" to ShaderStructParameterType.WgslType.vec3f,
                    "metallic" to ShaderStructParameterType.WgslType.f32,
                    "roughness" to ShaderStructParameterType.WgslType.f32,
                    "normal" to ShaderStructParameterType.WgslType.vec3f,
                    "f0" to ShaderStructParameterType.WgslType.vec3f,
                    "ao" to ShaderStructParameterType.WgslType.f32,
                    "emissive" to ShaderStructParameterType.WgslType.vec3f,
                    "v" to ShaderStructParameterType.WgslType.vec3f,
                )
            }

        fun SurfaceInfo(attributes: List<VertexAttribute>) =
            shaderBlock("SurfaceInfo") {
                include(SurfaceInfoStruct)
                body {
                    """
          fn GetSurfaceInfo(input : VertexOutput) -> SurfaceInfo {
            var surface : SurfaceInfo;
            surface.v = normalize(input.view);
        
            ${
                if (attributes.any { it.usage == VertexAttrUsage.TANGENT }) {
                    """
                let N = textureSample(normal_texture, normal_sampler, input.uv).rgb;
                let tbn = mat3x3(input.tangent, input.bitangent, input.normal);
                surface.normal = normalize(tbn * (2.0 * N - 1.0));
                """
                } else {
                    "surface.normal = normalize(input.normal);"
                }
            }
        
            // Need to do all the texture samples before any conditional discard statements.
            let base_color_map = textureSample(base_color_texture, base_color_sampler, input.uv);
            let metallic_roughness_map = textureSample(metallic_roughness_texture, metallic_roughness_sampler, input.uv);
            let occlusion_map = textureSample(occlusion_texture, occlusion_sampler, input.uv);
            let emissive_map = textureSample(emissive_texture, emissive_sampler, input.uv);
        
            surface.base_color = input.color * material.base_color_factor * base_color_map;
        
            if (surface.base_color.a < material.alpha_cutoff) {
              discard;
            }
        
            surface.albedo = surface.base_color.rgb * input.instance_color.rgb;
        
            surface.metallic = material.metallic_roughness_factor.x * metallic_roughness_map.b;
            surface.roughness = material.metallic_roughness_factor.y * metallic_roughness_map.g;
        
            let dielectric_spec = vec3(0.04);
            surface.f0 = mix(dielectric_spec, surface.albedo, vec3(surface.metallic));
        
            surface.ao = material.occlusion_strength * occlusion_map.r;
            surface.emissive = material.emissive_factor * emissive_map.rgb;
        
            return surface;
          }
        """
                        .trimIndent()
                }
            }

        fun Lighting(fullyRough: Boolean = false) =
            shaderBlock("Lighting") {
                body {
                    """
                    const PI = $PI;

                    const LightType_Point = 0u;
                    const LightType_Spot = 1u;
                    const LightType_Directional = 2u;
        
                    struct PunctualLight {
                      lightType : u32,
                      pointToLight : vec3f,
                      range : f32,
                      color : vec3f,
                      intensity : f32,
                    };
        
                    fn FresnelSchlick(cosTheta : f32, F0 : vec3f) -> vec3f {
                        return F0 + (vec3(1.0) - F0) * pow(1.0 - cosTheta, 5.0);
                    }
        
                    fn DistributionGGX(N : vec3f, H : vec3f, roughness : f32) -> f32 {
                      let a      = roughness*roughness;
                      let a2     = a*a;
                      let NdotH  = max(dot(N, H), 0.0);
                      let NdotH2 = NdotH*NdotH;
        
                      let num    = a2;
                      let denom  = (NdotH2 * (a2 - 1.0) + 1.0);
        
                      return num / (PI * denom * denom);
                    }
        
                    fn GeometrySchlickGGX(NdotV : f32, roughness : f32) -> f32 {
                      let r = (roughness + 1.0);
                      let k = (r*r) / 8.0;
        
                      let num   = NdotV;
                      let denom = NdotV * (1.0 - k) + k;
        
                      return num / denom;
                    }
        
                    fn GeometrySmith(N : vec3f, V : vec3f, L : vec3f, roughness : f32) -> f32 {
                      let NdotV = max(dot(N, V), 0.0);
                      let NdotL = max(dot(N, L), 0.0);
                      let ggx2  = GeometrySchlickGGX(NdotV, roughness);
                      let ggx1  = GeometrySchlickGGX(NdotL, roughness);
        
                      return ggx1 * ggx2;
                    }
        
                    fn lightAttenuation(light : PunctualLight) -> f32 {
                      if (light.lightType == LightType_Directional) {
                        return 1.0;
                      }
        
                      let distance = length(light.pointToLight);
                      if (light.range <= 0.0) {
                          // Negative range means no cutoff
                          return 1.0 / pow(distance, 2.0);
                      }
                      return clamp(1.0 - pow(distance / light.range, 4.0), 0.0, 1.0) / pow(distance, 2.0);
                    }
        
                    fn spotAttenuation(direction : vec3f, scale : f32, offset : f32, pointToLight : vec3f) -> f32 {
                      let cd = dot(direction, normalize(-pointToLight));
                      let attenuation = clamp(cd * scale + offset, 0.0, 1.0);
                      return attenuation * attenuation;
                    }
        
                    fn lightRadiance(light : PunctualLight, surface : SurfaceInfo) -> vec3f {
                      let L = normalize(light.pointToLight);
                      let H = normalize(surface.v + L);
        
                    // cook-torrance brdf
                    ${
                        if (fullyRough) {
                            """
                            let NDF = 1.0 / PI;
                            let G = GeometrySmith(surface.normal, surface.v, L, 1.0);
                        """.trimIndent()
                        } else {
                            """
                            let NDF = DistributionGGX(surface.normal, H, surface.roughness);
                            let G = GeometrySmith(surface.normal, surface.v, L, surface.roughness);
                        """.trimIndent()
                        }
                    }
                    let F = FresnelSchlick(max(dot(H, surface.v), 0.0), surface.f0);
        
                    let kD = (vec3(1.0) - F) * (1.0 - surface.metallic);
                    let NdotL = max(dot(surface.normal, L), 0.0);
        
                    let numerator = NDF * G * F;
                    let denominator = max(4.0 * max(dot(surface.normal, surface.v), 0.0) * NdotL, 0.0001);
                    let specular = numerator / vec3(denominator);
        
                    // add to outgoing radiance Lo
                    let radiance = light.color * light.intensity * lightAttenuation(light);
                    return (kD * surface.albedo / vec3(PI) + specular) * radiance * NdotL;
                }
                """
                        .trimIndent()
                }
            }

        val ShadowStruct =
            shaderStruct("Shadow") {
                mapOf(
                    "view_proj" to
                        ShaderStructParameterType.array(
                            ShaderStructParameterType.WgslType.mat4x4f,
                            4,
                        ),
                    "splits" to ShaderStructParameterType.WgslType.vec4f,
                    "params" to ShaderStructParameterType.WgslType.vec4f,
                    "normal_offsets" to ShaderStructParameterType.WgslType.vec4f,
                )
            }

        fun Shadows(group: Int, binding: Int) =
            shaderBlock("Shadows") {
                include(ShadowStruct)
                bindGroup(group, BindingUsage.SHADOW) {
                    bindTextureDepth2dArray(binding, "shadow_texture")
                    bindSamplerComparison(binding + 1, "shadow_sampler")
                    bind(binding + 2, "shadow", ShadowStruct, ShaderBindingType.Uniform)
                }
                body {
                    """
                    fn cascadeVisibility(world_pos : vec3f, normal : vec3f, cascade : i32) -> f32 {
                      let offset_pos = world_pos + normal * shadow.normal_offsets[cascade];
                      let light_pos = shadow.view_proj[cascade] * vec4(offset_pos, 1.0);
                      let ndc = light_pos.xyz / light_pos.w;
                      let uv = ndc.xy * vec2(0.5, -0.5) + vec2(0.5);
                      if (any(uv < vec2(0.0)) || any(uv > vec2(1.0)) || ndc.z > 1.0) {
                        return 1.0;
                      }
                      let depth = ndc.z - shadow.params.x;
                      let size = vec2f(textureDimensions(shadow_texture));
                      let position = uv * size - 0.5;
                      let f = fract(position);
                      let base = position - f + 0.5;
                      let weight_a = 2.0 - f;
                      let weight_b = 1.0 + f;
                      let a = (base - 1.0 + 1.0 / weight_a) / size;
                      let b = (base + 1.0 + f / weight_b) / size;
                      return (textureSampleCompareLevel(shadow_texture, shadow_sampler, a, cascade, depth) * weight_a.x * weight_a.y +
                        textureSampleCompareLevel(shadow_texture, shadow_sampler, vec2(b.x, a.y), cascade, depth) * weight_b.x * weight_a.y +
                        textureSampleCompareLevel(shadow_texture, shadow_sampler, vec2(a.x, b.y), cascade, depth) * weight_a.x * weight_b.y +
                        textureSampleCompareLevel(shadow_texture, shadow_sampler, b, cascade, depth) * weight_b.x * weight_b.y) / 9.0;
                    }

                    fn dirLightVisibility(world_pos : vec3f, normal : vec3f) -> f32 {
                      let view_depth = -(camera.view * vec4(world_pos, 1.0)).z;
                      let cascade_count = i32(shadow.params.y);
                      var cascade = -1;
                      for (var i = 0; i < cascade_count; i++) {
                        if (view_depth < shadow.splits[i]) {
                          cascade = i;
                          break;
                        }
                      }
                      if (cascade < 0) {
                        return 1.0;
                      }
                      var visibility = cascadeVisibility(world_pos, normal, cascade);
                      let cascade_end = shadow.splits[cascade];
                      let cascade_start = select(0.0, shadow.splits[max(cascade - 1, 0)], cascade > 0);
                      let blend_start = cascade_end - (cascade_end - cascade_start) * shadow.params.z;
                      if (cascade + 1 < cascade_count && view_depth > blend_start) {
                        let next = cascadeVisibility(world_pos, normal, cascade + 1);
                        visibility = mix(visibility, next, smoothstep(blend_start, cascade_end, view_depth));
                      }
                      let max_distance = shadow.splits[cascade_count - 1];
                      let fade = smoothstep(max_distance * 0.9, max_distance, view_depth);
                      return mix(visibility, 1.0, fade);
                    }
                    """
                        .trimIndent()
                }
            }

        fun SpotShadowStruct(count: Int) =
            shaderStruct("SpotShadow") {
                mapOf(
                    "view_proj" to
                        ShaderStructParameterType.array(
                            ShaderStructParameterType.WgslType.mat4x4f,
                            count,
                        ),
                    "params" to
                        ShaderStructParameterType.array(
                            ShaderStructParameterType.WgslType.vec4f,
                            count,
                        ),
                    "settings" to ShaderStructParameterType.WgslType.vec4f,
                )
            }

        fun SpotShadows(group: Int, binding: Int, count: Int) =
            shaderBlock("SpotShadows") {
                val struct = SpotShadowStruct(count)
                include(struct)
                bindGroup(group, BindingUsage.SPOT_SHADOW) {
                    bindTextureDepth2dArray(binding, "spot_shadow_texture")
                    bindSamplerComparison(binding + 1, "spot_shadow_sampler")
                    bind(binding + 2, "spot_shadow", struct, ShaderBindingType.Uniform)
                }
                body {
                    """
                    fn spotLightVisibility(index : i32, world_pos : vec3f, normal : vec3f, pointToLight : vec3f) -> f32 {
                      let params = spot_shadow.params[index];
                      let distance = length(pointToLight);
                      let L = pointToLight / max(distance, 0.0001);
                      let offset_pos = world_pos + (normal * params.x + L * params.y) * distance;
                      let light_pos = spot_shadow.view_proj[index] * vec4(offset_pos, 1.0);
                      if (light_pos.w <= 0.0) {
                        return 1.0;
                      }
                      let ndc = light_pos.xyz / light_pos.w;
                      let uv = ndc.xy * vec2(0.5, -0.5) + vec2(0.5);
                      if (any(uv < vec2(0.0)) || any(uv > vec2(1.0)) || ndc.z > 1.0) {
                        return 1.0;
                      }
                      let size = vec2f(textureDimensions(spot_shadow_texture));
                      let texel = 1.0 / size;
                      let radius = i32(spot_shadow.settings.x);
                      if (radius == 1) {
                        let position = uv * size - 0.5;
                        let f = fract(position);
                        let base = position - f + 0.5;
                        let weight_a = 2.0 - f;
                        let weight_b = 1.0 + f;
                        let a = (base - 1.0 + 1.0 / weight_a) * texel;
                        let b = (base + 1.0 + f / weight_b) * texel;
                        return (textureSampleCompareLevel(spot_shadow_texture, spot_shadow_sampler, a, index, ndc.z) * weight_a.x * weight_a.y +
                          textureSampleCompareLevel(spot_shadow_texture, spot_shadow_sampler, vec2(b.x, a.y), index, ndc.z) * weight_b.x * weight_a.y +
                          textureSampleCompareLevel(spot_shadow_texture, spot_shadow_sampler, vec2(a.x, b.y), index, ndc.z) * weight_a.x * weight_b.y +
                          textureSampleCompareLevel(spot_shadow_texture, spot_shadow_sampler, b, index, ndc.z) * weight_b.x * weight_b.y) / 9.0;
                      }
                      var visibility = 0.0;
                      var samples = 0.0;
                      for (var y = -radius; y <= radius; y++) {
                        for (var x = -radius; x <= radius; x++) {
                          visibility += textureSampleCompareLevel(
                            spot_shadow_texture,
                            spot_shadow_sampler,
                            uv + vec2(f32(x), f32(y)) * texel,
                            index,
                            ndc.z,
                          );
                          samples += 1.0;
                        }
                      }
                      return visibility / samples;
                    }
                    """
                        .trimIndent()
                }
            }

        val IBLStruct =
            shaderStruct("IBL") {
                mapOf(
                    "intensity" to ShaderStructParameterType.WgslType.f32,
                    "max_lod" to ShaderStructParameterType.WgslType.f32,
                    "padding" to ShaderStructParameterType.WgslType.vec2f,
                )
            }

        fun IBL(group: Int, binding: Int) =
            shaderBlock("IBL") {
                include(IBLStruct)
                bindGroup(group, BindingUsage.IBL) {
                    bindTextureCube(binding, "ibl_irradiance")
                    bindTextureCube(binding + 1, "ibl_prefiltered")
                    bindTexture2d(binding + 2, "ibl_brdf")
                    bindSampler(binding + 3, "ibl_sampler")
                    bind(binding + 4, "ibl", IBLStruct, ShaderBindingType.Uniform)
                }
                body {
                    """
                    fn FresnelSchlickRoughness(cosTheta : f32, F0 : vec3f, roughness : f32) -> vec3f {
                      return F0 + (max(vec3(1.0 - roughness), F0) - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
                    }

                    fn iblAmbient(surface : SurfaceInfo) -> vec3f {
                      let n_dot_v = max(dot(surface.normal, surface.v), 0.0001);
                      let r = reflect(-surface.v, surface.normal);
                      let F = FresnelSchlickRoughness(n_dot_v, surface.f0, surface.roughness);
                      let kD = (vec3(1.0) - F) * (1.0 - surface.metallic);
                      let irradiance = textureSampleLevel(ibl_irradiance, ibl_sampler, surface.normal, 0.0).rgb;
                      let prefiltered = textureSampleLevel(ibl_prefiltered, ibl_sampler, r, surface.roughness * ibl.max_lod).rgb;
                      let brdf = textureSampleLevel(ibl_brdf, ibl_sampler, vec2(n_dot_v, surface.roughness), 0.0).rg;
                      let specular = prefiltered * (F * brdf.x + brdf.y);
                      return (kD * irradiance * surface.albedo + specular) * surface.ao * ibl.intensity;
                    }
                    """
                        .trimIndent()
                }
            }

        fun FragmentOutputStruct(bloomEnabled: Boolean = false) =
            shaderStruct("FragmentOutput") {
                mutableMapOf(
                        "color" to
                            ShaderStructParameterType.Location(
                                0,
                                ShaderStructParameterType.WgslType.vec4f,
                            )
                    )
                    .also {
                        if (bloomEnabled) {
                            it["emissive"] =
                                ShaderStructParameterType.Location(
                                    1,
                                    ShaderStructParameterType.WgslType.vec4f,
                                )
                        }
                    }
            }

        /**
         * Creates the lit PBR fragment shader. The lighting, shadows and image based lighting are
         * shared by any material that supplies its own [materialBlock] and [surfaceInfoBlock].
         *
         * @param layout the vertex attributes of the mesh being rendered.
         * @param bloomEnabled if `true`, the emissive color is written to a second color target.
         * @param shadowsEnabled if `true`, the directional light samples the shadow map.
         * @param fullyRough if `true`, the specular distribution assumes a roughness of `1`.
         * @param gammaCorrect if `true`, the output color is converted from linear to sRGB.
         * @param iblEnabled if `true`, image based lighting is added to the ambient light.
         * @param spotShadowCount the number of spot light shadow maps sampled.
         * @param occlusionCutout if `true`, fragments hiding the camera's occlusion cutout target are
         *   discarded in a dithered hole.
         * @param materialBlock the material [ShaderBlock] bound at group `2`.
         * @param surfaceInfoBlock the [ShaderBlock] that declares `fn GetSurfaceInfo(input :
         *   VertexOutput) -> SurfaceInfo`.
         */
        fun FragmentShader(
            layout: List<VertexAttribute>,
            bloomEnabled: Boolean = false,
            shadowsEnabled: Boolean = false,
            fullyRough: Boolean = false,
            gammaCorrect: Boolean = true,
            iblEnabled: Boolean = false,
            spotShadowCount: Int = 0,
            materialBlock: ShaderBlock = Material(2),
            surfaceInfoBlock: ShaderBlock = SurfaceInfo(layout),
            occlusionCutout: Boolean = false,
        ) = shader {
            val input = VertexOutputStruct(layout)
            val output = FragmentOutputStruct(bloomEnabled)
            include(input)
            include(output)
            include(Camera(0, 0))
            include(Lights(0, 1))
            include(ClusterLights(0, 2))
            include(materialBlock)
            include(TileFunctions())
            if (shadowsEnabled) {
                include(Shadows(0, 3))
            }
            include(Lighting(fullyRough))
            include(surfaceInfoBlock)
            val iblBinding = if (shadowsEnabled) 6 else 3
            if (iblEnabled) {
                include(IBL(0, iblBinding))
            }
            val spotShadowsEnabled = spotShadowCount > 0
            if (spotShadowsEnabled) {
                include(SpotShadows(0, if (iblEnabled) iblBinding + 5 else iblBinding, spotShadowCount))
            }
            include(CommonShaderBlocks.ColorConversionFunctions())
            if (occlusionCutout) {
                include(CommonShaderBlocks.OcclusionCutoutFunctions())
            }

            fragment {
                main(input, output) {
                    """
                        %surface%
                        let surface = GetSurfaceInfo(input);
                        ${if (occlusionCutout) "occlusion_cutout(input.position, input.world_pos);" else ""}
    
                        // reflectance equation
                        var Lo = vec3(0.0, 0.0, 0.0);
    
                        %global_lights%
                        // Process the directional light if one is present
                        if (global_lights.dir_intensity > 0.0 && dot(surface.normal, global_lights.dir_direction) > 0.0) {
                          var light : PunctualLight;
                          light.lightType = LightType_Directional;
                          light.pointToLight = global_lights.dir_direction;
                          light.color = global_lights.dir_color;
                          light.intensity = global_lights.dir_intensity;
    
                          ${if (shadowsEnabled) "let lightVis = dirLightVisibility(input.world_pos, surface.normal);" else "let lightVis = 1.0;"}
    
                          // calculate per-light radiance and add to outgoing radiance Lo
                          Lo = Lo + lightRadiance(light, surface) * lightVis;
                        }
    
                        // Process each other light in the scene.
                        let clusterIndex = get_cluster_index(input.position);
                        let lightOffset  = clusterLights.lights[clusterIndex].offset;
                        let lightCount   = clusterLights.lights[clusterIndex].count;
    
                        %point_lights%
                        for (var lightIndex = 0u; lightIndex < lightCount; lightIndex = lightIndex + 1u) {
                          let i = clusterLights.indices[lightOffset + lightIndex];
                          let light_data = global_lights.lights[i];
    
                          var light : PunctualLight;
                          light.lightType = select(LightType_Point, LightType_Spot, light_data.spot_scale > 0.0);
                          light.pointToLight = light_data.position - input.world_pos;
                          light.range = light_data.range;
                          light.color = light_data.color;
                          light.intensity = light_data.intensity;
    
                          var lightVis = spotAttenuation(light_data.direction, light_data.spot_scale, light_data.spot_offset, light.pointToLight);
                          if (light_data.bounded > 0.0 && (any(input.world_pos < light_data.bounds_min) || any(input.world_pos > light_data.bounds_max))) { lightVis = 0.0; }
                          ${if (spotShadowsEnabled) "if (light_data.shadow_index >= 0 && lightVis > 0.0 && dot(surface.normal, light.pointToLight) > 0.0) { lightVis = lightVis * spotLightVisibility(light_data.shadow_index, input.world_pos, surface.normal, light.pointToLight); }" else ""}
    
                          // calculate per-light radiance and add to outgoing radiance Lo
                          if (lightVis > 0.0) {
                            Lo = Lo + lightRadiance(light, surface) * lightVis;
                          }
                        }
    
                        %ambient%
                        let ambient = global_lights.ambient * surface.albedo * surface.ao${if (iblEnabled) " + iblAmbient(surface)" else ""};
                        %color%
                        let color = ${if (gammaCorrect) "linear_to_sRGB(Lo + ambient + surface.emissive)" else "Lo + ambient + surface.emissive"};
    
                        var out : FragmentOutput;
                        out.color = vec4(color, surface.base_color.a); // vec4(surface.normal * 0.5 + 0.5, 1.0);
                        ${if (bloomEnabled) "out.emissive = vec4(surface.emissive, surface.base_color.a);" else ""}
                        %output%
                        return out;
                    """
                        .trimIndent()
                }
            }
        }
    }

    object Cluster {

        fun ClusterBoundsComputeShader(
            workGroupSizeX: Int = DEFAULT_WORK_GROUP_SIZE_X,
            workGroupSizeY: Int = DEFAULT_WORK_GROUP_SIZE_Y,
            workGroupSizeZ: Int = DEFAULT_WORK_GROUP_SIZE_Z,
            tileCountX: Int = CommonSubShaderFunctions.DEFAULT_TILE_COUNT_X,
            tileCountY: Int = CommonSubShaderFunctions.DEFAULT_TILE_COUNT_Y,
            tileCountZ: Int = CommonSubShaderFunctions.DEFAULT_TILE_COUNT_Z,
        ) = shader {
            include(Camera(0, 0))
            include(
                ClusterBounds(
                    1,
                    0,
                    tileCountX,
                    tileCountY,
                    tileCountZ,
                    access = MemoryAccessMode.READ_WRITE,
                )
            )
            compute {
                include("cluster bounds functions and consts") {
                    body {
                        """
                          fn lineIntersectionToZPlane(a : vec3f, b : vec3f, zDistance : f32) -> vec3f {
                            let normal = vec3(0.0, 0.0, 1.0); // plane normal
                            let direction =  b - a;
                            // intersection length for line and plane
                            let t = (zDistance - dot(normal, a)) / dot(normal, direction);
                            // xyz position of point along the line
                            return a + t * direction;
                          }
                
                          fn clipToView(clip : vec4f) -> vec4f {
                            let view = camera.inverse_projection * clip;
                            return view / view.w;
                          }
                
                          fn screenToView(screen : vec4f) -> vec4f {
                            let texCoord = screen.xy / camera.output_size.xy;
                            let clip = vec4(vec2(texCoord.x, 1.0 - texCoord.y) * 2.0 - 1.0, screen.z, screen.w);
                            return clipToView(clip);
                          }
                
                          const tileCount = vec3(${tileCountX}u, ${tileCountY}u, ${tileCountZ}u);
                          const eyePos = vec3(0.0);
                        """
                            .trimIndent()
                    }
                }
                main(workGroupSizeX, workGroupSizeY, workGroupSizeZ) {
                    """
                        let tileIndex: u32 = global_id.x +
                                              global_id.y * tileCount.x +
                                              global_id.z * tileCount.x * tileCount.y;
            
                        let tileSize = vec2(camera.output_size.x / f32(tileCount.x),
                                            camera.output_size.y / f32(tileCount.y));
            
                        let maxPoint_sS = vec4(vec2(f32(global_id.x + 1u), f32(global_id.y + 1u)) * tileSize, 0.0, 1.0);
                        let minPoint_sS = vec4(vec2(f32(global_id.x), f32(global_id.y)) * tileSize, 0.0, 1.0);
            
                        let maxPoint_vS = screenToView(maxPoint_sS).xyz;
                        let minPoint_vS = screenToView(minPoint_sS).xyz;
            
                        let tileNear: f32 = -camera.z_near * pow(camera.z_far / camera.z_near, f32(global_id.z) / f32(tileCount.z));
                        let tileFar: f32 = -camera.z_near * pow(camera.z_far / camera.z_near, f32(global_id.z + 1u) / f32(tileCount.z));
            
                        let minPointNear = lineIntersectionToZPlane(eyePos, minPoint_vS, tileNear);
                        let minPointFar = lineIntersectionToZPlane(eyePos, minPoint_vS, tileFar);
                        let maxPointNear = lineIntersectionToZPlane(eyePos, maxPoint_vS, tileNear);
                        let maxPointFar = lineIntersectionToZPlane(eyePos, maxPoint_vS, tileFar);
            
                        clusters.bounds[tileIndex].minAABB = min(min(minPointNear, minPointFar),min(maxPointNear, maxPointFar));
                        clusters.bounds[tileIndex].maxAABB = max(max(minPointNear, minPointFar),max(maxPointNear, maxPointFar));
                    """
                        .trimIndent()
                }
            }
        }

        fun ClusterLightsComputeShader(
            workGroupSizeX: Int = DEFAULT_WORK_GROUP_SIZE_X,
            workGroupSizeY: Int = DEFAULT_WORK_GROUP_SIZE_Y,
            workGroupSizeZ: Int = DEFAULT_WORK_GROUP_SIZE_Z,
            tileCountX: Int = CommonSubShaderFunctions.DEFAULT_TILE_COUNT_X,
            tileCountY: Int = CommonSubShaderFunctions.DEFAULT_TILE_COUNT_Y,
            tileCountZ: Int = CommonSubShaderFunctions.DEFAULT_TILE_COUNT_Z,
            maxLightsPerCluster: Int = DEFAULT_MAX_LIGHTS_PER_CLUSTER,
        ) = shader {
            val totalTiles = tileCountX * tileCountY * tileCountZ
            val maxClusteredLights = totalTiles * 64
            val clusterLightGroupStruct = ClusterLightGroupStruct(totalTiles, true)
            include(CameraStruct)
            include(ClusterBoundsStruct)
            include(ClustersStruct(totalTiles))
            include(ClusterLightsStruct)
            include(clusterLightGroupStruct)
            include(LightStruct)
            include(GlobalLightsStruct)
            bindGroup(0, BindingUsage.CLUSTER_LIGHTS) {
                bind(0, "camera", CameraStruct, ShaderBindingType.Uniform)
                bind(
                    1,
                    "clusters",
                    ClustersStruct(totalTiles),
                    ShaderBindingType.Storage(MemoryAccessMode.READ),
                )
                bind(
                    2,
                    "clusterLights",
                    clusterLightGroupStruct,
                    ShaderBindingType.Storage(MemoryAccessMode.READ_WRITE),
                )
                bind(
                    3,
                    "global_lights",
                    GlobalLightsStruct,
                    ShaderBindingType.Storage(MemoryAccessMode.READ),
                )
            }
            include(TileFunctions())
            include("Cluster Lights Functions") {
                body {
                    """
                     fn sqDistPointAABB(p : vec3f, minAABB : vec3f, maxAABB : vec3f) -> f32 {
                         let closest_point = clamp(p, minAABB, maxAABB);
                         var dist_sq = dot(closest_point - p, closest_point - p);
                         
                         return dist_sq;
                     }
                    """
                        .trimIndent()
                }
            }
            compute {
                main(workGroupSizeX, workGroupSizeY, workGroupSizeZ) {
                    """
                     let tileIndex = global_id.x +
                                     global_id.y * tile_count.x +
                                     global_id.z * tile_count.x * tile_count.y;
                    
                     // TODO: Look into improving threading using local invocation groups?
                     var clusterLightCount = 0u;
                     var clusterLightIndices : array<u32, ${maxLightsPerCluster}>;
                     for (var i = 0u; i < global_lights.light_count; i = i + 1u) {
                       let range = global_lights.lights[i].range;
                       // Lights without an explicit range affect every cluster, but this is a poor way to handle that.
                       var lightInCluster : bool = range <= 0.0;
                    
                       if (!lightInCluster) {
                         // sphere aabb test
                         let lightViewPos = camera.view * vec4(global_lights.lights[i].position, 1.0);
                         let sqDist = sqDistPointAABB(lightViewPos.xyz, clusters.bounds[tileIndex].minAABB, clusters.bounds[tileIndex].maxAABB);
                         lightInCluster = sqDist <= (range * range);
                       }
                    
                       if (lightInCluster) {
                         // Light affects this cluster. Add it to the list.
                         clusterLightIndices[clusterLightCount] = i;
                         clusterLightCount = clusterLightCount + 1u;
                       }
                    
                       if (clusterLightCount == ${maxLightsPerCluster}u) {
                         break;
                       }
                     }
                    
                     // TODO: Stick a barrier here and track cluster lights with an offset into a global light list
                     let lightCount = clusterLightCount;
                     var offset = atomicAdd(&clusterLights.offset, lightCount);
                    
                     if (offset >= ${maxClusteredLights}u) {
                         return;
                     }
                    
                     for(var i = 0u; i < clusterLightCount; i = i + 1u) {
                       clusterLights.indices[offset + i] = clusterLightIndices[i];
                     }
                     clusterLights.lights[tileIndex].offset = offset;
                     clusterLights.lights[tileIndex].count = clusterLightCount;
                """
                        .trimIndent()
                }
            }
        }

        const val DEFAULT_WORK_GROUP_SIZE_X = 4
        const val DEFAULT_WORK_GROUP_SIZE_Y = 2
        const val DEFAULT_WORK_GROUP_SIZE_Z = 4
        const val DEFAULT_MAX_LIGHTS_PER_CLUSTER = 256
    }
}
