package dev.eightball.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json

@Dao
interface BallDao {
    @Query("SELECT * FROM balls ORDER BY createdAt")
    fun all(): Flow<List<Ball>>

    @Query("SELECT * FROM balls WHERE id = :id")
    suspend fun get(id: Long): Ball?

    @Query("SELECT COUNT(*) FROM balls")
    suspend fun count(): Int

    /** Returns the new row id, or -1 when an existing ball was updated. */
    @Upsert
    suspend fun upsert(ball: Ball): Long

    @Delete
    suspend fun delete(ball: Ball)
}

class Converters {
    @TypeConverter
    fun answersToJson(answers: List<String>): String = Json.encodeToString(answers)

    @TypeConverter
    fun answersFromJson(json: String): List<String> = Json.decodeFromString(json)
}

@Database(entities = [Ball::class], version = 3)
@TypeConverters(Converters::class)
abstract class BallDatabase : RoomDatabase() {
    abstract fun ballDao(): BallDao

    companion object {
        fun create(context: Context): BallDatabase =
            Room.databaseBuilder(context, BallDatabase::class.java, "balls.db")
                .addCallback(SeedDefaults)
                .addMigrations(ClassicAnswers, BilliardShells)
                .build()
    }

    /** 1.1.0 gave Classic the original toy's answers; update the seeded Classic if it's unedited. */
    private object ClassicAnswers : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            val converters = Converters()
            db.execSQL(
                "UPDATE balls SET answers = ? WHERE createdAt = 1 AND answers = ?",
                arrayOf(
                    converters.answersToJson(DefaultBalls.classicAnswers),
                    converters.answersToJson(DefaultBalls.oldClassicAnswers),
                ),
            )
        }
    }

    /** 1.2.0 lets a ball be any billiard ball; existing ones stay the 8. */
    private object BilliardShells : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE balls ADD COLUMN billiard INTEGER NOT NULL DEFAULT 8")
        }
    }

    /** Inserts the default balls when the database is first created, before anything reads it. */
    private object SeedDefaults : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            val converters = Converters()
            DefaultBalls.all.forEach { ball ->
                db.insert(
                    "balls",
                    SQLiteDatabase.CONFLICT_ABORT,
                    ContentValues().apply {
                        put("name", ball.name)
                        put("prismColor", ball.prismColor)
                        put("liquidColor", ball.liquidColor)
                        put("answers", converters.answersToJson(ball.answers))
                        put("createdAt", ball.createdAt)
                        put("billiard", ball.billiard)
                    },
                )
            }
        }
    }
}
