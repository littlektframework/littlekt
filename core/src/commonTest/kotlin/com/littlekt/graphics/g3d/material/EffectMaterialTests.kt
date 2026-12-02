package com.littlekt.graphics.g3d.material

import com.littlekt.graphics.VertexAttrUsage
import com.littlekt.graphics.VertexAttribute
import com.littlekt.graphics.g3d.shader.blocks.Standard
import com.littlekt.graphics.shader.builder.shader
import com.littlekt.graphics.webgpu.VertexFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EffectMaterialTests {

    private val attributes =
        listOf(
            VertexAttribute(VertexFormat.FLOAT32x3, 0, 0, VertexAttrUsage.POSITION),
            VertexAttribute(VertexFormat.FLOAT32x4, 12, 1, VertexAttrUsage.COLOR),
            VertexAttribute(VertexFormat.FLOAT32x3, 28, 2, VertexAttrUsage.NORMAL),
            VertexAttribute(VertexFormat.FLOAT32x2, 40, 3, VertexAttrUsage.UV),
        )

    @Test
    fun test_scroll_offset_wraps_into_unit_range() {
        assertEquals(0.5f, EffectMaterial.scrollOffset(0.25f, 2f), 0.0001f)
        assertEquals(0.25f, EffectMaterial.scrollOffset(1.25f, 1f), 0.0001f)
        assertEquals(0.75f, EffectMaterial.scrollOffset(-0.25f, 1f), 0.0001f)
        assertEquals(0f, EffectMaterial.scrollOffset(0f, 1000f), 0.0001f)
        val offset = EffectMaterial.scrollOffset(0.37f, 12345.6f)
        assertTrue(offset >= 0f && offset < 1f)
    }

    @Test
    fun test_uniform_buffer_matches_struct() {
        assertEquals(
            Standard.Effect.MaterialStruct.size,
            EffectMaterial.UNIFORM_FLOATS * Float.SIZE_BYTES,
        )
    }

    @Test
    fun test_fresnel_mode_ordinals_match_shader() {
        assertEquals(0, EffectFresnelMode.NONE.ordinal)
        assertEquals(1, EffectFresnelMode.FADE_EDGES.ordinal)
        assertEquals(2, EffectFresnelMode.BRIGHTEN_EDGES.ordinal)
    }

    @Test
    fun test_fragment_shader_binds_textures() {
        val code = shader {
            vertex(Standard.VertexShader(attributes).vertex)
            fragment(Standard.Effect.FragmentShader(attributes).fragment)
        }
        val src = code.src
        assertTrue(src.contains("var base_color_texture"))
        assertTrue(src.contains("var noise_texture"))
        assertTrue(src.contains("var ramp_texture"))
        assertTrue(src.contains("linear_to_sRGB(rgb)"))
        assertFalse(src.contains("%"))
        assertEquals(3, code.bindingGroups.size)
    }

    @Test
    fun test_fragment_shader_skips_gamma_correction() {
        val code = shader { fragment(Standard.Effect.FragmentShader(attributes, false).fragment) }
        assertFalse(code.src.contains("linear_to_sRGB(rgb)"))
    }
}
