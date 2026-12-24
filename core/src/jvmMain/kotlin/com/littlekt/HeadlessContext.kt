package com.littlekt

import com.littlekt.async.KtScope
import com.littlekt.async.MainDispatcher
import com.littlekt.async.mainThread
import com.littlekt.audio.Audio
import com.littlekt.audio.SilentAudio
import com.littlekt.file.ByteBuffer
import com.littlekt.file.JvmApplicationVfs
import com.littlekt.file.JvmKeyValueStorage
import com.littlekt.file.JvmResourcesVfs
import com.littlekt.file.JvmUrlVfs
import com.littlekt.file.KeyValueStorage
import com.littlekt.file.Vfs
import com.littlekt.file.vfs.VfsFile
import com.littlekt.graphics.Cursor
import com.littlekt.graphics.Pixmap
import com.littlekt.graphics.SystemCursor
import com.littlekt.graphics.webgpu.Adapter
import com.littlekt.graphics.webgpu.AlphaMode
import com.littlekt.graphics.webgpu.Backend
import com.littlekt.graphics.webgpu.Device
import com.littlekt.graphics.webgpu.HeadlessSurface
import com.littlekt.graphics.webgpu.PresentMode
import com.littlekt.graphics.webgpu.Surface
import com.littlekt.graphics.webgpu.SurfaceCapabilities
import com.littlekt.graphics.webgpu.SurfaceConfiguration
import com.littlekt.graphics.webgpu.TextureFormat
import com.littlekt.graphics.webgpu.TextureUsage
import com.littlekt.graphics.writePng
import com.littlekt.input.HeadlessInput
import com.littlekt.input.Key
import com.littlekt.input.Pointer
import com.littlekt.log.Logger
import com.littlekt.resources.internal.InternalResources
import com.littlekt.util.Clipboard
import com.littlekt.util.datastructure.fastForEach
import com.littlekt.util.virtualNow
import com.littlekt.wgpu.LibraryLoader
import com.littlekt.wgpu.wgpuInstanceRelease
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlinx.coroutines.runBlocking

private const val MAX_TASKS_PER_FRAME = 10_000

/** Properties of a [HeadlessContext]. */
class HeadlessProps {
    var width: Int = 960
    var height: Int = 540
    var title: String = "LittleKt"

    /** The time that passes in the game each frame, however long the frame takes to run. */
    var frameTime: Duration = 1.seconds / 60

    /** The format of the frames. */
    var format: TextureFormat = TextureFormat.BGRA8_UNORM_SRGB

    /** Bitmask for backends. Defaults to [Backend.ALL]. */
    var preferredBackends = Backend.ALL
    var powerPreference = PowerPreference.HIGH_POWER
    var loadInternalResources: Boolean = true

    /** The directory of [Context.kvStorage], or `null` to only keep it in memory. */
    var storageDir: String? = null
}

/** @see HeadlessProps */
class HeadlessConfiguration(
    override val title: String,
    val width: Int,
    val height: Int,
    val frameTime: Duration,
    val format: TextureFormat,
    val preferredBackends: Backend,
    val powerPreference: PowerPreference,
    override val loadInternalResources: Boolean,
    val storageDir: String?,
) : ContextConfiguration() {
    init {
        require(width > 0 && height > 0) { "width and height must be greater than 0!" }
        require(frameTime > Duration.ZERO) { "frameTime must be greater than 0!" }
    }
}

/**
 * Runs a game without a window and drives it from [script]. Frames only run when the script asks
 * for them and are drawn to a texture that can be saved. The game is released once the script ends.
 *
 * ```
 * runHeadless({ width = 1280; height = 720 }, { MyGame(it) }) {
 *     step(60)
 *     press(Key.SPACE)
 *     capture("shots/jump.png")
 * }
 * ```
 */
fun runHeadless(
    props: HeadlessProps.() -> Unit = {},
    game: (app: Context) -> ContextListener,
    script: HeadlessContext.() -> Unit,
) {
    LibraryLoader.load()
    val configuration =
        HeadlessProps().apply(props).run {
            HeadlessConfiguration(
                title,
                width,
                height,
                frameTime,
                format,
                preferredBackends,
                powerPreference,
                loadInternalResources,
                storageDir,
            )
        }
    HeadlessContext(configuration, script).start(game)
}

/**
 * A [Context] without a window. See [runHeadless].
 *
 * @author Colton Daily
 * @date 12/22/2026
 */
