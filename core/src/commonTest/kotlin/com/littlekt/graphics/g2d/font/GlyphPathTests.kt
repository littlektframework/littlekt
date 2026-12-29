package com.littlekt.graphics.g2d.font

import com.littlekt.math.Rect
import kotlin.test.Test
import kotlin.test.assertEquals

class GlyphPathTests {

    @Test
    fun test_bounding_box_after_recalculate_uses_only_transformed_points() {
        val path = GlyphPath()
        path.moveTo(2f, 4f)
        path.lineTo(6f, 10f)
        assertEquals(Rect(2f, 4f, 4f, 6f), path.calculateBoundingBox())

        path.recalculate(x = 10, y = 20, scaleX = 0.5f, scaleY = 0.5f)

        assertEquals(Rect(11f, 15f, 2f, 3f), path.calculateBoundingBox())
    }

    @Test
    fun test_bounding_box_includes_quadratic_peak_between_endpoints() {
        val path = GlyphPath()
        path.moveTo(0f, 0f)
        path.quadTo(13f, 26f, 26f, 13f)

        // y(t) = 52t - 39t² reaches its maximum at t = 2/3.
        assertEquals(52f / 3f, path.calculateBoundingBox().y2, 1e-4f)
    }

    @Test
    fun test_extend_rect_covers_the_entire_rectangle() {
        val path = GlyphPath()
        path.extend(Rect(1f, 2f, 4f, 3f))
        val rasterizer = GlyphRasterizer()
        rasterizer.rasterize(path, 6, 6, 1f, 0f, 6f)

        for (y in 1..3) for (x in 1..4) {
            assertEquals(1f, rasterizer.coverageAt(x, y), 1e-5f)
        }
    }
}
