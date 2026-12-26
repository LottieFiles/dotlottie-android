package com.lottiefiles.dotlottie.core.jni

import android.content.Context
import android.graphics.Bitmap
import android.hardware.HardwareBuffer

/**
 * JNI interface to the native DotLottie player.
 * This class uses RegisterNatives() to map Kotlin native methods directly to C API functions.
 */
object DotLottiePlayer {

    init {
        // Load Rust library first (dependency)
        System.loadLibrary("dotlottie_player")
        // Then load JNI bridge
        System.loadLibrary("dlplayer")
    }

    @Volatile
    private var androidInitialized = false

    /**
     * Provides the JavaVM and Application Context to the native runtime.
     * Should be called once before any player is used.
     *
     * Idempotent and thread-safe — only the first call propagates to native.
     */
    fun ensureAndroidInitialized(context: Context) {
        if (androidInitialized) return
        synchronized(this) {
            if (androidInitialized) return
            nativeInitAndroid(context.applicationContext)
            androidInitialized = true
        }
    }

    // ==================== Player Lifecycle ====================

    /** Sets the renderer's worker thread count for every player in the process. */
    @JvmStatic
    external fun nativeSetThreads(threads: Int): Int

    @JvmStatic
    external fun nativeNewPlayer(): Long

    @JvmStatic
    external fun nativeNewPlayerWithConfig(
        mode: Int, speed: Float, loop: Boolean, loopCount: Int,
        autoplay: Boolean, useFrameInterpolation: Boolean, backgroundColor: Int,
        hasSegment: Boolean, segmentStart: Float, segmentEnd: Float,
        marker: String?, fit: Int, alignX: Float, alignY: Float,
        themeId: String?
    ): Long

    @JvmStatic
    external fun nativeApplyConfig(
        ptr: Long, mode: Int, speed: Float, loop: Boolean, loopCount: Int,
        autoplay: Boolean, useFrameInterpolation: Boolean, backgroundColor: Int,
        hasSegment: Boolean, segmentStart: Float, segmentEnd: Float,
        marker: String?, fit: Int, alignX: Float, alignY: Float,
        themeId: String?
    ): Int

    @JvmStatic
    external fun nativeDestroy(ptr: Long): Int

    // ==================== Loading ====================

    @JvmStatic
    external fun nativeLoadAnimationData(ptr: Long, data: String): Int

    @JvmStatic
    external fun nativeLoadAnimationPath(ptr: Long, path: String): Int

    @JvmStatic
    external fun nativeLoadAnimation(ptr: Long, id: String): Int

    @JvmStatic
    external fun nativeLoadDotLottieData(ptr: Long, data: ByteArray): Int

    @JvmStatic
    external fun nativeLoadFont(name: String, data: ByteArray): Int

    @JvmStatic
    external fun nativeUnloadFont(name: String): Int

    // ==================== Playback Control ====================

    @JvmStatic
    external fun nativePlay(ptr: Long): Int

    @JvmStatic
    external fun nativePause(ptr: Long): Int

    @JvmStatic
    external fun nativeStop(ptr: Long): Int

    @JvmStatic
    external fun nativeRender(ptr: Long): Int

    @JvmStatic
    external fun nativeTick(ptr: Long, dtMillis: Float): Boolean

    @JvmStatic
    external fun nativeSetFrame(ptr: Long, frame: Float): Int

    // ==================== State Queries ====================

    @JvmStatic
    external fun nativeIsLoaded(ptr: Long): Boolean

    @JvmStatic
    external fun nativeIsPlaying(ptr: Long): Boolean

    @JvmStatic
    external fun nativeIsPaused(ptr: Long): Boolean

    @JvmStatic
    external fun nativeIsStopped(ptr: Long): Boolean

    @JvmStatic
    external fun nativeIsComplete(ptr: Long): Boolean

    // ==================== Getters ====================

    @JvmStatic
    external fun nativeCurrentFrame(ptr: Long): Float

    @JvmStatic
    external fun nativeTotalFrames(ptr: Long): Float

    @JvmStatic
    external fun nativeDuration(ptr: Long): Float

    @JvmStatic
    external fun nativeLoopCount(ptr: Long): Int

