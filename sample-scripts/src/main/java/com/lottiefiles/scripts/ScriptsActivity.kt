package com.lottiefiles.scripts

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

private val Page = Color(0xFF030712)
private val Accent = Color(0xFF00DEB5)
private val Body = Color(0xFFD1D5DB)
private val Muted = Color(0xFF9CA3AF)
private val Raised = Color(0x1AFFFFFF)

/**
 * The script demos of the web, on a phone. To start with one of them, and in full screen:
 *
 *     adb shell am start -n com.lottiefiles.scripts/.ScriptsActivity --es demo ink --ez full true
 */
class ScriptsActivity : ComponentActivity() {
    private var demo by mutableStateOf(scriptDemos.first())
    private var isFull by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        read(intent)
        setContent {
            MaterialTheme(darkColorScheme(primary = Accent, background = Page)) {
                Scripts(demo, isFull, onDemo = { demo = it }, onFull = { isFull = it })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    private fun read(intent: Intent) {
        val id = intent.getStringExtra("demo") ?: return
        demo = scriptDemos.find { it.id == id } ?: demo
        isFull = intent.getBooleanExtra("full", false)
    }
}

@Composable
private fun Scripts(
    demo: ScriptDemo,
    isFull: Boolean,
    onDemo: (ScriptDemo) -> Unit,
    onFull: (Boolean) -> Unit,
) {
    val activity = LocalContext.current as ComponentActivity
    val settings = remember { activity.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var level by remember { mutableFloatStateOf(settings.getFloat("volume", FIRST_LEVEL)) }
    var isMuted by remember { mutableStateOf(false) }
    val state = remember(demo) { StageState() }
    // A phone that is turned on its side shows the demo alone as well.
    val isWide = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isAlone = isFull || isWide

    SideEffect {
        activity.requestedOrientation =
            if (isFull) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isAlone) hide(WindowInsetsCompat.Type.systemBars())
            else show(WindowInsetsCompat.Type.systemBars())
        }
    }
    BackHandler(isFull) { onFull(false) }

    Column(Modifier.fillMaxSize().background(Page).then(if (isAlone) Modifier else Modifier.statusBarsPadding())) {
        // It stays the same view in both, so a game goes on as the phone is turned.
        Box(if (isAlone) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            key(demo) {
                DemoStage(
                    demo, state,
                    // Squared, as ears hear it: half of the slider then sounds half as loud.
                    volume = if (isMuted) 0f else level * level,
                    modifier = Modifier.fillMaxSize().background(Color.Black),
                )
            }
            state.error?.let {
                Text(
                    it,
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color(0xE6450A0A)).padding(12.dp),
                    color = Color(0xFFFECACA), fontSize = 13.sp,
                )
            }
            if (isAlone) {
                Row(Modifier.align(Alignment.TopCenter).padding(8.dp), Arrangement.spacedBy(8.dp)) {
                    demo.keys.forEach { (label, key) -> Chip(label, isFaint = true) { state.press(key) } }
                }
            }
        }
        if (isAlone) return@Column

        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp)
                .windowInsetsPadding(WindowInsets.navigationBars),
            Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Fact("${state.framesPerSecond.takeIf { it > 0 } ?: "–"}", "Frames a second")
                Fact("${threads()}", "Threads")
                Fact("${remember(demo) { sizeOf(activity, demo) }} KB", "The .lottie")
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                Chip("Full screen", isMain = true) { onFull(true) }
                demo.keys.forEach { (label, key) -> Chip(label) { state.press(key) } }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Volume", color = Muted, fontSize = 14.sp)
                Slider(
                    value = if (isMuted) 0f else level,
                    onValueChange = {
                        level = it
                        isMuted = false
                        settings.edit().putFloat("volume", it).apply()
                    },
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                Chip(if (isMuted) "Unmute" else "Mute") { isMuted = !isMuted }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(demo.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(demo.about, color = Body, fontSize = 15.sp, lineHeight = 21.sp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                demo.controls.forEach { (what, does) ->
                    Row {
                        Text(what, Modifier.width(128.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(does, color = Body, fontSize = 14.sp)
                    }
                }
            }
            scriptDemos.forEach { DemoCard(it, isShown = it === demo) { onDemo(it) } }
        }
    }
}

@Composable
private fun Fact(value: String, name: String) {
    Column {
        Text(value, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(name, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun Chip(label: String, isMain: Boolean = false, isFaint: Boolean = false, onClick: () -> Unit) {
    Text(
        label,
        Modifier.clip(RoundedCornerShape(8.dp))
            .background(if (isMain) Accent else Raised)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = if (isFaint) 6.dp else 10.dp),
        color = if (isMain) Page else if (isFaint) Color(0x99FFFFFF) else Color.White,
        fontSize = 13.sp, fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun DemoCard(demo: ScriptDemo, isShown: Boolean, onClick: () -> Unit) {
    val assets = LocalContext.current.assets
    val poster = remember(demo) {
        assets.open(demo.poster).use(BitmapFactory::decodeStream).asImageBitmap()
    }
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Color(0x0DFFFFFF))
            .border(2.dp, if (isShown) Accent else Color.Transparent, shape)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(poster, null, Modifier.width(136.dp).aspectRatio(16f / 9f), contentScale = ContentScale.Crop)
        Column(Modifier.padding(12.dp)) {
            Text(demo.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(demo.tagline, color = Body, fontSize = 13.sp, lineHeight = 17.sp)
        }
    }
}

private fun sizeOf(context: Context, demo: ScriptDemo) =
    context.assets.open(demo.file).use { Math.round(it.available() / 1000f) }

/** As many as the player gives to scripts, unless it is told otherwise. */
private fun threads() = Runtime.getRuntime().availableProcessors().coerceAtMost(8)

// Quiet enough for who does not expect sound.
private const val FIRST_LEVEL = 0.3f
