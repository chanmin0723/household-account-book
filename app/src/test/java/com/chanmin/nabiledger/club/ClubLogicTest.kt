package com.chanmin.nabiledger.club

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class DuesMonthsTest {
    private val dec26 = YearMonth.of(2026, 12)
    private fun ym(y: Int, m: Int) = YearMonth.of(y, m)

    @Test fun singleMonth() {
        val r = DuesMonths.parse("12월회비", dec26, 25_000, 25_000)
        assertEquals(listOf(ym(2026, 12)), r.months)
        assertEquals("김한울 11월회비", DuesMonths.duesLabel("김한울", listOf(ym(2026, 11)), 2026))
    }

    @Test fun listInParentheses() {
        val r = DuesMonths.parse("3개월회비(10,11,12월)", dec26, 75_000, 25_000)
        assertEquals(listOf(ym(2026, 10), ym(2026, 11), ym(2026, 12)), r.months)
    }

    @Test fun rangeWithTilde() {
        val r = DuesMonths.parse("5개월회비(8월~12월)", dec26, 125_000, 25_000)
        assertEquals((8..12).map { ym(2026, it) }, r.months)
        assertEquals(5, r.count)
    }

    @Test fun crossesYear() {
        val r = DuesMonths.parse("3개월 회비(12월,1월,2월)", dec26, 75_000, 25_000)
        assertEquals(listOf(ym(2026, 12), ym(2027, 1), ym(2027, 2)), r.months)
        assertEquals("권승구 3개월 회비(12월,2027년1월,2월)", DuesMonths.duesLabel("권승구", r.months, 2026))
    }

    @Test fun januaryPaymentForDecember() {
        assertEquals(listOf(ym(2026, 12)), DuesMonths.parse("12월회비", YearMonth.of(2027, 1), 25_000, 25_000).months)
    }

    @Test fun noMemoEstimatesCountButNotMonths() {
        val r = DuesMonths.parse("", dec26, 75_000, 25_000)
        assertFalse(r.known)
        assertEquals(3, r.count)
        assertNull(DuesMonths.parse("", dec26, 30_000, 25_000).count)
    }

    @Test fun countWordIsNotAMonth() {
        // '3개월' 의 3 을 3월로 읽으면 안 됨
        val r = DuesMonths.parse("3개월회비", dec26, 75_000, 25_000)
        assertFalse(r.known)
        assertEquals(3, r.count)
    }
}

class ClubClassifierTest {
    private val book = ClubBook("b", "구영배드민턴클럽", "com.kakaobank.channel", "카카오뱅크", listOf("구영"), 0, YearMonth.of(2026, 11))
    private val members = listOf(ClubMember("김한울"), ClubMember("권승구"), ClubMember("박찬민"))
    private val day = LocalDate.of(2026, 12, 4)
    private fun c(income: Boolean, amt: Long, name: String, memo: String, rules: List<LearnedRule> = emptyList()) =
        ClubClassifier.classify(income, amt, name, memo, day, book, members, rules)

    @Test fun duesFromMemo() {
        val r = c(true, 25_000, "김한울", "12월회비")
        assertEquals(ClubCategory.DUES, r.category)
        assertFalse(r.question)
        assertEquals("김한울 12월회비", r.label)
    }

    @Test fun memberWithoutMemoAsksWhichMonth() {
        val r = c(true, 25_000, "박찬민", "")
        assertEquals(ClubCategory.DUES, r.category)
        assertTrue(r.question)
        assertTrue(r.suggestion.contains("12월"))
    }

    @Test fun multiMonthWithoutStartAsks() {
        val r = c(true, 75_000, "권승구", "3개월회비")
        assertTrue(r.question)
        assertTrue(r.suggestion.contains("3개월"))
    }

    @Test fun courtRentalLabel() {
        val r = c(false, 60_000, "울주군시설관리공단", "범서다목적체육관 4코트")
        assertEquals(ClubCategory.COURT, r.category)
        assertEquals("12/4 범서다목적체육관 4코트 대관", r.label)
    }

