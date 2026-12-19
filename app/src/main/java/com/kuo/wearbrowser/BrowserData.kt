package com.kuo.wearbrowser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.IDN
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

enum class SearchEngine(
    val label: String,
    val description: String,
    private val template: String,
) {
    Google("Google", "搜尋結果最完整", "https://www.google.com/search?q=%s"),
    Bing("Bing", "微軟搜尋引擎", "https://www.bing.com/search?q=%s"),
    DuckDuckGo("DuckDuckGo", "重視隱私", "https://duckduckgo.com/?q=%s");

    fun searchUrl(query: String): String = template.format(
        URLEncoder.encode(query, StandardCharsets.UTF_8.name()).replace("+", "%20"),
    )
}

data class BrowserSettings(
    val searchEngine: SearchEngine = SearchEngine.Google,
    val javaScriptEnabled: Boolean = true,
    val desktopMode: Boolean = false,
    val loadImages: Boolean = true,
    val darkWebsites: Boolean = true,
    val saveHistory: Boolean = true,
    val autoplayMedia: Boolean = false,
    val textZoom: Int = 100,
    /** Gecko Enhanced Tracking Protection (ContentBlocking ETP). */
    val trackingProtection: Boolean = true,
    /** Upgrade/block plain HTTP via Gecko allowInsecureConnections. */
    val httpsOnly: Boolean = false,
    /** Gecko/Bergamot target language tag, e.g. zh-Hant. */
    val translateTargetLanguage: String = "zh-Hant",
    /** Follow the watch face / wallpaper dynamic color scheme. */
    val dynamicColor: Boolean = true,
    /** Manual power-saving override (stays on until switched off). */
    val powerSaverManual: Boolean = false,
    /** Auto power saving below 20% battery while not charging. */
    val powerSaverAuto: Boolean = true,
    /** User-supplied update-info JSON URL (empty = not configured). */
    val updateInfoUrl: String = "",
    /** Immersive browsing: hide all chrome, page fills the round screen;
     * edge swipe / back recalls controls, which auto-hide again. */
    val fullscreenBrowsing: Boolean = true,
)

/** Whether browser chrome is hidden right now. Video (element) fullscreen
 * always hides chrome; immersive browsing hides it while controls are not
 * recalled. Find bar and menu force chrome back so their UI is usable. */
fun isFullscreenActive(
    fullscreenSetting: Boolean,
    controlsVisible: Boolean,
    videoFullscreen: Boolean,
    findActive: Boolean,
    menuOpen: Boolean,
): Boolean = !findActive && !menuOpen &&
    (videoFullscreen || (fullscreenSetting && !controlsVisible))

/** Edge-swipe recall: a drag starting within [edgeZonePx] of the bottom
 * edge moving up (or top edge moving down) by at least [thresholdPx].
 * Horizontal-dominant drags never trigger, so the system swipe-to-go-back
 * and page horizontal gestures are untouched. */
fun isEdgeRecallSwipe(
    startY: Float,
    deltaX: Float,
    deltaY: Float,
    heightPx: Float,
    edgeZonePx: Float,
    thresholdPx: Float,
): Boolean {
    if (kotlin.math.abs(deltaY) < thresholdPx) return false
    if (kotlin.math.abs(deltaX) > kotlin.math.abs(deltaY)) return false
    val fromBottom = startY >= heightPx - edgeZonePx && deltaY < 0f
    val fromTop = startY <= edgeZonePx && deltaY > 0f
    return fromBottom || fromTop
}

/** Power saving is on when manually enabled, or auto-enabled with a low,
 * non-charging battery. Manual stays on regardless of battery level. */
fun isPowerSaving(manual: Boolean, auto: Boolean, batteryLevel: Int, charging: Boolean): Boolean =
    // 0% 也是低電量；-1 代表電量未知，不算低電量。
    manual || (auto && batteryLevel in 0..19 && !charging)

/** Settings actually applied to the engine: power saving drops images and
 * media autoplay without overwriting the user's stored preferences. */
fun effectiveSettings(settings: BrowserSettings, powerSaving: Boolean): BrowserSettings =
    if (powerSaving) settings.copy(loadImages = false, autoplayMedia = false) else settings

/** Installed versionName from the package manager (never hardcode it:
 * a stale label after a version bump misleads update checks). */
fun installedVersionName(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
}.getOrDefault("")

data class UpdateInfo(val versionCode: Int, val versionName: String, val apkUrl: String)

/** Parse update-info JSON like
 * {"versionCode":10,"versionName":"2.7","apkUrl":"https://…/app.apk"}.
 * Tolerant parsing without org.json (unit tests have no org.json impl);
 * returns null when required fields are missing. Only top-level fields are
 * read (a nested "metadata" object with same-named fields must not win),
 * and versionCode may be a number or a numeric string ("10").
 * String values are fully JSON-unescaped
 * (\" \\ \/ \b \f \n \r \t and \uXXXX incl. surrogate pairs). */
fun parseUpdateInfo(json: String): UpdateInfo? {
    val fields = topLevelJsonFields(json)
    val codeField = fields["versionCode"] ?: return null
    val codeText = (codeField.stringValue ?: codeField.rawValue).trim()
    val code = (codeText.toIntOrNull()
        // 容忍 "42.0" 這種寫法，只收整數值。
        ?: codeText.toDoubleOrNull()?.takeIf { it % 1.0 == 0.0 }?.toInt())
        ?.takeIf { it >= 0 } ?: return null
    val name = fields["versionName"]?.stringValue ?: ""
    val apk = fields["apkUrl"]?.stringValue ?: ""
    return UpdateInfo(code, name, apk)
}

/** Extracts and JSON-unescapes the top-level string value of [key], or null. */
internal fun jsonStringField(json: String, key: String): String? =
    topLevelJsonFields(json)[key]?.stringValue

/** 頂層欄位值：字串值已 JSON-unescape；非字串值保留原始 token。 */
private class TopLevelJsonField(val stringValue: String?, val rawValue: String)

/**
 * 只掃最外層物件的欄位（括號深度掃描，字串內容不算深度）：
 * 巢狀物件/陣列裡的同名字段不會被誤取。頂層同名欄位只取第一個。
 */
private fun topLevelJsonFields(json: String): Map<String, TopLevelJsonField> {
    val fields = LinkedHashMap<String, TopLevelJsonField>()
    var depth = 0
    var index = 0
    while (index < json.length) {
        when (json[index]) {
            '{', '[' -> { depth++; index++ }
            '}', ']' -> { depth--; index++ }
            '"' -> {
                val (token, afterToken) = parseJsonStringAt(json, index) ?: return fields
                if (depth != 1) {
                    index = afterToken
                    continue
                }
                // 深度 1 的字串後面接 ':' 才是欄位名，否則只是一般字串值。
                var colon = afterToken
                while (colon < json.length && json[colon].isWhitespace()) colon++
                if (colon >= json.length || json[colon] != ':') {
                    index = afterToken
                    continue
                }
                var valueStart = colon + 1
                while (valueStart < json.length && json[valueStart].isWhitespace()) valueStart++
                if (valueStart >= json.length) return fields
                val field: TopLevelJsonField
                val afterValue: Int
                when (json[valueStart]) {
                    '"' -> {
                        val parsed = parseJsonStringAt(json, valueStart) ?: return fields
                        field = TopLevelJsonField(parsed.first, parsed.first)
                        afterValue = parsed.second
                    }
                    '{', '[' -> {
                        // 巢狀值整段跳過，裡面的同名字段不進頂層結果。
                        afterValue = skipJsonContainer(json, valueStart)
                        field = TopLevelJsonField(null, json.substring(valueStart, afterValue))
                    }
                    else -> {
                        var end = valueStart
                        while (end < json.length && json[end] != ',' && json[end] != '}') end++
                        field = TopLevelJsonField(null, json.substring(valueStart, end).trim())
                        afterValue = end
                    }
                }
                if (token !in fields) fields[token] = field
                index = afterValue
            }
            else -> index++
        }
    }
    return fields
}

