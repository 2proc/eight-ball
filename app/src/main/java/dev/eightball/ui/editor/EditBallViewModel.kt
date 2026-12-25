package dev.eightball.ui.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dev.eightball.AppContainer
import dev.eightball.data.Ball
import dev.eightball.data.Billiards
import dev.eightball.data.DefaultBalls
import dev.eightball.ui.EditBallRoute
import kotlinx.coroutines.launch

class EditBallViewModel(private val container: AppContainer, savedState: SavedStateHandle) : ViewModel() {

    private val ballId = savedState.toRoute<EditBallRoute>().ballId
    private var original: Ball? = null

    val isNew = ballId == 0L
    var loaded by mutableStateOf(isNew)
        private set

    var name by mutableStateOf("")
    var prismColor by mutableIntStateOf(PrismColors.first().argb)
    var liquidColor by mutableIntStateOf(LiquidColors.first().argb)
    var billiard by mutableIntStateOf(Billiards.EIGHT)
    val answers = mutableStateListOf<String>()

    /** Index of the answer shown in the preview. */
    var previewIndex by mutableIntStateOf(0)

    val previewText: String
        get() = answers.getOrNull(previewIndex)?.takeIf { it.isNotBlank() }
            ?: answers.firstOrNull { it.isNotBlank() }
            ?: "Your answer here"

    val canSave: Boolean get() = loaded && answers.any { it.isNotBlank() }

    private var initial: Snapshot? = null

    /** Whether leaving would lose edits. */
    val hasChanges: Boolean get() = loaded && initial != snapshot()

    private data class Snapshot(val name: String, val prism: Int, val liquid: Int, val billiard: Int, val answers: List<String>)

    private fun snapshot() =
        Snapshot(name.trim(), prismColor, liquidColor, billiard, answers.map { it.trim() }.filter { it.isNotEmpty() })

    init {
        if (isNew) {
            answers += listOf("", "")
            initial = snapshot()
        } else {
            viewModelScope.launch {
                container.balls.get(ballId)?.let { ball ->
                    original = ball
                    name = ball.name
                    prismColor = ball.prismColor
                    liquidColor = ball.liquidColor
                    billiard = ball.billiard
                    answers += ball.answers
                }
                initial = snapshot()
                loaded = true
            }
        }
    }

    fun setAnswer(index: Int, text: String) {
        answers[index] = text.take(Ball.MAX_ANSWER_LENGTH)
        previewIndex = index
    }

    /** Adds a blank answer at the end and returns its index, or null when the die is full. */
    fun addAnswer(): Int? {
        if (answers.size >= Ball.MAX_ANSWERS) return null
        answers += ""
        previewIndex = answers.lastIndex
        return answers.lastIndex
    }

    /**
     * Enter in answer [index]: opens a blank answer right below it, like a list app, and returns
     * the index to focus. Moves on to the next answer instead when this one is blank or the die
     * is full; null when there's nowhere to go.
     */
    fun answerAfter(index: Int): Int? {
        if (answers.size < Ball.MAX_ANSWERS && answers[index].isNotBlank()) {
            answers.add(index + 1, "")
            previewIndex = index + 1
            return index + 1
        }
        return (index + 1).takeIf { it < answers.size }
    }

    fun removeAnswer(index: Int) {
        answers.removeAt(index)
        previewIndex = previewIndex.coerceAtMost(answers.lastIndex).coerceAtLeast(0)
    }

    fun useAnswers(preset: List<String>) {
        answers.clear()
        answers += preset.take(Ball.MAX_ANSWERS)
        previewIndex = 0
    }

    fun save(onSaved: () -> Unit) {
        if (!canSave) return
        viewModelScope.launch {
            val ball = Ball(
                id = original?.id ?: 0,
                name = name.trim().ifEmpty { "Untitled ball" },
                prismColor = prismColor,
                liquidColor = liquidColor,
                answers = answers.map { it.trim() }.filter { it.isNotEmpty() },
                createdAt = original?.createdAt ?: System.currentTimeMillis(),
                billiard = billiard,
            )
            container.balls.select(container.balls.save(ball))
            onSaved()
        }
    }

    companion object {
        val AnswerPresets: List<Pair<String, List<String>>> = DefaultBalls.all.map { it.name to it.answers }
    }
}

data class NamedColor(val name: String, val argb: Int)

val PrismColors = listOf(
    NamedColor("Indigo", 0xFF3D5AFE.toInt()),
    NamedColor("Blue", 0xFF2979FF.toInt()),
    NamedColor("Teal", 0xFF00BFA5.toInt()),
    NamedColor("Green", 0xFF00C853.toInt()),
    NamedColor("Lime", 0xFFAEEA00.toInt()),
    NamedColor("Yellow", 0xFFFFD600.toInt()),
    NamedColor("Orange", 0xFFFF9100.toInt()),
    NamedColor("Red", 0xFFFF1744.toInt()),
    NamedColor("Pink", 0xFFF50057.toInt()),
    NamedColor("Purple", 0xFFD500F9.toInt()),
    NamedColor("Violet", 0xFF651FFF.toInt()),
    NamedColor("White", 0xFFF2F2F2.toInt()),
)

val LiquidColors = listOf(
    NamedColor("Midnight", 0xFF0D1440.toInt()),
    NamedColor("Deep sea", 0xFF032B36.toInt()),
    NamedColor("Forest", 0xFF04220F.toInt()),
    NamedColor("Ember", 0xFF2A1405.toInt()),
    NamedColor("Wine", 0xFF2D0614.toInt()),
    NamedColor("Plum", 0xFF1F0A33.toInt()),
    NamedColor("Ink", 0xFF0A0A0F.toInt()),
    NamedColor("Smoke", 0xFF2B2E33.toInt()),
)
