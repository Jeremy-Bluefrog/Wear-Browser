package com.kuo.wearbrowser.phone

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import java.util.Locale
import java.util.UUID

private const val PATH_OPEN_URL = "/wear-browser/open-url"
private const val PATH_BOOKMARKS = "/wear-browser/bookmarks"
private const val PREFS = "phone_companion"
private const val KEY_BOOKMARKS = "bookmarks"
private const val KEY_LAST_SENT = "last_sent_bookmarks"
private const val KEY_TOMBSTONE_CURSOR = "tombstone_rotation_cursor"
private const val KEY_CLAMP_FORCED = "clamp_forced_at"
private const val KEY_PENDING_SHARE_URL = "pending_share_url"
private const val KEY_PENDING_SHARE_TOKEN = "pending_share_token"
private const val KEY_HANDLED_SHARE_TOKEN = "handled_share_token"
private const val KEY_STATE_SHARE_TOKEN = "state_share_token"

/** 與手錶端一致的同步上限：書籤 100 筆、墓碑單次送出 500 筆分開計算，
 * 總量以 Parcel 估計壓在約 90KB（Data Layer 單筆上限約 100KB）。
 * 墓碑「儲存/合併」上限另外提高到 2000 筆：save/merge 不先丟最舊墓碑，
 * 避免靜默淘汰讓已刪除書籤復活；單次 encode 只送最新一批（或輪替一批），
 * 送不完以 truncated 回報提示部分同步，byte 預算照樣守門。 */
private const val MAX_BOOKMARKS = 100
private const val MAX_TOMBSTONES = 500
private const val MAX_STORED_TOMBSTONES = 2000
private const val MAX_SYNC_PARCEL_BYTES = 90 * 1024
private const val PARCEL_LINE_OVERHEAD_BYTES = 8
private const val SYNC_PAYLOAD_BASE_BYTES = 128
private const val TOMBSTONE_RETENTION_MS = 90L * 24 * 60 * 60 * 1000

/** 未來時間戳偏差容忍（與手錶端一致）：容忍內只 clamp、不強制回送。 */
private const val TIMESTAMP_CLAMP_TOLERANCE_MS = 5 * 60 * 1000L

/** 同一 identity 已強制回送 clamp 值後的抑制期，避免時鐘持續偏差時
 * 兩端無限互送（與手錶端一致）。 */
private const val CLAMP_FORCE_SUPPRESS_MS = 24L * 60 * 60 * 1000
private const val MAX_CLAMP_FORCED_KEYS = 200

/**
 * DataMap 以 Parcel 序列化，String 是 UTF-16：每行成本約
 * 2 * length + overhead，不能用 UTF-8 byte 數估（ASCII URL 在 Parcel
 * 裡是 2 bytes/字，用 UTF-8 估會低估一半、可能超過 100KB 上限）。
 */
private fun parcelLineBytes(line: String): Int =
    line.length * 2 + PARCEL_LINE_OVERHEAD_BYTES

/** 同 process 內書籤讀-合併-寫互斥：前景 Activity 與同步服務不互相覆寫。 */
private val bookmarksLock = Any()

/** 前景 Activity 註冊的刷新回呼；服務合併完新資料時通知即時重繪。 */
@Volatile
private var onBookmarksChanged: (() -> Unit)? = null

private data class PhoneBookmark(val title: String, val url: String, val updatedAt: Long)

/**
 * Identity key 與手錶端 UrlTools.identityKey 同規則：scheme/host 小寫、
 * 預設 port 省略、空 path 等於 "/"；顯示 URL 保留原值。
 * 手機模組不依賴手錶模組，故在此複寫一份，改規則時兩邊要一起改。
 */