/** 從 [start]（開引號）解析 JSON 字串，回傳 (unescaped 值, 結尾引號後位置)。 */
private fun parseJsonStringAt(json: String, start: Int): Pair<String, Int>? {
    var index = start + 1
    val out = StringBuilder()
    while (index < json.length) {
        val ch = json[index]
        when {
            ch == '"' -> return out.toString() to index + 1
            ch == '\\' -> {
                if (index + 1 >= json.length) return null
                when (val esc = json[index + 1]) {
                    '"', '\\', '/' -> { out.append(esc); index += 2 }
                    'b' -> { out.append('\b'); index += 2 }
                    'f' -> { out.append('\u000C'); index += 2 }
                    'n' -> { out.append('\n'); index += 2 }
                    'r' -> { out.append('\r'); index += 2 }
                    't' -> { out.append('\t'); index += 2 }
                    'u' -> {
                        val hex = json.substring(index + 2, minOf(index + 6, json.length))
                        val codeUnit = hex.takeIf { it.length == 4 }?.toIntOrNull(16)
                        if (codeUnit == null) {
                            // 壞掉的 \u 跳脫原樣保留，不整份解析失敗。
                            out.append("\\u"); index += 2
                        } else {
                            // Surrogate pair 的兩半依序 append 即還原原字元。
                            out.append(codeUnit.toChar()); index += 6
                        }
                    }
                    else -> { out.append(esc); index += 2 }
                }
            }
            else -> { out.append(ch); index++ }
        }
    }
    return null
}

/** 跳過 [start] 起的巢狀物件/陣列，回傳其結尾後的位置（字串內容不算深度）。 */
private fun skipJsonContainer(json: String, start: Int): Int {
    var depth = 0
    var index = start
    while (index < json.length) {
        when (json[index]) {
            '{', '[' -> { depth++; index++ }
            '}', ']' -> {
                depth--
                index++
                if (depth == 0) return index
            }
            '"' -> index = parseJsonStringAt(json, index)?.second ?: return json.length
            else -> index++
        }
    }
    return index
}

/** Update metadata and the APK itself must come over HTTPS: a plain-HTTP
 * update channel would let any network peer feed the installer. */
fun isHttpsUrl(url: String): Boolean =
    url.trim().startsWith("https://", ignoreCase = true) &&
        url.trim().length > "https://".length

/**
 * Local file name for a downloaded update APK. The version name comes from
 * remote JSON, so strip anything that could escape the updates folder
 * (path separators, "..", control characters) before using it in a path.
 */
fun safeUpdateApkFileName(versionName: String): String {
    val safe = versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        .trim('.', '_').take(40)
    return if (safe.isBlank()) "wear-browser-update.apk" else "wear-browser-$safe.apk"
}

/**
 * Merge local + phone bookmarks by URL identity (see [UrlTools.identityKey]),
 * keeping the newest copy; the displayed URL keeps its original form.
 * 墓碑（刪除紀錄）的 deletedAt >= 書籤 updatedAt 時排除該書籤，
 * 避免已刪除書籤被另一端舊資料復活；刪除後重新加入（updatedAt 較新）則保留。
 * 未來時間的墓碑先壓到現在，避免壞時鐘的刪除紀錄永遠有效
 * （壓過的值會經 mergeTombstones/load 持久化，不會每輪重新往後壓）。
 * 本地與遠端書籤的 updatedAt 同樣壓到現在：本地壞時鐘寫下的未來時間
 * 不能永遠贏過合併、也不能壓過墓碑讓已刪除書籤復活。
 */
fun mergeBookmarks(
    local: List<SavedPage>,
    remote: List<SavedPage>,
    tombstones: Map<String, Long> = emptyMap(),
): List<SavedPage> {
    val now = System.currentTimeMillis()
    val tombstoneByIdentity = sanitizeTombstones(tombstones, now)
        .entries.associate { (url, deletedAt) -> UrlTools.identityKey(url) to deletedAt }
    return (local + remote)
        .map { page ->
            if (page.updatedAt in 0..now) page
            else page.copy(updatedAt = page.updatedAt.coerceIn(0L, now))
        }
        .groupBy { UrlTools.identityKey(it.url) }
        .entries
        .map { (identity, copies) -> identity to copies.maxByOrNull { it.updatedAt }!! }
        .filter { (identity, page) ->
            (tombstoneByIdentity[identity] ?: Long.MIN_VALUE) < page.updatedAt
        }
        .map { it.second }
        .sortedByDescending { it.updatedAt }
        .take(MAX_SYNC_BOOKMARKS)
}

/** 同步上限：書籤 100 筆、墓碑單次送出 500 筆，手機端用同一組數字。
 * 墓碑「儲存/合併」上限另外提高到 2000 筆（[MAX_STORED_TOMBSTONES]）：
 * save/merge 階段不先丟最舊墓碑，避免靜默淘汰讓已刪除書籤被對端舊資料
 * 復活；單次 encode 只送最新一批（或輪替一批），送不完以
 * EncodedBookmarks.truncated 回報（呼叫端提示部分同步），
 * 且 byte 預算照樣守門，500 筆不代表全數送得出去。 */
const val MAX_SYNC_BOOKMARKS = 100
const val MAX_SYNC_TOMBSTONES = 500
const val MAX_STORED_TOMBSTONES = 2000

/** Data Layer 單筆上限約 100KB；同步 payload 的 Parcel 估計預算留餘裕。 */
const val MAX_SYNC_PARCEL_BYTES = 90 * 1024

/** 每行 Parcel overhead 估計（String 長度欄位 + 對齊等）。 */
const val PARCEL_LINE_OVERHEAD_BYTES = 8

/** DataMap 本身（key、updatedAt、陣列標頭）的固定 overhead 估計。 */
const val SYNC_PAYLOAD_BASE_BYTES = 128

/**
 * DataMap 以 Parcel 序列化，String 是 UTF-16：每行成本約
 * 2 * length + overhead，不能用 UTF-8 byte 數估（中文標題 UTF-8
 * 3 bytes/字看似較大，但 ASCII URL 在 Parcel 裡是 2 bytes/字，
 * 用 UTF-8 估會低估一半、實際送出可能超過 Data Layer 100KB 上限）。
 */
fun parcelLineBytes(line: String): Int = line.length * 2 + PARCEL_LINE_OVERHEAD_BYTES

/**
 * 墓碑正規化：只收 web URL、deletedAt 壓到 [now] 以下（未來時間不永遠有效）、
 * 同 identity 只留最大 deletedAt（key 保留該筆原始 URL 寫法，
 * 讓既有以原始 URL 移除墓碑的呼叫端仍找得到）、儲存上限 2000 筆保留最新
 * （save/merge 不先丟最舊墓碑；encode 單次送不完時 truncated 會回報，
 * 不假裝全數同步）。[cutoff] 非 null 時丟棄更舊的紀錄。
 */
