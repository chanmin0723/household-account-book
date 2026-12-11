package com.chanmin.nabiledger.club

import android.content.Context
import com.chanmin.nabiledger.capture.CaptureDedupe
import com.chanmin.nabiledger.notify.Notifier
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 은행 알림이 어느 모임 장부 것인지 (순수 함수, ClubPrivacyTest) */
object ClubRouter {
    /** 패키지가 같고 키워드가 하나라도 들어 있으면 그 장부. 키워드 없는 장부는 아무것도 안 가져감(개인 계좌 보호) */
    fun match(books: List<ClubBook>, pkg: String, text: String): ClubBook? =
        books.firstOrNull { b ->
            b.bankPkg == pkg && b.keywords.any { k -> k.isNotBlank() && text.contains(k.trim()) }
        }
}

/** 은행 알림 → 모임 장부 (개인 가계부에는 절대 안 들어감) */
object ClubCapture {
    /** 알림 원문 조각들을 처리. 반환값: 기록 결과 한 줄 (최근 읽은 알림에 표시) */
    fun handle(ctx: Context, book: ClubBook, title: String, pieces: List<String>, postedAt: Long): String {
        ClubStore.init(ctx)
        val bodies = CaptureDedupe.piecesOf(pieces)
        var result = "📒 ${book.name} 장부"
        for (body in bodies) {
            val raw = if (title.isNotBlank() && !body.contains(title)) "$title\n$body" else body
            val hash = CaptureDedupe.normalize(raw)
            if (ClubStore.seen(book.id, hash, postedAt)) continue
            val parsed = ClubParser.parse(title, body)
            if (parsed == null) {
                ClubStore.addUnread(book.id, UnreadNotice("u$hash", postedAt, Mask.account(raw), ClubParser.whyNot(title, body)))
                result = "📒 ${book.name} · 읽지 못한 알림에 보관"
                continue
            }
            val day = Instant.ofEpochMilli(postedAt).atZone(ZoneId.systemDefault()).toLocalDate()
            val t = toTxn(book, ClubStore.get(book.id), parsed, postedAt, day, hash)
            ClubStore.addTxn(book.id, t)
            result = "📒 ${book.name} · ${if (t.income) "+" else "-"}${ClubReport.won(t.amount)}원 ${t.label}"
            if (t.status == TxnStatus.QUESTION) {
                Notifier.postClubQuestion(ctx, book, t)
                result += " (질문함)"
            }
        }
        return result
    }

    fun toTxn(book: ClubBook, data: BookData, p: ClubParsed, at: Long, day: LocalDate, hash: Int): ClubTxn {
        val c = ClubClassifier.classify(p.income, p.amount, p.counterpart, p.memo, day, book, data.members, data.rules)
        return ClubTxn(
            id = ClubStore.newId(), at = at, day = day.toEpochDay(), income = p.income, amount = p.amount,
            counterpart = p.counterpart, memo = p.memo, balanceAfter = p.balance,
            category = c.category, label = c.label, months = c.months,
            status = if (c.question) TxnStatus.QUESTION else TxnStatus.DONE, suggestion = c.suggestion,
            source = "notification", rawHash = hash,
        )
    }

    /** 빠진 거래 직접 추가 / 읽지 못한 알림 직접 입력 */
    fun manual(book: ClubBook, income: Boolean, amount: Long, counterpart: String, memo: String, day: LocalDate, at: Long): ClubTxn =
        toTxn(book, ClubStore.get(book.id), ClubParsed(income, amount, counterpart, memo, null), at, day, 0)
            .copy(source = "manual")
}
