package com.littlekt.graphics.webgpu

import com.littlekt.wgpu.memoryScope
import com.littlekt.wgpu.WGPUSurfaceTexture
import kotlin.test.Test
import kotlin.test.assertNull

class SurfaceTextureTests {

    @Test
    fun surfaceTextureNotReadyHasNoTexture() {
        memoryScope { scope -> assertNull(WGPUSurfaceTexture.allocate(scope).textureOrNull()) }
    }
}
