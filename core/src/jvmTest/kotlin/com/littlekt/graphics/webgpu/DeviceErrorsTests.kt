package com.littlekt.graphics.webgpu

import com.littlekt.ContextListener
import com.littlekt.hasGpu
import com.littlekt.log.Logger
import com.littlekt.runHeadless
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeviceErrorsTests {

    @Test
    fun invalidShaderIsLogged() {
        if (!hasGpu) return
        val errors = errorsOf("const a = 1;\n@compute @workgroup_size(1) fn cs_main( {}").joinToString("\n")
        assertTrue("wgsl:2:" in errors, errors)
        assertTrue("fn cs_main( {}" in errors, errors)
    }

    @Test
    fun shaderWithCharactersOutsideOfAsciiIsValid() {
        if (!hasGpu) return
        assertEquals(emptyList(), errorsOf("// ${"é".repeat(40)}\n@compute @workgroup_size(1) fn cs_main() {}"))
    }

    private fun errorsOf(shader: String): List<String> {
        val errors = mutableListOf<String>()
        val previous = Logger.defaultOutput
        Logger.defaultOutput =
            object : Logger.Output {
                override fun output(logger: Logger, level: Logger.Level, msg: Any?) {
                    if (level == Logger.Level.ERROR) errors += msg.toString()
                }
            }
        try {
            runHeadless(game = { object : ContextListener(it) {} }) { graphics.device.createShaderModule(shader).release() }
        } finally {
            Logger.defaultOutput = previous
        }
        return errors
    }
}
