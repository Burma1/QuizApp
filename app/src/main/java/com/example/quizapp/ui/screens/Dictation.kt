package com.example.quizapp.ui.screens

import android.speech.tts.TextToSpeech
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.quizapp.ui.components.SmartTtsHelper
import java.util.Locale

internal class DictationVoice {
    var engine by mutableStateOf<TextToSpeech?>(null)

    /** null, пока движок озвучки запускается. */
    var ready by mutableStateOf<Boolean?>(null)

    fun canSpeak(text: String, locale: Locale?): Boolean {
        val tts = engine ?: return false
        if (ready != true || text.isBlank()) return false
        val locales = if (locale != null) listOf(locale)
        else SmartTtsHelper.splitIntoLanguageSegments(text).map { it.locale }
        return locales.isNotEmpty() && locales.all { SmartTtsHelper.isLocalePlayableOnEngine(tts, it) }
    }

    fun speak(text: String, locale: Locale?) {
        if (locale != null) SmartTtsHelper.speakWithLocale(engine, text, locale)
        else SmartTtsHelper.speakSmart(engine, text)
    }
}

@Composable
internal fun rememberDictationVoice(enabled: Boolean): DictationVoice {
    val context = LocalContext.current
    val voice = remember { DictationVoice() }
    DisposableEffect(enabled) {
        val tts = if (enabled) {
            TextToSpeech(context) { status -> voice.ready = status == TextToSpeech.SUCCESS }
        } else null
        voice.engine = tts
        onDispose {
            tts?.stop()
            tts?.shutdown()
            voice.engine = null
            voice.ready = null
        }
    }
    return voice
}
