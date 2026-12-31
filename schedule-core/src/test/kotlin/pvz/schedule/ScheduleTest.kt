package pvz.schedule

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScheduleTest {

    private val schedule = Schedule.DEFAULT

    private fun d(y: Int, m: Int, day: Int): LocalDate = LocalDate.of(y, m, day)

    @Test
    fun twoTwoCycleContinuesAcrossYearBoundary() {
        val expected = listOf(
            d(2026, 12, 29) to Employee.DENIS_SH,
            d(2026, 12, 30) to Employee.LYUDMILA_I,
            d(2026, 12, 31) to Employee.LYUDMILA_I,
            d(2027, 1, 1) to Employee.DENIS_SH,
            d(2027, 1, 2) to Employee.DENIS_SH,
            d(2027, 1, 3) to Employee.LYUDMILA_I,
            d(2027, 1, 4) to Employee.LYUDMILA_I,
            d(2027, 1, 5) to Employee.DENIS_SH
        )
        expected.forEach { (date, emp) ->
            assertEquals(emp, BaseRules.bebelyaEmployee(date), "дата $date")
        }
    }

    @Test
    fun bebelyaNovemberSplitsFifteenFifteen() {
        val from = d(2026, 11, 1)
        val to = d(2026, 11, 30)
        assertEquals(15, schedule.countShifts(Employee.LYUDMILA_I, from, to, ObjectId.BEBELYA))
        assertEquals(15, schedule.countShifts(Employee.DENIS_SH, from, to, ObjectId.BEBELYA))
    }

    @Test
    fun alexandraWorksWednesdaysAndSundaysOnly() {
        // 11.11.2026 — среда, 15.11.2026 — воскресенье, 12.11.2026 — четверг
        assertEquals(Employee.ALEXANDRA_SH, BaseRules.azinaEmployee(d(2026, 11, 11)))
        assertEquals(Employee.ALEXANDRA_SH, BaseRules.azinaEmployee(d(2026, 11, 15)))
        assertEquals(Employee.DENIS_V, BaseRules.azinaEmployee(d(2026, 11, 12)))
    }

    @Test
    fun november4and8ReplacedByDenisV() {
        listOf(d(2026, 11, 4), d(2026, 11, 8)).forEach { day ->
            val shifts = schedule.shiftsFor(Employee.DENIS_V, day, ObjectId.AZINA)
            assertEquals(1, shifts.size, "дата $day")
            assertEquals("замена", shifts.single().note)
            assertTrue(schedule.shiftsFor(Employee.ALEXANDRA_SH, day, ObjectId.AZINA).isEmpty())
        }
    }

    @Test
    fun november5SplitIsTwoRecordsWithNotes() {
        val shifts = schedule.shiftsOn(d(2026, 11, 5)).filter { it.objectId == ObjectId.AZINA }
        assertEquals(2, shifts.size)
        assertEquals("заменён во 2-й половине", shifts.single { it.employee == Employee.DENIS_V }.note)
        assertEquals("2-я половина", shifts.single { it.employee == Employee.ALEXANDRA_SH }.note)
    }

    @Test
    fun novemberAzinaCounts() {
        val from = d(2026, 11, 1)
        val to = d(2026, 11, 30)
        assertEquals(8, schedule.countShifts(Employee.ALEXANDRA_SH, from, to, ObjectId.AZINA))
        assertEquals(23, schedule.countShifts(Employee.DENIS_V, from, to, ObjectId.AZINA))
    }

    @Test
    fun publicDayOffKeepsScheduledShifts() {
        val day = d(2027, 1, 1)
        assertTrue(day in PUBLIC_DAYS_OFF)
        assertTrue(schedule.shiftsFor(Employee.DENIS_SH, day, ObjectId.BEBELYA).isNotEmpty())
    }

    @Test
    fun widgetMarksWorkDaysAndPublicDayOff() {
        val list = upcomingFor(schedule, Employee.DENIS_SH, d(2027, 1, 1), 3)
        assertTrue(list[0].isPublicDayOff)
        assertTrue(list[0].isWorkDay)
        assertTrue(list[1].isWorkDay)
        assertFalse(list[2].isWorkDay)
    }

    @Test
    fun widgetHorizonIsValidated() {
        assertFailsWith<IllegalArgumentException> {
            upcomingFor(schedule, Employee.DENIS_SH, d(2027, 1, 1), 2)
        }
    }
}
