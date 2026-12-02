package com.littlekt.examples.g3d

import com.littlekt.Context
import com.littlekt.ContextListener
import com.littlekt.configureSurfaceOnResize
import com.littlekt.examples.*
import com.littlekt.graphics.Color
import com.littlekt.graphics.PerspectiveCamera
import com.littlekt.graphics.Pixmap
import com.littlekt.graphics.PixmapTexture
import com.littlekt.graphics.fullIndexedMesh
import com.littlekt.graphics.g3d.MeshNode
import com.littlekt.graphics.g3d.MeshPrimitive
import com.littlekt.graphics.g3d.ModelBatch
import com.littlekt.graphics.g3d.Node3D
import com.littlekt.graphics.g3d.PBREnvironment
import com.littlekt.graphics.g3d.light.AmbientLight
import com.littlekt.graphics.g3d.light.DirectionalLight
import com.littlekt.graphics.g3d.light.PointLight
import com.littlekt.graphics.g3d.material.LayeredMaterial
import com.littlekt.graphics.g3d.shadow.DirectionalShadowMap
import com.littlekt.graphics.g3d.shadow.ShadowMaterialPipelineProvider
import com.littlekt.graphics.g3d.util.LayeredMaterialPipelineProvider
import com.littlekt.graphics.generate
import com.littlekt.graphics.webgpu.*
import com.littlekt.input.Key
import com.littlekt.math.MutableVec3f
import com.littlekt.math.Vec3f
import com.littlekt.math.geom.degrees
import com.littlekt.renderFrame
import com.littlekt.renderTarget
import com.littlekt.surfaceColor
import com.littlekt.util.datastructure.fastForEach
import com.littlekt.util.seconds
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * An example of a [LayeredMaterial] in a small dungeon room. The floor blends stone, dirt, moss and
 * puddle layers from a procedural control texture projected in world space, and the walls blend
 * bricks and moss from vertex colors with triplanar mapping. Every texture is generated at startup.
 *
 * Press `1` to toggle anti tiling of the floor stones, `2` to toggle height blending and `3` to
 * toggle the macro variation.
 *
 * @author Colton Daily
 * @date 12/2/2026
 */
class LayeredMaterialExample(context: Context) : ContextListener(context) {

