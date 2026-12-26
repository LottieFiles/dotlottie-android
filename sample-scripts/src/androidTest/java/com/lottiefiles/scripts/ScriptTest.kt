package com.lottiefiles.scripts

import android.content.Context
import android.graphics.Color
import android.os.SystemClock
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * `dial.lottie` has a number `value`, which its script keeps from 0 to 100, and a trigger
 * `released` for the end of a drag. `card.lottie` has an input of most other kinds.
 */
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
        val test: Context = InstrumentationRegistry.getInstrumentation().context
        return test.assets.open(name).use { it.readBytes() }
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
    fun anInputThatIsSetBeforeThereIsAPlayerIsGivenOnce() {
        lateinit var late: DotLottieGLAnimation
        scenario.onActivity { activity ->
            late = DotLottieGLAnimation(activity)
            late.script.addListener(object : ScriptEventListener {
                override fun onInputChange(id: String, value: ScriptInputValue) {
                    told.add(id to value)
                }
            })
            // For a color that cannot be seen the script sets its own, once, in its `init`.
            late.script.setColor("accent", Color.TRANSPARENT)
            late.load(Config.Builder().source(DotLottieSource.Data(bytes("card.lottie"))).autoplay(true).build())
        }
        Thread.sleep(500)
        scenario.onActivity { parent.addView(late, FrameLayout.LayoutParams(600, 600)) }
        val own = ScriptInputValue.Color(Color.rgb(0x4F, 0x6B, 0xFF))
        assertEquals("accent" to own, next())
        assertEquals(own, late.script.input("accent"))
    }

    @Test
    fun whatTheAppSetIsThereForEachFileThatIsLoaded() {
        view.script.setNumber("value", 250f)
        repeat(2) {
            load()
            // Only a script that starts with more than 100 sets it.
            assertEquals("value" to ScriptInputValue.Number(100f), next())
        }
        assertNull(told.poll(1, TimeUnit.SECONDS))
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
    fun aScriptIsToldOfTouches() {
        load()
        assertTrue(waitUntil { view.script.isRunning })
        touch(MotionEvent.ACTION_DOWN, 480f, 300f)
        touch(MotionEvent.ACTION_MOVE, 300f, 110f)
        touch(MotionEvent.ACTION_UP, 300f, 110f)
        val all = generateSequence { told.poll(1, TimeUnit.SECONDS) }.toList()
        assertEquals("$all", 1, all.count { it == "released" to ScriptInputValue.Trigger(1) })
        // The dial starts at 40, and a quarter turn back is a third of its 270 degrees.
        assertEquals("value" to ScriptInputValue.Number(7f), all.last { it.first == "value" })
    }

    @Test
    fun aViewThatIsAttachedAgainRunsItsScriptAgainAndLoads() {
        load()
        assertTrue(waitUntil { view.script.isRunning })
        view.script.setNumber("value", 40f)
        scenario.onActivity { parent.removeView(view) }
        assertTrue(waitUntil { !view.script.isRunning })
        scenario.onActivity { parent.addView(view, FrameLayout.LayoutParams(600, 600)) }
        assertTrue(waitUntil { view.script.isRunning })
        assertEquals(ScriptInputValue.Number(40f), view.script.input("value"))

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
    fun aTextThatIsSetBeforeTheFileIsLoadedIsThereAsTheScriptStarts() {
        val player = DotLottiePlayer(createDefaultConfig())
        try {
            assertTrue(player.setSwTarget(player.allocateBuffer(400, 240), 400u, 240u))
            assertTrue(player.setScriptInput("name", ScriptInputValue.Text("Ada")))
            player.loadDotlottieData(bytes("card.lottie"))
            assertEquals(ScriptInputValue.Text("Ada"), player.scriptInput("name"))
        } finally {
            player.destroy()
        }
    }

    @Test
    fun everyKindOfInputCrossesUnchanged() {
        val player = DotLottiePlayer(createDefaultConfig())
        try {
            assertTrue(player.setSwTarget(player.allocateBuffer(400, 240), 400u, 240u))
            player.loadDotlottieData(bytes("card.lottie"))
            assertTrue(player.isScriptRunning())
            val values = mapOf(
                // Of four bytes in UTF-8, which JNI's own strings do not have.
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
}
