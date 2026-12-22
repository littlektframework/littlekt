package com.littlekt

import com.littlekt.input.Key
import com.littlekt.input.Pointer
import kotlin.time.Duration.Companion.seconds

/**
 * Runs a text [script] with one command a line, so a game can be driven without building it again.
 * Empty lines and lines starting with `#` are ignored.
 *
 * ```
 * step 60            run 60 frames
 * skip 600           run 600 frames without drawing
 * wait 2             run frames for 2 real seconds, such as for assets to load
 * press SPACE 10     hold a key for 10 frames
 * down W             hold a key
 * up W               let go of a key
 * type hello there   type text
 * move 100 200       move the mouse
 * click 100 200      click the mouse, with an optional button of left, right or middle
 * hold left          hold a mouse button
 * release left       let go of a mouse button
 * scroll 0 -1        scroll the mouse wheel
 * resize 1280 720    resize the frame
 * shot out/a.png     save the last drawn frame
 * ```
 *
 * @param commands extra commands of the game by name, called with the rest of the line
 */
fun HeadlessContext.runScript(
    script: String,
    commands: Map<String, HeadlessContext.(arguments: String) -> Unit> = emptyMap(),
) {
    script.lineSequence().forEachIndexed { index, text ->
        val line = text.trim()
        if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
        val name = line.substringBefore(' ')
        val arguments = line.substringAfter(' ', "").trim()
        try {
            val command = commands[name]
            if (command != null) command(arguments) else runCommand(name, arguments)
        } catch (e: Exception) {
            throw IllegalStateException("Line ${index + 1} failed: $line", e)
        }
    }
}

private fun HeadlessContext.runCommand(name: String, arguments: String) {
    val values = arguments.split(' ').filter { it.isNotEmpty() }
    when (name) {
        "step" -> step(values.getOrNull(0)?.toInt() ?: 1)
        "skip" -> skip(values[0].toInt())
        "wait" -> {
            val duration = values[0].toDouble().seconds
            val end = System.nanoTime() + duration.inWholeNanoseconds
            stepUntil(duration + 60.seconds) { System.nanoTime() >= end }
        }
        "press" -> press(key(values[0]), values.getOrNull(1)?.toInt() ?: 1)
        "down" -> input.keyDown(key(values[0]))
        "up" -> input.keyUp(key(values[0]))
        "type" -> input.type(arguments)
        "move" -> input.moveTo(values[0].toFloat(), values[1].toFloat())
        "click" -> click(values[0].toFloat(), values[1].toFloat(), pointer(values.getOrNull(2)))
        "hold" -> input.touchDown(pointer(values.getOrNull(0)))
        "release" -> input.touchUp(pointer(values.getOrNull(0)))
        "scroll" -> input.scroll(values[0].toFloat(), values[1].toFloat())
        "resize" -> resize(values[0].toInt(), values[1].toInt())
        "shot" -> println("shot frame=$frame ${capture(arguments).absolutePath}")
        else -> error("Unknown command '$name'!")
    }
}

private fun key(name: String): Key = Key.valueOf(name.uppercase())

private fun pointer(name: String?): Pointer =
    when (name) {
        null,
        "left" -> Pointer.MOUSE_LEFT
        "right" -> Pointer.MOUSE_RIGHT
        "middle" -> Pointer.MOUSE_MIDDLE
        else -> error("Unknown mouse button '$name'!")
    }
