package com.example.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.model.UserPreferences
import com.example.model.VoiceDefaultLocale
import com.example.model.VoiceEngineType
import com.example.voice.ModelEngineFormat
import com.example.voice.TinyAsrOfflineRecognizer
import com.example.voice.VoiceModelCatalog
import com.example.voice.VoiceModelManager
import com.example.voice.VoskOfflineRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class VoiceLocale(val tag: String, val baseCode: String) {
    PERSIAN("fa-IR", "fa"),
    ENGLISH("en-US", "en")
}

enum class VoiceErrorType {
    UNAVAILABLE,
    NO_MATCH,
    OFFLINE_PACK_MISSING,
    MODEL_OUT_OF_MEMORY,
    MODEL_LOAD_FAILED,
    GENERIC
}

data class VoiceInputState(
    val isListening: Boolean = false,
    val isLoadingModel: Boolean = false,
    val isFinalizing: Boolean = false,
    val isOnDeviceMode: Boolean = true,
    val activeEngine: VoiceEngineType = VoiceEngineType.VOSK_OFFLINE,
    val activeModelLabel: String? = null,
    val didAutoFallback: Boolean = false,
    val rmsDb: Float = 0f,
    val partialText: String = "",
    val voiceLocale: VoiceLocale = VoiceLocale.PERSIAN
)

/**
 * Unified offline-first speech-to-text controller supporting:
 * 1. Built-in Vosk Offline Engine (uses user-downloaded free models from Settings, 100% offline).
 * 2. Android On-Device SpeechRecognizer (Android 12+).
 * 3. Android Standard SpeechRecognizer fallback.
 */
