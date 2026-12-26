package com.dotlottie.dlplayer

import android.graphics.Color
import android.graphics.PointF
import android.util.Log
import androidx.annotation.ColorInt
import com.lottiefiles.dotlottie.core.jni.DotLottiePlayer as JNI
import org.json.JSONObject
import org.json.JSONArray

/**
 * DotLottiePlayer wrapper that uses JNI to communicate with the native player.
 *
 * This class provides a high-level Kotlin API for the dotlottie-rs C API.
 * It handles native pointer management and provides idiomatic Kotlin methods.
 */
class DotLottiePlayer {
    private var nativePtr: Long = 0
    private var currentConfig: Config
    private var stateMachinePtr: Long = 0
    private var nativeBufferAddress: Long = 0
    private var nativeBufferWidth: Int = 0
    private var nativeBufferHeight: Int = 0

    // Native contexts of every resolver installed on this player. The player can still call a
    // replaced resolver until its next load, so they are only released in destroy().
    private val assetResolverHandles = mutableListOf<Long>()

    // Vsync timestamp of the previous tick — used to compute dt between frames.
    // Zero means "no prior tick" (player just created / state machine just started).
    private var lastPlayerFrameTimeNanos: Long = 0
    private var lastStateMachineFrameTimeNanos: Long = 0

    /**
     * Why the last `load*` call failed, or null if it succeeded or nothing was loaded yet.
     * Listeners receive it in [DotLottieLoadException.error].
     */
    @Volatile
    var lastLoadError: DotLottieError? = null
        private set

    constructor(config: Config) {
        this.currentConfig = config
        nativePtr = createPlayerWithConfig(config)
    }

    private fun createPlayerWithConfig(config: Config): Long {
        val hasSegment = config.segment.size >= 2
        return JNI.nativeNewPlayerWithConfig(
            config.mode.value,
            config.speed,
            config.loopAnimation,
            config.loopCount.toInt(),
            config.autoplay,
            config.useFrameInterpolation,
            config.backgroundColor.toInt(),
            hasSegment,
            if (hasSegment) config.segment[0] else 0f,
            if (hasSegment) config.segment[1] else 0f,
            config.marker.ifEmpty { null },
            config.layout.fit.value,
            config.layout.align[0],
            config.layout.align[1],
            config.themeId.ifEmpty { null }
        )
    }

    // ==================== Loading ====================

    // Each load returns false on failure and leaves the reason in [lastLoadError].

    private fun loaded(result: Int): Boolean {
        lastLoadError = DotLottieError.fromCode(result)
        return result == 0
    }

    /** Loads Lottie JSON. Set a render target first. */
    fun loadAnimationData(data: String): Boolean =
        loaded(JNI.nativeLoadAnimationData(nativePtr, data))

    fun loadAnimationPath(path: String): Boolean =
        loaded(JNI.nativeLoadAnimationPath(nativePtr, path))

    /** Switches to another animation of the loaded .lottie file. */
    fun loadAnimation(id: String): Boolean =
        loaded(JNI.nativeLoadAnimation(nativePtr, id))

    /** Loads a .lottie file. Set a render target first. */
    fun loadDotlottieData(data: ByteArray): Boolean =
        loaded(JNI.nativeLoadDotLottieData(nativePtr, data))

    /**
     * Sets the resolver for assets the player cannot load itself (remote URLs, external paths).
     * Takes effect on the next load. Pass null to clear it.
     */
    fun setAssetResolver(resolver: AssetResolver?): Boolean {
        val handle = JNI.nativeSetAssetResolver(nativePtr, resolver)
        if (handle != 0L) assetResolverHandles.add(handle)
        return resolver == null || handle != 0L
    }

    // ==================== Playback Control ====================

    fun play(): Boolean {
        lastPlayerFrameTimeNanos = 0
        val result = JNI.nativePlay(nativePtr)
        return result == 0
    }

    fun pause(): Boolean {
        lastPlayerFrameTimeNanos = 0
        val result = JNI.nativePause(nativePtr)
        return result == 0
    }

    fun stop(): Boolean {
        lastPlayerFrameTimeNanos = 0
        val result = JNI.nativeStop(nativePtr)
        return result == 0
    }

    fun render(): Boolean {
        val result = JNI.nativeRender(nativePtr)
        return result == 0
    }

