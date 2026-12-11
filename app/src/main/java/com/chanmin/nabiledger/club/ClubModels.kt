package com.chanmin.nabiledger.club

import org.json.JSONArray
import org.json.JSONObject
import java.time.YearMonth

/**
 * 모임 장부 데이터. 전부 기기 안(filesDir/club/…)에만 저장되고
 * 서버·친구·커플 기능과는 연결되지 않는다 (ClubPrivacyTest 참고).
 */

enum class ClubCategory(val label: String, val income: Boolean?) {
    DUES("회비", true),
    COURT("체육관 대관", false),
    MEAL("모임 식비", false),
    SUPPLIES("비품·소모품", false),
    INTEREST("이자", true),
    OTHER_IN("기타 수입", true),
    OTHER_OUT("기타 지출", false);

    companion object {
        fun of(name: String?): ClubCategory? = entries.firstOrNull { it.name == name }
        fun forDirection(income: Boolean) = entries.filter { it.income == null || it.income == income }
    }
}

/** 장부 하나 = 모임통장 하나 */
data class ClubBook(
    val id: String,
    val name: String,
    /** 알림을 보내는 은행 앱 패키지 */
    val bankPkg: String,
    val bankLabel: String,
    /** 알림 제목·본문에 들어가는 모임통장 이름이나 계좌 끝자리. 하나라도 들어 있으면 이 장부 */
    val keywords: List<String>,
    /** openingMonth 를 시작할 때의 잔액 (그 달 결산의 '이월' 금액) */
    val openingBalance: Long,
    val openingMonth: YearMonth,
    val monthlyFee: Long = 25_000,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("bankPkg", bankPkg).put("bankLabel", bankLabel)
        .put("keywords", JSONArray(keywords)).put("openingBalance", openingBalance)
        .put("openingMonth", openingMonth.toString()).put("monthlyFee", monthlyFee).put("createdAt", createdAt)

    companion object {
        fun fromJson(o: JSONObject) = ClubBook(
            id = o.getString("id"),
            name = o.getString("name"),
            bankPkg = o.optString("bankPkg"),
            bankLabel = o.optString("bankLabel"),
            keywords = o.optJSONArray("keywords").strings(),
            openingBalance = o.optLong("openingBalance"),
            openingMonth = YearMonth.parse(o.optString("openingMonth", YearMonth.now().toString())),
            monthlyFee = o.optLong("monthlyFee", 25_000),
            createdAt = o.optLong("createdAt"),
        )
    }
}

enum class TxnStatus { DONE, QUESTION }

/** 모임통장 거래 한 건 */
data class ClubTxn(
    val id: String,
    val at: Long,
    val day: Long,
    val income: Boolean,
    val amount: Long,
    /** 보낸 사람 / 받는 곳 */
    val counterpart: String,
    /** 이체 메모 ("12월회비" 등) */
    val memo: String,
    /** 거래 후 잔액 (알림에 있으면) */
    val balanceAfter: Long?,
    val category: ClubCategory?,
    /** 결산표 '성명 및 내역' 칸 */
    val label: String,
    /** 결산표 '비고' 칸 (손으로 씀) */
    val note: String = "",
    /** 회비면 몇 월분인지 */
    val months: List<YearMonth> = emptyList(),
    val status: TxnStatus = TxnStatus.DONE,
    /** 질문함에서 보여줄 추천 답 */
    val suggestion: String = "",
    /** notification / manual */
    val source: String = "notification",
    /** 중복 판정용 원문 해시 (원문 자체는 저장 안 함) */
    val rawHash: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("at", at).put("day", day).put("income", income).put("amount", amount)
        .put("counterpart", counterpart).put("memo", memo)
        .put("balanceAfter", balanceAfter ?: JSONObject.NULL)
        .put("category", category?.name ?: JSONObject.NULL)
        .put("label", label).put("note", note)
        .put("months", JSONArray(months.map { it.toString() }))
        .put("status", status.name).put("suggestion", suggestion).put("source", source).put("rawHash", rawHash)

    companion object {
        fun fromJson(o: JSONObject) = ClubTxn(
            id = o.getString("id"),
            at = o.getLong("at"),
            day = o.getLong("day"),
            income = o.getBoolean("income"),
            amount = o.getLong("amount"),
            counterpart = o.optString("counterpart"),
            memo = o.optString("memo"),
            balanceAfter = if (o.isNull("balanceAfter")) null else o.optLong("balanceAfter"),
            category = if (o.isNull("category")) null else ClubCategory.of(o.optString("category")),
            label = o.optString("label"),
            note = o.optString("note"),
            months = o.optJSONArray("months").strings().map { YearMonth.parse(it) },
            status = runCatching { TxnStatus.valueOf(o.optString("status")) }.getOrDefault(TxnStatus.DONE),
            suggestion = o.optString("suggestion"),
            source = o.optString("source", "notification"),
            rawHash = o.optInt("rawHash"),
        )
    }
}

