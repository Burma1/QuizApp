package com.example.quizapp.data.locale

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.quizapp.data.model.AppLanguage

object AppLang {
    var current by mutableStateOf(AppLanguage.RU)
}

/** Строка на языке приложения. */
fun L(ru: String, en: String, es: String): String = when (AppLang.current) {
    AppLanguage.RU -> ru
    AppLanguage.EN -> en
    AppLanguage.ES -> es
}