    fun tick(nowNanos: Long): Boolean {
        val last = lastPlayerFrameTimeNanos
        lastPlayerFrameTimeNanos = nowNanos
        val dtMs = if (last == 0L) 0f else (nowNanos - last).toFloat() * NS_TO_MS
        return JNI.nativeTick(nativePtr, dtMs)
    }

    fun setFrame(frame: Float): Boolean {
        val result = JNI.nativeSetFrame(nativePtr, frame)
        return result == 0
    }

    // ==================== State Queries ====================

    fun isLoaded(): Boolean {
        return JNI.nativeIsLoaded(nativePtr)
    }

    fun isPlaying(): Boolean {
        return JNI.nativeIsPlaying(nativePtr)
    }

    fun isPaused(): Boolean {
        return JNI.nativeIsPaused(nativePtr)
    }

    fun isStopped(): Boolean {
        return JNI.nativeIsStopped(nativePtr)
    }

    fun isComplete(): Boolean {
        return JNI.nativeIsComplete(nativePtr)
    }

    // ==================== Getters ====================

    fun currentFrame(): Float {
        return JNI.nativeCurrentFrame(nativePtr)
    }

    fun totalFrames(): Float {
        return JNI.nativeTotalFrames(nativePtr)
    }

    fun duration(): Float {
        return JNI.nativeDuration(nativePtr)
    }

    fun loopCount(): UInt {
        return JNI.nativeLoopCount(nativePtr).toUInt()
    }

    fun animationSize(): Pair<Float, Float> {
        val size = JNI.nativeAnimationSize(nativePtr)
        return Pair(size[0], size[1])
    }

    // ==================== Buffer Management ====================

    fun allocateBuffer(width: Int, height: Int): Long {
        val addr = JNI.nativeAllocateBuffer(width, height)
        nativeBufferAddress = addr
        nativeBufferWidth = width
        nativeBufferHeight = height
        return addr
    }

    fun freeBuffer(bufferPtr: Long) {
        JNI.nativeFreeBuffer(bufferPtr)
        if (bufferPtr == nativeBufferAddress) {
            nativeBufferAddress = 0
            nativeBufferWidth = 0
            nativeBufferHeight = 0
        }
    }

    /**
     * Renders into the pixels at [bufferPtr], which must stay valid until the next call or
     * [destroy]. [stride] is the number of pixels from the start of one row to the next: for a
     * Bitmap that is `rowBytes / 4`.
     */
    fun setSwTarget(bufferPtr: Long, width: UInt, height: UInt, stride: UInt = width): Boolean {
        val result = JNI.nativeSetSwTarget(
            nativePtr, bufferPtr, stride.toInt(), width.toInt(), height.toInt()
        )
        return result == 0
    }

    fun setGlTarget(
        display: Long,
        surface: Long,
        context: Long,
        framebufferId: Int,
        width: UInt,
        height: UInt
    ): Boolean {
        val result = JNI.nativeSetGlTarget(
            nativePtr, display, surface, context,
            framebufferId, width.toInt(), height.toInt()
        )
        return result == 0
    }

    fun bufferPtr(): Long {
        return nativeBufferAddress
    }

    fun bufferLen(): Long {
        return (nativeBufferWidth.toLong() * nativeBufferHeight.toLong())
    }

    // ==================== Audio ====================

    /**
     * Sets the global volume multiplier for audio layers in the loaded animation.
     * The native player clamps [volume] to 0f..1f.
     */
    fun setAudioVolume(volume: Float): Boolean {
        val result = JNI.nativeSetAudioVolume(nativePtr, volume)
        return result == 0
    }

    fun audioVolume(): Float {
        return JNI.nativeGetAudioVolume(nativePtr)
    }

    // ==================== Theme ====================

    fun setTheme(themeId: String): Boolean {
        val result = JNI.nativeSetTheme(nativePtr, themeId)
        return result == 0
    }

    fun resetTheme(): Boolean {
        val result = JNI.nativeResetTheme(nativePtr)
        return result == 0
    }

    fun setThemeData(themeData: String): Boolean {
        val result = JNI.nativeSetThemeData(nativePtr, themeData)
        return result == 0
    }

