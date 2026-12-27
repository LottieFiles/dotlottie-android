#include "dotlottie_player.h"
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES2/gl2.h>
#include <GLES2/gl2ext.h>
#include <android/bitmap.h>
#include <android/hardware_buffer.h>
#include <android/hardware_buffer_jni.h>
#include <android/log.h>
#include <dlfcn.h>
#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include <string>

#define LOG_TAG "DotLottieJNI"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

// Forward declare all JNI functions
extern "C" {

// Player lifecycle
static jint nativeSetThreads(JNIEnv *env, jclass, jint threads);
static jlong nativeNewPlayer(JNIEnv *env, jclass);
static jlong nativeNewPlayerWithConfig(JNIEnv *env, jclass, jint mode,
                                       jfloat speed, jboolean loop,
                                       jint loopCount, jboolean autoplay,
                                       jboolean useFrameInterpolation,
                                       jint backgroundColor,
                                       jboolean hasSegment, jfloat segmentStart,
                                       jfloat segmentEnd, jstring marker,
                                       jint fit, jfloat alignX, jfloat alignY,
                                       jstring themeId);
static jint nativeApplyConfig(JNIEnv *env, jclass, jlong ptr, jint mode,
                              jfloat speed, jboolean loop, jint loopCount,
                              jboolean autoplay,
                              jboolean useFrameInterpolation,
                              jint backgroundColor, jboolean hasSegment,
                              jfloat segmentStart, jfloat segmentEnd,
                              jstring marker, jint fit, jfloat alignX,
                              jfloat alignY, jstring themeId);
static jint nativeDestroy(JNIEnv *env, jclass, jlong ptr);

// Loading
static jint nativeLoadAnimationData(JNIEnv *env, jclass, jlong ptr,
                                    jstring data);
static jint nativeLoadAnimationPath(JNIEnv *env, jclass, jlong ptr,
                                    jstring path);
static jint nativeLoadAnimation(JNIEnv *env, jclass, jlong ptr, jstring id);
static jint nativeLoadDotLottieData(JNIEnv *env, jclass, jlong ptr,
                                    jbyteArray data);
static jint nativeLoadFont(JNIEnv *env, jclass, jstring name, jbyteArray data);
static jint nativeUnloadFont(JNIEnv *env, jclass, jstring name);

// Playback control
static jint nativePlay(JNIEnv *env, jclass, jlong ptr);
static jint nativePause(JNIEnv *env, jclass, jlong ptr);
static jint nativeStop(JNIEnv *env, jclass, jlong ptr);
static jint nativeRender(JNIEnv *env, jclass, jlong ptr);
static jboolean nativeTick(JNIEnv *env, jclass, jlong ptr, jfloat dtMillis);
static jint nativeSetFrame(JNIEnv *env, jclass, jlong ptr, jfloat frame);

// State queries
static jboolean nativeIsLoaded(JNIEnv *env, jclass, jlong ptr);
static jboolean nativeIsPlaying(JNIEnv *env, jclass, jlong ptr);
static jboolean nativeIsPaused(JNIEnv *env, jclass, jlong ptr);
static jboolean nativeIsStopped(JNIEnv *env, jclass, jlong ptr);
static jboolean nativeIsComplete(JNIEnv *env, jclass, jlong ptr);

// Getters
static jfloat nativeCurrentFrame(JNIEnv *env, jclass, jlong ptr);
static jfloat nativeTotalFrames(JNIEnv *env, jclass, jlong ptr);
static jfloat nativeDuration(JNIEnv *env, jclass, jlong ptr);
static jint nativeLoopCount(JNIEnv *env, jclass, jlong ptr);
static jfloatArray nativeAnimationSize(JNIEnv *env, jclass, jlong ptr);

// Buffer management (caller-managed)
static jlong nativeAllocateBuffer(JNIEnv *env, jclass, jint width, jint height);
static void nativeFreeBuffer(JNIEnv *env, jclass, jlong bufferPtr);
static jint nativeSetSwTarget(JNIEnv *env, jclass, jlong playerPtr,
                              jlong bufferPtr, jint stride, jint width,
                              jint height);
static jint nativeSetGlTarget(JNIEnv *env, jclass, jlong playerPtr,
                              jlong display, jlong surface, jlong context,
                              jint framebufferId, jint width, jint height);

// Config setters
static jint nativeSetMode(JNIEnv *env, jclass, jlong ptr, jint mode);
static jint nativeSetSpeed(JNIEnv *env, jclass, jlong ptr, jfloat speed);
static jint nativeSetLoop(JNIEnv *env, jclass, jlong ptr, jboolean loop);
static jint nativeSetLoopCount(JNIEnv *env, jclass, jlong ptr, jint count);
static jint nativeSetAutoplay(JNIEnv *env, jclass, jlong ptr,
                              jboolean autoplay);
static jint nativeSetUseFrameInterpolation(JNIEnv *env, jclass, jlong ptr,
                                           jboolean enabled);
static jint nativeSetBackgroundColor(JNIEnv *env, jclass, jlong ptr,
                                     jint color);
static jint nativeSetSegment(JNIEnv *env, jclass, jlong ptr, jfloat start,
                             jfloat end);
static jint nativeClearSegment(JNIEnv *env, jclass, jlong ptr);
static jint nativeSetMarker(JNIEnv *env, jclass, jlong ptr, jstring marker);
static jint nativeSetLayout(JNIEnv *env, jclass, jlong ptr, jint fit,
                            jfloat alignX, jfloat alignY);

// Config getters
static jint nativeGetMode(JNIEnv *env, jclass, jlong ptr);
static jfloat nativeGetSpeed(JNIEnv *env, jclass, jlong ptr);
static jint nativeSetAudioVolume(JNIEnv *env, jclass, jlong ptr,
                                 jfloat volume);
static jfloat nativeGetAudioVolume(JNIEnv *env, jclass, jlong ptr);
static jboolean nativeGetLoop(JNIEnv *env, jclass, jlong ptr);
static jint nativeGetLoopCount(JNIEnv *env, jclass, jlong ptr);
static jboolean nativeGetAutoplay(JNIEnv *env, jclass, jlong ptr);
static jboolean nativeGetUseFrameInterpolation(JNIEnv *env, jclass, jlong ptr);
static jint nativeGetBackgroundColor(JNIEnv *env, jclass, jlong ptr);
static jfloatArray nativeGetSegment(JNIEnv *env, jclass, jlong ptr);
static jstring nativeGetActiveMarker(JNIEnv *env, jclass, jlong ptr);
static jfloatArray nativeGetLayout(JNIEnv *env, jclass, jlong ptr);

// Manifest & markers
static jbyteArray nativeManifest(JNIEnv *env, jclass, jlong ptr);
static jint nativeMarkersCount(JNIEnv *env, jclass, jlong ptr);
static jobjectArray nativeMarker(JNIEnv *env, jclass, jlong ptr, jint idx);

// Theme
static jint nativeSetTheme(JNIEnv *env, jclass, jlong ptr, jstring themeId);
static jint nativeResetTheme(JNIEnv *env, jclass, jlong ptr);
static jint nativeSetThemeData(JNIEnv *env, jclass, jlong ptr,
                               jstring themeData);
static jstring nativeActiveThemeId(JNIEnv *env, jclass, jlong ptr);
static jstring nativeActiveAnimationId(JNIEnv *env, jclass, jlong ptr);

// Slots
static jint nativeSetSlotsStr(JNIEnv *env, jclass, jlong ptr,
                              jstring slotsJson);
static jint nativeClearSlots(JNIEnv *env, jclass, jlong ptr);
static jint nativeClearSlot(JNIEnv *env, jclass, jlong ptr, jstring slotId);
static jint nativeSetColorSlot(JNIEnv *env, jclass, jlong ptr, jstring slotId,
                               jfloat r, jfloat g, jfloat b);
static jint nativeSetScalarSlot(JNIEnv *env, jclass, jlong ptr, jstring slotId,
                                jfloat value);
static jint nativeSetTextSlot(JNIEnv *env, jclass, jlong ptr, jstring slotId,
                              jstring text);
static jint nativeSetVectorSlot(JNIEnv *env, jclass, jlong ptr, jstring slotId,
                                jfloat x, jfloat y);
static jint nativeSetPositionSlot(JNIEnv *env, jclass, jlong ptr,
                                  jstring slotId, jfloat x, jfloat y);
static jint nativeSetImageSlotSrc(JNIEnv *env, jclass, jlong ptr,
                                  jstring slotId, jstring src);
static jstring nativeGetSlotStr(JNIEnv *env, jclass, jlong ptr, jstring slotId);
static jobjectArray nativeGetSlotIds(JNIEnv *env, jclass, jlong ptr);
static jstring nativeGetSlotType(JNIEnv *env, jclass, jlong ptr,
                                 jstring slotId);
static jstring nativeGetSlotsStr(JNIEnv *env, jclass, jlong ptr);
static jint nativeSetSlotStr(JNIEnv *env, jclass, jlong ptr, jstring slotId,
                             jstring json);
static jint nativeResetSlot(JNIEnv *env, jclass, jlong ptr, jstring slotId);
static jint nativeResetSlots(JNIEnv *env, jclass, jlong ptr);
static jint nativeSetBezierPathSlot(JNIEnv *env, jclass, jlong ptr,
                                    jstring slotId, jfloatArray vertices,
                                    jfloatArray inTangents,
                                    jfloatArray outTangents, jboolean closed);

// Asset resolver
static jlong nativeSetAssetResolver(JNIEnv *env, jclass, jlong ptr,
                                    jobject resolver);
static void nativeReleaseAssetResolver(JNIEnv *env, jclass, jlong handle);

// Viewport
static jint nativeSetViewport(JNIEnv *env, jclass, jlong ptr, jint x, jint y,
                              jint w, jint h);

// Poll events
static jobject nativePollEvent(JNIEnv *env, jclass, jlong ptr);

// State machine
static jlong nativeStateMachineLoad(JNIEnv *env, jclass, jlong playerPtr,
                                    jstring stateMachineId);
static jlong nativeStateMachineLoadData(JNIEnv *env, jclass, jlong playerPtr,
                                        jstring data);
static void nativeStateMachineRelease(JNIEnv *env, jclass, jlong smPtr);
static jint nativeStateMachineStart(JNIEnv *env, jclass, jlong smPtr,
                                    jstring whitelist,
                                    jboolean requireUserInteraction);
static jint nativeStateMachineStop(JNIEnv *env, jclass, jlong smPtr);
static jboolean nativeStateMachineTick(JNIEnv *env, jclass, jlong smPtr,
                                       jfloat dtMillis);
static jint nativeStateMachineSetNumericInput(JNIEnv *env, jclass, jlong smPtr,
                                              jstring key, jfloat value);
static jint nativeStateMachineSetStringInput(JNIEnv *env, jclass, jlong smPtr,
                                             jstring key, jstring value);
static jint nativeStateMachineSetBooleanInput(JNIEnv *env, jclass, jlong smPtr,
                                              jstring key, jboolean value);
static jint nativeStateMachineSetSeed(JNIEnv *env, jclass, jlong smPtr,
                                      jlong seed);
static jfloat nativeStateMachineGetNumericInput(JNIEnv *env, jclass,
                                                jlong smPtr, jstring key);
static jstring nativeStateMachineGetStringInput(JNIEnv *env, jclass,
                                                jlong smPtr, jstring key);
static jboolean nativeStateMachineGetBooleanInput(JNIEnv *env, jclass,
                                                  jlong smPtr, jstring key);
static jstring nativeStateMachineCurrentState(JNIEnv *env, jclass, jlong smPtr);
static jstring nativeStateMachineStatus(JNIEnv *env, jclass, jlong smPtr);
static jint nativeStateMachineFireEvent(JNIEnv *env, jclass, jlong smPtr,
                                        jstring eventName);
static jint nativeStateMachinePostEvent(JNIEnv *env, jclass, jlong smPtr,
                                        jint eventTag, jfloat x, jfloat y);
static jint nativeStateMachineFrameworkSetup(JNIEnv *env, jclass, jlong smPtr);
static jobject nativeStateMachinePollEvent(JNIEnv *env, jclass, jlong smPtr);
static jstring nativeStateMachinePollInternalEvent(JNIEnv *env, jclass,
                                                   jlong smPtr);
static jstring nativeGetStateMachine(JNIEnv *env, jclass, jlong playerPtr,
                                     jstring id);
static jint nativeStateMachineResetInput(JNIEnv *env, jclass, jlong smPtr,
                                         jstring key);
static jobjectArray nativeStateMachineGetInputs(JNIEnv *env, jclass,
                                                jlong smPtr);

// Bitmap pixel access
static jlong nativeLockBitmapPixels(JNIEnv *env, jclass, jobject bitmap);
static void nativeUnlockBitmapPixels(JNIEnv *env, jclass, jobject bitmap);
static void nativeFlushBitmapPixels(JNIEnv *env, jclass, jobject bitmap);
static void nativeCopyBufferToBitmap(JNIEnv *env, jclass, jlong bufferPtr,
                                     jobject bitmap, jint sizeBytes);

// Pointer helper
static jobject nativeGetByteBuffer(JNIEnv *env, jclass, jlong address,
                                   jint length);

// HardwareBuffer FBO (API 26+, runtime-resolved)
static jintArray nativeCreateFboFromHardwareBuffer(JNIEnv *env, jclass,
                                                   jobject hwBuffer);
static void nativeDestroyFboResources(JNIEnv *env, jclass, jint fboId,
                                      jint textureId, jlong eglImagePtr);
static void nativeGlFinish(JNIEnv *env, jclass);

// Android JVM context for audio
static void nativeInitAndroid(JNIEnv *env, jclass, jobject ctx);

static jint nativeSetAutoplayScripts(JNIEnv *env, jclass, jlong ptr,
                                     jboolean autoplay);
static jint nativeLoadScript(JNIEnv *env, jclass, jlong ptr, jbyteArray id);
static jint nativeUnloadScript(JNIEnv *env, jclass, jlong ptr);
static jboolean nativeIsScriptRunning(JNIEnv *env, jclass, jlong ptr);
static jbyteArray nativeGetScriptError(JNIEnv *env, jclass, jlong ptr);
static jint nativeGetScriptErrorCode(JNIEnv *env, jclass, jlong ptr);
static jint nativeSetScriptLimit(JNIEnv *env, jclass, jlong ptr, jint units);
static jbyteArray nativePollScriptLog(JNIEnv *env, jclass, jlong ptr);
static jint nativeScriptDeviceEvent(JNIEnv *env, jclass, jlong ptr, jint kind,
                                    jint modifiers, jint pointer, jint code,
                                    jfloat x, jfloat y, jfloat dx, jfloat dy,
                                    jfloat pressure, jfloat age);
static jint nativeSetScriptInput(JNIEnv *env, jclass, jlong ptr, jbyteArray id,
                                 jint kind, jint bits, jbyteArray text,
                                 jfloatArray numbers);
static jboolean nativeGetScriptInput(JNIEnv *env, jclass, jlong ptr,
                                     jbyteArray id, jintArray scalar,
                                     jobjectArray parts);
static jboolean nativePollScriptInput(JNIEnv *env, jclass, jlong ptr,
                                      jintArray scalar, jobjectArray parts);

} // extern "C"

