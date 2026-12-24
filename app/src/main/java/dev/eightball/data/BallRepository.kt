package dev.eightball.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class BallRepository(private val dao: BallDao, private val settings: SettingsRepository) {

    val balls: Flow<List<Ball>> = dao.all()

    /** The ball on screen: the selected one, or the first if it was deleted or never chosen. */
    val current: Flow<Ball?> = combine(balls, settings.selectedBallId) { balls, id -> pickCurrent(balls, id) }

    suspend fun get(id: Long): Ball? = dao.get(id)

    /** Saves [ball] and returns its id. */
    suspend fun save(ball: Ball): Long {
        val rowId = dao.upsert(ball)
        return if (ball.id == 0L) rowId else ball.id
    }

    suspend fun select(id: Long) = settings.selectBall(id)

    /** Deletes [ball] unless it is the last one; returns whether it was deleted. */
    suspend fun delete(ball: Ball): Boolean {
        if (dao.count() <= 1) return false
        dao.delete(ball)
        return true
    }
}

internal fun pickCurrent(balls: List<Ball>, selectedId: Long?): Ball? =
    balls.firstOrNull { it.id == selectedId } ?: balls.firstOrNull()
