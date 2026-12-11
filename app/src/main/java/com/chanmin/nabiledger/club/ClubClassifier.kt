package com.chanmin.nabiledger.club

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/** 회비 메모에서 '몇 월분'을 읽는다 */
object DuesMonths {
    data class Result(
        /** 읽어낸 달들 (모르면 빈 목록) */
        val months: List<YearMonth>,
        /** 몇 개월치인지 (메모의 'N개월' 또는 금액 ÷ 월회비). 모르면 null */
        val count: Int?,
    ) {
        val known get() = months.isNotEmpty()
    }

    private val yearMonth = Regex("""(\d{4})\s*년\s*(\d{1,2})\s*월""")
    private val range = Regex("""(?<!\d)(\d{1,2})\s*월?\s*[~∼\-]\s*(?:(\d{4})\s*년\s*)?(\d{1,2})\s*월""")
    private val countRe = Regex("""(\d{1,2})\s*개\s*월""")
    private val paren = Regex("""\(([^)]*)\)""")
    private val num = Regex("""(?:(\d{4})\s*년\s*)?(?<!\d)(\d{1,2})(?!\d)""")
    private val monthWord = Regex("""(?:(\d{4})\s*년\s*)?(?<![\d개])(\d{1,2})\s*월""")

    /** txn 날짜에 가장 가까운 해로 달 번호를 붙임 (12월 거래의 '1월' → 다음 해 1월) */
    fun nearest(month: Int, ref: YearMonth): YearMonth =
        listOf(ref.year - 1, ref.year, ref.year + 1).map { YearMonth.of(it, month) }
            .minBy { abs(it.year * 12 + it.monthValue - (ref.year * 12 + ref.monthValue)) }

    /** 달 번호 목록을 연속된 해로 (12, 1, 2 → 올해 12월, 내년 1·2월) */
    private fun sequence(nums: List<Pair<Int?, Int>>, ref: YearMonth): List<YearMonth> {
        if (nums.isEmpty()) return emptyList()
        val out = mutableListOf<YearMonth>()
        for ((y, m) in nums) {
            if (m !in 1..12) return emptyList()
            out += when {
                y != null -> YearMonth.of(y, m)
                out.isEmpty() -> nearest(m, ref)
                else -> {
                    val prev = out.last()
                    if (m > prev.monthValue) YearMonth.of(prev.year, m) else YearMonth.of(prev.year + 1, m)
                }
            }
        }
        return out.distinct()
    }

    fun parse(memo: String, txnMonth: YearMonth, amount: Long, fee: Long): Result {
        val text = memo.replace(" ", "")
        val count = countRe.find(text)?.groupValues?.get(1)?.toIntOrNull()
        val byAmount = if (fee > 0 && amount > 0 && amount % fee == 0L) (amount / fee).toInt() else null

        // 1) 범위: 8월~12월, 8~12월, 11월~2027년2월
        range.find(text)?.let { r ->
            val a = r.groupValues[1].toInt()
            val yb = r.groupValues[2].toIntOrNull()
            val b = r.groupValues[3].toInt()
            if (a in 1..12 && b in 1..12) {
                val start = nearest(a, txnMonth)
                var end = if (yb != null) YearMonth.of(yb, b) else YearMonth.of(start.year, b)
                if (end < start) end = end.plusYears(1)
                val list = generateSequence(start) { it.plusMonths(1) }.takeWhile { it <= end }.take(24).toList()
                return Result(list, list.size)
            }
        }
        // 2) 괄호 안 목록: (10,11,12월), (12월,2027년1월,2월)
        paren.findAll(text).map { it.groupValues[1] }.firstOrNull { it.any(Char::isDigit) }?.let { inside ->
            val nums = num.findAll(inside).map { it.groupValues[1].toIntOrNull() to it.groupValues[2].toInt() }.toList()
            val list = sequence(nums, txnMonth)
            if (list.isNotEmpty()) return Result(list, list.size)
        }
        // 3) 'N월' 낱말들: 12월회비, 11월12월회비, 2027년1월회비
        val words = monthWord.findAll(text).map { it.groupValues[1].toIntOrNull() to it.groupValues[2].toInt() }.toList()
        if (words.isNotEmpty()) {
            val list = sequence(words, txnMonth)
            if (list.isNotEmpty()) return Result(list, list.size)
        }
        return Result(emptyList(), count ?: byAmount)
    }

