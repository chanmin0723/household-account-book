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
        assertEquals(EventType.REMIND, e.type)
        assertEquals(30, e.remindMin)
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
        val none = MealRule(false, 21 * 60, 17 * 60)
        val off = s.copy(days = List(7) { DayRules(none, none, none) })
        assertNull(CoupleSchedule.nextEvent(t(2026, 12, 17, 12, 0), zone, off))
    }

    @Test fun settingsRoundTrip() {
        val custom = s.copy(budget = 450_000, deliveryLimit = 0, reminders = listOf(60, 5), emergencyPerDay = 3)
            .withRule(2, Meal.BREAKFAST, MealRule(true, 9 * 60, 7 * 60))
        assertEquals(custom, CoupleSettings.from(custom.toMap()))
        assertTrue(custom.unlimitedDelivery)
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

    @Test fun byPersonSplitsHalfAndSettles() {
        fun p(d: Int, amt: Long, payer: String) =
            CoupleEntry("p${n++}", day(2026, 12, d), amt, "식사", "", "", false, payer, "me", n.toLong())
        val list = listOf(
            p(1, 30_000, "me"), p(3, 12_000, "me"),
            p(5, 50_000, "you"),
            p(7, 21_001, "half"),
            p(30, 99_000, "you").copy(day = day(2026, 11, 30)),   // 지난달: 제외
        )
        val r = CoupleStats.byPerson(list, CoupleStats.monthRange(YearMonth.of(2026, 12)), "me", "you")
        assertEquals(42_000L, r.mine)
        assertEquals(50_000L, r.partners)
        assertEquals(21_001L, r.half)
        assertEquals(2, r.mineCount)
        assertEquals(1, r.halfCount)
        assertEquals(52_501L, r.myShare)          // 42,000 + 10,501
        assertEquals(60_500L, r.partnerShare)     // 50,000 + 10,500
        assertEquals(r.total, r.myShare + r.partnerShare)
        assertEquals(3_999L, r.settleToPartner)   // 짝꿍이 더 냄 → 내가 보냄 (반올림 내림)
    }

    // ---------- 요일별 설정 ----------

    @Test fun perDayRulesAndBreakfast() {
        // 수요일(12/16)만 아침 8:30 잠금
        val c = s.withRule(2, Meal.BREAKFAST, MealRule(true, 8 * 60 + 30, 6 * 60))
        assertEquals(listOf(Meal.BREAKFAST, Meal.DINNER), CoupleSchedule.lockMeals(day(2026, 12, 16), c).map { it.first })
        assertEquals(listOf(Meal.DINNER), CoupleSchedule.lockMeals(day(2026, 12, 17), c).map { it.first })
        // 8:00(30분 전)·8:20(10분 전) 알림은 지났으니 다음은 8:30 잠금
        val e = CoupleSchedule.nextEvent(t(2026, 12, 16, 8, 25), zone, c)!!
        assertEquals(Meal.BREAKFAST, e.meal)
        assertEquals(EventType.LOCK, e.type)
        assertEquals(t(2026, 12, 16, 8, 30), e.atMillis)
    }

    @Test fun copyDayToWeekdays() {
        val c = s.withRule(0, Meal.LUNCH, MealRule(true, 13 * 60, 11 * 60)).copyDay(0, 0..4)
        for (i in 0..4) assertTrue(c.days[i].lunch.enabled)
        assertFalse(c.days[5].lunch.deadlineMin == 13 * 60)
    }

    @Test fun customReminders() {
        val c = s.copy(reminders = listOf(60))
        val e = CoupleSchedule.nextEvent(t(2026, 12, 17, 19, 0), zone, c)!!
        assertEquals(t(2026, 12, 17, 20, 0), e.atMillis)
        assertEquals(60, e.remindMin)
    }

    @Test fun migratesOldWeekdayWeekendSettings() {
        val old = mapOf(
            "budget" to 500_000L,
            "deliveryLimit" to 3L,
            "weekdayLunch" to mapOf("enabled" to true, "deadline" to 13L * 60, "open" to 11L * 60),
            "weekdayDinner" to mapOf("enabled" to true, "deadline" to 20L * 60, "open" to 17L * 60),
            "weekendLunch" to mapOf("enabled" to false, "deadline" to 14L * 60, "open" to 11L * 60),
            "weekendDinner" to mapOf("enabled" to true, "deadline" to 22L * 60, "open" to 17L * 60),
            "remind30" to true, "remind10" to false,
        )
        val m = CoupleSettings.from(old)
        assertEquals(500_000L, m.budget)
        assertTrue(m.days[0].lunch.enabled)
        assertEquals(20 * 60, m.days[4].dinner.deadlineMin)
        assertFalse(m.days[6].lunch.enabled)
        assertEquals(22 * 60, m.days[5].dinner.deadlineMin)
        assertFalse(m.days[3].breakfast.enabled)
        assertEquals(listOf(30), m.reminders)
    }

    /** 기기 저장(JSON)으로 왕복해도 요일별 설정·알림 분이 그대로 (예전엔 기본값으로 돌아가는 버그) */
    @Test fun localCacheJsonRoundTrip() {
        val custom = s.withRule(1, Meal.DINNER, MealRule(true, 1 * 60 + 20, 0))
            .copy(reminders = listOf(60, 5), deliveryLimit = 0, emergencyPerDay = 2, budget = 123_000)
        val back = CoupleLocal.decodeSettings(CoupleLocal.encodeSettings(custom))
        assertEquals(custom, back)
        assertEquals(1 * 60 + 20, back.days[1].dinner.deadlineMin)
    }
}
