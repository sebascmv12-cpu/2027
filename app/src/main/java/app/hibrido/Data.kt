package app.hibrido

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity data class Run(@PrimaryKey(autoGenerate = true) val id: Long = 0, val date: String, val km: Double, val seconds: Int, val type: String, val rpe: String, val notes: String)
@Entity data class SetLog(@PrimaryKey(autoGenerate = true) val id: Long = 0, val date: String, val exercise: String, val reps: Int, val rir: String, val technique: String, val kg: String, val rest: String)
@Entity data class Food(@PrimaryKey val date: String, val kcal: Int, val protein: Int, val carbs: Int, val fat: Int, val water: String)

@Dao interface LogDao {
    @Insert suspend fun add(r: Run)
    @Insert suspend fun add(s: SetLog)
    @Upsert suspend fun save(f: Food)
    @Delete suspend fun delete(r: Run)
    @Delete suspend fun delete(s: SetLog)
    @Query("SELECT * FROM Run ORDER BY date DESC, id DESC") fun runs(): Flow<List<Run>>
    @Query("SELECT * FROM SetLog ORDER BY date DESC, id DESC") fun sets(): Flow<List<SetLog>>
    @Query("SELECT * FROM Food ORDER BY date DESC") fun food(): Flow<List<Food>>
}

@Database(entities = [Run::class, SetLog::class, Food::class], version = 1, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun dao(): LogDao
    companion object {
        fun create(c: Context) = Room.databaseBuilder(c, Db::class.java, "hibrido.db").build()
    }
}
