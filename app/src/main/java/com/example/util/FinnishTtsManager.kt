package com.example.util

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TtsStatus(
    val isReady: Boolean = false,
    val finnishAvailable: Boolean = true,
    val warningMessage: String? = null
)

class FinnishTtsManager(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var speechRate: Float = 0.95f
    private var pendingUtterance: String? = null

    private val _status = MutableStateFlow(TtsStatus())
    val status: StateFlow<TtsStatus> = _status.asStateFlow()

    init {
        initEngine()
    }

    private fun initEngine() {
        runCatching {
            tts = TextToSpeech(appContext) { initStatus ->
                if (initStatus == TextToSpeech.SUCCESS) {
                    val finnishLocale = Locale.forLanguageTag("fi-FI")
                    val langResult = tts?.setLanguage(finnishLocale)
                    val available = langResult != TextToSpeech.LANG_MISSING_DATA &&
                        langResult != TextToSpeech.LANG_NOT_SUPPORTED
                    tts?.setSpeechRate(speechRate)
                    _status.value = TtsStatus(
                        isReady = true,
                        finnishAvailable = available,
                        warningMessage = if (available) null else {
                            "Thiết bị chưa cài gói giọng nói tiếng Phần (fi-FI). Hãy cài trong Cài đặt hệ thống → Chuyển văn bản thành giọng nói."
                        }
                    )
                    pendingUtterance?.let { text ->
                        pendingUtterance = null
                        speak(text, speechRate)
                    }
                } else {
                    _status.value = TtsStatus(
                        isReady = false,
                        finnishAvailable = false,
                        warningMessage = "Không khởi tạo được bộ phát âm trên thiết bị này."
                    )
                }
            }
        }.onFailure {
            _status.value = TtsStatus(
                isReady = false,
                finnishAvailable = false,
                warningMessage = "Bộ phát âm không khả dụng."
            )
        }
    }

    fun setSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.5f, 1.5f)
        tts?.setSpeechRate(speechRate)
    }

    fun speak(text: String, rate: Float = speechRate) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        speechRate = rate.coerceIn(0.5f, 1.5f)
        val engine = tts
        if (engine == null || !_status.value.isReady) {
            pendingUtterance = clean
            return
        }
        engine.setSpeechRate(speechRate)
        engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "suomi_${System.currentTimeMillis()}")
    }

    fun stop() {
        tts?.stop()
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