    @JvmStatic
    external fun nativeAnimationSize(ptr: Long): FloatArray

    // ==================== Buffer Management ====================

    @JvmStatic
    external fun nativeAllocateBuffer(width: Int, height: Int): Long

    @JvmStatic
    external fun nativeFreeBuffer(bufferPtr: Long)

    @JvmStatic
    external fun nativeSetSwTarget(playerPtr: Long, bufferPtr: Long, stride: Int, width: Int, height: Int): Int

    @JvmStatic
    external fun nativeSetGlTarget(
        playerPtr: Long,
        display: Long,
        surface: Long,
        context: Long,
        framebufferId: Int,
        width: Int,
        height: Int
    ): Int

    // ==================== Bitmap Pixel Access ====================

    @JvmStatic
    external fun nativeLockBitmapPixels(bitmap: Bitmap): Long

    @JvmStatic
    external fun nativeUnlockBitmapPixels(bitmap: Bitmap)

    /** Unlock + re-lock in one JNI call: bumps generation ID so the GPU re-uploads the texture. */
    @JvmStatic
    external fun nativeFlushBitmapPixels(bitmap: Bitmap)

    /** Lock bitmap, memcpy from buffer, unlock — single JNI call for the copy + generation ID bump. */
    @JvmStatic
    external fun nativeCopyBufferToBitmap(bufferPtr: Long, bitmap: Bitmap, sizeBytes: Int)

    // ==================== Config Setters ====================

    @JvmStatic
    external fun nativeSetMode(ptr: Long, mode: Int): Int

    @JvmStatic
    external fun nativeSetSpeed(ptr: Long, speed: Float): Int

    @JvmStatic
    external fun nativeSetLoop(ptr: Long, loop: Boolean): Int

    @JvmStatic
    external fun nativeSetLoopCount(ptr: Long, count: Int): Int

    @JvmStatic
    external fun nativeSetAutoplay(ptr: Long, autoplay: Boolean): Int

    @JvmStatic
    external fun nativeSetUseFrameInterpolation(ptr: Long, enabled: Boolean): Int

    @JvmStatic
    external fun nativeSetBackgroundColor(ptr: Long, color: Int): Int

    @JvmStatic
    external fun nativeSetSegment(ptr: Long, start: Float, end: Float): Int

    @JvmStatic
    external fun nativeClearSegment(ptr: Long): Int

    @JvmStatic
    external fun nativeSetMarker(ptr: Long, marker: String?): Int

    @JvmStatic
    external fun nativeSetLayout(ptr: Long, fit: Int, alignX: Float, alignY: Float): Int

    // ==================== Config Getters ====================

    @JvmStatic
    external fun nativeGetMode(ptr: Long): Int

    @JvmStatic
    external fun nativeGetSpeed(ptr: Long): Float

    @JvmStatic
    external fun nativeSetAudioVolume(ptr: Long, volume: Float): Int

    @JvmStatic
    external fun nativeGetAudioVolume(ptr: Long): Float

    @JvmStatic
    external fun nativeGetLoop(ptr: Long): Boolean

    @JvmStatic
    external fun nativeGetLoopCount(ptr: Long): Int

    @JvmStatic
    external fun nativeGetAutoplay(ptr: Long): Boolean

    @JvmStatic
    external fun nativeGetUseFrameInterpolation(ptr: Long): Boolean

    @JvmStatic
    external fun nativeGetBackgroundColor(ptr: Long): Int

    @JvmStatic
    external fun nativeGetSegment(ptr: Long): FloatArray

    @JvmStatic
    external fun nativeGetActiveMarker(ptr: Long): String

    @JvmStatic
    external fun nativeGetLayout(ptr: Long): FloatArray

    // ==================== Manifest & Markers ====================

    @JvmStatic
    external fun nativeManifest(ptr: Long): String?

    @JvmStatic
    external fun nativeMarkersCount(ptr: Long): Int

    @JvmStatic
    external fun nativeMarker(ptr: Long, idx: Int): Array<String?>?

    // ==================== Theme ====================

    @JvmStatic
    external fun nativeSetTheme(ptr: Long, themeId: String): Int

    @JvmStatic
    external fun nativeResetTheme(ptr: Long): Int