    fun activeThemeId(): String {
        return JNI.nativeActiveThemeId(nativePtr)
    }

    fun activeAnimationId(): String {
        return JNI.nativeActiveAnimationId(nativePtr)
    }

    // ==================== Slots ====================

    fun setSlots(slotsJson: String): Boolean {
        val result = JNI.nativeSetSlotsStr(nativePtr, slotsJson)
        return result == 0
    }

    fun clearSlots(): Boolean {
        val result = JNI.nativeClearSlots(nativePtr)
        return result == 0
    }

    fun clearSlot(slotId: String): Boolean {
        val result = JNI.nativeClearSlot(nativePtr, slotId)
        return result == 0
    }

    fun setColorSlot(slotId: String, @ColorInt color: Int): Boolean {
        val r = Color.red(color) / 255f
        val g = Color.green(color) / 255f
        val b = Color.blue(color) / 255f
        val result = JNI.nativeSetColorSlot(nativePtr, slotId, r, g, b)
        return result == 0
    }

    fun setScalarSlot(slotId: String, value: Float): Boolean {
        val result = JNI.nativeSetScalarSlot(nativePtr, slotId, value)
        return result == 0
    }

    fun setTextSlot(slotId: String, text: String): Boolean {
        val current = getTextDocument(slotId)
        if (current == null) {
            Log.w(
                "DotLottie",
                "setTextSlot: no text document found for slot \"$slotId\"; " +
                    "pass a TextDocument to set its styling explicitly.",
            )
            return false
        }
        return setTextSlot(slotId, current.copy(text = text))
    }

    fun setTextSlot(slotId: String, document: TextDocument): Boolean {
        val slotsJson = JSONObject().apply {
            put(slotId, JSONObject().apply { put("p", JSONObject(document.toSlotJson())) })
        }.toString()
        return JNI.nativeSetSlotsStr(nativePtr, slotsJson) == 0
    }

    private fun getTextDocument(slotId: String): TextDocument? {
        val json = JNI.nativeGetSlotStr(nativePtr, slotId)
        return TextDocument.fromSlotJson(json)
    }

    fun setVectorSlot(slotId: String, vector: PointF): Boolean {
        val result = JNI.nativeSetVectorSlot(nativePtr, slotId, vector.x, vector.y)
        return result == 0
    }

    fun setPositionSlot(slotId: String, position: PointF): Boolean {
        val result = JNI.nativeSetPositionSlot(nativePtr, slotId, position.x, position.y)
        return result == 0
    }

    fun setImageSlotSrc(slotId: String, src: String): Boolean {
        val result = JNI.nativeSetImageSlotSrc(nativePtr, slotId, src)
        return result == 0
    }

    /**
     * Replaces the geometry of a path tagged with [slotId]. Tangents are relative to the vertex
     * at the same index; null means zero tangents (straight segments).
     */
    fun setBezierPathSlot(
        slotId: String,
        vertices: List<PointF>,
        closed: Boolean,
        inTangents: List<PointF>? = null,
        outTangents: List<PointF>? = null
    ): Boolean {
        fun flatten(points: List<PointF>) =
            FloatArray(points.size * 2) { i -> if (i % 2 == 0) points[i / 2].x else points[i / 2].y }

        val result = JNI.nativeSetBezierPathSlot(
            nativePtr,
            slotId,
            flatten(vertices),
            inTangents?.let(::flatten),
            outTangents?.let(::flatten),
            closed
        )
        return result == 0
    }

    /** Sets a single slot from its Lottie JSON value, e.g. `{"a":0,"k":[1,0,0,1]}`. */
    fun setSlot(slotId: String, json: String): Boolean {
        return JNI.nativeSetSlotStr(nativePtr, slotId, json) == 0
    }

    fun getSlotIds(): List<String> {
        return JNI.nativeGetSlotIds(nativePtr)?.filterNotNull() ?: emptyList()
    }

    /** Returns the slot type (e.g. "color", "scalar", "bezier_path"), or null if it does not exist. */
    fun getSlotType(slotId: String): String? {
        return JNI.nativeGetSlotType(nativePtr, slotId)
    }

    /** Returns the slot's current value as JSON, or null if it does not exist. */
    fun getSlot(slotId: String): String? {
        return JNI.nativeGetSlotStr(nativePtr, slotId).ifEmpty { null }
    }

