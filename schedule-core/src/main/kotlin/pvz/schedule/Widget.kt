package pvz.schedule

import java.time.LocalDate

data class DayStatus(
    val date: LocalDate,
    val isWorkDay: Boolean,          // у сотрудника есть смена
    val isPublicDayOff: Boolean,     // общий выходной (например, 01.01)
    val shifts: List<Shift>          // смены сотрудника в этот день
)

/**
 * Статусы дней сотрудника от [from] на [days] дней вперёд.
 * Горизонт виджета: от 3 до 31 дня.
 */
fun upcomingFor(
    schedule: Schedule,
    employee: Employee,
    from: LocalDate,
    days: Int
): List<DayStatus> {
    require(days in 3..31) { "Горизонт виджета: от 3 до 31 дня, получено $days" }
    return (0 until days).map { i ->
        val date = from.plusDays(i.toLong())
        val mine = schedule.shiftsFor(employee, date)
        DayStatus(
            date = date,
            isWorkDay = mine.isNotEmpty(),
            isPublicDayOff = date in PUBLIC_DAYS_OFF,
            shifts = mine
        )
    }
}
