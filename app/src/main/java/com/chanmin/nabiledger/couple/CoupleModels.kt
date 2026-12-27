package com.chanmin.nabiledger.couple

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** 잠그는 끼니 */
enum class Meal(val key: String, val label: String) {
    BREAKFAST("breakfast", "아침"),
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

/** 하루(요일 하나)의 끼니별 규칙 */
data class DayRules(val breakfast: MealRule, val lunch: MealRule, val dinner: MealRule) {
    fun of(m: Meal): MealRule = when (m) {
        Meal.BREAKFAST -> breakfast
        Meal.LUNCH -> lunch
        Meal.DINNER -> dinner
    }

    fun with(m: Meal, r: MealRule): DayRules = when (m) {
        Meal.BREAKFAST -> copy(breakfast = r)
        Meal.LUNCH -> copy(lunch = r)
        Meal.DINNER -> copy(dinner = r)
    }

    fun toMap() = mapOf("breakfast" to breakfast.toMap(), "lunch" to lunch.toMap(), "dinner" to dinner.toMap())

    companion object {
        val B_OFF = MealRule(false, 10 * 60, 6 * 60)
        val L_OFF = MealRule(false, 14 * 60, 11 * 60)
        val L_ON = L_OFF.copy(enabled = true)
        val D_ON = MealRule(true, 21 * 60, 17 * 60)
        val WEEKDAY = DayRules(B_OFF, L_OFF, D_ON)
        val WEEKEND = DayRules(B_OFF, L_ON, D_ON)

        fun from(m: Any?, d: DayRules): DayRules {
            val map = m as? Map<*, *> ?: return d
            return DayRules(
                MealRule.from(map["breakfast"], d.breakfast),
                MealRule.from(map["lunch"], d.lunch),
                MealRule.from(map["dinner"], d.dinner),
            )
        }
    }
}

/**
 * 둘이 함께 쓰는 설정 (Firestore couples/{id}.settings)
 * days[0] = 월요일 … days[6] = 일요일
 */
data class CoupleSettings(
    val budget: Long = 600_000,
    /** 일주일 배달 허용 횟수. 0 = 제한 없음 */
    val deliveryLimit: Int = 2,
    val days: List<DayRules> = List(5) { DayRules.WEEKDAY } + List(2) { DayRules.WEEKEND },
    /** 한 명만 적어도 둘 다 풀림 */
    val unlockEither: Boolean = true,
    /** 마감 몇 분 전에 미리 알릴지 */
    val reminders: List<Int> = listOf(30, 10),
    /** 하루 긴급 해제 횟수. 0 = 긴급 해제 없음 */
    val emergencyPerDay: Int = 1,
) {
    /** 그 날(epochDay)의 끼니 규칙 */
    fun rule(day: Long, meal: Meal): MealRule = days[LocalDate.ofEpochDay(day).dayOfWeek.value - 1].of(meal)

    fun withRule(dow: Int, meal: Meal, r: MealRule): CoupleSettings =
        copy(days = days.mapIndexed { i, d -> if (i == dow) d.with(meal, r) else d })

    /** 한 요일 설정을 다른 요일들에 그대로 복사 */
    fun copyDay(from: Int, to: Iterable<Int>): CoupleSettings =
        copy(days = days.mapIndexed { i, d -> if (i in to) days[from] else d })

    val unlimitedDelivery get() = deliveryLimit <= 0

    fun toMap(): Map<String, Any> = mapOf(
        "budget" to budget,
        "deliveryLimit" to deliveryLimit,
        "days" to days.map { it.toMap() },
        "unlockEither" to unlockEither,
        "reminders" to reminders,
        "emergencyPerDay" to emergencyPerDay,
    )

    companion object {
        val REMINDER_CHOICES = listOf(60, 30, 10, 5)

        fun from(m: Map<*, *>?): CoupleSettings {
            val d = CoupleSettings()
            if (m == null) return d
            val days: List<DayRules> = (m["days"] as? List<*>)?.takeIf { it.size == 7 }
                ?.mapIndexed { i, x -> DayRules.from(x, d.days[i]) }
                ?: run {
                    // 예전 버전(평일/주말 점심·저녁) 설정을 요일별로 옮김
                    val wl = MealRule.from(m["weekdayLunch"], DayRules.WEEKDAY.lunch)
                    val wd = MealRule.from(m["weekdayDinner"], DayRules.WEEKDAY.dinner)
                    val el = MealRule.from(m["weekendLunch"], DayRules.WEEKEND.lunch)
                    val ed = MealRule.from(m["weekendDinner"], DayRules.WEEKEND.dinner)
                    List(5) { DayRules(DayRules.B_OFF, wl, wd) } + List(2) { DayRules(DayRules.B_OFF, el, ed) }
                }
            val reminders = (m["reminders"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }
                ?: listOfNotNull(
                    30.takeIf { m["remind30"] as? Boolean ?: true },
                    10.takeIf { m["remind10"] as? Boolean ?: true },
                )
            return CoupleSettings(
                budget = (m["budget"] as? Number)?.toLong() ?: d.budget,
                deliveryLimit = (m["deliveryLimit"] as? Number)?.toInt() ?: d.deliveryLimit,
                days = days,
                unlockEither = m["unlockEither"] as? Boolean ?: d.unlockEither,
                reminders = reminders.distinct().sortedDescending(),
                emergencyPerDay = (m["emergencyPerDay"] as? Number)?.toInt() ?: d.emergencyPerDay,
            )
        }
    }
}

val DOW_LABELS = listOf("월", "화", "수", "목", "금", "토", "일")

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

enum class EventType { REMIND, LOCK }

/** remindMin: 미리 알림이면 마감 몇 분 전인지 */
data class LockEvent(val atMillis: Long, val type: EventType, val meal: Meal, val day: Long, val remindMin: Int = 0)

object CoupleSchedule {
    fun isWeekend(day: Long): Boolean = LocalDate.ofEpochDay(day).dayOfWeek.value >= 6

    fun dowIndex(day: Long): Int = LocalDate.ofEpochDay(day).dayOfWeek.value - 1

    /** 그 날 잠그는 끼니들 */
    fun lockMeals(day: Long, s: CoupleSettings): List<Pair<Meal, MealRule>> =
        Meal.entries.map { it to s.rule(day, it) }.filter { it.second.enabled }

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
                for (min in s.reminders) {
                    events += LockEvent(deadline - min * 60_000L, EventType.REMIND, meal, day, min)
                }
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
        val rule = s.rule(today, meal)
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

/** 한 달 동안 사람별로 낸 돈 */
data class PersonSplit(
    val mine: Long, val partners: Long, val half: Long,
    val mineCount: Int, val partnerCount: Int, val halfCount: Int,
) {
    /** 반반 몫까지 더한, 실제로 부담한 돈 */
    val myShare get() = mine + (half - half / 2)
    val partnerShare get() = partners + half / 2
    val total get() = mine + partners + half
    /** 똑같이 나누려면 내가 짝꿍에게 보낼 돈 (음수면 짝꿍이 나에게) */
    val settleToPartner get() = (partnerShare - myShare) / 2
}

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

    /**
     * 사람별로 낸 돈. payer = 각자 uid 또는 "half"(반반).
     * 반반은 둘에게 절반씩(홀수 원은 나에게) 나눈다.
     */
    fun byPerson(entries: List<CoupleEntry>, range: LongRange, me: String, partner: String): PersonSplit {
        val l = entries.filter { it.day in range }
        val half = l.filter { it.payer != me && it.payer != partner }.sumOf { it.amount }
        return PersonSplit(
            mine = l.filter { it.payer == me }.sumOf { it.amount },
            partners = l.filter { it.payer == partner }.sumOf { it.amount },
            half = half,
            mineCount = l.count { it.payer == me },
            partnerCount = l.count { it.payer == partner },
            halfCount = l.count { it.payer != me && it.payer != partner },
        )
    }

    fun buckets(entries: List<CoupleEntry>, range: LongRange): List<Pair<String, Long>> {
        val order = listOf("식사", "배달", "카페", "데이트·기타")
        val m = entries.filter { it.day in range }.groupBy { CoupleCategories.bucket(it) }
            .mapValues { (_, l) -> l.sumOf { it.amount } }
        return order.map { it to (m[it] ?: 0L) }
    }
}
