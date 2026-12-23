package com.lottiefiles.sample

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PointF
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dotlottie.dlplayer.AssetResolver
import com.dotlottie.dlplayer.DotLottieError
import com.dotlottie.dlplayer.DotLottiePlayer
import com.dotlottie.dlplayer.Pointer
import com.dotlottie.dlplayer.createDefaultConfig
import com.lottiefiles.dotlottie.core.drawable.DotLottieDrawable
import com.lottiefiles.dotlottie.core.util.DotLottieContent
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteOrder

/** Exercises the player APIs that sit directly on the dotlottie-rs C API. */
@RunWith(AndroidJUnit4::class)
class PlayerParityInstrumentedTest {
    private lateinit var player: DotLottiePlayer

    private fun readTestAsset(name: String): ByteArray =
        InstrumentationRegistry.getInstrumentation().context.assets.open(name).use { it.readBytes() }

    @Before
    fun setUp() {
        player = DotLottiePlayer(createDefaultConfig())
        val buffer = player.allocateBuffer(SIZE, SIZE)
        assertTrue(player.setSwTarget(buffer, SIZE.toUInt(), SIZE.toUInt()))
    }

    @After
    fun tearDown() {
        player.destroy()
    }

    // The SIZE x SIZE pixels at `buffer`, as the player wrote them.
    private fun pixelsAt(buffer: Long) =
        Pointer(buffer).getByteBuffer(0, SIZE.toLong() * SIZE * 4)
            .order(ByteOrder.nativeOrder()).asIntBuffer()

    // bezier_path.json exposes a triangle under "shape_path" and its fill under "shape_color".
    private fun loadBezierAnimation() {
        assertTrue(player.loadAnimationData(String(readTestAsset("bezier_path.json"))))
    }

    @Test
    fun slotIdsAndTypes() {
        loadBezierAnimation()

        assertEquals(setOf("shape_path", "shape_color"), player.getSlotIds().toSet())
        assertEquals("bezier_path", player.getSlotType("shape_path"))
        assertEquals("color", player.getSlotType("shape_color"))
        assertNull(player.getSlotType("missing"))
        assertNull(player.getSlot("missing"))
    }

    @Test
    fun setSlotThenReadItBack() {
        loadBezierAnimation()

        assertTrue(player.setSlot("shape_color", """{"a":0,"k":[0,1,0,1]}"""))

        val color = JSONObject(player.getSlot("shape_color")!!).getJSONArray("k")
        assertEquals(0.0, color.getDouble(0), 0.0)
        assertEquals(1.0, color.getDouble(1), 0.0)
        assertTrue(JSONObject(player.getSlots()).has("shape_color"))
        assertFalse(player.setSlot("shape_color", "not json"))
    }

    @Test
    fun resetSlotRestoresTheAnimationValue() {
        loadBezierAnimation()
        val original = player.getSlot("shape_color")

        assertTrue(player.setSlot("shape_color", """{"a":0,"k":[0,1,0,1]}"""))
        assertTrue(player.resetSlot("shape_color"))
        assertEquals(original, player.getSlot("shape_color"))

        assertTrue(player.setSlot("shape_color", """{"a":0,"k":[0,0,1,1]}"""))
        assertTrue(player.resetSlots())
        assertEquals(original, player.getSlot("shape_color"))
    }

    @Test
    fun changingTheConfigKeepsSlotOverrides() {
        loadBezierAnimation()
        assertTrue(player.setSlot("shape_color", """{"a":0,"k":[0,1,0]}"""))
        val overridden = player.getSlot("shape_color")

        val config = player.config()
        config.loopCount = 3u
        player.setConfig(config)

        assertEquals(3u, player.config().loopCount)
        assertEquals(overridden, player.getSlot("shape_color"))
    }

    // themes.lottie is a red square with the themes "green" and "blue". Loads it into a player
    // whose config asks for `themeId`.
    private fun loadThemedAnimation(themeId: String) {
        player.destroy()
        player = DotLottiePlayer(createDefaultConfig().apply { this.themeId = themeId })
        val buffer = player.allocateBuffer(SIZE, SIZE)
        assertTrue(player.setSwTarget(buffer, SIZE.toUInt(), SIZE.toUInt()))
        assertTrue(player.loadDotlottieData(readTestAsset("themes.lottie")))
    }