// ==================== Helper: C API string getters ====================

// Reads a string from a C API getter. `get` is called as
// get(buffer, capacity, size_out) and forwards to the getter. A string that
// fits the stack buffer costs one call and no allocation; a longer one is read
// again into a buffer of the size the getter reported.
template <typename Get>
static bool readString(Get get, std::string &out) {
  char stack[256];
  uintptr_t size = 0;
  auto res = get(stack, sizeof(stack), &size);
  if (res == dotlottieDotLottieResult::Success) {
    out.assign(stack, size > 0 ? size - 1 : 0);
    return true;
  }
  if (res != dotlottieDotLottieResult::BufferTooSmall || size == 0) {
    return false;
  }
  out.resize(size);
  if (get(&out[0], size, &size) != dotlottieDotLottieResult::Success ||
      size == 0) {
    out.clear();
    return false;
  }
  out.resize(size - 1);
  return true;
}

// Same, as a jstring. Returns `fallback` (null allowed) when the getter fails.
template <typename Get>
static jstring readJString(JNIEnv *env, Get get, const char *fallback) {
  std::string value;
  if (!readString(get, value)) {
    return fallback ? env->NewStringUTF(fallback) : nullptr;
  }
  return env->NewStringUTF(value.c_str());
}

static std::string readBytes(JNIEnv *env, jbyteArray bytes) {
  std::string out;
  if (bytes != nullptr) {
    out.resize(static_cast<size_t>(env->GetArrayLength(bytes)));
    env->GetByteArrayRegion(bytes, 0, static_cast<jsize>(out.size()),
                            reinterpret_cast<jbyte *>(&out[0]));
  }
  return out;
}

static jbyteArray newBytes(JNIEnv *env, const char *data, size_t len) {
  jbyteArray bytes = env->NewByteArray(static_cast<jsize>(len));
  if (bytes != nullptr && len > 0) {
    env->SetByteArrayRegion(bytes, 0, static_cast<jsize>(len),
                            reinterpret_cast<const jbyte *>(data));
  }
  return bytes;
}

// ==================== Player Lifecycle ====================

jint nativeSetThreads(JNIEnv *env, jclass, jint threads) {
  return static_cast<jint>(
      dotlottie_set_threads(static_cast<uint32_t>(threads)));
}

jlong nativeNewPlayer(JNIEnv *env, jclass) {
  return reinterpret_cast<jlong>(dotlottie_new_player());
}

// Helper: apply all config properties to a player in a single C++ scope.
static void applyConfigToPlayer(JNIEnv *env,
                                dotlottiePlayer *player, jint mode,
                                jfloat speed, jboolean loop, jint loopCount,
                                jboolean autoplay,
                                jboolean useFrameInterpolation,
                                jint backgroundColor, jboolean hasSegment,
                                jfloat segmentStart, jfloat segmentEnd,
                                jstring marker, jint fit, jfloat alignX,
                                jfloat alignY, jstring themeId) {
  dotlottie_set_mode(player, static_cast<dotlottieMode>(mode));
  dotlottie_set_speed(player, speed);
  dotlottie_set_loop(player, loop == JNI_TRUE);
  dotlottie_set_loop_count(player, static_cast<uint32_t>(loopCount));
  dotlottie_set_autoplay(player, autoplay == JNI_TRUE);
  dotlottie_set_use_frame_interpolation(player,
                                        useFrameInterpolation == JNI_TRUE);
  uint32_t bg = static_cast<uint32_t>(backgroundColor);
  dotlottie_set_background(player,
                           static_cast<uint8_t>((bg >> 16) & 0xFF),
                           static_cast<uint8_t>((bg >> 8) & 0xFF),
                           static_cast<uint8_t>(bg & 0xFF),
                           static_cast<uint8_t>((bg >> 24) & 0xFF));

  if (marker != nullptr) {
    dotlottie_set_segment(player, nullptr);
    const char *cMarker = env->GetStringUTFChars(marker, nullptr);
    dotlottie_set_marker(player, cMarker);
    env->ReleaseStringUTFChars(marker, cMarker);
  } else {
    dotlottie_set_marker(player, nullptr);
    if (hasSegment == JNI_TRUE) {
      float segment[2] = {segmentStart, segmentEnd};
      dotlottie_set_segment(player, &segment);
    } else {
      dotlottie_set_segment(player, nullptr);
    }
  }

  dotlottieLayout layout;
  layout.fit = static_cast<dotlottieFit>(fit);
  layout.align[0] = alignX;
  layout.align[1] = alignY;
  dotlottie_set_layout(player, layout);

  // Setting or resetting a theme discards slot overrides and theme data, so
  // only touch it when the requested theme differs from the active one.
  std::string requestedTheme;
  if (themeId != nullptr) {
    const char *cThemeId = env->GetStringUTFChars(themeId, nullptr);
    requestedTheme = cThemeId;
    env->ReleaseStringUTFChars(themeId, cThemeId);
  }
  std::string activeTheme;
  readString(
      [&](char *buf, uintptr_t cap, uintptr_t *size) {
        return dotlottie_get_theme_id(player, buf, cap, size);
      },
      activeTheme);
  if (requestedTheme != activeTheme) {
    if (requestedTheme.empty()) {
      dotlottie_reset_theme(player);
    } else {
      dotlottie_set_theme(player, requestedTheme.c_str());
    }
  }
}

jlong nativeNewPlayerWithConfig(JNIEnv *env, jclass, jint mode, jfloat speed,
                                jboolean loop, jint loopCount,
                                jboolean autoplay,
                                jboolean useFrameInterpolation,
                                jint backgroundColor, jboolean hasSegment,
                                jfloat segmentStart, jfloat segmentEnd,
                                jstring marker, jint fit, jfloat alignX,
                                jfloat alignY, jstring themeId) {
  dotlottiePlayer *player = dotlottie_new_player();
  if (player != nullptr) {
    applyConfigToPlayer(env, player, mode, speed, loop, loopCount, autoplay,
                        useFrameInterpolation, backgroundColor, hasSegment,
                        segmentStart, segmentEnd, marker, fit, alignX, alignY,
                        themeId);
  }
  return reinterpret_cast<jlong>(player);
}

jint nativeApplyConfig(JNIEnv *env, jclass, jlong ptr, jint mode, jfloat speed,
                       jboolean loop, jint loopCount, jboolean autoplay,
                       jboolean useFrameInterpolation, jint backgroundColor,
                       jboolean hasSegment, jfloat segmentStart,
                       jfloat segmentEnd, jstring marker, jint fit,
                       jfloat alignX, jfloat alignY, jstring themeId) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  applyConfigToPlayer(env, player, mode, speed, loop, loopCount, autoplay,
                      useFrameInterpolation, backgroundColor, hasSegment,
                      segmentStart, segmentEnd, marker, fit, alignX, alignY,
                      themeId);
  return 0;
}

jint nativeDestroy(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(dotlottie_destroy(player));
}

// ==================== Loading ====================

jint nativeLoadAnimationData(JNIEnv *env, jclass, jlong ptr, jstring data) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cData = env->GetStringUTFChars(data, nullptr);
  auto result = dotlottie_load_animation_data(player, cData);
  env->ReleaseStringUTFChars(data, cData);
  return static_cast<jint>(result);
}

jint nativeLoadAnimationPath(JNIEnv *env, jclass, jlong ptr, jstring path) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cPath = env->GetStringUTFChars(path, nullptr);
  auto result = dotlottie_load_animation_path(player, cPath);
  env->ReleaseStringUTFChars(path, cPath);
  return static_cast<jint>(result);
}

jint nativeLoadAnimation(JNIEnv *env, jclass, jlong ptr, jstring id) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cId = env->GetStringUTFChars(id, nullptr);
  auto result = dotlottie_load_animation(player, cId);
  env->ReleaseStringUTFChars(id, cId);
  return static_cast<jint>(result);
}

jint nativeLoadDotLottieData(JNIEnv *env, jclass, jlong ptr, jbyteArray data) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  jbyte *bytes = env->GetByteArrayElements(data, nullptr);
  jsize len = env->GetArrayLength(data);
  auto result = dotlottie_load_dotlottie_data(
      player, reinterpret_cast<const char *>(bytes), len);
  env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
  return static_cast<jint>(result);
}

jint nativeLoadFont(JNIEnv *env, jclass, jstring name, jbyteArray data) {
  const char *cName = env->GetStringUTFChars(name, nullptr);
  jbyte *bytes = env->GetByteArrayElements(data, nullptr);
  jsize len = env->GetArrayLength(data);
  auto result = dotlottie_load_font(
      cName, reinterpret_cast<const uint8_t *>(bytes), len);
  env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
  env->ReleaseStringUTFChars(name, cName);
  return static_cast<jint>(result);
}

jint nativeUnloadFont(JNIEnv *env, jclass, jstring name) {
  const char *cName = env->GetStringUTFChars(name, nullptr);
  auto result = dotlottie_unload_font(cName);
  env->ReleaseStringUTFChars(name, cName);
  return static_cast<jint>(result);
}

