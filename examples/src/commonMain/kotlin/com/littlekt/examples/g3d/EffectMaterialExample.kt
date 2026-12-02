package com.littlekt.examples.g3d

import com.littlekt.Context
import com.littlekt.ContextListener
import com.littlekt.configureSurfaceOnResize
import com.littlekt.examples.*
import com.littlekt.file.ByteBuffer
import com.littlekt.graph.node.ui.Control
import com.littlekt.graph.node.ui.column
import com.littlekt.graph.node.ui.label
import com.littlekt.graph.sceneGraph
import com.littlekt.graphics.Bloom
import com.littlekt.graphics.Color
import com.littlekt.graphics.MutableColor
import com.littlekt.graphics.PerspectiveCamera
import com.littlekt.graphics.Pixmap
import com.littlekt.graphics.PixmapTexture
import com.littlekt.graphics.Texture
import com.littlekt.graphics.Tonemapper
import com.littlekt.graphics.fullIndexedMesh
import com.littlekt.graphics.g3d.MeshNode
import com.littlekt.graphics.g3d.MeshPrimitive
import com.littlekt.graphics.g3d.ModelBatch
import com.littlekt.graphics.g3d.Node3D
import com.littlekt.graphics.g3d.UnlitEnvironment
import com.littlekt.graphics.g3d.material.EffectBlendMode
import com.littlekt.graphics.g3d.material.EffectFresnelMode
import com.littlekt.graphics.g3d.material.EffectMaterial
import com.littlekt.graphics.g3d.material.UnlitMaterial
import com.littlekt.graphics.g3d.util.EffectMaterialPipelineProvider
import com.littlekt.graphics.g3d.util.UnlitMaterialPipelineProvider
import com.littlekt.graphics.generate
import com.littlekt.graphics.util.CommonIndexedMeshBuilder
import com.littlekt.graphics.util.TileableNoise
import com.littlekt.graphics.webgpu.*
import com.littlekt.input.Key
import com.littlekt.math.MutableQuaternion
import com.littlekt.math.PI_F
import com.littlekt.math.Vec3f
import com.littlekt.math.geom.degrees
import com.littlekt.math.geom.radians
import com.littlekt.renderFrame
import com.littlekt.renderTarget
import com.littlekt.resources.Textures
import com.littlekt.util.datastructure.fastForEach
import com.littlekt.util.seconds
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

/**
 * An example of [EffectMaterial] effects built from meshes made in code: sword swing crescents
 * that dissolve over their life, sharing one material, an expanding shockwave ring over an alpha
 * blended dust ring, and a pulsing aura shell brightened at its edges by fresnel. Each instance's
 * color alpha is its life, eroding it through the noise as it runs out.
 *
 * @author Colton Daily
 * @date 12/2/2026
 */
class EffectMaterialExample(context: Context) : ContextListener(context) {

