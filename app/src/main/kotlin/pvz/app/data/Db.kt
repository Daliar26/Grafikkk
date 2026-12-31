package pvz.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Замена смены на конкретную дату и объект. Одна запись на пару (дата, объект). */
@Entity(tableName = "overrides", primaryKeys = ["date", "objectId"])
data class OverrideEntity(
    val date: String,       // yyyy-MM-dd
    val objectId: String,   // имя ObjectId
    val employee: String,   // имя Employee
    val note: String?
)

/** Личная заметка сотрудника на дату. */
@Entity(tableName = "notes", primaryKeys = ["employee", "date"])
data class NoteEntity(
    val employee: String,
    val date: String,
    val text: String
)

@Dao
interface ScheduleDao {

    @Query("SELECT * FROM overrides")
    fun overrides(): Flow<List<OverrideEntity>>

    @Upsert
    suspend fun upsertOverride(row: OverrideEntity)

    @Query("DELETE FROM overrides WHERE date = :date AND objectId = :objectId")
    suspend fun deleteOverride(date: String, objectId: String)

    @Query("SELECT * FROM notes WHERE employee = :employee")
    fun notes(employee: String): Flow<List<NoteEntity>>

    @Upsert
    suspend fun upsertNote(row: NoteEntity)

    @Query("DELETE FROM notes WHERE employee = :employee AND date = :date")
    suspend fun deleteNote(employee: String, date: String)
}

@Database(entities = [OverrideEntity::class, NoteEntity::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {

    abstract fun scheduleDao(): ScheduleDao

    companion object {
        fun build(context: Context): AppDb =
            Room.databaseBuilder(context, AppDb::class.java, "pvz.db").build()
    }
}
