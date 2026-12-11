package com.chanmin.nabiledger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chanmin.nabiledger.club.ClubBook
import com.chanmin.nabiledger.club.ClubCapture
import com.chanmin.nabiledger.club.ClubCategory
import com.chanmin.nabiledger.club.ClubClassifier
import com.chanmin.nabiledger.club.ClubExport
import com.chanmin.nabiledger.club.ClubMember
import com.chanmin.nabiledger.club.ClubReport
import com.chanmin.nabiledger.club.ClubStore
import com.chanmin.nabiledger.club.ClubTxn
import com.chanmin.nabiledger.club.DuesMonths
import com.chanmin.nabiledger.club.ReportRow
import com.chanmin.nabiledger.club.TxnStatus
import com.chanmin.nabiledger.club.UnreadNotice
import com.chanmin.nabiledger.logic.Fmt
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Date
import java.util.Locale

@Composable
fun ClubBookScreen(padding: PaddingValues, book: ClubBook, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val all by ClubStore.data.collectAsState()
    val data = all[book.id] ?: com.chanmin.nabiledger.club.BookData()
    var month by remember { mutableStateOf(YearMonth.now()) }
    val report = ClubReport.build(book, data.txns, month)
    var editingBook by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var editTxn by remember { mutableStateOf<ClubTxn?>(null) }
    var manual by remember { mutableStateOf<UnreadNotice?>(null) }
    var addingManual by remember { mutableStateOf(false) }
    var editMembers by remember { mutableStateOf(false) }
    var showUnread by remember { mutableStateOf(false) }
    var showRules by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp, padding.calculateTopPadding() + 4.dp, 12.dp, padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로", tint = Nabi.Brown) }
                Column(Modifier.weight(1f)) {
                    Text(book.name, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Nabi.Brown, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${book.bankLabel} · ${book.keywords.joinToString(", ")}", fontSize = 11.sp, color = Nabi.BrownSoft, maxLines = 1)
                }
                IconButton(onClick = { editingBook = true }) { Icon(Icons.Filled.Settings, "장부 설정", tint = Nabi.BrownSoft) }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "이전 달") }
                Text("${month.year}년 ${month.monthValue}월 결산", Modifier.weight(1f), textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold, color = Nabi.Brown, fontSize = 16.sp)
                IconButton(onClick = { month = month.plusMonths(1) }, enabled = month < YearMonth.now()) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "다음 달")
                }
            }
        }

        // ---- 경고 ----
        val warnings = buildList {
            if (data.questions.isNotEmpty()) add("❓ 질문함에 ${data.questions.size}건이 남아 있어요. 답해야 결산이 정확해져요")
            if (data.unread.isNotEmpty()) add("📭 읽지 못한 알림 ${data.unread.size}건 — 직접 입력해줘냥")
            report.bankCheck?.takeIf { !it.ok }?.let {
                add("⚠️ 은행 잔액 ${ClubReport.won(it.bankBalance)}원 ≠ 계산 ${ClubReport.won(it.computed)}원 (차이 ${ClubReport.won(it.diff)}원). 빠진 거래가 있을 수 있어요")
            }
        }
        if (warnings.isNotEmpty()) {
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Nabi.Alarm)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        warnings.forEach { Text(it, fontSize = 12.sp, color = Color(0xFFA23E3E)) }
                        if (report.bankCheck?.ok == false) {
                            TextButton(onClick = { addingManual = true }) { Text("빠진 거래 직접 추가") }
                        }
                    }
                }
            }
        } else if (report.bankCheck?.ok == true) {
            item { Text("✅ 은행 잔액과 계산이 딱 맞다냥", fontSize = 12.sp, color = Nabi.MintDeep, modifier = Modifier.padding(start = 4.dp)) }
        }

        // ---- 질문함 ----
        if (data.questions.isNotEmpty()) {
            item { SectionTitle("❓ 질문함", "${data.questions.size}건") }
            items(data.questions.sortedBy { it.at }, key = { "q" + it.id }) { t -> QuestionCard(book, t) }
        }

        // ---- 결산표 ----
        item { SettlementTable(report) { id -> editTxn = data.txns.firstOrNull { it.id == id } } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { ClubExport.share(ctx, ClubExport.pdfFile(ctx, report), "application/pdf", report.title) },
                    colors = ButtonDefaults.buttonColors(containerColor = Nabi.OrangeDeep), modifier = Modifier.weight(1f),
                ) { Text("PDF 보내기") }
                OutlinedButton(
                    onClick = { ClubExport.share(ctx, ClubExport.csvFile(ctx, report), "text/csv", report.title) },
                    modifier = Modifier.weight(1f),
                ) { Text("CSV(엑셀) 보내기") }
            }
        }
        item {
            OutlinedButton(onClick = { addingManual = true }, modifier = Modifier.fillMaxWidth()) { Text("＋ 빠진 거래 직접 추가") }
        }

        // ---- 회원 · 납부 현황 ----
        item { DuesCard(book, data.members, data.txns, month) { editMembers = true } }

        // ---- 읽지 못한 알림 ----
        if (data.unread.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth().clickable { showUnread = !showUnread }.padding(4.dp)) {
                    Text("📭 읽지 못한 알림 ${data.unread.size}건", fontWeight = FontWeight.Bold, color = Nabi.Brown, modifier = Modifier.weight(1f))
                    Text(if (showUnread) "접기" else "펼치기", fontSize = 12.sp, color = Nabi.BrownSoft)
                }
            }
            if (showUnread) {
                items(data.unread.sortedByDescending { it.at }, key = { "u" + it.id }) { u ->
                    WhiteCard {
                        Text(SimpleDateFormat("M/d HH:mm", Locale.KOREA).format(Date(u.at)) + " · " + u.reason, fontSize = 11.sp, color = Nabi.OrangeDeep)
                        Text(u.text, fontSize = 12.sp, color = Nabi.Ink)
                        Row {
                            TextButton(onClick = { manual = u }) { Text("직접 입력") }
                            TextButton(onClick = { ClubStore.removeUnread(book.id, u.id) }) { Text("지우기", color = Nabi.BrownSoft) }
                        }
                    }
                }
            }
        }

        // ---- 배운 규칙 ----
        if (data.rules.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth().clickable { showRules = !showRules }.padding(4.dp)) {
                    Text("🧠 배운 규칙 ${data.rules.size}개", fontWeight = FontWeight.Bold, color = Nabi.Brown, modifier = Modifier.weight(1f))
                    Text(if (showRules) "접기" else "펼치기", fontSize = 12.sp, color = Nabi.BrownSoft)
                }
            }
            if (showRules) {
                items(data.rules) { r ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            (if (r.income) "입금 " else "출금 ") + (if (r.counterpart.isNotBlank()) "'${r.counterpart}'" else "메모 '${r.memoKeyword}'") +
                                " → ${r.category.label}" + if (r.labelTemplate.isNotBlank()) " (${r.labelTemplate})" else "",
                            fontSize = 12.sp, color = Nabi.Ink, modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { ClubStore.deleteRule(book.id, r) }) { Text("지우기", color = Nabi.Red, fontSize = 12.sp) }
                    }
                }
            }
        }
        item {
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                Text("🗑 이 장부 지우기", color = Nabi.Red)
            }
        }
    }

    if (editingBook) {
        BookEditDialog(book, onDismiss = { editingBook = false }) { b -> ClubStore.saveBook(b); editingBook = false }
    }
    editTxn?.let { t ->
        TxnEditDialog(book, t, onDismiss = { editTxn = null }, onDelete = { ClubStore.deleteTxn(book.id, t.id); editTxn = null }) {
            ClubStore.updateTxn(book.id, it); editTxn = null
        }
    }
    if (addingManual || manual != null) {
        ManualTxnDialog(book, manual, onDismiss = { addingManual = false; manual = null }) { t ->
            ClubStore.addTxn(book.id, t)
            manual?.let { ClubStore.removeUnread(book.id, it.id) }
            addingManual = false; manual = null
        }
    }
    if (editMembers) {
        MembersDialog(book, data.members, onDismiss = { editMembers = false }) { ClubStore.setMembers(book.id, it); editMembers = false }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false }, containerColor = Nabi.Cream,
            title = { Text("'${book.name}' 장부를 지울까냥?") },
            text = { Text("거래·회원 명단·배운 규칙·질문함·읽지 못한 알림이 모두 지워지고 되돌릴 수 없어요.") },
            confirmButton = { TextButton(onClick = { ClubStore.deleteBook(book.id); confirmDelete = false; onBack() }) { Text("지우기", color = Nabi.Red) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("취소") } },
        )
    }
}