    override suspend fun Context.start() {
        addStatsHandler()
        addCloseOnEsc()
        configureSurfaceOnResize()
        val device = graphics.device
        val preferredFormat = graphics.preferredFormat
        val depthFormat = TextureFormat.DEPTH24_PLUS_STENCIL8

        val camera = PerspectiveCamera(graphics.width, graphics.height)
        camera.far = 100f
        camera.translate(0f, 13f, 13f)
        camera.rotate((-45).degrees, Vec3f.X_AXIS)

        val stone = flagstones(TEXTURE_SIZE)
        val dirt = dirt(TEXTURE_SIZE)
        val moss = moss(TEXTURE_SIZE)
        val bricks = bricks(TEXTURE_SIZE)
        val textures =
            listOf(stone, dirt, moss, bricks).flatMap { set ->
                listOf(
                    PixmapTexture(device, TextureFormat.RGBA8_UNORM_SRGB, set.baseColor),
                    PixmapTexture(device, TextureFormat.RGBA8_UNORM, set.normal),
                    PixmapTexture(device, TextureFormat.RGBA8_UNORM, set.orm),
                )
            }
        val controlTexture =
            PixmapTexture(
                device,
                TextureFormat.RGBA8_UNORM,
                floorControl(CONTROL_SIZE),
                samplerDescriptor =
                    SamplerDescriptor(
                        magFilter = FilterMode.LINEAR,
                        minFilter = FilterMode.LINEAR,
                        mipmapFilter = FilterMode.LINEAR,
                    ),
            )

        val stoneLayer =
            LayeredMaterial.Layer(
                baseColorTexture = textures[0],
                normalTexture = textures[1],
                occlusionRoughnessMetallicTexture = textures[2],
                antiTiling = true,
                tiling = 0.25f,
                heightSource = LayeredMaterial.HeightSource.ORM_ALPHA,
            )
        val floorMaterial =
            LayeredMaterial(
                device,
                layers =
                    listOf(
                        stoneLayer,
                        LayeredMaterial.Layer(
                            baseColorTexture = textures[3],
                            normalTexture = textures[4],
                            occlusionRoughnessMetallicTexture = textures[5],
                            antiTiling = true,
                            tiling = 0.4f,
                            heightSource = LayeredMaterial.HeightSource.ORM_ALPHA,
                        ),
                        LayeredMaterial.Layer(
                            baseColorTexture = textures[6],
                            normalTexture = textures[7],
                            occlusionRoughnessMetallicTexture = textures[8],
                            tiling = 0.5f,
                            heightSource = LayeredMaterial.HeightSource.ORM_ALPHA,
                            heightOffset = 0.15f,
                        ),
                        LayeredMaterial.Layer(
                            tint = Color(0.03f, 0.035f, 0.04f, 1f),
                            roughness = 0.04f,
                            heightOffset = 0.3f,
                        ),
                    ),
                controlTexture = controlTexture,
                controlMapping = LayeredMaterial.ControlMapping.WORLD_XZ,
                mapping = LayeredMaterial.Mapping.WORLD_XZ,
                castShadows = false,
            )
        floorMaterial.controlSize.set(ROOM_SIZE, ROOM_SIZE)
        floorMaterial.controlOffset.set(-ROOM_SIZE * 0.5f, -ROOM_SIZE * 0.5f)

        val wallMaterial =
            LayeredMaterial(
                device,
                layers =
                    listOf(
                        LayeredMaterial.Layer(
                            baseColorTexture = textures[9],
                            normalTexture = textures[10],
                            occlusionRoughnessMetallicTexture = textures[11],
                            tiling = 0.5f,
                            heightSource = LayeredMaterial.HeightSource.ORM_ALPHA,
                        ),
                        LayeredMaterial.Layer(
                            baseColorTexture = textures[6],
                            normalTexture = textures[7],
                            occlusionRoughnessMetallicTexture = textures[8],
                            tiling = 0.5f,
                            heightSource = LayeredMaterial.HeightSource.ORM_ALPHA,
                        ),
                    ),
                weightSource = LayeredMaterial.WeightSource.VERTEX_COLOR,
                mapping = LayeredMaterial.Mapping.TRIPLANAR,
            )

        val floorMesh =
            fullIndexedMesh().generate {
                color = Color.WHITE
                grid {
                    sizeX = ROOM_SIZE
                    sizeY = ROOM_SIZE
                }
            }
        val blockMesh =
            fullIndexedMesh().generate {
                vertexModFun = { color.set(0.3f + position.y * 0.7f, 0.7f - position.y * 0.7f, 0f, 0f) }
                cube { origin.set(-0.5f, 0f, -0.5f) }
            }

        val floor = MeshNode(listOf(MeshPrimitive(floorMesh, floorMaterial)))
        val blocks = mutableListOf<Node3D>()
        fun block(x: Float, z: Float, width: Float, height: Float, depth: Float) =
            MeshNode(listOf(MeshPrimitive(blockMesh, wallMaterial)))
                .apply {
                    scale(width, height, depth)
                    translate(x, 0f, z)
                }
                .also { blocks += it }

        val half = ROOM_SIZE * 0.5f
        block(0f, -half, ROOM_SIZE, 4f, 1f)
        block(-half, 0f, 1f, 4f, ROOM_SIZE)
        block(half, 0f, 1f, 4f, ROOM_SIZE)
        block(-6f, half, 8f, 2f, 1f)
        block(6f, half, 8f, 2f, 1f)
        block(-4f, -3f, 1.2f, 3.5f, 1.2f)
        block(4f, -3f, 1.2f, 3.5f, 1.2f)
        block(-4f, 4f, 1.2f, 3.5f, 1.2f)
        block(4f, 4f, 1.2f, 3.5f, 1.2f).rotate(y = 30.degrees)
        block(0f, 7.5f, 5f, 1.5f, 2.5f).rotate(x = 20.degrees)

        val shadowMap = DirectionalShadowMap(device, cascadeCount = 2).apply { shadowDistance = 40f }
        val lightDirection = MutableVec3f(0.4f, 0.9f, 0.35f).norm()
        val torches =
            listOf(
                PointLight(Vec3f(-8f, 2.5f, -9f), Color(1f, 0.55f, 0.2f), 30f, 12f),
                PointLight(Vec3f(8f, 2.5f, -9f), Color(1f, 0.55f, 0.2f), 30f, 12f),
                PointLight(Vec3f(0f, 1.5f, 2f), Color(0.4f, 0.6f, 1f), 18f, 10f),
            )
        val environment =
            PBREnvironment(device, shadowMap = shadowMap).apply {
                setDirectionalLight(
                    DirectionalLight(
                        color = Color(0.6f, 0.7f, 1f),
                        direction = lightDirection,
                        intensity = 0.6f,
                    )
                )
                setAmbientLight(AmbientLight(color = Color(0.04f, 0.04f, 0.05f)))
                torches.fastForEach { addPointLight(it) }
            }

        val modelBatch =
            ModelBatch(device).apply {
                addPipelineProvider(LayeredMaterialPipelineProvider())
                colorFormat = preferredFormat
                this.depthFormat = depthFormat
                sampleCount = SAMPLE_COUNT
            }
        val shadowBatch =
            ModelBatch(device).apply {
                defaultPipelineProvider = ShadowMaterialPipelineProvider()
                this.depthFormat = shadowMap.format
            }

        val msaaTarget = renderTarget(preferredFormat, SAMPLE_COUNT)
        val depthTarget = renderTarget(depthFormat, SAMPLE_COUNT)
        val clearColor = graphics.surfaceColor(Color.BLACK)

        onResize { width, height ->
            camera.virtualWidth = width.toFloat()
            camera.virtualHeight = height.toFloat()
            camera.update()
        }

        addFlyController(camera, 0.005f)

        var time = 0f
        onUpdate { dt ->
            time += dt.seconds
            if (input.isKeyJustPressed(Key.NUM1)) {
                stoneLayer.antiTilingStrength = if (stoneLayer.antiTilingStrength > 0f) 0f else 1f
            }
            if (input.isKeyJustPressed(Key.NUM2)) {
                val sharpness = if (floorMaterial.heightBlendSharpness > 0f) 0f else 0.8f
                floorMaterial.heightBlendSharpness = sharpness
                wallMaterial.heightBlendSharpness = sharpness
            }
            if (input.isKeyJustPressed(Key.NUM3)) {
                val variation = if (floorMaterial.macroVariation > 0f) 0f else 0.15f
                floorMaterial.macroVariation = variation
                wallMaterial.macroVariation = variation
            }
            torches.forEachIndexed { i, torch ->
                val flicker = sin(time * 9f + i * 2.1f) * 0.5f + sin(time * 23f + i) * 0.5f
                torch.intensity = (if (i < 2) 30f else 18f) * (0.85f + flicker * 0.15f)
            }
            floor.update(dt)
            blocks.fastForEach { it.update(dt) }
        }

        onUpdate { dt ->
            renderFrame("Layered Material Command Encoder") { frame, commandEncoder ->
                camera.update()
                shadowMap.update(lightDirection, camera)
                shadowMap.render(commandEncoder, shadowBatch, blocks, dt)

                val mainPass =
                    commandEncoder.beginRenderPass(
                        RenderPassDescriptor(
                            listOf(
                                RenderPassColorAttachmentDescriptor(
                                    view = msaaTarget.view,
                                    loadOp = LoadOp.CLEAR,
                                    storeOp = StoreOp.DISCARD,
                                    clearColor = clearColor,
                                    resolveTarget = frame,
                                )
                            ),
                            depthStencilAttachment = depthTarget.depthAttachment(),
                            label = "Main Render Pass",
                        )
                    )
                modelBatch.render(floor, camera, environment)
                blocks.fastForEach { modelBatch.render(it, camera, environment) }
                modelBatch.flush(mainPass, camera, dt)
                mainPass.end()
                mainPass.release()
            }
        }

        onRelease {
            modelBatch.release()
            shadowBatch.release()
            environment.release()
            shadowMap.release()
            floorMesh.release()
            blockMesh.release()
            floorMaterial.release()
            wallMaterial.release()
            textures.fastForEach { it.release() }
            controlTexture.release()
        }
    }

