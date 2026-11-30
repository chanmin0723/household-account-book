package com.chanmin.nabiledger.couple

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** 잠그는 끼니 */
enum class Meal(val key: String, val label: String) {
    LUNCH("lunch", "점심"),
    DINNER("dinner", "저녁");

    companion object {
        fun of(key: String?): Meal? = entries.firstOrNull { it.key == key }
    }
}

/** 끼니 하나의 규칙. 시간은 자정부터 분 단위 */
data class MealRule(val enabled: Boolean, val deadlineMin: Int, val openMin: Int) {
    fun toMap() = mapOf("enabled" to enabled, "deadline" to deadlineMin, "open" to openMin)

    companion object {
        fun from(m: Any?, d: MealRule): MealRule {
            val map = m as? Map<*, *> ?: return d
            return MealRule(
                enabled = map["enabled"] as? Boolean ?: d.enabled,
                deadlineMin = (map["deadline"] as? Number)?.toInt() ?: d.deadlineMin,
                openMin = (map["open"] as? Number)?.toInt() ?: d.openMin,
            )
        }
    }
}

/** 둘이 함께 쓰는 설정 (Firestore couples/{id}.settings) */
data class CoupleSettings(
    val budget: Long = 600_000,
    val deliveryLimit: Int = 2,
    val weekdayLunch: MealRule = MealRule(false, 14 * 60, 11 * 60),
    val weekdayDinner: MealRule = MealRule(true, 21 * 60, 17 * 60),
    val weekendLunch: MealRule = MealRule(true, 14 * 60, 11 * 60),
    val weekendDinner: MealRule = MealRule(true, 21 * 60, 17 * 60),
    /** 한 명만 적어도 둘 다 풀림 */
    val unlockEither: Boolean = true,
    val remind30: Boolean = true,
    val remind10: Boolean = true,
) {
    fun rule(weekend: Boolean, meal: Meal): MealRule = when {
        weekend && meal == Meal.LUNCH -> weekendLunch
        weekend -> weekendDinner
        meal == Meal.LUNCH -> weekdayLunch
        else -> weekdayDinner
    }

    fun toMap(): Map<String, Any> = mapOf(
        "budget" to budget,
        "deliveryLimit" to deliveryLimit,
        "weekdayLunch" to weekdayLunch.toMap(),
        "weekdayDinner" to weekdayDinner.toMap(),
        "weekendLunch" to weekendLunch.toMap(),
        "weekendDinner" to weekendDinner.toMap(),
        "unlockEither" to unlockEither,
        "remind30" to remind30,
        "remind10" to remind10,
    )

    companion object {
        fun from(m: Map<*, *>?): CoupleSettings {
            val d = CoupleSettings()
            if (m == null) return d
            return CoupleSettings(
                budget = (m["budget"] as? Number)?.toLong() ?: d.budget,
                deliveryLimit = (m["deliveryLimit"] as? Number)?.toInt() ?: d.deliveryLimit,
                weekdayLunch = MealRule.from(m["weekdayLunch"], d.weekdayLunch),
                weekdayDinner = MealRule.from(m["weekdayDinner"], d.weekdayDinner),
                weekendLunch = MealRule.from(m["weekendLunch"], d.weekendLunch),
                weekendDinner = MealRule.from(m["weekendDinner"], d.weekendDinner),
                unlockEither = m["unlockEither"] as? Boolean ?: d.unlockEither,
                remind30 = m["remind30"] as? Boolean ?: d.remind30,
                remind10 = m["remind10"] as? Boolean ?: d.remind10,
            )
        }
    }
}

/** 공동 가계부 한 줄 */
data class CoupleEntry(
    val id: String,
    val day: Long,
    val amount: Long,
    val category: String,
    val memo: String,
    /** "lunch" / "dinner" / "" */
    val meal: String,
    val delivery: Boolean,
    /** 낸 사람 uid 또는 "half" */
    val payer: String,
    val author: String,
    val createdAt: Long,
)

object CoupleCategories {
    val all = listOf("식사", "카페", "장보기", "데이트", "생활", "기타")

    /** 예산 막대·통계용 묶음: 배달 > 식사 > 나머지 분류 */
    fun bucket(e: CoupleEntry): String = when {
        e.delivery -> "배달"
        e.meal.isNotEmpty() || e.category == "식사" -> "식사"
        e.category == "카페" -> "카페"
        else -> "데이트·기타"
    }
}

fun hm(min: Int): String = "%02d:%02d".format(min / 60, min % 60)

// ------------------------------------------------------------------ 잠금 일정

enum class EventType { REMIND30, REMIND10, LOCK }

data class LockEvent(val atMillis: Long, val type: EventType, val meal: Meal, val day: Long)

object CoupleSchedule {
    fun isWeekend(day: Long): Boolean = LocalDate.ofEpochDay(day).dayOfWeek.value >= 6

    /** 그 날 잠그는 끼니들 */
    fun lockMeals(day: Long, s: CoupleSettings): List<Pair<Meal, MealRule>> =
        Meal.entries.map { it to s.rule(isWeekend(day), it) }.filter { it.second.enabled }

    fun at(day: Long, minute: Int, zone: ZoneId): Long =
        LocalDate.ofEpochDay(day).atStartOfDay(zone).plusMinutes(minute.toLong()).toInstant().toEpochMilli()

