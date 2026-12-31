package com.littlekt.graphics.g3d.material

import com.littlekt.file.FloatBuffer
import com.littlekt.graphics.Color
import com.littlekt.graphics.Texture
import com.littlekt.graphics.VertexAttrUsage
import com.littlekt.graphics.VertexAttribute
import com.littlekt.graphics.g3d.material.LayeredMaterial.ControlMapping
import com.littlekt.graphics.g3d.material.LayeredMaterial.Features
import com.littlekt.graphics.g3d.material.LayeredMaterial.HeightSource
import com.littlekt.graphics.g3d.material.LayeredMaterial.Layer
import com.littlekt.graphics.g3d.material.LayeredMaterial.Mapping
import com.littlekt.graphics.g3d.material.LayeredMaterial.WeightSource
import com.littlekt.graphics.g3d.shader.blocks.LayeredShaders
import com.littlekt.graphics.g3d.shader.blocks.Standard
import com.littlekt.graphics.g3d.util.LayeredMaterialPipelineProvider
import com.littlekt.graphics.webgpu.Extent3D
import com.littlekt.graphics.webgpu.Sampler
import com.littlekt.graphics.webgpu.SamplerDescriptor
import com.littlekt.graphics.webgpu.TextureDescriptor
import com.littlekt.graphics.webgpu.TextureView
import com.littlekt.graphics.webgpu.TextureViewDescriptor
import com.littlekt.graphics.webgpu.VertexFormat
import com.littlekt.graphics.webgpu.WebGPUTexture
import com.littlekt.math.MutableVec2f
import com.littlekt.math.MutableVec4f
import com.littlekt.math.Vec4f
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class LayeredMaterialTests {

    private class FakeTexture(override val id: Int) : Texture {
        override val size: Extent3D = Extent3D(1, 1, 1)
        override var textureDescriptor: TextureDescriptor
            get() = error("No GPU")
            set(_) = Unit

        override val gpuTexture: WebGPUTexture
            get() = error("No GPU")

        override var textureViewDescriptor: TextureViewDescriptor? = null
        override val view: TextureView
            get() = error("No GPU")

        override var samplerDescriptor: SamplerDescriptor
            get() = error("No GPU")
            set(_) = Unit

        override val sampler: Sampler
            get() = error("No GPU")

        override fun writeDataToBuffer() = Unit

        override fun release() = Unit
    }

    private fun fullLayer(antiTiling: Boolean = false) =
        Layer(FakeTexture(1), FakeTexture(2), FakeTexture(3), antiTiling = antiTiling)

    private fun features(
        layers: List<Layer>,
        weightSource: WeightSource = WeightSource.CONTROL_TEXTURE,
        controlMapping: ControlMapping = ControlMapping.UV,
        mapping: Mapping = Mapping.UV,
    ) = Features.of(layers, weightSource, controlMapping, mapping)

    private val layout =
        listOf(
            VertexAttribute(VertexFormat.FLOAT32x3, 0, 0, VertexAttrUsage.POSITION),
            VertexAttribute(VertexFormat.FLOAT32x4, 12, 1, VertexAttrUsage.COLOR),
            VertexAttribute(VertexFormat.FLOAT32x3, 28, 2, VertexAttrUsage.NORMAL),
            VertexAttribute(VertexFormat.FLOAT32x2, 40, 3, VertexAttrUsage.UV),
        )

    private fun fragmentSrc(features: Features): String =
        Standard.PBR.FragmentShader(
                layout,
                shadowsEnabled = true,
                materialBlock = LayeredShaders.Material(2, features),
                surfaceInfoBlock = LayeredShaders.SurfaceInfo(layout, features),
            )
            .src

    @Test
    fun test_features_masks_only_set_textures() {
        val result =
            features(
                listOf(
                    fullLayer(antiTiling = true),
                    Layer(baseColorTexture = FakeTexture(4)),
                    Layer(normalTexture = FakeTexture(5)),
                )
            )
        assertEquals(3, result.layerCount)
        assertEquals(0b011, result.baseColorMask)
        assertEquals(0b101, result.normalMask)
        assertEquals(0b001, result.ormMask)
        assertEquals(0b001, result.antiTilingMask)
        assertEquals(1 + 2 + 2 + 1, result.sampledTextureCount)
    }

    @Test
    fun test_four_full_layers_fit_bind_group() {
        val layers = List(4) { fullLayer() }
        assertEquals(13, features(layers).sampledTextureCount)
        assertEquals(12, features(layers, WeightSource.VERTEX_COLOR).sampledTextureCount)
    }

    @Test
    fun test_key_changes_with_pipeline_features() {
        val layers = listOf(fullLayer(), fullLayer())
        val base = features(layers).key
        assertEquals(base, features(listOf(fullLayer(), fullLayer())).key)
        assertNotEquals(base, features(layers, mapping = Mapping.TRIPLANAR).key)
        assertNotEquals(base, features(layers, mapping = Mapping.WORLD_XZ).key)
        assertNotEquals(base, features(layers, WeightSource.VERTEX_COLOR).key)
        assertNotEquals(base, features(layers, controlMapping = ControlMapping.WORLD_XZ).key)
        assertNotEquals(base, features(listOf(fullLayer())).key)
        assertNotEquals(base, features(listOf(fullLayer(antiTiling = true), fullLayer())).key)
        assertNotEquals(base, features(listOf(fullLayer(), Layer(FakeTexture(9)))).key)
    }

    @Test
    fun test_environment_texture_count() {
        assertEquals(
            0,
            LayeredMaterialPipelineProvider.environmentTextureCount(false, false, false),
        )
        assertEquals(5, LayeredMaterialPipelineProvider.environmentTextureCount(true, true, true))
    }

    @Test
    fun test_shader_binds_only_set_textures() {
        val src =
            fragmentSrc(
                features(listOf(fullLayer(), Layer(baseColorTexture = FakeTexture(4))))
            )
        assertTrue(src.contains("@group(2) @binding(1) var layer_sampler: sampler;"))
        assertTrue(src.contains("@group(2) @binding(2) var control_texture: texture_2d<f32>;"))
        assertTrue(src.contains("var layer0_base_color_texture"))
        assertTrue(src.contains("var layer0_normal_texture"))
        assertTrue(src.contains("var layer0_orm_texture"))
        assertTrue(src.contains("var layer1_base_color_texture"))
        assertFalse(src.contains("var layer1_normal_texture"))
        assertFalse(src.contains("var layer1_orm_texture"))
        assertFalse(src.contains("var base_color_texture"))
        assertFalse(src.contains("fn sample_layer2"))
    }

    @Test
    fun test_shader_generates_each_mapping() {
        val layers = listOf(fullLayer(antiTiling = true), fullLayer(), Layer(), Layer())
        for (mapping in Mapping.entries) {
            for (weightSource in WeightSource.entries) {
                for (controlMapping in ControlMapping.entries) {
                    val src = fragmentSrc(features(layers, weightSource, controlMapping, mapping))
                    assertEquals(1, Regex("fn GetSurfaceInfo").findAll(src).count())
                    assertEquals(1, Regex("fn lightRadiance").findAll(src).count())
                    assertTrue(src.contains("fn sample_layer3"))
                    assertFalse(Regex("%[^%\n]+%").containsMatchIn(src), src)
                    assertEquals(
                        weightSource == WeightSource.CONTROL_TEXTURE,
                        src.contains("control_texture"),
                    )
                    assertEquals(mapping == Mapping.TRIPLANAR, src.contains("let tw ="))
                }
            }
        }
    }

    @Test
    fun test_shader_samples_only_layers_with_weight() {
        for (mapping in Mapping.entries) {
            val src = fragmentSrc(features(listOf(fullLayer(), fullLayer()), mapping = mapping))
            assertTrue(src.contains("let used0 = raw_weights.x > 0.0 || no_weights;"))
            assertTrue(src.contains("let used1 = raw_weights.y > 0.0;"))
            assertTrue(Regex("if \\(used1[^)]*\\) \\{").containsMatchIn(src), src)
        }
    }

    @Test
    fun test_blend_weights_falls_back_to_first_layer() {
        val result =
            LayeredMaterial.blendWeights(Vec4f(0f), Vec4f(0f), 4, 0.5f, MutableVec4f())
        assertEquals(1f, result.x)
        assertEquals(0f, result.y)
        assertEquals(0f, result.z)
        assertEquals(0f, result.w)
    }

    @Test
    fun test_blend_weights_ignores_unused_layers() {
        val result =
            LayeredMaterial.blendWeights(
                Vec4f(1f, 1f, 1f, 1f),
                Vec4f(0f, 0f, 5f, 5f),
                2,
                0.5f,
                MutableVec4f(),
            )
        assertEquals(0f, result.z)
        assertEquals(0f, result.w)
        assertEquals(0.5f, result.x, 0.0001f)
        assertEquals(0.5f, result.y, 0.0001f)
    }

    @Test
    fun test_blend_weights_higher_layer_covers_lower_layer() {
        val sharp =
            LayeredMaterial.blendWeights(
                Vec4f(0.6f, 0.4f, 0f, 0f),
                Vec4f(0f, 1f, 0f, 0f),
                4,
                0.9f,
                MutableVec4f(),
            )
        assertEquals(0f, sharp.x, 0.0001f)
        assertEquals(1f, sharp.y, 0.0001f)

        val soft =
            LayeredMaterial.blendWeights(
                Vec4f(0.6f, 0.4f, 0f, 0f),
                Vec4f(0f, 1f, 0f, 0f),
                4,
                0f,
                MutableVec4f(),
            )
        assertTrue(soft.x > 0.3f)
        assertTrue(soft.y > 0.3f)
        assertEquals(1f, soft.x + soft.y, 0.0001f)
    }

    @Test
    fun test_blend_weights_zero_weight_layer_never_leaks() {
        val result =
            LayeredMaterial.blendWeights(
                Vec4f(1f, 0f, 0f, 0f),
                Vec4f(0f, 10f, 0f, 0f),
                4,
                0f,
                MutableVec4f(),
            )
        assertEquals(1f, result.x, 0.0001f)
        assertEquals(0f, result.y)
    }

    @Test
    fun test_blend_weights_can_write_into_weights() {
        val weights = MutableVec4f(2f, 2f, 0f, 0f)
        LayeredMaterial.blendWeights(weights, Vec4f(0f), 4, 0f, weights)
        assertEquals(0.5f, weights.x, 0.0001f)
        assertEquals(0.5f, weights.y, 0.0001f)
    }

    @Test
    fun test_write_uniforms_packs_layers() {
        val buffer = FloatBuffer(LayeredMaterial.UNIFORM_FLOATS)
        val layers =
            listOf(
                Layer(
                    tint = Color(0.5f, 0.25f, 1f, 1f),
                    tiling = 2f,
                    roughness = 0.7f,
                    metallic = 0.1f,
                    normalStrength = 0.5f,
                    occlusionStrength = 0.8f,
                    heightSource = HeightSource.BASE_COLOR_ALPHA,
                    heightStrength = 2f,
                    heightOffset = 0.25f,
                    antiTilingStrength = 0.6f,
                ),
                Layer(heightSource = HeightSource.ORM_ALPHA),
            )
        val changed =
            LayeredMaterial.writeUniforms(
                buffer,
                layers,
                MutableVec2f(4f, 8f),
                MutableVec2f(1f, 2f),
                0.75f,
                3f,
                0.2f,
                0.05f,
            )
        assertTrue(changed)
        assertEquals(0.25f, buffer[LayeredMaterial.TINT_OFFSET + 1], 0.0001f)
        assertEquals(2f, buffer[LayeredMaterial.PARAMS_OFFSET], 0.0001f)
        assertEquals(0.5f, buffer[LayeredMaterial.PARAMS_OFFSET + 1], 0.0001f)
        assertEquals(0.7f, buffer[LayeredMaterial.PARAMS_OFFSET + 2], 0.0001f)
        assertEquals(0.1f, buffer[LayeredMaterial.PARAMS_OFFSET + 3], 0.0001f)
        assertEquals(0.8f, buffer[LayeredMaterial.PARAMS2_OFFSET], 0.0001f)
        assertEquals(2f, buffer[LayeredMaterial.PARAMS2_OFFSET + 1], 0.0001f)
        assertEquals(0.25f, buffer[LayeredMaterial.PARAMS2_OFFSET + 2], 0.0001f)
        assertEquals(0.6f, buffer[LayeredMaterial.PARAMS2_OFFSET + 3], 0.0001f)
        assertEquals(1f, buffer[LayeredMaterial.HEIGHT_BASE_OFFSET + 3], 0.0001f)
        assertEquals(0f, buffer[LayeredMaterial.HEIGHT_ORM_OFFSET + 3], 0.0001f)
        assertEquals(0f, buffer[LayeredMaterial.HEIGHT_BASE_OFFSET + 7], 0.0001f)
        assertEquals(1f, buffer[LayeredMaterial.HEIGHT_ORM_OFFSET + 7], 0.0001f)
        assertEquals(0f, buffer[LayeredMaterial.TINT_OFFSET + 8], 0.0001f)
        assertEquals(0.25f, buffer[LayeredMaterial.CONTROL_OFFSET], 0.0001f)
        assertEquals(0.125f, buffer[LayeredMaterial.CONTROL_OFFSET + 1], 0.0001f)
        assertEquals(1f, buffer[LayeredMaterial.CONTROL_OFFSET + 2], 0.0001f)
        assertEquals(2f, buffer[LayeredMaterial.CONTROL_OFFSET + 3], 0.0001f)
        assertEquals(0.75f, buffer[LayeredMaterial.BLEND_OFFSET], 0.0001f)
        assertEquals(3f, buffer[LayeredMaterial.BLEND_OFFSET + 1], 0.0001f)
        assertEquals(0.2f, buffer[LayeredMaterial.BLEND_OFFSET + 2], 0.0001f)
        assertEquals(0.05f, buffer[LayeredMaterial.BLEND_OFFSET + 3], 0.0001f)
    }

    @Test
    fun test_write_uniforms_reports_changes_only() {
        val buffer = FloatBuffer(LayeredMaterial.UNIFORM_FLOATS)
        val layers = listOf(Layer())
        val size = MutableVec2f(1f, 1f)
        val offset = MutableVec2f(0f, 0f)
        assertTrue(LayeredMaterial.writeUniforms(buffer, layers, size, offset, 0.5f, 4f, 0f, 0f))
        assertFalse(LayeredMaterial.writeUniforms(buffer, layers, size, offset, 0.5f, 4f, 0f, 0f))
        layers[0].roughness = 0.3f
        assertTrue(LayeredMaterial.writeUniforms(buffer, layers, size, offset, 0.5f, 4f, 0f, 0f))
        assertFalse(LayeredMaterial.writeUniforms(buffer, layers, size, offset, 0.5f, 4f, 0f, 0f))
    }

    @Test
    fun test_uniform_struct_matches_buffer_size() {
        assertEquals(LayeredMaterial.UNIFORM_FLOATS * Float.SIZE_BYTES, LayeredShaders.MaterialStruct.size)
    }
}