// ==================== Playback Control ====================

jint nativePlay(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(dotlottie_play(player));
}

jint nativePause(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(dotlottie_pause(player));
}

jint nativeStop(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(dotlottie_stop(player));
}

jint nativeRender(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(dotlottie_render(player));
}

jboolean nativeTick(JNIEnv *env, jclass, jlong ptr, jfloat dtMillis) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  bool rendered = false;
  dotlottie_tick(player, dtMillis, &rendered);
  return rendered ? JNI_TRUE : JNI_FALSE;
}

jint nativeSetFrame(JNIEnv *env, jclass, jlong ptr, jfloat frame) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(dotlottie_set_frame(player, frame));
}

// ==================== State Queries ====================

jboolean nativeIsLoaded(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return dotlottie_status(player) != dotlottieStatus::Idle ? JNI_TRUE
                                                           : JNI_FALSE;
}

jboolean nativeIsPlaying(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return dotlottie_status(player) == dotlottieStatus::Playing ? JNI_TRUE
                                                              : JNI_FALSE;
}

jboolean nativeIsPaused(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return dotlottie_status(player) == dotlottieStatus::Paused ? JNI_TRUE
                                                             : JNI_FALSE;
}

jboolean nativeIsStopped(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return dotlottie_status(player) == dotlottieStatus::Stopped ? JNI_TRUE
                                                              : JNI_FALSE;
}

jboolean nativeIsComplete(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return dotlottie_is_complete(player) ? JNI_TRUE : JNI_FALSE;
}

// ==================== Getters ====================

jfloat nativeCurrentFrame(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  float frame = 0.0f;
  dotlottie_get_current_frame(player, &frame);
  return frame;
}

jfloat nativeTotalFrames(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  float frames = 0.0f;
  dotlottie_get_total_frames(player, &frames);
  return frames;
}

jfloat nativeDuration(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  float duration = 0.0f;
  dotlottie_get_duration(player, &duration);
  return duration;
}

jint nativeLoopCount(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  uint32_t count = 0;
  dotlottie_get_current_loop_count(player, &count);
  return static_cast<jint>(count);
}

jfloatArray nativeAnimationSize(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  float width = 0.0f, height = 0.0f;
  dotlottie_get_animation_size(player, &width, &height);

  jfloatArray result = env->NewFloatArray(2);
  jfloat values[2] = {width, height};
  env->SetFloatArrayRegion(result, 0, 2, values);
  return result;
}

// ==================== Buffer Management (caller-managed) ====================

jlong nativeAllocateBuffer(JNIEnv *env, jclass, jint width, jint height) {
  size_t size = (size_t)width * (size_t)height;
  uint32_t *buffer = (uint32_t *)calloc(size, sizeof(uint32_t));
  return reinterpret_cast<jlong>(buffer);
}

void nativeFreeBuffer(JNIEnv *env, jclass, jlong bufferPtr) {
  if (bufferPtr != 0) {
    free(reinterpret_cast<void *>(bufferPtr));
  }
}

// `stride` is the number of pixels from the start of one row to the next.
jint nativeSetSwTarget(JNIEnv *env, jclass, jlong playerPtr, jlong bufferPtr,
                       jint stride, jint width, jint height) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(playerPtr);
  auto *buffer = reinterpret_cast<uint32_t *>(bufferPtr);
  return static_cast<jint>(dotlottie_set_sw_target(
      player, buffer, stride, width, height, dotlottieColorSpace::ABGR8888));
}

jint nativeSetGlTarget(JNIEnv *env, jclass, jlong playerPtr,
                       jlong display, jlong surface, jlong context,
                       jint framebufferId, jint width, jint height) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(playerPtr);
  auto result = dotlottie_set_gl_target(
      player,
      reinterpret_cast<void *>(display),
      reinterpret_cast<void *>(surface),
      reinterpret_cast<void *>(context),
      static_cast<int32_t>(framebufferId),
      width, height);
  return static_cast<jint>(result);
}

// ==================== Config Setters ====================

jint nativeSetMode(JNIEnv *env, jclass, jlong ptr, jint mode) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(
      dotlottie_set_mode(player, static_cast<dotlottieMode>(mode)));
}

jint nativeSetSpeed(JNIEnv *env, jclass, jlong ptr, jfloat speed) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(dotlottie_set_speed(player, speed));
}

jint nativeSetLoop(JNIEnv *env, jclass, jlong ptr, jboolean loop) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(
      dotlottie_set_loop(player, loop == JNI_TRUE));
}

jint nativeSetLoopCount(JNIEnv *env, jclass, jlong ptr, jint count) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(
      dotlottie_set_loop_count(player, static_cast<uint32_t>(count)));
}

jint nativeSetAutoplay(JNIEnv *env, jclass, jlong ptr, jboolean autoplay) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(
      dotlottie_set_autoplay(player, autoplay == JNI_TRUE));
}

jint nativeSetUseFrameInterpolation(JNIEnv *env, jclass, jlong ptr,
                                    jboolean enabled) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(
      dotlottie_set_use_frame_interpolation(player, enabled == JNI_TRUE));
}

jint nativeSetBackgroundColor(JNIEnv *env, jclass, jlong ptr, jint color) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  uint32_t bg = static_cast<uint32_t>(color);
  return static_cast<jint>(
      dotlottie_set_background(player,
                               static_cast<uint8_t>((bg >> 16) & 0xFF),
                               static_cast<uint8_t>((bg >> 8) & 0xFF),
                               static_cast<uint8_t>(bg & 0xFF),
                               static_cast<uint8_t>((bg >> 24) & 0xFF)));
}

jint nativeSetSegment(JNIEnv *env, jclass, jlong ptr, jfloat start,
                      jfloat end) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  float segment[2] = {start, end};
  return static_cast<jint>(dotlottie_set_segment(player, &segment));
}

jint nativeClearSegment(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(dotlottie_set_segment(player, nullptr));
}

jint nativeSetMarker(JNIEnv *env, jclass, jlong ptr, jstring marker) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  if (marker == nullptr) {
    return static_cast<jint>(dotlottie_set_marker(player, nullptr));
  }
  const char *cMarker = env->GetStringUTFChars(marker, nullptr);
  auto result = dotlottie_set_marker(player, cMarker);
  env->ReleaseStringUTFChars(marker, cMarker);
  return static_cast<jint>(result);
}

jint nativeSetLayout(JNIEnv *env, jclass, jlong ptr, jint fit, jfloat alignX,
                     jfloat alignY) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  dotlottieLayout layout;
  layout.fit = static_cast<dotlottieFit>(fit);
  layout.align[0] = alignX;
  layout.align[1] = alignY;
  return static_cast<jint>(dotlottie_set_layout(player, layout));
}

// ==================== Config Getters ====================

jint nativeGetMode(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(dotlottie_get_mode(player));
}

jfloat nativeGetSpeed(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return dotlottie_get_speed(player);
}

// ==================== Audio ====================

jint nativeSetAudioVolume(JNIEnv *env, jclass, jlong ptr, jfloat volume) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(dotlottie_set_audio_volume(player, volume));
}

jfloat nativeGetAudioVolume(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  float volume = 1.0f;
  dotlottie_get_audio_volume(player, &volume);
  return volume;
}

jboolean nativeGetLoop(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return dotlottie_get_loop(player) ? JNI_TRUE : JNI_FALSE;
}

jint nativeGetLoopCount(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(dotlottie_get_loop_count(player));
}

jboolean nativeGetAutoplay(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return dotlottie_get_autoplay(player) ? JNI_TRUE : JNI_FALSE;
}

jboolean nativeGetUseFrameInterpolation(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return dotlottie_get_use_frame_interpolation(player) ? JNI_TRUE : JNI_FALSE;
}

jint nativeGetBackgroundColor(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  uint8_t r = 0, g = 0, b = 0, a = 0;
  if (dotlottie_get_background(player, &r, &g, &b, &a) !=
      dotlottieDotLottieResult::Success) {
    return 0;
  }
  uint32_t argb = (static_cast<uint32_t>(a) << 24) |
                  (static_cast<uint32_t>(r) << 16) |
                  (static_cast<uint32_t>(g) << 8) |
                  static_cast<uint32_t>(b);
  return static_cast<jint>(argb);
}

jfloatArray nativeGetSegment(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  float segment[2] = {0.0f, 0.0f};
  auto res = dotlottie_get_segment(player, &segment);

  jfloatArray result = env->NewFloatArray(2);
  if (res == dotlottieDotLottieResult::Success) {
    env->SetFloatArrayRegion(result, 0, 2, segment);
  }
  return result;
}

jstring nativeGetActiveMarker(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return readJString(
      env,
      [&](char *buf, uintptr_t cap, uintptr_t *size) {
        return dotlottie_get_active_marker(player, buf, cap, size);
      },
      "");
}

jfloatArray nativeGetLayout(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  dotlottieLayout layout;
  layout.fit = dotlottieFit::Contain;
  layout.align[0] = 0.5f;
  layout.align[1] = 0.5f;
  dotlottie_get_layout(player, &layout);

  // Return [fit, alignX, alignY]
  jfloatArray result = env->NewFloatArray(3);
  jfloat values[3] = {static_cast<jfloat>(layout.fit), layout.align[0],
                      layout.align[1]};
  env->SetFloatArrayRegion(result, 0, 3, values);
  return result;
}

// ==================== Manifest & Markers ====================

jbyteArray nativeManifest(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  std::string json;
  if (!readString(
          [&](char *buf, uintptr_t cap, uintptr_t *size) {
            return dotlottie_get_manifest(player, buf, cap, size);
          },
          json)) {
    return nullptr;
  }
  return newBytes(env, json.data(), json.size());
}

jint nativeMarkersCount(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  uint32_t count = 0;
  dotlottie_get_markers_count(player, &count);
  return static_cast<jint>(count);
}

// Returns String[] { name, start, end } for marker at index
jobjectArray nativeMarker(JNIEnv *env, jclass, jlong ptr, jint idx) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *name = nullptr;
  float start = 0.0f;
  float end = 0.0f;
  auto res = dotlottie_get_marker(player, static_cast<uint32_t>(idx), &name,
                                  &start, &end);
  if (res != dotlottieDotLottieResult::Success || name == nullptr) {
    return nullptr;
  }

  jclass stringClass = env->FindClass("java/lang/String");
  jobjectArray arr = env->NewObjectArray(3, stringClass, nullptr);

  env->SetObjectArrayElement(arr, 0, env->NewStringUTF(name));

  char startBuf[32], endBuf[32];
  snprintf(startBuf, sizeof(startBuf), "%f", start);
  snprintf(endBuf, sizeof(endBuf), "%f", end);
  env->SetObjectArrayElement(arr, 1, env->NewStringUTF(startBuf));
  env->SetObjectArrayElement(arr, 2, env->NewStringUTF(endBuf));

  return arr;
}

// ==================== Theme ====================

jint nativeSetTheme(JNIEnv *env, jclass, jlong ptr, jstring themeId) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cThemeId = env->GetStringUTFChars(themeId, nullptr);
  auto result = dotlottie_set_theme(player, cThemeId);
  env->ReleaseStringUTFChars(themeId, cThemeId);
  return static_cast<jint>(result);
}

jint nativeResetTheme(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(dotlottie_reset_theme(player));
}

jint nativeSetThemeData(JNIEnv *env, jclass, jlong ptr, jstring themeData) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cThemeData = env->GetStringUTFChars(themeData, nullptr);
  auto result = dotlottie_set_theme_data(player, cThemeData);
  env->ReleaseStringUTFChars(themeData, cThemeData);
  return static_cast<jint>(result);
}

jstring nativeActiveThemeId(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return readJString(
      env,
      [&](char *buf, uintptr_t cap, uintptr_t *size) {
        return dotlottie_get_theme_id(player, buf, cap, size);
      },
      "");
}

jstring nativeActiveAnimationId(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return readJString(
      env,
      [&](char *buf, uintptr_t cap, uintptr_t *size) {
        return dotlottie_get_animation_id(player, buf, cap, size);
      },
      "");
}

