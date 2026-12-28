package com.lottiefiles.dotlottie.core.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PointF
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import androidx.annotation.ColorInt
import androidx.annotation.FloatRange
import com.dotlottie.dlplayer.Event
import com.dotlottie.dlplayer.Fit
import com.dotlottie.dlplayer.Layout
import com.dotlottie.dlplayer.Manifest
import com.dotlottie.dlplayer.Marker
import com.dotlottie.dlplayer.Mode
import com.dotlottie.dlplayer.OpenUrlPolicy
import com.dotlottie.dlplayer.TextDocument
import com.dotlottie.dlplayer.createDefaultLayout
import com.dotlottie.dlplayer.createDefaultOpenUrlPolicy
import com.lottiefiles.dotlottie.core.R
import com.lottiefiles.dotlottie.core.drawable.DotLottieDrawable
import com.lottiefiles.dotlottie.core.model.Config
import com.lottiefiles.dotlottie.core.util.DotLottieContent
import com.lottiefiles.dotlottie.core.util.DotLottieEventListener
import com.lottiefiles.dotlottie.core.util.DotLottieSource
import com.lottiefiles.dotlottie.core.util.DotLottieUtils
import com.lottiefiles.dotlottie.core.util.LayoutUtil
import com.lottiefiles.dotlottie.core.util.StateMachineEventListener
import com.lottiefiles.dotlottie.core.util.isUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.dotlottie.dlplayer.Config as DLConfig

data class DotLottieAttributes(
    val src: String,
    val loop: Boolean,
    val marker: String?,
    val playMode: Int,
    val speed: Float,
    val autoplay: Boolean,
    val backgroundColor: Int,
    val useFrameInterpolation: Boolean,
    val themeId: String?,
    val stateMachineId: String?,
    val animationId: String?,
    val threads: UInt?,
    val loopCount: UInt
)

