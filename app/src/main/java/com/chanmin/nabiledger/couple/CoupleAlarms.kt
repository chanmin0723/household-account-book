package com.chanmin.nabiledger.couple

import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.chanmin.nabiledger.notify.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId

/** 다음 '마감 30분 전 / 10분 전 / 잠금' 하나만 예약하고, 울릴 때마다 그다음 것을 예약 */
object CoupleAlarms {
    const val ACTION = "com.chanmin.nabiledger.COUPLE_EVENT"
    private const val REQ = 3101

    private fun pi(ctx: Context, ev: LockEvent? = null): PendingIntent {
        val i = Intent(ctx, CoupleAlarmReceiver::class.java).setAction(ACTION)
        if (ev != null) {
            i.putExtra("type", ev.type.name).putExtra("meal", ev.meal.key).putExtra("day", ev.day)
                .putExtra("remind", ev.remindMin)
        }
        return PendingIntent.getBroadcast(ctx, REQ, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun cancel(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(pi(ctx))
    }

    fun scheduleNext(ctx: Context) {
        val info = CoupleLocal.load(ctx) ?: return cancel(ctx)
        val ev = CoupleSchedule.nextEvent(System.currentTimeMillis(), ZoneId.systemDefault(), info.settings)
            ?: return cancel(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val p = pi(ctx, ev)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ev.atMillis, p)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ev.atMillis, p)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ev.atMillis, p)
        }
    }

    /** 앱을 열 때·재부팅 후: 오늘 마감이 지났는데 아직 안 풀린 끼니가 있으면 잠금 */
    fun checkNow(ctx: Context) {
        val info = CoupleRepo.couple.value ?: CoupleLocal.load(ctx) ?: run {
            CoupleLocal.setLockStatus(ctx, "커플 정보가 아직 없어요")
            return
        }
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = CoupleSchedule.dayOf(now, zone)
        val passed = CoupleSchedule.passedLocks(now, zone, info.settings)
        val meal = passed.firstOrNull { !CoupleLocal.released(ctx, today, it) } ?: run {
            if (passed.isNotEmpty()) CoupleLocal.setLockStatus(ctx, "오늘은 긴급 해제를 써서 잠그지 않아요")
            return
        }
        if (LockService.activeKey == CoupleRepo.mealKey(today, meal)) return
        // 이미 기록됐는지는 서비스가 Firestore를 보고 판단 (기록돼 있으면 화면을 띄우지 않고 바로 끝남)
        LockService.start(ctx, today, meal)
    }
}

class CoupleAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        val type = runCatching { EventType.valueOf(intent.getStringExtra("type") ?: "") }.getOrNull()
        val meal = Meal.of(intent.getStringExtra("meal"))
        val day = intent.getLongExtra("day", -1L)
        val info = CoupleLocal.load(ctx)
        if (type == null || meal == null || day < 0 || info == null) {
            CoupleAlarms.scheduleNext(ctx)
            return
        }
        val pending = goAsync()
        CoupleScope.launch {
            try {
                when (type) {
                    EventType.LOCK -> if (!CoupleLocal.released(ctx, day, meal)) LockService.start(ctx, day, meal)
                    else -> {
                        val recorded = withTimeoutOrNull(8_000) { CoupleRepo.isMealRecordedRemote(info, day, meal) }
                        if (recorded != true) {
                            val min = intent.getIntExtra("remind", 30)
                            val left = if (min >= 60 && min % 60 == 0) "${min / 60}시간" else "${min}분"
                            Notifier.createChannels(ctx)
                            Notifier.post(
                                ctx, Notifier.CH_COUPLE, Notifier.ID_COUPLE_REMIND,
                                "😾 ${meal.label} 마감 ${left} 전이다냥!",
                                "${meal.label} 뭐 먹었는지 안 적으면 ${hm(info.settings.rule(day, meal).deadlineMin)}에 둘 다 폰이 잠겨요"
                            )
                        }
                    }
                }
            } finally {
                CoupleAlarms.scheduleNext(ctx)
                pending.finish()
            }
        }
    }
}

internal val CoupleScope = CoroutineScope(Dispatchers.IO)

/**
 * 백그라운드에서 포그라운드 서비스를 못 띄우는 기기용 발판.
 * '다른 앱 위에 표시' 권한이 있으면 백그라운드에서도 화면을 띄울 수 있어서, 여기서 서비스를 시작하고 바로 닫힌다.
 */
class LockTrampolineActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val day = intent.getLongExtra("day", -1L)
        val meal = Meal.of(intent.getStringExtra("meal"))
        if (day >= 0 && meal != null) {
            runCatching {
                startForegroundService(LockService.intent(this, day, meal))
            }
        }
        finish()
        overridePendingTransition(0, 0)
    }
}
