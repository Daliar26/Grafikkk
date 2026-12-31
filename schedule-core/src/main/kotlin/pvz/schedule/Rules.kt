package pvz.schedule

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

object BaseRules {

    /** Первый день смены Людмилы И в непрерывном цикле 2/2 на Бебеля 136. */
    val BEBELYA_ANCHOR: LocalDate = LocalDate.of(2026, 12, 30)

    /**
     * Цикл 2/2 не зависит от месяцев и праздников: блоки по два дня
     * чередуются от якорной даты в обе стороны.
     */
    fun bebelyaEmployee(date: LocalDate): Employee {
        val offset = ChronoUnit.DAYS.between(BEBELYA_ANCHOR, date)
        val block = Math.floorDiv(offset, 2L)
        return if (Math.floorMod(block, 2L) == 0L) Employee.LYUDMILA_I else Employee.DENIS_SH
    }

    /** Александра Ш — строго среда и воскресенье, остальные дни — Денис В. */
    fun azinaEmployee(date: LocalDate): Employee =
        when (date.dayOfWeek) {
            DayOfWeek.WEDNESDAY, DayOfWeek.SUNDAY -> Employee.ALEXANDRA_SH
            else -> Employee.DENIS_V
        }

    /** Базовые смены дня без исключений. */
    fun baseShifts(date: LocalDate): List<Shift> = listOf(
        Shift(date, ObjectId.BEBELYA, bebelyaEmployee(date)),
        Shift(date, ObjectId.AZINA, azinaEmployee(date))
    )
}
