package com.example.quizapp.data.model

enum class LearnMode { MIXED, WRITTEN, DICTATION }

fun isWrittenAnswerCorrect(input: String, expected: String): Boolean {
    fun String.normalized() = lowercase(java.util.Locale.ROOT)
        .replace('ё', 'е')
        .replace(Regex("[\\s\\u00A0]+"), " ")
        .trim()
        .trimEnd('.', ',', '!', '?', ';', ':', '…', '。', '！', '？', ' ')

    val answer = expected.normalized()
    // Ответ из одних знаков препинания после очистки пуст, поэтому сравниваем как есть
    return if (answer.isEmpty()) input.trim() == expected.trim() else input.normalized() == answer
}
