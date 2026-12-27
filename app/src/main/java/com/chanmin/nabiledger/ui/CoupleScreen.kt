package com.chanmin.nabiledger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chanmin.nabiledger.cloud.Cloud
import com.chanmin.nabiledger.couple.CoupleEntry
import com.chanmin.nabiledger.couple.CoupleInfo
import com.chanmin.nabiledger.couple.CoupleRepo
import com.chanmin.nabiledger.couple.CoupleSchedule
import com.chanmin.nabiledger.couple.CoupleStats
import com.chanmin.nabiledger.couple.Meal
import com.chanmin.nabiledger.couple.MealStatus
import com.chanmin.nabiledger.couple.MealStatusCalc
import com.chanmin.nabiledger.couple.hm
import com.chanmin.nabiledger.logic.Fmt
import com.chanmin.nabiledger.notify.Notifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@Composable
fun CoupleScreen(padding: PaddingValues) {
    if (!Cloud.available()) {
        CoupleNote(padding, "🔧 커플 가계부는 Firebase 연결이 필요하다냥.")
        return
    }
    val profile by Cloud.profile.collectAsState()
    if (profile == null) {
        ProfileSetup(padding, forCouple = true)
        return
    }
    LaunchedEffect(Unit) { CoupleRepo.start() }
    val couple by CoupleRepo.couple.collectAsState()
    val loaded by CoupleRepo.loaded.collectAsState()
    val c = couple
    when {
        c != null -> CoupleHome(padding, c)
        !loaded -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Nabi.Orange)
        }
        else -> PairingScreen(padding, profile!!.code)
    }
}

@Composable
private fun CoupleNote(padding: PaddingValues, text: String) {
    Column(
        Modifier.fillMaxSize().padding(padding).padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CoupleCatFull(partner = false, angry = false, width = 200.dp)
        Spacer(Modifier.height(12.dp))
        Text(text, textAlign = TextAlign.Center, color = Nabi.Brown)
    }
}

// ---------------------------------------------------------------- 연결 전

@Composable
private fun PairingScreen(padding: PaddingValues, myCode: String) {
    val scope = rememberCoroutineScope()
    val waiting by CoupleRepo.waitingFor.collectAsState()
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, padding.calculateTopPadding() + 4.dp, 16.dp, padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CoupleCat(partner = false, angry = false, size = 76.dp)
                    Icon(Icons.Filled.Favorite, null, tint = Nabi.PinkDeep, modifier = Modifier.padding(horizontal = 6.dp))
                    CoupleCat(partner = true, angry = false, size = 76.dp)
                }
                Spacer(Modifier.height(10.dp))
                Text("둘이 하나의 가계부를 써요", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Nabi.Brown)
                Text(
                    "끼니를 안 적으면 마감 시간에 둘 다 폰이 잠겨요\n평일은 저녁, 주말은 점심·저녁",
                    fontSize = 12.sp, color = Nabi.BrownSoft, textAlign = TextAlign.Center
                )
            }
        }
        item {
            WhiteCard {
                Text("내 코드", fontSize = 12.sp, color = Nabi.BrownSoft)
                Text(myCode, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Nabi.OrangeDeep, letterSpacing = 3.sp)
                Text("짝꿍에게 이 코드를 알려주세요 (친구 탭 코드와 같아요)", fontSize = 12.sp, color = Nabi.BrownSoft)
            }
        }
        item {
            WhiteCard {
                Text("짝꿍 코드 입력", fontWeight = FontWeight.Bold, color = Nabi.Brown)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { v -> code = v.filter { it.isLetterOrDigit() }.take(8).uppercase() },
                    label = { Text("짝꿍 코드 8자리") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        busy = true; msg = null
                        scope.launch {
                            msg = try { CoupleRepo.requestPair(code) } catch (e: Exception) { "⚠️ " + friendlyCloudError(e) }
                            busy = false
                        }
                    },
                    enabled = code.length == 8 && !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = Nabi.OrangeDeep),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (busy) "연결 중…" else "연결하기") }
                msg?.let { Spacer(Modifier.height(6.dp)); Text(it, fontSize = 12.sp, color = Nabi.Brown) }
                if (waiting != null && msg == null) {
                    Spacer(Modifier.height(6.dp))
                    Text("⏳ 요청을 보냈어요. 짝꿍도 내 코드를 입력하면 바로 연결돼요", fontSize = 12.sp, color = Nabi.OrangeDeep)
                }
                Spacer(Modifier.height(6.dp))
                Text("둘 다 서로의 코드를 입력해야 연결돼요. 한쪽만으로는 연결되지 않아요.", fontSize = 11.sp, color = Nabi.BrownSoft)
            }
        }
    }
}

