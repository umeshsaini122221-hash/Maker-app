package com.example.services

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.model.StudioLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class VoiceOption(
    val id: String,
    val label: String,
    val languageCode: String,
    val isNetworkRequired: Boolean
)

sealed interface VoiceEngineStatus {
    data object Initializing : VoiceEngineStatus
    data class Ready(val hindiSupported: Boolean, val englishSupported: Boolean) : VoiceEngineStatus
    data class Error(val message: String) : VoiceEngineStatus
}

interface VoiceService {
    val status: StateFlow<VoiceEngineStatus>
    fun getVoicesForLanguage(language: StudioLanguage): List<VoiceOption>
    fun previewSpeech(
        text: String,
        language: StudioLanguage,
        voiceId: String,
        speed: Float,
        volume: Float
    )
    fun stopPreview()
    suspend fun synthesizeToWavFile(
        context: Context,
        projectId: String,
        sceneId: String,
        text: String,
        language: StudioLanguage,
        voiceId: String,
        speed: Float
    ): String
    fun release()
}

class AndroidTtsVoiceService(context: Context) : VoiceService {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private val _status = MutableStateFlow<VoiceEngineStatus>(VoiceEngineStatus.Initializing)
    override val status: StateFlow<VoiceEngineStatus> = _status.asStateFlow()

    private val pendingWaiters = mutableMapOf<String, (Result<Unit>) -> Unit>()

    init {
        tts = TextToSpeech(appContext) { initStatus ->
            if (initStatus == TextToSpeech.SUCCESS) {
                val engine = tts
                if (engine != null) {
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {
                            utteranceId?.let { id ->
                                pendingWaiters.remove(id)?.invoke(Result.success(Unit))
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            utteranceId?.let { id ->
                                pendingWaiters.remove(id)?.invoke(
                                    Result.failure(IllegalStateException("TTS synthesis failed"))
                                )
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            utteranceId?.let { id ->
                                pendingWaiters.remove(id)?.invoke(
                                    Result.failure(IllegalStateException("TTS synthesis failed (code $errorCode)"))
                                )
                            }
                        }
                    })
                    val hiAvail = engine.isLanguageAvailable(Locale("hi", "IN")) >= TextToSpeech.LANG_AVAILABLE
                    val enAvail = engine.isLanguageAvailable(Locale.US) >= TextToSpeech.LANG_AVAILABLE
                    _status.value = VoiceEngineStatus.Ready(
                        hindiSupported = hiAvail,
                        englishSupported = enAvail
                    )
                }
            } else {
                _status.value = VoiceEngineStatus.Error("Android TextToSpeech engine failed to initialize.")
            }
        }
    }

    override fun getVoicesForLanguage(language: StudioLanguage): List<VoiceOption> {
        val engine = tts ?: return defaultOptions(language)
        val prefix = if (language == StudioLanguage.HI) "hi" else "en"
        val discovered = try {
            engine.voices.orEmpty()
                .filter { it.locale.language.equals(prefix, ignoreCase = true) }
                .sortedBy { it.name }
                .take(8)
                .mapIndexed { idx, voice ->
                    VoiceOption(
                        id = voice.name,
                        label = "${language.displayLabel.substringBefore(" ")} Voice ${idx + 1} (${voice.locale.country.ifBlank { prefix.uppercase() }})",
                        languageCode = voice.locale.toLanguageTag(),
                        isNetworkRequired = voice.isNetworkConnectionRequired
                    )
                }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to enumerate TTS voices", e)
            emptyList()
        }
        return discovered.ifEmpty { defaultOptions(language) }
    }

    private fun defaultOptions(language: StudioLanguage): List<VoiceOption> {
        return if (language == StudioLanguage.HI) {
            listOf(
                VoiceOption("hi-in-default", "Hindi Default Studio Voice", "hi-IN", false)
            )
        } else {
            listOf(
                VoiceOption("en-us-default", "English Default Studio Voice", "en-US", false)
            )
        }
    }

    override fun previewSpeech(
        text: String,
        language: StudioLanguage,
        voiceId: String,
        speed: Float,
        volume: Float
    ) {
        val engine = tts ?: return
        applyVoiceConfig(engine, language, voiceId, speed)
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0f, 1f))
        }
        val utteranceId = "preview_${UUID.randomUUID()}"
        engine.speak(text.ifBlank { "Namaskar, Maker Video AI Studio me aapka swagat hai." }, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    override fun stopPreview() {
        tts?.stop()
    }

    override suspend fun synthesizeToWavFile(
        context: Context,
        projectId: String,
        sceneId: String,
        text: String,
        language: StudioLanguage,
        voiceId: String,
        speed: Float
    ): String {
        val engine = tts ?: throw IllegalStateException("Voice engine is not initialized.")
        if (_status.value !is VoiceEngineStatus.Ready) {
            throw IllegalStateException("Voice engine is still initializing or unavailable on this device.")
        }
        val dir = File(context.filesDir, "studio_projects/$projectId").apply { mkdirs() }
        val outFile = File(dir, "voice_${sceneId}.wav")
        if (outFile.exists()) outFile.delete()

        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            return ""
        }

        applyVoiceConfig(engine, language, voiceId, speed)
        val utteranceId = "synth_${sceneId}_${UUID.randomUUID()}"

        try {
            suspendCancellableCoroutine<Unit> { cont ->
                pendingWaiters[utteranceId] = { result ->
                    if (cont.isActive) {
                        result.onSuccess { cont.resume(Unit) }
                            .onFailure { cont.resumeWithException(it) }
                    }
                }
                val rc = engine.synthesizeToFile(cleanText, Bundle(), outFile, utteranceId)
                if (rc != TextToSpeech.SUCCESS) {
                    pendingWaiters.remove(utteranceId)
                    if (cont.isActive) {
                        cont.resumeWithException(
                            IllegalStateException("TextToSpeech failed to queue audio synthesis (code $rc).")
                        )
                    }
                }
                cont.invokeOnCancellation {
                    pendingWaiters.remove(utteranceId)
                }
            }
        } catch (e: CancellationException) {
            throw e
        }

        if (!outFile.exists() || outFile.length() <= 44L) {
            throw IllegalStateException(
                "Synthesized audio file is empty. Ensure ${language.displayLabel} TTS voice data is installed on this device."
            )
        }
        return outFile.absolutePath
    }

    private fun applyVoiceConfig(
        engine: TextToSpeech,
        language: StudioLanguage,
        voiceId: String,
        speed: Float
    ) {
        val targetLocale = if (language == StudioLanguage.HI) Locale("hi", "IN") else Locale.US
        engine.language = targetLocale
        engine.setSpeechRate(speed.coerceIn(0.5f, 2.0f))
        if (voiceId.isNotBlank()) {
            val matched = engine.voices?.firstOrNull { it.name == voiceId }
            if (matched != null) {
                engine.voice = matched
            }
        }
    }

    override fun release() {
        pendingWaiters.clear()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    private companion object {
        const val TAG = "AndroidTtsVoiceService"
    }
}
