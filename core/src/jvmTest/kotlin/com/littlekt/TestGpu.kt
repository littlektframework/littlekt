package com.littlekt

import com.littlekt.graphics.webgpu.Backend
import com.littlekt.wgpu.LibraryLoader

internal val hasGpu: Boolean by lazy {
    LibraryLoader.load()
    try {
        createInstance(Backend.ALL).requestAdapter(PowerPreference.HIGH_POWER, null)
        true
    } catch (e: IllegalStateException) {
        println("Skipped without a GPU: ${e.message}")
        false
    }
}