// ---------------------------------------------------------------- 연결 후

@Composable
private fun CoupleHome(padding: PaddingValues, info: CoupleInfo) {
    var showSettings by remember { mutableStateOf(false) }
    if (showSettings) {
        BackHandler { showSettings = false }
        CoupleSettingsScreen(padding, info, onBack = { showSettings = false })
        return
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val entries by CoupleRepo.entries.collectAsState()
    val meals by CoupleRepo.meals.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); now = System.currentTimeMillis() } }
    val zone = ZoneId.systemDefault()
    val today = CoupleSchedule.dayOf(now, zone)
    val s = info.settings

    var month by remember { mutableStateOf(YearMonth.now()) }
    var selectedDay by remember { mutableLongStateOf(today) }
    var adding by remember { mutableStateOf<Meal?>(null) }
    var addingGeneral by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CoupleEntry?>(null) }

    val statuses = Meal.entries.associateWith { m ->
        MealStatusCalc.status(now, zone, s, m, CoupleRepo.unlocked(meals[CoupleRepo.mealKey(today, m)], info))
    }
    val angry = MealStatusCalc.angry(statuses.values)
    val anyLocked = statuses.values.any { it == MealStatus.LOCKED }
    // 화면이 '잠겨 있어요'인데 잠금창이 없으면 띄운다 (마감을 이미 지난 시간으로 바꾼 경우 등)
    LaunchedEffect(anyLocked, now) {
        if (anyLocked && com.chanmin.nabiledger.couple.LockService.activeKey == null &&
            android.provider.Settings.canDrawOverlays(ctx)
        ) {
            com.chanmin.nabiledger.couple.CoupleAlarms.checkNow(ctx)
        }
    }
    val deliveries = CoupleStats.deliveriesThisWeek(entries, today)

    val save: (Long, Long, String, String, Meal?, Boolean, String) -> Unit = { day, amount, cat, memo, meal, delivery, payer ->
        val over = delivery && !s.unlimitedDelivery && deliveries.size >= s.deliveryLimit
        CoupleRepo.addEntry(info, day, amount, cat, memo, meal, delivery, payer)
        if (over) {
            Notifier.post(
                ctx, Notifier.CH_COUPLE, Notifier.ID_COUPLE_REMIND,
                "😾 이번 주 배달 ${deliveries.size + 1}번째다냥!",
                "약속은 주 ${s.deliveryLimit}회였어요. ${info.partnerName}에게도 기록이 보여요"
            )
        }
        adding = null; addingGeneral = false
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp, padding.calculateTopPadding() + 4.dp, 16.dp, padding.calculateBottomPadding() + 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { CoupleHeader(info, angry) { showSettings = true } }
            item { CountdownCard(info, today, now, zone, statuses, angry) }
            if (anyLocked) item { LockHelpCard(now) }
            item {
                TodayMealsCard(info, today, now, zone, statuses, entries) { adding = it }
            }
            item { BudgetCard(info, entries, today) }
            item { DeliveryCard(info, deliveries) }
            item { WeeklyBarsCard(entries, today) }
            item {
                CoupleCalendarCard(entries, month, today, selectedDay,
                    onMonth = { month = it; selectedDay = if (it == YearMonth.now()) today else it.atDay(1).toEpochDay() },
                    onSelect = { selectedDay = it })
            }
            val dayEntries = entries.filter { it.day == selectedDay }
            item {
                SectionTitle(Fmt.dayLabel(selectedDay) + " 내역", "합계 " + Fmt.won(dayEntries.sumOf { it.amount }))
            }
            if (dayEntries.isEmpty()) {
                item { EmptyNote(if (selectedDay > today) "아직 오지 않은 날이다냥 🌙" else "이 날은 함께 쓴 기록이 없다냥") }
            } else {
                items(dayEntries, key = { it.id }) { e -> CoupleEntryRow(info, e) { editing = e } }
            }
            item { PersonSpendCard(info, entries, month) }
        }
        FloatingActionButton(
            onClick = { addingGeneral = true },
            containerColor = Nabi.Orange, contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = padding.calculateBottomPadding() + 16.dp),
        ) { Icon(Icons.Filled.Add, contentDescription = "함께 쓴 돈 적기") }
    }

    if (adding != null || addingGeneral) {
        CoupleEntryDialog(
            info = info, initialDay = if (addingGeneral) selectedDay else today, presetMeal = adding,
            editing = null, deliveriesThisWeek = deliveries.size,
            onDismiss = { adding = null; addingGeneral = false }, onSave = save,
        )
    }
    editing?.let { e ->
        CoupleEntryDialog(
            info = info, initialDay = e.day, presetMeal = Meal.of(e.meal), editing = e, deliveriesThisWeek = deliveries.size,
            onDismiss = { editing = null },
            onSave = { day, amount, cat, memo, _, delivery, payer ->
                CoupleRepo.updateEntry(info, e.copy(day = day, amount = amount, category = cat, memo = memo, delivery = delivery, payer = payer))
                editing = null
            },
            onDelete = { CoupleRepo.deleteEntry(info, e); editing = null },
        )
    }
}