    /** Returns every slot's current value as a JSON object keyed by slot ID. */
    fun getSlots(): String {
        return JNI.nativeGetSlotsStr(nativePtr)
    }

    /** Restores a slot to the value from the animation. */
    fun resetSlot(slotId: String): Boolean {
        return JNI.nativeResetSlot(nativePtr, slotId) == 0
    }

    /** Restores every slot to the value from the animation. */
    fun resetSlots(): Boolean {
        return JNI.nativeResetSlots(nativePtr) == 0
    }

    // ==================== Viewport ====================

    fun setViewport(x: Int, y: Int, w: Int, h: Int): Boolean {
        val result = JNI.nativeSetViewport(nativePtr, x, y, w, h)
        return result == 0
    }

    // ==================== Poll Events ====================

    fun pollEvent(): DotLottiePlayerEvent? {
        val arr = JNI.nativePollEvent(nativePtr)
        return DotLottiePlayerEvent.fromJniArray(arr)
    }

    // ==================== Config ====================

    fun config(): Config {
        val mode = Mode.fromValue(JNI.nativeGetMode(nativePtr))
        val speed = JNI.nativeGetSpeed(nativePtr)
        val loop = JNI.nativeGetLoop(nativePtr)
        val loopCount = JNI.nativeGetLoopCount(nativePtr).toUInt()
        val autoplay = JNI.nativeGetAutoplay(nativePtr)
        val useFrameInterp = JNI.nativeGetUseFrameInterpolation(nativePtr)
        val bgColor = JNI.nativeGetBackgroundColor(nativePtr).toUInt()
        val segmentArr = JNI.nativeGetSegment(nativePtr)
        val segment = if (segmentArr[0] != 0f || segmentArr[1] != 0f) {
            listOf(segmentArr[0], segmentArr[1])
        } else {
            emptyList()
        }
        val marker = JNI.nativeGetActiveMarker(nativePtr)
        val layoutArr = JNI.nativeGetLayout(nativePtr)
        val layout = Layout(
            fit = Fit.fromValue(layoutArr[0].toInt()),
            align = listOf(layoutArr[1], layoutArr[2])
        )

        currentConfig = Config(
            mode = mode,
            speed = speed,
            loopAnimation = loop,
            loopCount = loopCount,
            autoplay = autoplay,
            useFrameInterpolation = useFrameInterp,
            backgroundColor = bgColor,
            segment = segment,
            marker = marker,
            layout = layout,
            themeId = currentConfig.themeId,
            stateMachineId = currentConfig.stateMachineId,
            animationId = currentConfig.animationId
        )
        return currentConfig
    }

    fun setConfig(config: Config) {
        this.currentConfig = config
        val hasSegment = config.segment.size >= 2
        JNI.nativeApplyConfig(
            nativePtr,
            config.mode.value,
            config.speed,
            config.loopAnimation,
            config.loopCount.toInt(),
            config.autoplay,
            config.useFrameInterpolation,
            config.backgroundColor.toInt(),
            hasSegment,
            if (hasSegment) config.segment[0] else 0f,
            if (hasSegment) config.segment[1] else 0f,
            config.marker.ifEmpty { null },
            config.layout.fit.value,
            config.layout.align[0],
            config.layout.align[1],
            config.themeId.ifEmpty { null }
        )
    }

    // ==================== Manifest & Markers ====================

    // JSONObject.optString returns the string "null" for a JSON null.
    private fun JSONObject.optStringOrNull(key: String): String? =
        if (isNull(key)) null else optString(key)