internal fun sanitizeTombstones(
    tombstones: Map<String, Long>,
    now: Long,
    cutoff: Long? = null,
): Map<String, Long> = sanitizeTombstoneEntries(
    tombstones.entries.map { it.key to it.value }, now, cutoff,
)

internal fun sanitizeTombstoneEntries(
    entries: List<Pair<String, Long>>,
    now: Long,
    cutoff: Long? = null,
): Map<String, Long> {
    val bestByIdentity = HashMap<String, Pair<String, Long>>()
    for ((url, deletedAt) in entries) {
        if (!UrlTools.isWebUrl(url)) continue
        val clamped = deletedAt.coerceIn(0L, now)
        if (cutoff != null && clamped < cutoff) continue
        val identity = UrlTools.identityKey(url)
        val existing = bestByIdentity[identity]
        if (existing == null || clamped > existing.second) {
            bestByIdentity[identity] = url to clamped
        }
    }
    return bestByIdentity.values
        .sortedByDescending { it.second }
        .take(MAX_STORED_TOMBSTONES)
        .associate { it.first to it.second }
}

/** 合併兩端墓碑：同 identity 取最大 deletedAt、未來時間壓到現在、
 * 丟棄 90 天前紀錄，儲存上限 2000 筆保留最新（不先丟最舊墓碑）。 */
fun mergeTombstones(a: Map<String, Long>, b: Map<String, Long>): Map<String, Long> {
    val now = System.currentTimeMillis()
    val cutoff = now - 90L * 24 * 60 * 60 * 1000
    // 兩端條目都進來比大小，同 raw URL 不能先被 a + b 蓋掉較大的 deletedAt。
    return sanitizeTombstoneEntries(
        (a.entries + b.entries).map { it.key to it.value }, now, cutoff,
    )
}

/** encode 結果；[truncated] 表示有書籤/墓碑因筆數或 byte 預算被略過，
 * 呼叫端不可假裝全數同步成功（應提示部分同步）。
 * [tombstonesSent] 是實際送出的墓碑筆數；[nextTombstoneCursor] 是下次
 * 手動同步輪替墓碑批次的起點（墓碑全數送得完時為 0）。 */
data class EncodedBookmarks(
    val lines: ArrayList<String>,
    val truncated: Boolean,
    val tombstonesSent: Int = 0,
    val nextTombstoneCursor: Int = 0,
)

fun encodeBookmarks(
    pages: List<SavedPage>,
    tombstones: Map<String, Long> = emptyMap(),
): ArrayList<String> = encodeBookmarksDetailed(pages, tombstones).lines

/**
 * 編碼同步資料：書籤上限 100 筆、墓碑單次上限 500 筆，總量以 Parcel
 * 估計（UTF-16，見 [parcelLineBytes]）壓在約 90KB（Data Layer 單筆
 * 上限約 100KB）。逐筆檢查預算：單筆超大（例如超長 URL）只跳過該筆、
 * 保留其他書籤/墓碑，不會送出空清單清空對端。
 *
 * byte 預算先保留給墓碑（墓碑總量與總預算 1/4 取小，但至少夠本批第一筆
 * 送得出去的墓碑），書籤只能用保留額以外的部分：書籤再多也不能把墓碑
 * 餓死，否則刪除永遠同步不出去、書籤一直被對端復活。手機端同一規則。
 *
 * 墓碑儲存上限 2000 筆、單次只送 500 筆：最新一筆永遠送出，
 * [tombstoneRotationStart] 是其餘墓碑（新到舊）的輪替起點，手動同步
 * 逐次推進游標（見 PhoneLink），較舊墓碑才不會永遠排在最新 500 筆
 * 之後餓死；自動回送用起點 0。送不完一律 truncated=true。
 */
fun encodeBookmarksDetailed(
    pages: List<SavedPage>,
    tombstones: Map<String, Long> = emptyMap(),
    tombstoneRotationStart: Int = 0,
): EncodedBookmarks {
    val maxBytes = MAX_SYNC_PARCEL_BYTES
    val now = System.currentTimeMillis()
    var usedBytes = SYNC_PAYLOAD_BASE_BYTES
    var truncated = false
    val lines = ArrayList<String>()

    // 先算墓碑行與保留額，書籤迴圈才知道能用多少預算。
    // 墓碑行：空標題 + url + deletedAt + deleted，新到舊。
    val cleanTombstones = sanitizeTombstones(tombstones, now)
    val distinctTombstones = tombstones.keys
        .filter { UrlTools.isWebUrl(it) }
        .distinctBy { UrlTools.identityKey(it) }.size
    if (distinctTombstones > MAX_SYNC_TOMBSTONES) truncated = true
    val tombstoneEntries = cleanTombstones.entries.toList()
    // 最新一筆墓碑永遠送出（剛刪除的不能被輪替延遲），游標只輪替其餘：
    // [tombstoneRotationStart] 是「最新以外」清單中的起點。
    val restTombstones = tombstoneEntries.drop(1)
    val rotationStart = if (restTombstones.size <= MAX_SYNC_TOMBSTONES - 1) {
        0
    } else {
        ((tombstoneRotationStart % restTombstones.size) + restTombstones.size) %
            restTombstones.size
    }
    val tombstoneWindow = if (restTombstones.size <= MAX_SYNC_TOMBSTONES - 1) {
        tombstoneEntries
    } else {
        listOf(tombstoneEntries.first()) + (0 until MAX_SYNC_TOMBSTONES - 1).map {
            restTombstones[(rotationStart + it) % restTombstones.size]
        }
    }
    val nextTombstoneCursor = when {
        restTombstones.size <= MAX_SYNC_TOMBSTONES - 1 -> 0
        rotationStart + MAX_SYNC_TOMBSTONES - 1 >= restTombstones.size -> 0
        else -> rotationStart + MAX_SYNC_TOMBSTONES - 1
    }
    val tombstoneLines = tombstoneWindow.map { (url, deletedAt) ->
        val line = "\t${url.replace(Regex("[\t\r\n]+"), "")}\t$deletedAt\tdeleted"
        line to parcelLineBytes(line)
    }
    val tombstoneReserve = if (tombstoneLines.isEmpty()) {
        0
    } else {
        // 本批第一筆本身就超過總預算時送不出去，不為它扣光書籤預算，
        // 改保留給下一筆送得出去的墓碑。
        val firstSendable = tombstoneLines.firstOrNull { it.second <= maxBytes }?.second ?: 0
        maxOf(
            minOf(tombstoneLines.sumOf { it.second }, maxBytes / 4),
            firstSendable,
        ).coerceAtMost(maxBytes)
    }
    val bookmarkBudget = maxBytes - tombstoneReserve

    // 書籤新到舊、同 identity 只送最新一筆；標題消毒後截斷 200 字，
    // 避免單筆書籤撐爆 Data Layer 傳輸上限。updatedAt 壓到現在，
    // 本地未來時間不原樣送出讓對端一直 clamp。
    val seenIdentities = HashSet<String>()
    var bookmarkCount = 0
    for (page in pages.sortedByDescending { it.updatedAt.coerceIn(0L, now) }) {
        if (!seenIdentities.add(UrlTools.identityKey(page.url))) continue
        if (bookmarkCount >= MAX_SYNC_BOOKMARKS) {
            truncated = true
            continue
        }
        val title = truncateChars(page.title.replace(Regex("[\t\r\n]+"), " "), 200)
        val url = page.url.replace(Regex("[\t\r\n]+"), "")
        val line = "$title\t$url\t${page.updatedAt.coerceIn(0L, now)}"
        val lineBytes = parcelLineBytes(line)
        if (usedBytes + lineBytes > bookmarkBudget) {
            // 超大單筆（或撞到墓碑保留額）跳過，後面較小的書籤仍可送出。
            truncated = true
            continue
        }
        usedBytes += lineBytes
        bookmarkCount++
        lines.add(line)
    }

    var tombstonesSent = 0
    for ((line, lineBytes) in tombstoneLines) {
        if (usedBytes + lineBytes > maxBytes) {
            truncated = true
            continue
        }
        usedBytes += lineBytes
        tombstonesSent++
        lines.add(line)
    }
    return EncodedBookmarks(lines, truncated, tombstonesSent, nextTombstoneCursor)
}

