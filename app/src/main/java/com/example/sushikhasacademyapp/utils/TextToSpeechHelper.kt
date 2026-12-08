package com.example.sushikhasacademyapp.utils

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

interface TextToSpeechHelper {
    fun speak(word: String)
    fun speakAndToast(word: String, pronunciation: String)
    fun shutdown()
}

class AndroidTextToSpeechHelper(private val context: Context) : TextToSpeechHelper, TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context, this)
    private var isReady = false

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale.US)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.e("TTS", "Language not supported or missing data")
                isReady = false
            } else {
                isReady = true
                Log.d("TTS", "TextToSpeech initialized successfully")
            }
        } else {
            Log.e("TTS", "Initialization failed with status: $status")
            isReady = false
        }
    }

    override fun speak(word: String) {
        if (isReady && tts != null) {
            Log.d("TTS", "Speaking: $word")
            tts?.speak(word, TextToSpeech.QUEUE_FLUSH, null, "TTS_ID_$word")
        } else {
            Log.w("TTS", "TTS not ready yet, re-initializing...")
            tts = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.setLanguage(Locale.US)
                    isReady = true
                    tts?.speak(word, TextToSpeech.QUEUE_FLUSH, null, "TTS_ID_$word")
                }
            }
        }
    }

    override fun speakAndToast(word: String, pronunciation: String) {
        speak(word)
    }

    override fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {}
        tts = null
        isReady = false
    }
}
