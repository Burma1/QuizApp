package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.quizapp.data.agent.AgentImageBank
import com.example.quizapp.data.agent.AgentLibrary
import com.example.quizapp.data.agent.AgentPart
import com.example.quizapp.data.agent.AgentToolbox
import com.example.quizapp.data.images.CardImageStore
import com.example.quizapp.data.model.CardImageUpdate
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.StudyModule
import com.example.quizapp.data.repository.QuizRepository
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CardImagesRobolectricTest {

    private lateinit var context: Context

    /** Минимальные «байты картинки»: для хранилища важна только сигнатура PNG. */
    private val pngBytes = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4, 5, 6, 7, 8
    )

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("quizapp_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        CardImageStore.dir(context).listFiles()?.forEach { it.delete() }
    }

    private fun storeWith(path: String): CardImageStore {
        val store = CardImageStore(context)
        assertTrue(store.restore(path, pngBytes))
        return store
    }

    @Test
    fun `store accepts only files inside card_images`() {
        assertTrue(CardImageStore.isValidPath("card_images/abc-1.jpg"))
        assertTrue(CardImageStore.isValidPath("card_images/0f3a_2.png"))
        assertFalse(CardImageStore.isValidPath(null))
        assertFalse(CardImageStore.isValidPath(""))
        assertFalse(CardImageStore.isValidPath("../x.png"))
        assertFalse(CardImageStore.isValidPath("card_images/../x.png"))
        assertFalse(CardImageStore.isValidPath("card_images/a/b.png"))
        assertFalse(CardImageStore.isValidPath("/etc/passwd"))
        assertFalse(CardImageStore.isValidPath("card_images/x.exe"))
    }

    @Test
    fun `restore rejects invalid path and non image bytes`() {
        val store = CardImageStore(context)
        assertFalse(store.restore("../evil.png", pngBytes))
        assertFalse(store.restore("card_images/fake.png", "hello world, not an image".toByteArray()))
        assertTrue(store.listPaths().isEmpty())
    }

    @Test
    fun `orphan cleanup removes unreferenced files and keeps referenced ones`() {
        val store = storeWith("card_images/keep-1.png")
        store.restore("card_images/drop-1.png", pngBytes)

        // Свежие файлы не трогаем.
        assertEquals(0, store.deleteOrphans(setOf("card_images/keep-1.png")))
        assertTrue(store.exists("card_images/drop-1.png"))

        assertEquals(1, store.deleteOrphans(setOf("card_images/keep-1.png"), minAgeMs = 0L))
        assertTrue(store.exists("card_images/keep-1.png"))
        assertFalse(store.exists("card_images/drop-1.png"))
    }

    private fun moduleWithImageCard(path: String, onBack: Boolean = false) = StudyModule(
        id = "custom_pics",
        title = "Картинки",
        description = "",
        category = "Мои",
        cards = listOf(
            Flashcard(id = "c1", moduleId = "custom_pics", term = "Кот", definition = "Домашнее животное",
                imagePath = path, imageOnBack = onBack),
            Flashcard(id = "c2", moduleId = "custom_pics", term = "Пёс", definition = "Друг человека")
        )
    )

    @Test
    fun `image path is stored in module config and survives restart`() {
        val path = "card_images/cat-1.png"
        storeWith(path)
        val repo = QuizRepository(context)
        repo.saveModule(moduleWithImageCard(path, onBack = true))

        val reloaded = QuizRepository(context).modules.value.first { it.id == "custom_pics" }
        val withImage = reloaded.cards.first { it.id == "c1" }
        assertEquals(path, withImage.imagePath)
        assertTrue(withImage.imageOnBack)
        assertNull(reloaded.cards.first { it.id == "c2" }.imagePath)
    }

    @Test
    fun `adding and editing a card can set and remove the image`() {
        val path = "card_images/new-1.png"
        storeWith(path)
        val repo = QuizRepository(context)
        repo.saveModule(moduleWithImageCard("card_images/cat-1.png"))

        repo.addCardToModule("custom_pics", "Рыба", "Живёт в воде", null, CardImageUpdate(path, onBack = false))
        val added = repo.modules.value.first { it.id == "custom_pics" }.cards.first { it.term == "Рыба" }
        assertEquals(path, added.imagePath)

        // Обычное редактирование текста без image не трогает картинку.
        repo.updateCardInModule("custom_pics", added.id, "Рыба", "Обитает в воде", null)
        assertEquals(path, repo.modules.value.first { it.id == "custom_pics" }.cards.first { it.id == added.id }.imagePath)

        repo.updateCardInModule("custom_pics", added.id, "Рыба", "Обитает в воде", null, CardImageUpdate(null))
        assertNull(repo.modules.value.first { it.id == "custom_pics" }.cards.first { it.id == added.id }.imagePath)
    }

    @Test
    fun `full backup contains images and restore brings them back`() {
        val path = "card_images/cat-2.png"
        val store = storeWith(path)
        val repo = QuizRepository(context)
        repo.saveModule(moduleWithImageCard(path))

        val json = repo.exportFullDatabaseToJson()
        val images = JSONObject(json).getJSONObject("cardImages")
        assertTrue(images.has(path))

        // Текстовая копия (буфер обмена) картинок не содержит.
        assertFalse(JSONObject(repo.exportFullDatabaseToJson(includeImages = false)).has("cardImages"))

        // Потеряли и данные, и файл.
        store.delete(path)
        assertFalse(store.exists(path))
        context.getSharedPreferences("quizapp_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val fresh = QuizRepository(context)
        assertTrue(fresh.importFullDatabaseFromJson(json, replaceExisting = true).isSuccess)

        val card = fresh.modules.value.first { it.id == "custom_pics" }.cards.first { it.id == "c1" }
        assertEquals(path, card.imagePath)
        assertTrue(CardImageStore(context).exists(path))
        assertTrue(pngBytes.contentEquals(CardImageStore(context).readBytes(path)))
    }

    @Test
    fun `streamed backup is valid json with images`() {
        val path = "card_images/cat-3.png"
        storeWith(path)
        val repo = QuizRepository(context)
        repo.saveModule(moduleWithImageCard(path))

        val out = ByteArrayOutputStream()
        repo.writeFullDatabaseBackup(out)
        val root = JSONObject(out.toString(Charsets.UTF_8.name()))
        assertEquals("quizapp_full_db_v2", root.getString("backupFormat"))
        assertTrue(root.getJSONObject("cardImages").has(path))
    }

    @Test
    fun `merge restore keeps existing images`() {
        val path = "card_images/cat-4.png"
        storeWith(path)
        val repo = QuizRepository(context)
        repo.saveModule(moduleWithImageCard(path))
        val json = repo.exportFullDatabaseToJson()

        assertTrue(repo.importFullDatabaseFromJson(json, replaceExisting = false).isSuccess)
        val card = repo.modules.value.first { it.id == "custom_pics" }.cards.first { it.id == "c1" }
        assertEquals(path, card.imagePath)
    }

    @Test
    fun `module export keeps cards readable and carries the images`() {
        val path = "card_images/cat-5.png"
        storeWith(path)
        val repo = QuizRepository(context)
        val json = repo.exportModuleToJson(moduleWithImageCard(path, onBack = true))

        val root = JSONObject(json)
        val cards = root.getJSONArray("cards")
        val withImage = cards.getJSONObject(0)
        assertEquals("cat-5.png", withImage.getString("imageKey"))
        assertTrue(withImage.getBoolean("imageOnBack"))
        assertFalse(cards.getJSONObject(1).has("imageKey"))
        assertTrue(root.getJSONObject("images").has("cat-5.png"))
        // Картинки лежат отдельным разделом после карточек, чтобы карточки читались.
        assertTrue(json.indexOf("\"images\"") > json.indexOf("\"cards\""))
    }

    @Test
    fun `text export for preview and copy has no images but the file export keeps them`() {
        val path = "card_images/cat-8.png"
        storeWith(path)
        val repo = QuizRepository(context)
        val mod = moduleWithImageCard(path, onBack = true)

        val textOnly = JSONObject(repo.exportModuleToJson(mod, includeImages = false))
        assertFalse(textOnly.has("images"))
        val cards = textOnly.getJSONArray("cards")
        assertEquals(2, cards.length())
        assertFalse(cards.getJSONObject(0).has("imageKey"))
        assertFalse(cards.getJSONObject(0).has("imageOnBack"))
        // Сами карточки остаются читаемыми.
        assertEquals("Кот", cards.getJSONObject(0).getString("term"))

        val withFile = JSONObject(repo.exportModuleToJson(mod, includeImages = true))
        assertTrue(withFile.getJSONObject("images").has("cat-8.png"))
    }

    @Test
    fun `csv export never carries images`() {
        val path = "card_images/cat-9.png"
        storeWith(path)
        val repo = QuizRepository(context)
        val csv = repo.exportModuleToCsv(moduleWithImageCard(path))
        assertFalse(csv.contains("card_images"))
        assertFalse(csv.contains("images"))
    }

    private fun card(term: String, def: String, path: String? = null, onBack: Boolean = false) =
        Flashcard(id = "x", moduleId = "m", term = term, definition = def, imagePath = path, imageOnBack = onBack)

    @Test
    fun `picture on the front side can replace the term and on the back side the definition`() {
        // Обычная карточка: нужны оба текста.
        assertTrue(card("Кот", "Животное").isFilled)
        assertFalse(card("", "Животное").isFilled)
        assertFalse(card("Кот", "").isFilled)

        // Картинка на лицевой стороне: термин можно не вписывать, определение — нужно.
        assertTrue(card("", "Животное", "card_images/a.png", onBack = false).isFilled)
        assertFalse(card("Кот", "", "card_images/a.png", onBack = false).isFilled)
        assertFalse(card("", "", "card_images/a.png", onBack = false).isFilled)

        // Картинка на обратной стороне: определение можно не вписывать, термин — нужен.
        assertTrue(card("Кот", "", "card_images/a.png", onBack = true).isFilled)
        assertFalse(card("", "Животное", "card_images/a.png", onBack = true).isFilled)
        assertFalse(card("", "", "card_images/a.png", onBack = true).isFilled)
    }

    @Test
    fun `side replaced by a picture gets a readable label in lists and tests`() {
        val front = card("", "Животное", "card_images/a.png", onBack = false)
        assertEquals(com.example.quizapp.data.model.IMAGE_SIDE_LABEL, front.termText)
        assertEquals("Животное", front.definitionText)
        val plain = card("", "", null)
        assertEquals("", plain.termText)
    }

    @Test
    fun `repository saves a card with picture instead of term and rejects one without text and picture`() {
        val path = "card_images/new-2.png"
        storeWith(path)
        val repo = QuizRepository(context)
        repo.saveModule(moduleWithImageCard("card_images/cat-1.png"))
        val before = repo.modules.value.first { it.id == "custom_pics" }.cards.size

        // Нет ни термина, ни картинки — не сохраняется.
        repo.addCardToModule("custom_pics", "", "Живёт в воде", null, null)
        assertEquals(before, repo.modules.value.first { it.id == "custom_pics" }.cards.size)

        // Картинка на лицевой стороне вместо термина — сохраняется.
        repo.addCardToModule("custom_pics", "", "Живёт в воде", null, CardImageUpdate(path, onBack = false))
        val added = repo.modules.value.first { it.id == "custom_pics" }.cards.last()
        assertEquals(before + 1, repo.modules.value.first { it.id == "custom_pics" }.cards.size)
        assertEquals("", added.term)
        assertEquals(path, added.imagePath)

        // Картинку перенесли на обратную сторону, а термин так и не вписали — правка отклоняется, карточка прежняя.
        repo.updateCardInModule("custom_pics", added.id, "", "Живёт в воде", null, CardImageUpdate(path, onBack = true))
        val unchanged = repo.modules.value.first { it.id == "custom_pics" }.cards.first { it.id == added.id }
        assertFalse(unchanged.imageOnBack)

        // Картинка на обратной стороне заменяет определение, термин вписан — принимается.
        repo.updateCardInModule("custom_pics", added.id, "Рыба", "", null, CardImageUpdate(path, onBack = true))
        val updated = repo.modules.value.first { it.id == "custom_pics" }.cards.first { it.id == added.id }
        assertEquals("Рыба", updated.term)
        assertEquals("", updated.definition)
        assertTrue(updated.imageOnBack)
    }

    @Test
    fun `module import restores images under new file names`() {
        val path = "card_images/cat-6.png"
        storeWith(path)
        val repo = QuizRepository(context)
        val json = repo.exportModuleToJson(moduleWithImageCard(path, onBack = true))

        val imported = repo.importModuleFromJson(json)
        val cat = imported.cards.first { it.term == "Кот" }
        val dog = imported.cards.first { it.term == "Пёс" }
        assertNotNull(cat.imagePath)
        assertTrue(CardImageStore.isValidPath(cat.imagePath))
        assertTrue(cat.imagePath != path)
        assertTrue(cat.imageOnBack)
        assertTrue(pngBytes.contentEquals(CardImageStore(context).readBytes(cat.imagePath)))
        assertNull(dog.imagePath)
    }

    @Test
    fun `pasting a single module json into restore keeps its images`() {
        val path = "card_images/cat-7.png"
        storeWith(path)
        val repo = QuizRepository(context)
        val json = repo.exportModuleToJson(moduleWithImageCard(path))

        assertTrue(repo.importFullDatabaseFromJson(json, replaceExisting = false).isSuccess)
        val restored = repo.modules.value.first { it.id == "custom_pics" }.cards.first { it.id == "c1" }
        assertNotNull(restored.imagePath)
        assertTrue(CardImageStore(context).exists(restored.imagePath))
    }

    @Test
    fun `module without images exports and imports as before`() {
        val repo = QuizRepository(context)
        val mod = moduleWithImageCard("card_images/missing-1.png")
        // Файла нет — картинка не попадает в экспорт, остальное работает.
        val json = repo.exportModuleToJson(mod)
        assertFalse(JSONObject(json).has("images"))
        val imported = repo.importModuleFromJson(json)
        assertEquals(2, imported.cards.size)
        assertTrue(imported.cards.all { it.imagePath == null })
    }

    @Test
    fun `saveRaw stores only real images`() {
        val store = CardImageStore(context)
        assertNull(store.saveRaw("not an image at all".toByteArray()))
        val saved = store.saveRaw(pngBytes)
        assertNotNull(saved)
        assertTrue(saved!!.endsWith(".png"))
        assertTrue(store.exists(saved))
    }

    private class FakeLibrary(initial: List<StudyModule>) : AgentLibrary {
        var mods: List<StudyModule> = initial
        override fun modules(): List<StudyModule> = mods
        override fun folders(): List<String> = mods.map { it.category }.distinctBy { it.lowercase() }
        override fun applyBatch(upserts: List<StudyModule>, deleteIds: Set<String>, undeleteIds: Set<String>) {
            val remaining = mods.filter { it.id !in deleteIds }
            val existing = remaining.map { it.id }.toSet()
            val replacements = upserts.associateBy { it.id }
            mods = upserts.filter { it.id !in existing } + remaining.map { replacements[it.id] ?: it }
        }
        override fun createFolder(name: String) {}
        override fun renameFolder(oldName: String, newName: String) {}
    }

    private fun emptyModule() = StudyModule(
        id = "m", title = "Мод", description = "", category = "Тест",
        cards = listOf(Flashcard(id = "old", moduleId = "m", term = "Old", definition = "Старая"))
    )

    private fun tool(name: String, args: String) = AgentPart.ToolCall("x", name, JSONObject(args))

    private fun bank(
        generator: (suspend (String) -> Result<ByteArray>)? = null,
        userText: String = "Сделай карточки"
    ): AgentImageBank {
        var counter = 0
        return AgentImageBank(
            saveBytes = { "card_images/saved-${++counter}.png" },
            generator = generator,
            userTexts = { listOf(userText) }
        ).also { it.registerUserImage("att-1", "cat.jpg", "AAAA") }
    }

    @Test
    fun `agent creates cards without images by default even when photos are attached`() {
        val lib = FakeLibrary(listOf(emptyModule()))
        val tb = AgentToolbox(lib, bank())
        val out = tb.execute(
            tool("add_cards", """{"additions":[{"module_id":"m","cards":[{"term":"Cat","definition":"Кошка"}]}]}""")
        )
        assertFalse(out.isError)
        assertNull(lib.mods.first().cards.first { it.term == "Cat" }.imagePath)
    }

    @Test
    fun `agent attaches user photo only through image_ref`() {
        val lib = FakeLibrary(listOf(emptyModule()))
        val tb = AgentToolbox(lib, bank())
        val out = tb.execute(
            tool(
                "add_cards",
                """{"additions":[{"module_id":"m","cards":[
                    {"term":"Cat","definition":"Кошка","image_ref":"photo_1"},
                    {"term":"Dog","definition":"Собака"}]}]}"""
            )
        )
        assertFalse(out.isError)
        val cards = lib.mods.first().cards
        assertEquals("card_images/saved-1.png", cards.first { it.term == "Cat" }.imagePath)
        assertNull(cards.first { it.term == "Dog" }.imagePath)
        assertTrue(out.content.contains("\"added\":2"))
    }

    @Test
    fun `unknown image_ref creates the card without image and reports a problem`() {
        val lib = FakeLibrary(listOf(emptyModule()))
        val tb = AgentToolbox(lib, bank())
        val out = tb.execute(
            tool("add_cards", """{"additions":[{"module_id":"m","cards":[{"term":"Cat","definition":"Кошка","image_ref":"photo_9"}]}]}""")
        )
        assertNull(lib.mods.first().cards.first { it.term == "Cat" }.imagePath)
        assertTrue(out.content.contains("image_problems"))
    }

    @Test
    fun `update_cards can attach and remove image`() {
        val lib = FakeLibrary(listOf(emptyModule()))
        val tb = AgentToolbox(lib, bank())
        tb.execute(tool("update_cards", """{"updates":[{"module_id":"m","card_id":"old","image_ref":"photo_1","image_side":"back"}]}"""))
        val withImage = lib.mods.first().cards.first { it.id == "old" }
        assertNotNull(withImage.imagePath)
        assertTrue(withImage.imageOnBack)

        tb.execute(tool("update_cards", """{"updates":[{"module_id":"m","card_id":"old","remove_image":true}]}"""))
        val without = lib.mods.first().cards.first { it.id == "old" }
        assertNull(without.imagePath)
        assertFalse(without.imageOnBack)
    }

    @Test
    fun `generate_image tool is offered only when the profile can generate`() {
        val withoutGen = AgentToolbox(FakeLibrary(emptyList()), bank()).specs.map { it.name }
        assertFalse("generate_image" in withoutGen)
        val noImages = AgentToolbox(FakeLibrary(emptyList())).specs.map { it.name }
        assertFalse("generate_image" in noImages)
        val withGen = AgentToolbox(
            FakeLibrary(emptyList()),
            bank(generator = { Result.success(pngBytes) })
        ).specs.map { it.name }
        assertTrue("generate_image" in withGen)
    }

    @Test
    fun `generation is rejected when the user did not ask for it`() = runTest {
        var generated = 0
        val tb = AgentToolbox(
            FakeLibrary(listOf(emptyModule())),
            bank(generator = { generated++; Result.success(pngBytes) }, userText = "Сделай 5 карточек про кошек")
        )
        val out = tb.executeSuspend(
            tool("generate_image", """{"prompt":"a cat","user_request":"Сделай 5 карточек про кошек"}""")
        )
        assertTrue(out.isError)
        val invented = tb.executeSuspend(
            tool("generate_image", """{"prompt":"a cat","user_request":"нарисуй картинки"}""")
        )
        assertTrue(invented.isError)
        assertEquals(0, generated)
    }

    @Test
    fun `generation works when the user asked and the result can be attached`() = runTest {
        val lib = FakeLibrary(listOf(emptyModule()))
        val tb = AgentToolbox(
            lib,
            bank(
                generator = { Result.success(pngBytes) },
                userText = "Создай карточки про животных и сгенерируй картинки к ним"
            )
        )
        val gen = tb.executeSuspend(
            tool("generate_image", """{"prompt":"a cat on white background","user_request":"сгенерируй картинки к ним"}""")
        )
        assertFalse(gen.isError)
        val ref = JSONObject(gen.content).getString("image_ref")
        assertEquals("gen_1", ref)

        tb.execute(
            tool("add_cards", """{"additions":[{"module_id":"m","cards":[{"term":"Cat","definition":"Кошка","image_ref":"$ref"}]}]}""")
        )
        assertNotNull(lib.mods.first().cards.first { it.term == "Cat" }.imagePath)
    }

    @Test
    fun `resolve helper never escapes the images folder`() {
        assertNull(CardImageStore.resolve(context, "../../etc/passwd"))
        val file: File? = CardImageStore.resolve(context, "card_images/ok-1.png")
        assertNotNull(file)
        assertEquals(CardImageStore.dir(context).canonicalPath, file!!.parentFile!!.canonicalPath)
    }
}
