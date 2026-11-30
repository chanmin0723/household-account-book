package com.chanmin.nabiledger.couple

import android.content.Context
import com.chanmin.nabiledger.cloud.Cloud
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.time.LocalDate

data class CoupleInfo(
    val id: String,
    val me: String,
    val partner: String,
    val names: Map<String, String>,
    val settings: CoupleSettings,
    val since: Long,
) {
    fun nameOf(uid: String): String = names[uid] ?: if (uid == me) "나" else "짝꿍"
    val myName get() = nameOf(me)
    val partnerName get() = nameOf(partner)
}

/**
 * Firestore 구조
 *   coupleRequests/{uid}                 { partner, name, at }  ← "이 사람과 연결하고 싶어요"
 *   couples/{uidA_uidB}                  { members:[a,b], names:{uid:이름}, settings:{...}, since }
 *   couples/{id}/entries/{autoId}        공동 기록
 *   couples/{id}/meals/{day}_{meal}      { day, meal, uids:[적은 사람] } ← 잠금 해제 판단용
 *   couples/{id}/events/{autoId}         긴급 해제 등 알림용 기록
 * 둘이 서로의 코드를 입력해야(양쪽 요청이 서로를 가리켜야) couples 문서를 만들 수 있다. (firestore.rules)
 */
object CoupleRepo {
    private var app: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    private val _couple = MutableStateFlow<CoupleInfo?>(null)
    val couple: StateFlow<CoupleInfo?> = _couple.asStateFlow()

    private val _entries = MutableStateFlow<List<CoupleEntry>>(emptyList())
    val entries: StateFlow<List<CoupleEntry>> = _entries.asStateFlow()

    /** "day_meal" → 적은 사람 uid들 */
    private val _meals = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val meals: StateFlow<Map<String, List<String>>> = _meals.asStateFlow()

    private val _waitingFor = MutableStateFlow<String?>(null)
    val waitingFor: StateFlow<String?> = _waitingFor.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private var started = false
    private var coupleReg: ListenerRegistration? = null
    private var entriesReg: ListenerRegistration? = null
    private var mealsReg: ListenerRegistration? = null
    private var listeningId: String? = null

    @Synchronized
    fun init(ctx: Context) {
        if (app != null) return
        app = ctx.applicationContext
        _couple.value = CoupleLocal.load(ctx.applicationContext)
    }

    fun mealKey(day: Long, meal: Meal) = "${day}_${meal.key}"

