package com.example.quizapp.ui.screens

import android.speech.tts.TextToSpeech
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.quizapp.data.algorithm.SpacedRepetitionEngine
import com.example.quizapp.data.locale.LocalStrings
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.LearnStudyGoal
import com.example.quizapp.data.model.StudyDirection
import com.example.quizapp.data.model.swappedSides
import com.example.quizapp.data.model.StudyModule
import com.example.quizapp.ui.components.FlashcardView
import com.example.quizapp.ui.components.HeaderCounters
import com.example.ui.theme.StatusLearningDark
import com.example.ui.theme.StatusMasteredDark
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlashcardsScreen(
    module: StudyModule,
    customCards: List<Flashcard>? = null,
    onBack: () -> Unit,
    onUpdateMastery: (String, Boolean) -> Unit,
    onToggleStar: (String) -> Unit = {},
    classicMode: Boolean = false,
    /** Оценка с учётом режима, выбранного на этом экране. Без неё вызывается [onUpdateMastery]. */
    onGradeCard: ((cardId: String, isKnown: Boolean, classic: Boolean) -> Unit)? = null,
    onRestoreCard: (Flashcard) -> Unit = {},
    recentTtsLanguages: List<String> = emptyList(),
    onAddRecentTtsLanguage: (String) -> Unit = {},
    onClearRecentTtsLanguages: () -> Unit = {}
) {
    val session = rememberStudySession(
        if (classicMode) "FlashcardsClassic" else "Flashcards",
        module,
        customCards
    )
    if (session.ask) {
        session.ResumeDialog(onBack)
        return
    }
    androidx.compose.runtime.key(session.generation) {
        FlashcardsRound(
            session, module, customCards, onBack, onUpdateMastery, onToggleStar, classicMode, onGradeCard,
            onRestoreCard, recentTtsLanguages, onAddRecentTtsLanguage, onClearRecentTtsLanguages
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FlashcardsRound(
    session: StudySession,
    module: StudyModule,
    customCards: List<Flashcard>? = null,
    onBack: () -> Unit,
    onUpdateMastery: (String, Boolean) -> Unit,
    onToggleStar: (String) -> Unit = {},
    classicByDefault: Boolean = false,
    /** Оценка с учётом режима, выбранного на этом экране. Без неё вызывается [onUpdateMastery]. */
    onGradeCard: ((cardId: String, isKnown: Boolean, classic: Boolean) -> Unit)? = null,
    onRestoreCard: (Flashcard) -> Unit = {},
    recentTtsLanguages: List<String> = emptyList(),
    onAddRecentTtsLanguage: (String) -> Unit = {},
    onClearRecentTtsLanguages: () -> Unit = {}
) {
    val s = LocalStrings.current
    val latestModule by rememberUpdatedState(module)
    val context = LocalContext.current

    val saved = session.saved
    val pool = remember { module.cards.associateBy { it.id } }
    val sourceCards = if (!customCards.isNullOrEmpty()) customCards else module.cards
    var roundCards by remember { mutableStateOf(session.cards("round", pool).ifEmpty { sourceCards }) }
    val settings = remember { StudySettings(context, "cards") }
    // Переключатель в меню действует только на эту сессию, настройку приложения не меняет
    var classicOverride by remember {
        mutableStateOf(saved?.takeIf { it.has("classic") }?.optBoolean("classic"))
    }
    var classicMode by remember { mutableStateOf(classicOverride ?: classicByDefault) }
    var isShuffled by remember { mutableStateOf(saved?.optBoolean("shuffled") ?: settings.shuffled) }
    var direction by remember {
        mutableStateOf(
            StudyDirection.entries.find { it.name == saved?.optString("direction") }
                ?: settings.direction(StudyDirection.TERM_TO_DEFINITION)
        )
    }
    val directionSeed = remember { saved?.optInt("directionSeed") ?: kotlin.random.Random.nextInt() }
    var allOrderedCards by remember {
        mutableStateOf(
            session.cards("order", pool).ifEmpty {
                when {
                    isShuffled -> sourceCards.shuffled()
                    classicMode -> sourceCards
                    else -> SpacedRepetitionEngine.orderCardsForGoal(sourceCards, LearnStudyGoal.MEMORIZE_ALL)
                }
            }
        )
    }
    val blockSize = if (classicMode) allOrderedCards.size.coerceAtLeast(1) else SpacedRepetitionEngine.BLOCK_SIZE

    val missedQueue = remember { mutableStateListOf<Flashcard>().apply { addAll(session.cards("missed", pool)) } }

    val initialBlockPair = remember {
        SpacedRepetitionEngine.buildNextBlockOf8(allOrderedCards, 0, emptyList(), allOrderedCards.size.takeIf { classicMode && it > 0 } ?: SpacedRepetitionEngine.BLOCK_SIZE)
    }

    var currentBlockCards by remember { mutableStateOf(session.cards("block", pool).ifEmpty { initialBlockPair.first }) }
    var nextUnseenCursor by remember { mutableIntStateOf(saved?.optInt("cursor") ?: initialBlockPair.second) }
    var currentBlockNumber by remember { mutableIntStateOf(saved?.optInt("number", 1) ?: 1) }

    var currentIndex by remember { mutableIntStateOf(saved?.optInt("currentIndex") ?: 0) }
    val stepFlipMap = remember { mutableStateMapOf<String, Boolean>() }
    var lastTransitionDir by remember { mutableIntStateOf(1) }
    val activeCardId = currentBlockCards.getOrNull(currentIndex)?.id
    val currentStepKey = "${currentBlockNumber}_${currentIndex}_${activeCardId.orEmpty()}"
    val isFlipped = stepFlipMap[currentStepKey] ?: false
    var hasBeenOpened by remember(currentStepKey) { mutableStateOf(false) }
    var stillLearningCount by remember { mutableIntStateOf(saved?.optInt("stillLearningCount") ?: 0) }
    var knowCount by remember { mutableIntStateOf(saved?.optInt("knowCount") ?: 0) }
    var isAutoPlaying by remember { mutableStateOf(false) }
    var showCompletionDialog by remember { mutableStateOf(false) }

    val missedCardsInSession = remember { mutableStateListOf<Flashcard>().apply { addAll(session.cards("wrong", pool)) } }
    val historyStack = remember {
        mutableStateListOf<Pair<Flashcard, Boolean>>().apply {
            val items = saved?.optJSONArray("history")
            if (items != null) {
                for (i in 0 until items.length()) {
                    val entry = items.optJSONObject(i) ?: continue
                    val card = pool[entry.optString("id")] ?: continue
                    add(card.withProgress(entry) to entry.optBoolean("known"))
                }
            }
        }
    }

    session.Persist {
        if (showCompletionDialog || currentBlockCards.isEmpty() ||
            (currentBlockNumber == 1 && currentIndex == 0 && knowCount + stillLearningCount == 0)
        ) {
            null
        } else {
            val history = JSONArray()
            historyStack.forEach { (card, known) -> history.put(card.progressJson().put("known", known)) }
            JSONObject()
                .putCards("round", roundCards)
                .putCards("order", allOrderedCards)
                .putCards("block", currentBlockCards)
                .putCards("missed", missedQueue)
                .putCards("wrong", missedCardsInSession)
                .put("history", history)
                .put("shuffled", isShuffled)
                .put("direction", direction.name)
                .put("classic", classicOverride)
                .put("directionSeed", directionSeed)
                .put("cursor", nextUnseenCursor)
                .put("number", currentBlockNumber)
                .put("currentIndex", currentIndex)
                .put("knowCount", knowCount)
                .put("stillLearningCount", stillLearningCount)
                .put("position", s.study.positionCard(currentBlockNumber, currentIndex + 1, currentBlockCards.size))
        }
    }

    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsPickerTargetText by remember { mutableStateOf<String?>(null) }

    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.US
            }
        }
        ttsEngine = engine
        onDispose {
            engine?.stop()
            engine?.shutdown()
        }
    }

    val speakCardText: (String) -> Unit = { text ->
        com.example.quizapp.ui.components.SmartTtsHelper.speakSmart(ttsEngine, text)
    }

    val orderCards: (List<Flashcard>) -> List<Flashcard> = { cards ->
        if (isShuffled) {
            cards.shuffled()
        } else if (classicMode) {
            cards
        } else {
            // Порядок зависит от прогресса, а в roundCards лежат копии на начало раунда
            val latest = latestModule.cards.associateBy { it.id }
            SpacedRepetitionEngine.orderCardsForGoal(cards.map { latest[it.id] ?: it }, LearnStudyGoal.MEMORIZE_ALL)
        }
    }

    val advanceToNextBlockOrFinish: () -> Unit = {
        if (!classicMode && (nextUnseenCursor < allOrderedCards.size || missedQueue.isNotEmpty())) {
            val (nextBlock, newCursor) = SpacedRepetitionEngine.buildNextBlockOf8(
                allOrderedCards = allOrderedCards,
                startIndex = nextUnseenCursor,
                missedQueue = missedQueue.toList()
            )
            val pulledIds = nextBlock.map { it.id }.toSet()
            missedQueue.removeAll { it.id in pulledIds }

            if (nextBlock.isNotEmpty()) {
                currentBlockCards = nextBlock
                nextUnseenCursor = newCursor
                currentBlockNumber++
                currentIndex = 0
                lastTransitionDir = 1
                hasBeenOpened = false
                historyStack.clear()
            } else {
                isAutoPlaying = false
                showCompletionDialog = true
            }
        } else {
            isAutoPlaying = false
            showCompletionDialog = true
        }
    }

    LaunchedEffect(isAutoPlaying, currentStepKey, isFlipped) {
        if (isAutoPlaying && currentBlockCards.isNotEmpty() && !showCompletionDialog) {
            delay(2200)
            val activeCard = currentBlockCards[currentIndex]
            if (!isFlipped) {
                stepFlipMap[currentStepKey] = true
                hasBeenOpened = true
                speakCardText(if (direction.isTermAsked(activeCard, directionSeed)) activeCard.term else activeCard.definition)
            } else {
                lastTransitionDir = 1
                hasBeenOpened = false
                if (currentIndex < currentBlockCards.size - 1) {
                    currentIndex++
                    val nextCard = currentBlockCards[currentIndex]
                    speakCardText(if (direction.isTermAsked(nextCard, directionSeed)) nextCard.definition else nextCard.term)
                } else {
                    advanceToNextBlockOrFinish()
                }
            }
        }
    }

    val handleCardDecision: (Boolean) -> Unit = { known ->
        if (currentBlockCards.isNotEmpty()) {
            val currentCard = currentBlockCards[currentIndex]
            historyStack.add((latestModule.cards.find { it.id == currentCard.id } ?: currentCard) to known)
            if (known) {
                knowCount++
                missedCardsInSession.removeAll { it.id == currentCard.id }
                missedQueue.removeAll { it.id == currentCard.id }
            } else {
                stillLearningCount++
                if (missedCardsInSession.none { it.id == currentCard.id }) {
                    missedCardsInSession.add(currentCard)
                }
                if (!classicMode && missedQueue.none { it.id == currentCard.id }) {
                    missedQueue.add(currentCard)
                }
            }
            if (onGradeCard != null) onGradeCard(currentCard.id, known, classicMode)
            else onUpdateMastery(currentCard.id, known)
            lastTransitionDir = if (known) 1 else -1
            hasBeenOpened = false
            if (currentIndex < currentBlockCards.size - 1) {
                currentIndex++
            } else {
                advanceToNextBlockOrFinish()
            }
        }
    }

    val applyOrder: (Boolean) -> Unit = { shuffled ->
        isShuffled = shuffled
        settings.shuffled = shuffled
        allOrderedCards = orderCards(roundCards)
        if (classicMode) {
            knowCount = 0
            stillLearningCount = 0
            missedCardsInSession.clear()
        }
        missedQueue.clear()
        val (firstBlock, cursor) = SpacedRepetitionEngine.buildNextBlockOf8(allOrderedCards, 0, emptyList(), allOrderedCards.size.takeIf { classicMode && it > 0 } ?: SpacedRepetitionEngine.BLOCK_SIZE)
        currentBlockCards = firstBlock
        nextUnseenCursor = cursor
        currentBlockNumber = 1
        currentIndex = 0
        stepFlipMap.clear()
        lastTransitionDir = 1
        hasBeenOpened = false
        historyStack.clear()
    }

    val totalBlocksEstimate = ((allOrderedCards.size + SpacedRepetitionEngine.BLOCK_SIZE - 1) / SpacedRepetitionEngine.BLOCK_SIZE).coerceAtLeast(1)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = module.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (!classicMode) Text(
                            text = s.study.flashcardsBlockHint(currentBlockNumber, SpacedRepetitionEngine.BLOCK_SIZE),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("close_flashcards_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                },
                actions = {
                    ShuffleButton(isShuffled) { applyOrder(!isShuffled) }
                    IconButton(
                        onClick = { isAutoPlaying = !isAutoPlaying },
                        modifier = Modifier.testTag("autoplay_button")
                    ) {
                        Icon(
                            imageVector = if (isAutoPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = s.autoPlay,
                            tint = if (isAutoPlaying) StatusLearningDark else MaterialTheme.colorScheme.primary
                        )
                    }
                    StudyMenu(
                        classic = classicMode,
                        onClassicChange = {
                            classicOverride = it
                            classicMode = it
                            knowCount = 0
                            stillLearningCount = 0
                            missedCardsInSession.clear()
                            isAutoPlaying = false
                            applyOrder(isShuffled)
                        },
                        direction = direction,
                        onDirectionChange = {
                            direction = it
                            settings.saveDirection(it)
                            stepFlipMap.clear()
                            isAutoPlaying = false
                        },
                        onRestart = { session.restart() }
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
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (classicMode) {
                LinearProgressIndicator(
                    progress = { (currentIndex + 1f) / currentBlockCards.size.coerceAtLeast(1) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                )
            } else SegmentedBlockProgressBar(
                currentStepInBlock = currentIndex,
                totalStepsInBlock = currentBlockCards.size.coerceAtLeast(1),
                blockNumber = currentBlockNumber,
                totalBlocksEstimate = totalBlocksEstimate,
                remainingInDeck = (allOrderedCards.size - nextUnseenCursor).coerceAtLeast(0) + missedQueue.size
            )

            HeaderCounters(
                stillLearningCount = stillLearningCount,
                knowCount = knowCount,
                currentIndex = currentIndex,
                totalCount = currentBlockCards.size.coerceAtLeast(1)
            )

            Spacer(modifier = Modifier.height(6.dp))

            if (currentBlockCards.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = currentStepKey,
                        transitionSpec = {
                            val dir = if (lastTransitionDir >= 0) 1 else -1
                            (slideInHorizontally(animationSpec = tween(220)) { width -> width / 3 * dir } +
                                fadeIn(animationSpec = tween(200)))
                                .togetherWith(
                                    slideOutHorizontally(animationSpec = tween(180)) { width -> -width / 4 * dir } +
                                        fadeOut(animationSpec = tween(160))
                                )
                        },
                        label = "flashcard_page_transition"
                    ) { stepKey ->
                        val parts = stepKey.split("_", limit = 3)
                        val cardIdInStep = parts.getOrNull(2).orEmpty()
                        val cardInStep = module.cards.find { it.id == cardIdInStep }
                            ?: currentBlockCards.find { it.id == cardIdInStep }
                            ?: currentBlockCards[currentIndex]
                        val stepIsFlipped = stepFlipMap[stepKey] ?: false
                        FlashcardView(
                            card = if (direction.isTermAsked(cardInStep, directionSeed)) cardInStep.swappedSides() else cardInStep,
                            reversed = direction.isTermAsked(cardInStep, directionSeed),
                            isFlipped = stepIsFlipped,
                            onFlip = {
                                val nextState = !(stepFlipMap[stepKey] ?: false)
                                stepFlipMap[stepKey] = nextState
                                if (nextState) {
                                    hasBeenOpened = true
                                }
                            },
                            onSwipeLeft = { handleCardDecision(false) },
                            onSwipeRight = { handleCardDecision(true) },
                            onSpeak = { text -> speakCardText(text) },
                            onLongPressSpeak = { text -> ttsPickerTargetText = text },
                            onToggleStar = { onToggleStar(cardInStep.id) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { handleCardDecision(false) },
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("still_learning_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = s.stillLearning,
                        tint = StatusLearningDark,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = s.stillLearning,
                        color = StatusLearningDark,
                        fontWeight = FontWeight.Bold
                    )
                }

                FilledTonalIconButton(
                    onClick = {
                        if (historyStack.isNotEmpty() && currentIndex > 0) {
                            val (prevCard, lastKnown) = historyStack.removeAt(historyStack.lastIndex)
                            lastTransitionDir = -1
                            onRestoreCard(prevCard)
                            if (!lastKnown) missedCardsInSession.removeAll { it.id == prevCard.id }
                            currentIndex--
                            val restoredKey = "${currentBlockNumber}_${currentIndex}_${prevCard.id}"
                            stepFlipMap[restoredKey] = false
                            hasBeenOpened = false
                            if (lastKnown && knowCount > 0) knowCount--
                            if (!lastKnown && stillLearningCount > 0) {
                                stillLearningCount--
                                missedQueue.removeAll { it.id == prevCard.id }
                            }
                        }
                    },
                    enabled = historyStack.isNotEmpty() && currentIndex > 0,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("undo_card_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Undo"
                    )
                }

                OutlinedButton(
                    onClick = { handleCardDecision(true) },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = StatusMasteredDark
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("know_card_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = s.knowCard,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = s.knowCard,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showCompletionDialog) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = s.greatJob,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${s.knowCard}: $knowCount  •  ${s.stillLearning}: $stillLearningCount",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val totalReviewed = (knowCount + stillLearningCount).coerceAtLeast(1)
                    val percentage = (knowCount * 100) / totalReviewed
                    LinearProgressIndicator(
                        progress = { percentage / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = StatusMasteredDark,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Text(
                        text = if (classicMode) {
                            "${s.unansweredLabel}: ${(allOrderedCards.size - knowCount - stillLearningCount).coerceAtLeast(0)} • ${s.scoreLabel}: $percentage%"
                        } else {
                            s.study.blocksDone(blockSize, currentBlockNumber) + " • ${s.scoreLabel}: $percentage%"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                if (missedCardsInSession.isNotEmpty()) {
                    Button(
                        onClick = {
                            roundCards = missedCardsInSession.toList()
                            allOrderedCards = orderCards(roundCards)
                            missedCardsInSession.clear()
                            missedQueue.clear()
                            historyStack.clear()
                            val (firstBlock, cursor) = SpacedRepetitionEngine.buildNextBlockOf8(allOrderedCards, 0, emptyList(), allOrderedCards.size.takeIf { classicMode && it > 0 } ?: SpacedRepetitionEngine.BLOCK_SIZE)
                            currentBlockCards = firstBlock
                            nextUnseenCursor = cursor
                            currentBlockNumber = 1
                            currentIndex = 0
                            knowCount = 0
                            stillLearningCount = 0
                            stepFlipMap.clear()
                            lastTransitionDir = 1
                            showCompletionDialog = false
                        },
                        modifier = Modifier.testTag("repeat_unlearned_flashcards_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("${s.studyUnlearnedBtn} (${missedCardsInSession.size})")
                    }
                } else {
                    Button(
                        onClick = {
                            roundCards = sourceCards
                            allOrderedCards = orderCards(sourceCards)
                            missedQueue.clear()
                            historyStack.clear()
                            val (firstBlock, cursor) = SpacedRepetitionEngine.buildNextBlockOf8(allOrderedCards, 0, emptyList(), allOrderedCards.size.takeIf { classicMode && it > 0 } ?: SpacedRepetitionEngine.BLOCK_SIZE)
                            currentBlockCards = firstBlock
                            nextUnseenCursor = cursor
                            currentBlockNumber = 1
                            currentIndex = 0
                            knowCount = 0
                            stillLearningCount = 0
                            stepFlipMap.clear()
                            lastTransitionDir = 1
                            showCompletionDialog = false
                        }
                    ) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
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

    val pickerText = ttsPickerTargetText
    if (pickerText != null) {
        com.example.quizapp.ui.components.TtsLanguagePickerSheet(
            textToSpeak = pickerText,
            ttsEngine = ttsEngine,
            recentLanguageTags = recentTtsLanguages,
            onSelectLanguage = { option ->
                com.example.quizapp.ui.components.SmartTtsHelper.speakWithLocale(
                    tts = ttsEngine,
                    text = pickerText,
                    targetLocale = option.locale
                )
                onAddRecentTtsLanguage(option.languageTag)
                ttsPickerTargetText = null
            },
            onClearRecent = onClearRecentTtsLanguages,
            onDismiss = { ttsPickerTargetText = null }
        )
    }
}

@Composable
fun SegmentedBlockProgressBar(
    currentStepInBlock: Int,
    totalStepsInBlock: Int,
    blockNumber: Int,
    totalBlocksEstimate: Int,
    remainingInDeck: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "${currentStepInBlock + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val segments = totalStepsInBlock.coerceIn(1, 16)
                for (i in 0 until segments) {
                    val isDone = i < currentStepInBlock
                    val isCurrent = i == currentStepInBlock
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                when {
                                    isDone -> StatusMasteredDark
                                    isCurrent -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                }
                            )
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.height(32.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 10.dp)
                ) {
                    val totalLeft = (totalStepsInBlock - currentStepInBlock) + remainingInDeck
                    Text(
                        text = "$totalLeft",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
