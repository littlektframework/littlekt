package com.littlekt.audio

import com.littlekt.HeadlessContext
import com.littlekt.util.datastructure.fastForEach
import kotlin.time.Duration
import kotlin.time.DurationUnit

/**
 * An [Audio] that plays nothing but keeps time, used by a [HeadlessContext].
 *
 * @author Colton Daily
 * @date 12/22/2026
 */
internal class SilentAudio : Audio {
    private val outputs = mutableListOf<SilentPcmOutput>()

    override var masterVolume: Float = 1f
    override val listener: AudioListener =
        object : AudioListener {
            override fun setPosition(x: Float, y: Float, z: Float) = Unit

            override fun setOrientation(
                forwardX: Float,
                forwardY: Float,
                forwardZ: Float,
                upX: Float,
                upY: Float,
                upZ: Float,
            ) = Unit
        }
    override val canSelectOutputDevice: Boolean = false
    override val outputDevices: List<String> = emptyList()
    override val outputDevice: String? = null

    override fun setOutputDevice(name: String?): Boolean = false

    override fun createPcmOutput(
        sampleRate: Int,
        channels: Int,
        bufferFrames: Int,
        bufferCount: Int,
        source: PcmSource,
    ): PcmOutput =
        SilentPcmOutput(PcmFiller(sampleRate, channels, bufferFrames, bufferCount, source)) {
                outputs -= it
            }
            .also { outputs += it }

    fun update(dt: Duration) {
        outputs.fastForEach { it.update(dt) }
    }
}

private class SilentPcmOutput(
    private val filler: PcmFiller,
    private val onRelease: (SilentPcmOutput) -> Unit,
) : PcmOutput {
    private var framesPlayed = 0.0

    override val sampleRate: Int
        get() = filler.sampleRate

    override val channels: Int
        get() = filler.channels

    override val bufferFrames: Int
        get() = filler.bufferFrames

    override val bufferCount: Int
        get() = filler.bufferCount

    override val latency: Duration
        get() = filler.latency

    override var volume: Float = 1f

    override var playing: Boolean = false
        private set

    override val framesWritten: Long
        get() = filler.framesWritten

    override fun play() {
        playing = true
        fill()
    }

    override fun pause() {
        playing = false
    }

    override fun stop() {
        playing = false
        framesPlayed = framesWritten.toDouble()
    }

    override fun release() {
        playing = false
        onRelease(this)
    }

    fun update(dt: Duration) {
        if (!playing) return
        framesPlayed += dt.toDouble(DurationUnit.SECONDS) * sampleRate
        fill()
    }

    private fun fill() {
        while (framesWritten - framesPlayed <= bufferFrames.toDouble() * (bufferCount - 1)) {
            filler.fill()
        }
    }
}

internal class SilentAudioClip(private val context: HeadlessContext, readDuration: () -> Duration) :
    AudioClip {
    private class Sound(var startedAt: Duration, val loop: Boolean)

    private val sounds = mutableMapOf<Long, Sound>()
    private var nextId = 0L
    private var pausedAt: Duration? = null

    override var volume: Float = 1f
    override val duration: Duration by lazy(readDuration)

    override fun play(volume: Float, loop: Boolean): Long {
        sounds.entries.removeIf { it.value.isDone() }
        val id = nextId++
        sounds[id] = Sound(context.time, loop)
        return id
    }

    override fun playAt(
        x: Float,
        y: Float,
        z: Float,
        volume: Float,
        loop: Boolean,
        attenuation: AudioAttenuation,
    ): Long = play(volume, loop)

    override fun setPosition(id: Long, x: Float, y: Float, z: Float) = Unit

    override fun setVolume(id: Long, volume: Float) = Unit

    override fun stop(id: Long) {
        sounds -= id
    }

    override fun isPlaying(id: Long): Boolean =
        pausedAt == null && sounds[id]?.isDone() == false

    override fun stop() {
        sounds.clear()
        pausedAt = null
    }

    override fun resume() {
        val paused = pausedAt ?: return
        sounds.values.forEach { it.startedAt += context.time - paused }
        pausedAt = null
    }

    override fun pause() {
        if (pausedAt == null) pausedAt = context.time
    }

    override fun release() = stop()

    private fun Sound.isDone(): Boolean =
        !loop && (pausedAt ?: context.time) - startedAt >= duration
}

internal class SilentAudioStream : AudioStream {
    override var volume: Float = 1f
    override var looping: Boolean = false
    override var playing: Boolean = false
        private set

    override suspend fun play(volume: Float, loop: Boolean) {
        this.volume = volume
        looping = loop
        playing = true
    }

    override fun stop() {
        playing = false
    }

    override fun resume() {
        playing = true
    }

    override fun pause() {
        playing = false
    }

    override fun release() = stop()
}
