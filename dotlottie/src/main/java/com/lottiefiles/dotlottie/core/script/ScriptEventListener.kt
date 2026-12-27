package com.lottiefiles.dotlottie.core.script

import com.dotlottie.dlplayer.DotLottieError
import com.dotlottie.dlplayer.ScriptInputValue

interface ScriptEventListener {
    fun onInputChange(id: String, value: ScriptInputValue) {}

    fun onError(error: DotLottieError, message: String) {}

    fun onLog(line: String) {}
}
