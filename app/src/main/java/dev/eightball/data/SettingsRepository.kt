package dev.eightball.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SelectedBall = longPreferencesKey("selected_ball")
    }

    /** The ball last chosen, or null before the first choice. */
    val selectedBallId: Flow<Long?> = context.dataStore.data.map { it[Keys.SelectedBall] }

    suspend fun selectBall(id: Long) {
        context.dataStore.edit { it[Keys.SelectedBall] = id }
    }
}
