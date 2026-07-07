package com.example.chess.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "chess_games")
data class ChessGameEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val fen: String,
    val playerColor: String,
    val difficulty: String,
    val status: String, // ONGOING, WHITE_WIN_CHECKMATE, DRAW_STALEMATE, etc.
    val movesListCsv: String, // e.g. "e2e4,e7e5,g1f3"
    val movesAlgebraicCsv: String, // e.g. "e4,e5,Nf3"
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface ChessGameDao {
    @Query("SELECT * FROM chess_games ORDER BY timestamp DESC")
    fun getAllGames(): Flow<List<ChessGameEntity>>

    @Query("SELECT * FROM chess_games WHERE status = 'ONGOING' ORDER BY timestamp DESC")
    fun getActiveGames(): Flow<List<ChessGameEntity>>

    @Query("SELECT * FROM chess_games WHERE id = :id")
    suspend fun getGameById(id: Int): ChessGameEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGame(game: ChessGameEntity): Long

    @Query("DELETE FROM chess_games WHERE id = :id")
    suspend fun deleteGameById(id: Int)

    @Query("DELETE FROM chess_games")
    suspend fun deleteAllGames()
}

@Database(entities = [ChessGameEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chessGameDao(): ChessGameDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "chess_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

class ChessGameRepository(private val chessGameDao: ChessGameDao) {
    val allGames: Flow<List<ChessGameEntity>> = chessGameDao.getAllGames()
    val activeGames: Flow<List<ChessGameEntity>> = chessGameDao.getActiveGames()

    suspend fun getGameById(id: Int): ChessGameEntity? {
        return chessGameDao.getGameById(id)
    }

    suspend fun saveGame(game: ChessGameEntity): Int {
        return chessGameDao.insertGame(game).toInt()
    }

    suspend fun deleteGame(id: Int) {
        chessGameDao.deleteGameById(id)
    }

    suspend fun clearHistory() {
        chessGameDao.deleteAllGames()
    }
}