/** 截斷到 [maxChars] 字元且不切斷 surrogate pair。 */
internal fun truncateChars(value: String, maxChars: Int): String {
    if (value.length <= maxChars) return value
    var end = maxChars
    if (end > 0 && value[end - 1].isHighSurrogate()) end--
    return value.substring(0, end)
}

fun decodeBookmarks(lines: List<String>): List<SavedPage> {
    val now = System.currentTimeMillis()
    val pages = lines.mapNotNull { line ->
        val parts = line.split("\t")
        // 墓碑行不是書籤，跳過。
        if (parts.size >= 4 && parts[3].trim() == "deleted") return@mapNotNull null
        val url = parts.getOrNull(1)?.trim().orEmpty()
        // Only web URLs may enter the bookmark list from the phone.
        if (parts.size < 2 || !UrlTools.isWebUrl(url)) null
        else SavedPage(
            truncateChars(parts[0], 200),
            url,
            // 未來時間戳壓到現在，避免壞時鐘的資料永遠贏過合併與墓碑。
            (parts.getOrNull(2)?.toLongOrNull() ?: 0L).coerceIn(0L, now),
        )
    }
    // 同 identity 多筆只留最新，避免大小寫/port 寫法不同變成兩筆。
    return pages.groupBy { UrlTools.identityKey(it.url) }.values
        .map { copies -> copies.maxByOrNull { it.updatedAt }!! }
        .sortedByDescending { it.updatedAt }
}

/** 解析墓碑行（`\t<url>\t<deletedAt>\tdeleted`）：同 identity 取最大 deletedAt，
 * 未來時間壓到現在（壓過的值隨後會被持久化，不會永遠有效）。 */
fun decodeBookmarkTombstones(lines: List<String>): Map<String, Long> {
    val raw = HashMap<String, Long>()
    for (line in lines) {
        val parts = line.split("\t")
        if (parts.size < 4 || parts[3].trim() != "deleted") continue
        val url = parts[1].trim()
        if (!UrlTools.isWebUrl(url)) continue
        val deletedAt = parts[2].toLongOrNull() ?: continue
        val existing = raw[url]
        if (existing == null || deletedAt > existing) raw[url] = deletedAt
    }
    return sanitizeTombstones(raw, System.currentTimeMillis())
}

/**
 * 收到的同步行裡是否有時間戳被 decode clamp（未來時間或負數）。
 * 有的話合併結果與「未 clamp 的原始遠端」其實不同，呼叫端必須把
 * clamp 後的值回送對端收斂；只跟 clamp 後的 decode 結果比對會誤判
 * 內容相同、不回送，對端永遠保留壞時鐘的未來時間。
 */
fun bookmarkLinesNeedTimestampClamp(
    lines: List<String>,
    now: Long = System.currentTimeMillis(),
): Boolean = lines.any { line ->
    val parts = line.split("\t")
    if (parts.size < 3 || !UrlTools.isWebUrl(parts[1].trim())) {
        false
    } else {
        val timestamp = parts[2].toLongOrNull()
        timestamp != null && timestamp !in 0..now
    }
}

/** 未來時間戳偏差在此容忍內只 clamp、不強制回送：傳輸延遲與小幅時鐘
 * 偏差本來就會讓時間戳略超前，為此強制回送只會讓兩端互相觸發。 */
const val TIMESTAMP_CLAMP_TOLERANCE_MS = 5 * 60 * 1000L

/** 同一 identity 已強制回送 clamp 值後，這段時間內不再重送：
 * 兩端時鐘持續偏差時，對端本地的未來時間在合併時仍贏過 clamp 值、
 * 會一直把未來時間送回來；不記住已回送過就會無限 ping-pong。
 * encode 把遠未來時間壓成「送出當下」時原始時間戳每輪都不同，
 * 故以 identity（分書籤/墓碑）去重、不用原始時間戳。 */
const val CLAMP_FORCE_SUPPRESS_MS = 24L * 60 * 60 * 1000

/**
 * 需要強制回送 clamp 值的行 key 集合（"bookmark|<identity>" /
 * "deleted|<identity>"）：時間戳為負數，或未來偏差超過容忍值。
 * 大偏差仍要回送一次讓對端壓正（刪除不復活靠墓碑 clamp 後的值），
 * 小偏差只在本端 clamp、不回送。
 */
fun timestampClampForceKeys(
    lines: List<String>,
    now: Long = System.currentTimeMillis(),
): Set<String> = lines.mapNotNull { line ->
    val parts = line.split("\t")
    if (parts.size < 3 || !UrlTools.isWebUrl(parts[1].trim())) return@mapNotNull null
    val timestamp = parts[2].toLongOrNull() ?: return@mapNotNull null
    if (timestamp >= 0 && timestamp <= now + TIMESTAMP_CLAMP_TOLERANCE_MS) {
        return@mapNotNull null
    }
    val kind = if (parts.size >= 4 && parts[3].trim() == "deleted") {
        "deleted"
    } else {
        "bookmark"
    }
    "$kind|${UrlTools.identityKey(parts[1].trim())}"
}.toSet()

/**
 * 本次真正要強制回送的 clamp key：扣掉 [CLAMP_FORCE_SUPPRESS_MS] 內
 * 已回送過的（[lastForcedAt] 為 key -> 上次強制回送時間，本端時鐘）。
 * 抑制期過後若對端仍送未來時間，可再回送一次，不永久放棄收斂。
 */
fun clampKeysToForce(
    lines: List<String>,
    lastForcedAt: Map<String, Long>,
    now: Long = System.currentTimeMillis(),
): Set<String> = timestampClampForceKeys(lines, now).filter { key ->
    val last = lastForcedAt[key]
    last == null || now - last >= CLAMP_FORCE_SUPPRESS_MS
}.toSet()

/** Dynamic color only applies when the user enabled it AND the system
 * actually provides a dynamic scheme; otherwise the brand scheme is used. */
fun shouldUseDynamicColor(enabled: Boolean, dynamicAvailable: Boolean): Boolean =
    enabled && dynamicAvailable

private fun srgbChannelToLinear(channel: Int): Double {
    val c = channel / 255.0
    return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
}

