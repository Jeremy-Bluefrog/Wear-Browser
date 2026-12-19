package com.kuo.wearbrowser

import android.content.Context
import android.content.Intent
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService

/**
 * Phone link over the Wear Data Layer. The phone companion (same package
 * name + signing key, see the :phone module) shares URLs to the watch and
 * exchanges bookmarks. Paths are versioned under /wear-browser/.
 */
object PhoneLink {
    const val PATH_OPEN_URL = "/wear-browser/open-url"
    const val PATH_BOOKMARKS = "/wear-browser/bookmarks"
    private const val PREFS = "phone_link"
    private const val KEY_PENDING_URL = "pending_url"
    private const val KEY_LAST_SENT_BOOKMARKS = "last_sent_bookmarks"
    private const val KEY_TOMBSTONE_CURSOR = "tombstone_rotation_cursor"
    private const val KEY_CLAMP_FORCED = "clamp_forced_at"
    /** clamp 強制回送紀錄上限，超過丟最舊的，避免 prefs 無限長大。 */
    private const val MAX_CLAMP_FORCED_KEYS = 200
    /** 待開啟網址超過 5 分鐘視為過期，避免隔很久重開 App 突然跳舊連結。 */
    private const val PENDING_URL_TTL_MS = 5 * 60 * 1000L

    /** Set by the UI while it is alive; the service falls back to a
     * persisted pending URL + activity launch when it is not. */
    @Volatile
    var onOpenUrl: ((String) -> Unit)? = null

    @Volatile
    var onBookmarksReceived: ((List<SavedPage>) -> Unit)? = null

    fun takePendingUrl(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_PENDING_URL, null) ?: return null
        prefs.edit().remove(KEY_PENDING_URL).apply()
        // 格式為「時間戳\t網址」；無時間戳的舊格式直接丟棄。
        val parts = stored.split("\t", limit = 2)
        val stashedAt = parts.getOrNull(0)?.toLongOrNull() ?: return null
        val url = parts.getOrNull(1)?.takeIf { UrlTools.isWebUrl(it) } ?: return null
        val age = System.currentTimeMillis() - stashedAt
        return if (age in 0..PENDING_URL_TTL_MS) url else null
    }

    fun stashPendingUrl(context: Context, url: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_PENDING_URL, "${System.currentTimeMillis()}\t$url").apply()
    }

    /**
     * Push the current bookmark list (with deletion tombstones) to the paired phone.
     *
     * 部分同步（筆數/byte 預算截斷）不假裝全成功：有給 [onPartial] 就呼叫它
     * （呼叫端顯示「部分同步」，不要當連線失敗），沒給則以 onResult(false)
     * 回報（資料仍已送出被截斷後的部分）。
     * [onlyIfChanged] 用於合併後自動回送：編碼內容與上次送出相同就跳過，
     * 避免兩端因截斷差異互相回送成迴圈；手動同步不要開，確保真的送出。
     * 手動同步（onlyIfChanged=false）依持久化游標輪替墓碑批次並在成功後
     * 推進游標，較舊墓碑不會餓死；自動回送固定送最新一批、不動游標。
     */
    fun syncBookmarks(
        context: Context,
        bookmarks: List<SavedPage>,
        tombstones: Map<String, Long> = emptyMap(),
        onPartial: (() -> Unit)? = null,
        onlyIfChanged: Boolean = false,
        onResult: ((Boolean) -> Unit)? = null,
    ) {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val rotationStart = if (onlyIfChanged) {
            0
        } else {
            prefs.getInt(KEY_TOMBSTONE_CURSOR, 0)
        }
        val encoded = encodeBookmarksDetailed(bookmarks, tombstones, rotationStart)
        val payload = encoded.lines.joinToString("\n")
        if (onlyIfChanged && prefs.getString(KEY_LAST_SENT_BOOKMARKS, null) == payload) {
            onResult?.invoke(true)
            return
        }
        runCatching {
            val request = PutDataMapRequest.create(PATH_BOOKMARKS).apply {
                dataMap.putStringArrayList("bookmarks", encoded.lines)
                dataMap.putLong("updatedAt", System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()
            Wearable.getDataClient(context.applicationContext).putDataItem(request)
                .addOnSuccessListener {
                    val editor = prefs.edit()
                        .putString(KEY_LAST_SENT_BOOKMARKS, payload)
                    if (!onlyIfChanged) {
                        editor.putInt(KEY_TOMBSTONE_CURSOR, encoded.nextTombstoneCursor)
                    }
                    editor.apply()
                    if (encoded.truncated) {
                        if (onPartial != null) onPartial() else onResult?.invoke(false)
                    } else {
                        onResult?.invoke(true)
                    }
                }
                .addOnFailureListener { onResult?.invoke(false) }
        }.onFailure { onResult?.invoke(false) }
    }

    /** 已強制回送 clamp 值的 key -> 時間（持久化，程序死亡後仍去重，
     * 兩端時鐘持續偏差時不無限互送）。格式每行「時間\tkey」。 */
    fun loadClampForcedAt(context: Context): Map<String, Long> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CLAMP_FORCED, null) ?: return emptyMap()
        return raw.lines().mapNotNull { line ->
            val parts = line.split("\t", limit = 2)
            val at = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val key = parts.getOrNull(1)?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            key to at
        }.toMap()
    }

    /** 記錄本次強制回送的 clamp key（commit 落地，殺程序不重送）。 */
    fun recordClampForced(context: Context, keys: Set<String>, now: Long) {
        if (keys.isEmpty()) return
        val merged = LinkedHashMap(loadClampForcedAt(context))
        keys.forEach { merged[it] = now }
        val kept = merged.entries.sortedByDescending { it.value }
            .take(MAX_CLAMP_FORCED_KEYS)
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(
                KEY_CLAMP_FORCED,
                kept.joinToString("\n") { (key, at) -> "$at\t$key" },
            )
            .commit()
    }
}

