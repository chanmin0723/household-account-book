package com.chanmin.nabiledger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chanmin.nabiledger.club.ClubBook
import com.chanmin.nabiledger.club.ClubReport
import com.chanmin.nabiledger.club.ClubStore
import com.chanmin.nabiledger.club.Mask
import com.chanmin.nabiledger.data.LedgerRepository
import com.chanmin.nabiledger.logic.Mood
import java.time.YearMonth

/** 자주 쓰는 은행 앱. 실제 패키지가 다르면 '최근 알림에서 고르기'로 */
val BANKS = listOf(
    "카카오뱅크" to "com.kakaobank.channel",
    "토스" to "viva.republica.toss",
    "KB국민은행" to "com.kbstar.kbbank",
    "신한 SOL" to "com.shinhan.sbanking",
    "우리WON" to "com.wooribank.smart.npib",
    "하나원큐" to "com.kebhana.hanapush",
    "NH농협" to "nh.smart.banking",
    "케이뱅크" to "com.kbankwith.smartbank",
)

@Composable
fun ClubScreen(padding: PaddingValues, selected: String?, onSelect: (String?) -> Unit) {
    val books by ClubStore.books.collectAsState()
    val data by ClubStore.data.collectAsState()
    val book = books.firstOrNull { it.id == selected }
    if (book != null) {
        BackHandler { onSelect(null) }
        ClubBookScreen(padding, book, onBack = { onSelect(null) })
        return
    }
    var creating by remember { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, padding.calculateTopPadding() + 4.dp, 16.dp, padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Nabi.Peach)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    NabiCat(Mood.CURIOUS, Modifier.size(width = 120.dp, height = 80.dp))
                    Column(Modifier.weight(1f)) {
                        Text("모임 장부", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Nabi.Brown)
                        Text("모임통장 입출금 알림을 모아서 월말 결산보고를 만들어줄게냥", fontSize = 12.sp, color = Nabi.BrownSoft)
                    }
                }
            }
        }
        item {
            Text(
                "🔒 모임 장부는 이 폰에만 저장돼요. 서버·친구·커플 화면·백업으로 나가지 않아요.",
                fontSize = 11.sp, color = Nabi.BrownSoft, modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        if (books.isEmpty()) {
            item { EmptyNote("아직 장부가 없다냥.\n아래에서 모임통장 장부를 만들어줘냥 🐾") }
        }
        items(books, key = { it.id }) { b ->
            val d = data[b.id]
            val q = d?.questions?.size ?: 0
            val u = d?.unread?.size ?: 0
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onSelect(b.id) },
                shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White),
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(b.name, fontWeight = FontWeight.Bold, color = Nabi.Ink)
                        Text("${b.bankLabel} · 키워드 ${b.keywords.joinToString(", ")}", fontSize = 12.sp, color = Nabi.BrownSoft,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val bal = ClubReport.build(b, d?.txns.orEmpty(), YearMonth.now()).finalBalance
                        Text("지금 잔액(계산) ${ClubReport.won(bal)}원", fontSize = 12.sp, color = Nabi.Brown)
                    }
                    if (q > 0) Badge("질문 $q", Nabi.Red)
                    if (u > 0) { Spacer(Modifier.width(4.dp)); Badge("못 읽음 $u", Nabi.OrangeDeep) }
                }
            }
        }
        item {
            Button(
                onClick = { creating = true },
                colors = ButtonDefaults.buttonColors(containerColor = Nabi.OrangeDeep),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text("📒 모임통장 장부 만들기", fontWeight = FontWeight.Bold) }
        }
    }
    if (creating) {
        BookEditDialog(null, onDismiss = { creating = false }) { b ->
            ClubStore.saveBook(b)
            creating = false
            onSelect(b.id)
        }
    }
}