    fun dayOf(millis: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toEpochDay()

    /** 지금 이후 가장 가까운 알림/잠금 */
    fun nextEvent(now: Long, zone: ZoneId, s: CoupleSettings): LockEvent? {
        val today = dayOf(now, zone)
        val events = mutableListOf<LockEvent>()
        for (day in today..today + 8) {
            for ((meal, rule) in lockMeals(day, s)) {
                val deadline = at(day, rule.deadlineMin, zone)
                if (s.remind30) events += LockEvent(deadline - 30 * 60_000L, EventType.REMIND30, meal, day)
                if (s.remind10) events += LockEvent(deadline - 10 * 60_000L, EventType.REMIND10, meal, day)
                events += LockEvent(deadline, EventType.LOCK, meal, day)
            }
        }
        return events.filter { it.atMillis > now }.minByOrNull { it.atMillis }
    }

    /** 오늘 마감이 이미 지난 잠금 끼니 (자정이 되면 풀림) */
    fun passedLocks(now: Long, zone: ZoneId, s: CoupleSettings): List<Meal> {
        val today = dayOf(now, zone)
        return lockMeals(today, s).filter { (_, r) -> at(today, r.deadlineMin, zone) <= now }.map { it.first }
    }
}

enum class MealStatus { DONE, NO_LOCK, NOT_YET, OPEN, WARN, LOCKED }

object MealStatusCalc {
    /** 오늘 끼니 상태. recorded = 그 끼니가 기록됐는지 */
    fun status(now: Long, zone: ZoneId, s: CoupleSettings, meal: Meal, recorded: Boolean): MealStatus {
        if (recorded) return MealStatus.DONE
        val today = CoupleSchedule.dayOf(now, zone)
        val rule = s.rule(CoupleSchedule.isWeekend(today), meal)
        if (!rule.enabled) return MealStatus.NO_LOCK
        val deadline = CoupleSchedule.at(today, rule.deadlineMin, zone)
        val open = CoupleSchedule.at(today, rule.openMin, zone)
        return when {
            now >= deadline -> MealStatus.LOCKED
            now >= deadline - 30 * 60_000L -> MealStatus.WARN
            now >= open -> MealStatus.OPEN
            else -> MealStatus.NOT_YET
        }
    }

    /** 나비가 화낼 상황인지: 마감 30분 전인데 안 적었거나, 잠긴 상태 */
    fun angry(statuses: Collection<MealStatus>): Boolean =
        statuses.any { it == MealStatus.WARN || it == MealStatus.LOCKED }
}

// ------------------------------------------------------------------ 통계

data class WeekBar(val start: Long, val end: Long, val total: Long, val current: Boolean)

object CoupleStats {
    fun monthRange(ym: YearMonth): LongRange = ym.atDay(1).toEpochDay()..ym.atEndOfMonth().toEpochDay()

    fun spentIn(entries: List<CoupleEntry>, range: LongRange): Long =
        entries.filter { it.day in range }.sumOf { it.amount }

    fun dailyTotals(entries: List<CoupleEntry>, range: LongRange): Map<Long, Long> =
        entries.filter { it.day in range && it.amount > 0 }
            .groupBy { it.day }.mapValues { (_, l) -> l.sumOf { it.amount } }

    /** 이번 달의 주(월~일)별 합계. 이번 달이면 오늘이 속한 주까지 */
    fun weeksOfMonth(entries: List<CoupleEntry>, ym: YearMonth, today: Long): List<WeekBar> {
        val range = monthRange(ym)
        val lastDay = minOf(range.last, today)
        val out = mutableListOf<WeekBar>()
        var start = range.first
        while (start <= lastDay) {
            val dow = LocalDate.ofEpochDay(start).dayOfWeek.value
            val end = minOf(start + (7 - dow), range.last)
            out += WeekBar(start, end, spentIn(entries, start..end), today in start..end)
            start = end + 1
        }
        return out
    }

    fun topDays(entries: List<CoupleEntry>, range: LongRange, n: Int = 3): List<Pair<Long, Long>> =
        dailyTotals(entries, range).toList().sortedByDescending { it.second }.take(n)

    fun weekStart(day: Long): Long = day - (LocalDate.ofEpochDay(day).dayOfWeek.value - 1)

    fun deliveriesThisWeek(entries: List<CoupleEntry>, today: Long): List<CoupleEntry> {
        val ws = weekStart(today)
        return entries.filter { it.delivery && it.day in ws..ws + 6 }.sortedBy { it.createdAt }
    }

    /** (이번 주 월~오늘, 지난주 같은 요일까지) */
    fun weekCompare(entries: List<CoupleEntry>, today: Long): Pair<Long, Long> {
        val ws = weekStart(today)
        val span = today - ws
        return spentIn(entries, ws..today) to spentIn(entries, (ws - 7)..(ws - 7 + span))
    }

    fun buckets(entries: List<CoupleEntry>, range: LongRange): List<Pair<String, Long>> {
        val order = listOf("식사", "배달", "카페", "데이트·기타")
        val m = entries.filter { it.day in range }.groupBy { CoupleCategories.bucket(it) }
            .mapValues { (_, l) -> l.sumOf { it.amount } }
        return order.map { it to (m[it] ?: 0L) }
    }
}