    override suspend fun Context.start() {
        addStatsHandler()
        addCloseOnEsc()
        configureSurfaceOnResize()
        val device = graphics.device
        val preferredFormat = graphics.preferredFormat
        val hdrTarget =
            renderTarget(
                TextureFormat.RGBA16_FLOAT,
                usage = TextureUsage.RENDER_ATTACHMENT or TextureUsage.TEXTURE,
            )
        val depthTarget = renderTarget(TextureFormat.DEPTH24_PLUS_STENCIL8)

        val camera = PerspectiveCamera(graphics.width, graphics.height)
        camera.translate(0f, 4f, 9f)
        camera.rotate((-22).degrees, Vec3f.X_AXIS)
        val environment = UnlitEnvironment(device)
        val bloom = Bloom(device, hdrTarget.format)
        val tonemapper = Tonemapper(device, preferredFormat)
        var bloomEnabled = true
        var paused = false

        val floorMesh = fullIndexedMesh().generate {
            color = Color.WHITE
            grid {
                sizeX = 30f
                sizeY = 30f
            }
        }
        val floorMaterial =
            UnlitMaterial(
                device,
                baseColorTexture = Textures.textureWhite,
                baseColorFactor = Color(0.04f, 0.04f, 0.05f, 1f),
            )
        val floor = MeshNode(listOf(MeshPrimitive(floorMesh, floorMaterial)))

        val streakNoise = TileableNoise.createTexture(device, frequency = 6, seed = 7)
        val fireRamp =
            createRamp(
                device,
                Color(0.3f, 0.02f, 0f, 1f),
                Color(1f, 0.35f, 0.05f, 1f),
                Color(1f, 0.85f, 0.5f, 1f),
            )

        val crescentMesh = fullIndexedMesh().generate { crescent(1.8f, 0.7f, 210f, 48) }
        val crescentMask =
            createMask(device, 128, 32) { u, v ->
                sin(u * PI_F).pow(0.6f) * v.pow(1.5f)
            }
        val crescentMaterial =
            EffectMaterial(
                    device,
                    maskTexture = crescentMask,
                    noiseTexture = streakNoise,
                    rampTexture = fireRamp,
                    color = Color(1f, 0.9f, 0.8f, 1f),
                )
                .apply {
                    intensity = 4f
                    noiseTiling.set(3f, 1f)
                    noiseScroll.set(-1.5f, 0f)
                    distortion = 0.04f
                    erosionSoftness = 0.08f
                    edgeColor.set(1f, 0.5f, 0.15f, 1f)
                    edgeIntensity = 6f
                    edgeWidth = 0.06f
                }
        val crescentPrimitive = MeshPrimitive(crescentMesh, crescentMaterial)
        val slashes = List(3) { Slash(MeshNode(listOf(crescentPrimitive)), it / 3f) }
        slashes.fastForEach { slash ->
            slash.node.position(-3f, 1f, 0f)
            slash.node.color(slash.life)
        }

        val ringMesh = fullIndexedMesh().generate { ring(0.75f, 1f, 64) }
        val ringMask =
            createMask(device, 4, 64) { _, v ->
                val band = (v - 0.8f) / 0.16f
                exp(-band * band) + 0.25f * v * v
            }
        val ringMaterial =
            EffectMaterial(
                    device,
                    maskTexture = ringMask,
                    color = Color(0.4f, 0.75f, 1f, 1f),
                )
                .apply {
                    intensity = 5f
                    noiseTiling.set(4f, 1f)
                    noiseScroll.set(0.2f, 0f)
                    distortion = 0.03f
                    edgeColor.set(0.7f, 0.9f, 1f, 1f)
                    edgeIntensity = 4f
                }
        val dustMaterial =
            EffectMaterial(
                    device,
                    maskTexture = ringMask,
                    color = Color(0.45f, 0.4f, 0.35f, 0.8f),
                    blendMode = EffectBlendMode.ALPHA,
                )
                .apply {
                    noiseTiling.set(6f, 2f)
                    noiseScroll.set(-0.1f, 0.3f)
                    distortion = 0.08f
                    erosionSoftness = 0.2f
                    edgeWidth = 0f
                }
        val ring = MeshNode(listOf(MeshPrimitive(ringMesh, ringMaterial)))
        val dust = MeshNode(listOf(MeshPrimitive(ringMesh, dustMaterial)))
        val ringLife = MutableColor(Color.WHITE)
        val dustLife = MutableColor(Color.WHITE)
        ring.position(0f, 0.05f, 0f)
        dust.position(0f, 0.03f, 0f)

        val sphereMesh = fullIndexedMesh().generate {
            color = Color.WHITE
            uvSphere {
                radius = 1.2f
                rings = 24
                sectors = 48
            }
        }
        val auraMaterial =
            EffectMaterial(device, color = Color(0.2f, 0.4f, 1f, 1f)).apply {
                noiseTiling.set(4f, 2f)
                noiseScroll.set(0.05f, -0.35f)
                erosion = 0.25f
                erosionSoftness = 0.3f
                edgeColor.set(0.8f, 0.6f, 1f, 1f)
                edgeWidth = 0.1f
                fresnelMode = EffectFresnelMode.BRIGHTEN_EDGES
                fresnelPower = 2.5f
            }
        val aura = MeshNode(listOf(MeshPrimitive(sphereMesh, auraMaterial)))
        aura.position(3f, 1.3f, 0f)

        val effects = listOf<Node3D>(floor, dust, ring, aura) + slashes.map { it.node }
        val materials =
            listOf(floorMaterial, crescentMaterial, ringMaterial, dustMaterial, auraMaterial)
        val effectMaterials = listOf(crescentMaterial, ringMaterial, dustMaterial, auraMaterial)

        val modelBatch =
            ModelBatch(device).apply {
                addPipelineProvider(UnlitMaterialPipelineProvider())
                addPipelineProvider(EffectMaterialPipelineProvider())
                colorFormat = hdrTarget.format
                depthFormat = depthTarget.format
            }

        val graph =
            sceneGraph(this) {
                    column {
                        anchor(Control.AnchorLayout.TOP_LEFT)
                        marginLeft = 10f
                        label { onUpdate { text = "Bloom (B): ${if (bloomEnabled) "on" else "off"}" } }
                        label { onUpdate { text = "Pause (Space): ${if (paused) "on" else "off"}" } }
                    }
                }
                .also { it.initialize() }

        onResize { width, height ->
            camera.virtualWidth = width.toFloat()
            camera.virtualHeight = height.toFloat()
            camera.update()
            graph.resize(width, height)
        }

        addFlyController(camera, 0.005f)

        val swing = MutableQuaternion()
        var time = 0f
        onUpdate { dt ->
            if (input.isKeyJustPressed(Key.B)) bloomEnabled = !bloomEnabled
            if (input.isKeyJustPressed(Key.SPACE)) paused = !paused
            if (!paused) time += dt.seconds
            effectMaterials.fastForEach { it.time = time }

            slashes.fastForEach { slash ->
                val phase = fract(time / SLASH_PERIOD + slash.offset)
                slash.life.a = 1f - smooth(((phase - 0.25f) / 0.75f).coerceIn(0f, 1f))
                slash.node.color(slash.life)
                val sweep = -60f + 140f * (1f - (1f - phase) * (1f - phase))
                swing.setEuler((-25f + slash.offset * 50f).degrees, sweep.degrees, 0f.radians)
                slash.node.rotation(swing)
            }

            val ringPhase = fract(time / RING_PERIOD)
            val ringScale = 0.3f + 3.5f * (1f - (1f - ringPhase) * (1f - ringPhase))
            ring.scaling(ringScale, 1f, ringScale)
            ringLife.a = 1f - ringPhase * ringPhase
            ring.color(ringLife)

            val dustPhase = fract(time / RING_PERIOD - 0.05f)
            val dustScale = 0.3f + 3f * (1f - (1f - dustPhase) * (1f - dustPhase))
            dust.scaling(dustScale, 1f, dustScale)
            dustLife.a = 1f - dustPhase
            dust.color(dustLife)

            val pulse = 0.5f + 0.5f * sin(time * 3f)
            aura.scaling(1f + 0.08f * pulse)
            auraMaterial.intensity = 1f + 1.2f * pulse

            effects.fastForEach { it.update(dt) }
        }

        onUpdate { dt ->
            renderFrame("Effect Material Command Encoder") { frame, commandEncoder ->
                camera.update()
                val scenePass =
                    commandEncoder.beginRenderPass(
                        RenderPassDescriptor(
                            colorAttachment(hdrTarget.view, Color.BLACK),
                            depthStencilAttachment = depthTarget.depthAttachment(),
                            label = "Scene Render Pass",
                        )
                    )
                effects.fastForEach { modelBatch.render(it, camera, environment) }
                modelBatch.flush(scenePass, camera, dt)
                scenePass.end()
                scenePass.release()

                if (bloomEnabled) {
                    bloom.render(commandEncoder, hdrTarget.view, hdrTarget.width, hdrTarget.height)
                }

                val tonemapPass =
                    commandEncoder.beginRenderPass(
                        RenderPassDescriptor(colorAttachment(frame), label = "Tonemap Render Pass")
                    )
                tonemapper.render(tonemapPass, hdrTarget.view)
                tonemapPass.end()
                tonemapPass.release()

                graph.update(dt)
                graph.render(
                    commandEncoder,
                    RenderPassDescriptor(colorAttachment(frame), label = "UI Render Pass"),
                )
            }
        }

        onRelease {
            graph.release()
            modelBatch.release()
            environment.release()
            bloom.release()
            tonemapper.release()
            materials.fastForEach { it.release() }
            floorMesh.release()
            crescentMesh.release()
            ringMesh.release()
            sphereMesh.release()
            streakNoise.release()
            fireRamp.release()
            crescentMask.release()
            ringMask.release()
        }
    }

