package com.lottiefiles.dotlottie.core.script

import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.ColorInt
import com.dotlottie.dlplayer.DotLottieError
import com.dotlottie.dlplayer.DotLottiePlayer
import com.dotlottie.dlplayer.ScriptDeviceEvent
import com.dotlottie.dlplayer.ScriptInputValue
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class DotLottieScript {
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val listeners = CopyOnWriteArrayList<ScriptEventListener>()

    private class Input(val isReadonly: Boolean, @Volatile var value: ScriptInputValue) {
        private var waiting = 0

        @Synchronized
        fun set(to: ScriptInputValue) {
            waiting++
            if (to !is ScriptInputValue.Trigger) value = to
        }

        @Synchronized
        fun isGiven() {
            waiting--
        }

        @Synchronized
        fun read(from: ScriptInputValue?) {
            if (waiting == 0 && from != null) value = from
        }
    }

    @Volatile
    private var inputs: Map<String, Input>? = null

    private val changes = AtomicInteger()

    private val current get() = if (changes.get() == 0) inputs else null

    private val kept = LinkedHashMap<String, ScriptInputValue>()

    @Volatile
    private var before: Map<String, ScriptInputValue> = emptyMap()

    @Volatile
    private var isNew = true

    private val asked = ConcurrentLinkedQueue<Ask>()
    private val events = ConcurrentLinkedQueue<ScriptDeviceEvent>()

    private enum class Kind { LOAD, INPUT, OTHER }

    private class Ask(val kind: Kind, val answer: (DotLottiePlayer) -> Unit)

    @Volatile
    private var view: Any? = null

    @Volatile
    private var onAsked: () -> Unit = {}

    @Volatile
    var isRunning = false
        private set

    @Volatile
    var autoplay = true
        set(value) {
            field = value
            ask { it.setAutoplayScripts(value) }
        }

    @Volatile
    var limit = 1 shl 28
        set(value) {
            require(value >= 0) { "A limit cannot be negative: $value" }
            field = value
            ask { it.setScriptLimit(value) }
        }

    @Volatile
    var captureInput = false

    fun addListener(listener: ScriptEventListener) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: ScriptEventListener) {
        listeners.remove(listener)
    }

    fun load(id: String) {
        changes.incrementAndGet()
        ask(Kind.LOAD) {
            lastError = null
            it.loadScript(id)
            readInputs(it, id)
            changes.decrementAndGet()
        }
    }

    fun unload() {
        for (load in asked.filter { it.kind == Kind.LOAD }) {
            if (asked.remove(load)) changes.decrementAndGet()
        }
        changes.incrementAndGet()
        ask {
            it.unloadScript()
            inputs = null
            changes.decrementAndGet()
        }
    }

    fun setInput(id: String, value: ScriptInputValue): Boolean {
        if (!value.isFinite) return false
        val running = current
        val input = running?.get(id)
        if (running != null) {
            if (input == null || input.isReadonly || input.value.javaClass != value.javaClass) return false
            input.set(value)
        }
        ask(if (input != null) Kind.INPUT else Kind.OTHER) {
            if (!it.isScriptRunning()) keep(id, value)
            if (!it.setScriptInput(id, value)) {
                Log.w("DotLottie", "The script has no input \"$id\" that can be set to this: $value")
            }
            input?.isGiven()
            inputs?.get(id)?.read(it.scriptInput(id))
        }
        return true
    }

    private fun keep(id: String, value: ScriptInputValue) {
        val had = kept[id]
        kept[id] = if (value is ScriptInputValue.Trigger && had is ScriptInputValue.Trigger) {
            ScriptInputValue.Trigger(had.times + value.times)
        } else {
            value
        }
    }

    fun setNumber(id: String, value: Float): Boolean = setInput(id, ScriptInputValue.Number(value))

    fun setBoolean(id: String, value: Boolean): Boolean = setInput(id, ScriptInputValue.Bool(value))

    fun setColor(id: String, @ColorInt value: Int): Boolean = setInput(id, ScriptInputValue.Color(value))

    fun setChoice(id: String, value: Int): Boolean = setInput(id, ScriptInputValue.Choice(value))

    fun setText(id: String, value: String): Boolean = setInput(id, ScriptInputValue.Text(value))

    fun setNumbers(id: String, value: List<Float>): Boolean = setInput(id, ScriptInputValue.Numbers(value))

    fun fire(id: String): Boolean = setInput(id, ScriptInputValue.Trigger(1))

    fun input(id: String): ScriptInputValue? = current?.get(id)?.value

    fun send(event: ScriptDeviceEvent) {
        if (isRunning) events.add(event)
    }

    private fun ask(kind: Kind = Kind.OTHER, answer: (DotLottiePlayer) -> Unit) {
        asked.add(Ask(kind, answer))
        onAsked()
    }

    private fun tell(what: (ScriptEventListener) -> Unit) {
        if (listeners.isNotEmpty()) main.post { listeners.forEach(what) }
    }

    internal fun connect(view: Any, onAsked: () -> Unit) {
        if (!isOf(view)) leave()
        this.view = view
        this.onAsked = onAsked
    }

    internal fun disconnect(view: Any) {
        if (!isOf(view)) return
        this.view = null
        onAsked = {}
        leave()
    }

    private fun leave() {
        inputs = null
        before = emptyMap()
        isNew = true
        isRunning = false
        asked.removeAll { it.kind == Kind.INPUT }
        events.clear()
    }

    internal fun isOf(view: Any) = this.view === view

    internal val isFree get() = view == null

    internal fun prepare(player: DotLottiePlayer, isAgain: Boolean) {
        player.setAutoplayScripts(autoplay)
        player.setScriptLimit(limit)
        greet(player)
        while (true) {
            val next = asked.peek()?.takeIf { it.kind != Kind.LOAD } ?: break
            if (asked.remove(next)) next.answer(player)
        }
        player.unloadScript()
        inputs = null
        if (isAgain) {
            before.forEach { (id, value) -> if (id !in kept) player.setScriptInput(id, value) }
        }
        before = emptyMap()
    }

    private fun greet(player: DotLottiePlayer) {
        if (!isNew) return
        isNew = false
        kept.forEach { (id, value) -> player.setScriptInput(id, value) }
    }

    internal fun onLoad(player: DotLottiePlayer) {
        lastError = null
        events.clear()
        readInputs(player)
        answer(player)
    }

    private fun readInputs(player: DotLottiePlayer, script: String? = null) {
        if (!player.isScriptRunning()) {
            inputs = null
            return
        }
        kept.clear()
        val all = HashMap<String, Input>()
        player.listedScriptInputs(script).forEach { (id, isReadonly) ->
            player.scriptInput(id)?.let { all[id] = Input(isReadonly, it) }
        }
        inputs = all
    }

    internal fun answer(player: DotLottiePlayer) {
        greet(player)
        while (true) (asked.poll() ?: break).answer(player)
        if (inputs == null) readInputs(player)
        poll(player)
    }

    internal fun beforeTick(player: DotLottiePlayer, frameTimeNanos: Long) {
        while (true) player.scriptDeviceEvent(events.poll() ?: break, frameTimeNanos)
    }

    internal fun poll(player: DotLottiePlayer) {
        while (true) {
            val line = player.pollScriptLog() ?: break
            tell { it.onLog(line) }
        }
        while (true) {
            val (id, value) = player.pollScriptInput() ?: break
            if (value !is ScriptInputValue.Trigger) inputs?.get(id)?.read(value)
            tell { it.onInputChange(id, value) }
        }
        isRunning = player.isScriptRunning()
        if (!isRunning) inputs = null
        val why = if (isRunning) null else player.scriptError()
        if (why != null && why != lastError) {
            val error = player.scriptErrorCode() ?: DotLottieError.UNKNOWN
            tell { it.onError(error, why) }
        }
        lastError = why
    }

    private var lastError: String? = null

    internal fun end(view: Any) {
        if (!isFree && !isOf(view)) return
        val had = inputs?.mapValues { it.value.value }?.filterValues { it !is ScriptInputValue.Trigger }
        val last = had ?: before
        leave()
        before = last
        lastError = null
    }
}