/** WCAG relative luminance of an ARGB color. */
fun relativeLuminance(argb: Int): Double =
    0.2126 * srgbChannelToLinear((argb shr 16) and 0xFF) +
        0.7152 * srgbChannelToLinear((argb shr 8) and 0xFF) +
        0.0722 * srgbChannelToLinear(argb and 0xFF)

/** WCAG contrast ratio (1.0..21.0) between two ARGB colors. */
fun contrastRatio(firstArgb: Int, secondArgb: Int): Double {
    val l1 = relativeLuminance(firstArgb)
    val l2 = relativeLuminance(secondArgb)
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
}

/**
 * Keeps [preferredArgb] on [backgroundArgb] when it already contrasts
 * enough (icons/large text need 3:1); otherwise falls back to black or
 * white, whichever contrasts more. Guards dynamic-color pairs whose
 * system mapping is only approximate (e.g. Tile colors).
 */
fun readableOnColor(backgroundArgb: Int, preferredArgb: Int, minRatio: Double = 3.0): Int {
    if (contrastRatio(backgroundArgb, preferredArgb) >= minRatio) return preferredArgb
    val black = 0xFF000000.toInt()
    val white = 0xFFFFFFFF.toInt()
    return if (contrastRatio(backgroundArgb, black) >= contrastRatio(backgroundArgb, white)) {
        black
    } else {
        white
    }
}

/** Curated translation targets; the full list comes from Gecko at runtime. */
val TRANSLATE_LANGUAGES = listOf(
    "zh-Hant" to "繁體中文",
    "zh-Hans" to "简体中文",
    "en" to "English",
    "ja" to "日本語",
    "ko" to "한국어",
    "es" to "Español",
    "fr" to "Français",
    "de" to "Deutsch",
    "pt" to "Português",
    "ru" to "Русский",
    "vi" to "Tiếng Việt",
    "th" to "ไทย",
    "id" to "Bahasa Indonesia",
)

fun translateLanguageLabel(code: String): String =
    TRANSLATE_LANGUAGES.firstOrNull { it.first == code }?.second ?: code

/**
 * Orders translation targets for the round list: the selected language first
 * (so the current choice is visible without scrolling), then languages whose
 * model is already downloaded, then the curated common languages in their
 * listed order, then everything else alphabetically by label.
 */
fun orderTranslateLanguages(
    languages: List<Pair<String, String>>,
    selected: String,
    downloaded: Set<String>,
): List<Pair<String, String>> {
    val curatedRank = TRANSLATE_LANGUAGES.withIndex()
        .associate { (index, pair) -> pair.first to index }
    return languages.distinctBy { it.first }.sortedWith(
        compareBy<Pair<String, String>> { if (it.first == selected) 0 else 1 }
            .thenBy { if (it.first in downloaded) 0 else 1 }
            .thenBy { curatedRank[it.first] ?: Int.MAX_VALUE }
            .thenBy { it.second.lowercase(Locale.ROOT) },
    )
}

/** A downloaded offline translation model, as shown in model management. */
data class TranslateModel(
    val code: String,
    val label: String,
    val sizeBytes: Long,
)

/**
 * Crown/bezel scroll curve for the web page: small rotations stay precise,
 * fast spins accelerate quadratically, and a single event is capped so a
 * flick cannot jump pages. Sign is preserved (direction matches rotation).
 */
fun rotaryScrollDelta(verticalScrollPixels: Float): Float {
    if (verticalScrollPixels == 0f) return 0f
    val magnitude = kotlin.math.abs(verticalScrollPixels)
    val accelerated = magnitude * 1.35f + magnitude * magnitude * 0.012f
    val capped = accelerated.coerceAtMost(420f)
    return if (verticalScrollPixels > 0) capped else -capped
}

/** Next tab id: monotonic even when tabs are closed and reopened quickly. */
fun nextTabId(existingIds: Collection<Long>, nowMillis: Long): Long =
    maxOf(nowMillis, (existingIds.maxOrNull() ?: 0L) + 1L)

/**
 * Whether a page visit should be written to history / continue-browsing.
 * Gecko reports the same visit twice (visited + page-stop); skip the repeat
 * unless the title changed or enough time has passed.
 */
fun shouldRecordPage(
    lastUrl: String?,
    lastTitle: String?,
    lastRecordedAt: Long,
    url: String,
    title: String,
    nowMillis: Long,
): Boolean {
    if (url != lastUrl) return true
    if (title.isNotBlank() && title != lastTitle) return true
    return nowMillis - lastRecordedAt > 30_000L
}

/** Bergamot uses zh-Hant/zh-Hans tags, not zh-TW/zh-CN. */
fun normalizeTranslateLanguage(code: String): String = when (code) {
    "zh-TW", "zh-HK", "zh-MO" -> "zh-Hant"
    "zh-CN", "zh-SG", "zh" -> "zh-Hans"
    else -> code
}

data class BrowserTab(
    val id: Long,
    val title: String = "",
    val url: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    /** Private tabs are never persisted and never write history. */
    val isPrivate: Boolean = false,
)

/** User-customisable home-screen quick-open site. */
data class QuickSite(
    val name: String,
    val url: String,
)

const val MAX_QUICK_SITES = 12

val DEFAULT_QUICK_SITES = listOf(
    QuickSite("Google", "https://www.google.com"),
    QuickSite("YouTube", "https://www.youtube.com"),
    QuickSite("維基百科", "https://zh.wikipedia.org"),
    QuickSite("Google 地圖", "https://maps.google.com"),
    QuickSite("翻譯", "https://translate.google.com"),
    QuickSite("新聞", "https://news.google.com"),
    QuickSite("天氣", "https://www.google.com/search?q=weather"),
    QuickSite("購物", "https://www.google.com/shopping"),
)

const val MAX_TABS = 5

