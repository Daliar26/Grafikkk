package pvz.schedule

import java.time.LocalDate

/**
 * Расписание = базовые правила + исключения.
 * Исключение заменяет базовые смены для пары (дата, объект).
 */
class Schedule(overrideShifts: List<Shift>) {

    private val overrides: Map<Pair<LocalDate, ObjectId>, List<Shift>> =
        overrideShifts.groupBy { it.date to it.objectId }

    fun shiftsOn(date: LocalDate): List<Shift> {
        val objects = (ObjectId.BASE + overrides.keys.map { it.second }).distinct()
        return objects.flatMap { obj ->
            overrides[date to obj]
                ?: BaseRules.baseShifts(date).filter { it.objectId == obj }
        }
    }

    fun shiftsFor(employee: Employee, date: LocalDate, obj: ObjectId? = null): List<Shift> =
        shiftsOn(date).filter { it.employee == employee && (obj == null || it.objectId == obj) }

    /** Количество смен (записей) за период. Половинные смены считаются как обычные. */
    fun countShifts(
        employee: Employee,
        from: LocalDate,
        to: LocalDate,
        obj: ObjectId? = null
    ): Int {
        var count = 0
        var day = from
        while (!day.isAfter(to)) {
            count += shiftsFor(employee, day, obj).size
            day = day.plusDays(1)
        }
        return count
    }

    companion object {
        private fun d(y: Int, m: Int, day: Int): LocalDate = LocalDate.of(y, m, day)

        /** Известные исключения ноября 2026 (Азина 55), зашитые в код. */
        val DEFAULT_SHIFTS: List<Shift> = listOf(
            Shift(d(2026, 11, 4), ObjectId.AZINA, Employee.DENIS_V, "замена"),
            Shift(d(2026, 11, 5), ObjectId.AZINA, Employee.DENIS_V, "заменён во 2-й половине"),
            Shift(d(2026, 11, 5), ObjectId.AZINA, Employee.ALEXANDRA_SH, "2-я половина"),
            Shift(d(2026, 11, 8), ObjectId.AZINA, Employee.DENIS_V, "замена")
        )

        val DEFAULT: Schedule = Schedule(DEFAULT_SHIFTS)
    }
}
