package com.example.quizapp.ui.screens

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import com.example.quizapp.data.model.Flashcard
import com.example.quizapp.data.model.StudyModule
import org.json.JSONArray
import org.json.JSONObject

private const val STUDY_SESSIONS_PREFS = "study_sessions"

internal fun clearStudySessions(context: Context, moduleId: String) {
    val prefs = context.getSharedPreferences(STUDY_SESSIONS_PREFS, Context.MODE_PRIVATE)
    val suffix = ":$moduleId"
    val editor = prefs.edit()
    prefs.all.keys.filter { it.endsWith(suffix) }.forEach { editor.remove(it) }
    editor.apply()
}

internal fun JSONObject.ids(name: String): List<String> {
    val array = optJSONArray(name) ?: return emptyList()
    return List(array.length()) { array.optString(it) }
}

internal fun JSONObject.putCards(name: String, cards: List<Flashcard>): JSONObject =
    put(name, JSONArray(cards.map { it.id }))

internal fun Flashcard.progressJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("score", masteryScore)
    .put("mastered", isMastered)
    .put("reviews", reviewCount)
    .put("needs", needsReview)
    .put("last", lastStudiedTimestamp)
    .put("ease", easeFactor.toDouble())
    .put("interval", intervalDays)
    .put("repetitions", repetitions)
    .put("lapses", lapses)
    .put("next", nextReviewTimestamp)

internal fun Flashcard.withProgress(data: JSONObject): Flashcard = copy(
    masteryScore = data.optInt("score", masteryScore),
    isMastered = data.optBoolean("mastered", isMastered),
    reviewCount = data.optInt("reviews", reviewCount),
    needsReview = data.optBoolean("needs", needsReview),
    lastStudiedTimestamp = data.optLong("last", lastStudiedTimestamp),
    easeFactor = data.optDouble("ease", easeFactor.toDouble()).toFloat(),
    intervalDays = data.optInt("interval", intervalDays),
    repetitions = data.optInt("repetitions", repetitions),
    lapses = data.optInt("lapses", lapses),
    nextReviewTimestamp = data.optLong("next", nextReviewTimestamp)
)

internal class StudySession(
    private val prefs: SharedPreferences,
    private val key: String,
    private val source: List<String>,
    val enabled: Boolean,
    /** false — продолжать с места остановки без вопроса. */
    askResume: Boolean = true
) {
    var saved: JSONObject? = load()
        private set
    var generation by mutableIntStateOf(0)
        private set
    var ask by mutableStateOf(saved != null && askResume)
        private set

    private fun load(): JSONObject? {
        if (!enabled) return null
        val raw = prefs.getString(key, null) ?: return null
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        return json.takeIf { it.ids("source") == source }
    }

    fun cards(name: String, pool: Map<String, Flashcard>): List<Flashcard> =
        saved?.ids(name).orEmpty().mapNotNull { pool[it] }

    fun resume() {
        ask = false
    }

    fun restart() {
        prefs.edit().remove(key).apply()
        saved = null
        ask = false
        generation++
    }

    fun encode(state: JSONObject?): String? =
        state?.put("source", JSONArray(source))?.toString()

    fun write(raw: String?) {
        if (!enabled) return
        if (prefs.getString(key, null) == raw) return
        val editor = prefs.edit()
        if (raw == null) editor.remove(key) else editor.putString(key, raw)
        editor.apply()
    }
}

@Composable
internal fun rememberStudySession(
    mode: String,
    module: StudyModule,
    subset: List<Flashcard>?,
    enabled: Boolean = true
): StudySession {
    val context = LocalContext.current
    return remember(mode, module.id, subset, enabled) {
        val prefs = context.getSharedPreferences(STUDY_SESSIONS_PREFS, Context.MODE_PRIVATE)
        val useSubset = !subset.isNullOrEmpty()
        val cards = if (useSubset) subset!! else module.cards
        val scope = if (useSubset) "subset" else "all"
        StudySession(prefs, "$mode:$scope:${module.id}", cards.map { it.id }, enabled,
            context.getSharedPreferences("study_settings", Context.MODE_PRIVATE).getBoolean("ask_resume", true))
    }
}

@Composable
internal fun StudySession.ResumeDialog(onBack: () -> Unit) {
    val position = saved?.optString("position").orEmpty()
    AlertDialog(
        onDismissRequest = onBack,
        title = { Text(com.example.quizapp.data.locale.L("Продолжить с места остановки?", "Continue where you left off?", "¿Continuar donde lo dejaste?")) },
        text = { if (position.isNotBlank()) Text(position) },
        confirmButton = { TextButton(onClick = { resume() }) { Text(com.example.quizapp.data.locale.L("Продолжить", "Continue", "Continuar")) } },
        dismissButton = { TextButton(onClick = { restart() }) { Text(com.example.quizapp.data.locale.L("Начать заново", "Start over", "Empezar de nuevo")) } }
    )
}

@Composable
internal fun StudySession.Persist(snapshot: () -> JSONObject?) {
    if (!enabled) return
    val current by rememberUpdatedState(snapshot)
    LaunchedEffect(this, generation) {
        snapshotFlow { encode(current()) }.collect { write(it) }
    }
}