@Composable
private fun CoupleHeader(info: CoupleInfo, angry: Boolean, onSettings: () -> Unit) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color.Transparent)) {
        Row(
            Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Nabi.Peach, Color(0xFFFDE2E7)))).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoupleCat(partner = false, angry = angry, size = 58.dp)
            Icon(Icons.Filled.Favorite, null, tint = Nabi.PinkDeep, modifier = Modifier.size(18.dp).offset(x = 0.dp))
            CoupleCat(partner = true, angry = angry, size = 58.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("${info.myName} & ${info.partnerName}", fontWeight = FontWeight.Bold, color = Nabi.Brown, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (angry) "나비들이 화났다냥! 끼니 적어줘" else "같은 가계부를 함께 쓰는 중", fontSize = 12.sp,
                    color = if (angry) Nabi.Red else Nabi.BrownSoft)
            }
            IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, "커플 설정", tint = Nabi.BrownSoft) }
        }
    }
}

@Composable
private fun CountdownCard(info: CoupleInfo, today: Long, now: Long, zone: ZoneId, statuses: Map<Meal, MealStatus>, angry: Boolean) {
    val locks = CoupleSchedule.lockMeals(today, info.settings)
    val locked = locks.firstOrNull { statuses[it.first] == MealStatus.LOCKED }
    val next = locks.firstOrNull { statuses[it.first] != MealStatus.DONE && statuses[it.first] != MealStatus.LOCKED }
    val (top, big, sub) = when {
        locks.isEmpty() -> Triple("오늘은", "잠금 없는 날", "편하게 적어도 돼요")
        locked != null -> Triple("${locked.first.label} 기록 마감이 지났어요", "잠겨 있어요", "${locked.first.label}을 적으면 바로 풀려요")
        next != null -> {
            val left = (CoupleSchedule.at(today, next.second.deadlineMin, zone) - now).coerceAtLeast(0) / 60_000
            val txt = if (left >= 60) "${left / 60}시간 ${left % 60}분" else "${left}분"
            Triple("${next.first.label} 기록 마감까지", txt, "${hm(next.second.deadlineMin)} 잠금 · " +
                if (info.settings.unlockEither) "둘 중 한 명만 적어도 안 잠겨요" else "각자 적어야 안 잠겨요")
        }
        else -> Triple("오늘 잠금 끝!", "다 적었다냥", "${info.partnerName}랑 같이 잘했어요 ♡")
    }
    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Nabi.Ink)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (angry || locked != null) {
                CoupleCat(partner = false, angry = true, size = 50.dp)
            } else {
                Box(Modifier.size(50.dp).clip(CircleShape).background(Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Lock, null, tint = Color(0xFFFFC98F))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(top, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFC98F))
                Text(big, fontSize = 24.sp, fontWeight = FontWeight.Black, color = if (locked != null) Color(0xFFFF9C8F) else Color.White)
                Text(sub, fontSize = 11.sp, color = Color(0xFFCDBBA8))
            }
        }
    }
}

