package dev.eightball.ui.ball

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.eightball.AppContainer
import dev.eightball.data.Ball
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BallViewModel(private val container: AppContainer) : ViewModel() {

    val current: StateFlow<Ball?> = container.balls.current
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val balls: StateFlow<List<Ball>> = container.balls.balls
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun select(id: Long) {
        viewModelScope.launch { container.balls.select(id) }
    }
}
