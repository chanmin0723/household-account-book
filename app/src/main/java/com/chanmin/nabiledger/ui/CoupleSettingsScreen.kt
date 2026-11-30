package com.chanmin.nabiledger.ui

import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.chanmin.nabiledger.couple.CoupleInfo
import com.chanmin.nabiledger.couple.CoupleRepo
import com.chanmin.nabiledger.couple.CoupleSettings
import com.chanmin.nabiledger.couple.MealRule
import com.chanmin.nabiledger.couple.hm
import com.chanmin.nabiledger.logic.Fmt
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CoupleSettingsScreen(padding: PaddingValues, info: CoupleInfo, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = info.settings
    fun set(f: (CoupleSettings) -> CoupleSettings) = CoupleRepo.updateSettings(f(s))
    var confirmUnpair by remember { mutableStateOf(false) }
    var editBudget by remember { mutableStateOf(false) }

    // 권한 화면에서 돌아오면 다시 확인
    var tick by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    val canOverlay = remember(tick) { Settings.canDrawOverlays(ctx) }
    val canExact = remember(tick) {
        Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    var dow by remember { mutableIntStateOf(com.chanmin.nabiledger.couple.CoupleSchedule.dowIndex(java.time.LocalDate.now().toEpochDay())) }

    /** 시간 고르기. 시작이 마감보다 늦어지지 않게 맞춰 줌 */
    fun pickTime(rule: MealRule, deadline: Boolean, apply: (MealRule) -> Unit) {
        val cur = if (deadline) rule.deadlineMin else rule.openMin
        TimePickerDialog(ctx, { _, h, m ->
            val v = h * 60 + m
            apply(
                if (deadline) rule.copy(deadlineMin = v, openMin = if (rule.openMin >= v) (v - 60).coerceAtLeast(0) else rule.openMin)
                else rule.copy(openMin = if (v >= rule.deadlineMin) (rule.deadlineMin - 1).coerceAtLeast(0) else v)
            )
        }, cur / 60, cur % 60, false).show()
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, padding.calculateTopPadding() + 4.dp, 16.dp, padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로", tint = Nabi.Brown) }
                Text("커플 가계부 설정", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Nabi.Brown)
            }
        }
        item {
            WhiteCard {
                Text("짝꿍 연결", fontWeight = FontWeight.Bold, color = Nabi.Brown)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CoupleCat(partner = false, angry = false, size = 60.dp)
                        Text("${info.myName} (나)", fontSize = 12.sp, color = Nabi.BrownSoft)
                    }
                    Text(" - - ", color = Nabi.PinkDeep)
                    Icon(Icons.Filled.Favorite, null, tint = Nabi.PinkDeep)
                    Text(" - - ", color = Nabi.PinkDeep)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CoupleCat(partner = true, angry = false, size = 60.dp)
                        Text(info.partnerName, fontSize = 12.sp, color = Nabi.BrownSoft)
                    }
                }
                Spacer(Modifier.height(8.dp))
                val since = if (info.since > 0) SimpleDateFormat("M월 d일", Locale.KOREA).format(Date(info.since)) + "부터 " else ""
                Text(
                    "${since}같은 가계부를 쓰고 있어요",
                    fontSize = 12.sp, color = Nabi.MintDeep, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .padding(vertical = 4.dp)
                )
                OutlinedButton(onClick = { confirmUnpair = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("연결 끊기", color = Nabi.BrownSoft)
                }
                Text("한쪽이 끊으면 둘 다 연결과 잠금이 바로 꺼져요.", fontSize = 11.sp, color = Nabi.BrownSoft)
            }
        }
        item {
            WhiteCard {
                Text("요일별 끼니 잠금", fontWeight = FontWeight.Bold, color = Nabi.Brown)
                Text("요일을 고르고, 끼니마다 잠금을 켜고 시간을 정해요 · 둘 다 같은 시간에 잠겨요", fontSize = 11.sp, color = Nabi.BrownSoft)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    com.chanmin.nabiledger.couple.DOW_LABELS.forEachIndexed { i, d ->
                        val sel = i == dow
                        val day = s.days[i]
                        val marks = com.chanmin.nabiledger.couple.Meal.entries.filter { day.of(it).enabled }
                            .joinToString("") { it.label.take(1) }.ifEmpty { "-" }
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(if (sel) Nabi.Orange.copy(alpha = 0.3f) else if (i >= 5) Nabi.Peach else Color(0xFFFFFBF5))
                                .border(if (sel) 2.dp else 0.dp, if (sel) Nabi.OrangeDeep else Color.Transparent, RoundedCornerShape(12.dp))
                                .clickable { dow = i }.padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(d, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                color = if (i == 6) Nabi.Red else if (i == 5) Nabi.OrangeDeep else Nabi.Brown)
                            Text(marks, fontSize = 10.sp, color = Nabi.OrangeDeep, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("${com.chanmin.nabiledger.couple.DOW_LABELS[dow]}요일", fontWeight = FontWeight.Bold, color = Nabi.Brown)
                com.chanmin.nabiledger.couple.Meal.entries.forEach { meal ->
                    val rule = s.days[dow].of(meal)
                    MealRuleRow(
                        name = meal.label, rule = rule,
                        onToggle = { on -> set { it.withRule(dow, meal, rule.copy(enabled = on)) } },
                        onOpen = { pickTime(rule, false) { r -> set { it.withRule(dow, meal, r) } } },
                        onDeadline = { pickTime(rule, true) { r -> set { it.withRule(dow, meal, r) } } },
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text("이 요일 설정을 복사하기", fontSize = 12.sp, color = Nabi.BrownSoft)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = false, onClick = { set { it.copyDay(dow, 0..4) } }, label = { Text("평일 전체", fontSize = 12.sp) }, colors = nabiChipColors())
                    FilterChip(selected = false, onClick = { set { it.copyDay(dow, 5..6) } }, label = { Text("주말", fontSize = 12.sp) }, colors = nabiChipColors())
                    FilterChip(selected = false, onClick = { set { it.copyDay(dow, 0..6) } }, label = { Text("모든 요일", fontSize = 12.sp) }, colors = nabiChipColors())
                }
                Spacer(Modifier.height(10.dp))
                Text("미리 알림 (둘 다에게)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nabi.Brown)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CoupleSettings.REMINDER_CHOICES.forEach { min ->
                        val on = min in s.reminders
                        FilterChip(
                            selected = on,
                            onClick = { set { st -> st.copy(reminders = (if (on) st.reminders - min else st.reminders + min).distinct().sortedDescending()) } },
                            label = { Text(if (min >= 60) "${min / 60}시간 전" else "${min}분 전", fontSize = 12.sp) },
                            colors = nabiChipColors(),
                        )
                    }
                }
            }
        }
        item {
            WhiteCard {
                Text("잠금 규칙", fontWeight = FontWeight.Bold, color = Nabi.Brown)
                ToggleRow("한 명만 적어도 둘 다 풀기", "끄면 각자 자기 폰에서 적어야 풀려요", s.unlockEither) {
                    set { st -> st.copy(unlockEither = it) }
                }
                StepperRow(
                    title = "하루 긴급 해제",
                    desc = "쓰면 짝꿍에게 기록이 남아요 · 긴급 전화는 항상 가능",
                    value = s.emergencyPerDay, range = 0..5,
                    label = { if (it == 0) "없음" else "${it}회" },
                ) { v -> set { it.copy(emergencyPerDay = v) } }
            }
        }
        item {
            WhiteCard {
                Text("공동 예산 & 배달", fontWeight = FontWeight.Bold, color = Nabi.Brown)
                Row(Modifier.fillMaxWidth().clickable { editBudget = true }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("한 달 공동 예산", fontWeight = FontWeight.SemiBold, color = Nabi.Ink)
                        Text("눌러서 바꾸기", fontSize = 11.sp, color = Nabi.BrownSoft)
                    }
                    Text(Fmt.won(s.budget), fontWeight = FontWeight.Bold, color = Nabi.Brown)
                }
                StepperRow(
                    title = "배달은 일주일에",
                    desc = "넘기면 둘 다에게 경고 알림이 가요",
                    value = s.deliveryLimit, range = 0..14,
                    label = { if (it == 0) "제한 없음" else "${it}회" },
                ) { v -> set { it.copy(deliveryLimit = v) } }
            }
        }
        item {
            WhiteCard {
                Text("🔒 잠금이 동작하려면", fontWeight = FontWeight.Bold, color = Color(0xFFA35F22))
                Spacer(Modifier.height(6.dp))
                PermRow("다른 앱 위에 표시", "잠금 화면을 띄우는 데 써요", canOverlay) {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName)))
                }
                PermRow("알람 및 리마인더", "마감 시간에 정확히 잠그려고 써요", canExact) {
                    if (Build.VERSION.SDK_INT >= 31) {
                        ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName)))
                    }
                }
                PermRow("배터리 제한 없음", "휴대폰이 나비를 재우지 않게 해요", null) {
                    ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
                Text("둘 다 각자 폰에서 켜야 해요", fontSize = 11.sp, color = Nabi.BrownSoft)
            }
        }
    }

    if (confirmUnpair) {
        AlertDialog(
            onDismissRequest = { confirmUnpair = false },
            containerColor = Nabi.Cream,
            title = { Text("${info.partnerName}와 연결을 끊을까냥?") },
            text = { Text("공동 가계부와 식사 잠금이 둘 다 꺼져요.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmUnpair = false
                    scope.launch { runCatching { CoupleRepo.unpair() }; onBack() }
                }) { Text("끊기", color = Nabi.Red) }
            },
            dismissButton = { TextButton(onClick = { confirmUnpair = false }) { Text("취소") } },
        )
    }
    if (editBudget) {
        var text by remember { mutableStateOf(s.budget.toString()) }
        AlertDialog(
            onDismissRequest = { editBudget = false },
            containerColor = Nabi.Cream,
            title = { Text("한 달 공동 예산") },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { v -> text = v.filter { it.isDigit() }.take(9) },
                    suffix = { Text("원") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    text.toLongOrNull()?.let { v -> set { it.copy(budget = v) } }
                    editBudget = false
                }) { Text("저장") }
            },
            dismissButton = { TextButton(onClick = { editBudget = false }) { Text("취소") } },
        )
    }
}