// ==================== Slots ====================

jint nativeSetSlotsStr(JNIEnv *env, jclass, jlong ptr, jstring slotsJson) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cJson = env->GetStringUTFChars(slotsJson, nullptr);
  auto result = dotlottie_set_slots_str(player, cJson);
  env->ReleaseStringUTFChars(slotsJson, cJson);
  return static_cast<jint>(result);
}

jint nativeClearSlots(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(dotlottie_clear_slots(player));
}

jint nativeClearSlot(JNIEnv *env, jclass, jlong ptr, jstring slotId) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cSlotId = env->GetStringUTFChars(slotId, nullptr);
  auto result = dotlottie_clear_slot(player, cSlotId);
  env->ReleaseStringUTFChars(slotId, cSlotId);
  return static_cast<jint>(result);
}

jint nativeSetColorSlot(JNIEnv *env, jclass, jlong ptr, jstring slotId,
                        jfloat r, jfloat g, jfloat b) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cSlotId = env->GetStringUTFChars(slotId, nullptr);
  auto result = dotlottie_set_color_slot(player, cSlotId, r, g, b);
  env->ReleaseStringUTFChars(slotId, cSlotId);
  return static_cast<jint>(result);
}

jint nativeSetScalarSlot(JNIEnv *env, jclass, jlong ptr, jstring slotId,
                         jfloat value) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cSlotId = env->GetStringUTFChars(slotId, nullptr);
  auto result = dotlottie_set_scalar_slot(player, cSlotId, value);
  env->ReleaseStringUTFChars(slotId, cSlotId);
  return static_cast<jint>(result);
}

jint nativeSetTextSlot(JNIEnv *env, jclass, jlong ptr, jstring slotId,
                       jstring text) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cSlotId = env->GetStringUTFChars(slotId, nullptr);
  const char *cText = env->GetStringUTFChars(text, nullptr);
  auto result = dotlottie_set_text_slot(player, cSlotId, cText);
  env->ReleaseStringUTFChars(slotId, cSlotId);
  env->ReleaseStringUTFChars(text, cText);
  return static_cast<jint>(result);
}

jstring nativeGetSlotStr(JNIEnv *env, jclass, jlong ptr, jstring slotId) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cSlotId = env->GetStringUTFChars(slotId, nullptr);
  jstring result = readJString(
      env,
      [&](char *buf, uintptr_t cap, uintptr_t *size) {
        return dotlottie_get_slot_str(player, cSlotId, buf, cap, size);
      },
      "");
  env->ReleaseStringUTFChars(slotId, cSlotId);
  return result;
}

jint nativeSetVectorSlot(JNIEnv *env, jclass, jlong ptr, jstring slotId,
                         jfloat x, jfloat y) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cSlotId = env->GetStringUTFChars(slotId, nullptr);
  auto result = dotlottie_set_vector_slot(player, cSlotId, x, y);
  env->ReleaseStringUTFChars(slotId, cSlotId);
  return static_cast<jint>(result);
}

jint nativeSetPositionSlot(JNIEnv *env, jclass, jlong ptr, jstring slotId,
                           jfloat x, jfloat y) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cSlotId = env->GetStringUTFChars(slotId, nullptr);
  auto result = dotlottie_set_position_slot(player, cSlotId, x, y);
  env->ReleaseStringUTFChars(slotId, cSlotId);
  return static_cast<jint>(result);
}

jint nativeSetImageSlotSrc(JNIEnv *env, jclass, jlong ptr, jstring slotId,
                           jstring src) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cSlotId = env->GetStringUTFChars(slotId, nullptr);
  const char *cSrc = env->GetStringUTFChars(src, nullptr);
  auto result = dotlottie_set_image_slot_src(player, cSlotId, cSrc);
  env->ReleaseStringUTFChars(slotId, cSlotId);
  env->ReleaseStringUTFChars(src, cSrc);
  return static_cast<jint>(result);
}

jobjectArray nativeGetSlotIds(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  jclass stringClass = env->FindClass("java/lang/String");
  uint32_t count = 0;
  if (dotlottie_get_slot_ids_count(player, &count) !=
      dotlottieDotLottieResult::Success) {
    count = 0;
  }
  jobjectArray ids =
      env->NewObjectArray(static_cast<jsize>(count), stringClass, nullptr);
  if (!ids) {
    return nullptr;
  }
  for (uint32_t i = 0; i < count; i++) {
    jstring id = readJString(
        env,
        [&](char *buf, uintptr_t cap, uintptr_t *size) {
          return dotlottie_get_slot_id(player, i, buf, cap, size);
        },
        nullptr);
    if (id) {
      env->SetObjectArrayElement(ids, static_cast<jsize>(i), id);
      env->DeleteLocalRef(id);
    }
  }
  return ids;
}

// Returns the slot type name, or null when the slot does not exist.
jstring nativeGetSlotType(JNIEnv *env, jclass, jlong ptr, jstring slotId) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cSlotId = env->GetStringUTFChars(slotId, nullptr);
  std::string type;
  bool found = readString(
      [&](char *buf, uintptr_t cap, uintptr_t *size) {
        return dotlottie_get_slot_type(player, cSlotId, buf, cap, size);
      },
      type);
  env->ReleaseStringUTFChars(slotId, cSlotId);
  return found && !type.empty() ? env->NewStringUTF(type.c_str()) : nullptr;
}

jstring nativeGetSlotsStr(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return readJString(
      env,
      [&](char *buf, uintptr_t cap, uintptr_t *size) {
        return dotlottie_get_slots_str(player, buf, cap, size);
      },
      "{}");
}

jint nativeSetSlotStr(JNIEnv *env, jclass, jlong ptr, jstring slotId,
                      jstring json) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cSlotId = env->GetStringUTFChars(slotId, nullptr);
  const char *cJson = env->GetStringUTFChars(json, nullptr);
  auto result = dotlottie_set_slot_str(player, cSlotId, cJson);
  env->ReleaseStringUTFChars(slotId, cSlotId);
  env->ReleaseStringUTFChars(json, cJson);
  return static_cast<jint>(result);
}

jint nativeResetSlot(JNIEnv *env, jclass, jlong ptr, jstring slotId) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const char *cSlotId = env->GetStringUTFChars(slotId, nullptr);
  auto result = dotlottie_reset_slot(player, cSlotId);
  env->ReleaseStringUTFChars(slotId, cSlotId);
  return static_cast<jint>(result);
}

jint nativeResetSlots(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(dotlottie_reset_slots(player));
}

// vertices / inTangents / outTangents are interleaved [x0, y0, x1, y1, ...].
// A null tangent array means zero tangents (straight segments).
jint nativeSetBezierPathSlot(JNIEnv *env, jclass, jlong ptr, jstring slotId,
                             jfloatArray vertices, jfloatArray inTangents,
                             jfloatArray outTangents, jboolean closed) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  const jsize len = env->GetArrayLength(vertices);
  const auto invalid =
      static_cast<jint>(dotlottieDotLottieResult::InvalidParameter);
  if (len == 0 || len % 2 != 0 ||
      (inTangents && env->GetArrayLength(inTangents) != len) ||
      (outTangents && env->GetArrayLength(outTangents) != len)) {
    return invalid;
  }
  const char *cSlotId = env->GetStringUTFChars(slotId, nullptr);
  jfloat *cVertices = env->GetFloatArrayElements(vertices, nullptr);
  jfloat *cIn =
      inTangents ? env->GetFloatArrayElements(inTangents, nullptr) : nullptr;
  jfloat *cOut =
      outTangents ? env->GetFloatArrayElements(outTangents, nullptr) : nullptr;
  auto result = dotlottie_set_bezier_path_slot(
      player, cSlotId, cVertices, cIn, cOut, static_cast<uintptr_t>(len / 2),
      closed == JNI_TRUE);
  if (cOut) env->ReleaseFloatArrayElements(outTangents, cOut, JNI_ABORT);
  if (cIn) env->ReleaseFloatArrayElements(inTangents, cIn, JNI_ABORT);
  env->ReleaseFloatArrayElements(vertices, cVertices, JNI_ABORT);
  env->ReleaseStringUTFChars(slotId, cSlotId);
  return static_cast<jint>(result);
}

// ==================== Asset Resolver ====================

struct AssetResolverContext {
  JavaVM *vm;
  jobject resolver;  // global ref to a com.dotlottie.dlplayer.AssetResolver
  jmethodID resolve; // ByteArray? resolve(String)
};

// Called by the player, on whichever thread loads or renders, for an asset it
// cannot resolve itself. Hands back a malloc'd copy that the finalizer frees.
static bool assetResolverTrampoline(const char *src, const uint8_t **outData,
                                    uintptr_t *outSize, void *userData) {
  auto *ctx = static_cast<AssetResolverContext *>(userData);
  JNIEnv *env = nullptr;
  bool attached = false;
  jint status = ctx->vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6);
  if (status == JNI_EDETACHED) {
    if (ctx->vm->AttachCurrentThread(&env, nullptr) != JNI_OK) {
      return false;
    }
    attached = true;
  } else if (status != JNI_OK) {
    return false;
  }

  bool resolved = false;
  jstring jSrc = env->NewStringUTF(src);
  if (jSrc) {
    auto bytes = static_cast<jbyteArray>(
        env->CallObjectMethod(ctx->resolver, ctx->resolve, jSrc));
    if (env->ExceptionCheck()) {
      LOGE("AssetResolver threw while resolving \"%s\"", src);
      env->ExceptionDescribe();
      env->ExceptionClear();
    } else if (bytes) {
      jsize len = env->GetArrayLength(bytes);
      auto *buf = len > 0 ? static_cast<uint8_t *>(malloc(len)) : nullptr;
      if (buf) {
        env->GetByteArrayRegion(bytes, 0, len, reinterpret_cast<jbyte *>(buf));
        *outData = buf;
        *outSize = static_cast<uintptr_t>(len);
        resolved = true;
      }
      env->DeleteLocalRef(bytes);
    }
    env->DeleteLocalRef(jSrc);
  } else if (env->ExceptionCheck()) {
    env->ExceptionClear();
  }

  if (attached) {
    ctx->vm->DetachCurrentThread();
  }
  return resolved;
}

static void assetResolverFinalizer(const uint8_t *data, uintptr_t, void *) {
  free(const_cast<uint8_t *>(data));
}

// Installs `resolver` (or clears it when null) and returns a handle to its
// native context, 0 when cleared or on failure. The player may keep calling a
// replaced resolver until the next load, so the handle must only be passed to
// nativeReleaseAssetResolver after the player is destroyed.
jlong nativeSetAssetResolver(JNIEnv *env, jclass, jlong ptr, jobject resolver) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  if (resolver == nullptr) {
    dotlottie_set_asset_resolver(player, nullptr, nullptr, nullptr);
    return 0;
  }
  JavaVM *vm = nullptr;
  if (env->GetJavaVM(&vm) != JNI_OK || vm == nullptr) {
    LOGE("nativeSetAssetResolver: GetJavaVM failed");
    return 0;
  }
  jclass resolverClass = env->GetObjectClass(resolver);
  jmethodID resolve =
      env->GetMethodID(resolverClass, "resolve", "(Ljava/lang/String;)[B");
  env->DeleteLocalRef(resolverClass);
  if (resolve == nullptr) {
    env->ExceptionClear();
    LOGE("nativeSetAssetResolver: resolve(String) not found");
    return 0;
  }
  jobject globalResolver = env->NewGlobalRef(resolver);
  if (globalResolver == nullptr) {
    return 0;
  }
  auto *ctx = new AssetResolverContext{vm, globalResolver, resolve};
  auto result = dotlottie_set_asset_resolver(player, assetResolverTrampoline,
                                             assetResolverFinalizer, ctx);
  if (result != dotlottieDotLottieResult::Success) {
    env->DeleteGlobalRef(globalResolver);
    delete ctx;
    return 0;
  }
  return reinterpret_cast<jlong>(ctx);
}