    fun manifest(): Manifest {
        val jsonStr = JNI.nativeManifest(nativePtr) ?: return Manifest(
            activeAnimationId = null, animations = emptyList(), author = null,
            description = null, generator = null, initial = null, keywords = null,
            revision = null, themes = null, stateMachines = null, version = null,
            customData = null
        )

        return try {
            val json = JSONObject(jsonStr)
            val animationsJson = json.optJSONArray("animations")
            val animations = if (animationsJson != null) {
                (0 until animationsJson.length()).map { i ->
                    val anim = animationsJson.getJSONObject(i)
                    val animThemesJson = anim.optJSONArray("themes")
                    val animThemes = if (animThemesJson != null) {
                        (0 until animThemesJson.length()).map { j -> animThemesJson.getString(j) }
                    } else null
                    Manifest.Animation(
                        id = anim.optString("id", ""),
                        name = anim.optStringOrNull("name"),
                        themes = animThemes,
                        initialTheme = anim.optStringOrNull("initialTheme"),
                        background = anim.optStringOrNull("background")
                    )
                }
            } else emptyList()

            val themesJson = json.optJSONArray("themes")
            val themes = if (themesJson != null) {
                (0 until themesJson.length()).map { i ->
                    val theme = themesJson.getJSONObject(i)
                    Manifest.Theme(
                        id = theme.optString("id", ""),
                        name = theme.optStringOrNull("name")
                    )
                }
            } else null

            val stateMachinesJson = json.optJSONArray("stateMachines")
            val stateMachines = if (stateMachinesJson != null) {
                (0 until stateMachinesJson.length()).map { i ->
                    val sm = stateMachinesJson.getJSONObject(i)
                    Manifest.StateMachine(
                        id = sm.optString("id", ""),
                        name = sm.optStringOrNull("name")
                    )
                }
            } else null

            val initialJson = json.optJSONObject("initial")
            val initial = if (initialJson != null) {
                ManifestInitial(
                    animation = initialJson.optStringOrNull("animation"),
                    stateMachine = initialJson.optStringOrNull("stateMachine")
                )
            } else null

            Manifest(
                activeAnimationId = json.optStringOrNull("activeAnimationId"),
                animations = animations,
                author = json.optStringOrNull("author"),
                description = json.optStringOrNull("description"),
                generator = json.optStringOrNull("generator"),
                initial = initial,
                keywords = json.optStringOrNull("keywords"),
                revision = json.optStringOrNull("revision")?.toUIntOrNull(),
                themes = themes,
                stateMachines = stateMachines,
                version = json.optStringOrNull("version"),
                customData = null
            )
        } catch (e: Exception) {
            Manifest(
                activeAnimationId = null, animations = emptyList(), author = null,
                description = null, generator = null, initial = null, keywords = null,
                revision = null, themes = null, stateMachines = null, version = null,
                customData = null
            )
        }
    }

    fun markers(): List<Marker> {
        val count = JNI.nativeMarkersCount(nativePtr)
        if (count <= 0) return emptyList()

        val result = mutableListOf<Marker>()
        for (i in 0 until count) {
            val markerData = JNI.nativeMarker(nativePtr, i) ?: continue
            val name = markerData[0] ?: ""
            val start = markerData[1]?.toFloatOrNull() ?: 0f
            val end = markerData[2]?.toFloatOrNull() ?: 0f
            result.add(Marker(name = name, start = start, end = end))
        }
        return result
    }

    // ==================== State Machine ====================

    fun loadStateMachine(stateMachineId: String): Boolean {
        releaseStateMachine()
        stateMachinePtr = JNI.nativeStateMachineLoad(nativePtr, stateMachineId)
        return stateMachinePtr != 0L
    }

    fun loadStateMachineData(data: String): Boolean {
        releaseStateMachine()
        stateMachinePtr = JNI.nativeStateMachineLoadData(nativePtr, data)
        return stateMachinePtr != 0L
    }

    /** Returns the definition of a state machine in the loaded .lottie, or null if not found. */
    fun getStateMachine(stateMachineId: String): String? {
        return JNI.nativeGetStateMachine(nativePtr, stateMachineId)
    }

    fun releaseStateMachine() {
        if (stateMachinePtr != 0L) {
            JNI.nativeStateMachineRelease(stateMachinePtr)
            stateMachinePtr = 0
            stateMachineIsActive = false
            lastStateMachineFrameTimeNanos = 0
        }
    }

    @Volatile
    var stateMachineIsActive: Boolean = false
        private set

    fun stateMachineStart(openUrlPolicy: OpenUrlPolicy = OpenUrlPolicy()): Boolean {
        if (stateMachinePtr == 0L) return false
        val whitelist = if (openUrlPolicy.whitelist.isNotEmpty()) {
            openUrlPolicy.whitelist.joinToString(",")
        } else {
            null
        }
        val result = JNI.nativeStateMachineStart(
            stateMachinePtr,
            whitelist,
            openUrlPolicy.requireUserInteraction
        )
        val started = result == 0
        if (started) {
            stateMachineIsActive = true
            lastStateMachineFrameTimeNanos = 0
        }
        return started
    }

