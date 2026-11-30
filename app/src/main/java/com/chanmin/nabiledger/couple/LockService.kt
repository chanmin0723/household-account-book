package com.chanmin.nabiledger.couple

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.chanmin.nabiledger.MainActivity
import com.chanmin.nabiledger.R
import com.chanmin.nabiledger.notify.Notifier
import com.chanmin.nabiledger.ui.LockScreen
import com.chanmin.nabiledger.ui.NabiTheme
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.time.LocalDate
import java.time.ZoneId

/**
 * 마감까지 끼니를 안 적었을 때 화면 전체를 덮는 잠금창을 띄우는 서비스.
 * - 그 끼니 기록(meals 문서)이 생기면 바로 풀림 → 짝꿍이 적어도 내 폰이 풀린다
 * - 자정이 되면 자동으로 풀림
 * - 긴급 전화는 잠깐 잠금창을 내리고 전화 앱을 연다
 */
class LockService : Service() {
    companion object {
        private const val NOTI_ID = 3201
        @Volatile var lockedNow = false
            private set
        /** 지금 서비스가 맡고 있는 끼니 ("day_meal"), 없으면 null */
        @Volatile var activeKey: String? = null
            private set

        fun intent(ctx: Context, day: Long, meal: Meal) =
            Intent(ctx, LockService::class.java).putExtra("day", day).putExtra("meal", meal.key)

        fun start(ctx: Context, day: Long, meal: Meal) {
            try {
                ContextCompat.startForegroundService(ctx, intent(ctx, day, meal))
            } catch (e: Exception) {
                runCatching {
                    ctx.startActivity(
                        Intent(ctx, LockTrampolineActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                            .putExtra("day", day).putExtra("meal", meal.key)
                    )
                }
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var reg: ListenerRegistration? = null
    private var day = -1L
    private var meal: Meal = Meal.DINNER
    private var info: CoupleInfo? = null
    private var decided = false
    private var hiddenForCall = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val d = intent?.getLongExtra("day", -1L) ?: -1L
        val m = Meal.of(intent?.getStringExtra("meal"))
        Notifier.createChannels(this)
        startAsForeground(m ?: Meal.DINNER)
        val c = CoupleLocal.load(this)
        val today = LocalDate.now().toEpochDay()
        if (d < 0 || m == null || c == null || d != today || CoupleLocal.released(this, d, m)) {
            finish(false)
            return START_NOT_STICKY
        }
        // 이미 이 끼니를 맡고 있으면(잠금 중이거나 긴급 전화로 잠깐 내린 상태) 그대로 둠
        if (activeKey == CoupleRepo.mealKey(d, m) && (view != null || hiddenForCall || !decided)) return START_STICKY
        day = d; meal = m; info = c; decided = false
        activeKey = CoupleRepo.mealKey(d, m)
        CoupleLocal.setLockStatus(this, "${m.label} 잠금 시작 · 기록 여부 확인 중")

        reg?.remove()
        reg = FirebaseFirestore.getInstance().collection("couples").document(c.id)
            .collection("meals").document(CoupleRepo.mealKey(d, m))
            .addSnapshotListener { snap, _ ->
                @Suppress("UNCHECKED_CAST")
                val uids = if (snap != null && snap.exists()) (snap.get("uids") as? List<String>).orEmpty() else null
                if (CoupleRepo.unlocked(uids, c)) {
                    finish(view != null)
                } else if (snap != null) {
                    decided = true
                    show()
                }
            }
        // 서버 응답이 늦으면(오프라인 등) 6초 뒤 그냥 잠금
        handler.postDelayed({ if (!decided) show() }, 6_000)
        // 자정에 자동 해제
        val midnight = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        handler.postDelayed({ finish(false) }, midnight - System.currentTimeMillis())
        return START_STICKY
    }

    private fun startAsForeground(m: Meal) {
        val open = PendingIntent.getActivity(
            this, NOTI_ID, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(this, Notifier.CH_LOCK)
            .setSmallIcon(R.drawable.ic_paw)
            .setColor(0xFFD9813A.toInt())
            .setContentTitle("🔒 ${m.label} 기록하면 풀려요")
            .setContentText("둘 중 한 명이 적으면 둘 다 풀려요")
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTI_ID, n, type)
    }

    private fun show() {
        val c = info ?: return
        if (view != null || hiddenForCall) return
        if (!Settings.canDrawOverlays(this)) {
            CoupleLocal.setLockStatus(this, "⚠️ '다른 앱 위에 표시' 권한이 없어서 잠그지 못했어요")
            Notifier.post(
                this, Notifier.CH_COUPLE, Notifier.ID_COUPLE_REMIND,
                "😾 ${meal.label} 기록 마감이 지났다냥!",
                "'다른 앱 위에 표시' 권한이 없어서 잠그지 못했어요. 지금 ${meal.label} 기록해줘냥"
            )
            finish(false)
            return
        }
        val o = OverlayOwner().also { it.create() }
        val v = ComposeView(this).apply {
            setViewTreeLifecycleOwner(o)
            setViewTreeSavedStateRegistryOwner(o)
            setViewTreeViewModelStoreOwner(o)
            setContent {
                NabiTheme {
                    LockScreen(
                        info = c, day = day, meal = meal,
                        emergencyLeft = c.settings.emergencyPerDay - CoupleLocal.emergencyUsed(this@LockService, day),
                        onSubmit = { amount, memo, payer, delivery ->
                            CoupleRepo.addEntry(c, day, amount, "식사", memo, meal, delivery, payer)
                        },
                        onEmergencyCall = { emergencyCall() },
                        onEmergencyRelease = { emergencyRelease() },
                    )
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE }
        runCatching {
            getSystemService(WindowManager::class.java).addView(v, params)
            view = v; owner = o; lockedNow = true
            CoupleLocal.setLockStatus(this, "🔒 ${meal.label} 잠금 화면을 띄웠어요")
        }.onFailure { e ->
            o.destroy()
            CoupleLocal.setLockStatus(this, "⚠️ 잠금 화면을 못 띄웠어요: ${e.javaClass.simpleName} ${e.message.orEmpty().take(80)}")
            Notifier.post(
                this, Notifier.CH_COUPLE, Notifier.ID_COUPLE_REMIND,
                "😾 잠금 화면을 못 띄웠다냥", "${meal.label}을 적어줘냥 (${e.javaClass.simpleName})"
            )
        }
    }

    private fun hide() {
        view?.let { v -> runCatching { getSystemService(WindowManager::class.java).removeView(v) } }
        view = null
        owner?.destroy(); owner = null
        lockedNow = false
    }

    /** 긴급 전화: 3분 동안 잠금창을 내리고 전화 앱을 연다 */
    private fun emergencyCall() {
        hide()
        hiddenForCall = true
        runCatching {
            startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        handler.postDelayed({ hiddenForCall = false; show() }, 3 * 60_000L)
    }

    /** 긴급 해제: 하루 1번, 짝꿍 쪽 기록에 남김 */
    private fun emergencyRelease() {
        val c = info ?: return
        if (CoupleLocal.emergencyUsed(this, day) >= c.settings.emergencyPerDay) return
        CoupleLocal.useEmergency(this, day, meal)
        CoupleRepo.logEmergency(c, day, meal)
        finish(false)
    }

    private fun finish(showUnlocked: Boolean) {
        activeKey = null
        if (showUnlocked) CoupleLocal.setLockStatus(this, "😸 ${meal.label} 기록돼서 풀렸어요")
        handler.removeCallbacksAndMessages(null)
        reg?.remove(); reg = null
        hide()
        if (showUnlocked) {
            Notifier.post(this, Notifier.CH_COUPLE, Notifier.ID_COUPLE_REMIND, "😸 잠금이 풀렸다냥", "${meal.label} 기록 고마워냥!")
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        activeKey = null
        handler.removeCallbacksAndMessages(null)
        reg?.remove()
        hide()
        super.onDestroy()
    }
}

/** 서비스 안에서 Compose 화면을 띄우기 위한 최소한의 생명주기 */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val controller = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    fun create() {
        controller.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun destroy() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }
}