void nativeReleaseAssetResolver(JNIEnv *env, jclass, jlong handle) {
  auto *ctx = reinterpret_cast<AssetResolverContext *>(handle);
  if (ctx == nullptr) return;
  env->DeleteGlobalRef(ctx->resolver);
  delete ctx;
}

// ==================== Viewport ====================

jint nativeSetViewport(JNIEnv *env, jclass, jlong ptr, jint x, jint y, jint w,
                       jint h) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  return static_cast<jint>(dotlottie_set_viewport(player, x, y, w, h));
}

// ==================== Poll Events ====================

jobject nativePollEvent(JNIEnv *env, jclass, jlong ptr) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(ptr);
  dotlottieDotLottiePlayerEvent event;

  int32_t result = dotlottie_poll_event(player, &event);
  if (result != 1) {
    return nullptr;
  }

  jintArray arr = env->NewIntArray(3);
  jint values[3];
  values[0] = static_cast<jint>(event.event_type);

  if (event.event_type == dotlottieDotLottiePlayerEventType::Frame ||
      event.event_type == dotlottieDotLottiePlayerEventType::Render) {
    union {
      float f;
      int32_t i;
    } conv;
    conv.f = event.data.frame_no;
    values[1] = conv.i;
    values[2] = 0;
  } else if (event.event_type == dotlottieDotLottiePlayerEventType::Loop) {
    values[1] = static_cast<jint>(event.data.loop_count);
    values[2] = 0;
  } else {
    values[1] = 0;
    values[2] = 0;
  }

  env->SetIntArrayRegion(arr, 0, 3, values);
  return arr;
}

// ==================== State Machine ====================

jlong nativeStateMachineLoad(JNIEnv *env, jclass, jlong playerPtr,
                             jstring stateMachineId) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(playerPtr);
  const char *cId = env->GetStringUTFChars(stateMachineId, nullptr);
  dotlottieDotLottieStateMachine *sm = dotlottie_state_machine_load(player, cId);
  env->ReleaseStringUTFChars(stateMachineId, cId);
  return reinterpret_cast<jlong>(sm);
}

jlong nativeStateMachineLoadData(JNIEnv *env, jclass, jlong playerPtr,
                                 jstring data) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(playerPtr);
  const char *cData = env->GetStringUTFChars(data, nullptr);
  dotlottieDotLottieStateMachine *sm =
      dotlottie_state_machine_load_data(player, cData);
  env->ReleaseStringUTFChars(data, cData);
  return reinterpret_cast<jlong>(sm);
}

void nativeStateMachineRelease(JNIEnv *env, jclass, jlong smPtr) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  if (sm != nullptr) {
    dotlottie_state_machine_release(sm);
  }
}

jint nativeStateMachineStart(JNIEnv *env, jclass, jlong smPtr,
                             jstring whitelist,
                             jboolean requireUserInteraction) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  const char *cWhitelist = nullptr;
  if (whitelist != nullptr) {
    cWhitelist = env->GetStringUTFChars(whitelist, nullptr);
  }
  auto result = dotlottie_state_machine_start(
      sm, cWhitelist, requireUserInteraction == JNI_TRUE);
  if (cWhitelist != nullptr) {
    env->ReleaseStringUTFChars(whitelist, cWhitelist);
  }
  return static_cast<jint>(result);
}

jint nativeStateMachineStop(JNIEnv *env, jclass, jlong smPtr) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  return static_cast<jint>(dotlottie_state_machine_stop(sm));
}

jboolean nativeStateMachineTick(JNIEnv *env, jclass, jlong smPtr,
                                jfloat dtMillis) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  bool rendered = false;
  dotlottie_state_machine_tick(sm, dtMillis, &rendered);
  return rendered ? JNI_TRUE : JNI_FALSE;
}

jint nativeStateMachineSetNumericInput(JNIEnv *env, jclass, jlong smPtr,
                                       jstring key, jfloat value) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  const char *cKey = env->GetStringUTFChars(key, nullptr);
  auto result = dotlottie_state_machine_set_numeric_input(sm, cKey, value);
  env->ReleaseStringUTFChars(key, cKey);
  return static_cast<jint>(result);
}

jint nativeStateMachineSetStringInput(JNIEnv *env, jclass, jlong smPtr,
                                      jstring key, jstring value) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  const char *cKey = env->GetStringUTFChars(key, nullptr);
  const char *cValue = env->GetStringUTFChars(value, nullptr);
  auto result = dotlottie_state_machine_set_string_input(sm, cKey, cValue);
  env->ReleaseStringUTFChars(key, cKey);
  env->ReleaseStringUTFChars(value, cValue);
  return static_cast<jint>(result);
}

jint nativeStateMachineSetBooleanInput(JNIEnv *env, jclass, jlong smPtr,
                                       jstring key, jboolean value) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  const char *cKey = env->GetStringUTFChars(key, nullptr);
  auto result =
      dotlottie_state_machine_set_boolean_input(sm, cKey, value == JNI_TRUE);
  env->ReleaseStringUTFChars(key, cKey);
  return static_cast<jint>(result);
}

jint nativeStateMachineSetSeed(JNIEnv *env, jclass, jlong smPtr, jlong seed) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  auto result =
      dotlottie_state_machine_set_seed(sm, static_cast<uint64_t>(seed));
  return static_cast<jint>(result);
}

jfloat nativeStateMachineGetNumericInput(JNIEnv *env, jclass, jlong smPtr,
                                         jstring key) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  const char *cKey = env->GetStringUTFChars(key, nullptr);
  float result = 0.0f;
  dotlottie_state_machine_get_numeric_input(sm, cKey, &result);
  env->ReleaseStringUTFChars(key, cKey);
  return result;
}

jstring nativeStateMachineGetStringInput(JNIEnv *env, jclass, jlong smPtr,
                                         jstring key) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  const char *cKey = env->GetStringUTFChars(key, nullptr);
  jstring result = readJString(
      env,
      [&](char *buf, uintptr_t cap, uintptr_t *size) {
        return dotlottie_state_machine_get_string_input(sm, cKey, buf, cap,
                                                        size);
      },
      "");
  env->ReleaseStringUTFChars(key, cKey);
  return result;
}

jboolean nativeStateMachineGetBooleanInput(JNIEnv *env, jclass, jlong smPtr,
                                           jstring key) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  const char *cKey = env->GetStringUTFChars(key, nullptr);
  bool result = false;
  dotlottie_state_machine_get_boolean_input(sm, cKey, &result);
  env->ReleaseStringUTFChars(key, cKey);
  return result ? JNI_TRUE : JNI_FALSE;
}

jstring nativeStateMachineCurrentState(JNIEnv *env, jclass, jlong smPtr) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  return readJString(
      env,
      [&](char *buf, uintptr_t cap, uintptr_t *size) {
        return dotlottie_state_machine_get_current_state(sm, buf, cap, size);
      },
      "");
}

jstring nativeStateMachineStatus(JNIEnv *env, jclass, jlong smPtr) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  return readJString(
      env,
      [&](char *buf, uintptr_t cap, uintptr_t *size) {
        return dotlottie_state_machine_get_status(sm, buf, cap, size);
      },
      "");
}

jint nativeStateMachineFireEvent(JNIEnv *env, jclass, jlong smPtr,
                                 jstring eventName) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  const char *cName = env->GetStringUTFChars(eventName, nullptr);
  auto result = dotlottie_state_machine_fire_event(sm, cName);
  env->ReleaseStringUTFChars(eventName, cName);
  return static_cast<jint>(result);
}

jint nativeStateMachinePostEvent(JNIEnv *env, jclass, jlong smPtr,
                                 jint eventTag, jfloat x, jfloat y) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  dotlottiePlayerEvent event;
  event.tag = static_cast<dotlottiePlayerEvent_Tag>(eventTag);

  switch (event.tag) {
  case dotlottiePlayerEvent_Tag::PointerDown:
    event.pointer_down.x = x;
    event.pointer_down.y = y;
    break;
  case dotlottiePlayerEvent_Tag::PointerUp:
    event.pointer_up.x = x;
    event.pointer_up.y = y;
    break;
  case dotlottiePlayerEvent_Tag::PointerMove:
    event.pointer_move.x = x;
    event.pointer_move.y = y;
    break;
  case dotlottiePlayerEvent_Tag::PointerEnter:
    event.pointer_enter.x = x;
    event.pointer_enter.y = y;
    break;
  case dotlottiePlayerEvent_Tag::PointerExit:
    event.pointer_exit.x = x;
    event.pointer_exit.y = y;
    break;
  case dotlottiePlayerEvent_Tag::Click:
    event.click.x = x;
    event.click.y = y;
    break;
  default:
    break;
  }

  return static_cast<jint>(dotlottie_state_machine_post_event(sm, &event));
}

jint nativeStateMachineFrameworkSetup(JNIEnv *env, jclass, jlong smPtr) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  uint16_t result = 0;
  dotlottie_state_machine_get_framework_setup(sm, &result);
  return static_cast<jint>(result);
}

// Poll state machine events — pointer-based data union
jobject nativeStateMachinePollEvent(JNIEnv *env, jclass, jlong smPtr) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  dotlottieStateMachineEvent event;

  int32_t result = dotlottie_state_machine_poll_event(sm, &event);
  if (result != 1) {
    return nullptr;
  }

  jclass stringClass = env->FindClass("java/lang/String");
  jobjectArray arr = env->NewObjectArray(8, stringClass, nullptr);

  // Set event type
  char eventTypeStr[16];
  snprintf(eventTypeStr, sizeof(eventTypeStr), "%d",
           static_cast<int>(event.event_type));
  env->SetObjectArrayElement(arr, 0, env->NewStringUTF(eventTypeStr));

  switch (event.event_type) {
  case dotlottieStateMachineEventType::StateMachineTransition:
    if (event.data.transition.previous_state) {
      env->SetObjectArrayElement(
          arr, 1, env->NewStringUTF(event.data.transition.previous_state));
    }
    if (event.data.transition.new_state) {
      env->SetObjectArrayElement(
          arr, 2, env->NewStringUTF(event.data.transition.new_state));
    }
    break;
  case dotlottieStateMachineEventType::StateMachineStateEntered:
  case dotlottieStateMachineEventType::StateMachineStateExit:
    if (event.data.state.state) {
      env->SetObjectArrayElement(arr, 1,
                                 env->NewStringUTF(event.data.state.state));
    }
    break;
  case dotlottieStateMachineEventType::StateMachineCustomEvent:
  case dotlottieStateMachineEventType::StateMachineError:
    if (event.data.message.message) {
      env->SetObjectArrayElement(
          arr, 1, env->NewStringUTF(event.data.message.message));
    }
    break;
  case dotlottieStateMachineEventType::StateMachineStringInputChange:
    if (event.data.string_input.name) {
      env->SetObjectArrayElement(
          arr, 1, env->NewStringUTF(event.data.string_input.name));
    }
    if (event.data.string_input.old_value) {
      env->SetObjectArrayElement(
          arr, 2, env->NewStringUTF(event.data.string_input.old_value));
    }
    if (event.data.string_input.new_value) {
      env->SetObjectArrayElement(
          arr, 3, env->NewStringUTF(event.data.string_input.new_value));
    }
    break;
  case dotlottieStateMachineEventType::StateMachineNumericInputChange: {
    if (event.data.numeric_input.name) {
      env->SetObjectArrayElement(
          arr, 1, env->NewStringUTF(event.data.numeric_input.name));
    }
    char oldVal[32], newVal[32];
    snprintf(oldVal, sizeof(oldVal), "%f", event.data.numeric_input.old_value);
    snprintf(newVal, sizeof(newVal), "%f", event.data.numeric_input.new_value);
    env->SetObjectArrayElement(arr, 4, env->NewStringUTF(oldVal));
    env->SetObjectArrayElement(arr, 5, env->NewStringUTF(newVal));
    break;
  }
  case dotlottieStateMachineEventType::StateMachineBooleanInputChange: {
    if (event.data.boolean_input.name) {
      env->SetObjectArrayElement(
          arr, 1, env->NewStringUTF(event.data.boolean_input.name));
    }
    env->SetObjectArrayElement(
        arr, 6,
        env->NewStringUTF(event.data.boolean_input.old_value ? "true"
                                                             : "false"));
    env->SetObjectArrayElement(
        arr, 7,
        env->NewStringUTF(event.data.boolean_input.new_value ? "true"
                                                             : "false"));
    break;
  }
  case dotlottieStateMachineEventType::StateMachineInputFired:
    if (event.data.input_fired.name) {
      env->SetObjectArrayElement(
          arr, 1, env->NewStringUTF(event.data.input_fired.name));
    }
    break;
  default:
    break;
  }

  return arr;
}

