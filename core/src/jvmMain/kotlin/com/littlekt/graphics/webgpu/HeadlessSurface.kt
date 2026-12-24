package com.littlekt.graphics.webgpu

import com.littlekt.Releasable
import com.littlekt.file.ByteBuffer
import com.littlekt.graphics.Pixmap
import com.littlekt.wgpu.memoryScope
import com.littlekt.wgpu.WGPUBufferMapCallback
import com.littlekt.wgpu.WGPUBufferMapCallbackInfo
import com.littlekt.wgpu.WGPUCallbackMode_AllowSpontaneous
import com.littlekt.wgpu.WGPUMapAsyncStatus_Success
import com.littlekt.wgpu.WGPUMapMode_Read
import com.littlekt.wgpu.wgpuBufferMapAsync

private const val ROW_ALIGNMENT = 256

/**
 * Backs a [Surface] with a texture instead of a window.
 *
 * @author Colton Daily
 * @date 12/22/2026
 */
internal class HeadlessSurface(format: TextureFormat) : Releasable {
    private var device: Device? = null
    private var texture: WebGPUTexture? = null
    private var width = 0
    private var height = 0
    private var usage = TextureUsage.RENDER_ATTACHMENT
    private var format = format

    /** When `true` no surface texture is given out, so nothing is drawn. */
    var paused = false

    val capabilities =
        SurfaceCapabilities(
            listOf(format, if (format.srgb) format.toNonSRGB() else format.toSRGB()),
            listOf(AlphaMode.OPAQUE, AlphaMode.INHERIT),
            listOf(PresentMode.FIFO, PresentMode.IMMEDIATE, PresentMode.MAILBOX),
        )

    fun configure(configuration: SurfaceConfiguration) {
        if (
            texture != null &&
                width == configuration.width &&
                height == configuration.height &&
                format == configuration.format &&
                usage == configuration.usage
        ) {
            return
        }
        texture?.release()
        device = configuration.device
        width = configuration.width
        height = configuration.height
        format = configuration.format
        usage = configuration.usage
        texture =
            configuration.device.createTexture(
                TextureDescriptor(
                    Extent3D(width, height, 1),
                    format = format,
                    usage = usage or TextureUsage.COPY_SRC,
                    label = "headless surface",
                )
            )
    }

    fun getCurrentTexture(): SurfaceTexture {
        if (paused) return SurfaceTexture(null, TextureStatus.TIMEOUT)
        val texture = checkNotNull(texture) { "The surface needs to be configured first!" }
        return SurfaceTexture(
            WebGPUTexture(texture.segment, texture.size, tracked = false, owned = false),
            TextureStatus.SUCCESS,
        )
    }

    fun present() {
        device?.poll()
    }

    /** Copies the last drawn frame to a [Pixmap]. */
    fun read(): Pixmap {
        val device = checkNotNull(device) { "The surface needs to be configured first!" }
        val texture = checkNotNull(texture)
        val swizzle = format == TextureFormat.BGRA8_UNORM || format == TextureFormat.BGRA8_UNORM_SRGB
        check(swizzle || format == TextureFormat.RGBA8_UNORM || format == TextureFormat.RGBA8_UNORM_SRGB) {
            "Unable to read a surface with a format of $format!"
        }
        val bytesPerRow = (width * 4 + ROW_ALIGNMENT - 1) / ROW_ALIGNMENT * ROW_ALIGNMENT
        val size = bytesPerRow.toLong() * height
        val buffer =
            device.createBuffer(
                BufferDescriptor("headless read", size, BufferUsage.MAP_READ or BufferUsage.COPY_DST)
            )
        val encoder = device.createCommandEncoder("headless read")
        encoder.copyTextureToBuffer(
            TextureCopyView(texture),
            BufferCopyView(buffer, TextureDataLayout(bytesPerRow, height)),
            Extent3D(width, height, 1),
        )
        val commands = encoder.finish()
        device.queue.submit(commands)
        commands.release()
        encoder.release()

        var mapped = false
        memoryScope { scope ->
            val callback =
                WGPUBufferMapCallback.allocate(scope) { status, _, _, _ ->
                    mapped = status == WGPUMapAsyncStatus_Success
                }
            val callbackInfo =
                WGPUBufferMapCallbackInfo.allocate(scope).apply {
                    mode = WGPUCallbackMode_AllowSpontaneous
                    this.callback = callback
                }
            wgpuBufferMapAsync(
                buffer.segment,
                WGPUMapMode_Read,
                0uL,
                size.toULong(),
                callbackInfo,
            )
            device.poll()
        }
        check(mapped) { "Failed to read the surface!" }
        val source = buffer.getMappedRange().getByteArray(0, size.toInt())
        buffer.unmap()
        buffer.release()

        val pixels = ByteArray(width * height * 4)
        val red = if (swizzle) 2 else 0
        val blue = if (swizzle) 0 else 2
        var target = 0
        for (y in 0 until height) {
            var offset = y * bytesPerRow
            for (x in 0 until width) {
                pixels[target] = source[offset + red]
                pixels[target + 1] = source[offset + 1]
                pixels[target + 2] = source[offset + blue]
                pixels[target + 3] = -1
                target += 4
                offset += 4
            }
        }
        return Pixmap(width, height, ByteBuffer(pixels))
    }

    override fun release() {
        texture?.release()
        texture = null
    }
}
