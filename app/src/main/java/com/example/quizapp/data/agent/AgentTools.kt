package com.example.quizapp.data.agent

import com.example.quizapp.data.model.CardMasteryStatus
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.StudyModule
import com.example.quizapp.data.model.TouchedModule
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Доступ агента к библиотеке. Реализуется репозиторием; в тестах можно подменить.
 */
interface AgentLibrary {
    fun modules(): List<StudyModule>

    /** Упорядоченный список папок (папка = category модуля, плюс пустые пользовательские папки). */
    fun folders(): List<String>

    /**
     * Атомарно применяет набор изменений за один проход сохранения.
     * @param upserts модули для создания/замены (по id)
     * @param deleteIds модули для удаления
     * @param undeleteIds id, которые нужно убрать из списка «удалённых» (нужно при отмене удаления)
     */
    fun applyBatch(upserts: List<StudyModule>, deleteIds: Set<String>, undeleteIds: Set<String> = emptySet())

    fun createFolder(name: String)

    fun renameFolder(oldName: String, newName: String)
}

/** Результат выполнения инструмента. */
data class ToolOutput(
    /** То, что увидит модель (JSON). */
    val content: String,
    /** Короткая строка для ленты действий в UI. */
    val summary: String,
    val isError: Boolean = false,
    val touched: List<TouchedModule> = emptyList(),
    /** Обратное действие; null — если инструмент ничего не менял. */
    val undo: (() -> Unit)? = null
)

/** Что показать пользователю перед опасным действием. */
data class AgentApprovalRequest(
    val title: String,
    val details: List<String>
)

/**
 * Набор инструментов агента-репетитора: чтение папок/модулей/карточек, поиск,
 * создание и пакетное редактирование. Все записывающие инструменты принимают массивы,
 * поэтому с 10 модулями агент работает за один-два вызова.
 */