    // The color in the middle of the buffer, without drawing again.
    private fun shownColor() = pixelsAt(player.bufferPtr()).get(SIZE * SIZE / 2 + SIZE / 2)

    @Test
    fun loadDrawsTheThemeOfTheConfig() {
        loadThemedAnimation(themeId = "green")

        assertEquals("green", player.activeThemeId())
        assertEquals(GREEN, shownColor())

        // Every new file, since a load clears the theme.
        assertTrue(player.setTheme("blue"))
        assertTrue(player.loadDotlottieData(readTestAsset("themes.lottie")))
        assertEquals("green", player.activeThemeId())
        assertEquals(GREEN, shownColor())
    }

    @Test
    fun loadKeepsTheAnimationWithoutAThemeInTheConfig() {
        loadThemedAnimation(themeId = "")
        assertEquals(RED, shownColor())

        // Nor does a theme the file does not have fail the load.
        loadThemedAnimation(themeId = "missing")
        assertEquals("", player.activeThemeId())
        assertEquals(RED, shownColor())
    }

    @Test
    fun changingTheConfigKeepsTheThemeAndSlotsSetSince() {
        loadThemedAnimation(themeId = "green")
        fun changeSpeed(speed: Float) = player.setConfig(player.config().apply { this.speed = speed })

        assertTrue(player.setTheme("blue"))
        changeSpeed(2f)
        assertEquals("blue", player.activeThemeId())

        assertTrue(player.setSlot("fill", """{"a":0,"k":[1,1,0]}"""))
        val overridden = player.getSlot("fill")
        changeSpeed(3f)
        assertEquals(overridden, player.getSlot("fill"))

        assertTrue(player.resetTheme())
        changeSpeed(4f)
        assertEquals("", player.activeThemeId())
        assertEquals(4f, player.config().speed)
    }

    @Test
    fun changingTheThemeOfTheConfigAppliesIt() {
        loadThemedAnimation(themeId = "green")

        // The same Config object, changed and sent again as the drawable does.
        val config = player.config()
        config.themeId = "blue"
        player.setConfig(config)
        assertEquals("blue", player.activeThemeId())

        config.themeId = ""
        player.setConfig(config)
        assertEquals("", player.activeThemeId())
    }

    @Test
    fun bezierPathSlot() {
        loadBezierAnimation()
        val square = listOf(PointF(-80f, -80f), PointF(80f, -80f), PointF(80f, 80f), PointF(-80f, 80f))

        assertTrue(player.setBezierPathSlot("shape_path", square, closed = true))

        val path = JSONObject(player.getSlot("shape_path")!!).getJSONObject("k")
        assertEquals(4, path.getJSONArray("v").length())
        assertEquals(-80.0, path.getJSONArray("v").getJSONArray(0).getDouble(0), 0.0)
        assertEquals(0.0, path.getJSONArray("i").getJSONArray(1).getDouble(0), 0.0)
        assertTrue(path.getBoolean("c"))

        val tangents = square.map { PointF(10f, 10f) }
        assertTrue(player.setBezierPathSlot("shape_path", square, closed = false, tangents, tangents))
        val curved = JSONObject(player.getSlot("shape_path")!!).getJSONObject("k")
        assertEquals(10.0, curved.getJSONArray("o").getJSONArray(2).getDouble(1), 0.0)
        assertFalse(curved.getBoolean("c"))

        // Tangent arrays must match the vertex count, and a path needs at least one vertex.
        assertFalse(player.setBezierPathSlot("shape_path", square, true, tangents.take(2), null))
        assertFalse(player.setBezierPathSlot("shape_path", emptyList(), true))
    }

