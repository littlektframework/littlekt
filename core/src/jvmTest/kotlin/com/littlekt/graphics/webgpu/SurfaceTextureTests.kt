package com.littlekt.graphics.webgpu

import ffi.memoryScope
import io.ygdrasil.wgpu.WGPUSurfaceTexture
import kotlin.test.Test
import kotlin.test.assertNull

class SurfaceTextureTests {

    @Test
    fun surfaceTextureNotReadyHasNoTexture() {
        memoryScope { scope -> assertNull(WGPUSurfaceTexture.allocate(scope).textureOrNull()) }
    }
}