    /** "12월,2027년1월,2월" — 거래한 해와 다른 해가 시작될 때만 연도를 붙임 */
    fun listLabel(months: List<YearMonth>, txnYear: Int): String {
        var shownYear = txnYear
        return months.joinToString(",") { ym ->
            if (ym.year != shownYear) {
                shownYear = ym.year
                "${ym.year}년${ym.monthValue}월"
            } else "${ym.monthValue}월"
        }
    }

    /** "김한울 11월회비" / "권승구 3개월 회비(12월,2027년1월,2월)" */
    fun duesLabel(name: String, months: List<YearMonth>, txnYear: Int): String = when {
        months.isEmpty() -> "$name 회비".trim()
        months.size == 1 -> "$name ${listLabel(months, txnYear)}회비".trim()
        else -> "$name ${months.size}개월 회비(${listLabel(months, txnYear)})".trim()
    }
}

/** 분류 결과. question = 확신이 없어 질문함으로 */
data class Classification(
    val category: ClubCategory?,
    val label: String,
    val months: List<YearMonth> = emptyList(),
    val question: Boolean = false,
    /** 질문 카드에 보여줄 추천 ("12월 회비?") */
    val suggestion: String = "",
)

object ClubClassifier {
    private val interestKw = listOf("이자", "결산이자", "이자지급")
    private val courtKw = listOf("체육관", "대관", "코트", "다목적", "체육센터", "스포츠센터", "국민체육")
    private val mealKw = listOf("식당", "식비", "회식", "월례회", "고기", "치킨", "갈비", "삼겹", "횟집", "족발", "보쌈", "국밥", "중국집", "피자")
    private val suppliesKw = listOf("셔틀콕", "콕", "비품", "소모품", "다이소", "라켓", "그립", "네트", "스트링", "쿠팡", "물품")

    fun md(day: LocalDate) = "${day.monthValue}/${day.dayOfMonth}"

    /** 기본 문구 */
    fun defaultLabel(c: ClubCategory, name: String, memo: String, day: LocalDate, months: List<YearMonth>): String {
        val what = memo.ifBlank { name }.trim()
        return when (c) {
            ClubCategory.DUES -> DuesMonths.duesLabel(name, months, day.year)
            ClubCategory.COURT -> "${md(day)} $what" + if ("대관" in what) "" else " 대관"
            ClubCategory.MEAL -> "${md(day)} $what 모임 식비"
            ClubCategory.SUPPLIES -> "$what 구입"
            ClubCategory.INTEREST -> "이자"
            ClubCategory.OTHER_IN, ClubCategory.OTHER_OUT -> listOf(name, memo).filter { it.isNotBlank() }.joinToString(" ")
        }.trim()
    }

    fun applyTemplate(t: String, name: String, memo: String, day: LocalDate, months: List<YearMonth>): String =
        t.replace("{이름}", name).replace("{메모}", memo).replace("{날짜}", md(day))
            .replace("{월}", DuesMonths.listLabel(months, day.year)).trim()

    private fun memberOf(name: String, members: List<ClubMember>): ClubMember? {
        val n = name.replace(" ", "")
        if (n.isEmpty()) return null
        return members.firstOrNull { it.name.replace(" ", "") == n }
            ?: members.firstOrNull { n.contains(it.name.replace(" ", "")) && it.name.length >= 2 }
    }