data class SavedPage(
    val title: String,
    val url: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

/** 同 process 內書籤讀-合併-寫的互斥鎖：同步服務套用遠端資料時，
 * UI 剛做的書籤變更不會被舊合併結果覆寫（見 PhoneLinkService）。 */
internal val bookmarksSyncLock = Any()

class BrowserStore(context: Context) {
    private val prefs = context.getSharedPreferences("wear_browser", Context.MODE_PRIVATE)

    fun loadSettings(): BrowserSettings = BrowserSettings(
        searchEngine = runCatching {
            SearchEngine.valueOf(prefs.getString(KEY_ENGINE, SearchEngine.Google.name)!!)
        }.getOrDefault(SearchEngine.Google),
        javaScriptEnabled = prefs.getBoolean(KEY_JAVASCRIPT, true),
        desktopMode = prefs.getBoolean(KEY_DESKTOP, false),
        loadImages = prefs.getBoolean(KEY_IMAGES, true),
        darkWebsites = prefs.getBoolean(KEY_DARK, true),
        saveHistory = prefs.getBoolean(KEY_HISTORY, true),
        autoplayMedia = prefs.getBoolean(KEY_AUTOPLAY, false),
        textZoom = prefs.getInt(KEY_TEXT_ZOOM, 100).coerceIn(70, 150),
        trackingProtection = prefs.getBoolean(KEY_TRACKING, true),
        httpsOnly = prefs.getBoolean(KEY_HTTPS_ONLY, false),
        translateTargetLanguage = normalizeTranslateLanguage(
            prefs.getString(KEY_TRANSLATE_TARGET, "zh-Hant") ?: "zh-Hant",
        ),
        dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, true),
        powerSaverManual = prefs.getBoolean(KEY_POWER_MANUAL, false),
        powerSaverAuto = prefs.getBoolean(KEY_POWER_AUTO, true),
        updateInfoUrl = prefs.getString(KEY_UPDATE_URL, "") ?: "",
        fullscreenBrowsing = prefs.getBoolean(KEY_FULLSCREEN, true),
    )

    fun saveSettings(settings: BrowserSettings) {
        prefs.edit()
            .putString(KEY_ENGINE, settings.searchEngine.name)
            .putBoolean(KEY_JAVASCRIPT, settings.javaScriptEnabled)
            .putBoolean(KEY_DESKTOP, settings.desktopMode)
            .putBoolean(KEY_IMAGES, settings.loadImages)
            .putBoolean(KEY_DARK, settings.darkWebsites)
            .putBoolean(KEY_HISTORY, settings.saveHistory)
            .putBoolean(KEY_AUTOPLAY, settings.autoplayMedia)
            .putInt(KEY_TEXT_ZOOM, settings.textZoom)
            .putBoolean(KEY_TRACKING, settings.trackingProtection)
            .putBoolean(KEY_HTTPS_ONLY, settings.httpsOnly)
            .putString(KEY_TRANSLATE_TARGET, settings.translateTargetLanguage)
            .putBoolean(KEY_DYNAMIC_COLOR, settings.dynamicColor)
            .putBoolean(KEY_POWER_MANUAL, settings.powerSaverManual)
            .putBoolean(KEY_POWER_AUTO, settings.powerSaverAuto)
            .putString(KEY_UPDATE_URL, settings.updateInfoUrl)
            .putBoolean(KEY_FULLSCREEN, settings.fullscreenBrowsing)
            // 低頻重要寫入用 commit，確保程序被殺前已落地。
            .commit()
    }

    fun loadBookmarks(): List<SavedPage> = loadPages(KEY_BOOKMARKS)

    fun saveBookmarks(pages: List<SavedPage>) {
        synchronized(bookmarksSyncLock) {
            // 書籤與 generation 同一 editor 一次 commit，程序被殺時
            // 不會書籤已落地、generation 還沒跟上。
            prefs.edit()
                .putString(KEY_BOOKMARKS, pagesJson(pages.take(MAX_SYNC_BOOKMARKS)))
                .putLong(KEY_BOOKMARKS_GENERATION, bookmarksGeneration() + 1)
                .commit()
        }
    }

    /**
     * 書籤 + 墓碑 + generation 單一 editor 一次 commit（原子落地）：
     * 同步套用遠端資料時若分開寫，程序在兩次寫入間被殺會留下
     * 「書籤已更新、墓碑沒存」的半套狀態，已刪除書籤可能被復活。
     */
    fun saveBookmarksAndTombstones(pages: List<SavedPage>, tombstones: Map<String, Long>) {
        synchronized(bookmarksSyncLock) {
            prefs.edit()
                .putString(KEY_BOOKMARKS, pagesJson(pages.take(MAX_SYNC_BOOKMARKS)))
                .putString(KEY_BOOKMARK_TOMBSTONES, tombstonesJson(tombstones))
                .putLong(KEY_BOOKMARKS_GENERATION, bookmarksGeneration() + 1)
                .commit()
        }
    }

    /** 書籤每次寫入遞增；同步套用前後比對可偵測期間有無本地變更。 */
    fun bookmarksGeneration(): Long = prefs.getLong(KEY_BOOKMARKS_GENERATION, 0L)

    /** 書籤刪除墓碑（url -> deletedAt），JSON 物件持久化。
     * 讀取時壓未來時間、同 identity 去重，避免壞時鐘墓碑永遠有效。 */
    fun loadBookmarkTombstones(): Map<String, Long> {
        val raw = prefs.getString(KEY_BOOKMARK_TOMBSTONES, null) ?: return emptyMap()
        val parsed = runCatching {
            val obj = JSONObject(raw)
            buildMap {
                for (url in obj.keys()) {
                    if (UrlTools.isWebUrl(url)) put(url, obj.optLong(url, 0L))
                }
            }
        }.getOrDefault(emptyMap())
        return sanitizeTombstones(parsed, System.currentTimeMillis())
    }

    fun saveBookmarkTombstones(tombstones: Map<String, Long>) {
        // 與 saveBookmarks 同步 commit：呼叫端分開呼叫兩者時，
        // 不能書籤已落地、墓碑還在 apply 佇列裡被程序死亡吃掉，
        // 否則已刪除書籤會被對端舊資料復活。
        // 書籤與墓碑要一起更新時改用 saveBookmarksAndTombstones 原子寫入。
        prefs.edit()
            .putString(KEY_BOOKMARK_TOMBSTONES, tombstonesJson(tombstones))
            .commit()
    }

    private fun tombstonesJson(tombstones: Map<String, Long>): String {
        val obj = JSONObject()
        sanitizeTombstones(tombstones, System.currentTimeMillis())
            .forEach { (url, deletedAt) -> obj.put(url, deletedAt) }
        return obj.toString()
    }

    fun loadHistory(): List<SavedPage> = loadPages(KEY_HISTORY_PAGES)

    fun saveHistory(pages: List<SavedPage>) = savePages(KEY_HISTORY_PAGES, pages.take(50))

    fun loadLastPage(): SavedPage? {
        val url = prefs.getString(KEY_LAST_URL, null)?.takeIf { it.isNotBlank() } ?: return null
        return SavedPage(
            title = prefs.getString(KEY_LAST_TITLE, null)?.takeIf { it.isNotBlank() } ?: hostLabel(url),
            url = url,
            updatedAt = prefs.getLong(KEY_LAST_TIME, 0L),
        )
    }

    fun saveLastPage(page: SavedPage) {
        prefs.edit()
            .putString(KEY_LAST_TITLE, page.title)
            .putString(KEY_LAST_URL, page.url)
            .putLong(KEY_LAST_TIME, page.updatedAt)
            .apply()
    }

    fun loadTabs(): Pair<List<BrowserTab>, Long> {
        val raw = prefs.getString(KEY_TABS, null) ?: return emptyList<BrowserTab>() to 0L
        val tabs = runCatching {
            val array = JSONArray(raw)
            val seenIds = mutableSetOf<Long>()
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val url = item.optString("url").takeIf { it.isNotBlank() } ?: continue
                    // Private tabs are never restored (and never saved).
                    if (item.optBoolean("private", false)) continue
                    var id = item.optLong("id", index + 1L)
                    // Repair duplicate/missing ids instead of dropping tabs.
                    while (id <= 0L || !seenIds.add(id)) id = (seenIds.maxOrNull() ?: 0L) + 1L
                    add(
                        BrowserTab(
                            id = id,
                            title = item.optString("title"),
                            url = url,
                            updatedAt = item.optLong("updatedAt", 0L),
                        ),
                    )
                }
            }.take(MAX_TABS)
        }.getOrDefault(emptyList())
        val savedActive = prefs.getLong(KEY_ACTIVE_TAB, 0L)
        val active = savedActive.takeIf { id -> tabs.any { it.id == id } }
            ?: tabs.firstOrNull()?.id ?: 0L
        return tabs to active
    }

    fun saveTabs(tabs: List<BrowserTab>, activeTabId: Long) {
        val array = JSONArray()
        // Only non-private tabs are persisted.
        tabs.filterNot { it.isPrivate }.take(MAX_TABS).forEach { tab ->
            array.put(
                JSONObject()
                    .put("id", tab.id)
                    .put("title", tab.title)
                    .put("url", tab.url)
                    .put("updatedAt", tab.updatedAt),
            )
        }
        prefs.edit()
            .putString(KEY_TABS, array.toString())
            .putLong(KEY_ACTIVE_TAB, activeTabId)
            .apply()
    }

    fun loadQuickSites(): List<QuickSite> {
        val raw = prefs.getString(KEY_QUICK_SITES, null) ?: return DEFAULT_QUICK_SITES
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val url = item.optString("url").takeIf { UrlTools.isWebUrl(it) } ?: continue
                    add(
                        QuickSite(
                            name = item.optString("name").takeIf { it.isNotBlank() }
                                ?: hostLabel(url),
                            url = url,
                        ),
                    )
                }
            }.distinctBy { UrlTools.identityKey(it.url) }.take(MAX_QUICK_SITES)
        }.getOrDefault(DEFAULT_QUICK_SITES)
    }

    fun saveQuickSites(sites: List<QuickSite>) {
        val array = JSONArray()
        sites.distinctBy { UrlTools.identityKey(it.url) }.take(MAX_QUICK_SITES).forEach { site ->
            array.put(JSONObject().put("name", site.name).put("url", site.url))
        }
        prefs.edit().putString(KEY_QUICK_SITES, array.toString()).apply()
    }

    fun clearLastPage() {
        prefs.edit()
            .remove(KEY_LAST_TITLE)
            .remove(KEY_LAST_URL)
            .remove(KEY_LAST_TIME)
            .apply()
    }

    private fun loadPages(key: String): List<SavedPage> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        // 本地未來時間（壞時鐘寫入）讀出時壓到現在，與遠端 decode 一致，
        // 不讓它在合併/排序裡永遠贏、或壓過墓碑。
        val now = System.currentTimeMillis()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val url = item.optString("url").takeIf { it.isNotBlank() } ?: continue
                    add(
                        SavedPage(
                            title = item.optString("title").takeIf { it.isNotBlank() } ?: hostLabel(url),
                            url = url,
                            updatedAt = item.optLong("updatedAt", 0L).coerceIn(0L, now),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList()).distinctBy { UrlTools.identityKey(it.url) }
    }

    private fun pagesJson(pages: List<SavedPage>): String {
        val array = JSONArray()
        pages.distinctBy { UrlTools.identityKey(it.url) }.forEach { page ->
            array.put(
                JSONObject()
                    .put("title", page.title)
                    .put("url", page.url)
                    .put("updatedAt", page.updatedAt),
            )
        }
        return array.toString()
    }

    private fun savePages(key: String, pages: List<SavedPage>, commit: Boolean = false) {
        val editor = prefs.edit().putString(key, pagesJson(pages))
        // 書籤是低頻重要寫入用 commit；歷史紀錄高頻維持 apply。
        if (commit) editor.commit() else editor.apply()
    }

    private companion object {
        const val KEY_ENGINE = "search_engine"
        const val KEY_JAVASCRIPT = "javascript"
        const val KEY_DESKTOP = "desktop_mode"
        const val KEY_IMAGES = "load_images"
        const val KEY_DARK = "dark_websites"
        const val KEY_HISTORY = "save_history"
        const val KEY_AUTOPLAY = "autoplay_media"
        const val KEY_TEXT_ZOOM = "text_zoom"
        const val KEY_BOOKMARKS = "bookmarks"
        const val KEY_BOOKMARK_TOMBSTONES = "bookmark_tombstones"
        const val KEY_BOOKMARKS_GENERATION = "bookmarks_generation"
        const val KEY_HISTORY_PAGES = "history_pages"
        const val KEY_LAST_TITLE = "last_title"
        const val KEY_LAST_URL = "last_url"
        const val KEY_LAST_TIME = "last_time"
        const val KEY_TABS = "tabs"
        const val KEY_ACTIVE_TAB = "active_tab"
        const val KEY_TRACKING = "tracking_protection"
        const val KEY_HTTPS_ONLY = "https_only"
        const val KEY_QUICK_SITES = "quick_sites"
        const val KEY_TRANSLATE_TARGET = "translate_target"
        const val KEY_DYNAMIC_COLOR = "dynamic_color"
        const val KEY_POWER_MANUAL = "power_saver_manual"
        const val KEY_POWER_AUTO = "power_saver_auto"
        const val KEY_UPDATE_URL = "update_info_url"
        const val KEY_FULLSCREEN = "fullscreen_browsing"
    }
}