/** 회원. fee = 0 이면 장부의 기본 월 회비 */
data class ClubMember(val name: String, val fee: Long = 0, val note: String = "") {
    fun toJson(): JSONObject = JSONObject().put("name", name).put("fee", fee).put("note", note)

    companion object {
        fun fromJson(o: JSONObject) = ClubMember(o.getString("name"), o.optLong("fee"), o.optString("note"))
    }
}

/**
 * 질문에 답하면서 배운 규칙: 상대 이름이 같거나 메모에 키워드가 있으면 이 분류·문구로.
 * labelTemplate 토큰: {이름} {메모} {날짜}(M/d) {월}(회비 개월)
 */
data class LearnedRule(
    val income: Boolean,
    val counterpart: String = "",
    val memoKeyword: String = "",
    val category: ClubCategory,
    val labelTemplate: String = "",
) {
    fun matches(income: Boolean, counterpart: String, memo: String): Boolean {
        if (income != this.income) return false
        val byName = this.counterpart.isNotBlank() && this.counterpart == counterpart.trim()
        val byMemo = memoKeyword.isNotBlank() && memo.contains(memoKeyword)
        return byName || byMemo
    }

    fun toJson(): JSONObject = JSONObject().put("income", income).put("counterpart", counterpart)
        .put("memoKeyword", memoKeyword).put("category", category.name).put("labelTemplate", labelTemplate)

    companion object {
        fun fromJson(o: JSONObject): LearnedRule? {
            val c = ClubCategory.of(o.optString("category")) ?: return null
            return LearnedRule(o.getBoolean("income"), o.optString("counterpart"), o.optString("memoKeyword"), c, o.optString("labelTemplate"))
        }
    }
}

/** 장부 조건에는 맞지만 읽지 못한 알림 (계좌번호는 가린 원문) */
data class UnreadNotice(val id: String, val at: Long, val text: String, val reason: String) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("at", at).put("text", text).put("reason", reason)

    companion object {
        fun fromJson(o: JSONObject) = UnreadNotice(o.getString("id"), o.getLong("at"), o.optString("text"), o.optString("reason"))
    }
}

internal fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { getString(it) }

/** 계좌번호처럼 보이는 숫자는 끝 4자리만 남기고 가림. 금액(쉼표·원)은 건드리지 않음 */
object Mask {
    private val dashed = Regex("""(?<![\d,])\d{2,6}(?:-\d{1,8}){1,3}(?![\d,])""")
    private val longRun = Regex("""(?<![\d,])\d{10,}(?![\d,])""")

    fun account(text: String): String {
        var out = dashed.replace(text) { m ->
            val groups = m.value.split('-')
            val digits = groups.joinToString("")
            // 계좌: 숫자 10자리 이상이고 5자리 이상 덩어리가 있음 (3333-12-3456789, 110-123-456789)
            // 날짜(2026-12-11)·전화번호(010-1234-5678)는 덩어리가 4자리 이하라 그대로
            if (digits.length >= 10 && groups.any { it.length >= 5 }) "****" + digits.takeLast(4) else m.value
        }
        out = longRun.replace(out) { m -> "****" + m.value.takeLast(4) }
        return out
    }
}
