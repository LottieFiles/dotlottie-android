package com.lottiefiles.scripts

import android.content.Context
import android.graphics.Color
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dotlottie.dlplayer.DotLottieError
import com.dotlottie.dlplayer.DotLottiePlayer
import com.dotlottie.dlplayer.ScriptInputValue
import com.dotlottie.dlplayer.createDefaultConfig
import com.lottiefiles.dotlottie.core.ExperimentalDotLottieGLApi
import com.lottiefiles.dotlottie.core.compose.runtime.DotLottieController
import com.lottiefiles.dotlottie.core.compose.ui.DotLottieGLAnimation as ComposableGLAnimation
import com.lottiefiles.dotlottie.core.model.Config
import com.lottiefiles.dotlottie.core.script.ScriptEventListener
import com.lottiefiles.dotlottie.core.util.DotLottieEventListener
import com.lottiefiles.dotlottie.core.util.DotLottieSource
import com.lottiefiles.dotlottie.core.widget.DotLottieGLAnimation
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@OptIn(ExperimentalDotLottieGLApi::class)
@RunWith(AndroidJUnit4::class)
class ScriptTest {
    private val told = LinkedBlockingQueue<Pair<String, ScriptInputValue>>()
    private lateinit var scenario: ActivityScenario<ScriptsActivity>
    private lateinit var parent: FrameLayout
    private lateinit var view: DotLottieGLAnimation

    @Before
    fun show() {
        scenario = ActivityScenario.launch(ScriptsActivity::class.java)
        scenario.onActivity { activity ->
            parent = FrameLayout(activity)
            activity.setContentView(parent)
            view = DotLottieGLAnimation(activity)
            view.script.addListener(object : ScriptEventListener {
                override fun onInputChange(id: String, value: ScriptInputValue) {
                    told.add(id to value)
                }
            })
            parent.addView(view, FrameLayout.LayoutParams(600, 600))
        }
    }

    @After
    fun close() = scenario.close()

    private fun bytes(name: String): ByteArray {
        val app: Context = InstrumentationRegistry.getInstrumentation().targetContext
        return app.assets.open(name).use { it.readBytes() }
    }

    private fun load() = scenario.onActivity {
        view.load(Config.Builder().source(DotLottieSource.Data(bytes("dial.lottie"))).autoplay(true).build())
    }

    private fun next() = told.poll(5, TimeUnit.SECONDS)

    private fun waitUntil(what: () -> Boolean): Boolean {
        val end = SystemClock.uptimeMillis() + 5000
        while (!what() && SystemClock.uptimeMillis() < end) Thread.sleep(20)
        return what()
    }

