package com.chanmin.nabiledger.club

/** 모임통장 알림 한 건에서 읽어낸 것 */
data class ClubParsed(
    val income: Boolean,
    val amount: Long,
    /** 보낸 사람 / 받는 곳 */
    val counterpart: String,
    /** 이체 메모 */
    val memo: String,
    /** 거래 후 잔액 (있으면) */
    val balance: Long?,
)

/**
 * 모임통장 입출금 알림 파서. 개인 가계부용 PaymentParser 와 분리:
 * '이체'·'충전' 같은 단어로 버리지 않고, 잔액은 따로 읽는다.
 *
 * TODO(원문 대기): 실제 카카오뱅크 모임통장 알림 원문을 받아 ClubParserTest 를 먼저 쓰고 구현한다.
 * 형식을 추측해서 잘못 기록하는 것보다, 그 전까지는 모두 '읽지 못한 알림'으로 보관한다.
 */
object ClubParser {
    fun parse(title: String, body: String): ClubParsed? = null

    fun whyNot(title: String, body: String): String = "아직 이 은행 알림 형식을 배우는 중이에요"
}