jstring nativeStateMachinePollInternalEvent(JNIEnv *env, jclass, jlong smPtr) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  dotlottieStateMachineInternalEvent event;

  int32_t result = dotlottie_state_machine_poll_internal_event(sm, &event);
  if (result != 1) {
    return nullptr;
  }

  if (event.message != nullptr) {
    return env->NewStringUTF(event.message);
  }
  return nullptr;
}

jstring nativeGetStateMachine(JNIEnv *env, jclass, jlong playerPtr,
                              jstring id) {
  auto *player = reinterpret_cast<dotlottiePlayer *>(playerPtr);
  const char *cId = env->GetStringUTFChars(id, nullptr);
  jstring result = readJString(
      env,
      [&](char *buf, uintptr_t cap, uintptr_t *size) {
        return dotlottie_get_state_machine(player, cId, buf, cap, size);
      },
      nullptr);
  env->ReleaseStringUTFChars(id, cId);
  return result;
}

// ==================== Bitmap Pixel Access ====================

jlong nativeLockBitmapPixels(JNIEnv *env, jclass, jobject bitmap) {
  void *pixels = nullptr;
  int ret = AndroidBitmap_lockPixels(env, bitmap, &pixels);
  if (ret != ANDROID_BITMAP_RESULT_SUCCESS || pixels == nullptr) {
    return 0;
  }
  return reinterpret_cast<jlong>(pixels);
}

void nativeUnlockBitmapPixels(JNIEnv *env, jclass, jobject bitmap) {
  AndroidBitmap_unlockPixels(env, bitmap);
}

void nativeFlushBitmapPixels(JNIEnv *env, jclass, jobject bitmap) {
  // Unlock bumps Bitmap generation ID (notifyPixelsChanged), then re-lock
  // keeps the pixel pointer valid for the next render — single JNI crossing.
  AndroidBitmap_unlockPixels(env, bitmap);
  AndroidBitmap_lockPixels(env, bitmap, nullptr);
}

void nativeCopyBufferToBitmap(JNIEnv *env, jclass, jlong bufferPtr,
                              jobject bitmap, jint sizeBytes) {
  if (bufferPtr == 0) return;
  void *pixels = nullptr;
  int ret = AndroidBitmap_lockPixels(env, bitmap, &pixels);
  if (ret == ANDROID_BITMAP_RESULT_SUCCESS && pixels != nullptr) {
    memcpy(pixels, reinterpret_cast<void *>(bufferPtr), sizeBytes);
    // unlockPixels calls notifyPixelsChanged() internally, which bumps the
    // Bitmap generation ID so the GPU re-uploads the texture.
    AndroidBitmap_unlockPixels(env, bitmap);
  }
}

// ==================== Pointer Helper ====================

jobject nativeGetByteBuffer(JNIEnv *env, jclass, jlong address, jint length) {
  if (address == 0) {
    return nullptr;
  }
  return env->NewDirectByteBuffer(reinterpret_cast<void *>(address), length);
}

// ==================== HardwareBuffer FBO (API 26+) ====================

// Function pointer types for runtime-resolved APIs
typedef AHardwareBuffer *(*PFN_AHardwareBuffer_fromHardwareBuffer)(
    JNIEnv *, jobject);
typedef EGLClientBuffer (*PFN_eglGetNativeClientBufferANDROID)(
    const AHardwareBuffer *);
typedef EGLImageKHR (*PFN_eglCreateImageKHR)(EGLDisplay, EGLContext, EGLenum,
                                              EGLClientBuffer,
                                              const EGLint *);
typedef EGLBoolean (*PFN_eglDestroyImageKHR)(EGLDisplay, EGLImageKHR);
typedef void (*PFN_glEGLImageTargetTexture2DOES)(GLenum, GLeglImageOES);
typedef void (*PFN_AHardwareBuffer_release)(AHardwareBuffer *);

jintArray nativeCreateFboFromHardwareBuffer(JNIEnv *env, jclass,
                                            jobject hwBuffer) {
  // Resolve AHardwareBuffer_fromHardwareBuffer via dlsym
  static auto fromHwBuffer =
      (PFN_AHardwareBuffer_fromHardwareBuffer)dlsym(
          RTLD_DEFAULT, "AHardwareBuffer_fromHardwareBuffer");
  static auto releaseHwBuffer =
      (PFN_AHardwareBuffer_release)dlsym(
          RTLD_DEFAULT, "AHardwareBuffer_release");
  if (!fromHwBuffer) {
    LOGE("dlsym AHardwareBuffer_fromHardwareBuffer failed");
    return nullptr;
  }

  // Resolve EGL/GL extension functions
  static auto getNativeClientBuffer =
      (PFN_eglGetNativeClientBufferANDROID)eglGetProcAddress(
          "eglGetNativeClientBufferANDROID");
  static auto createImageKHR =
      (PFN_eglCreateImageKHR)eglGetProcAddress("eglCreateImageKHR");
  static auto destroyImageKHR =
      (PFN_eglDestroyImageKHR)eglGetProcAddress("eglDestroyImageKHR");
  static auto imageTargetTexture2D =
      (PFN_glEGLImageTargetTexture2DOES)eglGetProcAddress(
          "glEGLImageTargetTexture2DOES");

  if (!getNativeClientBuffer || !createImageKHR || !imageTargetTexture2D) {
    LOGE("Failed to resolve EGL/GL extension functions for HardwareBuffer FBO");
    return nullptr;
  }

  AHardwareBuffer *nativeBuffer = fromHwBuffer(env, hwBuffer);
  if (!nativeBuffer) {
    LOGE("AHardwareBuffer_fromHardwareBuffer returned null");
    return nullptr;
  }

  EGLClientBuffer clientBuffer = getNativeClientBuffer(nativeBuffer);
  if (!clientBuffer) {
    LOGE("eglGetNativeClientBufferANDROID returned null");
    if (releaseHwBuffer) releaseHwBuffer(nativeBuffer);
    return nullptr;
  }

  EGLDisplay display = eglGetCurrentDisplay();
  EGLint imageAttrs[] = {EGL_IMAGE_PRESERVED_KHR, EGL_TRUE, EGL_NONE};
  EGLImageKHR eglImage =
      createImageKHR(display, EGL_NO_CONTEXT,
                     EGL_NATIVE_BUFFER_ANDROID, clientBuffer, imageAttrs);
  if (eglImage == EGL_NO_IMAGE_KHR) {
    LOGE("eglCreateImageKHR failed");
    if (releaseHwBuffer) releaseHwBuffer(nativeBuffer);
    return nullptr;
  }

  // Create GL texture backed by the EGLImage
  GLuint texId = 0;
  glGenTextures(1, &texId);
  glBindTexture(GL_TEXTURE_2D, texId);
  imageTargetTexture2D(GL_TEXTURE_2D, (GLeglImageOES)eglImage);
  glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
  glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
  glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
  glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
  glBindTexture(GL_TEXTURE_2D, 0);

  // Create FBO and attach the texture
  GLuint fboId = 0;
  glGenFramebuffers(1, &fboId);
  glBindFramebuffer(GL_FRAMEBUFFER, fboId);
  glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D,
                         texId, 0);

  GLenum status = glCheckFramebufferStatus(GL_FRAMEBUFFER);
  glBindFramebuffer(GL_FRAMEBUFFER, 0);

  if (status != GL_FRAMEBUFFER_COMPLETE) {
    LOGE("Framebuffer not complete: 0x%x", status);
    glDeleteFramebuffers(1, &fboId);
    glDeleteTextures(1, &texId);
    if (destroyImageKHR) {
      destroyImageKHR(display, eglImage);
    }
    if (releaseHwBuffer) releaseHwBuffer(nativeBuffer);
    return nullptr;
  }

  // Return {fboId, textureId, eglImagePtrHigh, eglImagePtrLow} as int[4]
  // Pack the 64-bit eglImage pointer into two 32-bit ints
  jlong imgPtr = reinterpret_cast<jlong>(eglImage);
  jintArray result = env->NewIntArray(4);
  jint values[4] = {
      static_cast<jint>(fboId), static_cast<jint>(texId),
      static_cast<jint>((imgPtr >> 32) & 0xFFFFFFFF),
      static_cast<jint>(imgPtr & 0xFFFFFFFF)};
  env->SetIntArrayRegion(result, 0, 4, values);

  if (releaseHwBuffer) releaseHwBuffer(nativeBuffer);

  return result;
}

void nativeDestroyFboResources(JNIEnv *env, jclass, jint fboId, jint textureId,
                               jlong eglImagePtr) {
  GLuint fbo = static_cast<GLuint>(fboId);
  GLuint tex = static_cast<GLuint>(textureId);
  if (fbo != 0) glDeleteFramebuffers(1, &fbo);
  if (tex != 0) glDeleteTextures(1, &tex);

  if (eglImagePtr != 0) {
    static auto destroyImageKHR =
        (PFN_eglDestroyImageKHR)eglGetProcAddress("eglDestroyImageKHR");
    if (destroyImageKHR) {
      EGLDisplay display = eglGetCurrentDisplay();
      destroyImageKHR(display, reinterpret_cast<EGLImageKHR>(eglImagePtr));
    }
  }
}

void nativeGlFinish(JNIEnv *env, jclass) { glFinish(); }

jint nativeStateMachineResetInput(JNIEnv *env, jclass, jlong smPtr,
                                  jstring key) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  const char *cKey = env->GetStringUTFChars(key, nullptr);
  auto result = dotlottie_state_machine_reset_input(sm, cKey);
  env->ReleaseStringUTFChars(key, cKey);
  return static_cast<jint>(result);
}

// Returns a flat String[] { name0, type0, name1, type1, ... }.
jobjectArray nativeStateMachineGetInputs(JNIEnv *env, jclass, jlong smPtr) {
  auto *sm = reinterpret_cast<dotlottieDotLottieStateMachine *>(smPtr);
  jclass stringClass = env->FindClass("java/lang/String");
  uint32_t count = 0;
  if (dotlottie_state_machine_get_inputs_count(sm, &count) !=
      dotlottieDotLottieResult::Success) {
    count = 0;
  }
  jobjectArray inputs =
      env->NewObjectArray(static_cast<jsize>(count) * 2, stringClass, nullptr);
  if (!inputs) {
    return nullptr;
  }
  for (uint32_t i = 0; i < count; i++) {
    for (int field = 0; field < 2; field++) {
      auto read = field == 0 ? dotlottie_state_machine_get_input_name
                             : dotlottie_state_machine_get_input_type;
      jstring value = readJString(
          env,
          [&](char *buf, uintptr_t cap, uintptr_t *size) {
            return read(sm, i, buf, cap, size);
          },
          nullptr);
      if (value) {
        env->SetObjectArrayElement(inputs, static_cast<jsize>(i) * 2 + field,
                                   value);
        env->DeleteLocalRef(value);
      }
    }
  }
  return inputs;
}

// ==================== Android Init ====================

// Hands the JavaVM + Application Context to the Rust runtime.
// Looked up at runtime (rather than linked at build time) because the symbol
// is feature-gated in the Rust crate and may be absent from the shipped .so —
// in that case this is a no-op.
typedef void (*PFN_dotlottie_init_android)(void *, void *);