class DotLottieAnimation @JvmOverloads constructor(
    private val context: Context,
    private val attrs: AttributeSet? = null,
    private val defStyleAttr: Int = 0,
    private val defStyleRes: Int = 0
) : View(context, attrs, defStyleAttr, defStyleRes) {

    init {
        com.lottiefiles.dotlottie.core.jni.DotLottiePlayer.ensureAndroidInitialized(context)
    }

    private var width: Int = 0
    private var height: Int = 0
    private var mConfig: Config? = null
    private var mLottieDrawable: DotLottieDrawable? = null
    private var coroutineScope = CoroutineScope(SupervisorJob())
    private var setupConfigJob: Job? = null
    private var setupDrawableJob: Job? = null
    private var layoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null

    private val mDotLottieEventListener = mutableListOf<DotLottieEventListener>()
    private val mStateMachineEventListeners = StateMachineEventListenerRegistry()

    private lateinit var attributes: DotLottieAttributes

    // Touch tracking for state machine interactions
    private var lastTouchX: Float = 0f
    private var lastTouchY: Float = 0f
    private var movedTooMuch: Boolean = false
    private val touchSlop: Float =
        android.view.ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    @get:FloatRange(from = 0.0)
    val speed: Float
        get() = mLottieDrawable?.speed ?: 1f

    val loop: Boolean
        get() = mLottieDrawable?.loop == true

    val autoplay: Boolean
        get() = mLottieDrawable?.autoplay == true

    val isPlaying: Boolean
        get() = mLottieDrawable?.isRunning == true

    val isPaused: Boolean
        get() = mLottieDrawable?.isPaused() == true


    val isStopped: Boolean
        get() = mLottieDrawable?.isStopped() == true

    val isLoaded: Boolean
        get() = mLottieDrawable?.isLoaded == true

    val totalFrames: Float
        get() = mLottieDrawable?.totalFrame ?: 0f

    val currentFrame: Float
        get() = mLottieDrawable?.currentFrame ?: 0f

    val playMode: Mode
        get() = mLottieDrawable?.playMode ?: Mode.FORWARD

    val segment: Pair<Float, Float>
        get() = mLottieDrawable?.segment ?: Pair(0f, 0f)

    val duration: Float
        get() = mLottieDrawable?.duration ?: 0f

    val loopCount: UInt
        get() = mLottieDrawable?.loopCount ?: 0u

    val useFrameInterpolation: Boolean
        get() = mLottieDrawable?.useFrameInterpolation == true

    val marker: String
        get() = mLottieDrawable?.marker ?: ""

    val markers: List<Marker>
        get() = mLottieDrawable?.markers ?: emptyList()

    val activeThemeId: String
        get() = mLottieDrawable?.activeThemeId ?: ""

    val activeAnimationId: String
        get() = mLottieDrawable?.activeAnimationId ?: ""

    /***
     * Method
     */
    fun setFrame(frame: Float) {
        mLottieDrawable?.setCurrentFrame(frame)
        invalidate()
    }

    fun setUseFrameInterpolation(enable: Boolean) {
        mLottieDrawable?.useFrameInterpolation = enable
    }

    fun setSegment(firstFrame: Float, lastFrame: Float) {
        mLottieDrawable?.setSegment(firstFrame, lastFrame)
    }

    fun setLoop(loop: Boolean) {
        mLottieDrawable?.loop = loop
    }

    fun loadAnimation(
        animationId: String,
    ) {
        mLottieDrawable?.loadAnimation(animationId)
    }

    fun manifest(): Manifest? {
        return mLottieDrawable?.manifest()
    }

    fun freeze() {
        mLottieDrawable?.freeze = true
    }

    fun unFreeze() {
        mLottieDrawable?.freeze = false
    }

    fun setSpeed(speed: Float) {
        mLottieDrawable?.speed = speed
    }

    fun setLoopCount(loopCount: UInt) {
        mLottieDrawable?.loopCount = loopCount
    }

    fun setMarker(marker: String) {
        mLottieDrawable?.marker = marker
    }

    fun setLayout(fit: Fit, alignment: LayoutUtil.Alignment) {
        mLottieDrawable?.let {
            it.layout = Layout(fit, listOf(alignment.alignment.first, alignment.alignment.second))
        }
    }

    fun setLayout(fit: Fit, alignment: Pair<Float, Float>) {
        mLottieDrawable?.let {
            it.layout = Layout(fit, listOf(alignment.first, alignment.second))
        }
    }

    fun setTheme(themeId: String) {
        if (themeId.isEmpty()) {
            resetTheme()
            return
        }
        mLottieDrawable?.setTheme(themeId)
    }

    fun setAudioVolume(volume: Float) {
        mLottieDrawable?.setAudioVolume(volume)
    }

    val audioVolume: Float
        get() = mLottieDrawable?.audioVolume ?: 1f

    fun setThemeData(themeData: String) {
        mLottieDrawable?.setThemeData(themeData)
    }

    fun resetTheme() {
        mLottieDrawable?.resetTheme()
    }

    fun setSlots(slots: String) {
        mLottieDrawable?.setSlots(slots)
    }

    fun setColorSlot(slotId: String, @ColorInt color: Int): Boolean {
        return mLottieDrawable?.setColorSlot(slotId, color) ?: false
    }

    fun setScalarSlot(slotId: String, value: Float): Boolean {
        return mLottieDrawable?.setScalarSlot(slotId, value) ?: false
    }

    fun setTextSlot(slotId: String, text: String): Boolean {
        return mLottieDrawable?.setTextSlot(slotId, text) ?: false
    }

    fun setTextSlot(slotId: String, document: TextDocument): Boolean {
        return mLottieDrawable?.setTextSlot(slotId, document) ?: false
    }

    fun setVectorSlot(slotId: String, vector: PointF): Boolean {
        return mLottieDrawable?.setVectorSlot(slotId, vector) ?: false
    }

    fun setPositionSlot(slotId: String, position: PointF): Boolean {
        return mLottieDrawable?.setPositionSlot(slotId, position) ?: false
    }

    fun setImageSlotSrc(slotId: String, src: String): Boolean {
        return mLottieDrawable?.setImageSlotSrc(slotId, src) ?: false
    }

    fun clearSlots(): Boolean {
        return mLottieDrawable?.clearSlots() ?: false
    }

    fun clearSlot(slotId: String): Boolean {
        return mLottieDrawable?.clearSlot(slotId) ?: false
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
        return mLottieDrawable?.setBezierPathSlot(slotId, vertices, closed, inTangents, outTangents) ?: false
    }

    /** Sets a single slot from its Lottie JSON value, e.g. `{"a":0,"k":[1,0,0,1]}`. */
    fun setSlot(slotId: String, json: String): Boolean {
        return mLottieDrawable?.setSlot(slotId, json) ?: false
    }

    fun getSlotIds(): List<String> {
        return mLottieDrawable?.getSlotIds() ?: emptyList()
    }

    /** Returns the slot type (e.g. "color", "scalar", "bezier_path"), or null if it does not exist. */
    fun getSlotType(slotId: String): String? {
        return mLottieDrawable?.getSlotType(slotId)
    }

    /** Returns the slot's current value as JSON, or null if it does not exist. */
    fun getSlot(slotId: String): String? {
        return mLottieDrawable?.getSlot(slotId)
    }

    /** Returns every slot's current value as a JSON object keyed by slot ID. */
    fun getSlots(): String {
        return mLottieDrawable?.getSlots() ?: "{}"
    }

    /** Restores a slot to the value from the animation. */
    fun resetSlot(slotId: String): Boolean {
        return mLottieDrawable?.resetSlot(slotId) ?: false
    }

    /** Restores every slot to the value from the animation. */
    fun resetSlots(): Boolean {
        return mLottieDrawable?.resetSlots() ?: false
    }

    fun play() {
        mLottieDrawable?.play()
    }

    fun stop() {
        mLottieDrawable?.stop()
    }

    fun setPlayMode(repeatMode: Mode) {
        mLottieDrawable?.setPlayMode(repeatMode)
    }

    fun pause() {
        mLottieDrawable?.pause()
    }

    fun destroy() {
        mLottieDrawable?.release()
    }

    fun load(config: Config) {
        mLottieDrawable?.release()
        mLottieDrawable = null
        mConfig = config
        setupConfig()
    }

    init {
        // Use software rendering to avoid HWUI GPU texture cache accumulation.
        // Since we're drawing a CPU-rendered bitmap, hardware acceleration adds no
        // benefit — it just uploads the bitmap to a GPU texture each frame.
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        retrieveAttributes()
        waitForLayout()
    }

    private fun retrieveAttributes() {
        context.theme.obtainStyledAttributes(attrs, R.styleable.DotLottieAnimation, 0, 0).apply {
            try {
                attributes = DotLottieAttributes(
                    src = getString(R.styleable.DotLottieAnimation_dotLottie_src) ?: "",
                    loop = getBoolean(R.styleable.DotLottieAnimation_dotLottie_loop, false),
                    marker = getString(R.styleable.DotLottieAnimation_dotLottie_marker),
                    playMode = getInt(
                        R.styleable.DotLottieAnimation_dotLottie_playMode,
                        MODE_FORWARD
                    ),
                    speed = getFloat(R.styleable.DotLottieAnimation_dotLottie_speed, 1f),
                    autoplay = getBoolean(R.styleable.DotLottieAnimation_dotLottie_autoplay, false),
                    backgroundColor = getColor(
                        R.styleable.DotLottieAnimation_dotLottie_backgroundColor,
                        Color.TRANSPARENT
                    ),
                    useFrameInterpolation = getBoolean(
                        R.styleable.DotLottieAnimation_dotLottie_useFrameInterpolation,
                        false
                    ),
                    themeId = getString(R.styleable.DotLottieAnimation_dotLottie_themeId),
                    stateMachineId = getString(R.styleable.DotLottieAnimation_dotLottie_stateMachineId),
                    animationId = getString(R.styleable.DotLottieAnimation_dotLottie_animationId),
                    threads = if (hasValue(R.styleable.DotLottieAnimation_dotLottie_threads)) {
                        getInt(R.styleable.DotLottieAnimation_dotLottie_threads, 0).toUInt()
                    } else null,
                    loopCount = if (hasValue(R.styleable.DotLottieAnimation_dotLottie_loop_count)) {
                        getInt(R.styleable.DotLottieAnimation_dotLottie_loop_count, 0).toUInt()
                    } else 0u,
                )
            } finally {
                recycle()
            }
        }
    }

    private fun waitForLayout() {
        layoutListener = object : ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                if (width > 0 && height > 0) {
                    // Start animation setup only when dimensions are available.
                    setupDrawableIfNeeded()
                    // Remove the listener to avoid redundant calls
                    removeLayoutListener()
                }
            }
        }
        viewTreeObserver.addOnGlobalLayoutListener(layoutListener)
    }

    private fun removeLayoutListener() {
        layoutListener?.let { listener ->
            if (viewTreeObserver.isAlive()) {
                viewTreeObserver.removeOnGlobalLayoutListener(listener)
            }
            layoutListener = null
        }
    }

    private fun String.isJsonAsset(): Boolean {
        return endsWith(".json")
    }

    private fun String.isDotLottieAsset(): Boolean {
        return endsWith(".lottie")
    }


    private fun ensureScopeActive() {
        if (!coroutineScope.isActive) {
            coroutineScope = CoroutineScope(SupervisorJob())
        }
    }

    private fun setupDrawableIfNeeded() {
        if (mLottieDrawable != null) return
        if (setupConfigJob?.isActive == true || setupDrawableJob?.isActive == true) return
        when {
            mConfig != null -> setupConfig()
            ::attributes.isInitialized && attributes.src.isNotBlank() -> setupDotLottieDrawable()
        }
    }

    private fun setupConfig() {
        val config = mConfig ?: return
        ensureScopeActive()
        setupConfigJob?.cancel()
        setupConfigJob = coroutineScope.launch {
            runCatching {
                val content = DotLottieUtils.getContent(context, config.source)
                mLottieDrawable = DotLottieDrawable(
                    height = height,
                    width = width,
                    animationData = content,
                    dotLottieEventListener = mDotLottieEventListener.toMutableList(),
                    config = DLConfig(
                        autoplay = config.autoplay,
                        loopAnimation = config.loop,
                        mode = config.playMode,
                        speed = config.speed,
                        useFrameInterpolation = config.useFrameInterpolator,
                        backgroundColor = Color.TRANSPARENT.toUInt(),
                        segment = listOf(),
                        marker = config.marker,
                        layout = config.layout,
                        themeId = config.themeId,
                        stateMachineId = config.stateMachineId,
                        animationId = config.animationId,
                        loopCount = config.loopCount
                    ),
                    threads = config.threads,
                    assetResolver = config.assetResolver,
                    stateMachineListeners = mStateMachineEventListeners.snapshot()
                )

                mLottieDrawable?.callback = this@DotLottieAnimation

                withContext(Dispatchers.Main) {
                    requestLayout()
                    invalidate()
                }
            }.onFailure { e ->
                mDotLottieEventListener.forEach {
                    it.onLoadError(e)
                }
            }
        }
    }

    private fun getMode(mode: Int): Mode {
        return when (mode) {
            1 -> Mode.FORWARD
            else -> Mode.REVERSE
        }
    }

    private fun setupDotLottieDrawable() {
        ensureScopeActive()
        setupDrawableJob?.cancel()
        setupDrawableJob = coroutineScope.launch {
            runCatching {
                if (attributes.src.isNotBlank()) {
                    val content: DotLottieContent = if (attributes.src.isUrl()) {
                        DotLottieUtils.getContent(context, DotLottieSource.Url(attributes.src))
                    } else {
                        DotLottieUtils.getContent(context, DotLottieSource.Asset(attributes.src))
                    }

                    if (!isActive || !this@DotLottieAnimation.isAttachedToWindow) return@launch

                    mLottieDrawable = DotLottieDrawable(
                        animationData = content,
                        width = width,
                        height = height,
                        dotLottieEventListener = mDotLottieEventListener,
                        config = DLConfig(
                            autoplay = attributes.autoplay,
                            loopAnimation = attributes.loop,
                            mode = getMode(attributes.playMode),
                            speed = attributes.speed,
                            useFrameInterpolation = attributes.useFrameInterpolation,
                            backgroundColor = attributes.backgroundColor.toUInt(),
                            segment = listOf(),
                            marker = attributes.marker ?: "",
                            layout = createDefaultLayout(),
                            themeId = attributes.themeId ?: "",
                            stateMachineId = attributes.stateMachineId ?: "",
                            animationId = attributes.animationId ?: "",
                            loopCount = attributes.loopCount
                        ),
                        threads = attributes.threads,
                        stateMachineListeners = mStateMachineEventListeners.snapshot()
                    )
                    mLottieDrawable?.callback = this@DotLottieAnimation

                    withContext(Dispatchers.Main) {
                        requestLayout()
                        invalidate()
                    }
                }
            }.onFailure { e ->
                withContext(Dispatchers.Main) {
                    mDotLottieEventListener.forEach {
                        it.onLoadError(e)
                    }
                }
            }
        }
    }

    fun resize(width: Int, height: Int) {
        mLottieDrawable?.resize(width, height)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)

        width = measuredWidth
        height = measuredHeight

        mLottieDrawable?.let { drawable ->
            if ((width != drawable.intrinsicWidth || height != drawable.intrinsicHeight)) {
                drawable.resize(width, height)
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (mLottieDrawable == null) {
            if (width > 0 && height > 0) {
                setupDrawableIfNeeded()
            } else if (layoutListener == null) {
                waitForLayout()
            }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeLayoutListener()
        setupConfigJob?.cancel()
        setupDrawableJob?.cancel()
        coroutineScope.cancel()
        mLottieDrawable?.let { drawable ->
            drawable.release()
            mLottieDrawable = null
        }
    }


    override fun draw(canvas: Canvas) {
        super.draw(canvas)
        val lottieDrawable = mLottieDrawable ?: return
        lottieDrawable.draw(canvas)
    }

    override fun invalidateDrawable(drawable: Drawable) {
        super.invalidateDrawable(drawable)
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val drawable = mLottieDrawable ?: return super.onTouchEvent(event)
        if (!drawable.stateMachineHasPointerListeners) {
            return super.onTouchEvent(event)
        }

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                lastTouchY = event.y
                movedTooMuch = false

                drawable.stateMachinePostEvent(Event.PointerDown(event.x, event.y))
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                // Calculate movement distance from initial touch
                val dx = event.x - lastTouchX
                val dy = event.y - lastTouchY
                val distance = kotlin.math.sqrt(dx * dx + dy * dy)

                // Check if movement exceeds threshold
                if (distance > touchSlop) {
                    movedTooMuch = true
                }

                // Post pointer move event to state machine
                drawable.stateMachinePostEvent(Event.PointerMove(event.x, event.y))
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP -> {
                // Post pointer up event to state machine
                drawable.stateMachinePostEvent(Event.PointerUp(event.x, event.y))

                // If movement was minimal, trigger click via performClick for accessibility
                if (!movedTooMuch) {
                    performClick()
                }

                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                // Treat cancel as pointer up
                drawable.stateMachinePostEvent(Event.PointerUp(event.x, event.y))
                invalidate()
                return true
            }
        }

        return super.onTouchEvent(event)
    }

    // For accessibility support
    override fun performClick(): Boolean {
        super.performClick()
        // Post click event to state machine for accessibility support
        mLottieDrawable?.stateMachinePostEvent(Event.Click(lastTouchX, lastTouchY))
        invalidate()
        return true
    }

    fun addEventListener(listener: DotLottieEventListener) {
        if (!mDotLottieEventListener.contains(listener)) {
            mDotLottieEventListener.add(listener)
            mLottieDrawable?.addEventListenter(listener)
        }
    }

    fun removeEventListener(listener: DotLottieEventListener) {
        mDotLottieEventListener.remove(listener)
        mLottieDrawable?.removeEventListener(listener)
    }


    fun stateMachineStart(
        urlConfig: OpenUrlPolicy = createDefaultOpenUrlPolicy(),
        onOpenUrl: ((url: String) -> Unit)? = null
    ): Boolean {
        return mLottieDrawable?.stateMachineStart(urlConfig, onOpenUrl) ?: false
    }

    fun stateMachineStop(): Boolean {
        val result = mLottieDrawable?.stateMachineStop() ?: false
        invalidate()
        return result
    }

    fun stateMachineLoad(stateMachineId: String): Boolean {
        return mLottieDrawable?.stateMachineLoad(stateMachineId) ?: false
    }

    fun stateMachineLoadData(data: String): Boolean {
        return mLottieDrawable?.stateMachineLoadData(data) ?: false
    }

    fun clearEventListeners() {
        mDotLottieEventListener.clear()
        mLottieDrawable?.clearEventListeners()
    }

    fun stateMachinePostEvent(event: Event) {
        mLottieDrawable?.stateMachinePostEvent(event)
    }

    fun addStateMachineEventListener(listener: StateMachineEventListener) {
        mStateMachineEventListeners.add(listener) {
            mLottieDrawable?.stateMachineAddEventListener(it)
        }
    }

    fun removeStateMachineEventListener(listener: StateMachineEventListener) {
        mStateMachineEventListeners.remove(listener) {
            mLottieDrawable?.stateMachineRemoveEventListener(it)
        }
    }

    fun stateMachineSetNumericInput(key: String, value: Float): Boolean {
        return mLottieDrawable?.stateMachineSetNumericInput(key, value) ?: false
    }

    fun stateMachineSetStringInput(key: String, value: String): Boolean {
        return mLottieDrawable?.stateMachineSetStringInput(key, value) ?: false
    }

    fun stateMachineSetSeed(seed: Long): Boolean {
        return mLottieDrawable?.stateMachineSetSeed(seed) ?: false
    }

    fun stateMachineSetBooleanInput(key: String, value: Boolean): Boolean {
        return mLottieDrawable?.stateMachineSetBooleanInput(key, value) ?: false
    }

    fun stateMachineGetNumericInput(key: String): Float? {
        return mLottieDrawable?.stateMachineGetNumericInput(key)
    }

    fun stateMachineGetStringInput(key: String): String? {
        return mLottieDrawable?.stateMachineGetStringInput(key)
    }

    fun stateMachineGetBooleanInput(key: String): Boolean? {
        return mLottieDrawable?.stateMachineGetBooleanInput(key)
    }

    fun stateMachineFireEvent(event: String) {
        mLottieDrawable?.stateMachineFireEvent(event)
    }

    fun stateMachineCurrentState(): String? {
        return mLottieDrawable?.stateMachineCurrentState()
    }

    /** Returns the state machine status, e.g. "Running" or "Stopped". */
    fun stateMachineStatus(): String? {
        return mLottieDrawable?.stateMachineStatus()
    }

    /** Puts an input back to the initial value from the state machine definition. */
    fun stateMachineResetInput(key: String): Boolean {
        return mLottieDrawable?.stateMachineResetInput(key) ?: false
    }

    /** Returns every input name mapped to its type: "Numeric", "Boolean", "String" or "Event". */
    fun stateMachineGetInputs(): Map<String, String> {
        return mLottieDrawable?.stateMachineGetInputs() ?: emptyMap()
    }

    /** Returns the definition of a state machine in the loaded .lottie, or null if not found. */
    fun getStateMachine(stateMachineId: String): String? {
        return mLottieDrawable?.getStateMachine(stateMachineId)
    }

    companion object {
        private const val TAG = "DotLottieAnimation"

        /**
         * When the animation reaches the end and `repeatCount` is INFINITE
         * or a positive value, the animation restarts from the beginning.
         */
        const val MODE_FORWARD = 1

        /**
         * This value used used with the [.setRepeatCount] property to repeat
         * the animation indefinitely.
         */
        const val INFINITE_LOOP = Int.MAX_VALUE
    }
}

internal class StateMachineEventListenerRegistry {
    private val listeners = mutableListOf<StateMachineEventListener>()

    fun add(
        listener: StateMachineEventListener,
        onAttach: ((StateMachineEventListener) -> Unit)? = null,
    ) {
        if (!listeners.contains(listener)) {
            listeners.add(listener)
            onAttach?.invoke(listener)
        }
    }

    fun remove(
        listener: StateMachineEventListener,
        onDetach: ((StateMachineEventListener) -> Unit)? = null,
    ) {
        listeners.remove(listener)
        onDetach?.invoke(listener)
    }

    fun snapshot(): MutableList<StateMachineEventListener> = listeners.toMutableList()
}