    /** 앱을 켤 때·프로필을 만든 뒤 호출. 여러 번 불러도 한 번만 붙는다 */
    @Synchronized
    fun start() {
        val ctx = app ?: return
        if (started || !Cloud.available() || Cloud.profile.value == null) return
        started = true
        scope.launch {
            val me = runCatching { Cloud.uid() }.getOrNull()
            if (me == null) {
                started = false
                return@launch
            }
            runCatching {
                db.collection("coupleRequests").document(me).get().await().getString("partner")
            }.getOrNull()?.let { _waitingFor.value = it }

            coupleReg = db.collection("couples").whereArrayContains("members", me)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        _loaded.value = true
                        return@addSnapshotListener
                    }
                    val doc = snap?.documents?.firstOrNull()
                    if (doc == null) {
                        if (snap?.metadata?.isFromCache == false) {
                            _couple.value = null
                            CoupleLocal.clear(ctx)
                            CoupleAlarms.cancel(ctx)
                            detachData()
                        }
                        _loaded.value = true
                        return@addSnapshotListener
                    }
                    @Suppress("UNCHECKED_CAST")
                    val members = (doc.get("members") as? List<String>).orEmpty()
                    val partner = members.firstOrNull { it != me } ?: return@addSnapshotListener
                    @Suppress("UNCHECKED_CAST")
                    val names = (doc.get("names") as? Map<String, String>).orEmpty()
                    val info = CoupleInfo(
                        id = doc.id, me = me, partner = partner, names = names,
                        settings = CoupleSettings.from(doc.get("settings") as? Map<*, *>),
                        since = doc.getLong("since") ?: 0L,
                    )
                    _couple.value = info
                    _waitingFor.value = null
                    _loaded.value = true
                    CoupleLocal.save(ctx, info)
                    CoupleAlarms.scheduleNext(ctx)
                    CoupleAlarms.checkNow(ctx)
                    if (listeningId != info.id) attachData(info.id)
                }
        }
    }

    private fun detachData() {
        entriesReg?.remove(); entriesReg = null
        mealsReg?.remove(); mealsReg = null
        listeningId = null
        _entries.value = emptyList()
        _meals.value = emptyMap()
    }

    private fun attachData(id: String) {
        detachData()
        listeningId = id
        val today = LocalDate.now().toEpochDay()
        val col = db.collection("couples").document(id)
        entriesReg = col.collection("entries").whereGreaterThanOrEqualTo("day", today - 130)
            .addSnapshotListener { snap, _ ->
                snap ?: return@addSnapshotListener
                _entries.value = snap.documents.mapNotNull { d ->
                    CoupleEntry(
                        id = d.id,
                        day = d.getLong("day") ?: return@mapNotNull null,
                        amount = d.getLong("amount") ?: 0L,
                        category = d.getString("category") ?: "기타",
                        memo = d.getString("memo") ?: "",
                        meal = d.getString("meal") ?: "",
                        delivery = d.getBoolean("delivery") ?: false,
                        payer = d.getString("payer") ?: "half",
                        author = d.getString("author") ?: "",
                        createdAt = d.getLong("createdAt") ?: 0L,
                    )
                }.sortedByDescending { it.createdAt }
            }
        mealsReg = col.collection("meals").whereGreaterThanOrEqualTo("day", today - 2)
            .addSnapshotListener { snap, _ ->
                snap ?: return@addSnapshotListener
                _meals.value = snap.documents.associate { d ->
                    @Suppress("UNCHECKED_CAST")
                    d.id to (d.get("uids") as? List<String>).orEmpty()
                }
            }
    }

    // ---------- 연결 ----------

    /** 짝꿍 코드 입력. 둘 다 서로의 코드를 넣으면 연결 */
    suspend fun requestPair(rawCode: String): String {
        val me = Cloud.uid()
        val myName = Cloud.profile.value?.nickname ?: "나"
        val code = rawCode.trim().uppercase()
        val puid = db.collection("codes").document(code).get().await().getString("uid")
            ?: throw IllegalArgumentException("그런 코드는 없다냥")
        if (puid == me) throw IllegalArgumentException("그건 내 코드다냥!")
        val now = System.currentTimeMillis()
        db.collection("coupleRequests").document(me)
            .set(mapOf("partner" to puid, "name" to myName, "at" to now)).await()
        val theirs = runCatching { db.collection("coupleRequests").document(puid).get().await() }.getOrNull()
        if (theirs?.getString("partner") == me) {
            val members = listOf(me, puid).sorted()
            db.collection("couples").document(members.joinToString("_")).set(
                mapOf(
                    "members" to members,
                    "names" to mapOf(me to myName, puid to (theirs.getString("name") ?: "짝꿍")),
                    "settings" to CoupleSettings().toMap(),
                    "since" to now,
                )
            ).await()
            _waitingFor.value = null
            return "연결됐다냥! 이제 같은 가계부를 써요 💕"
        }
        _waitingFor.value = puid
        return "요청 보냈다냥. 짝꿍도 내 코드를 입력하면 연결돼요"
    }

    suspend fun unpair() {
        val c = _couple.value ?: return
        runCatching { db.collection("coupleRequests").document(c.me).delete().await() }
        db.collection("couples").document(c.id).delete().await()
        app?.let { CoupleLocal.clear(it); CoupleAlarms.cancel(it) }
        _couple.value = null
        detachData()
    }

    fun updateSettings(s: CoupleSettings) {
        val c = _couple.value ?: return
        _couple.value = c.copy(settings = s)
        app?.let { CoupleLocal.save(it, c.copy(settings = s)); CoupleAlarms.scheduleNext(it); CoupleAlarms.checkNow(it) }
        db.collection("couples").document(c.id).update("settings", s.toMap())
    }

    // ---------- 기록 ----------

    /** 기록 추가. 끼니 기록이면 meals 문서도 같이 써서 둘 다 잠금이 풀린다 (오프라인이면 나중에 전송) */
    fun addEntry(
        info: CoupleInfo, day: Long, amount: Long, category: String, memo: String,
        meal: Meal?, delivery: Boolean, payer: String,
    ) {
        val col = db.collection("couples").document(info.id)
        val now = System.currentTimeMillis()
        val b = db.batch()
        b.set(
            col.collection("entries").document(),
            mapOf(
                "day" to day, "amount" to amount, "category" to category, "memo" to memo.trim(),
                "meal" to (meal?.key ?: ""), "delivery" to delivery, "payer" to payer,
                "author" to info.me, "createdAt" to now,
            )
        )
        if (meal != null) {
            b.set(
                col.collection("meals").document(mealKey(day, meal)),
                mapOf("day" to day, "meal" to meal.key, "uids" to FieldValue.arrayUnion(info.me), "at" to now),
                SetOptions.merge(),
            )
        }
        b.commit()
    }

    fun updateEntry(info: CoupleInfo, e: CoupleEntry) {
        db.collection("couples").document(info.id).collection("entries").document(e.id).update(
            mapOf(
                "day" to e.day, "amount" to e.amount, "category" to e.category, "memo" to e.memo.trim(),
                "delivery" to e.delivery, "payer" to e.payer,
            )
        )
    }

    fun deleteEntry(info: CoupleInfo, e: CoupleEntry) {
        val col = db.collection("couples").document(info.id)
        col.collection("entries").document(e.id).delete()
        val meal = Meal.of(e.meal) ?: return
        val others = _entries.value.any { it.id != e.id && it.day == e.day && it.meal == e.meal }
        if (!others) col.collection("meals").document(mealKey(e.day, meal)).delete()
    }

    fun logEmergency(info: CoupleInfo, day: Long, meal: Meal) {
        db.collection("couples").document(info.id).collection("events").add(
            mapOf("type" to "emergency", "by" to info.me, "day" to day, "meal" to meal.key, "at" to System.currentTimeMillis())
        )
    }

    /** 그 끼니가 풀릴 만큼 기록됐는지 (규칙: 한 명만 적어도 / 각자) */
    fun unlocked(uids: List<String>?, info: CoupleInfo): Boolean =
        uids != null && (if (info.settings.unlockEither) uids.isNotEmpty() else info.me in uids)

    /** 알림 직전 확인용 (리시버에서). 확인 못 하면 null */
    suspend fun isMealRecordedRemote(info: CoupleInfo, day: Long, meal: Meal): Boolean? = runCatching {
        val d = db.collection("couples").document(info.id).collection("meals").document(mealKey(day, meal)).get().await()
        @Suppress("UNCHECKED_CAST")
        unlocked(if (d.exists()) (d.get("uids") as? List<String>).orEmpty() else null, info)
    }.getOrNull()
}