@Composable
private fun TodayMealsCard(
    info: CoupleInfo, today: Long, now: Long, zone: ZoneId,
    statuses: Map<Meal, MealStatus>, entries: List<CoupleEntry>, onAdd: (Meal) -> Unit,
) {
    val dowLabel = com.chanmin.nabiledger.couple.DOW_LABELS[CoupleSchedule.dowIndex(today)]
    WhiteCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("오늘의 식사", fontWeight = FontWeight.Bold, color = Nabi.Brown, modifier = Modifier.weight(1f))
            Text(Fmt.dayLabel(today), fontSize = 12.sp, color = Nabi.BrownSoft)
        }
        Meal.entries.forEach { m ->
            val st = statuses[m] ?: MealStatus.NO_LOCK
            val rule = info.settings.rule(today, m)
            val recs = entries.filter { it.day == today && it.meal == m.key }
            val bad = st == MealStatus.WARN || st == MealStatus.LOCKED
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(if (bad) Nabi.Alarm else if (st == MealStatus.DONE) Nabi.MintBg else Nabi.Cream)
                    .then(if (bad) Modifier.border(1.5.dp, Nabi.Red, RoundedCornerShape(16.dp)) else Modifier)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (recs.isNotEmpty()) AuthorCat(info, recs.first().author, 36.dp)
                else CoupleCat(partner = false, angry = bad, size = 36.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    val title = if (recs.isNotEmpty()) "${m.label} · ${recs.joinToString(", ") { it.memo.ifBlank { "기록" } }}"
                    else "${m.label} · 아직 안 적었어요"
                    Text(title, fontWeight = FontWeight.Bold, color = if (bad) Color(0xFFC65555) else Nabi.Ink,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when (st) {
                            MealStatus.DONE -> recs.firstOrNull()?.let { "${info.nameOf(it.author)}이(가) 적음 · ${Fmt.won(recs.sumOf { r -> r.amount })}" }
                                ?: "다른 사람이 적었어요"
                            MealStatus.NO_LOCK -> "오늘은 잠금 없음"
                            MealStatus.NOT_YET -> "${hm(rule.openMin)}부터 적을 수 있어요 · ${hm(rule.deadlineMin)} 잠금"
                            MealStatus.OPEN -> "${hm(rule.deadlineMin)}에 둘 다 잠겨요"
                            MealStatus.WARN -> "곧 ${hm(rule.deadlineMin)}! 안 적으면 둘 다 잠겨요"
                            MealStatus.LOCKED -> "지금 잠겨 있어요 · 적으면 풀려요"
                        },
                        fontSize = 11.sp, color = if (bad) Color(0xFFC65555) else Nabi.BrownSoft
                    )
                }
                Button(
                    onClick = { onAdd(m) },
                    colors = ButtonDefaults.buttonColors(containerColor = if (st == MealStatus.DONE) Nabi.MintDeep else Nabi.OrangeDeep),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                ) { Text(if (st == MealStatus.DONE) "추가" else "적기", fontSize = 13.sp) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("이번 주 잠금 일정", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nabi.Brown)
        Spacer(Modifier.height(6.dp))
        val ws = CoupleStats.weekStart(today)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("월", "화", "수", "목", "금", "토", "일").forEachIndexed { i, d ->
                val day = ws + i
                val ms = CoupleSchedule.lockMeals(day, info.settings).map { it.first }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (i >= 5) Nabi.Peach else Color(0xFFFFFBF5))
                        .then(if (day == today) Modifier.border(2.dp, Nabi.OrangeDeep, RoundedCornerShape(12.dp)) else Modifier)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(d, fontSize = 11.sp, fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal,
                        color = if (i == 6) Nabi.Red else if (i == 5) Nabi.OrangeDeep else Nabi.Brown)
                    Text(
                        ((if (Meal.BREAKFAST in ms) "아" else "") + (if (Meal.LUNCH in ms) "점" else "") +
                            (if (Meal.DINNER in ms) "저" else "")).ifEmpty { "-" },
                        fontSize = 10.sp, color = Nabi.OrangeDeep, fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("아·점·저 = 그날 잠기는 끼니 · 설정에서 요일별로 바꿀 수 있어요", fontSize = 11.sp, color = Nabi.BrownSoft)
    }
}

@Composable
private fun BudgetCard(info: CoupleInfo, entries: List<CoupleEntry>, today: Long) {
    val ym = YearMonth.now()
    val range = CoupleStats.monthRange(ym)
    val used = CoupleStats.spentIn(entries, range)
    val budget = info.settings.budget
    val left = budget - used
    val daysLeft = (range.last - today + 1).coerceAtLeast(1)
    val colors = mapOf("식사" to Nabi.Orange, "배달" to Nabi.PinkDeep, "카페" to Color(0xFFC9A27E), "데이트·기타" to Nabi.Mint)
    val buckets = CoupleStats.buckets(entries, range)
    WhiteCard {
        Row {
            Text("${ym.monthValue}월 공동 예산", fontWeight = FontWeight.Bold, color = Nabi.Brown, modifier = Modifier.weight(1f))
            Text(Fmt.won(budget), fontSize = 12.sp, color = Nabi.BrownSoft)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(Fmt.won(used), fontSize = 26.sp, fontWeight = FontWeight.Black, color = if (left < 0) Nabi.Red else Nabi.Brown)
            Text("  썼어요 · ${if (budget > 0) used * 100 / budget else 0}%", fontSize = 12.sp, color = Nabi.BrownSoft,
                modifier = Modifier.padding(bottom = 5.dp))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(Nabi.CreamDeep)) {
            val total = maxOf(budget, used).toFloat().coerceAtLeast(1f)
            buckets.forEach { (k, v) ->
                if (v > 0) Box(Modifier.weight(v / total).fillMaxSize().background(colors[k] ?: Nabi.Orange))
            }
            val rest = (total - used) / total
            if (rest > 0f) Spacer(Modifier.weight(rest))
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            buckets.forEach { (k, v) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(colors[k] ?: Nabi.Orange))
                    Text(" $k ${Fmt.shortWon(v)}", fontSize = 11.sp, color = Nabi.BrownSoft)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("남은 돈", (if (left < 0) "-" else "") + Fmt.won(kotlin.math.abs(left)), Modifier.weight(1f),
                accent = if (left < 0) Nabi.Red else Nabi.MintDeep)
            StatTile("남은 ${daysLeft}일 하루 권장", Fmt.won((left.coerceAtLeast(0) / daysLeft) / 100 * 100), Modifier.weight(1f))
        }
    }
}

@Composable
private fun DeliveryCard(info: CoupleInfo, deliveries: List<CoupleEntry>) {
    val unlimited = info.settings.unlimitedDelivery
    val limit = if (unlimited) deliveries.size else info.settings.deliveryLimit
    val over = !unlimited && deliveries.size > limit
    WhiteCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🛵 이번 주 배달", fontWeight = FontWeight.Bold, color = Nabi.Brown, modifier = Modifier.weight(1f))
            Text("${deliveries.size}", fontSize = 18.sp, fontWeight = FontWeight.Black, color = if (over) Nabi.Red else Color(0xFFC8607A))
            Text(if (unlimited) "회 · 제한 없음" else " / ${limit}회", fontSize = 12.sp, color = Nabi.BrownSoft)
        }
        Spacer(Modifier.height(10.dp))
        val days = listOf("월", "화", "수", "목", "금", "토", "일")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in 0 until maxOf(limit, deliveries.size)) {
                val d = deliveries.getOrNull(i)
                val exceeded = i >= limit
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                        .background(if (d == null) Color.White else if (exceeded) Nabi.Alarm else Color(0xFFFDE2E7))
                        .border(if (d == null) 2.dp else 0.dp, if (d == null) Color(0xFFEBC3CD) else Color.Transparent, RoundedCornerShape(16.dp))
                        .padding(10.dp)
                ) {
                    if (d != null) {
                        val dow = days[LocalDate.ofEpochDay(d.day).dayOfWeek.value - 1]
                        Text("✓ $dow · ${d.memo.ifBlank { "배달" }}", fontWeight = FontWeight.Bold, fontSize = 13.sp,
                            color = if (exceeded) Nabi.Red else Color(0xFFA84E66), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${Fmt.won(d.amount)} · ${info.nameOf(d.author)}", fontSize = 11.sp, color = Nabi.BrownSoft)
                    } else {
                        Text("${limit - deliveries.size}번 남았어요", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFC8607A))
                        Text("일요일 밤 초기화", fontSize = 11.sp, color = Nabi.BrownSoft)
                    }
                }
                if (i >= 3) break
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            when {
                unlimited -> "배달 횟수 제한 없음 · 설정에서 바꿀 수 있어요"
                over -> "약속한 주 ${limit}회를 넘었다냥 😾"
                else -> "주 ${limit}회를 넘으면 나비가 경고해요"
            },
            fontSize = 11.sp, color = if (over) Nabi.Red else Nabi.BrownSoft
        )
    }
}

