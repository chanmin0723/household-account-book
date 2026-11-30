package com.chanmin.nabiledger.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.chanmin.nabiledger.R
import com.chanmin.nabiledger.logic.Mood

/** 표정별 고양이 그림. me = 회색 고양이(나), 아니면 치즈 고양이(친구·짝꿍) */
@DrawableRes
fun catRes(mood: Mood, me: Boolean, head: Boolean): Int = when (me) {
    true -> when (mood) {
        Mood.HAPPY -> if (head) R.drawable.cat_me_happy_head else R.drawable.cat_me_happy_full
        Mood.CURIOUS -> if (head) R.drawable.cat_me_curious_head else R.drawable.cat_me_curious_full
        Mood.WORRIED -> if (head) R.drawable.cat_me_worried_head else R.drawable.cat_me_worried_full
        Mood.SHOCKED -> if (head) R.drawable.cat_me_angry_head else R.drawable.cat_me_angry_full
        Mood.CALM -> if (head) R.drawable.cat_me_head else R.drawable.cat_me_full
    }
    false -> when (mood) {
        Mood.HAPPY -> if (head) R.drawable.cat_partner_happy_head else R.drawable.cat_partner_happy_full
        Mood.CURIOUS -> if (head) R.drawable.cat_partner_curious_head else R.drawable.cat_partner_curious_full
        Mood.WORRIED -> if (head) R.drawable.cat_partner_worried_head else R.drawable.cat_partner_worried_full
        Mood.SHOCKED -> if (head) R.drawable.cat_partner_angry_head else R.drawable.cat_partner_angry_full
        Mood.CALM -> if (head) R.drawable.cat_partner_head else R.drawable.cat_partner_full
    }
}

/**
 * 나비 고양이. 보내준 그림(폰 위에서 자는 고양이)을 표정별로 보여준다.
 * - head = true 면 둥근 얼굴만 (작은 자리용)
 * - friend = true 면 치즈 고양이 (친구 화면)
 * 살짝 숨 쉬듯 움직이고, 깜짝 놀라면(SHOCKED) 부르르 떤다.
 */
@Composable
fun NabiCat(mood: Mood, modifier: Modifier = Modifier, friend: Boolean = false, head: Boolean = false) {
    val t = rememberInfiniteTransition(label = "nabi")
    val breathe by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(if (mood == Mood.HAPPY) 900 else 1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe"
    )
    val shake by t.animateFloat(
        initialValue = -1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(80, easing = LinearEasing), RepeatMode.Reverse),
        label = "shake"
    )
    Box(modifier, contentAlignment = Alignment.Center) {
        val anim = Modifier.graphicsLayer {
            scaleY = 1f + 0.025f * breathe
            scaleX = 1f - 0.01f * breathe
            translationX = if (mood == Mood.SHOCKED) shake * 2.5f else 0f
        }
        if (head) {
            Image(
                painterResource(catRes(mood, !friend, true)), contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = anim.fillMaxSize().clip(CircleShape).background(Color.White)
                    .border(2.dp, if (friend) PartnerRing else MeRing, CircleShape),
            )
        } else {
            Image(
                painterResource(catRes(mood, !friend, false)), contentDescription = null,
                contentScale = ContentScale.Fit, modifier = anim.fillMaxSize(),
            )
        }
    }
}
