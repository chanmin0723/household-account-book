package com.chanmin.nabiledger.club

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.YearMonth

/** 모임 장부 데이터가 기기 밖(서버·친구·커플·백업)으로 나가지 않는지 */
class ClubPrivacyTest {
    private fun src(rel: String): File =
        listOf(File(rel), File("app/$rel")).firstOrNull { it.exists() } ?: error("못 찾음: $rel")

    @Test fun clubPackageHasNoNetworkOrCloudCode() {
        val dir = src("src/main/java/com/chanmin/nabiledger/club")
        val files = dir.listFiles { f -> f.extension == "kt" }!!.toList()
        assertTrue(files.isNotEmpty())
        val banned = listOf(
            "cloud.Cloud", "Cloud.push", "Cloud.syncAll", "firebase", "Firestore", "CoupleRepo",
            "java.net", "HttpURLConnection", "okhttp", "LedgerRepository",
        )
        for (f in files) {
            val text = f.readText()
            for (b in banned) assertFalse("${f.name} 에 '$b' 가 있으면 안 됨", text.contains(b, ignoreCase = true))
        }
    }

    @Test fun clubScreensDoNotTouchCloud() {
        val ui = src("src/main/java/com/chanmin/nabiledger/ui")
        ui.listFiles { f -> f.name.startsWith("Club") }!!.forEach { f ->
            val t = f.readText()
            listOf("Cloud.", "Firestore", "firebase", "CoupleRepo").forEach { b ->
                assertFalse("${f.name} 에 '$b'", t.contains(b, ignoreCase = true))
            }
        }
    }

    @Test fun clubFolderExcludedFromBackups() {
        val manifest = src("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("@xml/data_extraction_rules"))
        assertTrue(manifest.contains("@xml/backup_rules"))
        val extraction = src("src/main/res/xml/data_extraction_rules.xml").readText()
        assertEquals(2, Regex("""<exclude domain="file" path="club/" />""").findAll(extraction).count())
        assertTrue(src("src/main/res/xml/backup_rules.xml").readText().contains("""path="club/""""))
    }

    /** 장부 조건에 맞는 알림은 개인 가계부 처리 전에 모임 장부로 빠진다 */
    @Test fun routingRunsBeforePersonalLedger() {
        val capture = src("src/main/java/com/chanmin/nabiledger/capture/Capture.kt").readText()
        val route = capture.indexOf("ClubRouter.match(")
        val personal = capture.indexOf("PaymentParser.hasAmount(it)")
        assertTrue(route in 0 until personal)
        assertTrue(capture.substring(route, personal).contains("return"))
    }

    private val book = ClubBook("b", "구영배드민턴클럽", "com.kakaobank.channel", "카카오뱅크", listOf("구영배드민턴"), 0, YearMonth.of(2026, 11))

    @Test fun routerMatchesOnlyBookAccount() {
        val books = listOf(book)
        assertEquals(book, ClubRouter.match(books, "com.kakaobank.channel", "구영배드민턴클럽 모임통장 입금 25,000원"))
        // 같은 은행의 내 개인 계좌 알림은 개인 가계부로
        assertNull(ClubRouter.match(books, "com.kakaobank.channel", "입출금통장 출금 12,000원"))
        // 다른 앱이 같은 이름을 말해도 장부로 안 감
        assertNull(ClubRouter.match(books, "com.kakao.talk", "구영배드민턴 단톡방: 회비 25,000원 보냈어요"))
        // 키워드 없는 장부는 아무것도 가져가지 않음
        assertNull(ClubRouter.match(listOf(book.copy(keywords = emptyList())), "com.kakaobank.channel", "아무 알림 1,000원"))
    }

    @Test fun accountNumbersAreMasked() {
        assertEquals("입금 ****6789 25,000원", Mask.account("입금 3333-12-3456789 25,000원"))
        assertEquals("****9012", Mask.account("110-123-789012"))
        assertEquals("****4567", Mask.account("1234567894567"))
        // 날짜·금액·전화번호는 그대로
        assertEquals("2026-12-11 1,025,396원 010-1234-5678", Mask.account("2026-12-11 1,025,396원 010-1234-5678"))
    }
}