    @Test fun interest() {
        assertEquals(ClubCategory.INTEREST, c(true, 396, "카카오뱅크", "이자").category)
    }

    @Test fun unknownGoesToQuestion() {
        assertTrue(c(false, 12_000, "홍길동", "").question)
        assertTrue(c(true, 10_000, "모르는사람", "").question)
    }

    @Test fun learnedRuleWinsOverKeywords() {
        // '코트'가 들어 있어도 이 상대는 비품이라고 배웠으면 비품
        val rule = LearnedRule(false, counterpart = "스포츠코트몰", category = ClubCategory.SUPPLIES, labelTemplate = "{날짜} 셔틀콕 구입")
        val r = c(false, 45_000, "스포츠코트몰", "", listOf(rule))
        assertEquals(ClubCategory.SUPPLIES, r.category)
        assertEquals("12/4 셔틀콕 구입", r.label)
    }

    @Test fun learnedDuesRuleAssumesThisMonthForOneFee() {
        val rule = LearnedRule(true, counterpart = "김신입", category = ClubCategory.DUES)
        val r = c(true, 25_000, "김신입", "", listOf(rule))
        assertFalse(r.question)
        assertEquals("김신입 12월회비", r.label)
    }

    @Test fun answerLearnsByCounterpart() {
        val t = ClubTxn("t", 0, day.toEpochDay(), false, 30_000, "다이소 울산구영점", "", null, null, "", status = TxnStatus.QUESTION)
        val (fixed, rule) = ClubClassifier.answer(t, ClubCategory.SUPPLIES, emptyList(), null, learn = true)
        assertEquals(TxnStatus.DONE, fixed.status)
        assertEquals("다이소 울산구영점 구입", fixed.label)
        assertNotNull(rule)
        assertTrue(rule!!.matches(false, "다이소 울산구영점", ""))
        assertFalse(rule.matches(true, "다이소 울산구영점", ""))
    }
}

class ClubReportTest {
    private val nov = YearMonth.of(2026, 11)
    private val book = ClubBook("b", "구영배드민턴클럽", "com.kakaobank.channel", "카카오뱅크", listOf("구영"), 4_652_672, nov)
    private var n = 0
    private fun t(d: Int, income: Boolean, amt: Long, label: String, bal: Long? = null, q: Boolean = false) =
        ClubTxn("t${n++}", LocalDate.of(2026, 11, d).toEpochDay() * 86_400_000L + n, LocalDate.of(2026, 11, d).toEpochDay(),
            income, amt, "", "", bal, null, label, status = if (q) TxnStatus.QUESTION else TxnStatus.DONE)

    /** 실제 종이 결산과 같은 숫자로 검산 */
    private fun sample(lastBalance: Long?): List<ClubTxn> {
        val list = mutableListOf<ClubTxn>()
        repeat(41) { i -> list += t(1 + i % 20, true, 25_000, "회원$i 11월회비") }   // 1,025,000
        list += t(30, true, 396, "이자")                                            // 396
        list += t(4, false, 300_000, "11/4 범서다목적체육관 대관")
        list += t(15, false, 300_000, "11/15 범서다목적체육관 4코트 대관")
        list += t(22, false, 420_000, "11/22 월례회 식비")
        list += t(28, false, 23_620, "셔틀콕 구입", bal = lastBalance)
        return list
    }