@Composable
private fun WeeklyBarsCard(entries: List<CoupleEntry>, today: Long) {
    val weeks = CoupleStats.weeksOfMonth(entries, YearMonth.now(), today)
    val max = (weeks.maxOfOrNull { it.total } ?: 0L).coerceAtLeast(1L)
    val (thisWeek, lastSame) = CoupleStats.weekCompare(entries, today)
    WhiteCard {
        Row {
            Text("주별 쓴 금액", fontWeight = FontWeight.Bold, color = Nabi.Brown, modifier = Modifier.weight(1f))
            Text("월~일 기준", fontSize = 12.sp, color = Nabi.BrownSoft)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            weeks.forEach { w ->
                val top = w.total == max && w.total > 0
                val s = LocalDate.ofEpochDay(w.start); val e = LocalDate.ofEpochDay(w.end)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (top) Text("🔥최고", fontSize = 10.sp, color = Nabi.Red, fontWeight = FontWeight.Bold)
                    Text(Fmt.shortWon(w.total), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (top) Nabi.Red else Nabi.Brown)
                    Spacer(Modifier.height(3.dp))
                    Box(
                        Modifier.width(34.dp).height((8 + 80f * w.total / max).dp)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                            .background(if (top) Nabi.Red else if (w.current) Nabi.Orange else Color(0xFFE8CFAF))
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(if (w.current) "이번 주" else "${s.monthValue}/${s.dayOfMonth}~${e.dayOfMonth}",
                        fontSize = 10.sp, color = if (w.current) Nabi.Brown else Nabi.BrownSoft,
                        fontWeight = if (w.current) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        val diff = thisWeek - lastSame
        Text(
            when {
                lastSame == 0L && thisWeek == 0L -> "이번 주는 아직 0원이다냥"
                lastSame == 0L -> "지난주 같은 기간 기록이 없어서 비교는 다음 주부터다냥"
                diff > 0 -> "지난주 같은 요일까지보다 ${Fmt.won(diff)} 더 썼다냥"
                diff < 0 -> "지난주 같은 요일까지보다 ${Fmt.won(-diff)} 덜 썼다냥 ♡"
                else -> "지난주랑 똑같이 썼다냥"
            },
            fontSize = 12.sp, color = Color(0xFFA35F22),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nabi.Warn).padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun CoupleCalendarCard(
    entries: List<CoupleEntry>, month: YearMonth, today: Long, selected: Long,
    onMonth: (YearMonth) -> Unit, onSelect: (Long) -> Unit,
) {
    val range = CoupleStats.monthRange(month)
    val daily = CoupleStats.dailyTotals(entries, range)
    val top = CoupleStats.topDays(entries, range).map { it.first }
    val max = (daily.values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    WhiteCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onMonth(month.minusMonths(1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "이전 달") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("많이 쓴 날 · ${month.year}년 ${month.monthValue}월", fontWeight = FontWeight.Bold, color = Nabi.Brown)
                Text("날짜를 누르면 그날 내역이 보여요", fontSize = 11.sp, color = Nabi.BrownSoft)
            }
            IconButton(onClick = { onMonth(month.plusMonths(1)) }, enabled = month < YearMonth.now()) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "다음 달")
            }
        }
        Spacer(Modifier.height(6.dp))
        val offset = month.atDay(1).dayOfWeek.value % 7
        val len = month.lengthOfMonth()
        Row {
            listOf("일", "월", "화", "수", "목", "금", "토").forEachIndexed { i, w ->
                Text(w, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp,
                    color = if (i == 0) Nabi.Red else if (i == 6) Nabi.OrangeDeep else Nabi.BrownSoft)
            }
        }
        for (r in 0 until (offset + len + 6) / 7) {
            Row {
                for (c in 0 until 7) {
                    val dn = r * 7 + c - offset + 1
                    if (dn !in 1..len) { Spacer(Modifier.weight(1f).aspectRatio(0.85f)); continue }
                    val d = month.atDay(dn).toEpochDay()
                    val amt = daily[d] ?: 0L
                    val rank = top.indexOf(d).takeIf { it >= 0 && amt > 0 }?.plus(1)
                    val bg = when {
                        rank != null -> Nabi.Red
                        amt > 0 -> Nabi.Orange.copy(alpha = 0.22f + 0.5f * amt / max)
                        d <= today -> Nabi.CreamDeep
                        else -> Color.Transparent
                    }
                    Box(Modifier.weight(1f).aspectRatio(0.85f).padding(2.dp)) {
                        Column(
                            Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(bg)
                                .then(if (d == selected) Modifier.border(2.dp, Nabi.Ink, RoundedCornerShape(10.dp)) else Modifier)
                                .clickable { onSelect(d) },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                        ) {
                            Text("$dn", fontSize = 12.sp, fontWeight = if (rank != null || d == today) FontWeight.Bold else FontWeight.Normal,
                                color = if (rank != null) Color.White else if (d > today) Nabi.BrownSoft.copy(alpha = 0.5f) else Nabi.Ink)
                            Text(if (amt > 0) Fmt.shortWon(amt) else " ", fontSize = 8.5.sp,
                                color = if (rank != null) Color.White else Nabi.Brown, maxLines = 1)
                        }
                        if (rank != null) {
                            Text("${rank}위", fontSize = 8.sp, color = Color.White, fontWeight = FontWeight.Black,
                                modifier = Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-4).dp)
                                    .clip(RoundedCornerShape(6.dp)).background(Nabi.Ink).padding(horizontal = 3.dp))
                        }
                    }
                }
            }
        }
        if (top.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            CoupleStats.topDays(entries, range).forEachIndexed { i, (d, amt) ->
                Row(
                    Modifier.fillMaxWidth().clickable { onSelect(d) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${i + 1}위", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        color = if (i == 0) Color.White else Nabi.Red,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (i == 0) Nabi.Red else Nabi.Alarm)
                            .padding(horizontal = 8.dp, vertical = 2.dp))
                    Text("  " + Fmt.dayLabel(d), fontSize = 13.sp, color = Nabi.Ink, modifier = Modifier.weight(1f))
                    Text(Fmt.won(amt), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nabi.Brown)
                }
            }
        }
    }
}

@Composable
private fun CoupleEntryRow(info: CoupleInfo, e: CoupleEntry, onClick: () -> Unit) {
    Card(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            AuthorCat(info, e.author, 40.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Meal.of(e.meal)?.label ?: e.category, fontWeight = FontWeight.Bold, color = Nabi.Ink)
                    if (e.delivery) {
                        Text(" 🛵배달", fontSize = 11.sp, color = Color(0xFFC8607A), fontWeight = FontWeight.Bold)
                    }
                }
                Text(
                    listOf(e.memo.ifBlank { null }, "${payerLabel(info, e.payer)} 냄", "${info.nameOf(e.author)} 적음")
                        .filterNotNull().joinToString(" · "),
                    fontSize = 11.sp, color = Nabi.BrownSoft, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Text("-" + Fmt.won(e.amount), fontWeight = FontWeight.Bold, color = Nabi.Brown)
        }
    }
}