    private class LayerPixmaps(val baseColor: Pixmap, val normal: Pixmap, val orm: Pixmap)

    private fun layerPixmaps(
        size: Int,
        normalStrength: Float,
        sample: (u: Float, v: Float, out: FloatArray) -> Unit,
    ): LayerPixmaps {
        val baseColor = Pixmap(size, size)
        val normal = Pixmap(size, size)
        val orm = Pixmap(size, size)
        val heights = FloatArray(size * size)
        val texel = FloatArray(7)
        for (y in 0 until size) {
            for (x in 0 until size) {
                sample(x / size.toFloat(), y / size.toFloat(), texel)
                val height = texel[6]
                heights[x + y * size] = height
                baseColor.write(x, y, texel[0], texel[1], texel[2], height)
                orm.write(x, y, texel[3], texel[4], texel[5], height)
            }
        }
        for (y in 0 until size) {
            for (x in 0 until size) {
                val dx =
                    heights[(x + 1) % size + y * size] - heights[(x - 1 + size) % size + y * size]
                val dy =
                    heights[x + ((y + 1) % size) * size] - heights[x + ((y - 1 + size) % size) * size]
                val nx = -dx * normalStrength
                val ny = -dy * normalStrength
                val length = sqrt(nx * nx + ny * ny + 1f)
                normal.write(
                    x,
                    y,
                    nx / length * 0.5f + 0.5f,
                    ny / length * 0.5f + 0.5f,
                    1f / length * 0.5f + 0.5f,
                    1f,
                )
            }
        }
        return LayerPixmaps(baseColor, normal, orm)
    }

