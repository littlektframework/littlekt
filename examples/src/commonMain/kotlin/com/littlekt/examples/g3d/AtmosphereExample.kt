package com.littlekt.examples.g3d

import com.littlekt.Context
import com.littlekt.ContextListener
import com.littlekt.configureSurfaceOnResize
import com.littlekt.examples.*
import com.littlekt.file.gltf.GltfLoaderPbrConfig
import com.littlekt.file.gltf.GltfModelConfig
import com.littlekt.file.vfs.TextureOptions
import com.littlekt.file.vfs.readGltfModel
import com.littlekt.file.vfs.readTexture
import com.littlekt.graph.node.ui.Control
import com.littlekt.graph.node.ui.column
import com.littlekt.graph.node.ui.label
import com.littlekt.graph.sceneGraph
import com.littlekt.graphics.Color
import com.littlekt.graphics.PerspectiveCamera
import com.littlekt.graphics.Tonemapper
import com.littlekt.graphics.fullIndexedMesh
import com.littlekt.graphics.g3d.MeshNode
import com.littlekt.graphics.g3d.MeshPrimitive
import com.littlekt.graphics.g3d.ModelBatch
import com.littlekt.graphics.g3d.Node3D
import com.littlekt.graphics.g3d.PBREnvironment
import com.littlekt.graphics.g3d.light.AmbientLight
import com.littlekt.graphics.g3d.light.DirectionalLight
import com.littlekt.graphics.g3d.light.PointLight
import com.littlekt.graphics.g3d.material.PBRMaterial
import com.littlekt.graphics.g3d.util.PBRMaterialPipelineProvider
import com.littlekt.graphics.generate
import com.littlekt.graphics.postprocess.AmbientOcclusionEffect
import com.littlekt.graphics.postprocess.ColorGrade
import com.littlekt.graphics.postprocess.ColorGradeEffect
import com.littlekt.graphics.postprocess.FogEffect
import com.littlekt.graphics.postprocess.PostProcessor
import com.littlekt.graphics.postprocess.VignetteEffect
import com.littlekt.graphics.webgpu.*
import com.littlekt.input.Key
import com.littlekt.math.Vec3f
import com.littlekt.math.geom.degrees
import com.littlekt.renderFrame
import com.littlekt.renderTarget
import com.littlekt.resources.Textures
import com.littlekt.util.datastructure.fastForEach
import com.littlekt.util.seconds
import com.littlekt.util.toString
import kotlin.math.sin

/**
 * An example of a dark, torch lit ruin seen from above like an action RPG, with
 * [AmbientOcclusionEffect], height & distance [FogEffect], and a [ColorGradeEffect] baked from a
 * [ColorGrade]. Press `1`, `2` & `3` to toggle each, `4` to show only the occlusion, and `PgUp` &
 * `PgDn` to change the grade strength.
 *
 * @author Colton Daily
 * @date 12/2/2026
 */
class AtmosphereExample(context: Context) : ContextListener(context) {

