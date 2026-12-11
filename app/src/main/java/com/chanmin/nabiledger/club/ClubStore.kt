package com.chanmin.nabiledger.club

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** 장부 하나에 딸린 데이터 */
data class BookData(
    val txns: List<ClubTxn> = emptyList(),
    val members: List<ClubMember> = emptyList(),
    val rules: List<LearnedRule> = emptyList(),
    val unread: List<UnreadNotice> = emptyList(),
) {
    val questions get() = txns.filter { it.status == TxnStatus.QUESTION }
}

/**
 * 모임 장부 저장소. filesDir/club/ 아래에만 저장 (백업 제외: res/xml/*_rules.xml).
 *   club/books.json
 *   club/{bookId}/txns.json · members.json · rules.json · unread.json
 * 네트워크로 나가는 코드는 이 패키지에 없다 (ClubPrivacyTest).
 */
object ClubStore {
    private var root: File? = null

    private val _books = MutableStateFlow<List<ClubBook>>(emptyList())
    val books: StateFlow<List<ClubBook>> = _books.asStateFlow()

    private val _data = MutableStateFlow<Map<String, BookData>>(emptyMap())
    val data: StateFlow<Map<String, BookData>> = _data.asStateFlow()

    @Synchronized
    fun init(ctx: Context) {
        if (root != null) return
        val dir = File(ctx.applicationContext.filesDir, "club").apply { mkdirs() }
        root = dir
        val books = readArray(File(dir, "books.json")).mapNotNull { runCatching { ClubBook.fromJson(it) }.getOrNull() }
        _books.value = books
        _data.value = books.associate { it.id to load(it.id) }
    }

    private fun bookDir(id: String) = File(root!!, id).apply { mkdirs() }

    private fun readArray(f: File): List<JSONObject> = try {
        if (!f.exists()) emptyList() else JSONArray(f.readText()).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
    } catch (e: Exception) {
        emptyList()
    }

    private fun writeArray(f: File, items: List<JSONObject>) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(JSONArray(items).toString())
        if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() }
    }

    private fun load(id: String): BookData {
        val d = bookDir(id)
        return BookData(
            txns = readArray(File(d, "txns.json")).mapNotNull { runCatching { ClubTxn.fromJson(it) }.getOrNull() },
            members = readArray(File(d, "members.json")).mapNotNull { runCatching { ClubMember.fromJson(it) }.getOrNull() },
            rules = readArray(File(d, "rules.json")).mapNotNull { LearnedRule.fromJson(it) },
            unread = readArray(File(d, "unread.json")).mapNotNull { runCatching { UnreadNotice.fromJson(it) }.getOrNull() },
        )
    }

    private fun save(id: String, b: BookData) {
        val d = bookDir(id)
        writeArray(File(d, "txns.json"), b.txns.map { it.toJson() })
        writeArray(File(d, "members.json"), b.members.map { it.toJson() })
        writeArray(File(d, "rules.json"), b.rules.map { it.toJson() })
        writeArray(File(d, "unread.json"), b.unread.map { it.toJson() })
        _data.value = _data.value + (id to b)
    }

    fun get(id: String): BookData = _data.value[id] ?: BookData()

    @Synchronized
    private fun edit(id: String, f: (BookData) -> BookData) = save(id, f(get(id)))

    // ---------- 장부 ----------

    @Synchronized
    fun saveBook(b: ClubBook) {
        val list = _books.value.filterNot { it.id == b.id } + b
        writeArray(File(root!!, "books.json"), list.map { it.toJson() })
        _books.value = list.sortedBy { it.createdAt }
        if (_data.value[b.id] == null) save(b.id, BookData())
    }

    /** 장부 삭제: 거래·회원·규칙·질문함·읽지 못한 알림까지 전부 지움 */
    @Synchronized
    fun deleteBook(id: String) {
        val list = _books.value.filterNot { it.id == id }
        writeArray(File(root!!, "books.json"), list.map { it.toJson() })
        File(root!!, id).deleteRecursively()
        _books.value = list
        _data.value = _data.value - id
    }

    // ---------- 거래 ----------

    /** 같은 원문 알림이 12시간 안에 이미 들어왔는지 */
    fun seen(id: String, rawHash: Int, at: Long): Boolean {
        val b = get(id)
        val win = 12 * 60 * 60 * 1000L
        return b.txns.any { it.rawHash == rawHash && rawHash != 0 && kotlin.math.abs(it.at - at) < win } ||
            b.unread.any { it.id == "u$rawHash" && kotlin.math.abs(it.at - at) < win }
    }

    fun addTxn(id: String, t: ClubTxn) = edit(id) { it.copy(txns = it.txns + t) }
    fun updateTxn(id: String, t: ClubTxn) = edit(id) { b -> b.copy(txns = b.txns.map { if (it.id == t.id) t else it }) }
    fun deleteTxn(id: String, txnId: String) = edit(id) { b -> b.copy(txns = b.txns.filterNot { it.id == txnId }) }

    fun addUnread(id: String, u: UnreadNotice) = edit(id) { b -> b.copy(unread = (b.unread + u).takeLast(100)) }
    fun removeUnread(id: String, uid: String) = edit(id) { b -> b.copy(unread = b.unread.filterNot { it.id == uid }) }

    fun setMembers(id: String, members: List<ClubMember>) {
        edit(id) { it.copy(members = members.distinctBy { m -> m.name.trim() }) }
        reclassifyQuestions(id)
    }

    fun addRule(id: String, r: LearnedRule) {
        edit(id) { b -> b.copy(rules = listOf(r) + b.rules.filterNot { it.counterpart == r.counterpart && it.memoKeyword == r.memoKeyword && it.income == r.income }) }
        reclassifyQuestions(id)
    }

    fun deleteRule(id: String, r: LearnedRule) = edit(id) { b -> b.copy(rules = b.rules - r) }

    /** 회원 명단·규칙이 바뀌면 질문함에 남은 것들을 다시 분류 */
    fun reclassifyQuestions(id: String) {
        val book = _books.value.firstOrNull { it.id == id } ?: return
        edit(id) { b ->
            b.copy(txns = b.txns.map { t ->
                if (t.status != TxnStatus.QUESTION) t else {
                    val c = ClubClassifier.classify(t.income, t.amount, t.counterpart, t.memo, LocalDate.ofEpochDay(t.day), book, b.members, b.rules)
                    t.copy(category = c.category, label = c.label, months = c.months,
                        status = if (c.question) TxnStatus.QUESTION else TxnStatus.DONE, suggestion = c.suggestion)
                }
            })
        }
    }

    fun newId(): String = java.util.UUID.randomUUID().toString().take(12)
}
