package pvz.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** Замена смены на конкретную дату и объект. Одна запись на пару (дата, объект). */
@Entity(tableName = "overrides", primaryKeys = ["date", "objectId"])
data class OverrideEntity(
    val date: String,       // yyyy-MM-dd
    val objectId: String,   // id объекта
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

/** Объект, добавленный администратором. Базовые объекты в таблицу не пишутся. */
@Entity(tableName = "objects")
data class ObjectEntity(
    @PrimaryKey val id: String,
    val title: String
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

    @Query("SELECT * FROM objects ORDER BY title")
    fun objects(): Flow<List<ObjectEntity>>

    @Upsert
    suspend fun upsertObject(row: ObjectEntity)
}

@Database(
    entities = [OverrideEntity::class, NoteEntity::class, ObjectEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDb : RoomDatabase() {

    abstract fun scheduleDao(): ScheduleDao

    companion object {
        /** Добавляет таблицу объектов и переводит старые id замен на новые. Данные сохраняются. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `objects` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("UPDATE overrides SET objectId = 'beb' WHERE objectId = 'BEBELYA'")
                db.execSQL("UPDATE overrides SET objectId = 'azi' WHERE objectId = 'AZINA'")
            }
        }

        fun build(context: Context): AppDb =
            Room.databaseBuilder(context, AppDb::class.java, "pvz.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
