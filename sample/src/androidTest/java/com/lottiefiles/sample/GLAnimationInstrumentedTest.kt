package com.lottiefiles.sample

import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lottiefiles.dotlottie.core.ExperimentalDotLottieGLApi
import com.lottiefiles.dotlottie.core.model.Config
import com.lottiefiles.dotlottie.core.util.DotLottieEventListener
import com.lottiefiles.dotlottie.core.util.DotLottieSource
import com.lottiefiles.dotlottie.core.widget.DotLottieGLAnimation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalDotLottieGLApi::class)
@RunWith(AndroidJUnit4::class)
class GLAnimationInstrumentedTest {
    private val themes = InstrumentationRegistry.getInstrumentation().context.assets
        .open("themes.lottie").use { DotLottieSource.Data(it.readBytes()) }

    @Test
    fun eachLoadUsesTheThemeOfItsOwnConfig() {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            val loads = Semaphore(0)
            lateinit var view: DotLottieGLAnimation
            scenario.onActivity {
                view = DotLottieGLAnimation(it)
                view.addEventListener(object : DotLottieEventListener {
                    override fun onLoad() = loads.release()
                })
                it.setContentView(view)
            }

            for (themeId in listOf("green", "", "blue")) {
                val config = Config.Builder().source(themes).themeId(themeId).build()
                scenario.onActivity { view.load(config) }
                assertTrue(loads.tryAcquire(10, TimeUnit.SECONDS))
                assertEquals(themeId, view.activeThemeId)
            }
        }
    }
}