/** 앱이 꺼져 있어도 알람·잠금이 동작하도록 기기에 저장해 두는 커플 정보 */
object CoupleLocal {
    private const val P = "nabi_couple"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE)

    fun save(ctx: Context, c: CoupleInfo) {
        prefs(ctx).edit()
            .putString("id", c.id).putString("me", c.me).putString("partner", c.partner)
            .putString("names", JSONObject(c.names as Map<*, *>).toString())
            .putString("settings", encodeSettings(c.settings))
            .putLong("since", c.since)
            .apply()
    }

    fun load(ctx: Context): CoupleInfo? {
        val p = prefs(ctx)
        val id = p.getString("id", null) ?: return null
        return CoupleInfo(
            id = id,
            me = p.getString("me", null) ?: return null,
            partner = p.getString("partner", null) ?: return null,
            names = runCatching { jsonToMap(JSONObject(p.getString("names", "{}")!!)).mapValues { it.value.toString() } }
                .getOrDefault(emptyMap()),
            settings = runCatching { decodeSettings(p.getString("settings", "{}")!!) }
                .getOrDefault(CoupleSettings()),
            since = p.getLong("since", 0L),
        )
    }

    fun clear(ctx: Context) = prefs(ctx).edit().clear().apply()

    fun encodeSettings(s: CoupleSettings): String = JSONObject(s.toMap()).toString()

    fun decodeSettings(json: String): CoupleSettings = CoupleSettings.from(jsonToMap(JSONObject(json)))

    /** JSON → Map/List (배열도 List로 바꿔야 요일별 설정·알림 분이 제대로 읽힘) */
    private fun jsonToMap(o: JSONObject): Map<String, Any?> =
        o.keys().asSequence().associateWith { k -> unwrap(o.get(k)) }

    private fun unwrap(v: Any?): Any? = when (v) {
        is JSONObject -> jsonToMap(v)
        is org.json.JSONArray -> (0 until v.length()).map { unwrap(v.get(it)) }
        JSONObject.NULL -> null
        else -> v
    }

    // ---- 긴급 해제 (하루 1회) ----
    fun emergencyUsed(ctx: Context, day: Long): Int = prefs(ctx).getInt("emg_$day", 0)

    fun useEmergency(ctx: Context, day: Long, meal: Meal) {
        prefs(ctx).edit()
            .putInt("emg_$day", emergencyUsed(ctx, day) + 1)
            .putBoolean("released_${day}_${meal.key}", true)
            .apply()
    }

    /** 마지막 잠금 시도 결과 (커플 탭에 보여줌) */
    fun setLockStatus(ctx: Context, text: String) {
        val t = java.text.SimpleDateFormat("HH:mm", java.util.Locale.KOREA).format(java.util.Date())
        prefs(ctx).edit().putString("lockStatus", "$t $text").apply()
    }

    fun lockStatus(ctx: Context): String? = prefs(ctx).getString("lockStatus", null)

    fun released(ctx: Context, day: Long, meal: Meal): Boolean =
        prefs(ctx).getBoolean("released_${day}_${meal.key}", false)
}
