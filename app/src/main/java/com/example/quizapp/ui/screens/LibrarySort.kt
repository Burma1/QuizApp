package com.example.quizapp.ui.screens

import com.example.quizapp.data.locale.StringResources
import com.example.quizapp.data.model.StudyModule
import java.text.Collator
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Порядок модулей ВНУТРИ папок библиотеки. Порядок самих папок сортировка не меняет. */
enum class ModuleSortOrder {
    /** По названию: от первой буквы к последней (А→Я, A→Z, α→ω, …). */
    NAME_ASC,

    /** По названию: от последней буквы к первой. */
    NAME_DESC,

    /** По дате создания: сначала старые. */
    CREATED_ASC,

    /** По дате создания: сначала новые. */
    CREATED_DESC,

    /** По дате последнего изменения: сначала старые. */
    MODIFIED_ASC,

    /** По дате последнего изменения: сначала новые. */
    MODIFIED_DESC;

    val isDateBased: Boolean
        get() = this != NAME_ASC && this != NAME_DESC

    val usesCreatedDate: Boolean
        get() = this == CREATED_ASC || this == CREATED_DESC

    fun label(s: StringResources): String = when (this) {
        NAME_ASC -> s.sortNameAsc
        NAME_DESC -> s.sortNameDesc
        CREATED_ASC -> s.sortCreatedOldest
        CREATED_DESC -> s.sortCreatedNewest
        MODIFIED_ASC -> s.sortModifiedOldest
        MODIFIED_DESC -> s.sortModifiedNewest
    }
}

/**
 * Ключ для сравнения названий: пропускает ведущие пробелы, знаки препинания, эмодзи и прочие
 * символы, не являющиеся буквой или цифрой, чтобы «📚 Физика» и «"Химия"» сортировались
 * по первой настоящей букве. Работает по code point, поэтому не ломает символы вне BMP.
 */
internal fun moduleSortKey(title: String): String {
    val trimmed = title.trim()
    var i = 0
    while (i < trimmed.length) {
        val cp = trimmed.codePointAt(i)
        if (Character.isLetterOrDigit(cp)) break
        i += Character.charCount(cp)
    }
    return if (i >= trimmed.length) trimmed else trimmed.substring(i)
}

/**
 * Сортирует модули выбранным способом. Сравнение названий идёт через [Collator] (ICU на Android):
 * он знает правила упорядочивания для любых письменностей — кириллицы, латиницы, греческого,
 * иврита, арабского, CJK и т.д., игнорирует регистр и учитывает диакритику.
 * При равенстве основного признака порядок определяется названием, затем id — результат стабилен.
 */
internal fun sortModules(
    modules: List<StudyModule>,
    order: ModuleSortOrder,
    locale: Locale
): List<StudyModule> {
    if (modules.size < 2) return modules

    val collator = Collator.getInstance(locale).apply {
        strength = Collator.SECONDARY
        decomposition = Collator.CANONICAL_DECOMPOSITION
    }
    val byName = Comparator<StudyModule> { a, b ->
        val byKey = collator.compare(moduleSortKey(a.title), moduleSortKey(b.title))
        if (byKey != 0) byKey else a.id.compareTo(b.id)
    }

    val comparator: Comparator<StudyModule> = when (order) {
        ModuleSortOrder.NAME_ASC -> byName
        ModuleSortOrder.NAME_DESC -> byName.reversed()
        ModuleSortOrder.CREATED_ASC -> compareBy<StudyModule> { it.createdTimestamp }.then(byName)
        ModuleSortOrder.CREATED_DESC -> compareByDescending<StudyModule> { it.createdTimestamp }.then(byName)
        ModuleSortOrder.MODIFIED_ASC -> compareBy<StudyModule> { it.lastModifiedTimestamp }.then(byName)
        ModuleSortOrder.MODIFIED_DESC -> compareByDescending<StudyModule> { it.lastModifiedTimestamp }.then(byName)
    }
    return modules.sortedWith(comparator)
}

/** Подпись с датой для строки модуля при сортировке по дате: «Создан: 12 нояб. 2026 г.». */
internal fun moduleDateLabel(
    module: StudyModule,
    order: ModuleSortOrder,
    s: StringResources,
    locale: Locale
): String? {
    if (!order.isDateBased) return null
    val timestamp = if (order.usesCreatedDate) module.createdTimestamp else module.lastModifiedTimestamp
    if (timestamp <= 0L) return null
    val formatted = DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(timestamp))
    val prefix = if (order.usesCreatedDate) s.createdOn else s.modifiedOn
    return "$prefix: $formatted"
}