class AgentToolbox(
    private val library: AgentLibrary,
    /** Картинки, доступные в этом запуске (фото пользователя, сгенерированные). null — работа без картинок. */
    private val images: AgentImageBank? = null
) {

    companion object {
        const val DEFAULT_FOLDER = "Пользовательские"
        const val GENERAL_FOLDER = "Общее"

        /** Удаление такого количества карточек за один вызов требует подтверждения. */
        const val BULK_DELETE_THRESHOLD = 10

        private const val RESULT_CHAR_BUDGET = 20_000
        private const val MAX_LIST_LIMIT = 100
        private const val MAX_MODULES_PER_READ = 25
    }

    val specs: List<AgentToolSpec> = buildSpecs()

    /** Человекочитаемое название шага для ленты действий. */
    fun describe(call: AgentPart.ToolCall): String {
        val a = call.args
        return when (call.name) {
            "list_folders" -> "Смотрю структуру библиотеки"
            "list_modules" -> {
                val folder = a.strOrNull("folder")
                if (folder != null) "Просматриваю модули папки «$folder»" else "Просматриваю список модулей"
            }
            "get_modules" -> "Читаю модули (${stringList(a, "module_ids").size})"
            "search_cards" -> {
                val q = a.strOrNull("query").orEmpty()
                "Ищу «$q» в карточках"
            }
            "create_modules" -> "Создаю модули (${arrayArg(a, "modules")?.length() ?: 0})"
            "add_cards" -> "Добавляю карточки (${countNested(arrayArg(a, "additions"), "cards")})"
            "update_cards" -> "Редактирую карточки (${arrayArg(a, "updates")?.length() ?: 0})"
            "delete_cards" -> "Удаляю карточки (${countNested(arrayArg(a, "deletions"), "card_ids")})"
            "update_modules" -> "Обновляю модули (${arrayArg(a, "updates")?.length() ?: 0})"
            "create_folder" -> {
                val n = a.strOrNull("name").orEmpty()
                "Создаю папку «$n»"
            }
            "rename_folder" -> {
                val o = a.strOrNull("old_name").orEmpty()
                val n = a.strOrNull("new_name").orEmpty()
                "Переименовываю папку «$o» → «$n»"
            }
            "delete_modules" -> "Удаляю модули (${stringList(a, "module_ids").size})"
            "generate_image" -> "Генерирую картинку"
            else -> call.name
        }
    }

    /** Нужно ли подтверждение пользователя для этого вызова. null — не нужно. */
    fun approvalFor(call: AgentPart.ToolCall): AgentApprovalRequest? {
        val a = call.args
        val all = library.modules()
        when (call.name) {
            "delete_modules" -> {
                val lines = mutableListOf<String>()
                var found = 0
                for (ref in stringList(a, "module_ids")) {
                    val r = resolveModule(ref, all)
                    if (r is Resolved.Found) {
                        found++
                        lines.add("«${r.module.title}» — ${r.module.cards.size} карточек")
                    }
                }
                if (found == 0) return null
                return AgentApprovalRequest(
                    title = "Удалить модули ($found)?",
                    details = lines
                )
            }
            "delete_cards" -> {
                val lines = mutableListOf<String>()
                var total = 0
                val deletions = arrayArg(a, "deletions")
                if (deletions != null) {
                    for (i in 0 until deletions.length()) {
                        val item = deletions.optJSONObject(i) ?: continue
                        val ref = item.strOrNull("module_id") ?: item.strOrNull("module_title") ?: continue
                        val count = stringList(item, "card_ids").size
                        total += count
                        val r = resolveModule(ref, all)
                        val title = if (r is Resolved.Found) r.module.title else ref
                        lines.add("«$title» — $count карточек")
                    }
                }
                if (total < BULK_DELETE_THRESHOLD) return null
                return AgentApprovalRequest(
                    title = "Удалить карточки ($total)?",
                    details = lines
                )
            }
        }
        return null
    }

    /** Выполняет инструмент. Не бросает исключений для ожидаемых ошибок — возвращает isError. */
    fun execute(call: AgentPart.ToolCall): ToolOutput {
        val a = call.args
        return when (call.name) {
            "list_folders" -> listFolders()
            "list_modules" -> listModules(a)
            "get_modules" -> getModules(a)
            "search_cards" -> searchCards(a)
            "create_modules" -> createModules(a)
            "add_cards" -> addCards(a)
            "update_cards" -> updateCards(a)
            "delete_cards" -> deleteCards(a)
            "update_modules" -> updateModules(a)
            "create_folder" -> createFolder(a)
            "rename_folder" -> renameFolder(a)
            "delete_modules" -> deleteModules(a)
            "generate_image" -> err("generate_image выполняется только через executeSuspend.")
            else -> err("Неизвестный инструмент «${call.name}». Доступные: ${specs.joinToString(", ") { it.name }}")
        }
    }

    /** Как [execute], но умеет и асинхронные инструменты (генерация картинки — сетевой запрос). */
    suspend fun executeSuspend(call: AgentPart.ToolCall): ToolOutput =
        if (call.name == "generate_image") generateImage(call.args) else execute(call)

    private suspend fun generateImage(a: JSONObject): ToolOutput {
        val bank = images ?: return err("Генерация картинок недоступна.")
        val prompt = a.strOrNull("prompt") ?: return err("Нужен prompt — описание картинки.")
        val quote = a.strOrNull("user_request")
            ?: return err("Нужен user_request — дословная цитата из сообщения пользователя, где он просит сгенерировать картинки.")
        return when (val r = bank.generate(prompt, quote)) {
            is AgentImageBank.GenerationResult.Ok -> ToolOutput(
                content = JSONObject()
                    .put("image_ref", r.ref)
                    .put("note", "Картинка готова. Укажи image_ref=\"${r.ref}\" в нужной карточке (add_cards / create_modules / update_cards).")
                    .toString(),
                summary = "Картинка сгенерирована (${r.ref})"
            )
            is AgentImageBank.GenerationResult.Failed -> err(r.message)
        }
    }

    private fun listFolders(): ToolOutput {
        val mods = library.modules()
        val names = (library.folders() + mods.map { folderOf(it) })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
        val arr = JSONArray()
        for (name in names) {
            val inFolder = mods.filter { folderOf(it).equals(name, ignoreCase = true) }
            arr.put(
                JSONObject()
                    .put("name", name)
                    .put("modules", inFolder.size)
                    .put("cards", inFolder.sumOf { it.cards.size })
            )
        }
        val out = JSONObject()
            .put("folders", arr)
            .put("total_modules", mods.size)
            .put("total_cards", mods.sumOf { it.cards.size })
        return ToolOutput(out.toString(), "Папок: ${names.size}, модулей: ${mods.size}")
    }

    private fun listModules(a: JSONObject): ToolOutput {
        val folder = a.strOrNull("folder")
        val query = a.strOrNull("query")
        val source = a.strOrNull("source")?.lowercase() ?: "all"
        val sort = a.strOrNull("sort")?.lowercase() ?: "library"
        val limit = a.optInt("limit", 50).coerceIn(1, MAX_LIST_LIMIT)
        val offset = a.optInt("offset", 0).coerceAtLeast(0)

        var mods = library.modules()
        if (folder != null) {
            val known = (library.folders() + mods.map { folderOf(it) }).distinctBy { it.lowercase() }
            if (known.none { it.equals(folder, ignoreCase = true) }) {
                return err("Папка «$folder» не найдена. Существующие папки: ${known.joinToString(", ") { "«$it»" }}")
            }
            mods = mods.filter { folderOf(it).equals(folder, ignoreCase = true) }
        }
        if (query != null) {
            mods = mods.filter {
                it.title.contains(query, ignoreCase = true) || it.description.contains(query, ignoreCase = true)
            }
        }
        mods = when (source) {
            "user" -> mods.filter { !isBuiltin(it) }
            "builtin" -> mods.filter { isBuiltin(it) }
            else -> mods
        }
        mods = when (sort) {
            "title" -> mods.sortedBy { it.title.lowercase() }
            "size" -> mods.sortedByDescending { it.cards.size }
            "progress" -> mods.sortedBy { it.completionPercent }
            "recent" -> mods.sortedByDescending { it.lastActivityTimestamp }
            else -> mods
        }

        val page = mods.drop(offset).take(limit)
        val arr = JSONArray()
        page.forEach { arr.put(moduleBrief(it)) }
        val out = JSONObject()
            .put("total", mods.size)
            .put("offset", offset)
            .put("returned", page.size)
            .put("has_more", offset + page.size < mods.size)
            .put("modules", arr)
        return ToolOutput(out.toString(), "Найдено модулей: ${mods.size}")
    }

    private fun getModules(a: JSONObject): ToolOutput {
        val refs = stringList(a, "module_ids")
        if (refs.isEmpty()) return err("Нужен module_ids — массив id модулей (получи их через list_modules).")

        val offset = a.optInt("card_offset", 0).coerceAtLeast(0)
        val defaultLimit = if (refs.size <= 3) 40 else 20
        val limit = a.optInt("card_limit", defaultLimit).coerceIn(1, 200)
        val filter = a.strOrNull("card_filter")?.lowercase() ?: "all"
        val withDefinitions = a.optBoolean("include_definitions", true)

        val all = library.modules()
        val modulesArr = JSONArray()
        val problems = JSONArray()
        var budget = RESULT_CHAR_BUDGET
        var cardsShown = 0
        var modulesRead = 0

        for (ref in refs.take(MAX_MODULES_PER_READ)) {
            val resolved = resolveModule(ref, all)
            if (resolved is Resolved.Failed) {
                problems.put(resolved.message)
            } else if (resolved is Resolved.Found) {
                val m = resolved.module
                val filtered = m.cards.filter { matchesFilter(it, filter) }
                val page = filtered.drop(offset).take(limit)
                val items = JSONArray()
                var shown = 0
                for (c in page) {
                    if (budget <= 0) break
                    val cj = cardJson(c, withDefinitions)
                    budget -= cj.toString().length
                    items.put(cj)
                    shown++
                }
                val mj = moduleBrief(m)
                    .put("cards_matching_filter", filtered.size)
                    .put("card_offset", offset)
                    .put("cards_returned", shown)
                if (offset + shown < filtered.size) {
                    mj.put("next_card_offset", offset + shown)
                }
                mj.put("items", items)
                modulesArr.put(mj)
                cardsShown += shown
                modulesRead++
            }
        }
        if (refs.size > MAX_MODULES_PER_READ) {
            problems.put("За один вызов читается не более $MAX_MODULES_PER_READ модулей — остальные запроси отдельным вызовом.")
        }

        val out = JSONObject().put("modules", modulesArr)
        if (problems.length() > 0) out.put("problems", problems)
        val isError = modulesRead == 0
        return ToolOutput(
            content = out.toString(),
            summary = "Прочитано модулей: $modulesRead, карточек: $cardsShown",
            isError = isError
        )
    }

    private fun searchCards(a: JSONObject): ToolOutput {
        val query = a.strOrNull("query") ?: return err("Нужен query — строка для поиска.")
        val limit = a.optInt("limit", 30).coerceIn(1, 100)
        val folder = a.strOrNull("folder")
        val moduleRefs = stringList(a, "module_ids")

        val all = library.modules()
        var scope = all
        if (folder != null) {
            scope = scope.filter { folderOf(it).equals(folder, ignoreCase = true) }
        }
        if (moduleRefs.isNotEmpty()) {
            val ids = mutableSetOf<String>()
            for (ref in moduleRefs) {
                val r = resolveModule(ref, all)
                if (r is Resolved.Found) ids.add(r.module.id)
            }
            scope = scope.filter { it.id in ids }
        }

        val hits = JSONArray()
        var total = 0
        for (m in scope) {
            for (c in m.cards) {
                val match = c.term.contains(query, ignoreCase = true) ||
                    c.definition.contains(query, ignoreCase = true) ||
                    (c.exampleSentence?.contains(query, ignoreCase = true) == true)
                if (match) {
                    total++
                    if (hits.length() < limit) {
                        hits.put(
                            JSONObject()
                                .put("module_id", m.id)
                                .put("module_title", m.title)
                                .put("card_id", c.id)
                                .put("term", c.term)
                                .put("definition", c.definition.take(160))
                        )
                    }
                }
            }
        }
        val out = JSONObject()
            .put("total_matches", total)
            .put("returned", hits.length())
            .put("hits", hits)
        return ToolOutput(out.toString(), "Найдено карточек: $total")
    }

    private fun createModules(a: JSONObject): ToolOutput {
        val specsArr = arrayArg(a, "modules") ?: return err("Нужен массив modules: [{title, folder?, description?, cards?}].")
        if (specsArr.length() == 0) return err("Массив modules пуст.")

        val batch = Batch(library)
        val created = JSONArray()
        val problems = JSONArray()
        var totalCards = 0
        val existing = library.modules()

        for (i in 0 until specsArr.length()) {
            val s = specsArr.optJSONObject(i)
            val title = s?.strOrNull("title")
            if (s == null || title == null) {
                problems.put("modules[$i]: не указан title")
            } else {
                val folder = canonicalFolder(s.strOrNull("folder") ?: DEFAULT_FOLDER)
                ensureFolder(folder)
                val id = "user_" + UUID.randomUUID().toString()
                val parsed = parseCards(arrayArg(s, "cards"), id)
                val module = StudyModule(
                    id = id,
                    title = title,
                    description = s.rawStr("description")?.trim()?.ifBlank { null } ?: "Создано в диалоге с Репетитором",
                    category = folder,
                    author = "Вы & Репетитор",
                    isVerified = false,
                    colorHex = 0xFF16A34A,
                    cards = parsed.cards
                )
                batch.put(module)
                totalCards += parsed.cards.size
                val entry = JSONObject()
                    .put("module_id", id)
                    .put("title", title)
                    .put("folder", folder)
                    .put("cards", parsed.cards.size)
                if (parsed.invalid > 0) entry.put("skipped_invalid_cards", parsed.invalid)
                if (parsed.imageProblems.isNotEmpty()) entry.put("image_problems", JSONArray(parsed.imageProblems))
                if (existing.any { it.title.equals(title, ignoreCase = true) }) {
                    entry.put("warning", "Модуль с таким названием уже существовал — создан ещё один.")
                }
                created.put(entry)
            }
        }

        val undo = batch.commit()
        val out = JSONObject().put("created", created)
        if (problems.length() > 0) out.put("problems", problems)
        return ToolOutput(
            content = out.toString(),
            summary = "Создано модулей: ${created.length()}, карточек: $totalCards",
            isError = created.length() == 0,
            touched = batch.touched(),
            undo = undo
        )
    }

    private fun addCards(a: JSONObject): ToolOutput {
        val items = arrayArg(a, "additions") ?: return err("Нужен массив additions: [{module_id, cards:[{term, definition, example?}]}].")
        if (items.length() == 0) return err("Массив additions пуст.")

        val batch = Batch(library)
        val all = library.modules()
        val results = JSONArray()
        val problems = JSONArray()
        var added = 0

        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i)
            val ref = item?.strOrNull("module_id") ?: item?.strOrNull("module_title")
            if (item == null || ref == null) {
                problems.put("additions[$i]: не указан module_id")
            } else {
                val resolved = resolveModule(ref, all)
                val mod = if (resolved is Resolved.Found) batch.get(resolved.module.id) else null
                if (mod == null) {
                    problems.put((resolved as? Resolved.Failed)?.message ?: "Модуль «$ref» не найден")
                } else {
                    val parsed = parseCards(arrayArg(item, "cards"), mod.id)
                    val knownTerms = mod.cards.map { it.term.trim().lowercase() }.toMutableSet()
                    val toAdd = mutableListOf<Flashcard>()
                    val skipped = JSONArray()
                    for (c in parsed.cards) {
                        if (knownTerms.add(c.term.trim().lowercase())) toAdd.add(c) else skipped.put(c.term)
                    }
                    val updated = mod.copy(cards = mod.cards + toAdd)
                    batch.put(updated)
                    added += toAdd.size
                    val entry = JSONObject()
                        .put("module_id", mod.id)
                        .put("title", mod.title)
                        .put("added", toAdd.size)
                        .put("total_cards", updated.cards.size)
                    if (skipped.length() > 0) entry.put("skipped_duplicate_terms", skipped)
                    if (parsed.invalid > 0) entry.put("skipped_invalid_cards", parsed.invalid)
                    if (parsed.imageProblems.isNotEmpty()) entry.put("image_problems", JSONArray(parsed.imageProblems))
                    results.put(entry)
                }
            }
        }

        val undo = batch.commit()
        val out = JSONObject().put("results", results)
        if (problems.length() > 0) out.put("problems", problems)
        return ToolOutput(
            content = out.toString(),
            summary = "Добавлено карточек: $added" + (if (problems.length() > 0) ", ошибок: ${problems.length()}" else ""),
            isError = results.length() == 0,
            touched = batch.touched(),
            undo = undo
        )
    }

    private fun updateCards(a: JSONObject): ToolOutput {
        val items = arrayArg(a, "updates") ?: return err("Нужен массив updates: [{module_id, card_id, term?, definition?, example?}].")
        if (items.length() == 0) return err("Массив updates пуст.")

        val batch = Batch(library)
        val all = library.modules()
        val problems = JSONArray()
        var updatedCount = 0
        var unchanged = 0
        val perModule = LinkedHashMap<String, Int>()

        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i)
            val ref = item?.strOrNull("module_id") ?: item?.strOrNull("module_title")
            if (item == null || ref == null) {
                problems.put("updates[$i]: не указан module_id")
            } else {
                val resolved = resolveModule(ref, all)
                val mod = if (resolved is Resolved.Found) batch.get(resolved.module.id) else null
                if (mod == null) {
                    problems.put((resolved as? Resolved.Failed)?.message ?: "Модуль «$ref» не найден")
                } else {
                    val card = findCard(mod, item.strOrNull("card_id") ?: item.strOrNull("current_term"))
                    if (card == null) {
                        problems.put("updates[$i]: карточка не найдена в «${mod.title}» (card_id=${item.strOrNull("card_id")})")
                    } else {
                        val newTerm = item.strOrNull("term") ?: card.term
                        val newDef = item.strOrNull("definition") ?: card.definition
                        val newExample = if (item.has("example")) {
                            item.rawStr("example")?.trim()?.ifBlank { null }
                        } else {
                            card.exampleSentence
                        }
                        var newImagePath = card.imagePath
                        var newOnBack = card.imageOnBack
                        val imageRef = item.strOrNull("image_ref")
                        if (item.optBoolean("remove_image", false)) {
                            newImagePath = null
                            newOnBack = false
                        } else if (imageRef != null) {
                            val saved = images?.persist(imageRef)
                            if (saved == null) {
                                problems.put("updates[$i]: image_ref «$imageRef» не найден. Доступные ссылки: ${availableRefsText()}")
                            } else {
                                newImagePath = saved
                            }
                        }
                        item.strOrNull("image_side")?.let { side ->
                            if (newImagePath != null) newOnBack = side.equals("back", ignoreCase = true)
                        }
                        if (newTerm == card.term && newDef == card.definition && newExample == card.exampleSentence &&
                            newImagePath == card.imagePath && newOnBack == card.imageOnBack
                        ) {
                            unchanged++
                        } else {
                            val newCards = mod.cards.map {
                                if (it.id == card.id) {
                                    it.copy(
                                        term = newTerm,
                                        definition = newDef,
                                        exampleSentence = newExample,
                                        imagePath = newImagePath,
                                        imageOnBack = newOnBack
                                    )
                                } else it
                            }
                            batch.put(mod.copy(cards = newCards))
                            updatedCount++
                            perModule[mod.id] = (perModule[mod.id] ?: 0) + 1
                        }
                    }
                }
            }
        }

        val undo = batch.commit()
        val out = JSONObject()
            .put("updated", updatedCount)
            .put("unchanged", unchanged)
            .put("modules_affected", perModule.size)
        if (problems.length() > 0) out.put("problems", problems)
        return ToolOutput(
            content = out.toString(),
            summary = "Изменено карточек: $updatedCount в модулях: ${perModule.size}" +
                (if (problems.length() > 0) ", ошибок: ${problems.length()}" else ""),
            isError = updatedCount == 0 && unchanged == 0,
            touched = batch.touched(),
            undo = undo
        )
    }

    private fun deleteCards(a: JSONObject): ToolOutput {
        val items = arrayArg(a, "deletions") ?: return err("Нужен массив deletions: [{module_id, card_ids:[...]}].")
        if (items.length() == 0) return err("Массив deletions пуст.")

        val batch = Batch(library)
        val all = library.modules()
        val problems = JSONArray()
        var deleted = 0

        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i)
            val ref = item?.strOrNull("module_id") ?: item?.strOrNull("module_title")
            if (item == null || ref == null) {
                problems.put("deletions[$i]: не указан module_id")
            } else {
                val resolved = resolveModule(ref, all)
                val mod = if (resolved is Resolved.Found) batch.get(resolved.module.id) else null
                if (mod == null) {
                    problems.put((resolved as? Resolved.Failed)?.message ?: "Модуль «$ref» не найден")
                } else {
                    val toRemove = mutableSetOf<String>()
                    for (cardRef in stringList(item, "card_ids")) {
                        val c = findCard(mod, cardRef)
                        if (c != null) toRemove.add(c.id) else problems.put("В «${mod.title}» нет карточки «$cardRef»")
                    }
                    if (toRemove.isNotEmpty()) {
                        batch.put(mod.copy(cards = mod.cards.filter { it.id !in toRemove }))
                        deleted += toRemove.size
                    }
                }
            }
        }

        val undo = batch.commit()
        val out = JSONObject().put("deleted", deleted)
        if (problems.length() > 0) out.put("problems", problems)
        return ToolOutput(
            content = out.toString(),
            summary = "Удалено карточек: $deleted",
            isError = deleted == 0,
            touched = batch.touched(),
            undo = undo
        )
    }

    private fun updateModules(a: JSONObject): ToolOutput {
        val items = arrayArg(a, "updates") ?: return err("Нужен массив updates: [{module_id, title?, description?, folder?}].")
        if (items.length() == 0) return err("Массив updates пуст.")

        val batch = Batch(library)
        val all = library.modules()
        val results = JSONArray()
        val problems = JSONArray()

        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i)
            val ref = item?.strOrNull("module_id") ?: item?.strOrNull("module_title")
            if (item == null || ref == null) {
                problems.put("updates[$i]: не указан module_id")
            } else {
                val resolved = resolveModule(ref, all)
                val mod = if (resolved is Resolved.Found) batch.get(resolved.module.id) else null
                if (mod == null) {
                    problems.put((resolved as? Resolved.Failed)?.message ?: "Модуль «$ref» не найден")
                } else {
                    val newTitle = item.strOrNull("title") ?: mod.title
                    val newDescription = if (item.has("description")) item.rawStr("description").orEmpty().trim() else mod.description
                    val requestedFolder = item.strOrNull("folder")
                    val newFolder = if (requestedFolder != null) canonicalFolder(requestedFolder) else mod.category
                    if (requestedFolder != null) ensureFolder(newFolder)
                    batch.put(mod.copy(title = newTitle, description = newDescription, category = newFolder))
                    results.put(
                        JSONObject()
                            .put("module_id", mod.id)
                            .put("title", newTitle)
                            .put("folder", newFolder)
                    )
                }
            }
        }

        val undo = batch.commit()
        val out = JSONObject().put("updated", results)
        if (problems.length() > 0) out.put("problems", problems)
        return ToolOutput(
            content = out.toString(),
            summary = "Обновлено модулей: ${results.length()}" + (if (problems.length() > 0) ", ошибок: ${problems.length()}" else ""),
            isError = results.length() == 0,
            touched = batch.touched(),
            undo = undo
        )
    }

    private fun createFolder(a: JSONObject): ToolOutput {
        val name = a.strOrNull("name") ?: return err("Нужен name — название папки.")
        val existing = library.folders().firstOrNull { it.equals(name, ignoreCase = true) }
        if (existing != null) {
            return ToolOutput(
                JSONObject().put("note", "Папка «$existing» уже существует.").toString(),
                "Папка «$existing» уже есть"
            )
        }
        library.createFolder(name)
        return ToolOutput(
            JSONObject().put("created", name).toString(),
            "Создана папка «$name»"
        )
    }

    private fun renameFolder(a: JSONObject): ToolOutput {
        val oldInput = a.strOrNull("old_name") ?: return err("Нужен old_name.")
        val newName = a.strOrNull("new_name") ?: return err("Нужен new_name.")
        val folders = library.folders()
        val oldName = folders.firstOrNull { it.equals(oldInput, ignoreCase = true) }
            ?: return err("Папка «$oldInput» не найдена. Существующие: ${folders.joinToString(", ") { "«$it»" }}")
        if (oldName.equals(newName, ignoreCase = true)) {
            return err("Новое имя совпадает со старым.")
        }
        if (folders.any { it.equals(newName, ignoreCase = true) }) {
            return err("Папка «$newName» уже существует. Чтобы объединить папки, перенеси модули через update_modules.")
        }
        val affected = library.modules().filter { folderOf(it).equals(oldName, ignoreCase = true) }
        library.renameFolder(oldName, newName)
        val undo: () -> Unit = { library.renameFolder(newName, oldName) }
        return ToolOutput(
            content = JSONObject().put("renamed", oldName).put("to", newName).put("modules_moved", affected.size).toString(),
            summary = "Папка «$oldName» → «$newName» (модулей: ${affected.size})",
            touched = affected.map { TouchedModule(it.id, it.title) },
            undo = undo
        )
    }

    private fun deleteModules(a: JSONObject): ToolOutput {
        val refs = stringList(a, "module_ids")
        if (refs.isEmpty()) return err("Нужен module_ids — массив id модулей.")

        val all = library.modules()
        val snapshots = mutableListOf<StudyModule>()
        val problems = JSONArray()
        for (ref in refs) {
            val r = resolveModule(ref, all)
            if (r is Resolved.Found) {
                if (snapshots.none { it.id == r.module.id }) snapshots.add(r.module)
            } else if (r is Resolved.Failed) {
                problems.put(r.message)
            }
        }
        if (snapshots.isEmpty()) {
            return ToolOutput(
                JSONObject().put("error", "Ни один модуль не найден").put("problems", problems).toString(),
                "Модули не найдены",
                isError = true
            )
        }
        val ids = snapshots.map { it.id }.toSet()
        library.applyBatch(emptyList(), ids)
        val undo: () -> Unit = { library.applyBatch(snapshots, emptySet(), ids) }
        val out = JSONObject()
            .put("deleted", JSONArray().apply { snapshots.forEach { put(it.title) } })
        if (problems.length() > 0) out.put("problems", problems)
        return ToolOutput(
            content = out.toString(),
            summary = "Удалено модулей: ${snapshots.size}",
            undo = undo
        )
    }

    /**
     * Рабочая копия для пакетной правки: несколько операций над одним модулем накапливаются
     * и применяются одним вызовом [AgentLibrary.applyBatch]; из «до»-состояния строится undo.
     */
    private class Batch(private val library: AgentLibrary) {
        private val before = HashMap<String, StudyModule>()
        private val working = LinkedHashMap<String, StudyModule>()

        fun get(id: String): StudyModule? =
            working[id] ?: library.modules().firstOrNull { it.id == id }

        fun put(module: StudyModule) {
            if (!before.containsKey(module.id) && !working.containsKey(module.id)) {
                val original = library.modules().firstOrNull { it.id == module.id }
                if (original != null) before[module.id] = original
            }
            working[module.id] = module
        }

        fun touched(): List<TouchedModule> = working.values.map { TouchedModule(it.id, it.title) }

        fun commit(): (() -> Unit)? {
            if (working.isEmpty()) return null
            val upserts = working.values.toList()
            library.applyBatch(upserts, emptySet())
            val restores = before.values.toList()
            val createdIds = working.keys.filter { !before.containsKey(it) }.toSet()
            return { library.applyBatch(restores, createdIds) }
        }
    }

    private sealed class Resolved {
        data class Found(val module: StudyModule) : Resolved()
        data class Failed(val message: String) : Resolved()
    }

    private class ParsedCards(
        val cards: List<Flashcard>,
        val invalid: Int,
        val imageProblems: List<String> = emptyList()
    )

    private fun availableRefsText(): String =
        images?.listing()?.takeIf { it.isNotEmpty() }?.joinToString(", ") { it.first } ?: "нет (пользователь не прикрепил фото)"

    private fun isBuiltin(m: StudyModule) = m.id.startsWith("seed_")

    private fun folderOf(m: StudyModule): String = m.category.trim().ifBlank { GENERAL_FOLDER }

    private fun canonicalFolder(name: String): String =
        library.folders().firstOrNull { it.equals(name.trim(), ignoreCase = true) } ?: name.trim()

    private fun ensureFolder(name: String) {
        if (library.folders().none { it.equals(name, ignoreCase = true) }) {
            library.createFolder(name)
        }
    }

    /** Ищет модуль по id, затем по точному названию, затем по вхождению в название. */
    private fun resolveModule(ref: String, all: List<StudyModule>): Resolved {
        val r = ref.trim()
        if (r.isBlank()) return Resolved.Failed("Не указан module_id")
        all.firstOrNull { it.id == r }?.let { return Resolved.Found(it) }

        val exact = all.filter { it.title.equals(r, ignoreCase = true) }
        if (exact.size == 1) return Resolved.Found(exact[0])
        if (exact.size > 1) {
            return Resolved.Failed("Название «$r» неоднозначно (${exact.size} модулей) — используй module_id из list_modules.")
        }
        val partial = all.filter { it.title.contains(r, ignoreCase = true) }
        if (partial.size == 1) return Resolved.Found(partial[0])
        if (partial.size > 1) {
            val names = partial.take(5).joinToString(", ") { "«${it.title}»" }
            return Resolved.Failed("Под «$r» подходит несколько модулей ($names) — используй module_id.")
        }
        return Resolved.Failed("Модуль «$r» не найден — проверь id через list_modules.")
    }

    /** Карточка по id; если id не подошёл — по точному совпадению термина (если оно единственное). */
    private fun findCard(mod: StudyModule, ref: String?): Flashcard? {
        val r = ref?.trim().orEmpty()
        if (r.isBlank()) return null
        mod.cards.firstOrNull { it.id == r }?.let { return it }
        val byTerm = mod.cards.filter { it.term.trim().equals(r, ignoreCase = true) }
        return if (byTerm.size == 1) byTerm[0] else null
    }

    private fun parseCards(arr: JSONArray?, moduleId: String): ParsedCards {
        if (arr == null) return ParsedCards(emptyList(), 0)
        val cards = mutableListOf<Flashcard>()
        val imageProblems = mutableListOf<String>()
        var invalid = 0
        for (i in 0 until arr.length()) {
            val c = arr.optJSONObject(i)
            if (c == null) {
                invalid++
            } else {
                val term = c.optString("term").ifBlank { c.optString("front") }.trim()
                val def = c.optString("definition").ifBlank { c.optString("back") }.trim()
                val ex = c.optString("example").ifBlank { c.optString("example_sentence") }.trim().ifBlank { null }
                if (term.isBlank() || def.isBlank()) {
                    invalid++
                } else {
                    // По умолчанию карточка без картинки: путь появляется только при явном image_ref.
                    var imagePath: String? = null
                    val imageRef = c.strOrNull("image_ref")
                    if (imageRef != null) {
                        imagePath = images?.persist(imageRef)
                        if (imagePath == null) {
                            imageProblems.add(
                                "image_ref «$imageRef» не найден — карточка «$term» создана без картинки. " +
                                    "Доступные ссылки: ${availableRefsText()}"
                            )
                        }
                    }
                    val onBack = imagePath != null && c.strOrNull("image_side").equals("back", ignoreCase = true)
                    cards.add(
                        Flashcard(
                            id = UUID.randomUUID().toString(),
                            moduleId = moduleId,
                            term = term,
                            definition = def,
                            exampleSentence = ex,
                            imagePath = imagePath,
                            imageOnBack = onBack
                        )
                    )
                }
            }
        }
        return ParsedCards(cards, invalid, imageProblems)
    }

    private fun matchesFilter(c: Flashcard, filter: String): Boolean = when (filter) {
        "not_studied" -> c.status == CardMasteryStatus.NOT_STUDIED
        "learning" -> c.status == CardMasteryStatus.LEARNING
        "mastered" -> c.status == CardMasteryStatus.MASTERED
        "starred" -> c.isStarred
        "needs_review" -> c.needsReview || c.status == CardMasteryStatus.LEARNING
        else -> true
    }

    private fun cardJson(c: Flashcard, withDefinition: Boolean): JSONObject {
        val o = JSONObject()
        o.put("id", c.id)
        o.put("term", c.term)
        if (withDefinition) {
            o.put("definition", c.definition)
            val ex = c.exampleSentence
            if (!ex.isNullOrBlank()) o.put("example", ex)
        }
        o.put(
            "status",
            when (c.status) {
                CardMasteryStatus.MASTERED -> "mastered"
                CardMasteryStatus.LEARNING -> "learning"
                CardMasteryStatus.NOT_STUDIED -> "not_studied"
            }
        )
        if (c.isStarred) o.put("starred", true)
        if (c.needsReview) o.put("needs_review", true)
        if (c.hasImage) {
            o.put("has_image", true)
            o.put("image_side", if (c.imageOnBack) "back" else "front")
        }
        return o
    }

    private fun moduleBrief(m: StudyModule): JSONObject {
        val o = JSONObject()
        o.put("id", m.id)
        o.put("title", m.title)
        o.put("folder", folderOf(m))
        o.put("source", if (isBuiltin(m)) "builtin" else "user")
        o.put("cards", m.cards.size)
        o.put("mastered", m.masteredCount)
        o.put("learning", m.learningCount)
        o.put("not_studied", m.notStudiedCount)
        o.put("progress_percent", m.completionPercent)
        if (m.description.isNotBlank()) o.put("description", m.description.take(100))
        return o
    }

    private fun err(message: String): ToolOutput =
        ToolOutput(JSONObject().put("error", message).toString(), message.take(120), isError = true)

    private fun JSONObject.strOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).trim().ifBlank { null }
    }

    /** Сырая строка (без превращения пустой в null) — нужна, чтобы отличить «очистить» от «не менять». */
    private fun JSONObject.rawStr(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key)
    }

    private fun arrayArg(a: JSONObject, key: String): JSONArray? {
        a.optJSONArray(key)?.let { return it }
        a.optJSONObject(key)?.let { return JSONArray().put(it) }
        val s = a.optString(key).trim()
        if (s.startsWith("[")) {
            try {
                return JSONArray(s)
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun stringList(a: JSONObject, key: String): List<String> {
        val arr = a.optJSONArray(key)
        if (arr != null) {
            return (0 until arr.length()).map { arr.optString(it).trim() }.filter { it.isNotBlank() }
        }
        val single = a.optString(key).trim()
        if (single.isBlank()) return emptyList()
        if (single.startsWith("[")) {
            try {
                val parsed = JSONArray(single)
                return (0 until parsed.length()).map { parsed.optString(it).trim() }.filter { it.isNotBlank() }
            } catch (_: Exception) {
            }
        }
        return listOf(single)
    }

    private fun countNested(arr: JSONArray?, key: String): Int {
        if (arr == null) return 0
        var n = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            n += o.optJSONArray(key)?.length() ?: 0
        }
        return n
    }

    private fun strP(desc: String) = JSONObject().put("type", "string").put("description", desc)

    private fun intP(desc: String) = JSONObject().put("type", "integer").put("description", desc)

    private fun boolP(desc: String) = JSONObject().put("type", "boolean").put("description", desc)

    private fun enumP(desc: String, vararg values: String): JSONObject {
        val e = JSONArray()
        values.forEach { e.put(it) }
        return JSONObject().put("type", "string").put("description", desc).put("enum", e)
    }

    private fun arrP(items: JSONObject, desc: String) =
        JSONObject().put("type", "array").put("description", desc).put("items", items)

    private fun objP(vararg props: Pair<String, JSONObject>, required: List<String> = emptyList()): JSONObject {
        val properties = JSONObject()
        for (p in props) properties.put(p.first, p.second)
        val o = JSONObject().put("type", "object").put("properties", properties)
        if (required.isNotEmpty()) {
            val req = JSONArray()
            required.forEach { req.put(it) }
            o.put("required", req)
        }
        return o
    }

    private fun buildSpecs(): List<AgentToolSpec> {
        val cardInput = objP(
            "term" to strP("Short term or question (1-5 words)."),
            "definition" to strP("Clear, complete definition or answer (1-2 sentences)."),
            "example" to strP("Optional usage example."),
            "image_ref" to strP(
                "OMIT by default: cards have NO image. Set only when the user explicitly asked for pictures on cards. " +
                    "Value is a reference to a photo the user attached (photo_1, photo_2, ...) or to an image made by generate_image (gen_1, ...)."
            ),
            "image_side" to enumP("Side of the card that shows the image (default front, i.e. next to the term).", "front", "back"),
            required = listOf("term", "definition")
        )
        val moduleIdsParam = arrP(strP("Module id."), "Module ids (from list_modules).")

        return listOf(
            AgentToolSpec(
                name = "list_folders",
                description = "List all library folders with module and card counts plus library totals. " +
                    "Call this first to understand how the library is organised. A folder is the 'folder' (category) of a module.",
                parameters = objP()
            ),
            AgentToolSpec(
                name = "list_modules",
                description = "List modules (brief: id, title, folder, card counts, progress), optionally filtered by folder, " +
                    "text query, source, and sorted. Paginated. Does NOT return cards — use get_modules for that.",
                parameters = objP(
                    "folder" to strP("Only modules in this folder (case-insensitive)."),
                    "query" to strP("Only modules whose title or description contains this text."),
                    "source" to enumP("Which modules: user-created, built-in, or all.", "all", "user", "builtin"),
                    "sort" to enumP("Sort order.", "library", "recent", "title", "size", "progress"),
                    "limit" to intP("Max modules to return (default 50, max 100)."),
                    "offset" to intP("Pagination offset (default 0).")
                )
            ),
            AgentToolSpec(
                name = "get_modules",
                description = "Read one or many modules with their cards (id, term, definition, example, study status). " +
                    "Works for up to $MAX_MODULES_PER_READ modules per call. Large modules are paginated via card_offset/card_limit " +
                    "(response gives next_card_offset). Use include_definitions=false for a cheap scan of terms only.",
                parameters = objP(
                    "module_ids" to moduleIdsParam,
                    "card_offset" to intP("Skip this many matching cards in each module (default 0)."),
                    "card_limit" to intP("Max cards per module (default 40 for <=3 modules, else 20; max 200)."),
                    "card_filter" to enumP(
                        "Only cards with this property.",
                        "all", "not_studied", "learning", "mastered", "starred", "needs_review"
                    ),
                    "include_definitions" to boolP("false = return only ids, terms and status (default true)."),
                    required = listOf("module_ids")
                )
            ),
            AgentToolSpec(
                name = "search_cards",
                description = "Search cards by text in term, definition or example across the whole library, " +
                    "a folder, or specific modules. Returns module and card ids.",
                parameters = objP(
                    "query" to strP("Text to search for (case-insensitive substring)."),
                    "folder" to strP("Limit search to this folder."),
                    "module_ids" to moduleIdsParam,
                    "limit" to intP("Max hits (default 30, max 100)."),
                    required = listOf("query")
                )
            ),
            AgentToolSpec(
                name = "create_modules",
                description = "Create one or many new modules, each with optional initial cards. " +
                    "Keep each call to at most ~15 cards per module and ~40 cards total to avoid truncated output.",
                parameters = objP(
                    "modules" to arrP(
                        objP(
                            "title" to strP("Short module title."),
                            "folder" to strP("Folder name; created if it does not exist. Default: 'Пользовательские'."),
                            "description" to strP("Optional one-line description."),
                            "cards" to arrP(cardInput, "Initial cards."),
                            required = listOf("title")
                        ),
                        "Modules to create."
                    ),
                    required = listOf("modules")
                )
            ),
            AgentToolSpec(
                name = "add_cards",
                description = "Add cards to one or many existing modules. Cards whose term already exists in the module are skipped " +
                    "(reported in the result).",
                parameters = objP(
                    "additions" to arrP(
                        objP(
                            "module_id" to strP("Target module id."),
                            "cards" to arrP(cardInput, "Cards to add."),
                            required = listOf("module_id", "cards")
                        ),
                        "One entry per target module."
                    ),
                    required = listOf("additions")
                )
            ),
            AgentToolSpec(
                name = "update_cards",
                description = "Edit existing cards, possibly across many modules in one call. Only the fields you pass are changed; " +
                    "study progress is preserved. Pass example=\"\" to remove an example. Get card ids via get_modules or search_cards first.",
                parameters = objP(
                    "updates" to arrP(
                        objP(
                            "module_id" to strP("Module id the card belongs to."),
                            "card_id" to strP("Card id."),
                            "term" to strP("New term (omit to keep)."),
                            "definition" to strP("New definition (omit to keep)."),
                            "example" to strP("New example; empty string removes it (omit to keep)."),
                            "image_ref" to strP("Attach this image (photo_N from the user's attachments or gen_N) to the card. Only when the user asked for it."),
                            "remove_image" to boolP("true = remove the card's image."),
                            "image_side" to enumP("Move the image to this side of the card.", "front", "back"),
                            required = listOf("module_id", "card_id")
                        ),
                        "One entry per card to edit."
                    ),
                    required = listOf("updates")
                )
            ),
            AgentToolSpec(
                name = "delete_cards",
                description = "Delete cards from one or many modules. Deleting $BULK_DELETE_THRESHOLD or more cards at once asks the user to confirm.",
                parameters = objP(
                    "deletions" to arrP(
                        objP(
                            "module_id" to strP("Module id."),
                            "card_ids" to arrP(strP("Card id."), "Cards to delete."),
                            required = listOf("module_id", "card_ids")
                        ),
                        "One entry per module."
                    ),
                    required = listOf("deletions")
                )
            ),
            AgentToolSpec(
                name = "update_modules",
                description = "Rename modules, change descriptions and/or move modules to another folder (created if missing). " +
                    "Handles many modules in one call.",
                parameters = objP(
                    "updates" to arrP(
                        objP(
                            "module_id" to strP("Module id."),
                            "title" to strP("New title (omit to keep)."),
                            "description" to strP("New description (omit to keep)."),
                            "folder" to strP("Move the module to this folder (omit to keep)."),
                            required = listOf("module_id")
                        ),
                        "One entry per module."
                    ),
                    required = listOf("updates")
                )
            ),
            AgentToolSpec(
                name = "create_folder",
                description = "Create an empty folder.",
                parameters = objP("name" to strP("Folder name."), required = listOf("name"))
            ),
            AgentToolSpec(
                name = "rename_folder",
                description = "Rename a folder; all its modules move with it. Fails if the new name already exists.",
                parameters = objP(
                    "old_name" to strP("Current folder name."),
                    "new_name" to strP("New folder name."),
                    required = listOf("old_name", "new_name")
                )
            ),
            AgentToolSpec(
                name = "delete_modules",
                description = "Permanently delete modules with all their cards. ALWAYS asks the user to confirm. " +
                    "Use only when the user explicitly asked to delete.",
                parameters = objP("module_ids" to moduleIdsParam, required = listOf("module_ids"))
            )
        ) + imageSpecs()
    }

    private fun imageSpecs(): List<AgentToolSpec> {
        if (images?.canGenerate != true) return emptyList()
        return listOf(
            AgentToolSpec(
                name = "generate_image",
                description = "Generate ONE picture with an image model and get its image_ref (gen_1, gen_2, ...). " +
                    "Call ONLY if the user explicitly asked to generate/draw/create images in their message. " +
                    "NEVER call it on your own initiative, for a plain request to make cards, or when the user attached their own photos " +
                    "(use those instead). You must pass user_request: the verbatim words of the user asking for the image; " +
                    "without it the call is rejected. After that put the returned image_ref into the card (image_ref).",
                parameters = objP(
                    "prompt" to strP(
                        "Detailed English description of the picture: one clear subject, plain background, educational style, no text or letters in the image."
                    ),
                    "user_request" to strP("Verbatim fragment of the user's message in which they asked to generate images."),
                    required = listOf("prompt", "user_request")
                )
            )
        )
    }
}