    @Test
    fun stateMachineDefinitionById() {
        assertTrue(player.loadDotlottieData(readTestAsset("star_rating.lottie")))

        val id = player.manifest().stateMachines!!.first().id
        assertEquals("star-rating", id)
        // The manifest gives this animation no name; it must not come back as the string "null".
        assertNull(player.manifest().animations.first().name)
        assertTrue(JSONObject(player.getStateMachine(id)!!).has("states"))
        assertNull(player.getStateMachine("missing"))

        assertTrue(player.loadStateMachine(id))
        assertTrue(player.stateMachineStart())
        assertEquals("Running", player.stateMachineStatus())
    }

    @Test
    fun stateMachineResetAndInputs() {
        loadBezierAnimation()
        assertTrue(player.loadStateMachineData(STATE_MACHINE))
        assertTrue(player.stateMachineStart())

        assertEquals(
            mapOf("rating" to "Numeric", "on" to "Boolean", "label" to "String", "tap" to "Event"),
            player.stateMachineGetInputs().filterKeys { !it.startsWith("@") }
        )

        assertEquals("first", player.stateMachineCurrentState())

        assertTrue(player.stateMachineSetNumericInput("rating", 5f))
        assertEquals(5f, player.stateMachineGetNumericInput("rating"))
        assertTrue(player.stateMachineResetInput("rating"))
        assertEquals(3f, player.stateMachineGetNumericInput("rating"))

        // An unknown input is reported, not ignored.
        assertFalse(player.stateMachineSetNumericInput("missing", 1f))
        assertFalse(player.stateMachineResetInput("missing"))
    }

    @Test
    fun stringsLongerThanTheStackBufferComeBackWhole() {
        loadBezierAnimation()
        assertTrue(player.loadStateMachineData(STATE_MACHINE))
        assertTrue(player.stateMachineStart())

        // The bridge reads short strings into a 256-byte buffer and retries longer ones.
        for (length in listOf(0, 255, 256, 257, 5000)) {
            val value = "x".repeat(length)
            assertTrue(player.stateMachineSetStringInput("label", value))
            assertEquals(value, player.stateMachineGetStringInput("label"))
        }
    }

    @Test
    fun loadErrorsNameTheCause() {
        assertNull(player.lastLoadError)

        assertFalse(player.loadAnimationData("not a lottie"))
        assertEquals(DotLottieError.INVALID_ANIMATION, player.lastLoadError)

        assertFalse(player.loadDotlottieData(ByteArray(64) { it.toByte() }))
        assertEquals(DotLottieError.INVALID_ARCHIVE, player.lastLoadError)

        assertTrue(player.loadDotlottieData(readTestAsset("star_rating.lottie")))
        assertNull(player.lastLoadError)

        assertFalse(player.loadAnimation("missing"))
        assertEquals(DotLottieError.ANIMATION_NOT_FOUND, player.lastLoadError)
    }

    @Test
    fun loadingBeforeARenderTargetIsSetIsRefused() {
        val bare = DotLottiePlayer(createDefaultConfig())
        try {
            assertFalse(bare.loadAnimationData(String(readTestAsset("bezier_path.json"))))
            assertEquals(DotLottieError.INSUFFICIENT_CONDITION, bare.lastLoadError)
        } finally {
            bare.destroy()
        }
    }

    @Test
    fun threadCountIsSharedByEveryPlayer() {
        // setUp's player holds the renderer on the default count, so another count is refused.
        assertFalse(DotLottiePlayer.setThreads(4u))
        assertTrue(DotLottiePlayer.setThreads(0u))

        player.destroy()
        try {
            assertTrue(DotLottiePlayer.setThreads(2u))
            val threaded = DotLottiePlayer(createDefaultConfig())
            try {
                val buffer = threaded.allocateBuffer(SIZE, SIZE)
                assertTrue(threaded.setSwTarget(buffer, SIZE.toUInt(), SIZE.toUInt()))
                // Loading draws the first frame.
                assertTrue(threaded.loadAnimationData(String(readTestAsset("bezier_path.json"))))
                val pixels = pixelsAt(buffer)
                assertTrue((0 until SIZE * SIZE).any { pixels.get(it) != 0 })
            } finally {
                threaded.destroy()
            }
        } finally {
            DotLottiePlayer.setThreads(0u)
        }
    }