@Composable
internal fun Badge(text: String, color: Color) {
    Text(
        text, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

/** 알림 한 줄에서 키워드 후보 (모임통장 이름 등) */
internal fun keywordCandidates(text: String): List<String> {
    val stop = setOf("입금", "출금", "이체", "잔액", "결제", "승인", "알림", "카카오뱅크", "모임통장", "통장", "님이", "님에게", "보냈어요", "받았어요")
    val tokens = text.split(Regex("""[\s,.:·|()\[\]<>]+"""))
        .map { it.trim().trimEnd('님') }
        .filter { t -> t.length in 2..20 && t.none { it.isDigit() } && t !in stop && t.any { it in '가'..'힣' || it.isLetter() } }
        .distinct()
    val masked = Regex("""\*{2,}(\d{4})""").findAll(text).map { it.groupValues[1] }.toList()
    return (tokens.sortedByDescending { t -> listOf("모임", "클럽", "회", "동호").count { it in t } } + masked).distinct().take(8)
}

/** 장부 만들기 / 고치기 */
@Composable
internal fun BookEditDialog(existing: ClubBook?, onDismiss: () -> Unit, onSave: (ClubBook) -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var bankLabel by remember { mutableStateOf(existing?.bankLabel ?: "") }
    var pkg by remember { mutableStateOf(existing?.bankPkg ?: "") }
    var keywords by remember { mutableStateOf(existing?.keywords?.joinToString(", ") ?: "") }
    var opening by remember { mutableStateOf(existing?.openingBalance?.toString() ?: "") }
    var openMonth by remember { mutableStateOf(existing?.openingMonth ?: YearMonth.now()) }
    var fee by remember { mutableStateOf((existing?.monthlyFee ?: 25_000L).toString()) }
    var fromRecent by remember { mutableStateOf(existing == null) }
    var picked by remember { mutableStateOf<String?>(null) }
    val logs = remember { LedgerRepository.captureLog().filter { it.pkg.isNotBlank() } }
    val kwList = keywords.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Nabi.Cream,
        title = { Text(if (existing == null) "📒 모임 장부 만들기" else "장부 고치기", fontWeight = FontWeight.Bold, color = Nabi.Brown) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it.take(30) }, label = { Text("장부 이름 (예: 구영배드민턴클럽)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("은행 · 계좌", fontWeight = FontWeight.Bold, color = Nabi.Brown)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(fromRecent, { fromRecent = true }, label = { Text("최근 알림에서 고르기", fontSize = 12.sp) }, colors = nabiChipColors())
                    FilterChip(!fromRecent, { fromRecent = false }, label = { Text("은행 목록", fontSize = 12.sp) }, colors = nabiChipColors())
                }
                if (fromRecent) {
                    if (logs.isEmpty()) {
                        Text("아직 읽은 은행 알림이 없어요. 모임통장에 입출금이 한 번 생기면 여기에 떠요. (설정 → 결제 알림 자동 기록이 켜져 있어야 해요)",
                            fontSize = 11.sp, color = Nabi.BrownSoft)
                    }
                    Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        logs.forEach { l ->
                            val masked = Mask.account(l.text)
                            val sel = picked == "${l.at}"
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .background(if (sel) Nabi.Orange.copy(alpha = 0.25f) else Color.White)
                                    .border(if (sel) 2.dp else 0.dp, if (sel) Nabi.OrangeDeep else Color.Transparent, RoundedCornerShape(12.dp))
                                    .clickable {
                                        picked = "${l.at}"
                                        pkg = l.pkg
                                        bankLabel = l.appLabel.ifBlank { BANKS.firstOrNull { it.second == l.pkg }?.first ?: l.pkg }
                                        if (keywords.isBlank()) keywords = keywordCandidates(masked).firstOrNull().orEmpty()
                                    }
                                    .padding(8.dp)
                            ) {
                                Text(l.appLabel.ifBlank { l.pkg }, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Nabi.Brown)
                                Text(masked, fontSize = 11.sp, color = Nabi.BrownSoft, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        BANKS.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { (label, p) ->
                                    FilterChip(pkg == p, { pkg = p; bankLabel = label }, label = { Text(label, fontSize = 12.sp) },
                                        colors = nabiChipColors(), modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                if (pkg.isNotBlank()) {
                    Text("선택: $bankLabel ($pkg)", fontSize = 11.sp, color = Nabi.MintDeep)
                }

                OutlinedTextField(
                    keywords, { keywords = it.take(80) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text("계좌 구분 키워드 (쉼표로 여러 개)") },
                    supportingText = { Text("알림에 이 말이 있어야 이 장부로 가요. 모임통장 이름이나 계좌 끝 4자리. 없으면 아무 알림도 안 가져가요.") },
                )
                val pickedText = logs.firstOrNull { "${it.at}" == picked }?.let { Mask.account(it.text) }
                if (pickedText != null) {
                    val cands = keywordCandidates(pickedText).filter { it !in kwList }
                    if (cands.isNotEmpty()) {
                        Text("이 알림에서 고른 후보", fontSize = 11.sp, color = Nabi.BrownSoft)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                            cands.take(4).forEach { c ->
                                FilterChip(false, { keywords = (kwList + c).joinToString(", ") }, label = { Text("+ $c", fontSize = 11.sp) }, colors = nabiChipColors())
                            }
                        }
                    }
                }

                Text("시작 이월금", fontWeight = FontWeight.Bold, color = Nabi.Brown)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { openMonth = openMonth.minusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "이전 달") }
                    Text("${openMonth.year}년 ${openMonth.monthValue}월 시작 잔액", Modifier.weight(1f), textAlign = TextAlign.Center, color = Nabi.Brown)
                    IconButton(onClick = { openMonth = openMonth.plusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "다음 달") }
                }
                OutlinedTextField(
                    opening, { v -> opening = v.filter { it.isDigit() }.take(12) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text("${openMonth.monthValue}월 결산의 '이월' 금액") }, suffix = { Text("원") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = { Text("예: 2026년 11월이면 10월 말 잔액 4,652,672") },
                )
                OutlinedTextField(
                    fee, { v -> fee = v.filter { it.isDigit() }.take(9) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text("기본 월 회비") }, suffix = { Text("원") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        ClubBook(
                            id = existing?.id ?: ClubStore.newId(), name = name.trim(), bankPkg = pkg.trim(),
                            bankLabel = bankLabel.ifBlank { pkg }, keywords = kwList,
                            openingBalance = opening.toLongOrNull() ?: 0L, openingMonth = openMonth,
                            monthlyFee = fee.toLongOrNull()?.takeIf { it > 0 } ?: 25_000L,
                            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                        )
                    )
                },
                enabled = name.isNotBlank() && pkg.isNotBlank() && kwList.isNotEmpty(),
            ) { Text("저장할래냥", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