    private fun flagstones(size: Int): LayerPixmaps {
        val cells = 5
        return layerPixmaps(size, 6f) { u, v, out ->
            val px = u * cells
            val py = v * cells
            val cx = floor(px).toInt()
            val cy = floor(py).toInt()
            var nearest = Float.MAX_VALUE
            var second = Float.MAX_VALUE
            var id = 0
            for (oy in -1..1) {
                for (ox in -1..1) {
                    val gx = cx + ox
                    val gy = cy + oy
                    val fx = gx + 0.15f + 0.7f * hash(wrap(gx, cells), wrap(gy, cells), 1)
                    val fy = gy + 0.15f + 0.7f * hash(wrap(gx, cells), wrap(gy, cells), 2)
                    val d = sqrt((px - fx) * (px - fx) + (py - fy) * (py - fy))
                    if (d < nearest) {
                        second = nearest
                        nearest = d
                        id = wrap(gx, cells) + wrap(gy, cells) * cells
                    } else if (d < second) {
                        second = d
                    }
                }
            }
            val edge = smoothstep(0.02f, 0.12f, second - nearest)
            val surface = fbm(u, v, 8, 4)
            val stoneShade = 0.32f + 0.16f * hash(id, 0, 3) + 0.12f * surface
            val mortar = 0.12f + 0.05f * surface
            val shade = mix(mortar, stoneShade, edge)
            out[0] = shade * 1.02f
            out[1] = shade
            out[2] = shade * 0.94f
            out[3] = 0.35f + 0.65f * edge
            out[4] = mix(0.95f, 0.6f + 0.25f * surface, edge)
            out[5] = 0f
            out[6] = edge * (0.75f + 0.25f * surface)
        }
    }

    private fun dirt(size: Int): LayerPixmaps =
        layerPixmaps(size, 3f) { u, v, out ->
            val n = fbm(u, v, 6, 5)
            val pebbles = smoothstep(0.72f, 0.8f, fbm(u + 0.37f, v + 0.11f, 24, 2))
            val shade = 0.22f + 0.16f * n + 0.1f * pebbles
            out[0] = shade * 1.3f
            out[1] = shade * 0.9f
            out[2] = shade * 0.55f
            out[3] = 0.8f + 0.2f * n
            out[4] = 0.95f - 0.15f * pebbles
            out[5] = 0f
            out[6] = 0.2f + 0.25f * n + 0.3f * pebbles
        }

    private fun moss(size: Int): LayerPixmaps =
        layerPixmaps(size, 4f) { u, v, out ->
            val clumps = fbm(u, v, 8, 5)
            val fibers = fbm(u + 0.5f, v + 0.25f, 32, 2)
            val shade = 0.1f + 0.18f * clumps + 0.06f * fibers
            out[0] = shade * 0.55f
            out[1] = shade * 1.15f
            out[2] = shade * 0.3f
            out[3] = 0.6f + 0.4f * clumps
            out[4] = 0.9f
            out[5] = 0f
            out[6] = smoothstep(0.3f, 0.75f, clumps) * 0.8f + fibers * 0.2f
        }