    private class Slash(val node: Node3D, val offset: Float) {
        val life = MutableColor(Color.WHITE)
    }

    /**
     * Adds a flat crescent on the XZ plane sweeping [degrees] around the `y` axis: its outer edge
     * is a circle of [radius] and it is [width] thick at its middle, tapering to points at its
     * ends. `u` runs along the arc and `v` from the inner to the outer edge.
     */
    private fun CommonIndexedMeshBuilder.crescent(
        radius: Float,
        width: Float,
        degrees: Float,
        segments: Int,
    ) {
        color = Color.WHITE
        val start = -degrees * 0.5f * PI_F / 180f
        val sweep = degrees * PI_F / 180f
        var previous = -1
        for (i in 0..segments) {
            val u = i / segments.toFloat()
            val angle = start + sweep * u
            val inner = radius - width * sin(u * PI_F)
            val c = cos(angle)
            val s = sin(angle)
            val innerIndex = vertex {
                position.set(c * inner, 0f, s * inner)
                normal.set(Vec3f.Y_AXIS)
                uv.set(u, 0f)
            }
            vertex {
                position.set(c * radius, 0f, s * radius)
                normal.set(Vec3f.Y_AXIS)
                uv.set(u, 1f)
            }
            if (previous >= 0) {
                addTriIndices(previous, innerIndex, previous + 1)
                addTriIndices(previous + 1, innerIndex, innerIndex + 1)
            }
            previous = innerIndex
        }
    }