private fun identityKey(url: String): String {
    val value = url.trim()
    val schemeEnd = value.indexOf("://")
    if (schemeEnd <= 0) return value
    val scheme = value.substring(0, schemeEnd).lowercase(Locale.ROOT)
    val rest = value.substring(schemeEnd + 3)
    val authorityEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
        .let { if (it < 0) rest.length else it }
    val authority = rest.substring(0, authorityEnd)
    val tail = rest.substring(authorityEnd)
    if (authority.isEmpty()) return value
    val userInfo = authority.substringBeforeLast('@', "")
    val hostPort = authority.substringAfterLast('@')
    val host: String
    var port: Int? = null
    if (hostPort.startsWith("[")) {
        val close = hostPort.indexOf(']')
        if (close < 0) return value
        host = hostPort.substring(0, close + 1).lowercase(Locale.ROOT)
        val portPart = hostPort.substring(close + 1)
        if (portPart.isNotEmpty()) {
            if (!portPart.startsWith(":")) return value
            port = portPart.drop(1).toIntOrNull() ?: return value
        }
    } else {
        val colon = hostPort.lastIndexOf(':')
        val portPart = if (colon >= 0) hostPort.substring(colon + 1) else ""
        if (colon >= 0 && portPart.isNotEmpty() && portPart.all { it.isDigit() }) {
            host = hostPort.substring(0, colon).lowercase(Locale.ROOT)
            port = portPart.toIntOrNull() ?: return value
        } else {
            host = hostPort.lowercase(Locale.ROOT)
        }
    }
    if (host.isEmpty()) return value
    val isDefaultPort = (scheme == "http" && port == 80) ||
        (scheme == "https" && port == 443)
    val pathAndRest = when {
        tail.isEmpty() -> "/"
        tail.startsWith("?") || tail.startsWith("#") -> "/$tail"
        else -> tail
    }
    return buildString {
        append(scheme).append("://")
        if (userInfo.isNotEmpty()) append(userInfo).append('@')
        append(host)
        if (port != null && !isDefaultPort) append(':').append(port)
        append(pathAndRest)
    }
}

private fun isWebUrl(url: String): Boolean {
    if (url.isBlank() || url.any { it <= ' ' || it == '\u007F' }) return false
    val scheme = url.substringBefore("://", "").lowercase(Locale.ROOT)
    if (scheme != "http" && scheme != "https") return false
    val authority = url.substringAfter("://")
        .substringBefore('/').substringBefore('?').substringBefore('#')
        .substringAfterLast('@')
    val host = if (authority.startsWith("[")) {
        authority.substringBefore(']').removePrefix("[")
    } else {
        authority.substringBefore(':')
    }
    return host.isNotBlank()
}

/** 解析同步行：書籤與墓碑分開回傳；未來時間壓到現在、墓碑丟棄 90 天前、
 * 同 identity 只留最新（書籤同時間戳時後出現的優先，讓合併能收斂）。
 * 墓碑保留到儲存上限 2000 筆，不在解析/合併階段先丟最舊墓碑。
 * [futureAllowanceMs] 只給本地「同毫秒刪除後重加」的 +1ms 時間戳用，
 * 讓它不被 clamp 回墓碑的 deletedAt 而被舊墓碑濾掉。 */
private fun parseLines(
    lines: List<String>,
    futureAllowanceMs: Long = 0,
): Pair<List<PhoneBookmark>, Map<String, Long>> {
    val now = System.currentTimeMillis() + futureAllowanceMs
    val bookmarks = LinkedHashMap<String, PhoneBookmark>()
    val tombstones = HashMap<String, Pair<String, Long>>()
    for (line in lines) {
        val parts = line.split("\t")
        if (parts.size < 2) continue
        val url = parts[1].trim()
        if (!isWebUrl(url)) continue
        val identity = identityKey(url)
        if (parts.size >= 4 && parts[3].trim() == "deleted") {
            val deletedAt = (parts[2].toLongOrNull() ?: continue)
                .coerceIn(0L, now)
            if (deletedAt < System.currentTimeMillis() - TOMBSTONE_RETENTION_MS) continue
            val existing = tombstones[identity]
            if (existing == null || deletedAt > existing.second) {
                tombstones[identity] = url to deletedAt
            }
        } else {
            val page = PhoneBookmark(
                title = parts[0].take(200),
                url = url,
                updatedAt = (parts.getOrNull(2)?.toLongOrNull() ?: 0L)
                    .coerceIn(0L, now),
            )
            val existing = bookmarks[identity]
            if (existing == null || page.updatedAt >= existing.updatedAt) {
                bookmarks[identity] = page
            }
        }
    }
    return bookmarks.values.sortedByDescending { it.updatedAt }.take(MAX_BOOKMARKS) to
        tombstones.values.sortedByDescending { it.second }.take(MAX_STORED_TOMBSTONES)
            .associate { it.first to it.second }
}

/** 合併兩份同步資料（本地 ∪ 遠端），套用墓碑、上限與時間壓正；
 * 回傳可直接儲存/送出的行。合併而非整份取代，避免覆寫對端最新資料。 */
