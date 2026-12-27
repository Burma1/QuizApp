package com.example.quizapp.data.model

enum class StudyDirection {
    TERM_TO_DEFINITION,
    DEFINITION_TO_TERM,
    BOTH;

    // Для BOTH выбор зависит только от seed и карточки, поэтому не меняется при перерисовке и возврате назад
    fun isTermAsked(card: Flashcard, seed: Int): Boolean = when (this) {
        TERM_TO_DEFINITION -> false
        DEFINITION_TO_TERM -> true
        BOTH -> kotlin.random.Random(seed * 31 + card.sessionKey.hashCode()).nextBoolean()
    }
}

fun Flashcard.swappedSides(): Flashcard =
    copy(term = definition, definition = term, imageOnBack = !imageOnBack)