/** 맨 아래: 이번 달(달력에서 고른 달) 누가 얼마나 냈는지 */
@Composable
private fun PersonSpendCard(info: CoupleInfo, entries: List<CoupleEntry>, month: YearMonth) {
    val r = CoupleStats.byPerson(entries, CoupleStats.monthRange(month), info.me, info.partner)
    val meColor = Nabi.Orange
    val partnerColor = Nabi.PinkDeep
    WhiteCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("👫 ${month.monthValue}월 누가 얼마나 냈냥", fontWeight = FontWeight.Bold, color = Nabi.Brown, modifier = Modifier.weight(1f))
            Text("합계 " + Fmt.won(r.total), fontSize = 12.sp, color = Nabi.BrownSoft)
        }
        if (r.total == 0L) {
            Spacer(Modifier.height(6.dp))
            Text("이 달은 아직 함께 쓴 기록이 없다냥", fontSize = 12.sp, color = Nabi.BrownSoft)
            return@WhiteCard
        }
        Spacer(Modifier.height(10.dp))
        // 부담 비율 막대 (반반은 절반씩 포함)
        Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(Nabi.CreamDeep)) {
            if (r.myShare > 0) Box(Modifier.weight(r.myShare.toFloat()).fillMaxSize().background(meColor))
            if (r.partnerShare > 0) Box(Modifier.weight(r.partnerShare.toFloat()).fillMaxSize().background(partnerColor))
        }
        Spacer(Modifier.height(10.dp))
        @Composable
        fun PersonRow(uid: String, name: String, share: Long, alone: Long, count: Int, color: Color) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                AuthorCat(info, uid, 34.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(color))
                        Text(" $name", fontWeight = FontWeight.Bold, color = Nabi.Ink)
                        Text("  ${share * 100 / r.total}%", fontSize = 11.sp, color = Nabi.BrownSoft)
                    }
                    Text(
                        "혼자 낸 돈 ${Fmt.won(alone)} (${count}건)" + if (r.half > 0) " + 반반 몫" else "",
                        fontSize = 11.sp, color = Nabi.BrownSoft, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(Fmt.won(share), fontWeight = FontWeight.Black, color = Nabi.Brown)
            }
        }
        PersonRow(info.me, info.myName, r.myShare, r.mine, r.mineCount, meColor)
        PersonRow(info.partner, info.partnerName, r.partnerShare, r.partners, r.partnerCount, partnerColor)
        if (r.half > 0) {
            Text("반반으로 낸 ${Fmt.won(r.half)} (${r.halfCount}건)은 절반씩 나눠 더했어요", fontSize = 11.sp, color = Nabi.BrownSoft)
        }
        Spacer(Modifier.height(8.dp))
        val settle = r.settleToPartner
        Text(
            when {
                kotlin.math.abs(settle) < 100 -> "딱 반반이다냥 ⚖️"
                settle > 0 -> "똑같이 나누려면 ${info.myName} → ${info.partnerName} ${Fmt.won(settle)} 보내면 돼요"
                else -> "똑같이 나누려면 ${info.partnerName} → ${info.myName} ${Fmt.won(-settle)} 보내면 돼요"
            },
            fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nabi.MintDeep,
        )
    }
}