private fun mergeLines(
    local: List<String>,
    remote: List<String>,
    localFutureAllowanceMs: Long = 0,
): List<String> {
    val (localPages, localTombstones) = parseLines(local, localFutureAllowanceMs)
    val (remotePages, remoteTombstones) = parseLines(remote)
    // 墓碑同 identity 取最大 deletedAt。
    val tombstoneByIdentity = HashMap<String, Pair<String, Long>>()
    for ((url, deletedAt) in localTombstones.entries + remoteTombstones.entries) {
        val identity = identityKey(url)
        val existing = tombstoneByIdentity[identity]
        if (existing == null || deletedAt > existing.second) {
            tombstoneByIdentity[identity] = url to deletedAt
        }
    }
    // 書籤同 identity 取最新；同時間戳遠端優先（收斂到對端寫法，不來回跳）。
    val pageByIdentity = LinkedHashMap<String, PhoneBookmark>()
    for (page in localPages + remotePages) {
        val identity = identityKey(page.url)
        val existing = pageByIdentity[identity]
        if (existing == null || page.updatedAt >= existing.updatedAt) {
            pageByIdentity[identity] = page
        }
    }
    val pages = pageByIdentity.entries
        .filter { (identity, page) ->
            (tombstoneByIdentity[identity]?.second ?: Long.MIN_VALUE) < page.updatedAt
        }
        .map { it.value }
        .sortedByDescending { it.updatedAt }
        .take(MAX_BOOKMARKS)
    val tombstones = tombstoneByIdentity.values
        .sortedByDescending { it.second }
        .take(MAX_STORED_TOMBSTONES)
    return pages.map { "${it.title}\t${it.url}\t${it.updatedAt}" } +
        tombstones.map { (url, deletedAt) -> "\t$url\t$deletedAt\tdeleted" }
}

/**
 * 需要強制回送 clamp 值的行 key（"bookmark|<identity>" /
 * "deleted|<identity>"）：時間戳為負數，或未來偏差超過容忍值。
 * 大偏差仍回送一次讓對端壓正（刪除不復活）；小偏差只在本端 clamp。
 * 以 identity 去重不用原始時間戳：對端 encode 把遠未來壓成送出當下時
 * 原始時間戳每輪都不同，用時間戳去重擋不住 ping-pong。與手錶端同規則。
 */
private fun timestampClampForceKeys(
    lines: List<String>,
    now: Long = System.currentTimeMillis(),
): Set<String> = lines.mapNotNull { line ->
    val parts = line.split("\t")
    if (parts.size < 3 || !isWebUrl(parts[1].trim())) return@mapNotNull null
    val timestamp = parts[2].toLongOrNull() ?: return@mapNotNull null
    if (timestamp >= 0 && timestamp <= now + TIMESTAMP_CLAMP_TOLERANCE_MS) {
        return@mapNotNull null
    }
    val kind = if (parts.size >= 4 && parts[3].trim() == "deleted") {
        "deleted"
    } else {
        "bookmark"
    }
    "$kind|${identityKey(parts[1].trim())}"
}.toSet()

/** 本次真正要強制回送的 clamp key：扣掉抑制期內已回送過的。 */
private fun clampKeysToForce(
    lines: List<String>,
    lastForcedAt: Map<String, Long>,
    now: Long = System.currentTimeMillis(),
): Set<String> = timestampClampForceKeys(lines, now).filter { key ->
    val last = lastForcedAt[key]
    last == null || now - last >= CLAMP_FORCE_SUPPRESS_MS
}.toSet()

/** 已強制回送 clamp 值的 key -> 時間（持久化，程序死亡後仍去重）。 */
private fun loadClampForcedAt(context: Context): Map<String, Long> {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(KEY_CLAMP_FORCED, null) ?: return emptyMap()
    return raw.lines().mapNotNull { line ->
        val parts = line.split("\t", limit = 2)
        val at = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
        val key = parts.getOrNull(1)?.takeIf { it.isNotBlank() }
            ?: return@mapNotNull null
        key to at
    }.toMap()
}

private fun recordClampForced(context: Context, keys: Set<String>, now: Long) {
    if (keys.isEmpty()) return
    val merged = LinkedHashMap(loadClampForcedAt(context))
    keys.forEach { merged[it] = now }
    val kept = merged.entries.sortedByDescending { it.value }
        .take(MAX_CLAMP_FORCED_KEYS)
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        .putString(KEY_CLAMP_FORCED, kept.joinToString("\n") { (key, at) -> "$at\t$key" })
        .commit()
}

/** 內容比對（identity+標題+時間 / identity+deletedAt），順序與寫法差異不算不同。 */
private fun sameContent(a: List<String>, b: List<String>): Boolean {
    fun keyed(lines: List<String>): Pair<Map<String, Pair<String, Long>>, Map<String, Long>> {
        val (pages, tombstones) = parseLines(lines)
        return pages.associate {
            identityKey(it.url) to (it.title to it.updatedAt)
        } to tombstones.entries.associate { identityKey(it.key) to it.value }
    }
    return keyed(a) == keyed(b)
}

