package com.chanmin.nabiledger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chanmin.nabiledger.couple.CoupleInfo
import com.chanmin.nabiledger.couple.CoupleRepo
import com.chanmin.nabiledger.couple.CoupleSchedule
import com.chanmin.nabiledger.couple.CoupleStats
import com.chanmin.nabiledger.couple.Meal
import com.chanmin.nabiledger.couple.hm
import com.chanmin.nabiledger.logic.Fmt

/** 마감 시간에 화면 전체를 덮는 잠금창 (LockService가 띄움) */
@Composable
fun LockScreen(
    info: CoupleInfo,
    day: Long,
    meal: Meal,
    emergencyLeft: Int,
    onSubmit: (amount: Long, memo: String, payer: String, delivery: Boolean) -> Unit,
    onEmergencyCall: () -> Unit,
    onEmergencyRelease: () -> Unit,
) {
    var memo by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var payer by remember { mutableStateOf("half") }
    var delivery by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    val amount = amountText.toLongOrNull() ?: 0L
    val rule = info.settings.rule(day, meal)
    val dowLabel = com.chanmin.nabiledger.couple.DOW_LABELS[CoupleSchedule.dowIndex(day)]
    val deliveries = CoupleStats.deliveriesThisWeek(CoupleRepo.entries.value, day).size
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Nabi.OrangeDeep, unfocusedBorderColor = Color(0xFFE3CDB4),
        focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
    )

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF3E2F25), Color(0xFF5B4636), Color(0xFF6D5543)))
        )
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(12.dp))
            Box(Modifier.width(220.dp).height(120.dp)) {
                CoupleCatFull(partner = false, angry = true, width = 200.dp, modifier = Modifier.align(Alignment.Center))
                Box(
                    Modifier.align(Alignment.BottomEnd).size(42.dp).clip(RoundedCornerShape(14.dp)).background(Nabi.Orange),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Filled.Lock, null, tint = Nabi.Ink) }
            }
            Text("${meal.label} 뭐 먹었냥?", fontSize = 25.sp, fontWeight = FontWeight.Black, color = Color.White)
            Spacer(Modifier.height(6.dp))
            Text(
                "${dowLabel}요일 ${meal.label} 잠금 · ${hm(rule.deadlineMin)}",
                fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFC98F),
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x2EFFC98F)).padding(horizontal = 10.dp, vertical = 3.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (info.settings.unlockEither) "적으면 바로 풀려요 · ${info.partnerName} 폰도 같이 잠겨 있어요"
                else "각자 적어야 풀려요 · ${info.partnerName}도 자기 폰에서 적어야 해요",
                fontSize = 13.sp, color = Color(0xFFE9D9C8), textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))

            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Nabi.Cream).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = memo, onValueChange = { memo = it.take(30) },
                    label = { Text("메뉴 (선택)") }, singleLine = true, colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { v -> amountText = v.filter { it.isDigit() }.take(9).trimStart('0') },
                    label = { Text("금액") }, suffix = { Text("원") }, singleLine = true, colors = fieldColors,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = { if (amount > 0) Text(Fmt.won(amount)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("누가 냈어?", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nabi.Brown)
                PayerPicker(info, payer, { payer = it })
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFFDE2E7))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("🛵 배달이었어요", fontWeight = FontWeight.Bold, color = Color(0xFFA84E66), fontSize = 14.sp)
                        Text(
                            if (info.settings.unlimitedDelivery) "이번 주 ${deliveries}회 썼어요"
                            else "이번 주 ${deliveries}/${info.settings.deliveryLimit}회 썼어요",
                            fontSize = 11.sp, color = Nabi.BrownSoft
                        )
                    }
                    Switch(checked = delivery, onCheckedChange = { delivery = it }, colors = nabiSwitchColors())
                }
                Button(
                    onClick = { sending = true; onSubmit(amount, memo, payer, delivery) },
                    enabled = !sending && amount > 0,
                    colors = ButtonDefaults.buttonColors(containerColor = Nabi.OrangeDeep),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(if (sending) "기록 중…" else "기록하고 잠금 풀기", fontWeight = FontWeight.Bold, fontSize = 15.sp) }
                Text(
                    "오늘 ${meal.label}은 안 먹었어요 · 0원으로 기록",
                    fontSize = 12.5.sp, color = Nabi.OrangeDeep, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().clickable(enabled = !sending) {
                        sending = true; onSubmit(0, "안 먹음", payer, false)
                    }.padding(4.dp),
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x1AFFFFFF)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CoupleCat(partner = true, angry = true, size = 32.dp)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(info.partnerName, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(
                        if (info.settings.unlockEither) "둘 중 누가 적어도 둘 다 풀려요" else "각자 적어야 풀려요",
                        fontSize = 11.sp, color = Color(0xFFE9D9C8)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onEmergencyCall,
                    colors = ButtonDefaults.buttonColors(containerColor = Nabi.Red),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Icon(Icons.Filled.Phone, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("긴급 전화", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onEmergencyRelease,
                    enabled = emergencyLeft > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0x24FFFFFF), disabledContainerColor = Color(0x12FFFFFF),
                        contentColor = Color.White, disabledContentColor = Color(0x80FFFFFF),
                    ),
                    modifier = Modifier.weight(1f).height(48.dp)
                        .border(0.dp, Color.Transparent, RoundedCornerShape(50)),
                ) {
                    Text(
                        when {
                            info.settings.emergencyPerDay <= 0 -> "긴급 해제 꺼짐"
                            emergencyLeft > 0 -> "긴급 해제 (남은 ${emergencyLeft}회)"
                            else -> "긴급 해제 다 씀"
                        },
                        fontWeight = FontWeight.Bold, fontSize = 13.sp
                    )
                }
            }
            Text(
                "긴급 해제를 쓰면 ${info.partnerName}에게 기록이 남아요",
                fontSize = 11.sp, color = Color(0xFFCDBBA8), modifier = Modifier.padding(top = 6.dp, bottom = 16.dp)
            )
        }
    }
}
