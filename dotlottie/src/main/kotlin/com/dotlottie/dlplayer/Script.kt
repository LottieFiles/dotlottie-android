package com.dotlottie.dlplayer

import android.graphics.Color
import androidx.annotation.ColorInt

sealed class ScriptInputValue {
    data class Number(val value: Float) : ScriptInputValue()
    data class Bool(val value: Boolean) : ScriptInputValue()
    data class Color(@ColorInt val value: Int) : ScriptInputValue()

    data class Choice(val value: Int) : ScriptInputValue()
    data class Text(val value: String) : ScriptInputValue()
    data class Numbers(val value: List<Float>) : ScriptInputValue()

    data class Trigger(val times: Int) : ScriptInputValue()

    internal val isFinite: Boolean
        get() = when (this) {
            is Number -> value.isFinite()
            is Numbers -> value.all { it.isFinite() }
            else -> true
        }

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

data class ScriptInputChange(val id: String, val value: ScriptInputValue)

internal fun argbToRgba(@ColorInt color: Int): Int = (color shl 8) or Color.alpha(color)

internal fun rgbaToArgb(color: Int): Int = (color ushr 8) or (color shl 24)

class ScriptDeviceEvent(
    val kind: Int,
    val pointer: Int = 0,
    val code: Int = 0,
    val x: Float = 0f,
    val y: Float = 0f,
    val dx: Float = 0f,
    val dy: Float = 0f,
    val pressure: Float = 0f,
    val modifiers: Int = 0,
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

        const val BLUR = 10
    }
}
