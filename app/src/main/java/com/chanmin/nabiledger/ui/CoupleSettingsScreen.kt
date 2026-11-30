package com.chanmin.nabiledger.ui

import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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

    fun pickTime(rule: MealRule, apply: (MealRule) -> Unit) {
        TimePickerDialog(ctx, { _, h, m -> apply(rule.copy(deadlineMin = h * 60 + m)) },
            rule.deadlineMin / 60, rule.deadlineMin % 60, false).show()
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
                Text("식사 기록 마감 & 잠금", fontWeight = FontWeight.Bold, color = Nabi.Brown)
                Text("마감까지 안 적으면 둘 다 같은 시간에 잠겨요 · 시간을 누르면 바꿀 수 있어요", fontSize = 11.sp, color = Nabi.BrownSoft)
                Spacer(Modifier.height(10.dp))
                Text("평일 · 월~금", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nabi.Brown)
                RuleRow("점심", s.weekdayLunch, { set { st -> st.copy(weekdayLunch = it) } }) { pickTime(s.weekdayLunch) { r -> set { it.copy(weekdayLunch = r) } } }
                RuleRow("저녁", s.weekdayDinner, { set { st -> st.copy(weekdayDinner = it) } }) { pickTime(s.weekdayDinner) { r -> set { it.copy(weekdayDinner = r) } } }
                Spacer(Modifier.height(10.dp))
                Text("주말 · 토·일", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nabi.OrangeDeep)
                RuleRow("점심", s.weekendLunch, { set { st -> st.copy(weekendLunch = it) } }) { pickTime(s.weekendLunch) { r -> set { it.copy(weekendLunch = r) } } }
                RuleRow("저녁", s.weekendDinner, { set { st -> st.copy(weekendDinner = it) } }) { pickTime(s.weekendDinner) { r -> set { it.copy(weekendDinner = r) } } }
                Spacer(Modifier.height(10.dp))
                Text("미리 알림 (둘 다에게)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nabi.Brown)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = s.remind30, onClick = { set { it.copy(remind30 = !it.remind30) } }, label = { Text("30분 전") }, colors = nabiChipColors())
                    FilterChip(selected = s.remind10, onClick = { set { it.copy(remind10 = !it.remind10) } }, label = { Text("10분 전") }, colors = nabiChipColors())
                }
            }
        }
        item {
            WhiteCard {
                Text("잠금 규칙", fontWeight = FontWeight.Bold, color = Nabi.Brown)
                ToggleRow("한 명만 적어도 둘 다 풀기", "끄면 각자 자기 폰에서 적어야 풀려요", s.unlockEither) {
                    set { st -> st.copy(unlockEither = it) }
                }
                Text("긴급 전화는 잠겨 있어도 항상 걸 수 있어요 · 긴급 해제는 하루 1번", fontSize = 11.sp, color = Nabi.BrownSoft)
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
                Text("배달은 일주일에", fontWeight = FontWeight.SemiBold, color = Nabi.Ink)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3).forEach { n ->
                        FilterChip(selected = s.deliveryLimit == n, onClick = { set { it.copy(deliveryLimit = n) } },
                            label = { Text("${n}회") }, colors = nabiChipColors())
                    }
                }
                Text("넘기면 둘 다에게 경고 알림이 가요", fontSize = 11.sp, color = Nabi.BrownSoft)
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
private fun RuleRow(name: String, rule: MealRule, onChange: (MealRule) -> Unit, onTime: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, fontWeight = FontWeight.SemiBold, color = if (rule.enabled) Nabi.Ink else Nabi.BrownSoft)
            Text(if (rule.enabled) "${hm(rule.openMin)}부터 적을 수 있어요" else "잠금 없음 · 적는 건 자유", fontSize = 11.sp, color = Nabi.BrownSoft)
        }
        Text(
            hm(rule.deadlineMin), fontWeight = FontWeight.Bold, fontSize = 15.sp,
            color = if (rule.enabled) Nabi.OrangeDeep else Nabi.BrownSoft.copy(alpha = 0.5f),
            modifier = Modifier.clip(RoundedCornerShape(50)).clickable(enabled = rule.enabled, onClick = onTime)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
        Spacer(Modifier.width(6.dp))
        Switch(checked = rule.enabled, onCheckedChange = { onChange(rule.copy(enabled = it)) }, colors = nabiSwitchColors())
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