/** applyByteBudget 結果；[nextTombstoneCursor] 供手動同步輪替墓碑批次。 */
private data class BudgetedPayload(
    val lines: ArrayList<String>,
    val truncated: Boolean,
    val nextTombstoneCursor: Int,
)

/**
 * 送出前的 byte 預算（Parcel 估計，UTF-16）：先保留給墓碑（墓碑總量與
 * 總預算 1/4 取小，但至少夠本批第一筆送得出去的墓碑），書籤只能用
 * 保留額以外的部分，書籤再多也不能把墓碑餓死；逐筆跳過超大項目保留
 * 其他筆。筆數超過單次上限（書籤 100 / 墓碑 500）被略過也算截斷，
 * 不靜默假裝全送出。墓碑儲存上限 2000、單次送 500：最新一筆永遠送出，
 * [tombstoneRotationStart] 輪替其餘批次，較舊墓碑不餓死。
 * 與手錶端 encodeBookmarksDetailed 同規則。
 */
private fun applyByteBudget(
    lines: List<String>,
    tombstoneRotationStart: Int = 0,
): BudgetedPayload {
    // +1ms 容忍保留「同毫秒刪除後重加」的時間戳，不被 clamp 回 deletedAt。
    val (pages, tombstones) = parseLines(lines, futureAllowanceMs = 1)
    // parseLines 已套儲存上限，這裡數原始 distinct 筆數偵測單次送出截斷。
    val distinctBookmarks = HashSet<String>()
    val distinctTombstones = HashSet<String>()
    for (line in lines) {
        val parts = line.split("\t")
        if (parts.size < 2 || !isWebUrl(parts[1].trim())) continue
        if (parts.size >= 4 && parts[3].trim() == "deleted") {
            distinctTombstones.add(identityKey(parts[1].trim()))
        } else {
            distinctBookmarks.add(identityKey(parts[1].trim()))
        }
    }
    var truncated = distinctBookmarks.size > MAX_BOOKMARKS ||
        distinctTombstones.size > MAX_TOMBSTONES
    val tombstoneEntries = tombstones.entries.sortedByDescending { it.value }
    val restTombstones = tombstoneEntries.drop(1)
    val rotationStart = if (restTombstones.size <= MAX_TOMBSTONES - 1) {
        0
    } else {
        ((tombstoneRotationStart % restTombstones.size) + restTombstones.size) %
            restTombstones.size
    }
    val tombstoneWindow = if (restTombstones.size <= MAX_TOMBSTONES - 1) {
        tombstoneEntries
    } else {
        listOf(tombstoneEntries.first()) + (0 until MAX_TOMBSTONES - 1).map {
            restTombstones[(rotationStart + it) % restTombstones.size]
        }
    }
    val nextTombstoneCursor = when {
        restTombstones.size <= MAX_TOMBSTONES - 1 -> 0
        rotationStart + MAX_TOMBSTONES - 1 >= restTombstones.size -> 0
        else -> rotationStart + MAX_TOMBSTONES - 1
    }
    val tombstoneLines = tombstoneWindow.map { (url, deletedAt) ->
        val line = "\t$url\t$deletedAt\tdeleted"
        line to parcelLineBytes(line)
    }
    val tombstoneReserve = if (tombstoneLines.isEmpty()) {
        0
    } else {
        // 本批第一筆本身就超過總預算時送不出去，不為它扣光書籤預算。
        val firstSendable = tombstoneLines.firstOrNull {
            it.second <= MAX_SYNC_PARCEL_BYTES
        }?.second ?: 0
        maxOf(
            minOf(tombstoneLines.sumOf { it.second }, MAX_SYNC_PARCEL_BYTES / 4),
            firstSendable,
        ).coerceAtMost(MAX_SYNC_PARCEL_BYTES)
    }
    val bookmarkBudget = MAX_SYNC_PARCEL_BYTES - tombstoneReserve
    val out = ArrayList<String>()
    var usedBytes = SYNC_PAYLOAD_BASE_BYTES
    for (page in pages) {
        val line = "${page.title}\t${page.url}\t${page.updatedAt}"
        val lineBytes = parcelLineBytes(line)
        if (usedBytes + lineBytes > bookmarkBudget) {
            truncated = true
            continue
        }
        usedBytes += lineBytes
        out.add(line)
    }
    for ((line, lineBytes) in tombstoneLines) {
        if (usedBytes + lineBytes > MAX_SYNC_PARCEL_BYTES) {
            truncated = true
            continue
        }
        usedBytes += lineBytes
        out.add(line)
    }
    return BudgetedPayload(out, truncated, nextTombstoneCursor)
}