object UrlTools {
    private val schemePattern = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.+")
    private val hostPattern = Regex(
        "^(localhost|\\d{1,3}(?:\\.\\d{1,3}){3}|\\[[0-9a-fA-F:]+\\]|" +
            "[\\p{L}\\p{N}-]+(?:\\.[\\p{L}\\p{N}-]+)+)(?::\\d{1,5})?(?:[/?#].*)?$",
    )

    fun normalize(input: String, searchEngine: SearchEngine): String {
        val value = input.trim()
        if (value.isEmpty()) return searchEngine.searchUrl("")

        if (schemePattern.matches(value)) {
            val scheme = value.substringBefore("://").lowercase(Locale.ROOT)
            if (scheme == "http" || scheme == "https") return encodeHostIfNeeded(value)
            return searchEngine.searchUrl(value)
        }

        if (value.startsWith("about:", ignoreCase = true) || value.startsWith("data:", ignoreCase = true)) {
            return value
        }

        val looksLikeHost = !value.contains(' ') && hostPattern.matches(value)
        if (!looksLikeHost) return searchEngine.searchUrl(value)

        val isLocal = value.startsWith("localhost", ignoreCase = true) ||
            value.startsWith("127.") ||
            value.startsWith("[::1]")
        val scheme = if (isLocal) "http" else "https"
        return encodeHostIfNeeded("$scheme://$value")
    }

    fun isWebUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        // 整串不得含空白或控制字元（避免 https://exam ple.com 之類壞網址入庫）。
        if (url.any { it <= ' ' || it == '\u007F' }) return false
        val scheme = url.substringBefore("://", "").lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return false
        // scheme 之外還要求 host 非空（https://、https:///path、https://:8080 都不合格）。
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

