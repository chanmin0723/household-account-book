package com.chanmin.nabiledger.data

import org.json.JSONObject

/** 가계부 한 줄. epochDay = LocalDate.toEpochDay() */
data class Entry(
    val id: Long,
    val epochDay: Long,
    val amount: Long,
    val category: String,
    val memo: String,
    val isIncome: Boolean,
    val createdAt: Long,
    /** true면 이 기기에만 남고 친구에게 공유되지 않음 */
    val hidden: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("day", epochDay)
        put("amount", amount)
        put("category", category)
        put("memo", memo)
        put("income", isIncome)
        put("createdAt", createdAt)
        put("hidden", hidden)
    }

    companion object {
        fun fromJson(o: JSONObject): Entry = Entry(
            id = o.getLong("id"),
            epochDay = o.getLong("day"),
            amount = o.getLong("amount"),
            category = o.optString("category", "기타"),
            memo = o.optString("memo", ""),
            isIncome = o.optBoolean("income", false),
            createdAt = o.optLong("createdAt", 0L),
            hidden = o.optBoolean("hidden", false),
        )
    }
}

data class Category(val name: String, val emoji: String)

object Categories {
    val expense = listOf(
        Category("식비", "🍚"),
        Category("카페·간식", "☕"),
        Category("교통", "🚌"),
        Category("쇼핑", "🛍️"),
        Category("생활", "🏠"),
        Category("문화·취미", "🎮"),
        Category("의료", "💊"),
        Category("송금", "💸"),
        Category("기타", "🐾"),
    )
    val income = listOf(
        Category("월급", "💰"),
        Category("용돈", "🎁"),
        Category("부수입", "✨"),
        Category("받은 돈", "💌"),
        Category("기타 수입", "🐾"),
    )

    fun emojiOf(name: String): String =
        (expense + income).firstOrNull { it.name == name }?.emoji ?: "🐾"
}

data class AppSettings(
    val reminderEnabled: Boolean = true,
    val reminderHour: Int = 21,
    val reminderMinute: Int = 0,
    val overspendAlert: Boolean = true,
    /** 평소(최근 30일 하루 평균)의 몇 배를 넘으면 경고할지 */
    val threshold: Float = 1.5f,
    /** 결제 알림을 읽어 기록 후보로 만들기 */
    val captureEnabled: Boolean = true,
    /** 확인 없이 바로 기록 */
    val captureAutoSave: Boolean = false,
    /** 알림창에 오늘/이번 달 지출을 실시간으로 띄우기 */
    val liveStatus: Boolean = true,
    /** 자동 업데이트: 0 끄기, 1 Wi-Fi에서만, 2 Wi-Fi+데이터 */
    val autoUpdate: Int = 1,
    /** 일요일 알림 시간에 한 주 정산 알림 */
    val weeklyReport: Boolean = true,
)

/** 결제 알림에서 감지했지만 아직 확인하지 않은 기록 */
data class PendingCapture(
    val id: Long,
    val epochDay: Long,
    val amount: Long,
    val merchant: String,
    val category: String,
    val isIncome: Boolean,
    val postedAt: Long,
) {
    /** 합계 계산용: 확인 전이어도 쓴 돈은 바로 오늘/이번 달 지출에 반영 */
    fun asEntry(): Entry = Entry(
        id = -id, epochDay = epochDay, amount = amount, category = category,
        memo = merchant, isIncome = isIncome, createdAt = postedAt,
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("day", epochDay); put("amount", amount); put("merchant", merchant)
        put("category", category); put("income", isIncome); put("postedAt", postedAt)
    }

    companion object {
        fun fromJson(o: JSONObject) = PendingCapture(
            id = o.getLong("id"),
            epochDay = o.getLong("day"),
            amount = o.getLong("amount"),
            merchant = o.optString("merchant", ""),
            category = o.optString("category", "기타"),
            isIncome = o.optBoolean("income", false),
            postedAt = o.optLong("postedAt", 0L),
        )
    }
}

/** 설정 화면에서 보는 '최근 읽은 결제 알림' (파서 확인용, 기기 안에만 저장) */
data class CaptureLog(
    val at: Long,
    val text: String,
    val result: String,
    /** 알림을 보낸 앱 (모임 장부 만들 때 '최근 알림에서 고르기'용) */
    val pkg: String = "",
    val appLabel: String = "",
)