    @JvmStatic
    external fun nativeSetThemeData(ptr: Long, themeData: String): Int

    @JvmStatic
    external fun nativeActiveThemeId(ptr: Long): String

    @JvmStatic
    external fun nativeActiveAnimationId(ptr: Long): String

    // ==================== Slots ====================

    @JvmStatic
    external fun nativeSetSlotsStr(ptr: Long, slotsJson: String): Int

    @JvmStatic
    external fun nativeClearSlots(ptr: Long): Int

    @JvmStatic
    external fun nativeClearSlot(ptr: Long, slotId: String): Int

    @JvmStatic
    external fun nativeSetColorSlot(ptr: Long, slotId: String, r: Float, g: Float, b: Float): Int

    @JvmStatic
    external fun nativeSetScalarSlot(ptr: Long, slotId: String, value: Float): Int

    @JvmStatic
    external fun nativeSetTextSlot(ptr: Long, slotId: String, text: String): Int

    @JvmStatic
    external fun nativeSetVectorSlot(ptr: Long, slotId: String, x: Float, y: Float): Int

    @JvmStatic
    external fun nativeSetPositionSlot(ptr: Long, slotId: String, x: Float, y: Float): Int

    @JvmStatic
    external fun nativeSetImageSlotSrc(ptr: Long, slotId: String, src: String): Int

    @JvmStatic
    external fun nativeGetSlotStr(ptr: Long, slotId: String): String

    @JvmStatic
    external fun nativeGetSlotIds(ptr: Long): Array<String?>?

    /** Returns the slot type name, or null when the slot does not exist. */
    @JvmStatic
    external fun nativeGetSlotType(ptr: Long, slotId: String): String?

    @JvmStatic
    external fun nativeGetSlotsStr(ptr: Long): String

    @JvmStatic
    external fun nativeSetSlotStr(ptr: Long, slotId: String, json: String): Int

    @JvmStatic
    external fun nativeResetSlot(ptr: Long, slotId: String): Int

    @JvmStatic
    external fun nativeResetSlots(ptr: Long): Int

    /**
     * Arrays are interleaved `[x0, y0, x1, y1, ...]`. A null tangent array means zero tangents.
     */
    @JvmStatic
    external fun nativeSetBezierPathSlot(
        ptr: Long,
        slotId: String,
        vertices: FloatArray,
        inTangents: FloatArray?,
        outTangents: FloatArray?,
        closed: Boolean
    ): Int

    // ==================== Asset Resolver ====================

    /**
     * Installs [resolver] (an object with `resolve(String): ByteArray?`), or clears it when null.
     * Returns a native handle (0 when cleared or on failure) that must only be passed to
     * [nativeReleaseAssetResolver] after the player is destroyed.
     */
    @JvmStatic
    external fun nativeSetAssetResolver(ptr: Long, resolver: Any?): Long

    @JvmStatic
    external fun nativeReleaseAssetResolver(handle: Long)

    // ==================== Viewport ====================

    @JvmStatic
    external fun nativeSetViewport(ptr: Long, x: Int, y: Int, w: Int, h: Int): Int

    // ==================== Poll Events ====================

    @JvmStatic
    external fun nativePollEvent(ptr: Long): IntArray?

    // ==================== State Machine ====================

    @JvmStatic
    external fun nativeStateMachineLoad(playerPtr: Long, stateMachineId: String): Long

    @JvmStatic
    external fun nativeStateMachineLoadData(playerPtr: Long, data: String): Long

    @JvmStatic
    external fun nativeStateMachineRelease(smPtr: Long)

    @JvmStatic
    external fun nativeStateMachineStart(
        smPtr: Long,
        whitelist: String?,
        requireUserInteraction: Boolean
    ): Int

    @JvmStatic
    external fun nativeStateMachineStop(smPtr: Long): Int

    @JvmStatic
    external fun nativeStateMachineTick(smPtr: Long, dtMillis: Float): Boolean

    @JvmStatic
    external fun nativeStateMachineSetNumericInput(smPtr: Long, key: String, value: Float): Int

    @JvmStatic
    external fun nativeStateMachineSetStringInput(smPtr: Long, key: String, value: String): Int