// ------------------------------------------------------------------ 결산표

@Composable
private fun SettlementTable(r: com.chanmin.nabiledger.club.ClubMonthReport, onTap: (String) -> Unit) {
    val weights = floatArrayOf(0.95f, 2.3f, 1.15f, 1.15f, 1.25f, 0.8f)
    @Composable
    fun Cells(cells: List<String>, bold: Boolean, bg: Color, txnId: String? = null) {
        Row(
            Modifier.fillMaxWidth().background(bg)
                .then(if (txnId != null) Modifier.clickable { onTap(txnId) } else Modifier)
                .padding(vertical = 6.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            cells.forEachIndexed { i, s ->
                Text(
                    s, Modifier.weight(weights[i]).padding(horizontal = 2.dp),
                    fontSize = 10.5.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                    textAlign = if (i in 2..4) TextAlign.End else TextAlign.Start,
                    color = Nabi.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 13.sp,
                )
            }
        }
    }
    fun n(v: Long?) = v?.let { ClubReport.won(it) } ?: ""
    WhiteCard {
        Text(r.title, fontWeight = FontWeight.Bold, color = Nabi.Brown, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Cells(listOf("년월일", "성명 및 내역", "수입", "지출", "잔액", "비고"), true, Nabi.CreamDeep)
        r.rows.forEach { row ->
            val cells = listOf(row.date, row.label, n(row.income), n(row.expense), n(row.balance), row.note)
            when (row.kind) {
                ReportRow.Kind.GRAND_TOTAL -> Cells(cells, true, Color(0xFFFFF29E))
                ReportRow.Kind.MONTH_TOTAL, ReportRow.Kind.CARRY -> Cells(cells, true, Nabi.Peach)
                ReportRow.Kind.TXN -> Cells(cells, false, if (row.needsCheck) Nabi.Alarm else Color.White, row.txnId)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("줄을 누르면 내역·비고를 고칠 수 있어요 · 분홍 줄은 질문함에 있는 거래", fontSize = 10.sp, color = Nabi.BrownSoft)
    }
}

// ------------------------------------------------------------------ 질문함

@Composable
private fun QuestionCard(book: ClubBook, t: ClubTxn) {
    val day = LocalDate.ofEpochDay(t.day)
    val ym = YearMonth.from(day)
    val dues = DuesMonths.parse(t.memo, ym, t.amount, book.monthlyFee)
    val options = if (t.income) listOf(ClubCategory.DUES, ClubCategory.INTEREST, ClubCategory.OTHER_IN)
    else listOf(ClubCategory.COURT, ClubCategory.MEAL, ClubCategory.SUPPLIES, ClubCategory.OTHER_OUT)
    var cat by remember(t.id) { mutableStateOf(t.category ?: if (t.income && dues.count != null) ClubCategory.DUES else null) }
    var start by remember(t.id) { mutableStateOf(dues.months.firstOrNull() ?: ym) }
    var count by remember(t.id) { mutableIntStateOf(dues.months.size.takeIf { it > 0 } ?: dues.count ?: 1) }
    var custom by remember(t.id) { mutableStateOf(false) }
    var label by remember(t.id) { mutableStateOf("") }
    var learn by remember(t.id) { mutableStateOf(true) }

    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Nabi.Warn)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("이 ${if (t.income) "입금" else "출금"}은 뭐냥?", fontWeight = FontWeight.Bold, color = Nabi.Brown, modifier = Modifier.weight(1f))
                Text((if (t.income) "+" else "-") + ClubReport.won(t.amount) + "원", fontWeight = FontWeight.Black,
                    color = if (t.income) Nabi.MintDeep else Nabi.Brown)
            }
            Text("${day.monthValue}/${day.dayOfMonth} · ${t.counterpart.ifBlank { "(이름 없음)" }}" + if (t.memo.isNotBlank()) " · 메모 '${t.memo}'" else "",
                fontSize = 12.sp, color = Nabi.Ink)
            if (t.suggestion.isNotBlank()) Text("🐾 ${t.suggestion}", fontSize = 12.sp, color = Nabi.OrangeDeep)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                options.forEach { c ->
                    FilterChip(cat == c && !custom, { cat = c; custom = false }, label = { Text(c.label, fontSize = 12.sp) }, colors = nabiChipColors())
                }
                FilterChip(custom, { custom = true; if (cat == null) cat = if (t.income) ClubCategory.OTHER_IN else ClubCategory.OTHER_OUT },
                    label = { Text("직접 입력", fontSize = 12.sp) }, colors = nabiChipColors())
            }
            if (cat == ClubCategory.DUES && !custom) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("시작", fontSize = 12.sp, color = Nabi.Brown)
                    IconButton(onClick = { start = start.minusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null) }
                    Text("${start.year % 100}년 ${start.monthValue}월", fontWeight = FontWeight.Bold, color = Nabi.Brown)
                    IconButton(onClick = { start = start.plusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { if (count > 1) count-- }) { Text("−") }
                    Text("${count}개월", fontWeight = FontWeight.Bold, color = Nabi.Brown)
                    TextButton(onClick = { if (count < 24) count++ }) { Text("+") }
                }
                val months = (0 until count).map { start.plusMonths(it.toLong()) }
                Text("→ " + DuesMonths.duesLabel(t.counterpart, months, day.year), fontSize = 12.sp, color = Nabi.MintDeep)
            }
            if (custom) {
                OutlinedTextField(label, { label = it.take(40) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text("결산표에 쓸 내역 (예: 11/15 범서다목적체육관 4코트 대관)") })
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    options.forEach { c ->
                        FilterChip(cat == c, { cat = c }, label = { Text(c.label, fontSize = 11.sp) }, colors = nabiChipColors())
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(learn, { learn = it }, colors = CheckboxDefaults.colors(checkedColor = Nabi.OrangeDeep))
                Text("앞으로 같은 ${if (t.counterpart.isNotBlank()) "'${t.counterpart}'" else "메모"} 건은 자동으로", fontSize = 12.sp, color = Nabi.Ink)
            }
            Button(
                onClick = {
                    val c = cat ?: return@Button
                    val months = if (c == ClubCategory.DUES) (0 until count).map { start.plusMonths(it.toLong()) } else emptyList()
                    val (fixed, rule) = ClubClassifier.answer(t, c, months, if (custom) label else null, learn)
                    ClubStore.updateTxn(book.id, fixed)
                    rule?.let { ClubStore.addRule(book.id, it) }
                },
                enabled = cat != null && (!custom || label.isNotBlank()),
                colors = ButtonDefaults.buttonColors(containerColor = Nabi.OrangeDeep), modifier = Modifier.fillMaxWidth(),
            ) { Text("이걸로 할래냥") }
        }
    }
}

