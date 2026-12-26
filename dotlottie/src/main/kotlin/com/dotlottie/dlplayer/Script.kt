package com.dotlottie.dlplayer

import android.graphics.Color
import androidx.annotation.ColorInt

/** What an input of a script is. The manifest of the .lottie lists the inputs of each script. */
sealed class ScriptInputValue {
    data class Number(val value: Float) : ScriptInputValue()
    data class Bool(val value: Boolean) : ScriptInputValue()
    data class Color(@ColorInt val value: Int) : ScriptInputValue()

    /** The `value` of one of the options that the manifest lists. */
    data class Choice(val value: Int) : ScriptInputValue()
    data class Text(val value: String) : ScriptInputValue()
    data class Numbers(val value: List<Float>) : ScriptInputValue()

    /** How many times it is fired, or was. */
    data class Trigger(val times: Int) : ScriptInputValue()

    internal companion object {
        const val NUMBER = 0
        const val BOOLEAN = 1
        const val COLOR = 2
        const val CHOICE = 3
        const val TEXT = 4
        const val TRIGGER = 5
        const val NUMBERS = 6

        fun of(kind: Int, bits: Int, part: Any?): ScriptInputValue? = when (kind) {
            NUMBER -> Number(Float.fromBits(bits))
            BOOLEAN -> Bool(bits != 0)
            COLOR -> Color(rgbaToArgb(bits))
            CHOICE -> Choice(bits)
            TEXT -> Text((part as? ByteArray)?.decodeToString().orEmpty())
            TRIGGER -> Trigger(bits)
            NUMBERS -> Numbers((part as? FloatArray)?.asList().orEmpty())
            else -> null
        }
    }
}

/** An input that a script set or fired, and what it is now. */
data class ScriptInputChange(val id: String, val value: ScriptInputValue)

/** Scripts have colors as 0xRRGGBBAA, and Android as 0xAARRGGBB. */
internal fun argbToRgba(@ColorInt color: Int): Int = (color shl 8) or Color.alpha(color)

internal fun rgbaToArgb(color: Int): Int = (color ushr 8) or (color shl 24)

/**
 * Something that happened on the view, for the script. Places and distances are in pixels of what
 * the player draws to.
 */
class ScriptDeviceEvent(
    val kind: Int,
    /** 0 is the mouse or a pen. Any other number is a finger, for as long as it is down. */
    val pointer: Int = 0,
    /** Of a pointer the button, of a key its number on the USB keyboard page, or a character. */
    val code: Int = 0,
    val x: Float = 0f,
    val y: Float = 0f,
    val dx: Float = 0f,
    val dy: Float = 0f,
    val pressure: Float = 0f,
    /** Bits: 1 shift, 2 control, 4 alt, 8 meta, 16 the key repeats. */
    val modifiers: Int = 0,
    /** When it was, by the clock of `System.nanoTime()`. */
    val timeNanos: Long = System.nanoTime(),
) {
    companion object {
        const val POINTER_MOVE = 1
        const val POINTER_DOWN = 2
        const val POINTER_UP = 3
        const val POINTER_LEAVE = 4
        const val POINTER_CANCEL = 5
        const val WHEEL = 6
        const val KEY_DOWN = 7
        const val KEY_UP = 8
        const val TEXT = 9

        /** The app lost the focus: nothing is held any more. */
        const val BLUR = 10
    }
}
