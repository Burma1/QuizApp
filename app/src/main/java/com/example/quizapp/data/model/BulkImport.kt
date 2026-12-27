package com.example.quizapp.data.model

data class CardMerge(
    val cards: List<Flashcard>,
    val added: Int,
    val duplicates: Int,
    val photosAttached: Int
)

/**
 * Добавляет [incoming] к [existing], пропуская повторы. Прогресс и id имеющихся карточек не меняются.
 * [imageId] должен давать одно значение для одинаковых картинок: у копий файла пути разные.
 */
fun mergeCards(
    existing: List<Flashcard>,
    incoming: List<Flashcard>,
    imageId: (Flashcard) -> Any? = { it.imagePath }
): CardMerge {
    fun key(card: Flashcard): Triple<String, String, Any?> {
        val term = card.term.trim().lowercase(java.util.Locale.ROOT)
        val definition = card.definition.trim().lowercase(java.util.Locale.ROOT)
        // Без текста на одной из сторон карточки различает только картинка
        return Triple(term, definition, if (term.isEmpty() || definition.isEmpty()) imageId(card) else null)
    }

    val result = existing.toMutableList()
    val positions = HashMap<Triple<String, String, Any?>, Int>()
    existing.forEachIndexed { index, card -> positions.putIfAbsent(key(card), index) }
    var added = 0
    var duplicates = 0
    var photos = 0
    for (card in incoming) {
        val index = positions[key(card)]
        if (index == null) {
            positions[key(card)] = result.size
            result.add(card)
            added++
        } else {
            duplicates++
            // Фото не должно пропадать из-за того, что такая же карточка без фото уже есть
            if (result[index].imagePath == null && card.imagePath != null) {
                result[index] = result[index].copy(imagePath = card.imagePath, imageOnBack = card.imageOnBack)
                photos++
            }
        }
    }
    return CardMerge(result, added, duplicates, photos)
}