    @Test
    fun renderTargetWiderThanTheFrameKeepsItsPadding() {
        // A 96px-wide frame in rows of 128 pixels: the 32 pixels after each row are not the
        // player's to touch.
        val width = 96
        val buffer = player.bufferPtr()
        val pixels = pixelsAt(buffer)
        val sentinel = 0x12345678
        for (i in 0 until SIZE * SIZE) pixels.put(i, sentinel)

        assertTrue(player.setSwTarget(buffer, width.toUInt(), SIZE.toUInt(), stride = SIZE.toUInt()))
        loadBezierAnimation()

        var drawn = 0
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val pixel = pixels.get(y * SIZE + x)
                if (x >= width) assertEquals("padding at ($x, $y)", sentinel, pixel) else if (pixel != 0) drawn++
            }
        }
        assertTrue("the frame was drawn", drawn > 0)

        // A frame cannot be wider than its rows.
        assertFalse(player.setSwTarget(buffer, SIZE.toUInt(), SIZE.toUInt(), stride = width.toUInt()))
    }

    @Test
    fun drawableLoopCountReachesThePlayer() {
        val content = DotLottieContent.Json(String(readTestAsset("bezier_path.json")))
        var configured: UInt? = null

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val drawable = DotLottieDrawable(
                animationData = content,
                width = SIZE,
                height = SIZE,
                dotLottieEventListener = mutableListOf(),
                config = createDefaultConfig()
            )
            // The player is created lazily on the first draw.
            drawable.draw(Canvas(Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)))

            drawable.loopCount = 3u

            // The drawable only exposes the number of completed loops, so read the player's config.
            val field = DotLottieDrawable::class.java.getDeclaredField("dlPlayer").apply { isAccessible = true }
            configured = (field.get(drawable) as DotLottiePlayer).config().loopCount
            drawable.release()
        }

        assertEquals(3u, configured)
    }

    @Test
    fun assetResolverSuppliesExternalImages() {
        val requested = mutableListOf<String>()
        val redPng = Base64.decode(RED_PNG, Base64.DEFAULT)

        assertTrue(
            player.setAssetResolver { src ->
                requested.add(src)
                redPng
            }
        )
        // external_assets.json references one remote image and one external path.
        assertTrue(player.loadAnimationData(String(readTestAsset("external_assets.json"))))
        player.setFrame(0f)
        player.render()

        assertEquals(2, requested.size)
        assertTrue(requested.any { it.startsWith("https://") })
    }

    @Test
    fun assetResolverThatThrowsOrSkipsDoesNotBreakLoading() {
        var calls = 0
        val resolver = AssetResolver { src ->
            calls++
            if (src.startsWith("https://")) throw IllegalStateException("boom") else null
        }

        assertTrue(player.setAssetResolver(resolver))
        assertTrue(player.loadAnimationData(String(readTestAsset("external_assets.json"))))
        player.render()
        assertEquals(2, calls)

        // Clearing stops further calls on the next load.
        assertTrue(player.setAssetResolver(null))
        assertTrue(player.loadAnimationData(String(readTestAsset("external_assets.json"))))
        player.render()
        assertEquals(2, calls)
    }

    private companion object {
        const val SIZE = 128

        // As the player writes them, ABGR.
        const val RED = 0xFF0000FF.toInt()
        const val GREEN = 0xFF00FF00.toInt()

        const val STATE_MACHINE = """
            {
              "initial": "first",
              "states": [
                {"name": "first", "type": "PlaybackState", "animation": "", "transitions": []},
                {"name": "second", "type": "PlaybackState", "animation": "", "transitions": []}
              ],
              "inputs": [
                {"type": "Numeric", "name": "rating", "value": 3.0},
                {"type": "Boolean", "name": "on", "value": false},
                {"type": "String", "name": "label", "value": "hello"},
                {"type": "Event", "name": "tap"}
              ],
              "interactions": []
            }
        """

        // 8x8 solid red PNG, the same asset the dotlottie-rs resolver tests use.
        const val RED_PNG =
            "iVBORw0KGgoAAAANSUhEUgAAAAgAAAAICAYAAADED76LAAAAEklEQVR4nGP4z8DwHx9mGBkKAMLXf4EvceABAAAAAElFTkSuQmCC"
    }
}
