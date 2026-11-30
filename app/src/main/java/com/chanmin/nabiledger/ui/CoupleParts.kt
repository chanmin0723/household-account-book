package com.chanmin.nabiledger.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chanmin.nabiledger.R
import com.chanmin.nabiledger.couple.CoupleCategories
import com.chanmin.nabiledger.couple.CoupleEntry
import com.chanmin.nabiledger.couple.CoupleInfo
import com.chanmin.nabiledger.couple.Meal
import com.chanmin.nabiledger.logic.Fmt
import java.time.LocalDate

val MeRing = Color(0xFFF2A65A)
val PartnerRing = Color(0xFFE58FA0)

/** 둥근 고양이 얼굴. 나 = 회색 고양이(주황 테), 짝꿍 = 치즈 고양이(분홍 테) */
@Composable
fun CoupleCat(partner: Boolean, angry: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val res = when {
        partner && angry -> R.drawable.cat_partner_angry_head
        partner -> R.drawable.cat_partner_head
        angry -> R.drawable.cat_me_angry_head
        else -> R.drawable.cat_me_head
    }
    val ring = if (size <= 24.dp) 1.5.dp else if (size <= 44.dp) 2.dp else 3.dp
    Image(
        painter = painterResource(res),
        contentDescription = if (partner) "짝꿍" else "나",
        contentScale = ContentScale.Crop,
        modifier = modifier.size(size).clip(CircleShape).background(Color.White)
            .border(ring, if (partner) PartnerRing else MeRing, CircleShape),
    )
}

/** 폰 위에서 자는 고양이 전신 */
@Composable
fun CoupleCatFull(partner: Boolean, angry: Boolean, width: Dp, modifier: Modifier = Modifier) {
    val res = when {
        partner && angry -> R.drawable.cat_partner_angry_full
        partner -> R.drawable.cat_partner_full
        angry -> R.drawable.cat_me_angry_full
        else -> R.drawable.cat_me_full
    }
    Image(painterResource(res), contentDescription = null, modifier = modifier.width(width), contentScale = ContentScale.FillWidth)
}

/** 기록한 사람 얼굴 (uid로 나/짝꿍 판단) */
@Composable
fun AuthorCat(info: CoupleInfo, uid: String, size: Dp, angry: Boolean = false) =
    CoupleCat(partner = uid != info.me, angry = angry, size = size)

fun payerLabel(info: CoupleInfo, payer: String) = when (payer) {
    "half" -> "반반"
    info.me -> info.myName
    else -> info.partnerName
}

@Composable
fun nabiChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = Nabi.Orange.copy(alpha = 0.3f),
    selectedLabelColor = Nabi.Brown,
)

@Composable
fun nabiSwitchColors() = SwitchDefaults.colors(
    checkedTrackColor = Nabi.Orange, checkedThumbColor = Nabi.Fur,
    uncheckedTrackColor = Nabi.CreamDeep, uncheckedThumbColor = Nabi.BrownSoft,
    uncheckedBorderColor = Nabi.CreamDeep,
)

/** 누가 냈어? (나 / 짝꿍 / 반반) */
@Composable
fun PayerPicker(info: CoupleInfo, payer: String, onPick: (String) -> Unit, dark: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(info.me, info.partner, "half").forEach { p ->
            val sel = p == payer
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(50))
                    .background(if (sel) Nabi.Orange.copy(alpha = 0.3f) else Color.White)
                    .border(if (sel) 2.dp else 1.5.dp, if (sel) Nabi.OrangeDeep else Color(0xFFE3CDB4), RoundedCornerShape(50))
                    .clickable { onPick(p) }
                    .padding(vertical = 7.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (p != "half") {
                    CoupleCat(partner = p != info.me, angry = false, size = 20.dp)
                    Spacer(Modifier.width(4.dp))
                }
                Text(payerLabel(info, p), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nabi.Brown, maxLines = 1)
            }
        }
    }
    if (dark) Unit
}

