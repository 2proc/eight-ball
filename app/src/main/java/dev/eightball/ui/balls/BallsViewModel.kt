package dev.eightball.ui.balls

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.eightball.AppContainer
import dev.eightball.data.Ball
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BallsState(val balls: List<Ball>, val currentId: Long?)

class BallsViewModel(private val container: AppContainer) : ViewModel() {

    val state: StateFlow<BallsState?> = combine(container.balls.balls, container.balls.current) { balls, current ->
        BallsState(balls, current?.id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun select(id: Long) = launch { container.balls.select(id) }

    fun duplicate(ball: Ball) = launch {
        val copy = ball.copy(id = 0, name = "${ball.name} copy".take(Ball.MAX_NAME_LENGTH), createdAt = System.currentTimeMillis())
        container.balls.save(copy)
    }

    /** Deletes [ball] and reports whether it could be (the last ball always stays). */
    fun delete(ball: Ball, onResult: (deleted: Boolean) -> Unit) = launch { onResult(container.balls.delete(ball)) }

    fun restore(ball: Ball) = launch { container.balls.save(ball) }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
