package com.chanmin.nabiledger.couple

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class CoupleLogicTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val s = CoupleSettings()
    private fun t(y: Int, mo: Int, d: Int, h: Int, mi: Int) =
        LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()
    private fun day(y: Int, mo: Int, d: Int) = LocalDate.of(y, mo, d).toEpochDay()

    // 2026-12-17 목요일(평일), 2026-12-19 토요일(주말)
    @Test fun weekdayLocksDinnerOnly() {
        assertEquals(listOf(Meal.DINNER), CoupleSchedule.lockMeals(day(2026, 12, 17), s).map { it.first })
    }

    @Test fun weekendLocksLunchAndDinner() {
        assertEquals(listOf(Meal.LUNCH, Meal.DINNER), CoupleSchedule.lockMeals(day(2026, 12, 19), s).map { it.first })
        assertEquals(listOf(Meal.LUNCH, Meal.DINNER), CoupleSchedule.lockMeals(day(2026, 12, 20), s).map { it.first })
    }

    @Test fun nextEventOnWeekdayEvening() {
        val e = CoupleSchedule.nextEvent(t(2026, 12, 17, 20, 0), zone, s)!!
        assertEquals(EventType.REMIND30, e.type)
        assertEquals(Meal.DINNER, e.meal)
        assertEquals(t(2026, 12, 17, 20, 30), e.atMillis)
        val lock = CoupleSchedule.nextEvent(t(2026, 12, 17, 20, 55), zone, s)!!
        assertEquals(EventType.LOCK, lock.type)
        assertEquals(t(2026, 12, 17, 21, 0), lock.atMillis)
    }

    @Test fun afterFridayDinnerNextIsSaturdayLunchReminder() {
        val e = CoupleSchedule.nextEvent(t(2026, 12, 18, 21, 1), zone, s)!!
        assertEquals(day(2026, 12, 19), e.day)
        assertEquals(Meal.LUNCH, e.meal)
        assertEquals(t(2026, 12, 19, 13, 30), e.atMillis)
    }

    @Test fun passedLocks() {
        assertTrue(CoupleSchedule.passedLocks(t(2026, 12, 17, 20, 59), zone, s).isEmpty())
        assertEquals(listOf(Meal.DINNER), CoupleSchedule.passedLocks(t(2026, 12, 17, 21, 0), zone, s))
        assertEquals(listOf(Meal.LUNCH), CoupleSchedule.passedLocks(t(2026, 12, 19, 15, 0), zone, s))
    }

    @Test fun mealStatusAndAnger() {
        val now = t(2026, 12, 17, 20, 47)
        assertEquals(MealStatus.WARN, MealStatusCalc.status(now, zone, s, Meal.DINNER, false))
        assertEquals(MealStatus.DONE, MealStatusCalc.status(now, zone, s, Meal.DINNER, true))
        assertEquals(MealStatus.NO_LOCK, MealStatusCalc.status(now, zone, s, Meal.LUNCH, false))
        assertEquals(MealStatus.LOCKED, MealStatusCalc.status(t(2026, 12, 17, 21, 5), zone, s, Meal.DINNER, false))
        assertEquals(MealStatus.OPEN, MealStatusCalc.status(t(2026, 12, 17, 18, 0), zone, s, Meal.DINNER, false))
        assertTrue(MealStatusCalc.angry(listOf(MealStatus.DONE, MealStatus.WARN)))
        assertFalse(MealStatusCalc.angry(listOf(MealStatus.DONE, MealStatus.OPEN)))
    }

    @Test fun disabledRulesProduceNoEvents() {
        val off = s.copy(
            weekdayDinner = s.weekdayDinner.copy(enabled = false),
            weekendLunch = s.weekendLunch.copy(enabled = false),
            weekendDinner = s.weekendDinner.copy(enabled = false),
        )
        assertNull(CoupleSchedule.nextEvent(t(2026, 12, 17, 12, 0), zone, off))
    }

    @Test fun settingsRoundTrip() {
        val custom = s.copy(budget = 450_000, deliveryLimit = 3, weekdayDinner = MealRule(true, 20 * 60 + 30, 17 * 60))
        assertEquals(custom, CoupleSettings.from(custom.toMap()))
    }

    private var n = 0
    private fun e(d: Long, amt: Long, meal: String = "", delivery: Boolean = false, cat: String = "식사") =
        CoupleEntry("e${n++}", d, amt, cat, "", meal, delivery, "half", "u", n.toLong())

    @Test fun weeksTopDaysAndDeliveries() {
        val today = day(2026, 12, 17)
        val list = listOf(
            e(day(2026, 12, 1), 10_000), e(day(2026, 12, 6), 5_000),          // 1주: 12/1(화)~12/6(일)
            e(day(2026, 12, 13), 68_500, cat = "데이트"),                       // 2주
            e(day(2026, 12, 15), 21_000, meal = "dinner", delivery = true),     // 3주
            e(day(2026, 12, 16), 30_000, meal = "dinner", delivery = true),
            e(day(2026, 11, 30), 99_000),                                       // 지난달: 제외
        )
        val weeks = CoupleStats.weeksOfMonth(list, YearMonth.of(2026, 12), today)
        assertEquals(3, weeks.size)
        assertEquals(day(2026, 12, 6), weeks[0].end)
        assertEquals(15_000L, weeks[0].total)
        assertEquals(68_500L, weeks[1].total)
        assertTrue(weeks[2].current)
        val top = CoupleStats.topDays(list, CoupleStats.monthRange(YearMonth.of(2026, 12)))
        assertEquals(day(2026, 12, 13), top[0].first)
        assertEquals(2, CoupleStats.deliveriesThisWeek(list, today).size)
        val b = CoupleStats.buckets(list, CoupleStats.monthRange(YearMonth.of(2026, 12))).toMap()
        assertEquals(51_000L, b["배달"])
        assertEquals(68_500L, b["데이트·기타"])
    }
}