private fun loadStoredLines(context: Context): List<String> =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(KEY_BOOKMARKS, "")
        ?.lines()?.filter { it.isNotBlank() } ?: emptyList()

private fun saveStoredLines(
    context: Context,
    lines: List<String>,
    localFutureAllowanceMs: Long = 0,
) {
    // 儲存前先正規化：書籤 100 + 墓碑儲存上限 2000 分開計算、去重、壓未來時間。
    // 書籤與墓碑在同一份字串、同一 editor 一次 commit 原子落地（手機端
    // 無 generation），程序被殺時不會只存到一半讓已刪除書籤復活。
    val normalized = mergeLines(lines, emptyList(), localFutureAllowanceMs)
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        .putString(KEY_BOOKMARKS, normalized.joinToString("\n")).commit()
}

/**
 * 送出書籤到手錶。[onlyIfChanged] 用於合併後自動回送：內容與上次送出相同
 * 就跳過，避免截斷差異造成兩端來回回送；手動操作不要開。
 * 手動送出依持久化游標輪替墓碑批次並在成功後推進，較舊墓碑不餓死；
 * 自動回送固定送最新一批、不動游標。
 */
private fun pushBookmarks(
    context: Context,
    lines: List<String>,
    onlyIfChanged: Boolean = false,
    onResult: ((success: Boolean, truncated: Boolean) -> Unit)? = null,
) {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val rotationStart = if (onlyIfChanged) {
        0
    } else {
        prefs.getInt(KEY_TOMBSTONE_CURSOR, 0)
    }
    val budgeted = applyByteBudget(lines, rotationStart)
    val payload = budgeted.lines
    val truncated = budgeted.truncated
    val payloadText = payload.joinToString("\n")
    if (onlyIfChanged && prefs.getString(KEY_LAST_SENT, null) == payloadText) {
        onResult?.invoke(true, truncated)
        return
    }
    val request = PutDataMapRequest.create(PATH_BOOKMARKS).apply {
        dataMap.putStringArrayList("bookmarks", payload)
        dataMap.putLong("updatedAt", System.currentTimeMillis())
    }.asPutDataRequest().setUrgent()
    Wearable.getDataClient(context.applicationContext).putDataItem(request)
        .addOnSuccessListener {
            val editor = prefs.edit().putString(KEY_LAST_SENT, payloadText)
            if (!onlyIfChanged) {
                editor.putInt(KEY_TOMBSTONE_CURSOR, budgeted.nextTombstoneCursor)
            }
            editor.apply()
            onResult?.invoke(true, truncated)
        }
        .addOnFailureListener { onResult?.invoke(false, truncated) }
}

/**
 * Minimal phone companion for the watch browser: share/send a URL to the
 * watch, and view/add/delete bookmarks synced with the watch over Data Layer.
 * Same package name + signing key as the watch app (Data Layer requirement).
 */
class PhoneActivity : Activity() {
    private lateinit var urlInput: EditText
    private lateinit var bookmarkContainer: LinearLayout
    private var bookmarks: List<String> = emptyList()

    /** 本次分享的 token（存進 savedInstanceState，重建時認得同一筆分享）。 */
    private var currentShareToken: String? = null

