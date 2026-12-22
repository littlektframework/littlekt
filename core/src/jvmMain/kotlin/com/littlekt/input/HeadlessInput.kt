package com.littlekt.input

import com.littlekt.math.geom.Point

/**
 * An [Input] driven by code instead of a window. Events reach the game on the next frame.
 *
 * @author Colton Daily
 * @date 12/22/2026
 */
class HeadlessInput internal constructor() : Input {
    private val inputCache = InputCache()
    private val touchedPointers = mutableListOf<Pointer>()
    private val _inputProcessors = mutableListOf<InputProcessor>()

    private var mouseX = 0f
    private var mouseY = 0f
    private var _deltaX = 0f
    private var _deltaY = 0f

    override val inputProcessors: List<InputProcessor>
        get() = _inputProcessors

    override val gamepads: Array<GamepadInfo> = Array(8) { GamepadInfo(it) }
    override val connectedGamepads: List<GamepadInfo> = emptyList()
    override val catchKeys: MutableList<Key> = mutableListOf()

    /** Holds [key] down until [keyUp]. */
    fun keyDown(key: Key) = inputCache.onKeyDown(key)

    /** Lets go of [key]. */
    fun keyUp(key: Key) = inputCache.onKeyUp(key)

    /** Types each character of [text]. */
    fun type(text: String) = text.forEach { inputCache.onCharTyped(it) }

    /** Moves the mouse to [x], [y] from the top left of the frame. */
    fun moveTo(x: Float, y: Float) {
        _deltaX += x - mouseX
        _deltaY += y - mouseY
        mouseX = x
        mouseY = y
        inputCache.onMove(x, y, touchedPointers.lastOrNull() ?: Pointer.POINTER1)
    }

    /** Holds a mouse button down at the current position until [touchUp]. */
    fun touchDown(pointer: Pointer = Pointer.MOUSE_LEFT) {
        if (pointer in touchedPointers) return
        inputCache.onTouchDown(mouseX, mouseY, pointer)
        touchedPointers += pointer
    }

    /** Lets go of a mouse button. */
    fun touchUp(pointer: Pointer = Pointer.MOUSE_LEFT) {
        inputCache.onTouchUp(mouseX, mouseY, pointer)
        touchedPointers -= pointer
    }

    /** Scrolls the mouse wheel. */
    fun scroll(amountX: Float, amountY: Float) = inputCache.onScroll(amountX, amountY)

    internal fun update() = inputCache.processEvents(inputProcessors)

    internal fun reset() {
        inputCache.reset()
        _deltaX = 0f
        _deltaY = 0f
    }

    override val x: Int
        get() = mouseX.toInt()

    override val y: Int
        get() = mouseY.toInt()

    override val deltaX: Int
        get() = _deltaX.toInt()

    override val deltaY: Int
        get() = _deltaY.toInt()

    override val isTouching: Boolean
        get() = inputCache.isTouching

    override val justTouched: Boolean
        get() = inputCache.justTouched

    override val pressure: Float
        get() = getPressure(Pointer.POINTER1)

    override val currentEventTime: Long
        get() = inputCache.currentEventTime

    override val axisLeftX: Float = 0f
    override val axisLeftY: Float = 0f
    override val axisRightX: Float = 0f
    override val axisRightY: Float = 0f

    override var cursorLocked: Boolean = false
        private set

    override fun getX(pointer: Pointer): Int = if (pointer == Pointer.POINTER1) x else 0

    override fun getY(pointer: Pointer): Int = if (pointer == Pointer.POINTER1) y else 0

    override fun getDeltaX(pointer: Pointer): Int = if (pointer == Pointer.POINTER1) deltaX else 0

    override fun getDeltaY(pointer: Pointer): Int = if (pointer == Pointer.POINTER1) deltaY else 0

    override fun isJustTouched(pointer: Pointer): Boolean = inputCache.isJustTouched(pointer)

    override fun isTouching(pointer: Pointer): Boolean = inputCache.isTouching(pointer)

    override fun isTouching(totalPointers: Int): Boolean = inputCache.isTouching(totalPointers)

    override fun isTouchJustReleased(pointer: Pointer): Boolean =
        inputCache.isTouchJustReleased(pointer)

    override fun getPressure(pointer: Pointer): Float = if (isJustTouched(pointer)) 1f else 0f

    override fun isKeyJustPressed(key: Key): Boolean = inputCache.isKeyJustPressed(key)

    override fun isKeyPressed(key: Key): Boolean = inputCache.isKeyPressed(key)

    override fun isKeyJustReleased(key: Key): Boolean = inputCache.isKeyJustReleased(key)

    override fun isGamepadButtonJustPressed(button: GameButton, gamepad: Int): Boolean = false

    override fun isGamepadButtonPressed(button: GameButton, gamepad: Int): Boolean = false

    override fun isGamepadButtonJustReleased(button: GameButton, gamepad: Int): Boolean = false

    override fun getGamepadButtonPressure(button: GameButton, gamepad: Int): Float = 0f

    override fun getGamepadJoystickDistance(stick: GameStick, gamepad: Int): Point = Point.ZERO

    override fun getGamepadJoystickXDistance(stick: GameStick, gamepad: Int): Float = 0f

    override fun getGamepadJoystickYDistance(stick: GameStick, gamepad: Int): Float = 0f

    override fun setCursorPosition(x: Int, y: Int) = moveTo(x.toFloat(), y.toFloat())

    override fun lockCursor() {
        cursorLocked = true
    }

    override fun releaseCursor() {
        cursorLocked = false
    }

    override fun addInputProcessor(processor: InputProcessor) {
        _inputProcessors += processor
    }

    override fun removeInputProcessor(processor: InputProcessor) {
        _inputProcessors -= processor
    }

    override fun showSoftKeyboard() = Unit

    override fun hideSoftKeyboard() = Unit
}
