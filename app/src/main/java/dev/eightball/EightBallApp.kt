package dev.eightball

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.eightball.data.BallDatabase
import dev.eightball.data.BallRepository
import dev.eightball.data.SettingsRepository

class EightBallApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Hand-rolled dependency container; the app is small enough not to need a DI framework. */
class AppContainer(context: Context) {
    val settings = SettingsRepository(context)
    val balls = BallRepository(BallDatabase.create(context).ballDao(), settings)
}

/** Creates a ViewModel scoped to the current nav entry with access to the [AppContainer]. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(
    crossinline create: (container: AppContainer, savedState: SavedStateHandle) -> VM,
): VM = viewModel {
    val app = this[APPLICATION_KEY] as EightBallApp
    create(app.container, createSavedStateHandle())
}