/** 공동 기록 추가·수정 */
@Composable
fun CoupleEntryDialog(
    info: CoupleInfo,
    initialDay: Long,
    presetMeal: Meal?,
    editing: CoupleEntry?,
    deliveriesThisWeek: Int,
    onDismiss: () -> Unit,
    onSave: (day: Long, amount: Long, category: String, memo: String, meal: Meal?, delivery: Boolean, payer: String) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val today = LocalDate.now().toEpochDay()
    var day by remember { mutableLongStateOf(editing?.day ?: minOf(initialDay, today)) }
    var meal by remember { mutableStateOf(editing?.let { Meal.of(it.meal) } ?: presetMeal) }
    var category by remember { mutableStateOf(editing?.category ?: "식사") }
    var memo by remember { mutableStateOf(editing?.memo ?: "") }
    var amountText by remember { mutableStateOf(editing?.amount?.takeIf { it > 0 }?.toString() ?: "") }
    var delivery by remember { mutableStateOf(editing?.delivery ?: false) }
    var payer by remember { mutableStateOf(editing?.payer ?: "half") }
    val amount = amountText.toLongOrNull() ?: 0L
    val limit = info.settings.deliveryLimit
    val usedDelivery = deliveriesThisWeek - (if (editing?.delivery == true) 1 else 0)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Nabi.Cream,
        title = {
            Text(
                (if (editing != null) "✏️ 기록 고치기" else "💕 함께 쓴 돈"),
                fontWeight = FontWeight.Bold, color = Nabi.Brown
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { day -= 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "전날") }
                    Text(
                        Fmt.dayLabel(day) + if (day == today) " · 오늘" else "",
                        modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                        color = Nabi.Brown, fontWeight = FontWeight.SemiBold
                    )
                    IconButton(onClick = { day += 1 }, enabled = day < today) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "다음날")
                    }
                }
                Text("끼니", fontSize = 12.sp, color = Nabi.BrownSoft)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = meal == Meal.LUNCH, onClick = { meal = Meal.LUNCH; category = "식사" },
                        label = { Text("점심") }, colors = nabiChipColors())
                    FilterChip(selected = meal == Meal.DINNER, onClick = { meal = Meal.DINNER; category = "식사" },
                        label = { Text("저녁") }, colors = nabiChipColors())
                    FilterChip(selected = meal == null, onClick = { meal = null },
                        label = { Text("끼니 아님") }, colors = nabiChipColors())
                }
                if (meal == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        CoupleCategories.all.take(3).forEach { c ->
                            FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c, fontSize = 12.sp) }, colors = nabiChipColors())
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        CoupleCategories.all.drop(3).forEach { c ->
                            FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c, fontSize = 12.sp) }, colors = nabiChipColors())
                        }
                    }
                }
                OutlinedTextField(
                    value = memo, onValueChange = { memo = it.take(30) },
                    label = { Text(if (meal != null) "뭐 먹었어? (선택)" else "어디에 썼어? (선택)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { v -> amountText = v.filter { it.isDigit() }.take(9).trimStart('0') },
                    label = { Text("금액") }, suffix = { Text("원") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = { if (amount > 0) Text(Fmt.won(amount)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("누가 냈어?", fontSize = 12.sp, color = Nabi.BrownSoft)
                PayerPicker(info, payer, { payer = it })
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFFDE2E7)).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("🛵 배달이었어요", fontWeight = FontWeight.Bold, color = Color(0xFFA84E66), fontSize = 14.sp)
                        val unlimited = info.settings.unlimitedDelivery
                        Text(
                            if (unlimited) "이번 주 ${usedDelivery}회 · 제한 없음"
                            else "이번 주 ${usedDelivery}/${limit}회" + if (!delivery && usedDelivery >= limit) " · 넘으면 둘 다에게 경고!" else "",
                            fontSize = 11.sp, color = if (!unlimited && usedDelivery >= limit) Nabi.Red else Nabi.BrownSoft
                        )
                    }
                    Switch(checked = delivery, onCheckedChange = { delivery = it }, colors = nabiSwitchColors())
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("이 기록 지우기", color = Nabi.Red) }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(day, amount, if (meal != null) "식사" else category, memo, meal, delivery, payer) },
                enabled = amount > 0 || meal != null,
            ) { Text(if (editing != null) "고칠래냥" else "같이 적을래냥", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
