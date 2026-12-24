package com.littlekt

import com.littlekt.async.KtScope
import com.littlekt.file.JvmKeyValueStorage
import com.littlekt.graphics.Color
import com.littlekt.graphics.OrthographicCamera
import com.littlekt.graphics.fullIndexedMesh
import com.littlekt.graphics.g2d.SpriteBatch
import com.littlekt.graphics.g2d.shape.ShapeRenderer
import com.littlekt.graphics.webgpu.Backend
import com.littlekt.graphics.webgpu.RenderPassDescriptor
import com.littlekt.graphics.webgpu.colorAttachment
import com.littlekt.input.Key
import com.littlekt.input.Pointer
import com.littlekt.log.Logger
import ffi.LibraryLoader
import java.io.File
import javax.imageio.ImageIO
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class HeadlessContextTests {

    private class SquareGame(context: Context) : ContextListener(context) {
        var x = 10f
        var clicks = 0
        var lastClickX = 0
        var drawn = 0
        var released = false
        var delayedAt = -1
        var justPressed = 0

        override suspend fun Context.start() {
            configureSurfaceOnResize()
            graphics.configureSurface()
            val batch = SpriteBatch(graphics.device, graphics, graphics.preferredFormat)
            val shapes = ShapeRenderer(batch)
            val camera = OrthographicCamera(graphics.width, graphics.height)
            onResize { width, height -> camera.ortho(width, height) }
            KtScope.launch {
                delay(500)
                delayedAt = stats.frames
            }
            onUpdate {
                if (input.isKeyPressed(Key.D)) x += 2f
                if (input.isKeyJustPressed(Key.D)) justPressed++
                if (input.isJustTouched(Pointer.MOUSE_LEFT)) {
                    clicks++
                    lastClickX = input.x
                }
                if (input.isKeyJustPressed(Key.ESCAPE)) close()
                renderFrame { frame, commandEncoder ->
                    drawn++
                    camera.update()
                    val pass =
                        commandEncoder.beginRenderPass(
                            RenderPassDescriptor(colorAttachment(frame, Color.BLUE))
                        )
                    batch.begin()
                    shapes.filledRectangle(x, 10f, 20f, 20f, color = Color.RED)
                    batch.flush(pass, camera.viewProjection)
                    batch.end()
                    pass.end()
                    pass.release()
                }
            }
            onRelease {
                batch.release()
                released = true
            }
        }
    }

    private val hasGpu: Boolean by lazy {
        LibraryLoader.load()
        try {
            createInstance(Backend.ALL).requestAdapter(PowerPreference.HIGH_POWER, null)
            true
        } catch (e: IllegalStateException) {
            println("Skipped without a GPU: ${e.message}")
            false
        }
    }

    private fun run(script: HeadlessContext.(SquareGame) -> Unit): SquareGame {
        lateinit var game: SquareGame
        runHeadless(
            {
                width = 100
                height = 60
            },
            { SquareGame(it).also { game = it } },
        ) {
            script(game)
        }
        return game
    }

    @Test
    fun drawsFramesThatCanBeRead() {
        if (!hasGpu) return
        val game = run {
            step()
            val pixmap = capture()
            assertEquals(100, pixmap.width)
            assertEquals(60, pixmap.height)
            assertContentEquals(byteArrayOf(0, 0, -1, -1), pixmap.pixels.toArray().copyOf(4))
            val red = pixmap.pixels.toArray().toList().chunked(4).count { it[0] == (-1).toByte() }
            assertEquals(400, red)
        }
        assertTrue(game.released)
    }

    @Test
    fun uploadsMeshesThatGrow() {
        if (!hasGpu) return
        run {
            val mesh =
                fullIndexedMesh(graphics.device) {
                    repeat(1002) {
                        addVertex { position.set(it.toFloat(), 0f, 0f) }
                        if (it % 3 == 2) addTriIndices(it - 2, it - 1, it)
                    }
                }
            mesh.geometry.skip(1500)
            mesh.geometry.addTriIndices(0, 1, 2)
            mesh.update()
            mesh.release()
        }
    }

    @Test
    fun sameInputDrawsTheSameFrame() {
        if (!hasGpu) return
        fun frame(): ByteArray {
            lateinit var pixels: ByteArray
            run {
                press(Key.D, 15)
                pixels = capture().pixels.toArray()
            }
            return pixels
        }
        assertContentEquals(frame(), frame())
    }

    @Test
    fun sendsKeysAndClicks() {
        if (!hasGpu) return
        run { game ->
            press(Key.D, 5)
            assertEquals(20f, game.x)
            assertEquals(1, game.justPressed)
            click(40f, 20f)
            assertEquals(1, game.clicks)
            assertEquals(40, game.lastClickX)
            assertFalse(input.isTouching)
        }
    }

    @Test
    fun skipsDrawingButNotUpdates() {
        if (!hasGpu) return
        run { game ->
            step()
            input.keyDown(Key.D)
            skip(20)
            assertEquals(50f, game.x)
            assertEquals(1, game.drawn)
            step()
            assertEquals(2, game.drawn)
        }
    }

    @Test
    fun delaysFollowTheGameClock() {
        if (!hasGpu) return
        run { game ->
            step(60)
            assertTrue(game.delayedAt in 29..31, "resumed at ${game.delayedAt}")
        }
    }

    @Test
    fun resizesTheFrame() {
        if (!hasGpu) return
        run {
            step()
            resize(300, 200)
            step()
            assertEquals(300, capture().width)
        }
    }

    @Test
    fun stopsOnceClosed() {
        if (!hasGpu) return
        run {
            press(Key.ESCAPE)
            step(10)
            assertTrue(closed)
            assertEquals(1, frame)
        }
    }

    @Test
    fun storesStringsBeforeItEnds() {
        if (!hasGpu) return
        val dir = createTempDirectory("littlekt").toFile()
        try {
            runHeadless({ storageDir = dir.path }, { SquareGame(it) }) {
                kvStorage.store("hero", "level 7")
            }
            val stored = JvmKeyValueStorage(Logger("HeadlessContextTests"), dir.path)
            assertEquals("level 7", stored.loadString("hero"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun failsWhenAConditionIsNeverMet() {
        if (!hasGpu) return
        assertFailsWith<IllegalStateException> { run { stepUntil(50.milliseconds) { false } } }
    }

    @Test
    fun runsTextScripts() {
        if (!hasGpu) return
        val file = File.createTempFile("littlekt", ".png")
        try {
            run { game ->
                var called = ""
                runScript(
                    """
                    # walk right
                    press d 5
                    click 30 20
                    say hello there
                    shot ${file.path}
                    """,
                    mapOf("say" to { called = it }),
                )
                assertEquals(20f, game.x)
                assertEquals(1, game.clicks)
                assertEquals("hello there", called)
                assertEquals(100, ImageIO.read(file).width)
                val failure = assertFailsWith<IllegalStateException> { runScript("step\njump") }
                assertEquals("Line 2 failed: jump", failure.message)
            }
        } finally {
            file.delete()
        }
    }
}
