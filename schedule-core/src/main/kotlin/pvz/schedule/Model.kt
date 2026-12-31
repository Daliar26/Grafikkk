package pvz.schedule

import java.time.LocalDate

/** Объект (ПВЗ). Равенство по id. BEBELYA и AZINA имеют базовые правила, остальные — только исключения. */
class ObjectId(val id: String, val title: String) {
    override fun equals(other: Any?): Boolean = other is ObjectId && other.id == id
    override fun hashCode(): Int = id.hashCode()
    override fun toString(): String = title

    companion object {
        val BEBELYA = ObjectId("beb", "Бебеля 136")
        val AZINA = ObjectId("azi", "Азина 55")
        val BASE: List<ObjectId> = listOf(BEBELYA, AZINA)
    }
}

enum class Employee(val title: String) {
    DENIS_SH("Денис Ш"),
    LYUDMILA_I("Людмила И"),
    DENIS_V("Денис В"),
    ALEXANDRA_SH("Александра Ш")
}

/**
 * Одна смена. Половинные смены — отдельные записи с примечанием,
 * подсчёт смен = количество записей.
 */
data class Shift(
    val date: LocalDate,
    val objectId: ObjectId,
    val employee: Employee,
    val note: String? = null
)

/** Общие выходные. Смены по графику при этом сохраняются. */
val PUBLIC_DAYS_OFF: Set<LocalDate> = setOf(LocalDate.of(2027, 1, 1))