class PhoneLinkService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != PhoneLink.PATH_OPEN_URL) return
        val url = String(event.data, Charsets.UTF_8).trim()
        if (!UrlTools.isWebUrl(url)) return
        val handler = PhoneLink.onOpenUrl
        if (handler != null) {
            handler(url)
        } else {
            // App not running: stash and launch; MainActivity picks it up.
            PhoneLink.stashPendingUrl(this, url)
            runCatching {
                startActivity(
                    Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    override fun onDataChanged(events: DataEventBuffer) {
        for (event in events) {
            if (event.type != DataEvent.TYPE_CHANGED) continue
            val item = event.dataItem
            if (item.uri.path != PhoneLink.PATH_BOOKMARKS) continue
            val lines = DataMapItem.fromDataItem(item).dataMap
                .getStringArrayList("bookmarks") ?: continue
            applyRemoteBookmarks(lines)
        }
    }

    /**
     * 把手機送來的書籤/墓碑與本地合併後套用。
     *
     * 套用時在鎖內重新讀 store 再合併（generation 比對偵測讀取期間的本地
     * 寫入，變了就重讀重合併），避免非同步套用覆寫使用者剛做的變更。
     * 合併結果與收到的遠端內容不同（本地有手機沒有的書籤/墓碑）時主動
     * 回送，讓兩端收斂；內容相同不回送、且回送走 onlyIfChanged，
     * 以內容差異防迴圈。例外：收到大偏差未來時間戳被 clamp 時，合併結果
     * 與 clamp 後的 decode 結果看似相同、與原始遠端卻不同，必須強制回送
     * clamp 後的值一次（不走 onlyIfChanged，否則上次送過相同內容就跳過，
     * 對端永遠保留壞時鐘的未來時間、刪除墓碑也壓不正）。但兩端時鐘持續
     * 偏差時對端本地未來時間仍會贏過 clamp 值並一直送回來，故小偏差
     * （容忍內）只 clamp 不回送，同一 identity 已強制回送過的在抑制期內
     * 不再重送（見 clampKeysToForce），避免無限 ping-pong；本端 clamp
     * 後的合併結果照常儲存，刪除不復活不受影響。
     *
     * 注意：onBookmarksReceived 回呼端（MainActivity）若把 merged 直接
     * 指派給 UI 狀態，仍可能覆寫回呼排入主執行緒期間的 UI 變更；
     * 回呼端應改為重新讀 store 或與目前 UI 清單再合併（見交付說明）。
     */
    private fun applyRemoteBookmarks(lines: List<String>) {
        val remote = decodeBookmarks(lines)
        val remoteTombstones = decodeBookmarkTombstones(lines)
        val store = BrowserStore(applicationContext)
        var merged: List<SavedPage> = emptyList()
        var tombstones: Map<String, Long> = emptyMap()
        synchronized(bookmarksSyncLock) {
            // 本地墓碑 ∪ 收到墓碑合併後再套用到書籤，避免刪除被復活。
            // generation 在讀取前後不同代表期間有本地寫入，重讀重合併。
            var attempts = 0
            while (true) {
                val generationBefore = store.bookmarksGeneration()
                val localBookmarks = store.loadBookmarks()
                val localTombstones = store.loadBookmarkTombstones()
                tombstones = mergeTombstones(localTombstones, remoteTombstones)
                merged = mergeBookmarks(localBookmarks, remote, tombstones)
                if (store.bookmarksGeneration() == generationBefore || ++attempts >= 5) break
            }
            // 書籤+墓碑+generation 原子 commit，不留半套狀態。
            store.saveBookmarksAndTombstones(merged, tombstones)
        }
        PhoneLink.onBookmarksReceived?.invoke(merged)
        val now = System.currentTimeMillis()
        val clampKeys = clampKeysToForce(
            lines, PhoneLink.loadClampForcedAt(applicationContext), now,
        )
        val clampedRemote = clampKeys.isNotEmpty()
        if (clampedRemote) {
            // 先記錄再回送：即使回送後程序被殺，也不會重複強制回送成迴圈；
            // 手動同步仍可把 clamp 後的值送出。
            PhoneLink.recordClampForced(applicationContext, clampKeys, now)
        }
        if (clampedRemote ||
            !sameBookmarkContent(merged, remote) ||
            !sameTombstoneContent(tombstones, remoteTombstones)
        ) {
            PhoneLink.syncBookmarks(
                applicationContext, merged, tombstones,
                onlyIfChanged = !clampedRemote,
            )
        }
    }

    /** 以 identity + 標題 + 時間戳比對內容（順序與 URL 寫法差異不算不同）。 */
    private fun sameBookmarkContent(a: List<SavedPage>, b: List<SavedPage>): Boolean {
        fun keyed(pages: List<SavedPage>) = pages.associate {
            UrlTools.identityKey(it.url) to (it.title to it.updatedAt)
        }
        return keyed(a) == keyed(b)
    }

    private fun sameTombstoneContent(a: Map<String, Long>, b: Map<String, Long>): Boolean {
        fun keyed(tombstones: Map<String, Long>) = tombstones.entries.associate {
            UrlTools.identityKey(it.key) to it.value
        }
        return keyed(a) == keyed(b)
    }
}