    /**
     * Identity key for bookmark/tombstone matching: scheme and host are
     * lowercased, the default port (80/443) is dropped, and an empty path
     * equals "/". Path/query/fragment keep their original case and form,
     * and the displayed URL is never rewritten — this key is only for
     * deciding whether two URLs are the same bookmark.
     * 非標準寫法（解析不出 authority）退回原字串精確比對。
     */
    fun identityKey(url: String): String {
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

    fun hostLabel(url: String): String {
        val host = runCatching { URI(url).host }.getOrNull()
            ?.removePrefix("www.")
            ?.takeIf { it.isNotBlank() }
        return host ?: url.removePrefix("https://").removePrefix("http://").substringBefore('/')
    }

    private fun encodeHostIfNeeded(url: String): String {
        return runCatching {
            val uri = URI(url)
            val host = uri.host ?: return url
            val asciiHost = IDN.toASCII(host)
            if (asciiHost == host) {
                url
            } else {
                URI(
                    uri.scheme,
                    uri.userInfo,
                    asciiHost,
                    uri.port,
                    uri.path,
                    uri.query,
                    uri.fragment,
                ).toString()
            }
        }.getOrDefault(url)
    }
}

fun hostLabel(url: String): String = UrlTools.hostLabel(url)

/**
 * Local-only address suggestions from bookmarks, history and quick sites.
 * Nothing leaves the watch. Ranking: host prefix > title prefix > contains,
 * bookmarks before history at equal score, most recent first within a tier.
 */
object SuggestionEngine {
    fun suggest(
        query: String,
        bookmarks: List<SavedPage>,
        history: List<SavedPage>,
        quickSites: List<QuickSite>,
        limit: Int = 5,
    ): List<SavedPage> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) {
            // Empty query: most recent history first, then bookmarks, then
            // quick sites, so the search screen is useful before typing.
            return (history.sortedByDescending { it.updatedAt } + bookmarks +
                quickSites.map { SavedPage(it.name, it.url, 0L) })
                .distinctBy { UrlTools.identityKey(it.url) }
                .take(limit)
        }
        data class Scored(val page: SavedPage, val score: Int, val sourceRank: Int)
        val candidates = buildList {
            bookmarks.forEach { add(it to 0) }
            quickSites.forEach { add(SavedPage(it.name, it.url, 0L) to 1) }
            history.forEach { add(it to 2) }
        }
        return candidates.mapNotNull { (page, sourceRank) ->
            val host = hostLabel(page.url).lowercase(Locale.ROOT)
            val title = page.title.lowercase(Locale.ROOT)
            val url = page.url.lowercase(Locale.ROOT)
            val score = when {
                host.startsWith(q) -> 0
                title.startsWith(q) -> 1
                host.contains(q) -> 2
                title.contains(q) -> 3
                url.contains(q) -> 4
                else -> return@mapNotNull null
            }
            Scored(page, score, sourceRank)
        }.sortedWith(
            compareBy<Scored> { it.score }
                .thenBy { it.sourceRank }
                .thenByDescending { it.page.updatedAt },
        ).distinctBy { UrlTools.identityKey(it.page.url) }
            .take(limit)
            .map { it.page }
    }
}

/** Download filename handling: RFC 5987 aware and path-traversal safe. */
object DownloadTools {
    fun guessFileName(uri: String, contentDisposition: String?, mimeType: String?): String {
        val raw = dispositionFileName(contentDisposition)
            ?: uri.substringBefore('?').substringBefore('#')
                .substringAfterLast('/')
                .takeIf { it.isNotBlank() && it.contains('.') }
                ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
        val sanitized = sanitize(raw)
        if (sanitized != null) return sanitized
        val extension = when (mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)) {
            "application/pdf" -> "pdf"
            "application/zip" -> "zip"
            "image/png" -> "png"
            "image/jpeg" -> "jpg"
            "image/gif" -> "gif"
            "image/webp" -> "webp"
            "text/plain" -> "txt"
            "audio/mpeg" -> "mp3"
            "video/mp4" -> "mp4"
            else -> "bin"
        }
        return "download.$extension"
    }

    private fun dispositionFileName(contentDisposition: String?): String? {
        if (contentDisposition.isNullOrBlank()) return null
        // RFC 5987: filename*=UTF-8''%E5%90%8D%E7%A8%B1.pdf
        Regex("""filename\*\s*=\s*([^;]+)""", RegexOption.IGNORE_CASE)
            .find(contentDisposition)?.groupValues?.get(1)?.trim()?.trim('"')
            ?.let { value ->
                val encoded = value.substringAfter("''", value)
                return runCatching {
                    java.net.URLDecoder.decode(encoded.replace("+", "%2B"), "UTF-8")
                }.getOrNull() ?: encoded
            }
        return Regex("""filename\s*=\s*"?([^";]+)"?""", RegexOption.IGNORE_CASE)
            .find(contentDisposition)?.groupValues?.get(1)?.trim()
    }

    /**
     * 檔名 UTF-8 byte 上限。ext4 單一檔名上限 255 bytes；預留副檔名、
     * 下載暫存 ".part" 與重名後綴 " (99)" 的空間，截斷後仍放得下。
     */
    const val MAX_FILE_NAME_BYTES = 200

    /** Strips directory components and characters unsafe on watch storage.
     * 截斷以 UTF-8 byte 計（中文一字 3 bytes），不切斷 surrogate pair，
     * 且保留副檔名，否則長檔名下載會變成無副檔名打不開。 */
    fun sanitize(name: String?): String? {
        if (name.isNullOrBlank()) return null
        val cleaned = name.replace('\\', '/').substringAfterLast('/')
            .replace(Regex("[\\u0000-\\u001F<>:\"|?*]"), "_")
            .trim().trim('.')
        if (cleaned.isBlank() || cleaned == "." || cleaned == "..") return null
        if (utf8Bytes(cleaned) <= MAX_FILE_NAME_BYTES) return cleaned
        val dot = cleaned.lastIndexOf('.')
        val extension = if (dot > 0) cleaned.substring(dot) else ""
        // 副檔名本身太長就不當副檔名保留，整串截斷。
        if (extension.isEmpty() || utf8Bytes(extension) > 40) {
            return truncateUtf8(cleaned, MAX_FILE_NAME_BYTES)
                .trimEnd('.', ' ').takeIf { it.isNotBlank() }
        }
        val stem = truncateUtf8(
            cleaned.substring(0, dot), MAX_FILE_NAME_BYTES - utf8Bytes(extension),
        ).trimEnd('.', ' ')
        return if (stem.isNotBlank()) stem + extension
        else truncateUtf8(cleaned, MAX_FILE_NAME_BYTES).trimEnd('.', ' ')
            .takeIf { it.isNotBlank() }
    }

    fun uniqueName(fileName: String, exists: (String) -> Boolean): String {
        if (!exists(fileName)) return fileName
        val dot = fileName.lastIndexOf('.')
        val stem = if (dot > 0) fileName.substring(0, dot) else fileName
        val extension = if (dot > 0) fileName.substring(dot) else ""
        var counter = 1
        while (true) {
            val suffix = " ($counter)"
            // 重名後綴也算進 byte 上限，必要時再截主檔名。
            val budget = MAX_FILE_NAME_BYTES - utf8Bytes(suffix) - utf8Bytes(extension)
            val candidate = truncateUtf8(stem, budget.coerceAtLeast(1)) + suffix + extension
            if (!exists(candidate)) return candidate
            counter++
        }
    }

    internal fun utf8Bytes(value: String): Int =
        value.toByteArray(StandardCharsets.UTF_8).size

    /** Truncates to at most [maxBytes] UTF-8 bytes without splitting a
     * surrogate pair (iterates code points, not chars). */
    internal fun truncateUtf8(value: String, maxBytes: Int): String {
        if (maxBytes <= 0) return ""
        if (utf8Bytes(value) <= maxBytes) return value
        val out = StringBuilder()
        var used = 0
        var index = 0
        while (index < value.length) {
            val codePoint = value.codePointAt(index)
            val charCount = Character.charCount(codePoint)
            val bytes = when {
                codePoint < 0x80 -> 1
                codePoint < 0x800 -> 2
                codePoint < 0x10000 -> 3
                else -> 4
            }
            if (used + bytes > maxBytes) break
            out.append(value, index, index + charCount)
            used += bytes
            index += charCount
        }
        return out.toString()
    }
}
