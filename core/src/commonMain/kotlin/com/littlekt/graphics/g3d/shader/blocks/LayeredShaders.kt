package com.littlekt.graphics.g3d.shader.blocks

import com.littlekt.graphics.VertexAttrUsage
import com.littlekt.graphics.VertexAttribute
import com.littlekt.graphics.g3d.material.LayeredMaterial
import com.littlekt.graphics.g3d.material.LayeredMaterial.ControlMapping
import com.littlekt.graphics.g3d.material.LayeredMaterial.Mapping
import com.littlekt.graphics.g3d.material.LayeredMaterial.WeightSource
import com.littlekt.graphics.shader.builder.*
import com.littlekt.graphics.util.BindingUsage

/**
 * The shader blocks of a [LayeredMaterial]. The surface is lit by [Standard.PBR.FragmentShader].
 *
 * @author Colton Daily
 * @date 12/2/2026
 */
object LayeredShaders {
    private const val LAYERS = LayeredMaterial.MAX_LAYERS

    val MaterialStruct =
        shaderStruct("LayeredMaterial") {
            mapOf(
                "layer_tint" to
                    ShaderStructParameterType.array(ShaderStructParameterType.WgslType.vec4f, LAYERS),
                "layer_params" to
                    ShaderStructParameterType.array(ShaderStructParameterType.WgslType.vec4f, LAYERS),
                "layer_params2" to
                    ShaderStructParameterType.array(ShaderStructParameterType.WgslType.vec4f, LAYERS),
                "layer_height_base" to
                    ShaderStructParameterType.array(ShaderStructParameterType.WgslType.vec4f, LAYERS),
                "layer_height_orm" to
                    ShaderStructParameterType.array(ShaderStructParameterType.WgslType.vec4f, LAYERS),
                "control" to ShaderStructParameterType.WgslType.vec4f,
                "blend" to ShaderStructParameterType.WgslType.vec4f,
            )
        }

    /**
     * The material bind group of a [LayeredMaterial] with the given [features].
     *
     * @param group the bind group index.
     * @param features the [LayeredMaterial.Features] that decide which textures are bound.
     */
    fun Material(group: Int, features: LayeredMaterial.Features) =
        shaderBlock("LayeredMaterial") {
            include(MaterialStruct)
            bindGroup(group, BindingUsage.MATERIAL) {
                bind(0, "material", MaterialStruct, ShaderBindingType.Uniform)
                bindSampler(1, "layer_sampler")
                if (features.usesControlTexture) {
                    bindTexture2d(2, "control_texture")
                    bindSampler(3, "control_sampler")
                }
                for (i in 0 until features.layerCount) {
                    if (features.hasBaseColor(i)) {
                        bindTexture2d(LayeredMaterial.baseColorBinding(i), baseColorTexture(i))
                    }
                    if (features.hasNormal(i)) {
                        bindTexture2d(LayeredMaterial.normalBinding(i), normalTexture(i))
                    }
                    if (features.hasOrm(i)) {
                        bindTexture2d(LayeredMaterial.ormBinding(i), ormTexture(i))
                    }
                }
            }
        }

