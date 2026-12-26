package com.lottiefiles.dotlottie.core.script

import android.os.Handler
import android.os.Looper
import androidx.annotation.ColorInt
import com.dotlottie.dlplayer.DotLottiePlayer
import com.dotlottie.dlplayer.ScriptDeviceEvent
import com.dotlottie.dlplayer.ScriptInputValue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The script of the .lottie that a view or a controller plays: what the app gives it, and what
 * it tells. It can be used from any thread. The GL views run scripts, and only they.
 *
 * The manifest of the .lottie lists the inputs of a script. One that is set before the file is
 * loaded is there as the script starts.
 */
class DotLottieScript {
    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<ScriptEventListener>()

    /** What the inputs are, as far as the app or the script has set them. */
    private val inputs = ConcurrentHashMap<String, ScriptInputValue>()
    // Those of them that the app set.
    private val given = ConcurrentHashMap<String, ScriptInputValue>()

    // The player is only used on the thread that draws, so what is asked for waits here.
    private val asked = ConcurrentLinkedQueue<Ask>()
    private val events = ConcurrentLinkedQueue<ScriptDeviceEvent>()

    private class Ask(val isOfInputs: Boolean, val answer: (DotLottiePlayer) -> Unit)

    /** Tells the view that something was asked for. */
    @Volatile
    internal var onAsked: () -> Unit = {}

    @Volatile
    var isRunning = false
        private set

    /** Whether the script that the manifest names starts as a file is loaded. */
    @Volatile
    var autoplay = true
        set(value) {
            field = value
            ask { it.setAutoplayScripts(value) }
        }

    /**
     * Whether the script has the touches and keys on the view to itself, as a game wants it. If
     * not, it is told of them all the same, but a parent that scrolls may take a touch over, and
     * keys are passed on.
     */
    @Volatile
    var captureInput = false

    fun addListener(listener: ScriptEventListener) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: ScriptEventListener) {
        listeners.remove(listener)
    }

    /** Starts a script of the loaded .lottie by its id, in place of the one that runs. */
    fun load(id: String) = ask { it.loadScript(id) }

    fun unload() = ask { it.unloadScript() }

    fun setInput(id: String, value: ScriptInputValue) {
        // What is fired is over, but a value is there for each file that is loaded after.
        val isKept = value !is ScriptInputValue.Trigger
        if (isKept) {
            given[id] = value
            inputs[id] = value
        }
        ask(isOfInputs = isKept) { it.setScriptInput(id, value) }
    }

    fun setNumber(id: String, value: Float) = setInput(id, ScriptInputValue.Number(value))

    fun setBoolean(id: String, value: Boolean) = setInput(id, ScriptInputValue.Bool(value))

    fun setColor(id: String, @ColorInt value: Int) = setInput(id, ScriptInputValue.Color(value))

    /** @param value the `value` of one of the options that the manifest lists */
    fun setChoice(id: String, value: Int) = setInput(id, ScriptInputValue.Choice(value))

    fun setText(id: String, value: String) = setInput(id, ScriptInputValue.Text(value))

    fun setNumbers(id: String, value: List<Float>) = setInput(id, ScriptInputValue.Numbers(value))

    fun fire(id: String) = setInput(id, ScriptInputValue.Trigger(1))

    /** What an input was last set to, by the app or the script, or null if neither has set it. */
    fun input(id: String): ScriptInputValue? = inputs[id]

    /**
     * Tells the script of something as if it had happened on the view, such as a key for a
     * button of the app. The view does so by itself for touches, the mouse and keys.
     */
    fun send(event: ScriptDeviceEvent) {
        if (isRunning) events.add(event)
    }

    private fun ask(isOfInputs: Boolean = false, answer: (DotLottiePlayer) -> Unit) {
        asked.add(Ask(isOfInputs, answer))
        onAsked()
    }

    private fun tell(what: (ScriptEventListener) -> Unit) {
        if (listeners.isNotEmpty()) main.post { listeners.forEach(what) }
    }

    // ==================== For the view, on the thread that draws ====================

    /**
     * Before the player loads a file.
     *
     * @param isAgain whether it is the one that was loaded last, for a new player. Its script then
     * has what it set itself as well, which is nothing to the script of another file.
     */
    internal fun prepare(player: DotLottiePlayer, isAgain: Boolean) {
        player.setAutoplayScripts(autoplay)
        // One that still runs would take what is for the next.
        player.unloadScript()
        // All that was set until now is given here, and only once: after the script has started,
        // it would undo what that sets as it does so.
        asked.removeAll { it.isOfInputs }
        if (!isAgain) {
            inputs.clear()
            inputs.putAll(given)
        }
        inputs.forEach { (id, value) -> player.setScriptInput(id, value) }
    }

    /** After a file was loaded, or was not. */
    internal fun onLoad(player: DotLottiePlayer) {
        lastError = null
        events.clear()
        answer(player)
    }

    /** Does what was asked for, and looks whether a script runs now. */
    internal fun answer(player: DotLottiePlayer) {
        while (true) (asked.poll() ?: break).answer(player)
        poll(player)
    }

    internal fun beforeTick(player: DotLottiePlayer, frameTimeNanos: Long) {
        while (true) player.scriptDeviceEvent(events.poll() ?: break, frameTimeNanos)
    }

    /** After a tick, or whatever else may have started or ended a script. */
    internal fun poll(player: DotLottiePlayer) {
        while (true) {
            val line = player.pollScriptLog() ?: break
            tell { it.onLog(line) }
        }
        while (true) {
            val (id, value) = player.pollScriptInput() ?: break
            if (value !is ScriptInputValue.Trigger) inputs[id] = value
            tell { it.onInputChange(id, value) }
        }
        isRunning = player.isScriptRunning()
        val why = if (isRunning) null else player.scriptError()
        if (why != null && why != lastError) tell { it.onError(why) }
        lastError = why
    }

    private var lastError: String? = null

    /** The player is gone. */
    internal fun end() {
        isRunning = false
        lastError = null
        events.clear()
    }
}