@Composable
private fun MealRuleRow(name: String, rule: MealRule, onToggle: (Boolean) -> Unit, onOpen: () -> Unit, onDeadline: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, fontWeight = FontWeight.SemiBold, color = if (rule.enabled) Nabi.Ink else Nabi.BrownSoft)
            if (rule.enabled) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TimeChip("시작 ${hm(rule.openMin)}", onOpen)
                    Text(" → ", fontSize = 11.sp, color = Nabi.BrownSoft)
                    TimeChip("잠금 ${hm(rule.deadlineMin)}", onDeadline, strong = true)
                }
            } else {
                Text("잠금 없음 · 적는 건 자유", fontSize = 11.sp, color = Nabi.BrownSoft)
            }
        }
        Switch(checked = rule.enabled, onCheckedChange = onToggle, colors = nabiSwitchColors())
    }
}

@Composable
private fun TimeChip(text: String, onClick: () -> Unit, strong: Boolean = false) {
    Text(
        text, fontSize = 12.sp, fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium,
        color = if (strong) Nabi.OrangeDeep else Nabi.Brown,
        modifier = Modifier.padding(top = 3.dp).clip(RoundedCornerShape(50))
            .background(if (strong) Nabi.Peach else Color(0xFFFFFBF5)).clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    )
}

