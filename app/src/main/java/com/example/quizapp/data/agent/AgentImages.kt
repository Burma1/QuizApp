package com.example.quizapp.data.agent

import android.util.Base64

/**
 * Картинки, доступные агенту в рамках одного запуска.
 *
 * Модель не может передать картинку в вызов инструмента как байты, поэтому каждая картинка получает
 * короткую ссылку: `photo_1`, `photo_2` … — фото, которые прикрепил пользователь, и `gen_1`, `gen_2` … —
 * картинки, сгенерированные по просьбе пользователя. В карточке модель пишет `image_ref`, а файл
 * сохраняется в хранилище только тогда, когда ссылка реально использована (см. [persist]).
 */
class AgentImageBank(
    /** Сохраняет байты картинки в хранилище и возвращает относительный путь (`card_images/...`) или null. */
    private val saveBytes: (ByteArray) -> String?,
    /** Генератор картинок для активного профиля; null — профиль генерацию не поддерживает. */
    private val generator: (suspend (prompt: String) -> Result<ByteArray>)? = null,
    /** Тексты реплик пользователя: по ним проверяем, что генерацию действительно просили. */
    private val userTexts: () -> List<String> = { emptyList() },
    private val maxGenerated: Int = MAX_GENERATED_PER_RUN
) {
    companion object {
        const val USER_PREFIX = "photo_"
        const val GEN_PREFIX = "gen_"
        const val MAX_GENERATED_PER_RUN = 12

        /** Основы слов, по которым видно, что фраза пользователя — про картинки/рисование. */
        private val IMAGE_INTENT = Regex(
            "картин|изображ|иллюстр|рисун|рисов|нарис|фото|сгенер|image|picture|illustrat|draw|photo|generat|imagen|dibuj|ilustr",
            RegexOption.IGNORE_CASE
        )
        private val REF_REGEX = Regex("^(photo|gen)_?(\\d+)$")
        private val WHITESPACE = Regex("\\s+")
    }

    private class Entry(
        val ref: String,
        val label: String,
        val base64: String?,
        var bytes: ByteArray?
    ) {
        var savedPath: String? = null
    }

    sealed class GenerationResult {
        data class Ok(val ref: String) : GenerationResult()
        data class Failed(val message: String) : GenerationResult()
    }

    private val entries = LinkedHashMap<String, Entry>()
    private val refByAttachmentId = HashMap<String, String>()
    private var userCount = 0
    private var genCount = 0

    val canGenerate: Boolean
        get() = generator != null

    val isEmpty: Boolean
        get() = entries.isEmpty()

    /** Регистрирует фото пользователя (повторная регистрация того же вложения вернёт ту же ссылку). */
    fun registerUserImage(attachmentId: String, label: String, base64: String): String {
        refByAttachmentId[attachmentId]?.let { return it }
        userCount++
        val ref = "$USER_PREFIX$userCount"
        entries[ref] = Entry(ref, label, base64, null)
        refByAttachmentId[attachmentId] = ref
        return ref
    }

    fun refFor(attachmentId: String): String? = refByAttachmentId[attachmentId]

    fun has(ref: String): Boolean = entries.containsKey(canonicalRef(ref))

    /** Список «ссылка → подпись» для подсказки модели. */
    fun listing(): List<Pair<String, String>> = entries.values.map { it.ref to it.label }

    /**
     * Сохраняет картинку в хранилище (один раз на ссылку) и возвращает путь для карточки.
     * null — такой ссылки нет или файл не удалось сохранить.
     */
    fun persist(ref: String): String? {
        val entry = entries[canonicalRef(ref)] ?: return null
        entry.savedPath?.let { return it }
        val bytes = entry.bytes ?: entry.base64?.let {
            try {
                Base64.decode(it, Base64.DEFAULT)
            } catch (_: IllegalArgumentException) {
                null
            }
        } ?: return null
        val path = saveBytes(bytes) ?: return null
        entry.savedPath = path
        return path
    }

    /**
     * Генерирует картинку. [userRequest] — дословная цитата из сообщения пользователя, где он просит
     * сгенерировать/нарисовать картинки. Без такой цитаты генерация не запускается: по умолчанию
     * карточки создаются без картинок.
     */
    suspend fun generate(prompt: String, userRequest: String): GenerationResult {
        val gen = generator ?: return GenerationResult.Failed(
            "Генерация картинок недоступна для активного профиля ИИ. " +
                "Скажи пользователю, что для этого нужен профиль Google Gemini, OpenAI или OpenRouter."
        )
        if (!userAskedForGeneration(userRequest)) {
            return GenerationResult.Failed(
                "Пользователь не просил генерировать картинки (в user_request нет цитаты с такой просьбой). " +
                    "Создавай карточки без картинок."
            )
        }
        if (prompt.isBlank()) return GenerationResult.Failed("Нужен prompt — описание картинки.")
        if (genCount >= maxGenerated) {
            return GenerationResult.Failed("Достигнут лимит генерации: не более $maxGenerated картинок за один запрос.")
        }
        val result: Result<ByteArray> = try {
            gen(prompt.trim())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure<ByteArray>(e)
        }
        val bytes = result.getOrNull()
        if (bytes == null || bytes.isEmpty()) {
            val reason = result.exceptionOrNull()?.message ?: "пустой ответ"
            return GenerationResult.Failed("Не удалось сгенерировать картинку: $reason")
        }
        genCount++
        val ref = "$GEN_PREFIX$genCount"
        entries[ref] = Entry(ref, prompt.trim().take(80), null, bytes)
        return GenerationResult.Ok(ref)
    }

    private fun userAskedForGeneration(quote: String): Boolean {
        val q = normalize(quote)
        if (q.length < 4) return false
        if (!IMAGE_INTENT.containsMatchIn(q)) return false
        return userTexts().any { normalize(it).contains(q) }
    }

    private fun normalize(s: String): String =
        s.trim().trim('"', '\'', '«', '»', '“', '”').lowercase().replace(WHITESPACE, " ").trim()

    private fun canonicalRef(ref: String): String {
        val r = ref.trim().lowercase().replace(' ', '_').replace('-', '_')
        val m = REF_REGEX.matchEntire(r) ?: return r
        return "${m.groupValues[1]}_${m.groupValues[2]}"
    }
}