// ------------------------------------------------------------------ 회원 · 납부 현황

@Composable
private fun DuesCard(book: ClubBook, members: List<ClubMember>, txns: List<ClubTxn>, month: YearMonth, onEdit: () -> Unit) {
    val months = (0..5).map { month.minusMonths((5 - it).toLong()) }
    val status = ClubReport.duesStatus(members, txns, months)
    WhiteCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("👥 회원 ${members.size}명 · 납부 현황", fontWeight = FontWeight.Bold, color = Nabi.Brown, modifier = Modifier.weight(1f))
            TextButton(onClick = onEdit) { Text("명단 고치기") }
        }
        if (members.isEmpty()) {
            Text("회원 명단을 넣으면 이름으로 회비를 알아보고, 미납도 표시해줘요", fontSize = 12.sp, color = Nabi.BrownSoft)
            return@WhiteCard
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text("이름", Modifier.weight(1.6f), fontSize = 11.sp, color = Nabi.BrownSoft)
            months.forEach { Text("${it.monthValue}월", Modifier.weight(1f), fontSize = 11.sp, color = Nabi.BrownSoft, textAlign = TextAlign.Center) }
        }
        members.forEach { m ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(m.name + if (m.note.isNotBlank()) " (${m.note})" else "", Modifier.weight(1.6f), fontSize = 12.sp, color = Nabi.Ink, maxLines = 1)
                months.forEach { ym ->
                    val paid = status[m.name]?.get(ym) == true
                    Text(if (paid) "✓" else "미납", Modifier.weight(1f), fontSize = 11.sp, textAlign = TextAlign.Center,
                        color = if (paid) Nabi.MintDeep else Nabi.Red, fontWeight = if (paid) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

@Composable
private fun MembersDialog(book: ClubBook, members: List<ClubMember>, onDismiss: () -> Unit, onSave: (List<ClubMember>) -> Unit) {
    var text by remember {
        mutableStateOf(members.joinToString("\n") { m ->
            listOfNotNull(m.name, m.fee.takeIf { it > 0 }?.toString(), m.note.ifBlank { null }).joinToString(" ")
        })
    }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Nabi.Cream,
        title = { Text("👥 회원 명단") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("한 줄에 한 명. 회비가 다르면 이름 뒤에 금액, 그 뒤에 메모(예: 신입)", fontSize = 12.sp, color = Nabi.BrownSoft)
                Text("예) 김한울\n권승구 30000\n박신입 25000 신입", fontSize = 11.sp, color = Nabi.BrownSoft)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth().height(260.dp),
                    label = { Text("기본 회비 ${ClubReport.won(book.monthlyFee)}원") })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(text.lines().mapNotNull { line ->
                    val parts = line.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
                    if (parts.isEmpty()) null else {
                        val fee = parts.getOrNull(1)?.replace(",", "")?.toLongOrNull()
                        val noteStart = if (fee != null) 2 else 1
                        ClubMember(parts[0], fee ?: 0, parts.drop(noteStart).joinToString(" "))
                    }
                })
            }) { Text("저장") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

// ------------------------------------------------------------------ 거래 고치기 / 직접 추가

@Composable
private fun TxnEditDialog(book: ClubBook, t: ClubTxn, onDismiss: () -> Unit, onDelete: () -> Unit, onSave: (ClubTxn) -> Unit) {
    var label by remember { mutableStateOf(t.label) }
    var note by remember { mutableStateOf(t.note) }
    var cat by remember { mutableStateOf(t.category) }
    var askDelete by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Nabi.Cream,
        title = { Text("${if (t.income) "+" else "-"}${ClubReport.won(t.amount)}원 · ${Fmt.dayLabel(t.day)}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${t.counterpart} ${t.memo}".trim().ifBlank { "(이름·메모 없음)" }, fontSize = 12.sp, color = Nabi.BrownSoft)
                OutlinedTextField(label, { label = it.take(50) }, label = { Text("성명 및 내역") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it.take(20) }, label = { Text("비고 (예: 신입)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    ClubCategory.forDirection(t.income).forEach { c ->
                        FilterChip(cat == c, { cat = c }, label = { Text(c.label, fontSize = 11.sp) }, colors = nabiChipColors())
                    }
                }
                if (t.source == "manual") Text("직접 추가한 거래", fontSize = 11.sp, color = Nabi.BrownSoft)
                TextButton(onClick = { askDelete = true }) { Text("이 거래 지우기", color = Nabi.Red) }
                if (askDelete) {
                    Text("정말 지울까냥? 결산 잔액이 바뀌어요.", fontSize = 12.sp, color = Nabi.Red)
                    TextButton(onClick = onDelete) { Text("네, 지우기", color = Nabi.Red, fontWeight = FontWeight.Bold) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(t.copy(label = label.trim(), note = note.trim(), category = cat,
                    status = if (cat != null) TxnStatus.DONE else t.status, suggestion = if (cat != null) "" else t.suggestion))
            }) { Text("저장") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

@Composable
private fun ManualTxnDialog(book: ClubBook, from: UnreadNotice?, onDismiss: () -> Unit, onSave: (ClubTxn) -> Unit) {
    val today = LocalDate.now().toEpochDay()
    var income by remember { mutableStateOf(true) }
    var day by remember { mutableLongStateOf(from?.let { LocalDate.ofInstant(java.time.Instant.ofEpochMilli(it.at), java.time.ZoneId.systemDefault()).toEpochDay() } ?: today) }
    var amount by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var memo by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Nabi.Cream,
        title = { Text(if (from != null) "알림 직접 입력" else "빠진 거래 추가") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (from != null) Text(from.text, fontSize = 11.sp, color = Nabi.BrownSoft)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(income, { income = true }, label = { Text("입금") }, colors = nabiChipColors())
                    FilterChip(!income, { income = false }, label = { Text("출금") }, colors = nabiChipColors())
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { day -= 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "전날") }
                    Text(Fmt.dayLabel(day), Modifier.weight(1f), textAlign = TextAlign.Center, color = Nabi.Brown)
                    IconButton(onClick = { day += 1 }, enabled = day < today) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "다음날") }
                }
                OutlinedTextField(amount, { v -> amount = v.filter { it.isDigit() }.take(10) }, label = { Text("금액") }, suffix = { Text("원") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(name, { name = it.take(20) }, label = { Text(if (income) "보낸 사람" else "받는 곳") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(memo, { memo = it.take(30) }, label = { Text("메모 (예: 12월회비) · 선택") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("저장하면 자동 분류하고, 모르면 질문함으로 가요", fontSize = 11.sp, color = Nabi.BrownSoft)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val d = LocalDate.ofEpochDay(day)
                    val at = d.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                    onSave(ClubCapture.manual(book, income, amount.toLong(), name.trim(), memo.trim(), d, at))
                },
                enabled = (amount.toLongOrNull() ?: 0) > 0,
            ) { Text("추가") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