class HeadlessContext
internal constructor(
    override val configuration: HeadlessConfiguration,
    private val script: HeadlessContext.() -> Unit,
) : Context() {
    private val silentAudio = SilentAudio()

    override val stats: AppStats = AppStats()
    override val graphics: HeadlessGraphics = HeadlessGraphics(configuration)
    override val logger: Logger = Logger(configuration.title)
    override val input: HeadlessInput = HeadlessInput()
    override val window: Window = HeadlessWindow(this)
    override val audio: Audio
        get() = silentAudio

    override val vfsResources: Vfs = JvmResourcesVfs(this, logger)
    override val vfsUrl: Vfs = JvmUrlVfs(this, logger)
    override val vfsApplication: Vfs = JvmApplicationVfs(this, logger, ".")
    override val resourcesVfs: VfsFile
        get() = vfsResources.root

    override val urlVfs: VfsFile
        get() = vfsUrl.root

    override val applicationVfs: VfsFile
        get() = vfsApplication.root

    override val kvStorage: KeyValueStorage =
        configuration.storageDir?.let { JvmKeyValueStorage(logger, it) } ?: MemoryKeyValueStorage()

    override val platform: Platform = Platform.DESKTOP
    override val clipboard: Clipboard = MemoryClipboard()

    /** The time that has passed in the game. */
    var time: Duration = Duration.ZERO
        private set

    /** The number of frames that have run. */
    var frame: Int = 0
        private set

    /** `true` once the game has called [close]. */
    var closed: Boolean = false
        private set

    private var resizePending = true

    override fun start(build: (app: Context) -> ContextListener) {
        setClock()
        try {
            KtScope.initiate()
            mainThread = Thread.currentThread()
            graphics.create()
            runBlocking {
                if (configuration.loadInternalResources) {
                    InternalResources.createInstance(this@HeadlessContext)
                    InternalResources.INSTANCE.load()
                }
                build(this@HeadlessContext).run { start() }
            }
            script()
            runBlocking { releaseCalls.fastForEach { release -> release() } }
            destroy()
        } finally {
            virtualNow = Double.NaN
        }
    }

    /** Runs [frames] frames. Stops early if the game closes. */
    fun step(frames: Int = 1) {
        repeat(frames) {
            if (closed) return
            runFrame()
        }
    }

    /**
     * Runs [frames] frames without drawing them, to get further into the game sooner. Only drawing
     * done with [renderFrame] is skipped.
     */
    fun skip(frames: Int) {
        graphics.headlessSurface.paused = true
        try {
            step(frames)
        } finally {
            graphics.headlessSurface.paused = false
        }
    }

    /**
     * Runs frames until [condition] is `true`, such as for assets to load.
     *
     * @param timeout how long to wait in real time before failing
     */
    fun stepUntil(timeout: Duration = 60.seconds, condition: () -> Boolean) {
        val end = System.nanoTime() + timeout.inWholeNanoseconds
        while (!condition()) {
            check(!closed) { "The game closed before the condition was met!" }
            check(System.nanoTime() < end) { "The condition wasn't met within $timeout!" }
            step()
            Thread.sleep(1)
        }
    }

    /** Holds [key] for [frames] frames and lets it go. */
    fun press(key: Key, frames: Int = 1) {
        input.keyDown(key)
        step(frames)
        input.keyUp(key)
        step()
    }

    /** Moves the mouse to [x], [y] and holds [pointer] for [frames] frames. */
    fun click(x: Float, y: Float, pointer: Pointer = Pointer.MOUSE_LEFT, frames: Int = 1) {
        input.moveTo(x, y)
        step()
        input.touchDown(pointer)
        step(frames)
        input.touchUp(pointer)
        step()
    }

    /** Resizes the frame. The game is told on the next frame. */
    fun resize(width: Int, height: Int) {
        require(width > 0 && height > 0) { "width and height must be greater than 0!" }
        graphics.width = width
        graphics.height = height
        resizePending = true
    }

    /** @return the last drawn frame */
    fun capture(): Pixmap = graphics.headlessSurface.read()

    /** Saves the last drawn frame to a PNG at [path]. */
    fun capture(path: String): File = File(path).also { capture().writePng(it) }

    override fun close() {
        closed = true
    }

    override fun destroy() {
        (kvStorage as? JvmKeyValueStorage)?.flush()
        super.destroy()
        graphics.release()
    }

    private fun runFrame() {
        time += configuration.frameTime
        frame++
        setClock()
        dt = configuration.frameTime
        if (resizePending) {
            resizePending = false
            resizeCalls.fastForEach { resize -> resize(graphics.width, graphics.height) }
        }
        MainDispatcher.INSTANCE.executePending(Duration.INFINITE, MAX_TASKS_PER_FRAME)
        silentAudio.update(dt)

        EngineStats.resetPerFrameCounts()
        input.update()
        stats.update(dt)
        updateCalls.fastForEach { update -> update(dt) }
        postUpdateCalls.fastForEach { postUpdate -> postUpdate(dt) }
        input.reset()
        if (postRunnableCalls.isNotEmpty()) {
            postRunnableCalls.fastForEach { postRunnable -> postRunnable() }
            postRunnableCalls.clear()
        }
    }

    private fun setClock() {
        virtualNow = time.toDouble(DurationUnit.MILLISECONDS)
    }
}