    private fun touch(action: Int, x: Float, y: Float) = scenario.onActivity {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, action, x, y, 0)
        view.dispatchTouchEvent(event)
        event.recycle()
    }

    @Test
    fun anInputThatIsSetBeforeTheFileIsLoadedIsThereAsTheScriptStarts() {
        view.script.setNumber("value", 250f)
        load()
        assertEquals("value" to ScriptInputValue.Number(100f), next())
        assertEquals(ScriptInputValue.Number(100f), view.script.input("value"))
    }

    @Test
    fun whatIsSetAfterAScriptWasUnloadedIsForTheOneAfterIt() {
        load()
        assertTrue(waitUntil { view.script.isRunning })
        view.script.setNumber("value", 70f)
        view.script.unload()
        assertNull(view.script.input("value"))
        view.script.load("dial")
        assertTrue(waitUntil { view.script.input("value") == ScriptInputValue.Number(40f) })

        view.script.unload()
        assertTrue(view.script.setNumber("nothing", 1f))
        assertTrue(view.script.setNumber("value", 70f))
        view.script.load("dial")
        assertTrue(waitUntil { view.script.input("value") == ScriptInputValue.Number(70f) })
    }

    @Test
    fun aManifestMayHaveAnyCharacter() {
        val file = ByteArrayOutputStream()
        ZipOutputStream(file).use { to ->
            ZipInputStream(bytes("dial.lottie").inputStream()).use { from ->
                while (true) {
                    val entry = from.nextEntry ?: break
                    to.putNextEntry(ZipEntry(entry.name))
                    val had = from.readBytes()
                    val rocket = "\"inputs\": [{ \"id\": \"\uD83D\uDE80\", \"type\": \"number\", \"value\": 3 },"
                    to.write(
                        if (entry.name != "manifest.json") had
                        else had.decodeToString().replaceFirst("\"inputs\": [", rocket).encodeToByteArray()
                    )
                }
            }
        }
        scenario.onActivity {
            view.load(Config.Builder().source(DotLottieSource.Data(file.toByteArray())).autoplay(true).build())
        }
        assertTrue(waitUntil { view.script.isRunning })
        assertEquals(ScriptInputValue.Number(3f), view.script.input("\uD83D\uDE80"))
    }

    @Test
    fun theComposableLoadsItsFileOnce() {
        val loads = AtomicInteger()
        val controller = DotLottieController()
        controller.script.setNumber("value", 250f)
        controller.script.addListener(object : ScriptEventListener {
            override fun onInputChange(id: String, value: ScriptInputValue) {
                told.add(id to value)
            }
        })
        val source = DotLottieSource.Data(bytes("dial.lottie"))
        val listeners = listOf(object : DotLottieEventListener {
            override fun onLoad() {
                loads.incrementAndGet()
            }
        })
        scenario.onActivity { activity ->
            activity.setContent {
                ComposableGLAnimation(
                    modifier = Modifier.size(200.dp),
                    source = source,
                    autoplay = true,
                    controller = controller,
                    eventListeners = listeners,
                )
            }
        }
        assertEquals("value" to ScriptInputValue.Number(100f), next())
        assertNull(told.poll(1, TimeUnit.SECONDS))
        assertEquals(1, loads.get())
        assertTrue(controller.script.isRunning)
    }

    @Test
    fun theComposablePlaysAnAnimationWithoutAScriptAsItIsToldTo() {
        repeat(5) {
            val controller = DotLottieController()
            scenario.onActivity { activity ->
                activity.setContent {
                    key(controller) {
                        ComposableGLAnimation(
                            modifier = Modifier.size(100.dp),
                            source = DotLottieSource.Json(ANIMATION),
                            autoplay = true,
                            loop = true,
                            controller = controller,
                        )
                    }
                }
            }
            assertTrue(waitUntil { controller.isPlaying && controller.currentFrame > 1f })
            assertTrue(controller.autoplay && controller.loop)
        }
    }

    @Test
    fun aViewThatReplacesAnotherHasTheScriptOfTheirController() {
        val controller = DotLottieController()
        val source = DotLottieSource.Data(bytes("dial.lottie"))
        val shown = mutableStateOf(1 to false)
        scenario.onActivity { activity ->
            activity.setContent {
                val (last, both) = shown.value
                Column {
                    for (each in (if (both) last - 1 else last)..last) key(each) {
                        ComposableGLAnimation(
                            modifier = Modifier.size(100.dp),
                            source = source,
                            autoplay = true,
                            controller = controller,
                        )
                    }
                }
            }
        }
        assertTrue(waitUntil { controller.script.isRunning })
        scenario.onActivity { shown.value = 2 to true }
        Thread.sleep(500)
        scenario.onActivity { shown.value = 2 to false }
        Thread.sleep(500)
        assertTrue(controller.script.isRunning)
        controller.script.addListener(object : ScriptEventListener {
            override fun onInputChange(id: String, value: ScriptInputValue) {
                told.add(id to value)
            }
        })
        controller.script.setNumber("value", 250f)
        assertEquals("value" to ScriptInputValue.Number(100f), next())
    }

    @Test
    fun anInputThatTheScriptRefusesIsNotTakenForItsValue() {
        assertNull(view.script.input("value"))
        load()
        assertTrue(waitUntil { view.script.isRunning })
        assertFalse(view.script.setText("value", "forty"))
        assertFalse(view.script.setNumber("value", Float.NaN))
        assertFalse(view.script.setNumber("nothing", 1f))
        assertFalse(view.script.fire("released"))
        assertEquals(ScriptInputValue.Number(40f), view.script.input("value"))
        assertNull(view.script.input("nothing"))

        assertTrue(view.script.setNumber("value", 60f))
        assertTrue(view.script.setNumber("value", 70f))
        assertEquals(ScriptInputValue.Number(70f), view.script.input("value"))
        Thread.sleep(300)
        assertEquals(ScriptInputValue.Number(70f), view.script.input("value"))
    }

    @Test
    fun aListAroundTheViewScrollsUnlessTheScriptHasTheInputToItself() {
        load()
        assertTrue(waitUntil { view.script.isRunning })
        assertFalse(scroll())
        view.script.captureInput = true
        assertTrue(scroll())
    }

    private fun scroll(): Boolean {
        var isTaken = false
        scenario.onActivity {
            val now = SystemClock.uptimeMillis()
            val pointer = MotionEvent.PointerProperties().apply { toolType = MotionEvent.TOOL_TYPE_MOUSE }
            val place = MotionEvent.PointerCoords().apply {
                x = 300f
                y = 300f
                setAxisValue(MotionEvent.AXIS_VSCROLL, -1f)
            }
            val event = MotionEvent.obtain(
                now, now, MotionEvent.ACTION_SCROLL, 1, arrayOf(pointer), arrayOf(place), 0, 0, 1f, 1f,
                0, 0, InputDevice.SOURCE_MOUSE, 0,
            )
            isTaken = view.onGenericMotionEvent(event)
            event.recycle()
        }
        return isTaken
    }

    @Test
    fun aScriptIsToldOfTouches() {
        load()
        assertTrue(waitUntil { view.script.isRunning })
        touch(MotionEvent.ACTION_DOWN, 480f, 300f)
        touch(MotionEvent.ACTION_MOVE, 300f, 110f)
        touch(MotionEvent.ACTION_UP, 300f, 110f)
        val all = generateSequence { told.poll(1, TimeUnit.SECONDS) }.toList()
        assertEquals("$all", 1, all.count { it == "released" to ScriptInputValue.Trigger(1) })
        assertEquals("value" to ScriptInputValue.Number(7f), all.last { it.first == "value" })
    }

    @Test
    fun aViewThatIsAttachedAgainRunsItsScriptAgainAndLoads() {
        load()
        assertTrue(waitUntil { view.script.isRunning })
        view.script.setNumber("value", 70f)
        scenario.onActivity { parent.removeView(view) }
        assertTrue(waitUntil { !view.script.isRunning })
        scenario.onActivity { parent.addView(view, FrameLayout.LayoutParams(600, 600)) }
        assertTrue(waitUntil { view.script.isRunning })
        assertEquals(ScriptInputValue.Number(70f), view.script.input("value"))

        view.script.unload()
        assertTrue(waitUntil { !view.script.isRunning })
        load()
        assertTrue(waitUntil { view.script.isRunning })
    }

    @Test
    fun aScriptWaitsIfItIsToldTo() {
        view.script.autoplay = false
        load()
        assertTrue(waitUntil { view.isLoaded || view.script.isRunning })
        Thread.sleep(300)
        assertFalse(view.script.isRunning)
        view.script.load("dial")
        assertTrue(waitUntil { view.script.isRunning })
    }

    @Test
    fun aScriptThatTakesTooLongIsStopped() {
        val errors = LinkedBlockingQueue<DotLottieError>()
        view.script.addListener(object : ScriptEventListener {
            override fun onError(error: DotLottieError, message: String) {
                errors.add(error)
            }
        })
        view.script.limit = 1
        load()
        assertEquals(DotLottieError.SCRIPT_TIMEOUT, errors.poll(5, TimeUnit.SECONDS))
        assertFalse(view.script.isRunning)

        for (limit in listOf(1 shl 28, 0)) {
            view.script.limit = limit
            view.script.load("dial")
            assertTrue(waitUntil { view.script.isRunning })
            Thread.sleep(200)
            assertTrue(view.script.isRunning)
        }
        view.script.load("nothing")
        assertEquals(DotLottieError.SCRIPT_NOT_FOUND, errors.poll(5, TimeUnit.SECONDS))
        assertTrue(errors.isEmpty())
    }

    @Test
    fun everyKindOfInputCrossesUnchanged() {
        val player = DotLottiePlayer(createDefaultConfig())
        try {
            assertTrue(player.setSwTarget(player.allocateBuffer(400, 240), 400u, 240u))
            player.loadDotlottieData(bytes("card.lottie"))
            assertTrue(player.isScriptRunning())
            val values = mapOf(
                "name" to ScriptInputValue.Text("Ada \uD83D\uDE80 é"),
                "plan" to ScriptInputValue.Choice(2),
                "accent" to ScriptInputValue.Color(Color.argb(0x80, 0xFF, 0x55, 0x33)),
                "bars" to ScriptInputValue.Numbers(listOf(3f, 0.5f, -8f)),
                "photo" to ScriptInputValue.Text(""),
            )
            values.forEach { (id, value) ->
                assertTrue(id, player.setScriptInput(id, value))
                assertEquals(value, player.scriptInput(id))
            }
            assertFalse(player.setScriptInput("name", ScriptInputValue.Number(1f)))
            assertFalse(player.setScriptInput("nothing", ScriptInputValue.Number(1f)))
            assertNull(player.scriptInput("nothing"))
            assertNull(player.scriptError())
        } finally {
            player.destroy()
        }
    }

    private companion object {
        const val ANIMATION = """{"v":"5.5.2","ip":0,"op":120,"fr":60,"w":100,"h":100,"layers":[{"ty":4,"ind":0,"st":0,"ip":0,"op":120,"ks":{"a":{"a":0,"k":[0,0]},"p":{"a":0,"k":[50,50]},"s":{"a":0,"k":[100,100]},"r":{"a":1,"k":[{"t":0,"s":[0],"o":{"x":[0],"y":[0]},"i":{"x":[1],"y":[1]}},{"t":120,"s":[360]}]},"o":{"a":0,"k":100}},"shapes":[{"ty":"rc","p":{"a":0,"k":[0,0]},"s":{"a":0,"k":[50,50]},"r":{"a":0,"k":0}},{"ty":"fl","o":{"a":0,"k":100},"c":{"a":0,"k":[1,0,0]}}]}]}"""
    }
}
