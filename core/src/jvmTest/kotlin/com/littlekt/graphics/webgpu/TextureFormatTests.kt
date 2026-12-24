package com.littlekt.graphics.webgpu

import kotlin.test.Test
import kotlin.test.assertEquals

class TextureFormatTests {

    @Test
    fun everyFormatHasItsOwnNativeValue() {
        TextureFormat.entries.forEach { assertEquals(it, TextureFormat.from(it.nativeVal)) }
    }
}