class OfflineVoiceInputController(
    private val context: Context,
    initialLocale: VoiceLocale,
    initialPreferences: UserPreferences,
    private val onFinalTranscript: (String) -> Unit,
    private val onError: (VoiceErrorType) -> Unit,
    private val onAutoFallback: ((VoiceEngineType) -> Unit)? = null
) {
    private val modelManager = VoiceModelManager.getInstance(context)
    private var currentPreferences: UserPreferences = initialPreferences

    private var speechRecognizer: SpeechRecognizer? = null
    private var usingOnDeviceAndroid: Boolean = false
    private var activeSessionUsesVosk: Boolean = false
    private var activeSessionUsesTinyAsr: Boolean = false
    private var lastCapturedPartial: String = ""
    private var isCancelledByUser: Boolean = false
    @Volatile
    private var isDestroyed: Boolean = false
    private val tinyAsrFailedThisSession = mutableSetOf<VoiceLocale>()

    private var userManuallyOverrodeLocale: Boolean = false
    private var appLocaleFallback: VoiceLocale = initialLocale

    private val mainHandler = Handler(Looper.getMainLooper())
    private var finalizeTimeoutRunnable: Runnable? = null

    private val voskRecognizer = VoskOfflineRecognizer(
        onLoading = {
            if (!isCancelledByUser) {
                _state.update { it.copy(isLoadingModel = true, isListening = false, isFinalizing = false) }
            }
        },
        onReady = {
            if (!isCancelledByUser) {
                _state.update { it.copy(isLoadingModel = false, isListening = true, isFinalizing = false) }
            }
        },
        onRmsChanged = { rms ->
            if (_state.value.isListening) {
                _state.update { it.copy(rmsDb = rms) }
            }
        },
        onPartialResult = { partial ->
            if (!isCancelledByUser && partial.isNotEmpty()) {
                lastCapturedPartial = partial
                _state.update { it.copy(partialText = partial) }
            }
        },
        onFinalResult = { finalText ->
            clearFinalizeTimeout()
            val fallback = lastCapturedPartial.trim().ifEmpty { _state.value.partialText.trim() }
            val wasCancelled = isCancelledByUser
            lastCapturedPartial = ""
            activeSessionUsesVosk = false
            _state.update {
                it.copy(
                    isListening = false,
                    isLoadingModel = false,
                    isFinalizing = false,
                    partialText = "",
                    rmsDb = 0f
                )
            }
            if (wasCancelled) return@VoskOfflineRecognizer
            val resolved = finalText.trim().ifEmpty { fallback }
            if (resolved.isNotEmpty()) {
                onFinalTranscript(resolved)
            } else {
                onError(VoiceErrorType.NO_MATCH)
            }
        },
        onError = { rawError ->
            clearFinalizeTimeout()
            val wasCancelled = isCancelledByUser
            lastCapturedPartial = ""
            activeSessionUsesVosk = false
            _state.update {
                it.copy(
                    isListening = false,
                    isLoadingModel = false,
                    isFinalizing = false,
                    partialText = "",
                    rmsDb = 0f
                )
            }
            if (!wasCancelled) {
                val mappedError = when {
                    rawError.startsWith("OOM", ignoreCase = true) ||
                        rawError.contains("OutOfMemory", ignoreCase = true) ->
                        VoiceErrorType.MODEL_OUT_OF_MEMORY
                    rawError.startsWith("MODEL_LOAD_FAILED", ignoreCase = true) ||
                        rawError.contains("Failed to create a model", ignoreCase = true) ->
                        VoiceErrorType.MODEL_LOAD_FAILED
                    else -> VoiceErrorType.GENERIC
                }
                onError(mappedError)
            }
        }
    )

    private val tinyAsrRecognizer: TinyAsrOfflineRecognizer = TinyAsrOfflineRecognizer(
        context = context.applicationContext,
        onLoading = {
            if (!isCancelledByUser) {
                _state.update { it.copy(isLoadingModel = true, isListening = false, isFinalizing = false) }
            }
        },
        onReady = {
            if (!isCancelledByUser) {
                _state.update { it.copy(isLoadingModel = false, isListening = true, isFinalizing = false) }
            }
        },
        onRmsChanged = { rms ->
            if (_state.value.isListening) {
                _state.update { it.copy(rmsDb = rms) }
            }
        },
        onPartialResult = { partial ->
            if (!isCancelledByUser && partial.isNotEmpty()) {
                lastCapturedPartial = partial
                _state.update { it.copy(partialText = partial) }
            }
        },
        onFinalResult = { finalText ->
            clearFinalizeTimeout()
            val fallback = lastCapturedPartial.trim().ifEmpty { _state.value.partialText.trim() }
            val wasCancelled = isCancelledByUser
            lastCapturedPartial = ""
            activeSessionUsesTinyAsr = false
            _state.update {
                it.copy(
                    isListening = false,
                    isLoadingModel = false,
                    isFinalizing = false,
                    partialText = "",
                    rmsDb = 0f
                )
            }
            if (wasCancelled) return@TinyAsrOfflineRecognizer
            val resolved = finalText.trim().ifEmpty { fallback }
            if (resolved.isNotEmpty()) {
                onFinalTranscript(resolved)
            } else {
                onError(VoiceErrorType.NO_MATCH)
            }
        },
        onError = { rawError ->
            clearFinalizeTimeout()
            val wasCancelled = isCancelledByUser
            val failedLocale = _state.value.voiceLocale
            lastCapturedPartial = ""
            activeSessionUsesTinyAsr = false
            _state.update {
                it.copy(
                    isListening = false,
                    isLoadingModel = false,
                    isFinalizing = false,
                    partialText = "",
                    rmsDb = 0f
                )
            }
            if (!wasCancelled && !isDestroyed) {
                val capturedPcm = tinyAsrRecognizer.consumeLastCapturedPcm()
                val shouldFallbackToVosk =
                    rawError.startsWith(TinyAsrOfflineRecognizer.ERROR_MODEL_INCOMPATIBLE, ignoreCase = true) ||
                        rawError.startsWith(TinyAsrOfflineRecognizer.ERROR_MODEL_QUARANTINED, ignoreCase = true) ||
                        rawError.startsWith("MODEL_LOAD_FAILED", ignoreCase = true) ||
                        rawError.startsWith("DECODE_FAILED", ignoreCase = true) ||
                        rawError.startsWith("OOM", ignoreCase = true) ||
                        rawError.contains("OutOfMemory", ignoreCase = true)

                if (shouldFallbackToVosk) {
                    tinyAsrFailedThisSession.add(failedLocale)
                    val voskFallback = modelManager.findBestInstalledModelForLocale(
                        failedLocale,
                        if (failedLocale == VoiceLocale.PERSIAN) currentPreferences.activePersianModelId else currentPreferences.activeEnglishModelId,
                        ModelEngineFormat.VOSK_ZIP
                    )
                    val voskDir = voskFallback?.let { modelManager.resolveInstalledModelDir(it.id) }
                    if (voskFallback != null && voskDir != null) {
                        onAutoFallback?.invoke(VoiceEngineType.VOSK_OFFLINE)
                        if (capturedPcm != null && capturedPcm.isNotEmpty()) {
                            destroyAndroidRecognizer()
                            activeSessionUsesVosk = true
                            activeSessionUsesTinyAsr = false
                            val label = if (failedLocale == VoiceLocale.PERSIAN) voskFallback.nameFa else voskFallback.nameEn
                            _state.update {
                                it.copy(
                                    isListening = false,
                                    isLoadingModel = !voskRecognizer.isModelLoaded(voskFallback.id),
                                    isFinalizing = true,
                                    isOnDeviceMode = true,
                                    activeEngine = VoiceEngineType.VOSK_OFFLINE,
                                    activeModelLabel = label,
                                    didAutoFallback = true,
                                    voiceLocale = failedLocale
                                )
                            }
                            voskRecognizer.transcribePcm16(voskFallback.id, voskDir, capturedPcm)
                            return@TinyAsrOfflineRecognizer
                        }
                        startVoskListening(failedLocale, isAutoFallback = true)
                        return@TinyAsrOfflineRecognizer
                    }
                    // If bundled Vosk model isn't extracted yet, trigger extraction and ask user to retry
                    VoiceModelCatalog.modelsForFormat(failedLocale, ModelEngineFormat.VOSK_ZIP)
                        .firstOrNull { modelManager.isBundledAssetAvailable(it.id) }
                        ?.let { modelManager.extractBundledModel(it) }
                }

                val mappedError = when {
                    rawError.startsWith("OOM", ignoreCase = true) ||
                        rawError.contains("OutOfMemory", ignoreCase = true) ->
                        VoiceErrorType.MODEL_OUT_OF_MEMORY
                    rawError.startsWith("MODEL_LOAD_FAILED", ignoreCase = true) ||
                        rawError.startsWith(TinyAsrOfflineRecognizer.ERROR_MODEL_INCOMPATIBLE, ignoreCase = true) ||
                        rawError.startsWith(TinyAsrOfflineRecognizer.ERROR_MODEL_QUARANTINED, ignoreCase = true) ||
                        rawError.startsWith("DECODE_FAILED", ignoreCase = true) ->
                        VoiceErrorType.MODEL_LOAD_FAILED
                    else -> VoiceErrorType.GENERIC
                }
                onError(mappedError)
            }
        }
    )

    private val _state = MutableStateFlow(
        VoiceInputState(
            isListening = false,
            isLoadingModel = false,
            isFinalizing = false,
            isOnDeviceMode = initialPreferences.voiceEngineType != VoiceEngineType.ANDROID_STANDARD,
            activeEngine = initialPreferences.voiceEngineType,
            voiceLocale = initialLocale
        )
    )
    val state: StateFlow<VoiceInputState> = _state.asStateFlow()

    fun updatePreferences(preferences: UserPreferences, appLocale: VoiceLocale = appLocaleFallback) {
        currentPreferences = preferences
        appLocaleFallback = appLocale
        val shouldSyncLocale = !userManuallyOverrodeLocale &&
            !_state.value.isListening &&
            !_state.value.isLoadingModel
        val resolvedLocale = if (shouldSyncLocale) {
            when (preferences.defaultVoiceLocale) {
                VoiceDefaultLocale.PERSIAN -> VoiceLocale.PERSIAN
                VoiceDefaultLocale.ENGLISH -> VoiceLocale.ENGLISH
                VoiceDefaultLocale.FOLLOW_APP -> appLocale
            }
        } else {
            _state.value.voiceLocale
        }
        _state.update {
            it.copy(
                activeEngine = preferences.voiceEngineType,
                isOnDeviceMode = preferences.voiceEngineType != VoiceEngineType.ANDROID_STANDARD,
                voiceLocale = resolvedLocale
            )
        }
    }

    fun setVoiceLocale(locale: VoiceLocale, manual: Boolean = true) {
        if (manual) userManuallyOverrodeLocale = true
        val wasListening = _state.value.isListening || _state.value.isLoadingModel
        _state.update { it.copy(voiceLocale = locale) }
        if (wasListening) {
            cancelListening()
            startListening(locale)
        }
    }

    fun toggleVoiceLocale(): VoiceLocale {
        val next = if (_state.value.voiceLocale == VoiceLocale.PERSIAN) {
            VoiceLocale.ENGLISH
        } else {
            VoiceLocale.PERSIAN
        }
        setVoiceLocale(next, manual = true)
        return next
    }

    fun hasInstalledVoskModelFor(locale: VoiceLocale): Boolean {
        val preferredId = if (locale == VoiceLocale.PERSIAN) {
            currentPreferences.activePersianModelId
        } else {
            currentPreferences.activeEnglishModelId
        }
        return modelManager.findBestInstalledModelForLocale(locale, preferredId) != null
    }

    /**
     * Preloads the active Vosk offline model in the background so holding the microphone starts fast.
     */
    fun preloadActiveModel(localeOverride: VoiceLocale? = null) {
        if (isDestroyed) return
        val targetLocale = localeOverride ?: _state.value.voiceLocale
        val preferredId = if (targetLocale == VoiceLocale.PERSIAN) {
            currentPreferences.activePersianModelId
        } else {
            currentPreferences.activeEnglishModelId
        }
        when (currentPreferences.voiceEngineType) {
            VoiceEngineType.VOSK_OFFLINE -> {
                val spec = modelManager.findBestInstalledModelForLocale(
                    targetLocale,
                    preferredId,
                    ModelEngineFormat.VOSK_ZIP
                ) ?: return
                val modelDir = modelManager.resolveInstalledModelDir(spec.id) ?: return
                voskRecognizer.preload(spec.id, modelDir)
            }
            VoiceEngineType.TELEGRAM_TINY_ASR -> {
                val spec = modelManager.findBestInstalledModelForLocale(
                    targetLocale,
                    preferredId,
                    ModelEngineFormat.TINY_ASR_ONNX
                ) ?: return
                val modelDir = modelManager.resolveInstalledModelDir(spec.id) ?: return
                if (targetLocale in tinyAsrFailedThisSession || tinyAsrRecognizer.isModelQuarantined(spec.id, modelDir)) {
                    val voskSpec = modelManager.findBestInstalledModelForLocale(
                        targetLocale,
                        preferredId,
                        ModelEngineFormat.VOSK_ZIP
                    ) ?: return
                    val voskDir = modelManager.resolveInstalledModelDir(voskSpec.id) ?: return
                    voskRecognizer.preload(voskSpec.id, voskDir)
                    return
                }
                tinyAsrRecognizer.preload(spec.id, modelDir)
            }
            else -> Unit
        }
    }

    fun startListening(localeOverride: VoiceLocale? = null) {
        if (isDestroyed) return
        val targetLocale = localeOverride ?: _state.value.voiceLocale
        clearFinalizeTimeout()
        isCancelledByUser = false
        lastCapturedPartial = ""

        when (currentPreferences.voiceEngineType) {
            VoiceEngineType.VOSK_OFFLINE -> startVoskListening(targetLocale)
            VoiceEngineType.TELEGRAM_TINY_ASR -> startTinyAsrListening(targetLocale)
            VoiceEngineType.ANDROID_ON_DEVICE -> startAndroidListening(targetLocale, preferOffline = true)
            VoiceEngineType.ANDROID_STANDARD -> startAndroidListening(targetLocale, preferOffline = false)
        }
    }

    private fun startTinyAsrListening(targetLocale: VoiceLocale) {
        val preferredId = if (targetLocale == VoiceLocale.PERSIAN) {
            currentPreferences.activePersianModelId
        } else {
            currentPreferences.activeEnglishModelId
        }
        val spec = modelManager.findBestInstalledModelForLocale(
            targetLocale,
            preferredId,
            ModelEngineFormat.TINY_ASR_ONNX
        )
        val modelDir = spec?.let { modelManager.resolveInstalledModelDir(it.id) }

        val isQuarantined = spec != null && modelDir != null && tinyAsrRecognizer.isModelQuarantined(spec.id, modelDir)
        // If TinyASR already failed in this session, is quarantined after a native crash,
        // or isn't installed yet, seamlessly switch to Vosk
        if (targetLocale in tinyAsrFailedThisSession || isQuarantined || spec == null || modelDir == null) {
            val voskFallback = modelManager.findBestInstalledModelForLocale(
                targetLocale,
                preferredId,
                ModelEngineFormat.VOSK_ZIP
            )
            if (voskFallback != null && modelManager.resolveInstalledModelDir(voskFallback.id) != null) {
                if (targetLocale !in tinyAsrFailedThisSession && !isQuarantined) {
                    // Kick off bundled extraction in background so next tap can use TinyASR too
                    VoiceModelCatalog.modelsForFormat(targetLocale, ModelEngineFormat.TINY_ASR_ONNX)
                        .firstOrNull { modelManager.isBundledAssetAvailable(it.id) }
                        ?.let { modelManager.extractBundledModel(it) }
                }
                onAutoFallback?.invoke(VoiceEngineType.VOSK_OFFLINE)
                startVoskListening(targetLocale, isAutoFallback = true)
                return
            }
            // Kick off bundled asset extraction only if actually embedded in APK
            VoiceModelCatalog.modelsForFormat(targetLocale, ModelEngineFormat.TINY_ASR_ONNX)
                .firstOrNull { modelManager.isBundledAssetAvailable(it.id) }
                ?.let { modelManager.extractBundledModel(it) }
            VoiceModelCatalog.modelsForFormat(targetLocale, ModelEngineFormat.VOSK_ZIP)
                .firstOrNull { modelManager.isBundledAssetAvailable(it.id) }
                ?.let { modelManager.extractBundledModel(it) }
            onError(VoiceErrorType.OFFLINE_PACK_MISSING)
            return
        }

        destroyAndroidRecognizer()
        voskRecognizer.cancel()
        activeSessionUsesVosk = false
        activeSessionUsesTinyAsr = true
        val modelLabel = if (targetLocale == VoiceLocale.PERSIAN) spec.nameFa else spec.nameEn
        val alreadyWarm = tinyAsrRecognizer.isModelLoaded(spec.id)

        _state.update {
            it.copy(
                isListening = alreadyWarm,
                isLoadingModel = !alreadyWarm,
                isFinalizing = false,
                isOnDeviceMode = true,
                activeEngine = VoiceEngineType.TELEGRAM_TINY_ASR,
                activeModelLabel = modelLabel,
                didAutoFallback = false,
                partialText = "",
                rmsDb = 0f,
                voiceLocale = targetLocale
            )
        }

        tinyAsrRecognizer.start(spec.id, modelDir)
    }

    private fun startVoskListening(targetLocale: VoiceLocale, isAutoFallback: Boolean = false) {
        val preferredId = if (targetLocale == VoiceLocale.PERSIAN) {
            currentPreferences.activePersianModelId
        } else {
            currentPreferences.activeEnglishModelId
        }
        val spec = modelManager.findBestInstalledModelForLocale(
            targetLocale,
            preferredId,
            ModelEngineFormat.VOSK_ZIP
        )
        val modelDir = spec?.let { modelManager.resolveInstalledModelDir(it.id) }

        if (spec == null || modelDir == null) {
            VoiceModelCatalog.modelsForFormat(targetLocale, ModelEngineFormat.VOSK_ZIP)
                .firstOrNull { modelManager.isBundledAssetAvailable(it.id) }
                ?.let { modelManager.extractBundledModel(it) }
            onError(VoiceErrorType.OFFLINE_PACK_MISSING)
            return
        }

        destroyAndroidRecognizer()
        tinyAsrRecognizer.cancel()
        activeSessionUsesTinyAsr = false
        activeSessionUsesVosk = true
        val modelLabel = if (targetLocale == VoiceLocale.PERSIAN) spec.nameFa else spec.nameEn
        val alreadyWarm = voskRecognizer.isModelLoaded(spec.id)

        _state.update {
            it.copy(
                isListening = alreadyWarm,
                isLoadingModel = !alreadyWarm,
                isFinalizing = false,
                isOnDeviceMode = true,
                activeEngine = VoiceEngineType.VOSK_OFFLINE,
                activeModelLabel = modelLabel,
                didAutoFallback = isAutoFallback,
                partialText = "",
                rmsDb = 0f,
                voiceLocale = targetLocale
            )
        }

        voskRecognizer.start(spec.id, modelDir)
    }

    private fun startAndroidListening(targetLocale: VoiceLocale, preferOffline: Boolean) {
        if (!isAndroidRecognizerAvailable()) {
            onError(VoiceErrorType.UNAVAILABLE)
            return
        }

        voskRecognizer.cancel()
        tinyAsrRecognizer.cancel()
        activeSessionUsesVosk = false
        activeSessionUsesTinyAsr = false

        ensureAndroidRecognizer(wantOnDevice = preferOffline)
        val recognizer = speechRecognizer
        if (recognizer == null) {
            onError(VoiceErrorType.UNAVAILABLE)
            return
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, targetLocale.tag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, targetLocale.tag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            if (preferOffline) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }

        _state.update {
            it.copy(
                isListening = true,
                isFinalizing = false,
                isOnDeviceMode = preferOffline && usingOnDeviceAndroid,
                activeEngine = if (preferOffline) {
                    VoiceEngineType.ANDROID_ON_DEVICE
                } else {
                    VoiceEngineType.ANDROID_STANDARD
                },
                activeModelLabel = null,
                partialText = "",
                rmsDb = 0f,
                voiceLocale = targetLocale
            )
        }

        runCatching {
            recognizer.startListening(intent)
        }.onFailure {
            _state.update { s ->
                s.copy(isListening = false, isFinalizing = false, partialText = "", rmsDb = 0f)
            }
            onError(VoiceErrorType.UNAVAILABLE)
        }
    }

    fun stopListening() {
        val current = _state.value
        if (current.isLoadingModel && !current.isListening) {
            // User released before large model finished loading into RAM; cancel cleanly instead of hanging
            cancelListening()
            return
        }
        if (!current.isListening) return
        val captured = current.partialText.trim().ifEmpty { lastCapturedPartial }
        lastCapturedPartial = captured
        _state.update { it.copy(isListening = false, isLoadingModel = false, isFinalizing = true, rmsDb = 0f) }

        if (activeSessionUsesVosk) {
            voskRecognizer.stopAndFinalize()
        } else if (activeSessionUsesTinyAsr) {
            tinyAsrRecognizer.stopAndFinalize()
        } else {
            runCatching { speechRecognizer?.stopListening() }
        }

        clearFinalizeTimeout()
        val timeout = Runnable {
            if (_state.value.isFinalizing) {
                val fallback = lastCapturedPartial.trim()
                lastCapturedPartial = ""
                _state.update {
                    it.copy(isFinalizing = false, isLoadingModel = false, partialText = "", rmsDb = 0f)
                }
                if (activeSessionUsesVosk) {
                    voskRecognizer.cancel()
                    activeSessionUsesVosk = false
                } else if (activeSessionUsesTinyAsr) {
                    tinyAsrRecognizer.cancel()
                    activeSessionUsesTinyAsr = false
                } else {
                    runCatching { speechRecognizer?.cancel() }
                }
                if (fallback.isNotEmpty() && !isCancelledByUser) {
                    onFinalTranscript(fallback)
                }
            }
        }
        finalizeTimeoutRunnable = timeout
        mainHandler.postDelayed(timeout, if (activeSessionUsesTinyAsr) 12_000L else 2_200L)
    }

    fun cancelListening() {
        clearFinalizeTimeout()
        isCancelledByUser = true
        lastCapturedPartial = ""
        if (activeSessionUsesVosk) {
            voskRecognizer.cancel()
            activeSessionUsesVosk = false
        } else if (activeSessionUsesTinyAsr) {
            tinyAsrRecognizer.cancel()
            activeSessionUsesTinyAsr = false
        } else {
            runCatching { speechRecognizer?.cancel() }
        }
        _state.update {
            it.copy(isListening = false, isLoadingModel = false, isFinalizing = false, partialText = "", rmsDb = 0f)
        }
    }

    fun destroy() {
        isDestroyed = true
        clearFinalizeTimeout()
        mainHandler.removeCallbacksAndMessages(null)
        isCancelledByUser = true
        lastCapturedPartial = ""
        voskRecognizer.release()
        tinyAsrRecognizer.release()
        destroyAndroidRecognizer()
        _state.update {
            it.copy(isListening = false, isLoadingModel = false, isFinalizing = false, partialText = "", rmsDb = 0f)
        }
    }

    private fun isAndroidRecognizerAvailable(): Boolean {
        val onDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        return onDevice || SpeechRecognizer.isRecognitionAvailable(context)
    }

    private fun destroyAndroidRecognizer() {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    private fun ensureAndroidRecognizer(wantOnDevice: Boolean) {
        val canUseOnDevice = wantOnDevice &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

        if (speechRecognizer != null && usingOnDeviceAndroid == canUseOnDevice) return
        destroyAndroidRecognizer()

        val created = if (canUseOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            usingOnDeviceAndroid = true
            runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull()
        } else {
            null
        } ?: run {
            usingOnDeviceAndroid = false
            runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        }

        created?.setRecognitionListener(androidListener)
        speechRecognizer = created
    }

    private fun clearFinalizeTimeout() {
        finalizeTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        finalizeTimeoutRunnable = null
    }

    private val androidListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (!isCancelledByUser) {
                _state.update { it.copy(isListening = true, isFinalizing = false) }
            }
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            if (!_state.value.isListening) return
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _state.update { it.copy(rmsDb = normalized) }
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            _state.update { it.copy(rmsDb = 0f) }
        }

        override fun onError(error: Int) {
            clearFinalizeTimeout()
            val fallbackPartial = lastCapturedPartial.trim()
                .ifEmpty { _state.value.partialText.trim() }
            val wasCancelled = isCancelledByUser
            lastCapturedPartial = ""
            _state.update {
                it.copy(isListening = false, isFinalizing = false, partialText = "", rmsDb = 0f)
            }
            if (wasCancelled) return

            if (fallbackPartial.isNotEmpty() &&
                (error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    error == SpeechRecognizer.ERROR_NO_MATCH ||
                    error == SpeechRecognizer.ERROR_CLIENT)
            ) {
                onFinalTranscript(fallbackPartial)
                return
            }

            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> onError(VoiceErrorType.NO_MATCH)

                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> onError(VoiceErrorType.OFFLINE_PACK_MISSING)

                SpeechRecognizer.ERROR_CLIENT -> Unit
                else -> onError(VoiceErrorType.GENERIC)
            }
        }

        override fun onResults(results: Bundle?) {
            clearFinalizeTimeout()
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val best = matches?.firstOrNull()?.trim().orEmpty()
            val fallbackPartial = lastCapturedPartial.trim()
                .ifEmpty { _state.value.partialText.trim() }
            val wasCancelled = isCancelledByUser
            lastCapturedPartial = ""
            _state.update {
                it.copy(isListening = false, isFinalizing = false, partialText = "", rmsDb = 0f)
            }
            if (wasCancelled) return

            val finalText = best.ifEmpty { fallbackPartial }
            if (finalText.isNotEmpty()) {
                onFinalTranscript(finalText)
            } else {
                onError(VoiceErrorType.NO_MATCH)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (isCancelledByUser) return
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty()) {
                lastCapturedPartial = partial
                _state.update { it.copy(partialText = partial) }
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    companion object {
        fun appendTranscript(existing: String, addition: String): String {
            val cleanAdd = addition.trim()
            if (cleanAdd.isEmpty()) return existing
            if (existing.isBlank()) return cleanAdd
            return if (existing.endsWith(" ") || existing.endsWith("\n")) {
                existing + cleanAdd
            } else {
                "$existing $cleanAdd"
            }
        }

        fun openSpeechSettings(context: Context): Boolean {
            val candidates = listOf(
                Intent().setComponent(
                    ComponentName(
                        "com.google.android.tts",
                        "com.google.android.apps.speech.tts.googletts.settings.OfflineSpeechRecognitionSettingsActivity"
                    )
                ),
                Intent().setComponent(
                    ComponentName(
                        "com.google.android.googlequicksearchbox",
                        "com.google.android.voicesearch.greco3.languagepack.InstallActivity"
                    )
                ),
                Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
                Intent("com.android.settings.VOICE_INPUT_SETTINGS"),
                Intent(Settings.ACTION_INPUT_METHOD_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
            for (candidate in candidates) {
                candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val launched = runCatching {
                    context.startActivity(candidate)
                    true
                }.getOrDefault(false)
                if (launched) return true
            }
            return false
        }

        fun openGoogleSpeechPlayStore(context: Context): Boolean {
            val marketIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=com.google.android.tts")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(marketIntent); true }.getOrDefault(false)) {
                return true
            }
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.tts")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching { context.startActivity(webIntent); true }.getOrDefault(false)
        }
    }
}
