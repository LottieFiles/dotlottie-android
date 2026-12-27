package com.lottiefiles.scripts

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.dotlottie.dlplayer.DotLottieError
import com.dotlottie.dlplayer.ScriptInputValue
import com.lottiefiles.dotlottie.core.ExperimentalDotLottieGLApi
import com.lottiefiles.dotlottie.core.compose.runtime.DotLottieController
import com.lottiefiles.dotlottie.core.compose.ui.DotLottieGLAnimation
import com.lottiefiles.dotlottie.core.script.ScriptEventListener
import com.lottiefiles.dotlottie.core.util.DotLottieEventListener
import com.lottiefiles.dotlottie.core.util.DotLottieSource
import kotlinx.coroutines.delay

@Stable
class StageState {
    val controller = DotLottieController()
    var framesPerSecond by mutableIntStateOf(0)
    var error by mutableStateOf<String?>(null)

    internal var frames = 0
}

@OptIn(ExperimentalDotLottieGLApi::class)
@Composable
fun DemoStage(demo: ScriptDemo, state: StageState, volume: Float, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val saves = remember { context.getSharedPreferences("saves", Context.MODE_PRIVATE) }
    val script = state.controller.script

    remember(demo) {
        script.captureInput = true
        saves.getString(demo.id, null)?.let { script.setText("save", it) }
    }
    DisposableEffect(demo) {
        val listener = object : ScriptEventListener {
            override fun onInputChange(id: String, value: ScriptInputValue) {
                if (id == "save" && value is ScriptInputValue.Text) {
                    saves.edit().putString(demo.id, value.value).apply()
                }
            }

            override fun onError(error: DotLottieError, message: String) {
                state.error = message
            }

            override fun onLog(line: String) {
                Log.i(TAG, "${demo.id}: $line")
            }
        }
        script.addListener(listener)
        onDispose { script.removeListener(listener) }
    }

    DotLottieGLAnimation(
        modifier = modifier,
        source = remember(demo) { DotLottieSource.Asset(demo.file) },
        autoplay = true,
        controller = state.controller,
        eventListeners = remember(demo) {
            listOf(object : DotLottieEventListener {
                override fun onRender(frameNo: Float) {
                    state.frames++
                }

                override fun onLoadError(error: Throwable) {
                    state.error = error.message
                }
            })
        },
    )

    LaunchedEffect(volume) { state.controller.setAudioVolume(volume) }

    LaunchedEffect(demo) {
        var since = System.nanoTime()
        while (true) {
            delay(1000)
            val now = System.nanoTime()
            state.framesPerSecond = Math.round(state.frames * 1e9f / (now - since))
            state.frames = 0
            since = now
            Log.d(TAG, "${demo.id}: ${state.framesPerSecond} frames a second")
        }
    }
}

private const val TAG = "Scripts"