    /** The helper functions shared by every [LayeredMaterial] shader. */
    fun Functions() =
        shaderBlock("LayeredFunctions") {
            body {
                """
                struct LayerSample {
                  base : vec4f,
                  normal : vec3f,
                  orm : vec4f,
                };

                struct TileVariation {
                  offset_a : vec2f,
                  offset_b : vec2f,
                  blend : f32,
                };

                fn layered_hash(p : vec2f) -> f32 {
                  let q = bitcast<vec2u>(vec2i(floor(p)));
                  var h = (q.x * 1597334677u) ^ (q.y * 3812015801u);
                  h = (h ^ (h >> 16u)) * 2246822519u;
                  h = h ^ (h >> 13u);
                  return f32(h >> 8u) * (1.0 / 16777215.0);
                }

                fn layered_value_noise(p : vec2f) -> f32 {
                  let i = floor(p);
                  let f = fract(p);
                  let u = f * f * (3.0 - 2.0 * f);
                  let a = layered_hash(i);
                  let b = layered_hash(i + vec2f(1.0, 0.0));
                  let c = layered_hash(i + vec2f(0.0, 1.0));
                  let d = layered_hash(i + vec2f(1.0, 1.0));
                  return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
                }

                fn layered_macro_noise(p : vec2f) -> f32 {
                  return layered_value_noise(p) * 0.5 +
                         layered_value_noise(p * 2.03 + vec2f(17.0, 31.0)) * 0.3 +
                         layered_value_noise(p * 4.01 + vec2f(-23.0, 11.0)) * 0.2;
                }

                fn layered_tile_variation(uv : vec2f, strength : f32) -> TileVariation {
                  let l = layered_value_noise(uv * 0.25) * 8.0;
                  let index = floor(l);
                  var variation : TileVariation;
                  variation.offset_a = sin(vec2f(3.0, 7.0) * index) * strength;
                  variation.offset_b = sin(vec2f(3.0, 7.0) * (index + 1.0)) * strength;
                  variation.blend = l - index;
                  return variation;
                }

                fn layered_tile_blend(variation : TileVariation, a : vec4f, b : vec4f) -> f32 {
                  return smoothstep(0.3, 0.7, variation.blend - dot(a - b, vec4f(0.1, 0.1, 0.1, 0.5)));
                }

                fn layered_unpack_normal(rgb : vec3f, strength : f32) -> vec3f {
                  let n = rgb * 2.0 - 1.0;
                  return vec3f(n.xy * strength, n.z);
                }

                fn layered_whiteout(tn : vec3f, n : vec3f, t : vec3f, b : vec3f, a : vec3f) -> vec3f {
                  return t * (tn.x + dot(n, t)) + b * (tn.y + dot(n, b)) + a * (abs(tn.z) * dot(n, a));
                }

                fn layered_axis_sign(v : f32) -> f32 {
                  return select(-1.0, 1.0, v >= 0.0);
                }

                fn layered_triplanar_weights(n : vec3f, sharpness : f32) -> vec3f {
                  let w = pow(abs(n), vec3f(max(sharpness, 1.0)));
                  let normalized = w / max(dot(w, vec3f(1.0)), 0.0001);
                  let cut = select(normalized, vec3f(0.0), normalized < vec3f(0.02));
                  return cut / max(dot(cut, vec3f(1.0)), 0.0001);
                }

                fn layered_blend_weights(raw : vec4f, heights : vec4f, sharpness : f32) -> vec4f {
                  let r = max(raw, vec4f(0.0));
                  let total = dot(r, vec4f(1.0));
                  let w = select(vec4f(1.0, 0.0, 0.0, 0.0), r / max(total, 0.0001), total > 0.0001);
                  let h = w * max(heights + 1.0, vec4f(0.0));
                  let m = max(max(h.x, h.y), max(h.z, h.w));
                  let transition = max(1.0 - clamp(sharpness, 0.0, 1.0), 0.001);
                  let b = max(h - vec4f(m - transition), vec4f(0.0)) * w;
                  return b / max(dot(b, vec4f(1.0)), 0.000001);
                }
                """
                    .trimIndent()
            }
        }

    /**
     * The functions that sample the textures of each layer, `fn sample_layer{index}(uv : vec2f,
     * ddx : vec2f, ddy : vec2f) -> LayerSample`.
     *
     * @param features the [LayeredMaterial.Features] that decide which textures are sampled.
     */
    fun LayerSampling(features: LayeredMaterial.Features) =
        shaderBlock("LayeredSampling") {
            include(Functions())
            body { (0 until features.layerCount).joinToString("\n\n") { layerSampleFn(it, features) } }
        }

    /**
     * The surface block of a [LayeredMaterial] that declares `fn GetSurfaceInfo(input :
     * VertexOutput) -> SurfaceInfo` for [Standard.PBR.FragmentShader].
     *
     * @param attributes the vertex attributes of the mesh being rendered.
     * @param features the [LayeredMaterial.Features] of the material.
     */
    fun SurfaceInfo(attributes: List<VertexAttribute>, features: LayeredMaterial.Features) =
        shaderBlock("LayeredSurfaceInfo") {
            include(Standard.PBR.SurfaceInfoStruct)
            include(LayerSampling(features))
            body { surfaceInfoFn(attributes, features) }
        }

