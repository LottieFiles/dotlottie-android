package com.lottiefiles.dotlottie.core.script

import android.content.Context
import android.os.Build
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewConfiguration
import com.dotlottie.dlplayer.ScriptDeviceEvent

/** Tells a script what happens on the view it is in. For the main thread. */
internal class ScriptDevice(context: Context, private val send: (ScriptDeviceEvent) -> Unit) {
    /** How many pixels a step of the wheel is. */
    private val scrollStep = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        ViewConfiguration.get(context).scaledVerticalScrollFactor
    } else {
        // What it is there, in dp.
        64f * context.resources.displayMetrics.density
    }

    /** Where each pointer was last. */
    private val places = HashMap<Int, FloatArray>()

    /** Nothing is held any more. */
    fun blur() {
        places.clear()
        send(ScriptDeviceEvent(ScriptDeviceEvent.BLUR))
    }

    fun touch(event: MotionEvent) {
        val index = event.actionIndex
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN ->
                add(event, ScriptDeviceEvent.POINTER_DOWN, index, buttonOf(event, index))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                add(event, ScriptDeviceEvent.POINTER_UP, index, heldButton)
                if (pointerOf(event, index) != MOUSE) places.remove(pointerOf(event, index))
            }
            MotionEvent.ACTION_MOVE -> move(event)
            MotionEvent.ACTION_CANCEL -> {
                for (at in 0 until event.pointerCount) {
                    add(event, ScriptDeviceEvent.POINTER_CANCEL, at)
                }
                places.clear()
            }
        }
    }

    /** The mouse or a pen over the view, and the wheel. */
    fun hover(event: MotionEvent): Boolean {
        if (event.source and InputDevice.SOURCE_CLASS_POINTER == 0) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_MOVE -> move(event)
            MotionEvent.ACTION_HOVER_EXIT -> {
                // Pressing a button ends the hover as well, but then the mouse is still there.
                if (event.buttonState != 0) return true
                add(event, ScriptDeviceEvent.POINTER_LEAVE, 0)
                places.remove(MOUSE)
            }
            MotionEvent.ACTION_SCROLL -> send(
                ScriptDeviceEvent(
                    ScriptDeviceEvent.WHEEL,
                    x = event.x,
                    y = event.y,
                    dx = event.getAxisValue(MotionEvent.AXIS_HSCROLL) * scrollStep,
                    // Android has up as positive, and scripts have it as pages do.
                    dy = -event.getAxisValue(MotionEvent.AXIS_VSCROLL) * scrollStep,
                    modifiers = modifiersOf(event.metaState),
                    timeNanos = event.eventTime * NANOS,
                )
            )
            else -> return false
        }
        return true
    }

    /** @return whether it is a key that scripts know */
    fun key(event: KeyEvent): Boolean {
        val number = keyNumber(event.keyCode)
        if (number == 0) return false

        val isDown = event.action == KeyEvent.ACTION_DOWN
        val repeats = if (event.repeatCount > 0) REPEATS else 0
        val modifiers = modifiersOf(event.metaState) or repeats
        val time = event.eventTime * NANOS
        val kind = if (isDown) ScriptDeviceEvent.KEY_DOWN else ScriptDeviceEvent.KEY_UP
        send(ScriptDeviceEvent(kind, code = number, modifiers = modifiers, timeNanos = time))

        val character = event.unicodeChar
        val isText = character >= ' '.code && character and KeyCharacterMap.COMBINING_ACCENT == 0
        if (isDown && isText && !event.isCtrlPressed && !event.isMetaPressed) {
            send(
                ScriptDeviceEvent(
                    ScriptDeviceEvent.TEXT, code = character, modifiers = modifiers, timeNanos = time
                )
            )
        }
        return true
    }

    private var heldButton = 0

    private fun buttonOf(event: MotionEvent, index: Int): Int {
        heldButton = when {
            pointerOf(event, index) != MOUSE -> 0
            event.isButtonPressed(MotionEvent.BUTTON_SECONDARY) -> 2
            event.isButtonPressed(MotionEvent.BUTTON_TERTIARY) -> 1
            else -> 0
        }
        return heldButton
    }

    /** Android has one event for all the moves since the last frame, and of all fingers. */
    private fun move(event: MotionEvent) {
        for (past in 0 until event.historySize) {
            for (index in 0 until event.pointerCount) {
                add(
                    event, ScriptDeviceEvent.POINTER_MOVE, index,
                    x = event.getHistoricalX(index, past),
                    y = event.getHistoricalY(index, past),
                    pressure = event.getHistoricalPressure(index, past),
                    time = event.getHistoricalEventTime(past),
                )
            }
        }
        for (index in 0 until event.pointerCount) {
            add(event, ScriptDeviceEvent.POINTER_MOVE, index)
        }
    }

    private fun add(
        event: MotionEvent,
        kind: Int,
        index: Int,
        code: Int = 0,
        x: Float = event.getX(index),
        y: Float = event.getY(index),
        pressure: Float = event.getPressure(index),
        time: Long = event.eventTime,
    ) {
        val pointer = pointerOf(event, index)
        val last = places.getOrPut(pointer) { floatArrayOf(x, y) }
        // Of several fingers most have not moved in an event.
        if (kind == ScriptDeviceEvent.POINTER_MOVE && last[0] == x && last[1] == y) return
        send(
            ScriptDeviceEvent(
                kind, pointer, code, x, y, x - last[0], y - last[1], pressure.coerceIn(0f, 1f),
                modifiersOf(event.metaState), time * NANOS,
            )
        )
        last[0] = x
        last[1] = y
    }

    private companion object {
        const val MOUSE = 0
        const val REPEATS = 16
        const val NANOS = 1_000_000L

        /** The mouse and a pen are 0, and every finger has a number of its own. */
        fun pointerOf(event: MotionEvent, index: Int): Int = when (event.getToolType(index)) {
            MotionEvent.TOOL_TYPE_MOUSE, MotionEvent.TOOL_TYPE_STYLUS -> MOUSE
            else -> event.getPointerId(index) + 1
        }

        fun modifiersOf(meta: Int): Int =
            (if (meta and KeyEvent.META_SHIFT_ON != 0) 1 else 0) or
                (if (meta and KeyEvent.META_CTRL_ON != 0) 2 else 0) or
                (if (meta and KeyEvent.META_ALT_ON != 0) 4 else 0) or
                (if (meta and KeyEvent.META_META_ON != 0) 8 else 0)

        /** A key's number on the USB keyboard page, or 0 for one that scripts are not told of. */
        fun keyNumber(code: Int): Int = when (code) {
            in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> code - KeyEvent.KEYCODE_A + 4
            in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> code - KeyEvent.KEYCODE_1 + 30
            in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12 -> code - KeyEvent.KEYCODE_F1 + 58
            in KeyEvent.KEYCODE_NUMPAD_1..KeyEvent.KEYCODE_NUMPAD_9 ->
                code - KeyEvent.KEYCODE_NUMPAD_1 + 89
            KeyEvent.KEYCODE_0 -> 39
            KeyEvent.KEYCODE_ENTER -> 40
            KeyEvent.KEYCODE_ESCAPE -> 41
            KeyEvent.KEYCODE_DEL -> 42
            KeyEvent.KEYCODE_TAB -> 43
            KeyEvent.KEYCODE_SPACE -> 44
            KeyEvent.KEYCODE_MINUS -> 45
            KeyEvent.KEYCODE_EQUALS -> 46
            KeyEvent.KEYCODE_LEFT_BRACKET -> 47
            KeyEvent.KEYCODE_RIGHT_BRACKET -> 48
            KeyEvent.KEYCODE_BACKSLASH -> 49
            KeyEvent.KEYCODE_SEMICOLON -> 51
            KeyEvent.KEYCODE_APOSTROPHE -> 52
            KeyEvent.KEYCODE_GRAVE -> 53
            KeyEvent.KEYCODE_COMMA -> 54
            KeyEvent.KEYCODE_PERIOD -> 55
            KeyEvent.KEYCODE_SLASH -> 56
            KeyEvent.KEYCODE_CAPS_LOCK -> 57
            KeyEvent.KEYCODE_SYSRQ -> 70
            KeyEvent.KEYCODE_SCROLL_LOCK -> 71
            KeyEvent.KEYCODE_BREAK -> 72
            KeyEvent.KEYCODE_INSERT -> 73
            KeyEvent.KEYCODE_MOVE_HOME -> 74
            KeyEvent.KEYCODE_PAGE_UP -> 75
            KeyEvent.KEYCODE_FORWARD_DEL -> 76
            KeyEvent.KEYCODE_MOVE_END -> 77
            KeyEvent.KEYCODE_PAGE_DOWN -> 78
            KeyEvent.KEYCODE_DPAD_RIGHT -> 79
            KeyEvent.KEYCODE_DPAD_LEFT -> 80
            KeyEvent.KEYCODE_DPAD_DOWN -> 81
            KeyEvent.KEYCODE_DPAD_UP -> 82
            KeyEvent.KEYCODE_NUM_LOCK -> 83
            KeyEvent.KEYCODE_NUMPAD_DIVIDE -> 84
            KeyEvent.KEYCODE_NUMPAD_MULTIPLY -> 85
            KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> 86
            KeyEvent.KEYCODE_NUMPAD_ADD -> 87
            KeyEvent.KEYCODE_NUMPAD_ENTER -> 88
            KeyEvent.KEYCODE_NUMPAD_0 -> 98
            KeyEvent.KEYCODE_NUMPAD_DOT -> 99
            KeyEvent.KEYCODE_CTRL_LEFT -> 224
            KeyEvent.KEYCODE_SHIFT_LEFT -> 225
            KeyEvent.KEYCODE_ALT_LEFT -> 226
            KeyEvent.KEYCODE_META_LEFT -> 227
            KeyEvent.KEYCODE_CTRL_RIGHT -> 228
            KeyEvent.KEYCODE_SHIFT_RIGHT -> 229
            KeyEvent.KEYCODE_ALT_RIGHT -> 230
            KeyEvent.KEYCODE_META_RIGHT -> 231
            else -> 0
        }
    }
}