    fun stateMachineStop(): Boolean {
        if (stateMachinePtr == 0L) return false
        val result = JNI.nativeStateMachineStop(stateMachinePtr)
        if (result == 0) {
            stateMachineIsActive = false
            lastStateMachineFrameTimeNanos = 0
        }
        return result == 0
    }

    fun stateMachineTick(nowNanos: Long): Boolean {
        if (stateMachinePtr == 0L) return false
        val last = lastStateMachineFrameTimeNanos
        lastStateMachineFrameTimeNanos = nowNanos
        val dtMs = if (last == 0L) 0f else (nowNanos - last).toFloat() * NS_TO_MS
        return JNI.nativeStateMachineTick(stateMachinePtr, dtMs)
    }

    fun stateMachineSetNumericInput(key: String, value: Float): Boolean {
        if (stateMachinePtr == 0L) return false
        val result = JNI.nativeStateMachineSetNumericInput(stateMachinePtr, key, value)
        return result == 0
    }

    fun stateMachineSetStringInput(key: String, value: String): Boolean {
        if (stateMachinePtr == 0L) return false
        val result = JNI.nativeStateMachineSetStringInput(stateMachinePtr, key, value)
        return result == 0
    }

    fun stateMachineSetBooleanInput(key: String, value: Boolean): Boolean {
        if (stateMachinePtr == 0L) return false
        val result = JNI.nativeStateMachineSetBooleanInput(stateMachinePtr, key, value)
        return result == 0
    }

    fun stateMachineSetSeed(seed: Long): Boolean {
        if (stateMachinePtr == 0L) return false
        val result = JNI.nativeStateMachineSetSeed(stateMachinePtr, seed)
        return result == 0
    }

    fun stateMachineGetNumericInput(key: String): Float {
        if (stateMachinePtr == 0L) return 0f
        return JNI.nativeStateMachineGetNumericInput(stateMachinePtr, key)
    }

    fun stateMachineGetStringInput(key: String): String {
        if (stateMachinePtr == 0L) return ""
        return JNI.nativeStateMachineGetStringInput(stateMachinePtr, key)
    }

    fun stateMachineGetBooleanInput(key: String): Boolean {
        if (stateMachinePtr == 0L) return false
        return JNI.nativeStateMachineGetBooleanInput(stateMachinePtr, key)
    }

    fun stateMachineCurrentState(): String {
        if (stateMachinePtr == 0L) return ""
        return JNI.nativeStateMachineCurrentState(stateMachinePtr)
    }

    fun stateMachineStatus(): String {
        if (stateMachinePtr == 0L) return ""
        return JNI.nativeStateMachineStatus(stateMachinePtr)
    }

    /** Puts an input back to the initial value from the state machine definition. */
    fun stateMachineResetInput(key: String): Boolean {
        if (stateMachinePtr == 0L) return false
        return JNI.nativeStateMachineResetInput(stateMachinePtr, key) == 0
    }

    /** Returns every input name mapped to its type: "Numeric", "Boolean", "String" or "Event". */
    fun stateMachineGetInputs(): Map<String, String> {
        if (stateMachinePtr == 0L) return emptyMap()
        val flat = JNI.nativeStateMachineGetInputs(stateMachinePtr) ?: return emptyMap()
        return (0 until flat.size / 2).mapNotNull { i ->
            val name = flat[i * 2] ?: return@mapNotNull null
            val type = flat[i * 2 + 1] ?: return@mapNotNull null
            name to type
        }.toMap()
    }

    fun stateMachineFireEvent(eventName: String): Boolean {
        if (stateMachinePtr == 0L) return false
        val result = JNI.nativeStateMachineFireEvent(stateMachinePtr, eventName)
        return result == 0
    }

    fun stateMachinePostEvent(event: Event): Boolean {
        if (stateMachinePtr == 0L) return false
        val (x, y) = when (event) {
            is Event.PointerDown -> event.x to event.y
            is Event.PointerUp -> event.x to event.y
            is Event.PointerMove -> event.x to event.y
            is Event.PointerEnter -> event.x to event.y
            is Event.PointerExit -> event.x to event.y
            is Event.Click -> event.x to event.y
            else -> 0f to 0f
        }
        val result = JNI.nativeStateMachinePostEvent(stateMachinePtr, event.tag, x, y)
        return result == 0
    }