    override suspend fun Context.start() {
        addStatsHandler()
        addCloseOnEsc()
        configureSurfaceOnResize()
        val device = graphics.device
        val preferredFormat = graphics.preferredFormat
        val hdrTarget = renderTarget(TextureFormat.RGBA16_FLOAT)
        val depthTarget = renderTarget(TextureFormat.DEPTH24_PLUS_STENCIL8)

        val camera = PerspectiveCamera(graphics.width, graphics.height)
        camera.fov = 45.degrees
        camera.near = 0.5f
        camera.far = 120f
        camera.translate(0f, 16f, 14f)
        camera.lookAt(0f, 0f, -2f)

        val torches =
            listOf(
                    Vec3f(-6f, 1.4f, -4f),
                    Vec3f(6f, 1.4f, -4f),
                    Vec3f(-6f, 1.4f, 4f),
                    Vec3f(6f, 1.4f, 4f),
                    Vec3f(0f, 1.4f, -14f),
                )
                .map { PointLight(it, Color(1f, 0.55f, 0.2f), intensity = 18f, range = 9f) }
        val environment =
            PBREnvironment(device).apply {
                setDirectionalLight(
                    DirectionalLight(
                        color = Color(0.55f, 0.65f, 1f),
                        direction = Vec3f(-0.4f, -1f, -0.3f),
                        intensity = 0.6f,
                    )
                )
                setAmbientLight(AmbientLight(Color(0.08f, 0.08f, 0.1f)))
                torches.fastForEach { addPointLight(it) }
            }

        val ao = AmbientOcclusionEffect(device)
        val fog =
            FogEffect(device).apply {
                color = Color(0.02f, 0.03f, 0.045f)
                density = 0.015f
                startDistance = 12f
                heightDensity = 0.12f
                heightFalloff = 0.7f
                baseHeight = 0.3f
            }
        val tonemapper = Tonemapper(device, preferredFormat)
        val colorGrade =
            ColorGradeEffect(device).apply {
                bake(
                    ColorGrade().apply {
                        lift.set(0f, 0.005f, 0.02f)
                        gain.set(1.06f, 1f, 0.9f)
                        contrast = 1.12f
                        saturation = 0.82f
                        temperature = 0.1f
                    }
                )
            }
        val vignette = VignetteEffect(device).apply { intensity = 0.5f }
        val postProcessor =
            PostProcessor(device).apply { effects += listOf(ao, fog, tonemapper, colorGrade, vignette) }

        val models = mutableListOf<Node3D>()
        val stoneMaterial =
            PBRMaterial(
                device,
                metallicFactor = 0f,
                roughnessFactor = 0.9f,
                baseColorTexture = Textures.textureWhite,
                baseColorFactor = Color(0.55f, 0.52f, 0.48f, 1f),
            )
        val cubeMesh = fullIndexedMesh().generate { cube { origin.set(-0.5f, 0f, -0.5f) } }
        fun block(x: Float, z: Float, sizeX: Float, sizeY: Float, sizeZ: Float) {
            models +=
                MeshNode(listOf(MeshPrimitive(cubeMesh, stoneMaterial))).apply {
                    scale(sizeX, sizeY, sizeZ)
                    translate(x, 0f, z)
                }
        }
        for (i in 0 until 4) {
            block(-6f, -12f + i * 6f, 1f, 4f, 1f)
            block(6f, -12f + i * 6f, 1f, 4f, 1f)
        }
        block(0f, -16f, 14f, 3f, 1f)
        block(-9f, -4f, 1f, 1.5f, 12f)
        block(9f, 2f, 1f, 1.2f, 10f)
        block(-2.5f, 2.5f, 1f, 1f, 1f)
        block(-1.6f, 2.8f, 0.8f, 0.8f, 0.8f)
        block(-2.2f, 3.6f, 0.6f, 0.6f, 0.6f)
        block(3f, -6f, 2f, 0.4f, 2f)
        block(3f, -6f, 1.2f, 0.8f, 1.2f)

        val emberMesh = fullIndexedMesh().generate { uvSphere { radius = 0.15f } }
        val emberMaterial =
            PBRMaterial(
                device,
                metallicFactor = 0f,
                baseColorTexture = Textures.textureWhite,
                baseColorFactor = Color(0.05f, 0.05f, 0.05f, 1f),
                emissiveFactor = Vec3f(8f, 3.5f, 1f),
                castShadows = false,
            )
        torches.fastForEach { torch ->
            models +=
                MeshNode(listOf(MeshPrimitive(emberMesh, emberMaterial))).apply {
                    translate(torch.position)
                }
        }

        val fox =
            resourcesVfs["models/Fox.glb"]
                .readGltfModel(
                    config = GltfLoaderPbrConfig(GltfModelConfig(castShadows = true, skinned = true))
                )
                .apply {
                    scale(0.02f)
                    translate(0f, 0f, 0f)
                    enableAnimation(1)
                }
        models += fox

        val checkered =
            resourcesVfs["checkered.png"].readTexture(
                options =
                    TextureOptions(
                        format = preferredFormat.toSRGB(),
                        samplerDescriptor =
                            SamplerDescriptor(
                                addressModeU = AddressMode.REPEAT,
                                addressModeV = AddressMode.REPEAT,
                            ),
                    )
            )
        val floorMesh =
            fullIndexedMesh().generate {
                vertexModFun = { uv.set(position.x * 0.5f, position.z * 0.5f) }
                grid {
                    sizeX = 80f
                    sizeY = 80f
                }
            }
        val floorMaterial =
            PBRMaterial(
                device,
                metallicFactor = 0f,
                roughnessFactor = 0.95f,
                baseColorTexture = checkered,
                baseColorFactor = Color(0.4f, 0.38f, 0.35f, 1f),
                castShadows = false,
            )
        val floor = MeshNode(listOf(MeshPrimitive(floorMesh, floorMaterial)))

        val modelBatch =
            ModelBatch(device).apply {
                addPipelineProvider(PBRMaterialPipelineProvider())
                colorFormat = hdrTarget.format
                depthFormat = depthTarget.format
            }

        val graph =
            sceneGraph(this) {
                    column {
                        anchor(Control.AnchorLayout.TOP_LEFT)
                        marginLeft = 10f
                        label { onUpdate { text = "Ambient occlusion (1): ${onOff(ao.enabled)}" } }
                        label { onUpdate { text = "Fog (2): ${onOff(fog.enabled)}" } }
                        label { onUpdate { text = "Color grade (3): ${onOff(colorGrade.enabled)}" } }
                        label { onUpdate { text = "Show occlusion (4): ${onOff(ao.showOcclusion)}" } }
                        label {
                            onUpdate {
                                text = "Grade strength (PgUp/PgDn): ${colorGrade.strength.toString(2)}"
                            }
                        }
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

        var time = 0f
        onUpdate { dt ->
            time += dt.seconds
            if (input.isKeyJustPressed(Key.NUM1)) ao.enabled = !ao.enabled
            if (input.isKeyJustPressed(Key.NUM2)) fog.enabled = !fog.enabled
            if (input.isKeyJustPressed(Key.NUM3)) colorGrade.enabled = !colorGrade.enabled
            if (input.isKeyJustPressed(Key.NUM4)) ao.showOcclusion = !ao.showOcclusion
            if (input.isKeyJustPressed(Key.PAGE_UP)) {
                colorGrade.strength = (colorGrade.strength + 0.1f).coerceAtMost(1f)
            }
            if (input.isKeyJustPressed(Key.PAGE_DOWN)) {
                colorGrade.strength = (colorGrade.strength - 0.1f).coerceAtLeast(0f)
            }
            torches.forEachIndexed { i, torch ->
                torch.intensity = 18f + sin(time * 9f + i * 1.7f) * 2f + sin(time * 23f + i) * 1.5f
            }
            models.fastForEach { it.update(dt) }
            floor.update(dt)
        }

        onUpdate { dt ->
            renderFrame("Atmosphere Command Encoder") { frame, commandEncoder ->
                camera.update()
                val scenePass =
                    commandEncoder.beginRenderPass(
                        RenderPassDescriptor(
                            colorAttachment(hdrTarget.view, Color.BLACK),
                            depthStencilAttachment = depthTarget.depthAttachment(),
                            label = "Scene Render Pass",
                        )
                    )
                modelBatch.render(floor, camera, environment)
                models.fastForEach { modelBatch.render(it, camera, environment) }
                modelBatch.flush(scenePass, camera, dt)
                scenePass.end()
                scenePass.release()

                ao.renderOcclusion(
                    commandEncoder,
                    depthTarget.depthView,
                    camera,
                    hdrTarget.width,
                    hdrTarget.height,
                )
                fog.setDepthTexture(0, depthTarget.depthView)
                fog.setCamera(camera)
                postProcessor.process(commandEncoder, hdrTarget.view, hdrTarget.width, hdrTarget.height)
                val postPass =
                    commandEncoder.beginRenderPass(
                        RenderPassDescriptor(colorAttachment(frame), label = "Post Process Render Pass")
                    )
                postProcessor.render(postPass, preferredFormat)
                postPass.end()
                postPass.release()

                graph.update(dt)
                graph.render(
                    commandEncoder,
                    RenderPassDescriptor(colorAttachment(frame), label = "UI Render Pass"),
                )
            }
        }

        onRelease {
            graph.release()
            fox.release()
            modelBatch.release()
            environment.release()
            postProcessor.release()
            ao.release()
            fog.release()
            tonemapper.release()
            colorGrade.release()
            vignette.release()
            cubeMesh.release()
            stoneMaterial.release()
            emberMesh.release()
            emberMaterial.release()
            floorMesh.release()
            floorMaterial.release()
            checkered.release()
        }
    }

    private fun onOff(value: Boolean): String = if (value) "on" else "off"
}