    /**
     * Adds a flat ring on the XZ plane between [innerRadius] and [outerRadius]. `u` runs around
     * the ring and `v` from the inner to the outer edge.
     */
    private fun CommonIndexedMeshBuilder.ring(
        innerRadius: Float,
        outerRadius: Float,
        segments: Int,
    ) {
        color = Color.WHITE
        var previous = -1
        for (i in 0..segments) {
            val u = i / segments.toFloat()
            val angle = u * 2f * PI_F
            val c = cos(angle)
            val s = sin(angle)
            val innerIndex = vertex {
                position.set(c * innerRadius, 0f, s * innerRadius)
                normal.set(Vec3f.Y_AXIS)
                uv.set(u, 0f)
            }
            vertex {
                position.set(c * outerRadius, 0f, s * outerRadius)
                normal.set(Vec3f.Y_AXIS)
                uv.set(u, 1f)
            }
            if (previous >= 0) {
                addTriIndices(previous, innerIndex, previous + 1)
                addTriIndices(previous + 1, innerIndex, innerIndex + 1)
            }
            previous = innerIndex
        }
    }

    private fun createMask(
        device: Device,
        width: Int,
        height: Int,
        value: (Float, Float) -> Float,
    ): Texture {
        val bytes = ByteArray(width * height * 4)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val shade = value((x + 0.5f) / width, (y + 0.5f) / height)
                val i = (y * width + x) * 4
                val byte = (shade.coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
                bytes[i] = byte
                bytes[i + 1] = byte
                bytes[i + 2] = byte
                bytes[i + 3] = 255.toByte()
            }
        }
        return PixmapTexture(
            device,
            TextureFormat.RGBA8_UNORM,
            Pixmap(width, height, ByteBuffer(bytes)),
            mips = 1,
            samplerDescriptor =
                SamplerDescriptor(
                    addressModeU = AddressMode.REPEAT,
                    addressModeV = AddressMode.CLAMP_TO_EDGE,
                    magFilter = FilterMode.LINEAR,
                    minFilter = FilterMode.LINEAR,
                ),
        )
    }

    private fun createRamp(device: Device, vararg colors: Color): Texture {
        val width = 64
        val bytes = ByteArray(width * 4)
        for (x in 0 until width) {
            val t = x / (width - 1f) * (colors.size - 1)
            val index = t.toInt().coerceAtMost(colors.size - 2)
            val from = colors[index]
            val to = colors[index + 1]
            val blend = t - index
            val i = x * 4
            bytes[i] = toByte(from.r + (to.r - from.r) * blend)
            bytes[i + 1] = toByte(from.g + (to.g - from.g) * blend)
            bytes[i + 2] = toByte(from.b + (to.b - from.b) * blend)
            bytes[i + 3] = toByte(from.a + (to.a - from.a) * blend)
        }
        return PixmapTexture(
            device,
            TextureFormat.RGBA8_UNORM,
            Pixmap(width, 1, ByteBuffer(bytes)),
            mips = 1,
            samplerDescriptor =
                SamplerDescriptor(magFilter = FilterMode.LINEAR, minFilter = FilterMode.LINEAR),
        )
    }

    private fun toByte(value: Float): Byte = (value.coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()

    private fun fract(value: Float): Float = value - floor(value)

    private fun smooth(t: Float): Float = t * t * (3f - 2f * t)

    private companion object {
        const val SLASH_PERIOD = 1.2f
        const val RING_PERIOD = 2f
    }
}