/**
 * The [Graphics] of a [HeadlessContext], drawing to a texture.
 *
 * @author Colton Daily
 * @date 12/22/2026
 */
class HeadlessGraphics internal constructor(private val configuration: HeadlessConfiguration) :
    Graphics, Releasable {
    private lateinit var instance: Instance
    internal val headlessSurface = HeadlessSurface(configuration.format)

    override var width: Int = configuration.width
        internal set

    override var height: Int = configuration.height
        internal set

    override val backBufferWidth: Int
        get() = width

    override val backBufferHeight: Int
        get() = height

    override val surface: Surface = Surface(headlessSurface)
    override lateinit var adapter: Adapter
        private set

    override lateinit var device: Device
        private set

    override val preferredFormat: TextureFormat = configuration.format
    override val surfaceCapabilities: SurfaceCapabilities = headlessSurface.capabilities
    override var presentMode: PresentMode = PresentMode.FIFO
        private set

    override fun configureSurface(
        usage: TextureUsage,
        format: TextureFormat,
        presentMode: PresentMode,
        alphaMode: AlphaMode,
    ) {
        this.presentMode = presentMode
        surface.configure(
            SurfaceConfiguration(device, usage, format, presentMode, alphaMode, width, height)
        )
    }

    internal fun create() {
        instance = createInstance(configuration.preferredBackends)
        adapter = instance.requestAdapter(configuration.powerPreference, null)
        device = runBlocking { adapter.requestDevice() }
    }

    override fun supportsExtension(extension: String): Boolean = false

    override fun setCursor(cursor: Cursor) = Unit

    override fun setCursor(cursor: SystemCursor) = Unit

    override fun release() {
        surface.release()
        device.queue.release()
        device.release()
        adapter.release()
        wgpuInstanceRelease(instance.segment)
    }
}

private class HeadlessWindow(private val context: HeadlessContext) : Window {
    override val capabilities =
        WindowCapabilities(
            resize = true,
            move = false,
            minimize = false,
            borderless = false,
            fullscreen = false,
            monitorSelection = false,
            closeRequests = false,
        )
    override val mode: WindowMode = WindowMode.Windowed
    override var title: String = context.configuration.title
    override val x: Int = 0
    override val y: Int = 0
    override val width: Int
        get() = context.graphics.width

    override val height: Int
        get() = context.graphics.height

    override val contentScale: Float = 1f
    override val focused: Boolean = true
    override val minimized: Boolean = false
    override val maximized: Boolean = false
    override val monitors: List<Monitor> = emptyList()
    override val primaryMonitor: Monitor? = null
    override val currentMonitor: Monitor? = null

    override fun setMode(mode: WindowMode): Boolean = mode == WindowMode.Windowed

    override fun setSize(width: Int, height: Int) = context.resize(width, height)

    override fun setPosition(x: Int, y: Int) = Unit

    override fun setSizeLimits(minWidth: Int?, minHeight: Int?, maxWidth: Int?, maxHeight: Int?) =
        Unit

    override fun minimize() = Unit

    override fun maximize() = Unit

    override fun restore() = Unit

    override fun focus() = Unit
}

private class MemoryClipboard : Clipboard {
    override var contents: String? = null
    override val hasContents: Boolean
        get() = !contents.isNullOrEmpty()
}

private class MemoryKeyValueStorage : KeyValueStorage {
    private val values = mutableMapOf<String, ByteArray>()

    override fun store(key: String, data: ByteArray): Boolean {
        values[key] = data.copyOf()
        return true
    }

    override fun store(key: String, data: String): Boolean = store(key, data.encodeToByteArray())

    override fun load(key: String): ByteBuffer? = values[key]?.let { ByteBuffer(it) }

    override fun loadString(key: String): String? = values[key]?.decodeToString()
}
