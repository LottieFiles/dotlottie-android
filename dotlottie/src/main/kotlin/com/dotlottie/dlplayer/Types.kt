package com.dotlottie.dlplayer

/**
 * Animation playback mode
 */
enum class Mode(val value: Int) {
    FORWARD(0),
    REVERSE(1),
    BOUNCE(2),
    REVERSE_BOUNCE(3);

    companion object {
        fun fromValue(value: Int): Mode = entries.find { it.value == value } ?: FORWARD
    }
}

/**
 * Layout fit mode for animation rendering
 */
enum class Fit(val value: Int) {
    CONTAIN(0),
    FILL(1),
    COVER(2),
    FIT_WIDTH(3),
    FIT_HEIGHT(4),
    NONE(5);

    companion object {
        fun fromValue(value: Int): Fit = entries.find { it.value == value } ?: CONTAIN
    }
}

/**
 * Layout configuration for animation rendering
 */
data class Layout(
    val fit: Fit,
    val align: List<Float>
) {
    init {
        require(align.size == 2) { "Align must have exactly 2 values (x, y)" }
    }
}

/**
 * Animation marker
 */
data class Marker(
    val name: String,
    val start: Float,
    val end: Float
)

/**
 * DotLottie manifest
 */
data class Manifest(
    val activeAnimationId: String?,
    val animations: List<Animation>,
    val author: String?,
    val description: String?,
    val generator: String?,
    val initial: ManifestInitial?,
    val keywords: String?,
    val revision: UInt?,
    val themes: List<Theme>?,
    val stateMachines: List<StateMachine>?,
    val version: String?,
    val customData: Map<String, String>?
) {
    data class Animation(
        val id: String,
        val name: String?,
        val themes: List<String>?,
        val initialTheme: String?,
        val background: String?
    )

    data class Theme(
        val id: String,
        val name: String?
    )

    data class StateMachine(
        val id: String,
        val name: String?
    )
}

/**
 * Configuration for DotLottiePlayer
 */
data class Config(
    var mode: Mode = Mode.FORWARD,
    var loopAnimation: Boolean = false,
    var loopCount: UInt = 0u,
    var speed: Float = 1f,
    var useFrameInterpolation: Boolean = false,
    var autoplay: Boolean = false,
    var segment: List<Float> = emptyList(),
    var backgroundColor: UInt = 0u,
    var layout: Layout = createDefaultLayout(),
    var marker: String = "",
    var themeId: String = "",
    var stateMachineId: String = "",
    var animationId: String = ""
)

/**
 * Helper function to create default layout (Contain with center alignment)
 */
fun createDefaultLayout(): Layout = Layout(Fit.CONTAIN, listOf(0.5f, 0.5f))

/**
 * Helper function to create default config
 */
fun createDefaultConfig(): Config = Config()

/**
 * Event types for state machine interaction (input events)
 */
sealed class Event(val tag: Int) {
    data class PointerDown(val x: Float, val y: Float) : Event(0)
    data class PointerUp(val x: Float, val y: Float) : Event(1)
    data class PointerMove(val x: Float, val y: Float) : Event(2)
    data class PointerEnter(val x: Float, val y: Float) : Event(3)
    data class PointerExit(val x: Float, val y: Float) : Event(4)
    data class Click(val x: Float, val y: Float) : Event(5)
    object OnComplete : Event(6)
    object OnLoopComplete : Event(7)
}

/**
 * Policy for handling URLs in interactive animations
 */
data class OpenUrlPolicy(
    val requireUserInteraction: Boolean = false,
    val whitelist: List<String> = emptyList()
)

/**
 * Helper function to create default open URL policy
 */
fun createDefaultOpenUrlPolicy(): OpenUrlPolicy = OpenUrlPolicy()

typealias ManifestAnimation = Manifest.Animation
typealias ManifestTheme = Manifest.Theme
typealias ManifestStateMachine = Manifest.StateMachine

data class ManifestInitial(
    val animation: String?,
    val stateMachine: String?
)

/**
 * Supplies bytes for assets the player cannot resolve itself, such as images referenced by a
 * remote URL or an external path.
 *
 * [resolve] is called synchronously while an animation loads or renders, on the thread doing
 * that work, so it must not block on slow I/O. Return the asset bytes, or null to skip it.
 */
fun interface AssetResolver {
    fun resolve(src: String): ByteArray?
}

/**
 * Why a call into the native player failed.
 */
enum class DotLottieError(val code: Int, val description: String) {
    UNKNOWN(1, "The player failed for an unknown reason"),
    INVALID_PARAMETER(2, "An argument is not valid"),
    MANIFEST_NOT_AVAILABLE(3, "The .lottie file has no manifest"),
    ANIMATION_NOT_LOADED(4, "No animation is loaded"),
    INSUFFICIENT_CONDITION(5, "The player is not ready for this call, e.g. no render target is set"),
    FEATURE_NOT_ENABLED(6, "The native library was built without this feature"),
    BUFFER_TOO_SMALL(7, "The buffer is too small"),
    INVALID_ARCHIVE(8, "The data is not a readable .lottie file"),
    ANIMATION_NOT_FOUND(9, "The .lottie file has no animation with that id"),
    INVALID_ANIMATION(10, "The animation is not valid Lottie JSON"),
    INVALID_SCRIPT(11, "The script is none that this player can run, or it failed"),
    SIMD_UNSUPPORTED(12, "The script was built with SIMD, which this player does not have"),
    SCRIPT_NOT_FOUND(13, "The .lottie file has no script with that id"),
    SCRIPT_TIMEOUT(14, "The script computed for longer than it may");

    companion object {
        /** The error for a native result code, or null for success. */
        fun fromCode(code: Int): DotLottieError? =
            if (code == 0) null else entries.find { it.code == code } ?: UNKNOWN
    }
}

/** Passed to `onLoadError` when the player rejects an animation. */
class DotLottieLoadException(val error: DotLottieError) : Exception(error.description)