    private fun baseColorTexture(index: Int) = "layer${index}_base_color_texture"

    private fun normalTexture(index: Int) = "layer${index}_normal_texture"

    private fun ormTexture(index: Int) = "layer${index}_orm_texture"

    private fun sampleExpr(texture: String, uv: String) =
        "textureSampleGrad($texture, layer_sampler, $uv, ddx, ddy)"

    private fun layerSampleFn(i: Int, features: LayeredMaterial.Features): String {
        val base = features.hasBaseColor(i)
        val normal = features.hasNormal(i)
        val orm = features.hasOrm(i)
        val strength = "material.layer_params[$i].y"
        return buildString {
            appendLine("fn sample_layer$i(uv : vec2f, ddx : vec2f, ddy : vec2f) -> LayerSample {")
            appendLine("var s : LayerSample;")
            if (features.hasAntiTiling(i)) {
                appendLine("let variation = layered_tile_variation(uv, material.layer_params2[$i].w);")
                appendLine("let uv_a = uv + variation.offset_a;")
                appendLine("let uv_b = uv + variation.offset_b;")
                if (base) {
                    appendLine("let base_a = ${sampleExpr(baseColorTexture(i), "uv_a")};")
                    appendLine("let base_b = ${sampleExpr(baseColorTexture(i), "uv_b")};")
                    appendLine("let t = layered_tile_blend(variation, base_a, base_b);")
                    appendLine("s.base = mix(base_a, base_b, t);")
                } else {
                    appendLine("let t = smoothstep(0.3, 0.7, variation.blend);")
                    appendLine("s.base = vec4f(1.0);")
                }
                if (normal) {
                    appendLine(
                        "s.normal = layered_unpack_normal(mix(${sampleExpr(normalTexture(i), "uv_a")}.rgb, ${sampleExpr(normalTexture(i), "uv_b")}.rgb, t), $strength);"
                    )
                } else {
                    appendLine("s.normal = vec3f(0.0, 0.0, 1.0);")
                }
                if (orm) {
                    appendLine(
                        "s.orm = mix(${sampleExpr(ormTexture(i), "uv_a")}, ${sampleExpr(ormTexture(i), "uv_b")}, t);"
                    )
                } else {
                    appendLine("s.orm = vec4f(1.0);")
                }
            } else {
                appendLine(
                    if (base) "s.base = ${sampleExpr(baseColorTexture(i), "uv")};"
                    else "s.base = vec4f(1.0);"
                )
                appendLine(
                    if (normal) {
                        "s.normal = layered_unpack_normal(${sampleExpr(normalTexture(i), "uv")}.rgb, $strength);"
                    } else {
                        "s.normal = vec3f(0.0, 0.0, 1.0);"
                    }
                )
                appendLine(
                    if (orm) "s.orm = ${sampleExpr(ormTexture(i), "uv")};" else "s.orm = vec4f(1.0);"
                )
            }
            appendLine("return s;")
            append("}")
        }
    }

