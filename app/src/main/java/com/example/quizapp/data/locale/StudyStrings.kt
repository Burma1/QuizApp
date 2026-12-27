package com.example.quizapp.data.locale

/** Строки экранов карточек и заучивания. Интерфейс не даст забыть перевод в одном из языков. */
interface StudyStrings {
    fun positionTask(block: Int?, task: Int, total: Int): String
    fun positionCard(block: Int, card: Int, total: Int): String
    fun titleBlock(block: Int): String
    val examGoal: String
    val memorizeGoalAnki: String
    val sessionGoal: String
    fun allCards(count: Int): String
    fun blockWithCount(block: Int, count: Int): String
    val stageWritten: String
    val stageTest: String
    val retryBadge: String
    val answerWasCorrect: String
    val nextBlock: String
    val chooseGoal: String
    val examOption: String
    fun examOptionHint(classic: Boolean): String
    val memorizeOption: String
    val memorizeOptionHint: String
    val goToLearn: String
    fun blocksDoneDefault(blocks: Int): String
    val toModule: String
    fun flashcardsBlockHint(block: Int, size: Int): String
    fun blocksDone(size: Int, blocks: Int): String
}

object RuStudyStrings : StudyStrings {
    override fun positionTask(block: Int?, task: Int, total: Int) =
        (if (block == null) "" else "Блок $block • ") + "Задание $task из $total"
    override fun positionCard(block: Int, card: Int, total: Int) =
        "Блок $block • Карточка $card из $total"
    override fun titleBlock(block: Int) =
        " • Блок $block"
    override val examGoal = "Подготовка к экзамену"
    override val memorizeGoalAnki = "Запомнить весь материал (Anki)"
    override val sessionGoal = "Цель учебного сеанса"
    override fun allCards(count: Int) =
        "Все карточки ($count)"
    override fun blockWithCount(block: Int, count: Int) =
        "Блок $block (слов: $count)"
    override val stageWritten = "Этап 2: Письменное закрепление"
    override val stageTest = "Этап 1: Тест-узнавание"
    override val retryBadge = "Повтор ошибки"
    override val answerWasCorrect = "Ответ верный"
    override val nextBlock = "Следующий блок из 8 карточек"
    override val chooseGoal = "Выберите цель этого\nучебного сеанса"
    override val examOption = "Хорошо подготовиться к экзамену"
    override fun examOptionHint(classic: Boolean) =
        (if (classic) "Все карточки подряд" else "Блоки по 8 слов") + " • Тест + письменный ввод • Быстрый повтор ошибок"
    override val memorizeOption = "Запомнить весь материал"
    override val memorizeOptionHint = "Алгоритм Anki SM-2 • Глубокое усвоение каждого блока по 8 слов с письмом"
    override val goToLearn = "Перейти в режим заучивания"
    override fun blocksDoneDefault(blocks: Int) =
        "Пройдено блоков по 8 карточек: $blocks"
    override val toModule = "К модулю"
    override fun flashcardsBlockHint(block: Int, size: Int) =
        "Блок $block • по $size карточек (Anki SM-2)"
    override fun blocksDone(size: Int, blocks: Int) =
        "Пройдено блоков по $size карточек: $blocks"
}

object EnStudyStrings : StudyStrings {
    override fun positionTask(block: Int?, task: Int, total: Int) =
        (if (block == null) "" else "Block $block • ") + "Task $task of $total"
    override fun positionCard(block: Int, card: Int, total: Int) =
        "Block $block • Card $card of $total"
    override fun titleBlock(block: Int) =
        " • Block $block"
    override val examGoal = "Exam preparation"
    override val memorizeGoalAnki = "Memorise everything (Anki)"
    override val sessionGoal = "Study session goal"
    override fun allCards(count: Int) =
        "All cards ($count)"
    override fun blockWithCount(block: Int, count: Int) =
        "Block $block (words: $count)"
    override val stageWritten = "Stage 2: written practice"
    override val stageTest = "Stage 1: recognition test"
    override val retryBadge = "Retrying a mistake"
    override val answerWasCorrect = "My answer was correct"
    override val nextBlock = "Next block of 8 cards"
    override val chooseGoal = "Choose the goal of\nthis study session"
    override val examOption = "Prepare well for an exam"
    override fun examOptionHint(classic: Boolean) =
        (if (classic) "All cards in a row" else "Blocks of 8 words") + " • Test + typing • Quick retry of mistakes"
    override val memorizeOption = "Memorise all the material"
    override val memorizeOptionHint = "Anki SM-2 • Deep practice of every 8-word block with typing"
    override val goToLearn = "Go to Learn mode"
    override fun blocksDoneDefault(blocks: Int) =
        "Blocks of 8 cards completed: $blocks"
    override val toModule = "Back to module"
    override fun flashcardsBlockHint(block: Int, size: Int) =
        "Block $block • $size cards each (Anki SM-2)"
    override fun blocksDone(size: Int, blocks: Int) =
        "Blocks of $size cards completed: $blocks"
}

object EsStudyStrings : StudyStrings {
    override fun positionTask(block: Int?, task: Int, total: Int) =
        (if (block == null) "" else "Bloque $block • ") + "Tarea $task de $total"
    override fun positionCard(block: Int, card: Int, total: Int) =
        "Bloque $block • Tarjeta $card de $total"
    override fun titleBlock(block: Int) =
        " • Bloque $block"
    override val examGoal = "Preparar un examen"
    override val memorizeGoalAnki = "Memorizar todo (Anki)"
    override val sessionGoal = "Objetivo de la sesión"
    override fun allCards(count: Int) =
        "Todas las tarjetas ($count)"
    override fun blockWithCount(block: Int, count: Int) =
        "Bloque $block (palabras: $count)"
    override val stageWritten = "Etapa 2: práctica escrita"
    override val stageTest = "Etapa 1: test de reconocimiento"
    override val retryBadge = "Repaso de un error"
    override val answerWasCorrect = "Mi respuesta era correcta"
    override val nextBlock = "Siguiente bloque de 8 tarjetas"
    override val chooseGoal = "Elige el objetivo de\nesta sesión"
    override val examOption = "Preparar bien un examen"
    override fun examOptionHint(classic: Boolean) =
        (if (classic) "Todas seguidas" else "Bloques de 8 palabras") + " • Test + escritura • Repaso rápido de errores"
    override val memorizeOption = "Memorizar todo el material"
    override val memorizeOptionHint = "Anki SM-2 • Práctica a fondo de cada bloque de 8 palabras con escritura"
    override val goToLearn = "Ir al modo Aprender"
    override fun blocksDoneDefault(blocks: Int) =
        "Bloques de 8 tarjetas completados: $blocks"
    override val toModule = "Volver al módulo"
    override fun flashcardsBlockHint(block: Int, size: Int) =
        "Bloque $block • $size tarjetas (Anki SM-2)"
    override fun blocksDone(size: Int, blocks: Int) =
        "Bloques de $size tarjetas completados: $blocks"
}
