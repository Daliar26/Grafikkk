package pvz.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.glance.appwidget.updateAll
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.security.SecureRandom
import java.time.LocalDate
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import pvz.app.widget.ScheduleWidget
import pvz.schedule.Employee
import pvz.schedule.ObjectId
import pvz.schedule.Schedule
import pvz.schedule.Shift

private val Context.dataStore by preferencesDataStore(name = "pvz_prefs")
private val KEY_EMP = stringPreferencesKey("employee")
private val KEY_OBJ = stringPreferencesKey("object")
private val KEY_PIN = stringPreferencesKey("pin")

/** Стартовый PIN администратора. В хранилище попадает только PBKDF2-хеш. */
private const val DEFAULT_PIN = "3954"
private const val PBKDF2_ITERATIONS = 120_000

class ScheduleRepository(
    private val context: Context,
    private val dao: ScheduleDao
) {
    private val store = context.dataStore
    private val adminState = MutableStateFlow(false)

    val isAdmin: StateFlow<Boolean> = adminState.asStateFlow()

    val selectedEmployee: Flow<Employee?> = store.data.map { p ->
        p[KEY_EMP]?.let { name -> Employee.entries.firstOrNull { it.name == name } }
    }

    /** "beb", "azi", "all" или null, если объект ещё не выбран. */
    val selectedObject: Flow<String?> = store.data.map { p -> p[KEY_OBJ] }

    val overrides: Flow<List<OverrideEntity>> = dao.overrides()

    val myNotes: Flow<List<NoteEntity>> = selectedEmployee.flatMapLatest { e ->
        if (e == null) flowOf<List<NoteEntity>>(emptyList()) else dao.notes(e.name)
    }

    /** Исключения из кода, перекрытые записями из БД, плюс записи из БД. */
    fun buildSchedule(rows: List<OverrideEntity>): Schedule {
        val dbShifts = rows.map { it.toShift() }
        val dbKeys = dbShifts.map { it.date to it.objectId }.toSet()
        val codeShifts = Schedule.DEFAULT_SHIFTS.filter { (it.date to it.objectId) !in dbKeys }
        return Schedule(codeShifts + dbShifts)
    }

    suspend fun notesOnce(employee: Employee): List<NoteEntity> =
        dao.notes(employee.name).first()

    suspend fun setEmployee(employee: Employee?) {
        store.edit { p -> if (employee == null) p.remove(KEY_EMP) else p.set(KEY_EMP, employee.name) }
    }

    suspend fun setObject(key: String?) {
        store.edit { p -> if (key == null) p.remove(KEY_OBJ) else p.set(KEY_OBJ, key) }
    }

    fun exitAdmin() {
        adminState.value = false
    }

    suspend fun tryAdminLogin(pin: String): Boolean {
        val stored = store.data.first()[KEY_PIN] ?: return false
        val parts = stored.split(":")
        if (parts.size != 2) return false
        val ok = pinHash(pin, parts[0].hexToBytes()) == parts[1]
        if (ok) adminState.value = true
        return ok
    }

    suspend fun ensurePin() {
        if (store.data.first()[KEY_PIN] != null) return
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val stored = salt.toHex() + ":" + pinHash(DEFAULT_PIN, salt)
        store.edit { p -> p.set(KEY_PIN, stored) }
    }

    suspend fun setOverride(date: LocalDate, obj: ObjectId, employee: Employee) {
        dao.upsertOverride(OverrideEntity(date.toString(), obj.name, employee.name, null))
        refreshWidget()
    }

    suspend fun resetOverride(date: LocalDate, obj: ObjectId) {
        dao.deleteOverride(date.toString(), obj.name)
        refreshWidget()
    }

    /** Пустой текст удаляет заметку. */
    suspend fun saveNote(date: LocalDate, text: String) {
        val me = selectedEmployee.first() ?: return
        if (text.isBlank()) dao.deleteNote(me.name, date.toString())
        else dao.upsertNote(NoteEntity(me.name, date.toString(), text.trim()))
        refreshWidget()
    }

    private suspend fun refreshWidget() = ScheduleWidget().updateAll(context)

    private fun OverrideEntity.toShift() = Shift(
        date = LocalDate.parse(date),
        objectId = ObjectId.valueOf(objectId),
        employee = Employee.valueOf(employee),
        note = note
    )
}

private fun pinHash(pin: String, salt: ByteArray): String {
    val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
    val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    return bytes.toHex()
}

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

private fun String.hexToBytes(): ByteArray =
    chunked(2).map { it.toInt(16).toByte() }.toByteArray()
