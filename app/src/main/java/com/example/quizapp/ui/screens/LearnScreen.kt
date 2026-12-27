package com.example.quizapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.quizapp.data.algorithm.LearnQuestionType
import com.example.quizapp.data.algorithm.LearnStepItem
import com.example.quizapp.data.algorithm.ReviewIntervalFormat
import com.example.quizapp.data.algorithm.SpacedRepetitionEngine
import com.example.quizapp.data.locale.LocalStrings
import com.example.quizapp.data.model.AnkiGrade
import com.example.quizapp.data.model.AppLanguage
import com.example.quizapp.data.model.CardMasteryStatus
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.LearnStudyGoal
import com.example.quizapp.data.model.isWrittenAnswerCorrect
import com.example.quizapp.data.model.LearnMode
import com.example.quizapp.data.model.StudyDirection
import com.example.quizapp.data.model.StudyModule
import com.example.quizapp.ui.components.CardImage
import com.example.quizapp.ui.components.DiagramIllustration
import com.example.ui.theme.StatusLearningDark
import com.example.ui.theme.StatusMasteredDark
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LearnScreen(
    module: StudyModule,
    customCards: List<Flashcard>? = null,
    onBack: () -> Unit,
    onUpdateMastery: (String, Boolean) -> Unit,
    onReviewCard: ((card: Flashcard, grade: AnkiGrade, baseline: Flashcard?, scheduleReview: Boolean) -> Unit)? = null,
    isDailyReview: Boolean = false,
    distractorPool: List<Flashcard>? = null,
    activeLanguage: AppLanguage = AppLanguage.RU,
    /** Настройка приложения «Карточки без блоков». */
    classicByDefault: Boolean = false,
    recentTtsLanguages: List<String> = emptyList(),
    onAddRecentTtsLanguage: (String) -> Unit = {},
    onClearRecentTtsLanguages: () -> Unit = {}
) {
    val session = rememberStudySession("Learn", module, customCards, !isDailyReview)
    if (session.ask) {
        session.ResumeDialog(onBack)
        return
    }
    androidx.compose.runtime.key(session.generation) {
        LearnRound(
            session, module, customCards, onBack, onUpdateMastery,
            onReviewCard, isDailyReview, distractorPool, activeLanguage, classicByDefault = classicByDefault,
            recentTtsLanguages = recentTtsLanguages, onAddRecentTtsLanguage = onAddRecentTtsLanguage,
            onClearRecentTtsLanguages = onClearRecentTtsLanguages
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LearnRound(
    session: StudySession,
    module: StudyModule,
    customCards: List<Flashcard>? = null,
    onBack: () -> Unit,
    onUpdateMastery: (String, Boolean) -> Unit,
    /**
     * Оценка карточки (Снова/Трудно/Хорошо/Легко). [baseline] — состояние карточки до ответа:
     * от него считается уточнённая оценка. [scheduleReview] — назначать ли интервальное повторение (SM-2):
     * false в режиме «Хорошо подготовиться к экзамену» — там обновляется только прогресс изучения.
     * Если обработчик не задан, используется [onUpdateMastery].
     */
    onReviewCard: ((card: Flashcard, grade: AnkiGrade, baseline: Flashcard?, scheduleReview: Boolean) -> Unit)? = null,
    /** Сессия ежедневного интервального повторения: карточки из разных модулей, уже упорядочены по приоритету. */
    isDailyReview: Boolean = false,
    /** Откуда брать неверные варианты ответа (по умолчанию — карточки [module]). */
    distractorPool: List<Flashcard>? = null,
    activeLanguage: AppLanguage = AppLanguage.RU,
    classicByDefault: Boolean = false,
    recentTtsLanguages: List<String> = emptyList(),
    onAddRecentTtsLanguage: (String) -> Unit = {},
    onClearRecentTtsLanguages: () -> Unit = {}
) {
    val s = LocalStrings.current

    val baseDeck = remember(module.id, customCards) {
        if (!customCards.isNullOrEmpty()) customCards else module.cards
    }

    if (baseDeck.isEmpty()) {
        onBack()
        return
    }

    val saved = session.saved
    val pool = remember { module.cards.associateBy { it.id } }

    val context = androidx.compose.ui.platform.LocalContext.current
    val settings = remember { StudySettings(context, "learn") }
    var isShuffled by remember {
        mutableStateOf(!isDailyReview && (saved?.optBoolean("shuffled") ?: settings.shuffled))
    }
    var direction by remember {
        mutableStateOf(
            StudyDirection.entries.find { it.name == saved?.optString("direction") }
                ?: settings.direction(StudyDirection.DEFINITION_TO_TERM)
        )
    }
    var classicOverride by remember {
        mutableStateOf(saved?.takeIf { it.has("classic") }?.optBoolean("classic"))
    }
    var classicMode by remember { mutableStateOf(!isDailyReview && (classicOverride ?: classicByDefault)) }

    // Направление отвеченного вопроса не меняется, даже если его переключили в меню
    var answeredTermAsked by remember {
        mutableStateOf(saved?.takeIf { it.has("answeredTermAsked") }?.optBoolean("answeredTermAsked"))
    }

    var learnMode by remember {
        mutableStateOf(LearnMode.entries.find { it.name == saved?.optString("mode") } ?: settings.learnMode)
    }

    var selectedGoal by remember {
        mutableStateOf(
            if (isDailyReview || saved?.optString("goal") == LearnStudyGoal.MEMORIZE_ALL.name) LearnStudyGoal.MEMORIZE_ALL
            else LearnStudyGoal.EXAM_PREP
        )
    }
    var showGoalBottomSheet by remember { mutableStateOf(!isDailyReview && saved == null) }

    // В ежедневном повторении порядок уже определён приоритетом очереди — не пересортировываем.
    val orderDeck: (LearnStudyGoal) -> List<Flashcard> = { goal ->
        when {
            isDailyReview -> baseDeck
            isShuffled -> baseDeck.shuffled()
            else -> SpacedRepetitionEngine.orderCardsForGoal(baseDeck, goal)
        }
    }

    var orderedDeck by remember {
        mutableStateOf(session.cards("order", pool).ifEmpty { orderDeck(selectedGoal) })
    }

    val missedQueue = remember { mutableStateListOf<Flashcard>().apply { addAll(session.cards("missed", pool)) } }

    val blockSize: (List<Flashcard>) -> Int = { deck ->
        if (classicMode) deck.size.coerceAtLeast(1) else SpacedRepetitionEngine.BLOCK_SIZE
    }
    // Без блоков письменный этап не ограничен четырьмя карточками на всю колоду
    val buildSteps: (List<Flashcard>, LearnStudyGoal) -> List<LearnStepItem> = { cards, goal ->
        if (learnMode == LearnMode.MIXED) {
            SpacedRepetitionEngine.buildLearnStepsForBlock(cards, goal, if (classicMode) cards.size else 4)
        } else {
            cards.map { LearnStepItem(it, LearnQuestionType.WRITTEN) }
        }
    }

    val initialBlockPair = remember {
        SpacedRepetitionEngine.buildNextBlockOf8(orderedDeck, 0, emptyList(), blockSize(orderedDeck))
    }

    var currentBlockCards by remember { mutableStateOf(session.cards("block", pool).ifEmpty { initialBlockPair.first }) }
    var nextUnseenCursor by remember { mutableIntStateOf(saved?.optInt("cursor") ?: initialBlockPair.second) }
    var currentBlockNumber by remember { mutableIntStateOf(saved?.optInt("number", 1) ?: 1) }

    val blockSteps = remember {
        mutableStateListOf<LearnStepItem>().apply {
            val items = saved?.optJSONArray("steps")
            if (items != null) {
                for (i in 0 until items.length()) {
                    val entry = items.optJSONObject(i) ?: continue
                    val card = pool[entry.optString("id")] ?: continue
                    val type = runCatching { LearnQuestionType.valueOf(entry.optString("type")) }.getOrNull() ?: continue
                    add(LearnStepItem(card, type, entry.optBoolean("retry")))
                }
            }
            if (isEmpty()) {
                addAll(buildSteps(currentBlockCards, selectedGoal))
            }
        }
    }

    var currentStepIndex by remember { mutableIntStateOf(saved?.optInt("currentStepIndex") ?: 0) }
    var selectedAnswer by remember { mutableStateOf(saved?.optString("answer")?.takeIf { it.isNotEmpty() }) }
    var writtenInput by remember { mutableStateOf(saved?.optString("input").orEmpty()) }
    var isAnswerSubmitted by remember { mutableStateOf(saved?.optBoolean("isAnswerSubmitted") == true) }
    var lastSubmittedCorrect by remember { mutableStateOf(saved?.optBoolean("lastSubmittedCorrect") == true) }

    var correctCount by remember { mutableIntStateOf(saved?.optInt("correctCount") ?: 0) }
    var totalAttempted by remember { mutableIntStateOf(saved?.optInt("totalAttempted") ?: 0) }
    var showCompletion by remember { mutableStateOf(false) }

    val wrongCardsInSession = remember { mutableStateListOf<Flashcard>().apply { addAll(session.cards("wrong", pool)) } }

    // Оценка SM-2: карточка оценивается один раз за «проход» — повторный верный ответ на неё же
    // (например, письменный после теста) расписание не двигает; ошибка — всегда сбрасывает.
    val gradedInSession = remember { mutableStateListOf<String>().apply { addAll(saved?.ids("graded").orEmpty()) } }
    var answerBaseline by remember {
        mutableStateOf<Flashcard?>(
            saved?.optJSONObject("baseline")?.let { data -> pool[data.optString("id")]?.withProgress(data) }
        )
    }
    var ratingPending by remember { mutableStateOf(saved?.optBoolean("ratingPending") == true) }

    val optionSeed = remember { saved?.optInt("optionSeed") ?: kotlin.random.Random.nextInt() }

    session.Persist {
        if (showCompletion || totalAttempted == 0) {
            null
        } else {
            val steps = JSONArray()
            blockSteps.forEach { step ->
                steps.put(
                    JSONObject()
                        .put("id", step.card.id)
                        .put("type", step.questionType.name)
                        .put("retry", step.isRetryInBlock)
                )
            }
            JSONObject()
                .put("goal", selectedGoal.name)
                .putCards("order", orderedDeck)
                .putCards("block", currentBlockCards)
                .putCards("missed", missedQueue)
                .putCards("wrong", wrongCardsInSession)
                .put("steps", steps)
                .put("graded", JSONArray(gradedInSession.toList()))
                .put("optionSeed", optionSeed)
                .put("shuffled", isShuffled)
                .put("direction", direction.name)
                .put("classic", classicOverride)
                .put("answeredTermAsked", answeredTermAsked)
                .put("cursor", nextUnseenCursor)
                .put("number", currentBlockNumber)
                .put("currentStepIndex", currentStepIndex)
                .put("correctCount", correctCount)
                .put("totalAttempted", totalAttempted)
                .put("input", writtenInput)
                .put("answer", selectedAnswer)
                .put("isAnswerSubmitted", isAnswerSubmitted)
                .put("lastSubmittedCorrect", lastSubmittedCorrect)
                .put("ratingPending", ratingPending)
                .put("baseline", answerBaseline?.progressJson())
                .put("mode", learnMode.name)
                .put("position", s.study.positionTask(currentBlockNumber.takeUnless { classicMode }, currentStepIndex + 1, blockSteps.size))
        }
    }

    val applyGrade: (Flashcard, AnkiGrade, Flashcard?) -> Unit = { card, grade, baseline ->
        // Повторения назначает только «Запомнить весь материал» (и ежедневное повторение).
        // «Хорошо подготовиться к экзамену» расписание не трогает — карточки не уходят в «Требуют повторения».
        val scheduleReview = isDailyReview || selectedGoal == LearnStudyGoal.MEMORIZE_ALL
        if (onReviewCard != null) {
            onReviewCard(card, grade, baseline, scheduleReview)
        } else if (scheduleReview) {
            onUpdateMastery(card.id, grade != AnkiGrade.AGAIN)
        }
    }

    val applyStudyGoalAndReset: (LearnStudyGoal) -> Unit = { newGoal ->
        selectedGoal = newGoal
        val reordered = orderDeck(newGoal)
        orderedDeck = reordered
        missedQueue.clear()
        val (firstBlock, cursor) = SpacedRepetitionEngine.buildNextBlockOf8(reordered, 0, emptyList(), blockSize(reordered))
        currentBlockCards = firstBlock
        nextUnseenCursor = cursor
        currentBlockNumber = 1
        blockSteps.clear()
        blockSteps.addAll(buildSteps(firstBlock, newGoal))
        currentStepIndex = 0
        selectedAnswer = null
        writtenInput = ""
        isAnswerSubmitted = false
        ratingPending = false
        answerBaseline = null
        answeredTermAsked = null
    }

    val advanceStepOrBlock: () -> Unit = {
        isAnswerSubmitted = false
        ratingPending = false
        answerBaseline = null
        selectedAnswer = null
        writtenInput = ""
        answeredTermAsked = null

        if (currentStepIndex < blockSteps.size - 1) {
            currentStepIndex++
        } else {
            if (nextUnseenCursor < orderedDeck.size || missedQueue.isNotEmpty()) {
                val (nextBlock, newCursor) = SpacedRepetitionEngine.buildNextBlockOf8(
                    allOrderedCards = orderedDeck,
                    startIndex = nextUnseenCursor,
                    missedQueue = missedQueue.toList(),
                    blockSize = blockSize(orderedDeck)
                )
                val pulledKeys = nextBlock.map { it.sessionKey }.toSet()
                missedQueue.removeAll { it.sessionKey in pulledKeys }

                if (nextBlock.isNotEmpty()) {
                    currentBlockCards = nextBlock
                    nextUnseenCursor = newCursor
                    currentBlockNumber++
                    blockSteps.clear()
                    blockSteps.addAll(buildSteps(nextBlock, selectedGoal))
                    currentStepIndex = 0
                } else {
                    showCompletion = true
                }
            } else {
                showCompletion = true
            }
        }
    }

    val currentStepItem = blockSteps.getOrNull(currentStepIndex.coerceIn(0, (blockSteps.size - 1).coerceAtLeast(0)))
        ?: LearnStepItem(currentBlockCards.first(), LearnQuestionType.MULTIPLE_CHOICE)
    val currentCard = currentStepItem.card
    val effectiveQuestionType = currentStepItem.questionType
    val termAsked = answeredTermAsked ?: direction.isTermAsked(currentCard, optionSeed)
    val answerOf: (Flashcard) -> String = { if (termAsked) it.termText else it.definitionText }
    val correctAnswer = answerOf(currentCard)
    val questionText = if (termAsked) currentCard.definition else currentCard.term
    val typedAnswer = if (termAsked) currentCard.term else currentCard.definition
    // Картинку без текста напечатать нельзя, такой вопрос остаётся тестом
    val isWrittenMode = effectiveQuestionType == LearnQuestionType.WRITTEN && typedAnswer.isNotBlank()

    val options = remember(currentStepIndex, currentBlockNumber, currentCard.sessionKey, module.cards.size, distractorPool?.size, termAsked) {
        val random = kotlin.random.Random(optionSeed + 31 * currentBlockNumber + currentStepIndex)
        // В общем повторении неверные варианты берём из модуля текущей карточки (правдоподобнее),
        // а если там мало карточек — из всего пула.
        val allCards = if (distractorPool != null) {
            val sameModule = distractorPool.filter { it.moduleId == currentCard.moduleId }
            if (sameModule.size >= 4) sameModule else distractorPool
        } else {
            module.cards
        }
        val wrongAnswers = mutableSetOf<String>()
        if (allCards.size <= 4) {
            allCards.filter { it.sessionKey != currentCard.sessionKey && answerOf(it) != correctAnswer && answerOf(it).isNotBlank() }.forEach { wrongAnswers.add(answerOf(it)) }
        } else {
            var attempts = 0
            while (wrongAnswers.size < 3 && attempts < 25) {
                val candidate = allCards[random.nextInt(allCards.size)]
                if (candidate.sessionKey != currentCard.sessionKey && answerOf(candidate) != correctAnswer && answerOf(candidate).isNotBlank()) {
                    wrongAnswers.add(answerOf(candidate))
                }
                attempts++
            }
            if (wrongAnswers.size < 3) {
                for (c in allCards) {
                    if (wrongAnswers.size >= 3) break
                    if (c.sessionKey != currentCard.sessionKey && answerOf(c) != correctAnswer && answerOf(c).isNotBlank()) {
                        wrongAnswers.add(answerOf(c))
                    }
                }
            }
        }
        (wrongAnswers.toList() + correctAnswer).shuffled(random)
    }

    val recordAnswer: (Boolean) -> Unit = { isCorrect ->
        answeredTermAsked = termAsked
        lastSubmittedCorrect = isCorrect
        totalAttempted++
        // Состояние карточки ДО этого ответа — от него считается и первичная, и уточнённая оценка.
        val cardBeforeAnswer = module.cards.find { it.sessionKey == currentCard.sessionKey } ?: currentCard
        if (isCorrect) {
            correctCount++
            // If user answered correctly on a written question or non-retry, remove from session wrong list
            if (isWrittenMode || !currentStepItem.isRetryInBlock) {
                wrongCardsInSession.removeAll { it.sessionKey == currentCard.sessionKey }
            }
            if (currentCard.sessionKey !in gradedInSession) {
                // Верный ответ сразу сохраняется как GOOD; пользователь может уточнить оценку кнопками ниже.
                answerBaseline = cardBeforeAnswer
                applyGrade(currentCard, AnkiGrade.GOOD, null)
                gradedInSession.add(currentCard.sessionKey)
                ratingPending = true
            } else {
                answerBaseline = null
                ratingPending = false
            }
        } else {
            if (wrongCardsInSession.none { it.sessionKey == currentCard.sessionKey }) {
                wrongCardsInSession.add(currentCard)
            }
            // Add to missedQueue so it is guaranteed to appear again in the next 8-card block
            if (missedQueue.none { it.sessionKey == currentCard.sessionKey }) {
                missedQueue.add(currentCard)
            }
            // Also re-queue once at the end of the current block if not already retried in this block
            if (!currentStepItem.isRetryInBlock && blockSteps.count { it.card.sessionKey == currentCard.sessionKey && it.isRetryInBlock } == 0) {
                blockSteps.add(
                    LearnStepItem(
                        card = currentCard,
                        questionType = if (learnMode == LearnMode.MIXED) LearnQuestionType.MULTIPLE_CHOICE else LearnQuestionType.WRITTEN,
                        isRetryInBlock = true
                    )
                )
            }
            // Ошибка: AGAIN — повторения и прежний интервал сбрасываются, карточка уходит на короткое повторное изучение.
            answerBaseline = cardBeforeAnswer
            applyGrade(currentCard, AnkiGrade.AGAIN, null)
            gradedInSession.remove(currentCard.sessionKey)
            ratingPending = false
        }
    }

    val changeMode: (LearnMode) -> Unit = { mode ->
        learnMode = mode
        settings.learnMode = mode
        val keep = (currentStepIndex + if (isAnswerSubmitted) 1 else 0).coerceAtMost(blockSteps.size)
        val done = blockSteps.take(keep)
        val retryType = if (mode == LearnMode.MIXED) LearnQuestionType.MULTIPLE_CHOICE else LearnQuestionType.WRITTEN
        val retries = blockSteps.drop(keep).filter { it.isRetryInBlock }
            .map { LearnStepItem(it.card, retryType, true) }
        val tail = SpacedRepetitionEngine.remainingSteps(done, buildSteps(currentBlockCards, selectedGoal)) + retries
        blockSteps.clear()
        blockSteps.addAll(done + tail)
        if (!isAnswerSubmitted) {
            selectedAnswer = null
            writtenInput = ""
            if (currentStepIndex >= blockSteps.size) {
                currentStepIndex = blockSteps.lastIndex
                advanceStepOrBlock()
            }
        }
    }

    val isDictation = learnMode == LearnMode.DICTATION && isWrittenMode
    val voice = rememberDictationVoice(learnMode == LearnMode.DICTATION)
    // Выбранный вручную язык запоминается отдельно для каждой стороны карточки
    val chosenLocales = remember { androidx.compose.runtime.mutableStateMapOf<Boolean, java.util.Locale>() }
    var showVoicePicker by remember { mutableStateOf(false) }
    val chosenLocale = chosenLocales[termAsked]
    val canDictate = isDictation && voice.canSpeak(questionText, chosenLocale)
    val hideQuestion = isDictation && !isAnswerSubmitted && questionText.isNotBlank() && (voice.ready == null || canDictate)

    androidx.compose.runtime.LaunchedEffect(
        canDictate, currentCard.sessionKey, currentStepIndex, currentBlockNumber, questionText, chosenLocale, showGoalBottomSheet
    ) {
        if (canDictate && !isAnswerSubmitted && !showGoalBottomSheet && !showCompletion) {
            voice.speak(questionText, chosenLocale)
        }
    }

    if (showVoicePicker) {
        com.example.quizapp.ui.components.TtsLanguagePickerSheet(
            textToSpeak = questionText,
            ttsEngine = voice.engine,
            recentLanguageTags = recentTtsLanguages,
            onSelectLanguage = { option ->
                chosenLocales[termAsked] = option.locale
                onAddRecentTtsLanguage(option.languageTag)
                showVoicePicker = false
            },
            onClearRecent = onClearRecentTtsLanguages,
            onDismiss = { showVoicePicker = false }
        )
    }

    val overrideWrittenAsCorrect: () -> Unit = {
        if (isAnswerSubmitted && !lastSubmittedCorrect) {
            lastSubmittedCorrect = true
            correctCount++
            wrongCardsInSession.removeAll { it.sessionKey == currentCard.sessionKey }
            missedQueue.removeAll { it.sessionKey == currentCard.sessionKey }
            val retryIndex = blockSteps.indexOfLast {
                it.card.sessionKey == currentCard.sessionKey && it.isRetryInBlock
            }
            if (retryIndex > currentStepIndex) {
                blockSteps.removeAt(retryIndex)
            }
            // Переоценка от состояния ДО ошибочного ответа: ложный AGAIN (lapse, сброс интервала) отменяется целиком.
            applyGrade(currentCard, AnkiGrade.GOOD, answerBaseline)
            gradedInSession.add(currentCard.sessionKey)
            ratingPending = true
        }
    }

    // Оценка «как легко вспомнили» после верного ответа: уточняет первичный GOOD, считая от состояния до ответа.
    val rateRecalled: (AnkiGrade) -> Unit = { grade ->
        if (grade != AnkiGrade.GOOD) {
            applyGrade(currentCard, grade, answerBaseline)
        }
        if (grade == AnkiGrade.AGAIN) {
            if (correctCount > 0) correctCount--
            if (wrongCardsInSession.none { it.sessionKey == currentCard.sessionKey }) wrongCardsInSession.add(currentCard)
            if (missedQueue.none { it.sessionKey == currentCard.sessionKey }) missedQueue.add(currentCard)
            if (!currentStepItem.isRetryInBlock && blockSteps.count { it.card.sessionKey == currentCard.sessionKey && it.isRetryInBlock } == 0) {
                blockSteps.add(
                    LearnStepItem(
                        card = currentCard,
                        questionType = if (learnMode == LearnMode.MIXED) LearnQuestionType.MULTIPLE_CHOICE else LearnQuestionType.WRITTEN,
                        isRetryInBlock = true
                    )
                )
            }
            gradedInSession.remove(currentCard.sessionKey)
        }
        ratingPending = false
        advanceStepOrBlock()
    }

    val remainingDeckCount = (orderedDeck.size - nextUnseenCursor).coerceAtLeast(0) + missedQueue.size

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = "${if (isDailyReview) s.reviewSessionTitle else s.learnMode}" + if (classicMode) "" else s.study.titleBlock(currentBlockNumber),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isDailyReview) {
                                    s.needsReviewTitle
                                } else if (selectedGoal == LearnStudyGoal.EXAM_PREP) {
                                    s.study.examGoal
                                } else {
                                    s.study.memorizeGoalAnki
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        LearnModeChip(learnMode, changeMode)
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("close_learn_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                },
                actions = {
                    Text(
                        text = "${currentStepIndex + 1} / ${blockSteps.size}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        onClick = { showGoalBottomSheet = true },
                        modifier = Modifier.testTag("learn_goal_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.TrackChanges,
                            contentDescription = s.study.sessionGoal,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!isDailyReview) {
                        ShuffleButton(isShuffled) {
                            isShuffled = !isShuffled
                            settings.shuffled = isShuffled
                            applyStudyGoalAndReset(selectedGoal)
                        }
                    }
                    StudyMenu(
                        classic = if (isDailyReview) null else classicMode,
                        onClassicChange = {
                            classicOverride = it
                            classicMode = it
                            applyStudyGoalAndReset(selectedGoal)
                        },
                        direction = direction,
                        onDirectionChange = {
                            direction = it
                            settings.saveDirection(it)
                            if (!isAnswerSubmitted) {
                                selectedAnswer = null
                                writtenInput = ""
                            }
                        },
                        onRestart = if (isDailyReview) null else ({ session.restart() })
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LearnSegmentedHeaderBar(
                completedInBlock = currentStepIndex,
                totalStepsInBlock = blockSteps.size.coerceAtLeast(1),
                remainingTotalCards = (blockSteps.size - currentStepIndex).coerceAtLeast(0) + remainingDeckCount
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = (if (classicMode) s.study.allCards(currentBlockCards.size) else s.study.blockWithCount(currentBlockNumber, currentBlockCards.size)) + " • " +
                            when {
                                learnMode == LearnMode.DICTATION && isWrittenMode -> s.learnModeDictation
                                learnMode == LearnMode.WRITTEN && isWrittenMode -> s.learnModeWritten
                                isWrittenMode -> s.study.stageWritten
                                else -> s.study.stageTest
                            },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }

                if (currentStepItem.isRetryInBlock) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StatusLearningDark.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = s.study.retryBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = StatusLearningDark,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (termAsked) s.definitionLabel else s.termLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        val liveCard = module.cards.find { it.sessionKey == currentCard.sessionKey } ?: currentCard
                        val (statusLabel, statusColor) = when (liveCard.status) {
                            CardMasteryStatus.MASTERED -> s.masteredLabel to StatusMasteredDark
                            CardMasteryStatus.LEARNING -> s.learningLabel to StatusLearningDark
                            CardMasteryStatus.NOT_STUDIED -> if (liveCard.needsReview) {
                                s.needsReviewLabel to MaterialTheme.colorScheme.error
                            } else {
                                s.notStudiedLabel to MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = statusColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (!hideQuestion) {
                        if (currentCard.diagramType != null) {
                            DiagramIllustration(diagramType = currentCard.diagramType)
                        }

                        // При вопросе по термину картинка с обратной стороны выдала бы ответ
                        if (currentCard.hasImage && (termAsked || !currentCard.imageOnBack)) {
                            CardImage(
                                imagePath = currentCard.imagePath,
                                allowFullscreen = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                            )
                        }

                        if (questionText.isNotBlank()) {
                            Text(
                                text = questionText,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (canDictate) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { voice.speak(questionText, chosenLocale) },
                                modifier = Modifier.testTag("dictation_replay_button")
                            ) { Text(s.dictationReplay) }
                            androidx.compose.material3.TextButton(onClick = { showVoicePicker = true }) {
                                Text(s.dictationLanguage)
                            }
                        }
                    } else if (isDictation && (voice.ready != null || questionText.isBlank())) {
                        Text(
                            text = if (questionText.isBlank()) s.dictationImageOnly else s.dictationNoVoice,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (!isWrittenMode) {
                Text(
                    text = if (termAsked) s.chooseCorrectAnswer else s.chooseCorrectDefinition,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    options.forEachIndexed { index, optionText ->
                        val isSelected = selectedAnswer == optionText
                        val isCorrectOption = optionText == correctAnswer

                        val borderColor = when {
                            !isAnswerSubmitted && isSelected -> MaterialTheme.colorScheme.primary
                            isAnswerSubmitted && isCorrectOption -> StatusMasteredDark
                            isAnswerSubmitted && isSelected && !isCorrectOption -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }

                        val bgColor = when {
                            isAnswerSubmitted && isCorrectOption -> StatusMasteredDark.copy(alpha = 0.14f)
                            isAnswerSubmitted && isSelected && !isCorrectOption -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isAnswerSubmitted) {
                                    selectedAnswer = optionText
                                    isAnswerSubmitted = true
                                    val correct = optionText == correctAnswer
                                    recordAnswer(correct)
                                }
                                .testTag("learn_option_$index"),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = bgColor),
                            border = BorderStroke(
                                width = if (isSelected || (isAnswerSubmitted && isCorrectOption)) 2.dp else 1.dp,
                                color = borderColor
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = optionText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )

                                if (isAnswerSubmitted && isCorrectOption) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Correct",
                                        tint = StatusMasteredDark
                                    )
                                } else if (isAnswerSubmitted && isSelected && !isCorrectOption) {
                                    Icon(
                                        imageVector = Icons.Default.Cancel,
                                        contentDescription = "Incorrect",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (termAsked) s.writeTermPrompt else s.writeDefinitionPrompt,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = writtenInput,
                        onValueChange = { raw ->
                            if (!isAnswerSubmitted) {
                                writtenInput = raw.replaceFirstChar { ch ->
                                    if (ch.isLowerCase()) ch.titlecase() else ch.toString()
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("written_answer_input"),
                        label = { Text(if (termAsked) s.typeAnswerHint else s.typeDefinitionHint) },
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (!isAnswerSubmitted && writtenInput.isNotBlank()) {
                                    isAnswerSubmitted = true
                                    val isCorrect = isWrittenAnswerCorrect(writtenInput, typedAnswer)
                                    recordAnswer(isCorrect)
                                }
                            }
                        )
                    )

                    if (!isAnswerSubmitted) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    isAnswerSubmitted = true
                                    recordAnswer(false)
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(s.dontKnow)
                            }
                            Button(
                                onClick = {
                                    isAnswerSubmitted = true
                                    val isCorrect = isWrittenAnswerCorrect(writtenInput, typedAnswer)
                                    recordAnswer(isCorrect)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("check_written_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(s.checkAnswer)
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (lastSubmittedCorrect) {
                                StatusMasteredDark.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = if (lastSubmittedCorrect) s.correctFeedback else s.incorrectFeedback,
                                    fontWeight = FontWeight.Bold,
                                    color = if (lastSubmittedCorrect) StatusMasteredDark else MaterialTheme.colorScheme.onErrorContainer
                                )
                                if (!lastSubmittedCorrect) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${s.correctAnswerIs}: $correctAnswer",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    OutlinedButton(
                                        onClick = overrideWrittenAsCorrect,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("override_written_correct_button"),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, StatusMasteredDark),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = StatusMasteredDark
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = s.study.answerWasCorrect,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isAnswerSubmitted && ratingPending && lastSubmittedCorrect) {
                // Предпросмотр интервалов считается один раз на вопрос, а не при каждой перерисовке.
                val gradePreview = remember(currentCard.sessionKey, currentStepIndex, currentBlockNumber, answerBaseline) {
                    val now = System.currentTimeMillis()
                    val base = answerBaseline ?: currentCard
                    listOf(AnkiGrade.AGAIN, AnkiGrade.HARD, AnkiGrade.GOOD, AnkiGrade.EASY).map { g ->
                        g to ReviewIntervalFormat.format(SpacedRepetitionEngine.previewDelayMs(base, g, now), activeLanguage)
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = s.reviewHowEasy,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        gradePreview.forEach { (grade, intervalLabel) ->
                            val gradeTitle = when (grade) {
                                AnkiGrade.AGAIN -> s.gradeAgainLabel
                                AnkiGrade.HARD -> s.gradeHardLabel
                                AnkiGrade.GOOD -> s.gradeGoodLabel
                                AnkiGrade.EASY -> s.gradeEasyLabel
                            }
                            val isDefault = grade == AnkiGrade.GOOD
                            val gradeColor = when (grade) {
                                AnkiGrade.AGAIN -> MaterialTheme.colorScheme.error
                                AnkiGrade.HARD -> MaterialTheme.colorScheme.tertiary
                                AnkiGrade.GOOD -> MaterialTheme.colorScheme.primary
                                AnkiGrade.EASY -> StatusMasteredDark
                            }
                            OutlinedButton(
                                onClick = { rateRecalled(grade) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("grade_${grade.name.lowercase()}_button"),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                                border = BorderStroke(if (isDefault) 2.dp else 1.dp, gradeColor),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = gradeColor)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = gradeTitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = intervalLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (isAnswerSubmitted) {
                val isLastStepOfBlock = currentStepIndex >= blockSteps.size - 1
                val hasMoreBlocks = nextUnseenCursor < orderedDeck.size || missedQueue.isNotEmpty()
                val buttonLabel = if (isLastStepOfBlock && hasMoreBlocks) {
                    s.study.nextBlock
                } else {
                    s.nextQuestion
                }

                Button(
                    onClick = { advanceStepOrBlock() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .height(54.dp)
                        .testTag("next_question_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = buttonLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showGoalBottomSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var pendingGoal by remember(selectedGoal) { mutableStateOf(selectedGoal) }

        ModalBottomSheet(
            onDismissRequest = { showGoalBottomSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = module.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = s.study.chooseGoal,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    lineHeight = 30.sp,
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                val isExamSelected = pendingGoal == LearnStudyGoal.EXAM_PREP
                Surface(
                    onClick = { pendingGoal = LearnStudyGoal.EXAM_PREP },
                    shape = RoundedCornerShape(26.dp),
                    color = if (isExamSelected) {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = BorderStroke(
                        width = if (isExamSelected) 2.dp else 1.dp,
                        color = if (isExamSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_option_exam_prep")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = s.study.examOption,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = s.study.examOptionHint(classicMode),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = null,
                                tint = StatusLearningDark,
                                modifier = Modifier
                                    .size(20.dp)
                                    .align(Alignment.CenterStart)
                            )
                        }
                    }
                }

                val isMemorizeSelected = pendingGoal == LearnStudyGoal.MEMORIZE_ALL
                Surface(
                    onClick = { pendingGoal = LearnStudyGoal.MEMORIZE_ALL },
                    shape = RoundedCornerShape(26.dp),
                    color = if (isMemorizeSelected) {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = BorderStroke(
                        width = if (isMemorizeSelected) 2.dp else 1.dp,
                        color = if (isMemorizeSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_option_memorize_all")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = s.study.memorizeOption,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = s.study.memorizeOptionHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.FactCheck,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = StatusLearningDark,
                                modifier = Modifier
                                    .size(14.dp)
                                    .align(Alignment.TopEnd)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Button(
                    onClick = {
                        applyStudyGoalAndReset(pendingGoal)
                        showGoalBottomSheet = false
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("start_learn_session_button")
                ) {
                    Text(
                        text = s.study.goToLearn,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showCompletion) {
        AlertDialog(
            onDismissRequest = { showCompletion = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = s.greatJob,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                val denom = totalAttempted.coerceAtLeast(1)
                val pct = (correctCount * 100) / denom
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${s.scoreLabel}: $correctCount / $denom ($pct%)",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = s.study.blocksDoneDefault(currentBlockNumber),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (wrongCardsInSession.isNotEmpty()) {
                        Text(
                            text = "${s.needsReviewTitle}: ${wrongCardsInSession.size}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            },
            confirmButton = {
                if (wrongCardsInSession.isNotEmpty()) {
                    Button(
                        onClick = {
                            val retryList = wrongCardsInSession.toList()
                            wrongCardsInSession.clear()
                            orderedDeck = retryList
                            missedQueue.clear()
                            val (firstBlock, cursor) = SpacedRepetitionEngine.buildNextBlockOf8(retryList, 0, emptyList(), blockSize(retryList))
                            currentBlockCards = firstBlock
                            nextUnseenCursor = cursor
                            currentBlockNumber = 1
                            blockSteps.clear()
                            blockSteps.addAll(buildSteps(firstBlock, selectedGoal))
                            currentStepIndex = 0
                            correctCount = 0
                            totalAttempted = 0
                            selectedAnswer = null
                            writtenInput = ""
                            isAnswerSubmitted = false
                            showCompletion = false
                        },
                        modifier = Modifier.testTag("repeat_unlearned_learn_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("${s.studyUnlearnedBtn} (${wrongCardsInSession.size})")
                    }
                } else {
                    Button(
                        onClick = {
                            applyStudyGoalAndReset(selectedGoal)
                            correctCount = 0
                            totalAttempted = 0
                            showCompletion = false
                        }
                    ) {
                        Text(s.restartBtn)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onBack) {
                    Text(s.study.toModule)
                }
            }
        )
    }
}

@Composable
private fun LearnSegmentedHeaderBar(
    completedInBlock: Int,
    totalStepsInBlock: Int,
    remainingTotalCards: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "$completedInBlock",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val segmentsCount = 4
            for (seg in 0 until segmentsCount) {
                val segProgress = ((completedInBlock.toFloat() / totalStepsInBlock.coerceAtLeast(1)) * segmentsCount)
                val isFilled = seg < segProgress.toInt()
                val isCurrent = seg == segProgress.toInt()
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            when {
                                isFilled -> MaterialTheme.colorScheme.primary
                                isCurrent -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                else -> MaterialTheme.colorScheme.surfaceContainerHighest
                            }
                        )
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.height(36.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Text(
                    text = "$remainingTotalCards",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