    private fun surfaceInfoFn(
        attributes: List<VertexAttribute>,
        features: LayeredMaterial.Features,
    ): String {
        val tangents = attributes.any { it.usage == VertexAttrUsage.TANGENT }
        val count = features.layerCount
        return buildString {
            appendLine("fn GetSurfaceInfo(input : VertexOutput) -> SurfaceInfo {")
            appendLine("var surface : SurfaceInfo;")
            appendLine("surface.v = normalize(input.view);")
            appendLine("let n = normalize(input.normal);")
            appendLine("let world_pos = input.world_pos;")
            when (features.weightSource) {
                WeightSource.CONTROL_TEXTURE -> {
                    val controlUv =
                        when (features.controlMapping) {
                            ControlMapping.UV -> "input.uv"
                            ControlMapping.UV2 -> "input.uv2"
                            ControlMapping.WORLD_XZ ->
                                "(world_pos.xz - material.control.zw) * material.control.xy"
                        }
                    appendLine(
                        "let raw_weights = textureSample(control_texture, control_sampler, $controlUv);"
                    )
                    appendLine("let vertex_tint = input.color.rgb;")
                }
                WeightSource.VERTEX_COLOR -> {
                    appendLine("let raw_weights = input.color;")
                    appendLine("let vertex_tint = vec3f(1.0);")
                }
            }
            when (features.mapping) {
                Mapping.UV -> {
                    appendLine("let uv = input.uv;")
                    appendLine("let uv_ddx = dpdx(uv);")
                    appendLine("let uv_ddy = dpdy(uv);")
                    if (tangents) {
                        appendLine("let tbn = mat3x3(input.tangent, input.bitangent, input.normal);")
                    }
                }
                Mapping.WORLD_XZ -> {
                    appendLine("let sy = layered_axis_sign(n.y);")
                    appendLine("let uv = vec2f(world_pos.x, sy * world_pos.z);")
                    appendLine("let uv_ddx = dpdx(uv);")
                    appendLine("let uv_ddy = dpdy(uv);")
                    appendLine("let ty = vec3f(1.0, 0.0, 0.0);")
                    appendLine("let by = vec3f(0.0, 0.0, sy);")
                    appendLine("let ay = vec3f(0.0, sy, 0.0);")
                }
                Mapping.TRIPLANAR -> {
                    appendLine("let tw = layered_triplanar_weights(n, material.blend.y);")
                    appendLine("let sx = layered_axis_sign(n.x);")
                    appendLine("let sy = layered_axis_sign(n.y);")
                    appendLine("let sz = layered_axis_sign(n.z);")
                    appendLine("let uvx = vec2f(-sx * world_pos.z, -world_pos.y);")
                    appendLine("let uvy = vec2f(world_pos.x, sy * world_pos.z);")
                    appendLine("let uvz = vec2f(sz * world_pos.x, -world_pos.y);")
                    appendLine("let uvx_ddx = dpdx(uvx);")
                    appendLine("let uvx_ddy = dpdy(uvx);")
                    appendLine("let uvy_ddx = dpdx(uvy);")
                    appendLine("let uvy_ddy = dpdy(uvy);")
                    appendLine("let uvz_ddx = dpdx(uvz);")
                    appendLine("let uvz_ddy = dpdy(uvz);")
                    appendLine("let tx = vec3f(0.0, 0.0, -sx);")
                    appendLine("let bx = vec3f(0.0, -1.0, 0.0);")
                    appendLine("let ax = vec3f(sx, 0.0, 0.0);")
                    appendLine("let ty = vec3f(1.0, 0.0, 0.0);")
                    appendLine("let by = vec3f(0.0, 0.0, sy);")
                    appendLine("let ay = vec3f(0.0, sy, 0.0);")
                    appendLine("let tz = vec3f(sz, 0.0, 0.0);")
                    appendLine("let bz = vec3f(0.0, -1.0, 0.0);")
                    appendLine("let az = vec3f(0.0, 0.0, sz);")
                }
            }
            val total = (0 until count).joinToString(" + ") { "max(raw_weights.${"xyzw"[it]}, 0.0)" }
            appendLine("let no_weights = $total <= 0.0001;")
            for (i in 0 until count) {
                appendLayer(i, features, tangents)
            }
            val heights =
                (0 until LAYERS).joinToString(", ") { if (it < count) "height$it" else "0.0" }
            val mask =
                (0 until LAYERS).joinToString(", ") { if (it < count) "1.0" else "0.0" }
            appendLine("let heights = vec4f($heights);")
            appendLine(
                "let w = layered_blend_weights(raw_weights * vec4f($mask), heights, material.blend.x);"
            )
            val components = listOf("x", "y", "z", "w")
            val sum = { term: (Int) -> String ->
                (0 until count).joinToString(" + ") { "${term(it)} * w.${components[it]}" }
            }
            appendLine("let base = ${sum { "layer${it}_base * material.layer_tint[$it]" }};")
            appendLine("let orm = ${sum { "layer${it}_surface" }};")
            appendLine("surface.normal = normalize(${sum { "layer${it}_normal" }});")
            appendLine(
                "let macro_uv = (world_pos.xz + world_pos.y * vec2f(0.71, 0.37)) * material.blend.w;"
            )
            appendLine(
                "let macro_factor = max(1.0 + (layered_macro_noise(macro_uv) - 0.5) * 2.0 * material.blend.z, 0.0);"
            )
            appendLine("surface.base_color = vec4f(base.rgb * macro_factor * vertex_tint, 1.0);")
            appendLine("surface.albedo = surface.base_color.rgb * input.instance_color.rgb;")
            appendLine("surface.ao = orm.x;")
            appendLine("surface.roughness = orm.y;")
            appendLine("surface.metallic = orm.z;")
            appendLine("let dielectric_spec = vec3(0.04);")
            appendLine("surface.f0 = mix(dielectric_spec, surface.albedo, vec3(surface.metallic));")
            appendLine("surface.emissive = vec3f(0.0);")
            appendLine("return surface;")
            append("}")
        }
    }

