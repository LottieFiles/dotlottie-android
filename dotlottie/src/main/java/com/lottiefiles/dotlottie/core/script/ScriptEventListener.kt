package com.lottiefiles.dotlottie.core.script

import com.dotlottie.dlplayer.ScriptInputValue

/** Hears of the script of a .lottie. Called on the main thread. */
interface ScriptEventListener {
    /** The script set or fired one of its inputs. One that it set many times in a frame is told once. */
    fun onInputChange(id: String, value: ScriptInputValue) {}

    /** The script did not start, or was stopped. An animation under it plays on. */
    fun onError(message: String) {}

    /** The script logged a line, for who builds it. */
    fun onLog(line: String) {}
}
