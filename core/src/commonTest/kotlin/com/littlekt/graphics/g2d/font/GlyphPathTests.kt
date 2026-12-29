package com.littlekt.graphics.g2d.font

import com.littlekt.math.Rect
import kotlin.test.Test
import kotlin.test.assertEquals

class GlyphPathTests {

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