    fun stateMachineFrameworkSetup(): List<String> {
        if (stateMachinePtr == 0L) return emptyList()
        val flags = JNI.nativeStateMachineFrameworkSetup(stateMachinePtr)

        val interactions = mutableListOf<String>()
        if (flags and (1 shl 0) != 0) interactions.add("PointerUp")
        if (flags and (1 shl 1) != 0) interactions.add("PointerDown")
        if (flags and (1 shl 2) != 0) interactions.add("PointerEnter")
        if (flags and (1 shl 3) != 0) interactions.add("PointerExit")
        if (flags and (1 shl 4) != 0) interactions.add("PointerMove")
        if (flags and (1 shl 5) != 0) interactions.add("Click")
        if (flags and (1 shl 6) != 0) interactions.add("OnComplete")
        if (flags and (1 shl 7) != 0) interactions.add("OnLoopComplete")
        return interactions
    }

    fun stateMachinePollEvent(): StateMachinePlayerEvent? {
        if (stateMachinePtr == 0L) return null
        val arr = JNI.nativeStateMachinePollEvent(stateMachinePtr)
        return StateMachinePlayerEvent.fromJniArray(arr)
    }

    fun stateMachinePollInternalEvent(): String? {
        if (stateMachinePtr == 0L) return null
        return JNI.nativeStateMachinePollInternalEvent(stateMachinePtr)
    }

    // ==================== Backward Compatibility Aliases ====================

    fun stateMachineLoad(id: String) = loadStateMachine(id)
    fun stateMachineLoadData(data: String) = loadStateMachineData(data)

    // ==================== Scripts ====================

    // The script that the manifest says starts with the file does so as the file is loaded, if
    // the player has a target to draw to by then. An input that is set before is kept for it.
    // What fails is told by [scriptError].

    /** Whether files that are loaded from now on start their script. They do unless told not to. */
    fun setAutoplayScripts(autoplay: Boolean): Boolean =
        JNI.nativeSetAutoplayScripts(nativePtr, autoplay) == 0

    /** Starts a script of the loaded .lottie by its id, in place of the one that runs. */
    fun loadScript(id: String): Boolean =
        JNI.nativeLoadScript(nativePtr, id.encodeToByteArray()) == 0

    fun unloadScript(): Boolean = JNI.nativeUnloadScript(nativePtr) == 0

    /** While one runs, go on calling [tick], also when no animation plays. */
    fun isScriptRunning(): Boolean = JNI.nativeIsScriptRunning(nativePtr)

    /** Why the last script did not start or was stopped, or null if nothing went wrong. */
    fun scriptError(): String? = JNI.nativeGetScriptError(nativePtr)?.decodeToString()

    /** The next line that the script logged, or null. */
    fun pollScriptLog(): String? = JNI.nativePollScriptLog(nativePtr)?.decodeToString()

    /** Tells the script of something that happened, for the [tick] with this [frameTimeNanos]. */
    fun scriptDeviceEvent(event: ScriptDeviceEvent, frameTimeNanos: Long): Boolean =
        JNI.nativeScriptDeviceEvent(
            nativePtr, event.kind, event.modifiers, event.pointer, event.code,
            event.x, event.y, event.dx, event.dy, event.pressure,
            maxOf(0L, frameTimeNanos - event.timeNanos) * NS_TO_SEC
        ) == 0

    /** @return false if the script that runs has no such input, or one of another kind. */
    fun setScriptInput(id: String, value: ScriptInputValue): Boolean {
        val (kind, bits) = when (value) {
            is ScriptInputValue.Number -> ScriptInputValue.NUMBER to value.value.toRawBits()
            is ScriptInputValue.Bool -> ScriptInputValue.BOOLEAN to if (value.value) 1 else 0
            is ScriptInputValue.Color -> ScriptInputValue.COLOR to argbToRgba(value.value)
            is ScriptInputValue.Choice -> ScriptInputValue.CHOICE to value.value
            is ScriptInputValue.Trigger -> ScriptInputValue.TRIGGER to value.times
            is ScriptInputValue.Text -> ScriptInputValue.TEXT to 0
            is ScriptInputValue.Numbers -> ScriptInputValue.NUMBERS to 0
        }
        return JNI.nativeSetScriptInput(
            nativePtr, id.encodeToByteArray(), kind, bits,
            (value as? ScriptInputValue.Text)?.value?.encodeToByteArray(),
            (value as? ScriptInputValue.Numbers)?.value?.toFloatArray()
        ) == 0
    }