void nativeInitAndroid(JNIEnv *env, jclass, jobject ctx) {
  if (ctx == nullptr) return;
  static auto init_android = (PFN_dotlottie_init_android)dlsym(
      RTLD_DEFAULT, "dotlottie_init_android");
  if (!init_android) {
    LOGI("nativeInitAndroid: dotlottie_init_android not present in libdotlottie_player.so — audio init skipped");
    return;
  }
  JavaVM *vm = nullptr;
  if (env->GetJavaVM(&vm) != JNI_OK || vm == nullptr) {
    LOGE("nativeInitAndroid: GetJavaVM failed");
    return;
  }
  jobject globalCtx = env->NewGlobalRef(ctx);
  if (globalCtx == nullptr) {
    LOGE("nativeInitAndroid: NewGlobalRef(ctx) failed");
    return;
  }
  init_android(reinterpret_cast<void *>(vm),
               reinterpret_cast<void *>(globalCtx));
}

// ==================== JNI Method Tables ====================

jint nativeSetAutoplayScripts(JNIEnv *env, jclass, jlong ptr,
                              jboolean autoplay) {
  return static_cast<jint>(dotlottie_set_autoplay_scripts(
      reinterpret_cast<DotLottiePlayer *>(ptr), autoplay));
}

jint nativeLoadScript(JNIEnv *env, jclass, jlong ptr, jbyteArray id) {
  return static_cast<jint>(
      dotlottie_load_script(reinterpret_cast<DotLottiePlayer *>(ptr),
                            readBytes(env, id).c_str()));
}

jint nativeUnloadScript(JNIEnv *env, jclass, jlong ptr) {
  return static_cast<jint>(
      dotlottie_unload_script(reinterpret_cast<DotLottiePlayer *>(ptr)));
}

jboolean nativeIsScriptRunning(JNIEnv *env, jclass, jlong ptr) {
  return dotlottie_is_script_running(reinterpret_cast<DotLottiePlayer *>(ptr));
}

jbyteArray nativeGetScriptError(JNIEnv *env, jclass, jlong ptr) {
  std::string why;
  bool isThere = readString(
      [&](char *buffer, uintptr_t capacity, uintptr_t *size) {
        return dotlottie_get_script_error(
            reinterpret_cast<DotLottiePlayer *>(ptr), buffer, capacity, size);
      },
      why);
  return isThere ? newBytes(env, why.data(), why.size()) : nullptr;
}

jint nativeGetScriptErrorCode(JNIEnv *env, jclass, jlong ptr) {
  return static_cast<jint>(
      dotlottie_get_script_error_code(reinterpret_cast<DotLottiePlayer *>(ptr)));
}

jint nativeSetScriptLimit(JNIEnv *env, jclass, jlong ptr, jint units) {
  return static_cast<jint>(
      dotlottie_set_script_limit(reinterpret_cast<DotLottiePlayer *>(ptr),
                                 static_cast<uint32_t>(units)));
}

jbyteArray nativePollScriptLog(JNIEnv *env, jclass, jlong ptr) {
  const char *line = nullptr;
  if (dotlottie_poll_script_log(reinterpret_cast<DotLottiePlayer *>(ptr),
                                &line) != 1) {
    return nullptr;
  }
  return newBytes(env, line, strlen(line));
}

jint nativeScriptDeviceEvent(JNIEnv *env, jclass, jlong ptr, jint kind,
                             jint modifiers, jint pointer, jint code, jfloat x,
                             jfloat y, jfloat dx, jfloat dy, jfloat pressure,
                             jfloat age) {
  dotlottieDotLottieInputEvent event = {};
  event.kind = static_cast<uint8_t>(kind);
  event.modifiers = static_cast<uint8_t>(modifiers);
  event.pointer = static_cast<uint16_t>(pointer);
  event.code = static_cast<uint32_t>(code);
  event.x = x;
  event.y = y;
  event.dx = dx;
  event.dy = dy;
  event.pressure = pressure;
  event.age = age;
  return static_cast<jint>(dotlottie_script_device_event(
      reinterpret_cast<DotLottiePlayer *>(ptr), &event, 1));
}

jint nativeSetScriptInput(JNIEnv *env, jclass, jlong ptr, jbyteArray id,
                          jint kind, jint bits, jbyteArray text,
                          jfloatArray numbers) {
  dotlottieDotLottieScriptInput input = {};
  input.kind = static_cast<uint32_t>(kind);
  std::string characters;
  jfloat *list = nullptr;
  switch (kind) {
  case dotlottieDotLottieScriptInputKind_Number:
    memcpy(&input.data.number, &bits, sizeof(bits));
    break;
  case dotlottieDotLottieScriptInputKind_Boolean:
    input.data.boolean = bits != 0;
    break;
  case dotlottieDotLottieScriptInputKind_Color:
    input.data.color = static_cast<uint32_t>(bits);
    break;
  case dotlottieDotLottieScriptInputKind_Choice:
    input.data.choice = static_cast<uint32_t>(bits);
    break;
  case dotlottieDotLottieScriptInputKind_Trigger:
    input.data.trigger = static_cast<uint32_t>(bits);
    break;
  case dotlottieDotLottieScriptInputKind_Text:
    characters = readBytes(env, text);
    input.data.text.data = characters.data();
    input.data.text.len = characters.size();
    break;
  case dotlottieDotLottieScriptInputKind_Numbers:
    list = env->GetFloatArrayElements(numbers, nullptr);
    if (list == nullptr) {
      return static_cast<jint>(dotlottieDotLottieResult::Error);
    }
    input.data.numbers.data = list;
    input.data.numbers.len = static_cast<size_t>(env->GetArrayLength(numbers));
    break;
  }
  jint result = static_cast<jint>(
      dotlottie_set_script_input(reinterpret_cast<DotLottiePlayer *>(ptr),
                                 readBytes(env, id).c_str(), &input));
  if (list != nullptr) {
    env->ReleaseFloatArrayElements(numbers, list, JNI_ABORT);
  }
  return result;
}

static void writeScriptInput(JNIEnv *env,
                             const dotlottieDotLottieScriptInput &input,
                             jintArray scalar, jobjectArray parts) {
  jint bits = 0;
  switch (input.kind) {
  case dotlottieDotLottieScriptInputKind_Number:
    memcpy(&bits, &input.data.number, sizeof(bits));
    break;
  case dotlottieDotLottieScriptInputKind_Boolean:
    bits = input.data.boolean ? 1 : 0;
    break;
  case dotlottieDotLottieScriptInputKind_Color:
    bits = static_cast<jint>(input.data.color);
    break;
  case dotlottieDotLottieScriptInputKind_Choice:
    bits = static_cast<jint>(input.data.choice);
    break;
  case dotlottieDotLottieScriptInputKind_Trigger:
    bits = static_cast<jint>(input.data.trigger);
    break;
  case dotlottieDotLottieScriptInputKind_Text:
    env->SetObjectArrayElement(
        parts, 1, newBytes(env, input.data.text.data, input.data.text.len));
    break;
  case dotlottieDotLottieScriptInputKind_Numbers: {
    jsize len = static_cast<jsize>(input.data.numbers.len);
    jfloatArray list = env->NewFloatArray(len);
    if (list != nullptr && len > 0) {
      env->SetFloatArrayRegion(list, 0, len, input.data.numbers.data);
    }
    env->SetObjectArrayElement(parts, 1, list);
    break;
  }
  }
  const jint both[2] = {static_cast<jint>(input.kind), bits};
  env->SetIntArrayRegion(scalar, 0, 2, both);
}

jboolean nativeGetScriptInput(JNIEnv *env, jclass, jlong ptr, jbyteArray id,
                              jintArray scalar, jobjectArray parts) {
  dotlottieDotLottieScriptInput input = {};
  if (dotlottie_get_script_input(reinterpret_cast<DotLottiePlayer *>(ptr),
                                 readBytes(env, id).c_str(), &input) !=
      dotlottieDotLottieResult::Success) {
    return JNI_FALSE;
  }
  writeScriptInput(env, input, scalar, parts);
  return JNI_TRUE;
}

jboolean nativePollScriptInput(JNIEnv *env, jclass, jlong ptr, jintArray scalar,
                               jobjectArray parts) {
  const char *id = nullptr;
  dotlottieDotLottieScriptInput input = {};
  if (dotlottie_poll_script_input(reinterpret_cast<DotLottiePlayer *>(ptr), &id,
                                  &input) != 1) {
    return JNI_FALSE;
  }
  env->SetObjectArrayElement(parts, 0, newBytes(env, id, strlen(id)));
  writeScriptInput(env, input, scalar, parts);
  return JNI_TRUE;
}

