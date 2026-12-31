package pvz.schedule

import java.time.LocalDate

enum class ObjectId(val title: String) {
    BEBELYA("Бебеля 136"),
    AZINA("Азина 55")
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