@Composable
private fun StepperRow(title: String, desc: String, value: Int, range: IntRange, label: (Int) -> String, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = Nabi.Ink)
            Text(desc, fontSize = 11.sp, color = Nabi.BrownSoft)
        }
        TextButton(onClick = { onChange((value - 1).coerceIn(range)) }, enabled = value > range.first) { Text("−", fontSize = 18.sp) }
        Text(label(value), fontWeight = FontWeight.Bold, color = Nabi.Brown, modifier = Modifier.width(64.dp), textAlign = TextAlign.Center)
        TextButton(onClick = { onChange((value + 1).coerceIn(range)) }, enabled = value < range.last) { Text("+", fontSize = 18.sp) }
    }
}

@Composable
private fun ToggleRow(title: String, desc: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = Nabi.Ink)
            Text(desc, fontSize = 11.sp, color = Nabi.BrownSoft)
        }
        Switch(checked = on, onCheckedChange = onChange, colors = nabiSwitchColors())
    }
}

@Composable
private fun PermRow(title: String, desc: String, ok: Boolean?, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text((if (ok == true) "✅ " else if (ok == false) "⚠️ " else "• ") + title, fontWeight = FontWeight.SemiBold, color = Nabi.Ink)
            Text(desc, fontSize = 11.sp, color = Nabi.BrownSoft)
        }
        if (ok != true) TextButton(onClick = onFix) { Text(if (ok == null) "설정 열기" else "허용하기") }
    }
}
