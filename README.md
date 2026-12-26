<p align="center">
  <img
    src="https://lottie.host/c254e158-7a32-4fd5-8822-405f42e178d9/XYe7rtDZEf.svg"
    alt="dotLottie Web"
    width="550"
  />
</p>

<h1 align="center">dotLottie Android</h1>

> [!TIP]
> Looking for animations to use with this player? Browse **[100,000+ free Lottie animations](https://lottiefiles.com/free-animations?utm_source=npm&utm_medium=readme)** and grab any of them as `.lottie` or `.json`, or create your own with [Lottie Creator](https://lottiefiles.com/lottie-creator?utm_source=npm&utm_medium=readme).

<p align="center">
  <a href="https://android-arsenal.com/api?level=21"><img alt="API" src="https://img.shields.io/badge/API-21%2B-brightgreen.svg?style=flat"/></a>
  <a href="https://jitpack.io/#LottieFiles/dotlottie-android"><img alt="API" src="https://jitpack.io/v/LottieFiles/dotlottie-android.svg"/></a>
  <a href="https://github.com/LottieFiles/dotlottie-rs/releases/tag/v0.1.60"><img alt="API" src="https://img.shields.io/badge/dotlottie--rs-0.1.60-blue"/></a>
  <a href="LICENSE"><img alt="License" src="https://img.shields.io/badge/License-MIT-yellow.svg"/></a>
</p>
<br />

<p align="center">  
A powerful Android library for rendering Lottie and dotLottie animations with advanced features like interactivity and theming
</p>

<br>

## Introduction

**dotLottie Android** is a comprehensive Android library for rendering Lottie and dotLottie animations. It provides a simple and intuitive API for loading, playing, and controlling animations, as well as advanced features like interactivity, theming, and state machines. Built with [dotLottie-rs](https://github.com/LottieFiles/dotlottie-rs) for high-performance rendering, it supports both traditional Android Views and Jetpack Compose.

### What is dotLottie?

dotLottie is an open-source file format that bundles one or more Lottie animations along with their assets into a single, compressed `.lottie` file. It uses ZIP compression for efficient storage and distribution. The format also supports advanced features like:

- **Interactive animations** with state machines
- **Dynamic theming** for customizable appearances
- **Multi-animation support** in a single file
- **Efficient compression** for smaller file sizes

This makes dotLottie a powerful tool for creating dynamic and interactive animations that go beyond traditional Lottie capabilities.

[Learn more about dotLottie](https://lottiefiles.com/dotlottie)

> Full documentation is available at [docs.lottiefiles.com](https://docs.lottiefiles.com/en/runtimes/distributions/android).

## Demo

You can find and run the sample application in the `sample` directory.

<p align="center">
  <img src="/assets/preview-1.gif" width="32%"/>
</p>

## Installation

### Maven Central (recommended)

```kotlin
repositories {
    mavenCentral()
}
```

```kotlin
dependencies {
    implementation("com.lottiefiles:dotlottie-android:0.5.0")
}
```

### JitPack

```kotlin
repositories {
    maven(url = "https://jitpack.io")
}
```

```kotlin
dependencies {
    implementation("com.github.LottieFiles:dotlottie-android:0.5.0")
}
```

## Getting started

If your Android application is built using XML layouts, you simply need to add `DotLottieAnimation` to your layout file and define parameters such as speed, animation source, etc.

### Using XML

First, place your animation in the assets folder of your Android project and add `DotLottieAnimation` to your XML file:

```xml
    <com.lottiefiles.dotlottie.core.widget.DotLottieAnimation
        android:id="@+id/lottie_view"
        android:layout_width="200dp"
        app:speed="3"
        app:src="swinging.json"
        android:layout_height="200dp" />
```

### Using Kotlin code

In your Kotlin code, get a reference to the component you added to your layout. This gives you access to methods that allow you to interact with the animation:

```kotlin
val dotLottieAnimationView = findViewById<DotLottieAnimation>(R.id.lottie_view)
```

Set up the initial animation configuration:

#### Traditional UI

```kotlin
import com.lottiefiles.dotlottie.core.model.Config

val config = Config.Builder()
    .autoplay(true)
    .speed(1f)
    .loop(true)
    .source(DotLottieSource.Url("https://lottiefiles-mobile-templates.s3.amazonaws.com/ar-stickers/swag_sticker_piggy.lottie"))
//    .source(DotLottieSource.Asset("file.json")) // asset from the asset folder .json or .lottie
//    .source(DotLottieSource.Res(R.raw.animation)) // resource from raw resources .json or .lottie
    .useInterpolation(true)
    .playMode(Mode.Forward)
    .build()
dotLottieAnimationView.load(config)
```

### Using JetPack Compose

```kotlin
import com.lottiefiles.dotlottie.core.compose.ui.DotLottieAnimation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import com.lottiefiles.dotlottie.core.util.DotLottieSource
import com.dotlottie.dlplayer.Mode

fun ExampleComposeComponent() {
    DotLottieAnimation(
        source = DotLottieSource.Url("https://lottiefiles-mobile-templates.s3.amazonaws.com/ar-stickers/swag_sticker_piggy.lottie"), // from url .lottie / .json
//        source = DotLottieSource.Asset("file.json"), // from asset .lottie / .json
//        source = DotLottieSource.Res(R.raw.animation), // from raw resources .json or .lottie
//        source = DotLottieSource.Json("{"v":"4.8.0","meta":{"g":"LottieFiles .........."), // lottie json string
//        source = DotLottieSource.Data(ByteArray), // dotLottie data as ByteArray
        autoplay = true,
        loop = true,
        speed = 3f,
        useFrameInterpolation = false,
        playMode = Mode.FORWARD,
        modifier = Modifier.background(Color.LightGray)
    )
}
```

#### Controlling player using JetPack Compose

```kotlin
import com.lottiefiles.dotlottie.core.compose.ui.DotLottieAnimation
import com.lottiefiles.dotlottie.core.compose.runtime.DotLottieController
import com.lottiefiles.dotlottie.core.util.DotLottieSource
import com.dotlottie.dlplayer.Mode

fun ExampleComposeComponent() {
    val dotLottieController = remember { DotLottieController() }

    // This effect runs once when the composable enters the composition
    LaunchedEffect(UInt) {
        dotLottieController.setLoop(true)
        dotLottieController.setSpeed(3f)
        // You can control the animation directly using the controller
        dotLottieController.play()

        // In a real app, you would call these methods from button clicks
        // or other user events.
        // For example:
        // Button(onClick = { dotLottieController.pause() }) { Text("Pause") }
        // Button(onClick = { dotLottieController.stop() }) { Text("Stop") }
    }

    DotLottieAnimation(
        source = DotLottieSource.Url("https://lottiefiles-mobile-templates.s3.amazonaws.com/ar-stickers/swag_sticker_piggy.lottie"), // url of .json or .lottie
        autoplay = false,
        loop = false,
        speed = 1f,
        useFrameInterpolation = false,
        playMode = Mode.FORWARD,
        controller = dotLottieController
    )
}

```

## State Machine Support

DotLottie Android supports interactive animations with state machines for advanced user interactions:

### Loading State Machines

```kotlin
// Load state machine by ID from .lottie file
dotLottieAnimationView.stateMachineLoad("state_machine_id")

// Or load state machine from JSON data
dotLottieAnimationView.stateMachineLoadData(stateMachineJsonData)

// Start the state machine
dotLottieAnimationView.stateMachineStart()
```

### State Machine Events

Monitor state machine events by implementing `StateMachineEventListener`:

```kotlin
private val stateMachineListener = object : StateMachineEventListener {
    override fun onStateEntered(enteringState: String) {
        Log.d(TAG, "Entered state: $enteringState")
    }

    override fun onStateExit(leavingState: String) {
        Log.d(TAG, "Exited state: $leavingState")
    }

    override fun onTransition(previousState: String, newState: String) {
        Log.d(TAG, "Transitioned from $previousState to $newState")
    }

    override fun onNumericInputValueChange(inputName: String, oldValue: Float, newValue: Float) {
        Log.d(TAG, "Input $inputName changed from $oldValue to $newValue")
    }

    override fun onStringInputValueChange(inputName: String, oldValue: String, newValue: String) {
        Log.d(TAG, "Input $inputName changed from $oldValue to $newValue")
    }

    override fun onBooleanInputValueChange(inputName: String, oldValue: Boolean, newValue: Boolean) {
        Log.d(TAG, "Input $inputName changed from $oldValue to $newValue")
    }

    override fun onInputFired(inputName: String) {
        Log.d(TAG, "Input fired: $inputName")
    }

    override fun onCustomEvent(message: String) {
        Log.d(TAG, "Custom event: $message")
    }

    override fun onError(message: String) {
        Log.e(TAG, "State machine error: $message")
    }
}

// Add the listener
dotLottieAnimationView.addStateMachineEventListener(stateMachineListener)
```

### State Machine Input Controls

```kotlin
// Set input values
dotLottieAnimationView.stateMachineSetNumericInput("inputName", 42.0f)
dotLottieAnimationView.stateMachineSetStringInput("inputName", "value")
dotLottieAnimationView.stateMachineSetBooleanInput("inputName", true)

// Get input values
val numericValue = dotLottieAnimationView.stateMachineGetNumericInput("inputName")
val stringValue = dotLottieAnimationView.stateMachineGetStringInput("inputName")
val booleanValue = dotLottieAnimationView.stateMachineGetBooleanInput("inputName")

// Fire events
dotLottieAnimationView.stateMachineFireEvent("eventName")

// Get current state
val currentState = dotLottieAnimationView.stateMachineCurrentState()

// Stop state machine
dotLottieAnimationView.stateMachineStop()
```

## Performance Optimization

### Multi-threading Support

DotLottie Android can render on worker threads. The renderer is shared by every animation in the
process, so the thread count is one setting for the whole app. Set it once, before the first
animation is created, for example in `Application.onCreate()`:

```kotlin
import com.dotlottie.dlplayer.DotLottiePlayer

DotLottiePlayer.setThreads(4u) // 0, the default, renders on the calling thread
```

`setThreads` returns `false` if animations already exist and run on a different count.

The `threads` parameter of the composables, the `dotLottie_threads` XML attribute and
`Config.Builder.threads()` set the same shared value, so they only take effect on the first
animation. Prefer `DotLottiePlayer.setThreads()`.

### SIMD

The bundled native library renders with NEON on `arm64-v8a` and `armeabi-v7a`. On `armeabi-v7a`
NEON is detected at runtime, so devices without it still work. `x86` and `x86_64` use the scalar
renderer.

## Theme Support

DotLottie Android supports dynamic theming for .lottie files:

```kotlin
// Load theme by ID from .lottie file manifest
dotLottieAnimationView.loadTheme("theme_id")

// Load theme from JSON data
dotLottieAnimationView.loadThemeData(themeJsonData)
```

## Audio Support

Animations with embedded audio layers (MP3, WAV, FLAC, OGG and M4A) play their sound automatically.
Playback needs Android 8.0 (API 26) or newer at runtime; on older devices the animation plays silently.
Volume can be adjusted on any player, view, or controller:

```kotlin
dotLottieAnimationView.setAudioVolume(0.5f) // 0f (muted) to 1f (full), default 1f
```

The views and composables hand the application `Context` to the native audio backend for you. If you
drive `com.dotlottie.dlplayer.DotLottiePlayer` directly without a view, call
`com.lottiefiles.dotlottie.core.jni.DotLottiePlayer.ensureAndroidInitialized(context)` once before
loading an animation that contains audio.

## API Reference

#### Playback Control

- `play()`: Plays animation from the current frame.
- `pause()`: Pauses animation at the current frame.
- `stop()`: Stops and resets the animation to its initial frame.
- `setSpeed(Float)`: Sets animation speed (`1f` is normal).
- `setLoop(Boolean)`: Toggles animation looping.
- `setPlayMode(Mode)`: Sets playback direction (e.g., `Forward`, `Reverse`).
- `setSegment(Float, Float)`: Sets a specific frame segment to play.
- `setMarker(String)`: Plays the animation between a named marker.
- `setAudioVolume(Float)`: Sets the volume multiplier for audio layers (`0f` to `1f`, default `1f`).

#### Animation State & Properties

- `isPlaying`: `true` if the animation is currently playing.
- `isPaused`: `true` if the animation is paused.
- `isStopped`: `true` if the animation is stopped.
- `isLoaded`: `true` if an animation has been successfully loaded.
- `totalFrames`: The total number of frames in the animation.
- `currentFrame`: The current frame number.
- `duration`: The total animation duration in seconds.
- `speed`: The current animation speed.
- `audioVolume`: The current audio volume multiplier.
- `loop`: `true` if looping is enabled.
- `loopCount`: The number of times the animation has looped.

#### Configuration & Loading

- `load(Config)`: Loads an animation with a specified configuration.
- `setBackgroundColor(Int)`: Sets the animation's background color.
- `setUseFrameInterpolation(Boolean)`: Toggles frame interpolation for smoother playback.
- `setLayout(Fit, LayoutUtil.Alignment)`: Sets the animation layout configuration.

#### Performance

- `DotLottiePlayer.setThreads(UInt)`: Sets the number of rendering threads for every animation in the process. Call it before the first animation is created.

#### Theming

- `loadTheme(String)`: Loads a theme from the .lottie file by its ID.
- `loadThemeData(String)`: Loads a theme from theme JSON data.

#### Slots

- `getSlotIds()`: Lists the slot IDs in the loaded animation.
- `getSlotType(String)`: Returns a slot's type, such as `"color"`, `"scalar"` or `"bezier_path"`.
- `getSlot(String)` / `getSlots()`: Returns one slot, or all slots, as Lottie JSON.
- `setSlot(String, String)`: Sets one slot from its Lottie JSON value.
- `setBezierPathSlot(String, List<PointF>, Boolean, List<PointF>?, List<PointF>?)`: Replaces the geometry of a path slot. Tangents are optional.
- `resetSlot(String)` / `resetSlots()`: Restores slots to the values from the animation.
- `clearSlot(String)` / `clearSlots()`: Removes slot overrides.

#### External Assets

- `assetResolver(AssetResolver?)` (Config.Builder) and the `assetResolver` parameter of the `DotLottieAnimation` composable: supplies the bytes for assets the player cannot load itself, such as images referenced by a remote URL. It runs synchronously while the animation loads or renders, so return bytes you already have.

#### State Machine

- `stateMachineLoad(String)`: Loads a state machine by its ID.
- `stateMachineStart()`: Starts the loaded state machine.
- `stateMachineStop()`: Stops the state machine.
- `stateMachineFireEvent(String)`: Fires a named event.
- `stateMachineSetNumericInput(String, Float)`: Sets a numeric input value.
- `stateMachineSetStringInput(String, String)`: Sets a string input value.
- `stateMachineSetBooleanInput(String, Boolean)`: Sets a boolean input value.
- `stateMachineGetNumericInput(String)`: Gets a numeric input value.
- `stateMachineGetStringInput(String)`: Gets a string input value.
- `stateMachineGetBooleanInput(String)`: Gets a boolean input value.
- `stateMachineCurrentState()`: Returns the current state machine state.
- `stateMachineStatus()`: Returns the state machine status (`"Running"`, `"Tweening"` or `"Stopped"`).
- `getStateMachine(String)`: Returns the definition of a state machine in the loaded .lottie.
- `stateMachineGetInputs()`: Returns every input name mapped to its type.
- `stateMachineResetInput(String)`: Puts an input back to its initial value.
- `addStateMachineEventListener(StateMachineEventListener)`: Adds a listener for state machine events.

#### Events

It's possible to monitor events from your animation.
First, create an instance of `DotLottieEventListener` and attach it to the
`DotLottieAnimation` component:

```kotlin
private val eventListener = object : DotLottieEventListener {
    override fun onPlay() {
        Log.d(TAG, "onPlay")
    }

    override fun onPause() {
        Log.d(TAG, "onPause")
    }

    override fun onStop() {
        Log.d(TAG, "onStop")
    }

    override fun onFrame(frame: Float) {
        Log.d(TAG, "frame $frame")
    }

    override fun onComplete() {

    }

    override fun onDestroy() {

    }

    override fun onFreeze() {

    }

    override fun onLoad() {

    }

    override fun onLoop() {

    }

    override fun onUnFreeze() {

    }
}
```

When the player rejects an animation, `onLoadError(error: Throwable)` receives a
`DotLottieLoadException`. Its `error` says why, for example `INVALID_ARCHIVE` (not a readable
`.lottie` file), `ANIMATION_NOT_FOUND` (no animation with that id) or `INVALID_ANIMATION` (not valid
Lottie JSON):

```kotlin
override fun onLoadError(error: Throwable) {
    if (error is DotLottieLoadException) Log.e(TAG, "load failed: ${error.error}")
}
```

Attach the listener to the component:

```kotlin
dotLottieAnimationView.addEventListener(eventListener)

// For state machine events
dotLottieAnimationView.addStateMachineEventListener(stateMachineListener)
```

## Scripts

A `.lottie` can have a script in it, which draws, plays animations and sounds, and reacts to touches and keys. `DotLottieGLAnimation` runs scripts, as a view and as a composable, on `arm64-v8a` and `x86_64`. What the app gives a script and what it hears from it goes through `script`, which the view and `DotLottieController` have:

```kotlin
val controller = remember { DotLottieController() }

DotLottieGLAnimation(
    source = DotLottieSource.Asset("dial.lottie"),
    autoplay = true,
    controller = controller,
)

controller.script.setNumber("value", 40f)
controller.script.addListener(object : ScriptEventListener {
    override fun onInputChange(id: String, value: ScriptInputValue) { /* the script set it */ }
    override fun onError(message: String) { /* it did not start, or was stopped */ }
})
```

- The manifest of the `.lottie` lists the inputs of its script. One that is set before the file is loaded is there as the script starts.
- `script.captureInput = true` gives the script the touches and keys to itself, as a game wants it.
- `script.autoplay = false` has a script wait until `script.load(id)`. There is no limit on how long a script may take, and all GL views draw on one thread, so do this for files that you do not trust.

The app in [`sample-scripts`](sample-scripts) shows five of them.

## Building from Source with Custom Flags

This repo includes a Gradle plugin that lets you compile [dotlottie-rs](https://github.com/LottieFiles/dotlottie-rs) directly from source with custom Rust feature flags. This is useful when you need a trimmed-down binary (smaller APK) or want to enable or disable specific capabilities.

### Prerequisites

- [Rust toolchain](https://rustup.rs) with `cargo` on your `PATH`
- Android NDK (the version declared in `dotlottie/build.gradle.kts` under `ndkVersion`)
- The `deps/dotlottie-rs` submodule initialized:
  ```bash
  git submodule update --init --recursive
  ```

### Configuration

Open `dotlottie/build.gradle.kts` and configure the `dotlottieRust` block:

```kotlin
dotlottieRust {
    // Enable building from source (default: false — uses pre-built .so files)
    buildFromSource = true

    // Select which optional features to include.
    // The three core features (tvg, tvg-sw, c_api) are always included and cannot be removed.
    // Remove any line below to disable that feature and reduce binary size.
    features = listOf(
        "dotlottie",              // .lottie zip container support
        "state-machines",         // state machine support (requires dotlottie)
        "theming",                // theming support (requires dotlottie)
        "tvg-webp",               // WebP image support
        "tvg-png",                // PNG image support
        "tvg-jpg",                // JPEG image support
        "tvg-ttf",                // TrueType font support
        "tvg-lottie-expressions", // Lottie expression evaluation
        "tvg-threads",            // multi-threaded rendering
        "tvg-simd",               // NEON kernels on arm64-v8a and armeabi-v7a
        "audio",                  // audio layers (MP3)
        "audio-wav",              // WAV audio decoding
        "audio-flac",             // FLAC audio decoding
        "audio-ogg",              // OGG Vorbis audio decoding
        "audio-m4a",              // M4A/AAC audio decoding
        "script",                 // scripts in .lottie files, on arm64-v8a and x86_64
    )

    // Build only specific CPU architectures (default: all four).
    // Speeds up dev builds significantly:
    // abis = listOf("arm64-v8a", "x86_64")

    // Android API level (default: 21 = Android 5.0)
    // apiLevel = 21
}
```

### Running the Build

With `buildFromSource = true`, the Rust library is compiled automatically before every Android build. To compile it in isolation:

```bash
./gradlew :dotlottie:buildDotLottieRs
```

Built `.so` files are written to `dotlottie/src/main/jniLibs/` and the C header to `dotlottie/src/main/cpp/dotlottie_player.h`.

### Feature Reference

| Feature | Description | Default |
|---|---|---|
| `dotlottie` | `.lottie` zip container parsing | included |
| `state-machines` | Interactive state machine support | included |
| `theming` | Dynamic theming for `.lottie` files | included |
| `tvg-webp` | WebP image decoding | included |
| `tvg-png` | PNG image decoding | included |
| `tvg-jpg` | JPEG image decoding | included |
| `tvg-ttf` | TrueType font rendering | included |
| `tvg-lottie-expressions` | Lottie expression evaluation | included |
| `tvg-threads` | Multi-threaded rendering | included |
| `tvg-simd` | NEON kernels on `arm64-v8a` and `armeabi-v7a` | included |
| `script` | Scripts in `.lottie` files, on `arm64-v8a` and `x86_64` | included |

> **Note:** `tvg`, `tvg-sw`, and `c_api` are always compiled in and cannot be removed.

## Contributing

We welcome contributions! Please see our [`CONTRIBUTING.md`](CONTRIBUTING.md) file for guidelines on how to report issues, request features, and submit pull requests.

## Supported ABIs

The jniLibs in this library support the following ABIs:

- armeabi-v7a
- arm64-v8a
- x86_64
- x86

Our Jitpack release is a universal AAR that includes all supported ABIs. To reduce the size of your APK, you can exclude the ABIs that you do not require by configuring the abiFilters in your build.gradle.kts as shown below:

```kotlin
android {
  defaultConfig {
    ndk {
      abiFilters.add("arm64-v8a")
      abiFilters.add("armeabi-v7a")
    }
  }
}
```

## License

This project is licensed under the **MIT License**. See the [LICENSE](./LICENSE) file for details.