    private fun bricks(size: Int): LayerPixmaps {
        val rows = 4
        val columns = 2
        return layerPixmaps(size, 6f) { u, v, out ->
            val row = floor(v * rows).toInt()
            val bu = u * columns + if (row % 2 == 0) 0f else 0.5f
            val column = floor(bu).toInt()
            val fu = bu - column
            val fv = v * rows - row
            val edge =
                smoothstep(0f, 0.06f, min(min(fu, 1f - fu) * 0.5f, min(fv, 1f - fv) * 0.25f) * 4f)
            val surface = fbm(u, v, 8, 4)
            val brickShade = 0.3f + 0.12f * hash(wrap(column, columns), row, 5) + 0.1f * surface
            val shade = mix(0.1f, brickShade, edge)
            out[0] = shade * 1.15f
            out[1] = shade * 0.95f
            out[2] = shade * 0.85f
            out[3] = 0.4f + 0.6f * edge
            out[4] = mix(0.95f, 0.7f + 0.2f * surface, edge)
            out[5] = 0f
            out[6] = edge * (0.8f + 0.2f * surface)
        }
    }

    private fun floorControl(size: Int): Pixmap {
        val pixmap = Pixmap(size, size)
        val half = ROOM_SIZE * 0.5f
        for (y in 0 until size) {
            for (x in 0 until size) {
                val u = x / (size - 1f)
                val v = y / (size - 1f)
                val wx = (u - 0.5f) * ROOM_SIZE
                val wz = (v - 0.5f) * ROOM_SIZE
                val pathCenter = sin(wz * 0.35f) * 3f
                val pathNoise = fbm(u, v, 4, 3) - 0.5f
                val dirt =
                    max(1f - smoothstep(1f, 3f, abs(wx - pathCenter) + pathNoise * 3f), 0f) * 0.9f
                val wallDistance = min(half - abs(wx), half - abs(wz))
                val moss =
                    (1f - smoothstep(1f, 4f, wallDistance + (fbm(u, v, 6, 3) - 0.5f) * 5f)) * 0.9f
                val puddle =
                    smoothstep(0.6f, 0.7f, fbm(u + 0.3f, v + 0.7f, 3, 3)) *
                        smoothstep(3f, 4f, wallDistance)
                pixmap.write(x, y, 0.5f, dirt, moss, puddle * 0.9f)
            }
        }
        return pixmap
    }

    private fun Pixmap.write(x: Int, y: Int, r: Float, g: Float, b: Float, a: Float) {
        val i = (x + y * width) * 4
        pixels[i] = (r.coerceIn(0f, 1f) * 255f).toInt().toByte()
        pixels[i + 1] = (g.coerceIn(0f, 1f) * 255f).toInt().toByte()
        pixels[i + 2] = (b.coerceIn(0f, 1f) * 255f).toInt().toByte()
        pixels[i + 3] = (a.coerceIn(0f, 1f) * 255f).toInt().toByte()
    }

    private fun wrap(value: Int, period: Int): Int = ((value % period) + period) % period

    private fun hash(x: Int, y: Int, seed: Int): Float {
        var h = x * 374761393 + y * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFFFF) / 16777215f
    }

    private fun valueNoise(u: Float, v: Float, period: Int, seed: Int): Float {
        val px = u * period
        val py = v * period
        val ix = floor(px).toInt()
        val iy = floor(py).toInt()
        val fx = px - ix
        val fy = py - iy
        val sx = fx * fx * (3f - 2f * fx)
        val sy = fy * fy * (3f - 2f * fy)
        val x0 = wrap(ix, period)
        val x1 = wrap(ix + 1, period)
        val y0 = wrap(iy, period)
        val y1 = wrap(iy + 1, period)
        val a = hash(x0, y0, seed)
        val b = hash(x1, y0, seed)
        val c = hash(x0, y1, seed)
        val d = hash(x1, y1, seed)
        return mix(mix(a, b, sx), mix(c, d, sx), sy)
    }

    private fun fbm(u: Float, v: Float, period: Int, octaves: Int): Float {
        var sum = 0f
        var amplitude = 0.5f
        var total = 0f
        var frequency = period
        for (i in 0 until octaves) {
            sum += valueNoise(u, v, frequency, i + 7) * amplitude
            total += amplitude
            amplitude *= 0.5f
            frequency *= 2
        }
        return sum / total
    }

    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    companion object {
        private const val SAMPLE_COUNT = 4
        private const val TEXTURE_SIZE = 256
        private const val CONTROL_SIZE = 128
        private const val ROOM_SIZE = 24f
    }
}