    /** 本 instance 已嘗試送出的分享 token，避免 onCreate 後 onResume 重送。 */
    private val attemptedShareTokens = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bookmarks = synchronized(bookmarksLock) { loadStoredLines(this) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        root.addView(TextView(this).apply {
            text = "腕上瀏覽器手機端"
            textSize = 24f
        })
        root.addView(TextView(this).apply {
            text = "把連結傳送到手錶開啟；書籤與手錶雙向同步。也可以從其他 App 分享連結到這裡。"
        })
        urlInput = EditText(this).apply { hint = "https://…" }
        root.addView(urlInput)
        root.addView(Button(this).apply {
            text = "傳送到手錶開啟"
            setOnClickListener {
                sendUrl(urlInput.text.toString()) { full ->
                    // 手動送出同一連結也算完成待送分享，不再補送。
                    val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    val pendingUrl = prefs.getString(KEY_PENDING_SHARE_URL, null)
                    val pendingToken = prefs.getString(KEY_PENDING_SHARE_TOKEN, null)
                    if (pendingToken != null &&
                        pendingUrl?.let { normalizePhoneUrl(it) } == full
                    ) {
                        markShareHandled(pendingToken)
                    }
                }
            }
        })
        root.addView(Button(this).apply {
            text = "加入書籤並同步到手錶"
            setOnClickListener { addBookmark() }
        })
        bookmarkContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(ScrollView(this).apply {
            addView(bookmarkContainer)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f,
            )
        })
        setContentView(root)
        renderBookmarks()
        // 分享不靠 savedInstanceState 守門：待送分享持久化在 prefs，
        // 程序死亡後還原時補送未完成的、已送的不重送（見 handleShareIntent）。
        handleShareIntent(
            intent,
            restoredToken = savedInstanceState?.getString(KEY_STATE_SHARE_TOKEN),
            isNewIntent = false,
        )
        if (intent?.action != Intent.ACTION_SEND) resumePendingShare()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // onNewIntent 一律是新分享（即使同連結），給新 token。
        handleShareIntent(intent, restoredToken = null, isNewIntent = true)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        currentShareToken?.let { outState.putString(KEY_STATE_SHARE_TOKEN, it) }
    }

    override fun onResume() {
        super.onResume()
        // 前景期間服務收到同步會即時通知刷新；回到前景也重新讀一次，
        // 清單不拿過期資料去覆寫手錶最新書籤。
        onBookmarksChanged = {
            runOnUiThread {
                bookmarks = synchronized(bookmarksLock) { loadStoredLines(this) }
                if (::bookmarkContainer.isInitialized) renderBookmarks()
            }
        }
        bookmarks = synchronized(bookmarksLock) { loadStoredLines(this) }
        if (::bookmarkContainer.isInitialized) renderBookmarks()
        // 回到前景補送未完成的分享（本 instance 已嘗試過的不重送）。
        resumePendingShare()
    }

    override fun onPause() {
        if (onBookmarksChanged != null) onBookmarksChanged = null
        // 下次回前景允許再嘗試待送分享（例如手錶剛連上）。
        attemptedShareTokens.clear()
        super.onPause()
    }

    /**
     * 分享連結處理：先把待送分享（url + token）持久化 commit 再送出，
     * 成功才清待送並記已處理 token。程序在送出前/送出中死亡，還原時
     * 依 token 認得同一筆分享並補送；已送出的 token 不重送。
     * [restoredToken] 來自 savedInstanceState（重建同一筆分享）；
     * 無 token 且待送分享是同一連結，視為死亡前未完成的同一筆接續送；
     * onNewIntent 的新分享一律新 token，同連結也會再送。
     */
    private fun handleShareIntent(
        intent: Intent?,
        restoredToken: String?,
        isNewIntent: Boolean,
    ) {
        if (intent?.action != Intent.ACTION_SEND) return
        // 處理前先清 action：同一 intent 之後被重讀（回前景）不重送。
        intent.action = null
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        val url = Regex("https?://\\S+", RegexOption.IGNORE_CASE).find(text)?.value
            ?: text.trim()
        urlInput.setText(url)
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (restoredToken != null &&
            prefs.getString(KEY_HANDLED_SHARE_TOKEN, null) == restoredToken
        ) {
            currentShareToken = restoredToken
            return
        }
        val pendingUrl = prefs.getString(KEY_PENDING_SHARE_URL, null)
        val pendingToken = prefs.getString(KEY_PENDING_SHARE_TOKEN, null)
        val token = when {
            restoredToken != null -> restoredToken
            !isNewIntent && pendingToken != null && pendingUrl == url -> pendingToken
            else -> UUID.randomUUID().toString()
        }
        currentShareToken = token
        if (normalizePhoneUrl(url) == null) {
            Toast.makeText(this, "網址不正確，請檢查後再試", Toast.LENGTH_LONG).show()
            markShareHandled(token)
            return
        }
        // 先持久化待送再送：程序死亡後還原能補送，不遺失分享。
        prefs.edit()
            .putString(KEY_PENDING_SHARE_URL, url)
            .putString(KEY_PENDING_SHARE_TOKEN, token)
            .commit()
        attemptPendingShare(token, url)
    }

    /** 補送持久化的待送分享（已處理的不送、本 instance 試過的不重送）。 */
    private fun resumePendingShare() {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val token = prefs.getString(KEY_PENDING_SHARE_TOKEN, null) ?: return
        val url = prefs.getString(KEY_PENDING_SHARE_URL, null) ?: return
        if (prefs.getString(KEY_HANDLED_SHARE_TOKEN, null) == token) {
            markShareHandled(token)
            return
        }
        currentShareToken = token
        if (::urlInput.isInitialized) urlInput.setText(url)
        attemptPendingShare(token, url)
    }

    private fun attemptPendingShare(token: String, url: String) {
        if (!attemptedShareTokens.add(token)) return
        sendUrl(url) { markShareHandled(token) }
    }

    /** 標記分享已送出：清待送、記已處理 token（commit，還原不重送）。 */
    private fun markShareHandled(token: String) {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit().putString(KEY_HANDLED_SHARE_TOKEN, token)
        if (prefs.getString(KEY_PENDING_SHARE_TOKEN, null) == token) {
            editor.remove(KEY_PENDING_SHARE_URL).remove(KEY_PENDING_SHARE_TOKEN)
        }
        editor.commit()
    }

    private fun addBookmark() {
        val url = normalizePhoneUrl(urlInput.text.toString())
        if (url == null) {
            Toast.makeText(this, "網址不正確，請檢查後再試", Toast.LENGTH_LONG).show()
            return
        }
        val identity = identityKey(url)
        // 鎖內重新讀最新儲存資料再處理，不用前景過期清單覆寫。
        val updated = synchronized(bookmarksLock) {
            val stored = loadStoredLines(this)
            val (pages, tombstones) = parseLines(stored, futureAllowanceMs = 1)
            val existing = pages.firstOrNull { identityKey(it.url) == identity }
            val deletedAt = tombstones.entries
                .firstOrNull { identityKey(it.key) == identity }?.value
            // 先移除同 identity 墓碑：重新加入不能被舊墓碑濾掉。
            val withoutTombstone = stored.filterNot { line ->
                val parts = line.split("\t")
                parts.size >= 4 && parts[3].trim() == "deleted" &&
                    parts.size >= 2 && identityKey(parts[1].trim()) == identity
            }
            val lines = when {
                // 已存在且比墓碑新：保留原標題/網址/時間（no-op），只清墓碑。
                existing != null && (deletedAt == null || existing.updatedAt > deletedAt) ->
                    withoutTombstone
                // 已存在但被墓碑壓著：保留原標題，時間推到墓碑之後復活。
                existing != null -> withoutTombstone.filterNot { line ->
                    val parts = line.split("\t")
                    parts.size >= 2 && identityKey(parts[1].trim()) == identity &&
                        !(parts.size >= 4 && parts[3].trim() == "deleted")
                } + ("${existing.title.replace(Regex("[\t\r\n]+"), " ")}\t" +
                    "${existing.url}\t${deletedAt!! + 1}")
                // 全新加入：同毫秒刪除後重加時時間取 deletedAt+1，
                // 對端舊墓碑（deletedAt >= updatedAt 才濾）也擋不住。
                else -> withoutTombstone + ("${url.take(200)}\t$url\t" +
                    maxOf(
                        System.currentTimeMillis(),
                        if (deletedAt == null) 0L else deletedAt + 1,
                    ))
            }
            // +1ms 容忍讓重加時間戳不被 clamp 回 deletedAt。
            saveStoredLines(this, lines, localFutureAllowanceMs = 1)
            loadStoredLines(this)
        }
        bookmarks = updated
        renderBookmarks()
        syncBookmarks(updated)
    }

    private fun deleteBookmark(url: String) {
        val identity = identityKey(url)
        val tombstone = "\t$url\t${System.currentTimeMillis()}\tdeleted"
        val updated = synchronized(bookmarksLock) {
            // 重新讀最新資料，移除同 identity 書籤並留下墓碑同步刪除。
            val current = loadStoredLines(this).filterNot { existing ->
                val parts = existing.split("\t")
                parts.size >= 2 && identityKey(parts[1].trim()) == identity &&
                    !(parts.size >= 4 && parts[3].trim() == "deleted")
            }
            val merged = mergeLines(current, listOf(tombstone))
            saveStoredLines(this, merged)
            loadStoredLines(this)
        }
        bookmarks = updated
        renderBookmarks()
        syncBookmarks(updated)
        Toast.makeText(this, "已刪除書籤", Toast.LENGTH_SHORT).show()
    }

    private fun sendUrl(raw: String, onSuccess: ((String) -> Unit)? = null) {
        val full = normalizePhoneUrl(raw)
        if (full == null) {
            Toast.makeText(this, "網址不正確，請檢查後再試", Toast.LENGTH_LONG).show()
            return
        }
        Wearable.getNodeClient(this).connectedNodes.addOnSuccessListener { nodes ->
            if (nodes.isEmpty()) {
                Toast.makeText(this, "找不到已連接的手錶", Toast.LENGTH_LONG).show()
                return@addOnSuccessListener
            }
            // 成功才顯示已傳送；多台裝置只提示/回呼一次。
            var toasted = false
            var completed = false
            nodes.forEach { node ->
                Wearable.getMessageClient(this)
                    .sendMessage(node.id, PATH_OPEN_URL, full.toByteArray(Charsets.UTF_8))
                    .addOnSuccessListener {
                        if (!completed) {
                            completed = true
                            onSuccess?.invoke(full)
                        }
                        if (!toasted) {
                            toasted = true
                            Toast.makeText(this, "已傳送到手錶", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .addOnFailureListener {
                        if (!toasted) {
                            toasted = true
                            Toast.makeText(
                                this, "傳送失敗：${it.message}", Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
            }
        }.addOnFailureListener {
            Toast.makeText(this, "傳送失敗：${it.message}", Toast.LENGTH_LONG).show()
        }
    }

    /**
     * 正規化並驗證網址：scheme 判斷不分大小寫（HTTP:// 不會變成 https://HTTP://），
     * 無 scheme 時補 https://；host 為空或整串含空白/控制字元回傳 null。
     */
    private fun normalizePhoneUrl(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty() || value.any { it <= ' ' || it == '\u007F' }) return null
        val full = when {
            value.startsWith("http://", ignoreCase = true) ||
                value.startsWith("https://", ignoreCase = true) -> value
            value.contains("://") -> return null
            else -> "https://$value"
        }
        return full.takeIf { isWebUrl(it) }
    }

    private fun syncBookmarks(lines: List<String>) {
        pushBookmarks(this, lines) { success, truncated ->
            val message = when {
                !success -> "書籤同步失敗，請確認手錶連線"
                truncated -> "書籤部分同步（部分項目未送出）"
                else -> "書籤已同步到手錶"
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun renderBookmarks() {
        if (!::bookmarkContainer.isInitialized) return
        bookmarkContainer.removeAllViews()
        // 墓碑行（刪除紀錄）不顯示。
        val (visible, _) = parseLines(bookmarks)
        if (visible.isEmpty()) {
            bookmarkContainer.addView(TextView(this).apply {
                text = "還沒有書籤（手錶同步過來的會顯示在這裡）"
            })
            return
        }
        for (page in visible) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 16, 0, 16)
            }
            row.addView(TextView(this).apply {
                text = "${page.title}\n${page.url}"
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f,
                )
            })
            row.addView(Button(this).apply {
                text = "刪除"
                setOnClickListener { deleteBookmark(page.url) }
            })
            bookmarkContainer.addView(row)
        }
    }
}

class PhoneBookmarkService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        for (event in events) {
            if (event.type != DataEvent.TYPE_CHANGED) continue
            if (event.dataItem.uri.path != PATH_BOOKMARKS) continue
            val lines = DataMapItem.fromDataItem(event.dataItem).dataMap
                .getStringArrayList("bookmarks") ?: continue
            // 與本地合併而非整份取代：手錶截斷送出的清單不會清掉手機書籤，
            // 手機本地新增/墓碑也不會被手錶舊資料覆寫。
            val merged = synchronized(bookmarksLock) {
                val result = mergeLines(loadStoredLines(this), lines)
                saveStoredLines(this, result)
                loadStoredLines(this)
            }
            // 前景 Activity 即時刷新，不拿過期清單操作。
            onBookmarksChanged?.invoke()
            // 合併結果與收到內容不同時回送讓兩端收斂；內容相同不回送，
            // 且 onlyIfChanged 以內容差異防迴圈。例外：收到大偏差未來
            // 時間戳被 clamp 時與原始遠端其實不同，強制回送 clamp 後的
            // 值一次（不走 onlyIfChanged）讓對端壓正、刪除不復活；但
            // 小偏差只 clamp 不回送，同一 identity 已強制回送過的在抑制
            // 期內不重送，兩端時鐘持續偏差時不無限 ping-pong。
            val now = System.currentTimeMillis()
            val clampKeys = clampKeysToForce(lines, loadClampForcedAt(this), now)
            val clampedRemote = clampKeys.isNotEmpty()
            if (clampedRemote) {
                // 先記錄再回送，程序被殺也不重複強制回送成迴圈。
                recordClampForced(this, clampKeys, now)
            }
            if (clampedRemote || !sameContent(merged, lines)) {
                pushBookmarks(this, merged, onlyIfChanged = !clampedRemote)
            }
        }
    }
}