    @Test fun matchesPaperSettlement() {
        val r = ClubReport.build(book, sample(null), nov)
        assertEquals("2026년 11월 구영배드민턴클럽 결산보고 현황", r.title)
        assertEquals(4_652_672L, r.carryOver)
        assertEquals(1_025_396L, r.monthIncome)
        assertEquals(5_678_068L, r.totalIncome)
        assertEquals(1_043_620L, r.monthExpense)
        assertEquals(4_634_448L, r.finalBalance)
        val carry = r.rows.first()
        assertEquals(ReportRow.Kind.CARRY, carry.kind)
        assertEquals("2026년 10월 이월 금액", carry.label)
        assertEquals(4_652_672L, carry.income)
        val total = r.rows.last()
        assertEquals(ReportRow.Kind.GRAND_TOTAL, total.kind)
        assertEquals(5_678_068L, total.income)
        assertEquals(1_043_620L, total.expense)
        assertEquals(4_634_448L, total.balance)
        val monthRow = r.rows[r.rows.size - 2]
        assertEquals(1_025_396L, monthRow.income)
        assertEquals(1_043_620L, monthRow.expense)
    }

    @Test fun dateOnlyOnFirstRowOfDay() {
        val r = ClubReport.build(book, sample(null), nov)
        val txRows = r.rows.filter { it.kind == ReportRow.Kind.TXN }
        val nov4 = txRows.filter { it.date == "11월 04일" }
        assertEquals(1, nov4.size)
        // 11/4 에는 회비 2건 + 대관 1건 → 날짜는 첫 줄만
        val idx = txRows.indexOf(nov4.first())
        assertEquals("", txRows[idx + 1].date)
    }

    @Test fun bankBalanceCheck() {
        assertTrue(ClubReport.build(book, sample(4_634_448), nov).bankCheck!!.ok)
        val bad = ClubReport.build(book, sample(4_659_448), nov).bankCheck!!
        assertFalse(bad.ok)
        assertEquals(25_000L, bad.diff)
    }

    @Test fun nextMonthCarriesOver() {
        val dec = ClubReport.build(book, sample(null), YearMonth.of(2026, 12))
        assertEquals(4_634_448L, dec.carryOver)
        assertEquals("2026년 11월 이월 금액", dec.rows.first().label)
    }

    @Test fun questionsAreFlagged() {
        val list = sample(null) + t(29, true, 10_000, "모르는 입금", q = true)
        val r = ClubReport.build(book, list, nov)
        assertEquals(1, r.openQuestions)
        assertTrue(r.rows.any { it.needsCheck })
    }

    @Test fun csvHasHeaderAndTotals() {
        val csv = ClubReport.csv(ClubReport.build(book, sample(null), nov))
        assertTrue(csv.startsWith("﻿"))
        assertTrue(csv.contains("년월일,성명 및 내역,수입,지출,잔액,비고"))
        assertTrue(csv.contains("합계,,5678068,1043620,4634448,"))
    }

    @Test fun duesStatusMarksUnpaid() {
        val members = listOf(ClubMember("김한울"), ClubMember("권승구"))
        val txns = listOf(
            ClubTxn("a", 0, 0, true, 25_000, "김한울", "11월회비", null, ClubCategory.DUES, "", months = listOf(nov)),
        )
        val s = ClubReport.duesStatus(members, txns, listOf(nov))
        assertTrue(s["김한울"]!![nov]!!)
        assertFalse(s["권승구"]!![nov]!!)
    }
}

class ClubJsonTest {
    @Test fun roundTrip() {
        val b = ClubBook("b", "구영", "com.kakaobank.channel", "카카오뱅크", listOf("구영", "1234"), 4_652_672, YearMonth.of(2026, 11))
        assertEquals(b, ClubBook.fromJson(b.toJson()))
        val t = ClubTxn("t", 1, 2, true, 75_000, "권승구", "3개월회비", 5_000_000, ClubCategory.DUES, "권승구 3개월 회비",
            "신입", listOf(YearMonth.of(2026, 12), YearMonth.of(2027, 1)), TxnStatus.QUESTION, "회비?", "manual", 42)
        assertEquals(t, ClubTxn.fromJson(t.toJson()))
        val r = LearnedRule(false, "울주군시설관리공단", "", ClubCategory.COURT, "{날짜} 대관")
        assertEquals(r, LearnedRule.fromJson(r.toJson()))
    }
}