    @JvmStatic
    external fun nativeStateMachineSetBooleanInput(smPtr: Long, key: String, value: Boolean): Int

    @JvmStatic
    external fun nativeStateMachineSetSeed(smPtr: Long, seed: Long): Int

    @JvmStatic
    external fun nativeStateMachineGetNumericInput(smPtr: Long, key: String): Float

    @JvmStatic
    external fun nativeStateMachineGetStringInput(smPtr: Long, key: String): String

    @JvmStatic
    external fun nativeStateMachineGetBooleanInput(smPtr: Long, key: String): Boolean

    @JvmStatic
    external fun nativeStateMachineCurrentState(smPtr: Long): String

    @JvmStatic
    external fun nativeStateMachineStatus(smPtr: Long): String

    @JvmStatic
    external fun nativeStateMachineFireEvent(smPtr: Long, eventName: String): Int

    @JvmStatic
    external fun nativeStateMachinePostEvent(smPtr: Long, eventTag: Int, x: Float, y: Float): Int

    @JvmStatic
    external fun nativeStateMachineFrameworkSetup(smPtr: Long): Int

    @JvmStatic
    external fun nativeStateMachinePollEvent(smPtr: Long): Array<String?>?

    @JvmStatic
    external fun nativeStateMachinePollInternalEvent(smPtr: Long): String?

    @JvmStatic
    external fun nativeGetStateMachine(playerPtr: Long, id: String): String?

    @JvmStatic
    external fun nativeStateMachineResetInput(smPtr: Long, key: String): Int

    /** Returns a flat array of `name, type` pairs. */
    @JvmStatic
    external fun nativeStateMachineGetInputs(smPtr: Long): Array<String?>?

    // ==================== Scripts ====================

    // Texts cross as UTF-8: JNI's own strings have no characters of four bytes, such as emoji.

    @JvmStatic
    external fun nativeSetScriptThreads(count: Int): Int

    @JvmStatic
    external fun nativeSetAutoplayScripts(ptr: Long, autoplay: Boolean): Int

    @JvmStatic
    external fun nativeLoadScript(ptr: Long, id: ByteArray): Int

    @JvmStatic
    external fun nativeUnloadScript(ptr: Long): Int

    @JvmStatic
    external fun nativeIsScriptRunning(ptr: Long): Boolean

    @JvmStatic
    external fun nativeGetScriptError(ptr: Long): ByteArray?

    @JvmStatic
    external fun nativePollScriptLog(ptr: Long): ByteArray?

    @JvmStatic
    external fun nativeScriptDeviceEvent(
        ptr: Long, kind: Int, modifiers: Int, pointer: Int, code: Int,
        x: Float, y: Float, dx: Float, dy: Float, pressure: Float, age: Float
    ): Int

    /** [bits] is what fits 32 bits. A text is in [text] and a list in [numbers]. */
    @JvmStatic
    external fun nativeSetScriptInput(
        ptr: Long, id: ByteArray, kind: Int, bits: Int, text: ByteArray?, numbers: FloatArray?
    ): Int

    /** Fills [scalar] with the kind and what fits 32 bits, and `parts[1]` with a text or a list. */
    @JvmStatic
    external fun nativeGetScriptInput(
        ptr: Long, id: ByteArray, scalar: IntArray, parts: Array<Any?>
    ): Boolean

    /** The same for the next input that the script has set. `parts[0]` is its id. */
    @JvmStatic
    external fun nativePollScriptInput(ptr: Long, scalar: IntArray, parts: Array<Any?>): Boolean

    // ==================== HardwareBuffer FBO ====================

    @JvmStatic
    external fun nativeCreateFboFromHardwareBuffer(hwBuffer: HardwareBuffer): IntArray?

    @JvmStatic
    external fun nativeDestroyFboResources(fboId: Int, textureId: Int, eglImagePtr: Long)

    @JvmStatic
    external fun nativeGlFinish()

    // ==================== Android Init ====================

    /**
     * Provides the JavaVM and Application Context to the native runtime.
     * Idempotent — subsequent calls are ignored on the native side.
     */
    @JvmStatic
    external fun nativeInitAndroid(context: Context)
}