    private fun StringBuilder.appendLayer(
        i: Int,
        features: LayeredMaterial.Features,
        tangents: Boolean,
    ) {
        val tiling = "material.layer_params[$i].x"
        val used = "raw_weights.${"xyzw"[i]} > 0.0" + if (i == 0) " || no_weights" else ""
        val unused = "LayerSample(vec4f(0.0), vec3f(0.0, 0.0, 1.0), vec4f(0.0))"
        appendLine("let used$i = $used;")
        when (features.mapping) {
            Mapping.UV -> {
                appendLine("var l$i = $unused;")
                appendLine(
                    "if (used$i) { l$i = sample_layer$i(uv * $tiling, uv_ddx * $tiling, uv_ddy * $tiling); }"
                )
                appendLine("let layer${i}_base = l$i.base;")
                appendLine("let layer${i}_orm = l$i.orm;")
                appendLine(
                    if (tangents) "let layer${i}_normal = normalize(tbn * l$i.normal);"
                    else "let layer${i}_normal = n;"
                )
            }
            Mapping.WORLD_XZ -> {
                appendLine("var l$i = $unused;")
                appendLine(
                    "if (used$i) { l$i = sample_layer$i(uv * $tiling, uv_ddx * $tiling, uv_ddy * $tiling); }"
                )
                appendLine("let layer${i}_base = l$i.base;")
                appendLine("let layer${i}_orm = l$i.orm;")
                appendLine("let layer${i}_normal = layered_whiteout(l$i.normal, n, ty, by, ay);")
            }
            Mapping.TRIPLANAR -> {
                for (axis in listOf("x", "y", "z")) {
                    appendLine("var l${i}$axis : LayerSample;")
                    appendLine("if (used$i && tw.$axis > 0.0) {")
                    appendLine(
                        "l${i}$axis = sample_layer$i(uv$axis * $tiling, uv${axis}_ddx * $tiling, uv${axis}_ddy * $tiling);"
                    )
                    appendLine("}")
                }
                appendLine(
                    "let layer${i}_base = l${i}x.base * tw.x + l${i}y.base * tw.y + l${i}z.base * tw.z;"
                )
                appendLine(
                    "let layer${i}_orm = l${i}x.orm * tw.x + l${i}y.orm * tw.y + l${i}z.orm * tw.z;"
                )
                appendLine(
                    "let layer${i}_normal = layered_whiteout(l${i}x.normal, n, tx, bx, ax) * tw.x + " +
                        "layered_whiteout(l${i}y.normal, n, ty, by, ay) * tw.y + " +
                        "layered_whiteout(l${i}z.normal, n, tz, bz, az) * tw.z;"
                )
            }
        }
        appendLine(
            "let height$i = (dot(layer${i}_base, material.layer_height_base[$i]) + " +
                "dot(layer${i}_orm, material.layer_height_orm[$i])) * material.layer_params2[$i].y + " +
                "material.layer_params2[$i].z;"
        )
        appendLine(
            "let layer${i}_surface = vec3f(mix(1.0, layer${i}_orm.r, material.layer_params2[$i].x), " +
                "material.layer_params[$i].z * layer${i}_orm.g, material.layer_params[$i].w * layer${i}_orm.b);"
        )
    }
}
