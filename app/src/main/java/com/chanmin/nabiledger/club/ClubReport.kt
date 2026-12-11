package com.chanmin.nabiledger.club

import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** 결산표 한 줄 */
data class ReportRow(
    /** "11월 04일" — 그날의 첫 줄에만, 나머지는 "" */
    val date: String,
    val label: String,
    val income: Long?,
    val expense: Long?,
    val balance: Long?,
    val note: String,
    val kind: Kind,
    val txnId: String? = null,
    val needsCheck: Boolean = false,
) {
    enum class Kind { CARRY, TXN, MONTH_TOTAL, GRAND_TOTAL }
}

data class BankCheck(
    /** 그달 마지막 알림에 찍힌 은행 잔액 */
    val bankBalance: Long,
    /** 같은 시점까지 계산한 잔액 */
    val computed: Long,
    val at: Long,
) {
    val ok get() = bankBalance == computed
    val diff get() = bankBalance - computed
}

data class ClubMonthReport(
    val title: String,
    val month: YearMonth,
    val carryOver: Long,
    val monthIncome: Long,
    val monthExpense: Long,
    val rows: List<ReportRow>,
    val bankCheck: BankCheck?,
    val openQuestions: Int,
) {
    val totalIncome get() = carryOver + monthIncome
    val finalBalance get() = totalIncome - monthExpense
}

object ClubReport {
    private val nf = NumberFormat.getNumberInstance(Locale.KOREA)
    fun won(v: Long): String = nf.format(v)

    fun title(book: ClubBook, m: YearMonth) = "${m.year}년 ${m.monthValue}월 ${book.name} 결산보고 현황"

    private fun dateLabel(day: Long): String {
        val d = LocalDate.ofEpochDay(day)
        return "%d월 %02d일".format(d.monthValue, d.dayOfMonth)
    }

    /** 그 달 시작 시점 잔액 = 시작 이월금 + (시작 달부터 지난달까지의 수입 − 지출) */
    fun carryOver(book: ClubBook, txns: List<ClubTxn>, m: YearMonth): Long {
        val start = book.openingMonth.atDay(1).toEpochDay()
        val end = m.atDay(1).toEpochDay()
        return book.openingBalance + txns.filter { it.day in start until end }
            .sumOf { if (it.income) it.amount else -it.amount }
    }

    fun build(book: ClubBook, all: List<ClubTxn>, m: YearMonth): ClubMonthReport {
        val range = m.atDay(1).toEpochDay()..m.atEndOfMonth().toEpochDay()
        val carry = carryOver(book, all, m)
        val list = all.filter { it.day in range }.sortedWith(compareBy({ it.day }, { it.at }))
        val prev = m.minusMonths(1)
        val rows = mutableListOf(
            ReportRow("이월", "${prev.year}년 ${prev.monthValue}월 이월 금액", carry, null, carry, "", ReportRow.Kind.CARRY)
        )
        var bal = carry
        var lastDay = -1L
        var check: BankCheck? = null
        for (t in list) {
            bal += if (t.income) t.amount else -t.amount
            rows += ReportRow(
                date = if (t.day != lastDay) dateLabel(t.day) else "",
                label = t.label.ifBlank { listOf(t.counterpart, t.memo).filter { it.isNotBlank() }.joinToString(" ") },
                income = if (t.income) t.amount else null,
                expense = if (!t.income) t.amount else null,
                balance = bal,
                note = t.note,
                kind = ReportRow.Kind.TXN,
                txnId = t.id,
                needsCheck = t.status == TxnStatus.QUESTION,
            )
            lastDay = t.day
            if (t.balanceAfter != null) check = BankCheck(t.balanceAfter, bal, t.at)
        }
        val inc = list.filter { it.income }.sumOf { it.amount }
        val exp = list.filter { !it.income }.sumOf { it.amount }
        rows += ReportRow("월계", "", inc, exp, null, "", ReportRow.Kind.MONTH_TOTAL)
        rows += ReportRow("합계", "", carry + inc, exp, carry + inc - exp, "", ReportRow.Kind.GRAND_TOTAL)
        return ClubMonthReport(
            title = title(book, m), month = m, carryOver = carry, monthIncome = inc, monthExpense = exp,
            rows = rows, bankCheck = check, openQuestions = list.count { it.status == TxnStatus.QUESTION },
        )
    }

    /** 엑셀에서 바로 열리는 CSV (UTF-8 BOM) */
    fun csv(r: ClubMonthReport): String {
        fun cell(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
        fun num(v: Long?) = v?.toString() ?: ""
        val sb = StringBuilder("﻿")
        sb.append(cell(r.title)).append("\r\n")
        sb.append("년월일,성명 및 내역,수입,지출,잔액,비고\r\n")
        for (row in r.rows) {
            sb.append(listOf(cell(row.date), cell(row.label), num(row.income), num(row.expense), num(row.balance), cell(row.note))
                .joinToString(",")).append("\r\n")
        }
        return sb.toString()
    }

    /** 회원별 월 납부 현황: 회원 → (달 → 낸 금액) */
    fun duesStatus(members: List<ClubMember>, txns: List<ClubTxn>, months: List<YearMonth>): Map<String, Map<YearMonth, Boolean>> =
        members.associate { mem ->
            val paid = txns.filter {
                it.category == ClubCategory.DUES && it.counterpart.replace(" ", "").contains(mem.name.replace(" ", ""))
            }.flatMap { it.months }.toSet()
            mem.name to months.associateWith { it in paid }
        }
}