static JNINativeMethod playerMethods[] = {
    {"nativeSetAutoplayScripts", "(JZ)I", (void *)nativeSetAutoplayScripts},
    {"nativeLoadScript", "(J[B)I", (void *)nativeLoadScript},
    {"nativeUnloadScript", "(J)I", (void *)nativeUnloadScript},
    {"nativeIsScriptRunning", "(J)Z", (void *)nativeIsScriptRunning},
    {"nativeGetScriptError", "(J)[B", (void *)nativeGetScriptError},
    {"nativeGetScriptErrorCode", "(J)I", (void *)nativeGetScriptErrorCode},
    {"nativeSetScriptLimit", "(JI)I", (void *)nativeSetScriptLimit},
    {"nativePollScriptLog", "(J)[B", (void *)nativePollScriptLog},
    {"nativeScriptDeviceEvent", "(JIIIIFFFFFF)I",
     (void *)nativeScriptDeviceEvent},
    {"nativeSetScriptInput", "(J[BII[B[F)I", (void *)nativeSetScriptInput},
    {"nativeGetScriptInput", "(J[B[I[Ljava/lang/Object;)Z",
     (void *)nativeGetScriptInput},
    {"nativePollScriptInput", "(J[I[Ljava/lang/Object;)Z",
     (void *)nativePollScriptInput},

    // Player lifecycle
    {"nativeSetThreads", "(I)I", (void *)nativeSetThreads},
    {"nativeNewPlayer", "()J", (void *)nativeNewPlayer},
    {"nativeNewPlayerWithConfig",
     "(IFZIZZIZFFLjava/lang/String;IFFLjava/lang/String;)J",
     (void *)nativeNewPlayerWithConfig},
    {"nativeApplyConfig",
     "(JIFZIZZIZFFLjava/lang/String;IFFLjava/lang/String;)I",
     (void *)nativeApplyConfig},
    {"nativeDestroy", "(J)I", (void *)nativeDestroy},

    // Loading
    {"nativeLoadAnimationData", "(JLjava/lang/String;)I",
     (void *)nativeLoadAnimationData},
    {"nativeLoadAnimationPath", "(JLjava/lang/String;)I",
     (void *)nativeLoadAnimationPath},
    {"nativeLoadAnimation", "(JLjava/lang/String;)I",
     (void *)nativeLoadAnimation},
    {"nativeLoadDotLottieData", "(J[B)I", (void *)nativeLoadDotLottieData},
    {"nativeLoadFont", "(Ljava/lang/String;[B)I", (void *)nativeLoadFont},
    {"nativeUnloadFont", "(Ljava/lang/String;)I", (void *)nativeUnloadFont},

    // Playback control
    {"nativePlay", "(J)I", (void *)nativePlay},
    {"nativePause", "(J)I", (void *)nativePause},
    {"nativeStop", "(J)I", (void *)nativeStop},
    {"nativeRender", "(J)I", (void *)nativeRender},
    {"nativeTick", "(JF)Z", (void *)nativeTick},
    {"nativeSetFrame", "(JF)I", (void *)nativeSetFrame},

    // State queries
    {"nativeIsLoaded", "(J)Z", (void *)nativeIsLoaded},
    {"nativeIsPlaying", "(J)Z", (void *)nativeIsPlaying},
    {"nativeIsPaused", "(J)Z", (void *)nativeIsPaused},
    {"nativeIsStopped", "(J)Z", (void *)nativeIsStopped},
    {"nativeIsComplete", "(J)Z", (void *)nativeIsComplete},

    // Getters
    {"nativeCurrentFrame", "(J)F", (void *)nativeCurrentFrame},
    {"nativeTotalFrames", "(J)F", (void *)nativeTotalFrames},
    {"nativeDuration", "(J)F", (void *)nativeDuration},
    {"nativeLoopCount", "(J)I", (void *)nativeLoopCount},
    {"nativeAnimationSize", "(J)[F", (void *)nativeAnimationSize},

    // Buffer management
    {"nativeAllocateBuffer", "(II)J", (void *)nativeAllocateBuffer},
    {"nativeFreeBuffer", "(J)V", (void *)nativeFreeBuffer},
    {"nativeSetSwTarget", "(JJIII)I", (void *)nativeSetSwTarget},
    {"nativeSetGlTarget", "(JJJJIII)I", (void *)nativeSetGlTarget},

    // Bitmap pixel access
    {"nativeLockBitmapPixels", "(Landroid/graphics/Bitmap;)J",
     (void *)nativeLockBitmapPixels},
    {"nativeUnlockBitmapPixels", "(Landroid/graphics/Bitmap;)V",
     (void *)nativeUnlockBitmapPixels},
    {"nativeFlushBitmapPixels", "(Landroid/graphics/Bitmap;)V",
     (void *)nativeFlushBitmapPixels},
    {"nativeCopyBufferToBitmap", "(JLandroid/graphics/Bitmap;I)V",
     (void *)nativeCopyBufferToBitmap},

    // Config setters
    {"nativeSetMode", "(JI)I", (void *)nativeSetMode},
    {"nativeSetSpeed", "(JF)I", (void *)nativeSetSpeed},
    {"nativeSetLoop", "(JZ)I", (void *)nativeSetLoop},
    {"nativeSetLoopCount", "(JI)I", (void *)nativeSetLoopCount},
    {"nativeSetAutoplay", "(JZ)I", (void *)nativeSetAutoplay},
    {"nativeSetUseFrameInterpolation", "(JZ)I",
     (void *)nativeSetUseFrameInterpolation},
    {"nativeSetBackgroundColor", "(JI)I", (void *)nativeSetBackgroundColor},
    {"nativeSetSegment", "(JFF)I", (void *)nativeSetSegment},
    {"nativeClearSegment", "(J)I", (void *)nativeClearSegment},
    {"nativeSetMarker", "(JLjava/lang/String;)I", (void *)nativeSetMarker},
    {"nativeSetLayout", "(JIFF)I", (void *)nativeSetLayout},

    // Config getters
    {"nativeGetMode", "(J)I", (void *)nativeGetMode},
    {"nativeGetSpeed", "(J)F", (void *)nativeGetSpeed},
    {"nativeSetAudioVolume", "(JF)I", (void *)nativeSetAudioVolume},
    {"nativeGetAudioVolume", "(J)F", (void *)nativeGetAudioVolume},
    {"nativeGetLoop", "(J)Z", (void *)nativeGetLoop},
    {"nativeGetLoopCount", "(J)I", (void *)nativeGetLoopCount},
    {"nativeGetAutoplay", "(J)Z", (void *)nativeGetAutoplay},
    {"nativeGetUseFrameInterpolation", "(J)Z",
     (void *)nativeGetUseFrameInterpolation},
    {"nativeGetBackgroundColor", "(J)I", (void *)nativeGetBackgroundColor},
    {"nativeGetSegment", "(J)[F", (void *)nativeGetSegment},
    {"nativeGetActiveMarker", "(J)Ljava/lang/String;",
     (void *)nativeGetActiveMarker},
    {"nativeGetLayout", "(J)[F", (void *)nativeGetLayout},

    // Manifest & markers
    {"nativeManifest", "(J)[B", (void *)nativeManifest},
    {"nativeMarkersCount", "(J)I", (void *)nativeMarkersCount},
    {"nativeMarker", "(JI)[Ljava/lang/String;", (void *)nativeMarker},

    // Theme
    {"nativeSetTheme", "(JLjava/lang/String;)I", (void *)nativeSetTheme},
    {"nativeResetTheme", "(J)I", (void *)nativeResetTheme},
    {"nativeSetThemeData", "(JLjava/lang/String;)I",
     (void *)nativeSetThemeData},
    {"nativeActiveThemeId", "(J)Ljava/lang/String;",
     (void *)nativeActiveThemeId},
    {"nativeActiveAnimationId", "(J)Ljava/lang/String;",
     (void *)nativeActiveAnimationId},

    // Slots
    {"nativeSetSlotsStr", "(JLjava/lang/String;)I", (void *)nativeSetSlotsStr},
    {"nativeClearSlots", "(J)I", (void *)nativeClearSlots},
    {"nativeClearSlot", "(JLjava/lang/String;)I", (void *)nativeClearSlot},
    {"nativeSetColorSlot", "(JLjava/lang/String;FFF)I",
     (void *)nativeSetColorSlot},
    {"nativeSetScalarSlot", "(JLjava/lang/String;F)I",
     (void *)nativeSetScalarSlot},
    {"nativeSetTextSlot", "(JLjava/lang/String;Ljava/lang/String;)I",
     (void *)nativeSetTextSlot},
    {"nativeSetVectorSlot", "(JLjava/lang/String;FF)I",
     (void *)nativeSetVectorSlot},
    {"nativeSetPositionSlot", "(JLjava/lang/String;FF)I",
     (void *)nativeSetPositionSlot},
    {"nativeSetImageSlotSrc",
     "(JLjava/lang/String;Ljava/lang/String;)I",
     (void *)nativeSetImageSlotSrc},
    {"nativeGetSlotStr", "(JLjava/lang/String;)Ljava/lang/String;",
     (void *)nativeGetSlotStr},
    {"nativeGetSlotIds", "(J)[Ljava/lang/String;", (void *)nativeGetSlotIds},
    {"nativeGetSlotType", "(JLjava/lang/String;)Ljava/lang/String;",
     (void *)nativeGetSlotType},
    {"nativeGetSlotsStr", "(J)Ljava/lang/String;", (void *)nativeGetSlotsStr},
    {"nativeSetSlotStr", "(JLjava/lang/String;Ljava/lang/String;)I",
     (void *)nativeSetSlotStr},
    {"nativeResetSlot", "(JLjava/lang/String;)I", (void *)nativeResetSlot},
    {"nativeResetSlots", "(J)I", (void *)nativeResetSlots},
    {"nativeSetBezierPathSlot", "(JLjava/lang/String;[F[F[FZ)I",
     (void *)nativeSetBezierPathSlot},

    // Asset resolver
    {"nativeSetAssetResolver", "(JLjava/lang/Object;)J",
     (void *)nativeSetAssetResolver},
    {"nativeReleaseAssetResolver", "(J)V", (void *)nativeReleaseAssetResolver},

    // Viewport
    {"nativeSetViewport", "(JIIII)I", (void *)nativeSetViewport},

    // Poll events
    {"nativePollEvent", "(J)[I", (void *)nativePollEvent},

    // State machine
    {"nativeStateMachineLoad", "(JLjava/lang/String;)J",
     (void *)nativeStateMachineLoad},
    {"nativeStateMachineLoadData", "(JLjava/lang/String;)J",
     (void *)nativeStateMachineLoadData},
    {"nativeStateMachineRelease", "(J)V", (void *)nativeStateMachineRelease},
    {"nativeStateMachineStart", "(JLjava/lang/String;Z)I",
     (void *)nativeStateMachineStart},
    {"nativeStateMachineStop", "(J)I", (void *)nativeStateMachineStop},
    {"nativeStateMachineTick", "(JF)Z", (void *)nativeStateMachineTick},
    {"nativeStateMachineSetNumericInput", "(JLjava/lang/String;F)I",
     (void *)nativeStateMachineSetNumericInput},
    {"nativeStateMachineSetStringInput",
     "(JLjava/lang/String;Ljava/lang/String;)I",
     (void *)nativeStateMachineSetStringInput},
    {"nativeStateMachineSetBooleanInput", "(JLjava/lang/String;Z)I",
     (void *)nativeStateMachineSetBooleanInput},
    {"nativeStateMachineSetSeed", "(JJ)I", (void *)nativeStateMachineSetSeed},
    {"nativeStateMachineGetNumericInput", "(JLjava/lang/String;)F",
     (void *)nativeStateMachineGetNumericInput},
    {"nativeStateMachineGetStringInput",
     "(JLjava/lang/String;)Ljava/lang/String;",
     (void *)nativeStateMachineGetStringInput},
    {"nativeStateMachineGetBooleanInput", "(JLjava/lang/String;)Z",
     (void *)nativeStateMachineGetBooleanInput},
    {"nativeStateMachineCurrentState", "(J)Ljava/lang/String;",
     (void *)nativeStateMachineCurrentState},
    {"nativeStateMachineStatus", "(J)Ljava/lang/String;",
     (void *)nativeStateMachineStatus},
    {"nativeStateMachineFireEvent", "(JLjava/lang/String;)I",
     (void *)nativeStateMachineFireEvent},
    {"nativeStateMachinePostEvent", "(JIFF)I",
     (void *)nativeStateMachinePostEvent},
    {"nativeStateMachineFrameworkSetup", "(J)I",
     (void *)nativeStateMachineFrameworkSetup},
    {"nativeStateMachinePollEvent", "(J)[Ljava/lang/String;",
     (void *)nativeStateMachinePollEvent},
    {"nativeStateMachinePollInternalEvent", "(J)Ljava/lang/String;",
     (void *)nativeStateMachinePollInternalEvent},
    {"nativeGetStateMachine", "(JLjava/lang/String;)Ljava/lang/String;",
     (void *)nativeGetStateMachine},
    {"nativeStateMachineResetInput", "(JLjava/lang/String;)I",
     (void *)nativeStateMachineResetInput},
    {"nativeStateMachineGetInputs", "(J)[Ljava/lang/String;",
     (void *)nativeStateMachineGetInputs},

    // HardwareBuffer FBO
    {"nativeCreateFboFromHardwareBuffer",
     "(Landroid/hardware/HardwareBuffer;)[I",
     (void *)nativeCreateFboFromHardwareBuffer},
    {"nativeDestroyFboResources", "(IIJ)V",
     (void *)nativeDestroyFboResources},
    {"nativeGlFinish", "()V", (void *)nativeGlFinish},

    // Android init
    {"nativeInitAndroid", "(Landroid/content/Context;)V",
     (void *)nativeInitAndroid},
};

static JNINativeMethod pointerMethods[] = {
    {"nativeGetByteBuffer", "(JI)Ljava/nio/ByteBuffer;",
     (void *)nativeGetByteBuffer},
};

// JNI_OnLoad - Register all native methods
JNIEXPORT jint JNI_OnLoad(JavaVM *vm, void *reserved) {
  JNIEnv *env;
  if (vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) != JNI_OK) {
    LOGE("Failed to get JNI environment");
    return JNI_ERR;
  }

  // Register DotLottiePlayer methods
  jclass playerClazz =
      env->FindClass("com/lottiefiles/dotlottie/core/jni/DotLottiePlayer");
  if (playerClazz == nullptr) {
    LOGE("Failed to find DotLottiePlayer class");
    return JNI_ERR;
  }

  int methodCount = sizeof(playerMethods) / sizeof(playerMethods[0]);
  if (env->RegisterNatives(playerClazz, playerMethods, methodCount) !=
      JNI_OK) {
    LOGE("Failed to register native methods");
    return JNI_ERR;
  }

  LOGI("JNI_OnLoad: Successfully registered %d DotLottiePlayer methods",
       methodCount);
  env->DeleteLocalRef(playerClazz);

  // Register Pointer methods
  jclass pointerClazz = env->FindClass("com/dotlottie/dlplayer/Pointer");
  if (pointerClazz == nullptr) {
    LOGE("Failed to find Pointer class");
    return JNI_ERR;
  }

  int pointerMethodCount = sizeof(pointerMethods) / sizeof(pointerMethods[0]);
  if (env->RegisterNatives(pointerClazz, pointerMethods, pointerMethodCount) !=
      JNI_OK) {
    LOGE("Failed to register Pointer methods");
    return JNI_ERR;
  }

  LOGI("JNI_OnLoad: Successfully registered %d Pointer methods",
       pointerMethodCount);
  env->DeleteLocalRef(pointerClazz);

  LOGI("JNI_OnLoad: Initialization complete (no cached field IDs needed)");

  return JNI_VERSION_1_6;
}
