package com.littlekt.graph.node.ui

import com.littlekt.graphics.Camera
import com.littlekt.graphics.HAlign
import com.littlekt.graphics.OrthographicCamera
import com.littlekt.graphics.Texture
import com.littlekt.graphics.g2d.TextureSlice
import com.littlekt.graphics.g2d.font.GlyphMetrics
import com.littlekt.graphics.g2d.font.Kerning
import com.littlekt.graphics.g2d.font.TextureFont
import com.littlekt.graphics.g2d.shape.ShapeRenderer
import com.littlekt.math.Rect
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

class LabelTests {

    init {
        useTestTheme()
    }

    /** A [TestFont] with a texture and glyph bounds, so the label's cache emits vertices. */
    private object DrawnFont : TextureFont {
        override val textures: List<Texture> = listOf(TestTexture(1, 1))
        override val metrics = TestFont.metrics
        override val glyphMetrics: Map<Int, GlyphMetrics> =
            (32..126).associateWith {
                GlyphMetrics(size = 10f, code = it, bounds = Rect(0f, 0f, 6f, 10f), xAdvance = 6f)
            }
        override var wrapChars: CharSequence = ""

        override fun getKerning(first: Int, second: Int): Kerning? = null

        override fun getKerning(first: Char, second: Char): Kerning? = null

        override fun release() = Unit
    }

    private fun Label.drawnXRange(): Pair<Float, Float> {
        val batch = TestBatch()
        val camera: Camera = OrthographicCamera()
        render(batch, camera, ShapeRenderer(batch, TextureSlice(TestTexture(1, 1))))
        var min = Float.MAX_VALUE
        var max = -Float.MAX_VALUE
        batch.vertexDraws.forEach { vertices ->
            for (i in vertices.indices step 9) {
                min = minOf(min, vertices[i])
                max = maxOf(max, vertices[i])
            }
        }
        return min to max
    }

    @Test
    fun test_right_aligned_multi_line_text_follows_a_later_size() {
        val label = Label().apply {
            font = DrawnFont
            horizontalAlign = HAlign.RIGHT
            text = "a\nbb\nccc"
        }
        label.size(200f, 40f)
        val (_, right) = label.drawnXRange()
        assertTrue(abs(right - 200f) <= 1f, "expected the lines to end at 200 but ended at $right")
    }

    @Test
    fun test_centered_multi_line_text_follows_a_later_size() {
        val label = Label().apply {
            font = DrawnFont
            horizontalAlign = HAlign.CENTER
            text = "aa\nbb"
        }
        label.size(100f, 40f)
        val (left, right) = label.drawnXRange()
        assertTrue(abs((left + right) / 2f - 50f) <= 1f, "expected the lines centered on 50 but spanned $left..$right")
    }
}