    fun classify(
        income: Boolean,
        amount: Long,
        counterpart: String,
        memo: String,
        day: LocalDate,
        book: ClubBook,
        members: List<ClubMember>,
        rules: List<LearnedRule>,
    ): Classification {
        val name = counterpart.trim()
        val hay = "$name $memo"
        val ym = YearMonth.from(day)
        val member = memberOf(name, members)
        val fee = member?.fee?.takeIf { it > 0 } ?: book.monthlyFee

        fun dues(fromRule: Boolean, template: String = ""): Classification {
            val d = DuesMonths.parse(memo, ym, amount, fee)
            val months = when {
                d.known -> d.months
                // 규칙으로 '이 사람 입금은 회비'라고 배웠고 1개월치면 이번 달분으로
                fromRule && d.count == 1 -> listOf(ym)
                else -> emptyList()
            }
            if (months.isEmpty()) {
                val guess = d.count?.let { c -> if (c == 1) "${ym.monthValue}월 회비?" else "회비 ${c}개월치? 몇 월부터인지 알려줘냥" }
                    ?: "회비? 몇 월분인지 알려줘냥"
                return Classification(ClubCategory.DUES, DuesMonths.duesLabel(name, emptyList(), day.year), emptyList(), true, guess)
            }
            val label = if (template.isNotBlank()) applyTemplate(template, name, memo, day, months)
            else DuesMonths.duesLabel(name, months, day.year)
            return Classification(ClubCategory.DUES, label, months)
        }

        // 1) 배운 규칙이 우선
        rules.firstOrNull { it.matches(income, name, memo) }?.let { r ->
            if (r.category == ClubCategory.DUES) return dues(true, r.labelTemplate)
            val label = if (r.labelTemplate.isNotBlank()) applyTemplate(r.labelTemplate, name, memo, day, emptyList())
            else defaultLabel(r.category, name, memo, day, emptyList())
            return Classification(r.category, label)
        }

        // 2) 키워드 규칙
        if (income) {
            if (interestKw.any { it in hay }) return Classification(ClubCategory.INTEREST, "이자")
            if ("회비" in memo || member != null) return dues(false)
            return Classification(
                null, defaultLabel(ClubCategory.OTHER_IN, name, memo, day, emptyList()), question = true,
                suggestion = if (amount % book.monthlyFee == 0L) "회원 명단에 없는 사람의 회비?" else "기타 수입?"
            )
        }
        val c = when {
            courtKw.any { it in hay } -> ClubCategory.COURT
            mealKw.any { it in hay } -> ClubCategory.MEAL
            suppliesKw.any { it in hay } -> ClubCategory.SUPPLIES
            else -> null
        }
        if (c != null) return Classification(c, defaultLabel(c, name, memo, day, emptyList()))
        return Classification(null, defaultLabel(ClubCategory.OTHER_OUT, name, memo, day, emptyList()), question = true, suggestion = "어디에 쓴 돈이냥?")
    }

    /**
     * 질문에 답함. learn = '앞으로 같은 건 자동으로'
     * @return 고친 거래와 (배웠다면) 새 규칙
     */
    fun answer(
        t: ClubTxn,
        category: ClubCategory,
        months: List<YearMonth>,
        customLabel: String?,
        learn: Boolean,
    ): Pair<ClubTxn, LearnedRule?> {
        val day = LocalDate.ofEpochDay(t.day)
        val label = customLabel?.takeIf { it.isNotBlank() }
            ?: defaultLabel(category, t.counterpart, t.memo, day, months)
        val fixed = t.copy(
            category = category, label = label,
            months = if (category == ClubCategory.DUES) months else emptyList(),
            status = TxnStatus.DONE, suggestion = "",
        )
        val rule = if (!learn) null else when {
            t.counterpart.isNotBlank() -> LearnedRule(t.income, counterpart = t.counterpart.trim(), category = category,
                labelTemplate = if (category == ClubCategory.DUES || customLabel.isNullOrBlank()) "" else customLabel)
            t.memo.isNotBlank() -> LearnedRule(t.income, memoKeyword = t.memo.trim(), category = category,
                labelTemplate = if (category == ClubCategory.DUES || customLabel.isNullOrBlank()) "" else customLabel)
            else -> null
        }
        return fixed to rule
    }
}