/** 잠겨야 하는데 잠금창이 안 보일 때: 이유와 해결 버튼 */
@Composable
private fun LockHelpCard(now: Long) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val canOverlay = remember(now) { android.provider.Settings.canDrawOverlays(ctx) }
    val status = remember(now) { com.chanmin.nabiledger.couple.CoupleLocal.lockStatus(ctx) }
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Nabi.Warn)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            if (!canOverlay) {
                Text("⚠️ 잠금 화면을 띄울 권한이 없어요", fontWeight = FontWeight.Bold, color = Color(0xFFA35F22))
                Text("'다른 앱 위에 표시'를 허용해야 폰이 잠겨요. 짝꿍 폰도 각자 허용해야 해요.", fontSize = 12.sp, color = Color(0xFF8C5A2E))
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        ctx.startActivity(
                            android.content.Intent(
                                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                android.net.Uri.parse("package:" + ctx.packageName)
                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Nabi.OrangeDeep),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("권한 허용하러 가기") }
            } else {
                Text("잠금 화면이 안 보이면 눌러주세요", fontWeight = FontWeight.Bold, color = Color(0xFFA35F22))
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { com.chanmin.nabiledger.couple.CoupleAlarms.checkNow(ctx) },
                    colors = ButtonDefaults.buttonColors(containerColor = Nabi.OrangeDeep),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("지금 잠금 화면 띄우기") }
            }
            status?.let {
                Spacer(Modifier.height(6.dp))
                Text("최근 잠금 기록: $it", fontSize = 11.sp, color = Color(0xFF8C5A2E))
            }
        }
    }
}