    /** What an input of the script that runs is now, whoever set it. */
    fun scriptInput(id: String): ScriptInputValue? {
        val scalar = IntArray(2)
        val parts = arrayOfNulls<Any>(2)
        if (!JNI.nativeGetScriptInput(nativePtr, id.encodeToByteArray(), scalar, parts)) return null
        return ScriptInputValue.of(scalar[0], scalar[1], parts[1])
    }

    /** The next input that the script has set. Call it after each [tick] until it is null. */
    fun pollScriptInput(): ScriptInputChange? {
        if (!JNI.nativePollScriptInput(nativePtr, scriptScalar, scriptParts)) return null
        val id = (scriptParts[0] as ByteArray).decodeToString()
        val value = ScriptInputValue.of(scriptScalar[0], scriptScalar[1], scriptParts[1])
        scriptParts.fill(null)
        return value?.let { ScriptInputChange(id, it) }
    }

    // Kept, as [pollScriptInput] is called in every frame.
    private val scriptScalar = IntArray(2)
    private val scriptParts = arrayOfNulls<Any>(2)

    /** Has the next [tick] go on from where the last one was, however long ago that is. */
    internal fun forgetLastTick() {
        lastPlayerFrameTimeNanos = 0
    }

    // ==================== Lifecycle ====================

    fun destroy() {
        releaseStateMachine()
        if (nativeBufferAddress != 0L) {
            JNI.nativeFreeBuffer(nativeBufferAddress)
            nativeBufferAddress = 0
        }
        if (nativePtr != 0L) {
            JNI.nativeDestroy(nativePtr)
            nativePtr = 0
        }
        assetResolverHandles.forEach(JNI::nativeReleaseAssetResolver)
        assetResolverHandles.clear()
    }

    companion object {
        private const val TAG = "DotLottie"
        private const val NS_TO_SEC = 1e-9f
        private const val NS_TO_MS = 1e-6f

        /**
         * Sets how many worker threads the renderer uses. The renderer is shared by every player
         * in the process, so call this once, before creating the first player. 0, the default,
         * renders on the thread that calls render.
         *
         * @return false if players already exist and run on a different count.
         */
        @JvmStatic
        fun setThreads(threads: UInt): Boolean {
            return JNI.nativeSetThreads(threads.toInt()) == 0
        }

        /**
         * Limits how many threads the scripts of all players use. It is as many as there are
         * cores, up to 8, unless this is called.
         */
        @JvmStatic
        fun setScriptThreads(count: Int): Boolean = JNI.nativeSetScriptThreads(count) == 0

        /** Creates a player for a view that was given its own `threads` value. */
        internal fun create(config: Config, threads: UInt?): DotLottiePlayer {
            if (threads != null && !setThreads(threads)) {
                Log.w(
                    TAG,
                    "threads = $threads ignored: players already run on a different thread " +
                        "count. Call DotLottiePlayer.setThreads() before creating the first player.",
                )
            }
            // A view that runs scripts turns them on: one that starts in any other would stand still.
            return DotLottiePlayer(config).apply { setAutoplayScripts(false) }
        }

        @Deprecated(
            "The thread count is shared by every player. Call DotLottiePlayer.setThreads() " +
                "once, before creating the first player.",
            ReplaceWith("DotLottiePlayer(config)"),
        )
        @JvmStatic
        fun withThreads(config: Config, threads: UInt): DotLottiePlayer {
            return create(config, threads).apply { setAutoplayScripts(true) }
        }

        @JvmStatic
        fun loadFont(name: String, data: ByteArray): Boolean {
            return JNI.nativeLoadFont(name, data) == 0
        }

        @JvmStatic
        fun unloadFont(name: String): Boolean {
            return JNI.nativeUnloadFont(name) == 0
        }
    }
}
