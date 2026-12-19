package com.kuo.wearbrowser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerSaverUpdateTest {
    @Test
    fun manualPowerSavingStaysOn() {
        assertTrue(isPowerSaving(manual = true, auto = false, batteryLevel = 100, charging = true))
    }

    @Test
    fun autoPowerSavingBelow20NotCharging() {
        assertTrue(isPowerSaving(manual = false, auto = true, batteryLevel = 19, charging = false))
        assertFalse(isPowerSaving(manual = false, auto = true, batteryLevel = 20, charging = false))
        assertFalse(isPowerSaving(manual = false, auto = true, batteryLevel = 10, charging = true))
        assertFalse(isPowerSaving(manual = false, auto = false, batteryLevel = 10, charging = false))
        assertFalse(isPowerSaving(manual = false, auto = true, batteryLevel = -1, charging = false))
        // 0% 也算低電量。
        assertTrue(isPowerSaving(manual = false, auto = true, batteryLevel = 0, charging = false))
    }

    @Test
    fun effectiveSettingsDropImagesAndAutoplay() {
        val settings = BrowserSettings(loadImages = true, autoplayMedia = true)
        val effective = effectiveSettings(settings, powerSaving = true)
        assertFalse(effective.loadImages)
        assertFalse(effective.autoplayMedia)
        assertEquals(settings, effectiveSettings(settings, powerSaving = false))
    }

    @Test
    fun parseUpdateInfoJson() {
        val info = parseUpdateInfo(
            """{"versionCode": 10, "versionName": "2.7", "apkUrl": "https://example.com/app.apk"}""",
        )
        assertEquals(10, info?.versionCode)
        assertEquals("2.7", info?.versionName)
        assertEquals("https://example.com/app.apk", info?.apkUrl)
        assertNull(parseUpdateInfo("""{"versionName":"2.7"}"""))
        assertNull(parseUpdateInfo("not json"))
    }

    @Test
    fun mergeAndCodecBookmarks() {
        val local = listOf(SavedPage("A", "https://a.example", 100))
        val remote = listOf(
            SavedPage("A2", "https://a.example", 200),
            SavedPage("B", "https://b.example", 150),
        )
        val merged = mergeBookmarks(local, remote)
        assertEquals(2, merged.size)
        assertEquals("A2", merged.first().title)
        assertEquals(merged, decodeBookmarks(encodeBookmarks(merged)))
        assertTrue(decodeBookmarks(listOf("garbage")).isEmpty())
    }
}

class UpdateHardeningTest {
    @Test
    fun parseUpdateInfoUnescapesSlashes() {
        val info = parseUpdateInfo(
            """{"versionCode":11,"versionName":"2.8","apkUrl":"https:\/\/example.com\/app.apk"}""",
        )
        assertEquals("https://example.com/app.apk", info?.apkUrl)
    }

    @Test
    fun updateUrlsMustBeHttps() {
        assertTrue(isHttpsUrl("https://example.com/update.json"))
        assertFalse(isHttpsUrl("http://example.com/update.json"))
        assertFalse(isHttpsUrl("https://"))
        assertFalse(isHttpsUrl(""))
    }

    @Test
    fun safeUpdateFileNameBlocksTraversal() {
        assertEquals("wear-browser-2.7.apk", safeUpdateApkFileName("2.7"))
        val evil = safeUpdateApkFileName("../../etc/passwd")
        assertFalse(evil.contains("/"))
        assertFalse(evil.contains(".."))
        assertEquals("wear-browser-update.apk", safeUpdateApkFileName("///"))
    }

    @Test
    fun bookmarkCodecSurvivesTabsAndNewlinesInTitle() {
        val pages = listOf(SavedPage("標題\t含\n換行", "https://a.example", 123))
        val decoded = decodeBookmarks(encodeBookmarks(pages))
        assertEquals(1, decoded.size)
        assertEquals("https://a.example", decoded.first().url)
        assertEquals(123L, decoded.first().updatedAt)
    }

    @Test
    fun decodeBookmarksRejectsNonWebUrls() {
        assertTrue(decodeBookmarks(listOf("x\tjavascript:alert(1)\t1")).isEmpty())
        assertTrue(decodeBookmarks(listOf("x\tfile:///etc/passwd\t1")).isEmpty())
    }

    @Test
    fun tombstoneMergeExcludesDeletedBookmarks() {
        val local = listOf(
            SavedPage("A", "https://a.example", 100),
            SavedPage("B", "https://b.example", 100),
        )
        val remote = listOf(SavedPage("A", "https://a.example", 100))
        // deletedAt >= updatedAt 時排除，避免刪除被復活。
        val merged = mergeBookmarks(
            local, remote, mapOf("https://a.example" to 100L),
        )
        assertEquals(listOf("https://b.example"), merged.map { it.url })
        // 刪除後重新加入（updatedAt 較新）則保留。
        val reAdded = mergeBookmarks(
            listOf(SavedPage("A", "https://a.example", 200)),
            emptyList(),
            mapOf("https://a.example" to 100L),
        )
        assertEquals(1, reAdded.size)
    }

    @Test
    fun tombstoneEncodeDecodeRoundTrip() {
        val pages = listOf(SavedPage("A", "https://a.example", 100))
        val tombstones = mapOf("https://gone.example" to 500L)
        val lines = encodeBookmarks(pages, tombstones)
        assertTrue(lines.any { it == "\thttps://gone.example\t500\tdeleted" })
        // decodeBookmarks 跳過墓碑行，墓碑由 decodeBookmarkTombstones 解析。
        assertEquals(pages, decodeBookmarks(lines))
        assertEquals(tombstones, decodeBookmarkTombstones(lines))
        // 同 url 多筆墓碑取最大 deletedAt，非 web url 不收。
        assertEquals(
            mapOf("https://a.example" to 9L),
            decodeBookmarkTombstones(
                listOf(
                    "\thttps://a.example\t5\tdeleted",
                    "\thttps://a.example\t9\tdeleted",
                    "\tjavascript:alert(1)\t9\tdeleted",
                ),
            ),
        )
    }

    @Test
    fun mergeTombstonesKeepsNewestAndDropsOld() {
        val now = System.currentTimeMillis()
        val merged = mergeTombstones(
            mapOf("https://a.example" to now - 1000, "https://old.example" to now - 91L * 24 * 3600 * 1000),
            mapOf("https://a.example" to now - 500),
        )
        assertEquals(mapOf("https://a.example" to now - 500), merged)
    }

    @Test
    fun decodeBookmarksClampsFutureTimestampAndTitle() {
        val future = System.currentTimeMillis() + 1_000_000_000_000L
        val decoded = decodeBookmarks(
            listOf("${"標".repeat(300)}\thttps://a.example\t$future"),
        )
        assertEquals(1, decoded.size)
        assertTrue(decoded.first().updatedAt <= System.currentTimeMillis())
        assertEquals(200, decoded.first().title.length)
    }

    @Test
    fun encodeBookmarksTruncatesWhenOversized() {
        // 500 筆長標題書籤超過筆數上限：保留前面（最新）、丟最舊；
        // 總量以 Parcel（UTF-16）估計壓在預算內。
        val pages = (0 until 500).map {
            SavedPage("t".repeat(200), "https://example.com/$it", 500L - it)
        }
        val lines = encodeBookmarks(pages)
        val estimated = lines.sumOf { parcelLineBytes(it) } + SYNC_PAYLOAD_BASE_BYTES
        assertTrue(estimated <= MAX_SYNC_PARCEL_BYTES)
        assertTrue(lines.size < pages.size)
        assertTrue(lines.first().contains("https://example.com/0\t"))
        // 單次送出上限與手機端一致：書籤 100、墓碑 500 分開計算
        // （墓碑儲存上限 2000，送不完 truncated 回報）。
        val manyTombstones = (0 until 1000).associate {
            "https://gone.example/$it" to (1000L + it)
        }
        val withTombstones = encodeBookmarksDetailed(pages.take(300), manyTombstones)
        assertEquals(100, decodeBookmarks(withTombstones.lines).size)
        assertEquals(500, decodeBookmarkTombstones(withTombstones.lines).size)
        assertTrue(withTombstones.truncated)
    }

    @Test
    fun urlIdentityKeyNormalizesSchemeHostPortAndEmptyPath() {
        assertEquals(
            UrlTools.identityKey("https://example.com"),
            UrlTools.identityKey("HTTPS://Example.COM:443/"),
        )
        assertEquals(
            UrlTools.identityKey("http://example.com/a?B=C"),
            UrlTools.identityKey("HTTP://EXAMPLE.com:80/a?B=C"),
        )
        // 非預設 port、path 大小寫不同仍是不同書籤。
        assertTrue(
            UrlTools.identityKey("https://example.com:8443/") !=
                UrlTools.identityKey("https://example.com/"),
        )
        assertTrue(
            UrlTools.identityKey("https://example.com/A") !=
                UrlTools.identityKey("https://example.com/a"),
        )
    }

    @Test
    fun mergeBookmarksDedupesByIdentityAndTombstoneMatchesVariant() {
        val merged = mergeBookmarks(
            listOf(SavedPage("舊", "https://example.com", 100)),
            listOf(SavedPage("新", "HTTPS://Example.COM:443/", 200)),
        )
        assertEquals(1, merged.size)
        assertEquals("新", merged.first().title)
        // 顯示 URL 保留最新一筆的原值，不被 identity key 改寫。
        assertEquals("HTTPS://Example.COM:443/", merged.first().url)
        // 墓碑以不同寫法記錄也擋得住同一書籤。
        val deleted = mergeBookmarks(
            listOf(SavedPage("A", "https://example.com/", 100)),
            emptyList(),
            mapOf("HTTPS://EXAMPLE.com:443" to 150L),
        )
        assertTrue(deleted.isEmpty())
    }

    @Test
    fun futureTombstoneIsClampedNotEternal() {
        val future = System.currentTimeMillis() + 1_000_000_000_000L
        val decoded = decodeBookmarkTombstones(
            listOf("\thttps://a.example\t$future\tdeleted"),
        )
        assertTrue(decoded.getValue("https://a.example") <= System.currentTimeMillis())
        val merged = mergeTombstones(mapOf("https://a.example" to future), emptyMap())
        assertTrue(merged.getValue("https://a.example") <= System.currentTimeMillis())
        // 壓正後，之後重新加入（updatedAt 較新）能保留，不被未來墓碑永遠擋住。
        // mergeBookmarks 會把本地未來 updatedAt 壓到現在，故以壓正值本身
        // 當重新加入時間、墓碑退 1 秒，避免同毫秒競態讓測試不穩定。
        val clamped = merged.getValue("https://a.example")
        val reAdded = mergeBookmarks(
            listOf(SavedPage("A", "https://a.example", clamped)),
            emptyList(),
            mapOf("https://a.example" to clamped - 1000),
        )
        assertEquals(1, reAdded.size)
    }

    @Test
    fun encodeSkipsOversizedSingleBookmarkKeepsOthers() {
        val hugeUrl = "https://example.com/" + "a".repeat(200_000)
        val pages = listOf(
            SavedPage("超大", hugeUrl, 300),
            SavedPage("正常", "https://b.example", 200),
        )
        val tombstones = mapOf("https://gone.example" to 100L)
        val encoded = encodeBookmarksDetailed(pages, tombstones)
        assertTrue(encoded.truncated)
        // 超大單筆被跳過，其他書籤與墓碑照送，不送空清單清空對端。
        assertEquals(
            listOf("https://b.example"),
            decodeBookmarks(encoded.lines).map { it.url },
        )
        assertEquals(tombstones, decodeBookmarkTombstones(encoded.lines))
        // 無截斷時旗標為 false。
        assertFalse(encodeBookmarksDetailed(pages.drop(1), tombstones).truncated)
    }

    @Test
    fun parseUpdateInfoUnescapesJsonStrings() {
        val info = parseUpdateInfo(
            "{\"versionCode\":12," +
                "\"versionName\":\"2.9\\u7248\\\"x\\\"\\\\\"," +
                "\"apkUrl\":\"https:\\/\\/example.com\\u002fapp.apk\"}",
        )
        assertEquals(12, info?.versionCode)
        assertEquals("2.9版\"x\"\\", info?.versionName)
        assertEquals("https://example.com/app.apk", info?.apkUrl)
        // Surrogate pair（emoji）正確還原。
        val emoji = parseUpdateInfo(
            "{\"versionCode\":1,\"versionName\":\"\\uD83D\\uDE00\"," +
                "\"apkUrl\":\"https://example.com/a.apk\"}",
        )
        assertEquals("\uD83D\uDE00", emoji?.versionName)
    }

    @Test
    fun mergeBookmarksClampsLocalFutureTimestamp() {
        val future = System.currentTimeMillis() + 1_000_000_000_000L
        // 本地壞時鐘的未來時間壓到現在，不永遠贏過合併。
        val merged = mergeBookmarks(
            listOf(SavedPage("A", "https://a.example", future)),
            listOf(SavedPage("B", "https://b.example", 100)),
        )
        assertTrue(merged.all { it.updatedAt <= System.currentTimeMillis() })
        // 負數時間壓到 0。
        val negative = mergeBookmarks(
            listOf(SavedPage("A", "https://a.example", -5)),
            emptyList(),
        )
        assertEquals(0L, negative.first().updatedAt)
    }

    @Test
    fun bookmarkLinesNeedTimestampClampDetectsFuture() {
        val now = System.currentTimeMillis()
        val future = now + 1_000_000_000_000L
        // 未來時間的書籤/墓碑行都要觸發 clamp 回送判斷。
        assertTrue(
            bookmarkLinesNeedTimestampClamp(
                listOf("A\thttps://a.example\t$future"), now,
            ),
        )
        assertTrue(
            bookmarkLinesNeedTimestampClamp(
                listOf("\thttps://a.example\t$future\tdeleted"), now,
            ),
        )
        assertTrue(
            bookmarkLinesNeedTimestampClamp(
                listOf("A\thttps://a.example\t-1"), now,
            ),
        )
        // 正常時間、非 web url、壞行不觸發。
        assertFalse(
            bookmarkLinesNeedTimestampClamp(
                listOf("A\thttps://a.example\t$now"), now,
            ),
        )
        assertFalse(
            bookmarkLinesNeedTimestampClamp(
                listOf("x\tjavascript:alert(1)\t$future", "garbage"), now,
            ),
        )
    }

    @Test
    fun encodeReservesByteBudgetForNewestTombstone() {
        // 100 筆大書籤足以吃光 90KB 預算，墓碑不能被餓死：
        // 至少最新一筆墓碑要送出，且總量仍在預算內、truncated 回報。
        val pages = (0 until 100).map {
            SavedPage(
                "t".repeat(200),
                "https://example.com/${"a".repeat(800)}/$it",
                1000L - it,
            )
        }
        val tombstones = mapOf(
            "https://gone.example/newest" to 2000L,
            "https://gone.example/older" to 1000L,
        )
        val encoded = encodeBookmarksDetailed(pages, tombstones)
        assertTrue(encoded.truncated)
        val decodedTombstones = decodeBookmarkTombstones(encoded.lines)
        assertEquals(2000L, decodedTombstones["https://gone.example/newest"])
        val estimated = encoded.lines.sumOf { parcelLineBytes(it) } +
            SYNC_PAYLOAD_BASE_BYTES
        assertTrue(estimated <= MAX_SYNC_PARCEL_BYTES)
    }

    @Test
    fun parseUpdateInfoStringVersionCodeAndTopLevelOnly() {
        // versionCode 字串型也要接受；巢狀 metadata 的同名字段在前面
        // 也不能被誤取，只認頂層欄位。
        val info = parseUpdateInfo(
            """{"metadata":{"versionCode":1,"versionName":"0.1",""" +
                """"apkUrl":"https://evil.example/x.apk"},""" +
                """"versionCode":"42","versionName":"3.0",""" +
                """"apkUrl":"https://example.com/app.apk"}""",
        )
        assertEquals(42, info?.versionCode)
        assertEquals("3.0", info?.versionName)
        assertEquals("https://example.com/app.apk", info?.apkUrl)
        // 只有巢狀 versionCode、頂層沒有，視為缺欄位。
        assertNull(parseUpdateInfo("""{"metadata":{"versionCode":42}}"""))
        // 字串值裡出現的同名文字不算欄位。
        val tricky = parseUpdateInfo(
            """{"versionName":"\"versionCode\":1","versionCode":7}""",
        )
        assertEquals(7, tricky?.versionCode)
    }
}


class SyncHardening31Test {
    @Test
    fun parcelLineBytesCountsUtf16() {
        // DataMap Parcel 是 UTF-16：ASCII 與中文同字數同成本，
        // 不能用 UTF-8 byte 數估（ASCII 會低估一半）。
        assertEquals(2 * 4 + PARCEL_LINE_OVERHEAD_BYTES, parcelLineBytes("abcd"))
        assertEquals(parcelLineBytes("abcd"), parcelLineBytes("標題標題"))
        assertTrue(MAX_SYNC_PARCEL_BYTES < 100 * 1024)
    }

    @Test
    fun encodeParcelBudgetCapsAsciiPayload() {
        // 100 筆 ASCII 長 URL：UTF-8 估計放得下、Parcel 估計放不下，
        // 必須以 Parcel 預算截斷且回報 truncated。
        val pages = (0 until 100).map {
            SavedPage(
                "t".repeat(200),
                "https://example.com/${"a".repeat(400)}/$it",
                1000L - it,
            )
        }
        val encoded = encodeBookmarksDetailed(pages)
        assertTrue(encoded.truncated)
        assertTrue(encoded.lines.size < 100)
        val estimated = encoded.lines.sumOf { parcelLineBytes(it) } +
            SYNC_PAYLOAD_BASE_BYTES
        assertTrue(estimated <= MAX_SYNC_PARCEL_BYTES)
    }

    @Test
    fun tombstoneStorageCapKeeps2000Not500() {
        // save/merge 階段上限 2000：600 筆墓碑不先丟最舊，
        // encode 單次只送 500 並以 truncated 回報部分同步。
        val now = System.currentTimeMillis()
        val many = (0 until 600).associate {
            "https://gone.example/$it" to (now - it)
        }
        assertEquals(600, mergeTombstones(many, emptyMap()).size)
        val encoded = encodeBookmarksDetailed(emptyList(), many)
        assertTrue(encoded.truncated)
        assertEquals(MAX_SYNC_TOMBSTONES, encoded.tombstonesSent)
        // 超過儲存上限才淘汰最舊，保留最新 2000。
        val huge = (0 until 2500).associate {
            "https://gone.example/$it" to (now - it)
        }
        val merged = mergeTombstones(huge, emptyMap())
        assertEquals(MAX_STORED_TOMBSTONES, merged.size)
        assertTrue(merged.containsKey("https://gone.example/0"))
        assertFalse(merged.containsKey("https://gone.example/2499"))
    }

    @Test
    fun tombstoneRotationReachesOlderBatches() {
        // 1200 筆墓碑：最新一筆永遠送出，其餘依游標輪替，
        // 較舊墓碑不會永遠排在最新 500 筆之後餓死。
        val tombstones = (0 until 1200).associate {
            "https://gone.example/$it" to (10_000L + it)
        }
        val first = encodeBookmarksDetailed(emptyList(), tombstones, 0)
        assertTrue(first.truncated)
        assertEquals(499, first.nextTombstoneCursor)
        val firstSent = decodeBookmarkTombstones(first.lines)
        assertTrue(firstSent.containsKey("https://gone.example/1199"))
        assertTrue(firstSent.containsKey("https://gone.example/700"))
        assertFalse(firstSent.containsKey("https://gone.example/699"))

        val second = encodeBookmarksDetailed(
            emptyList(), tombstones, first.nextTombstoneCursor,
        )
        assertEquals(998, second.nextTombstoneCursor)
        val secondSent = decodeBookmarkTombstones(second.lines)
        // 最新一筆仍在，輪替批次接到上一批之後。
        assertTrue(secondSent.containsKey("https://gone.example/1199"))
        assertTrue(secondSent.containsKey("https://gone.example/699"))
        assertFalse(secondSent.containsKey("https://gone.example/700"))

        val third = encodeBookmarksDetailed(
            emptyList(), tombstones, second.nextTombstoneCursor,
        )
        // 輪完一圈游標回 0，最舊墓碑也送得到。
        assertEquals(0, third.nextTombstoneCursor)
        assertTrue(
            decodeBookmarkTombstones(third.lines)
                .containsKey("https://gone.example/0"),
        )
    }

    @Test
    fun clampForceKeysToleranceAndDedup() {
        val now = 1_000_000_000L
        // 小偏差（容忍內）只 clamp、不強制回送。
        assertTrue(
            timestampClampForceKeys(
                listOf("A\thttps://a.example\t${now + 60_000}"), now,
            ).isEmpty(),
        )
        // 大偏差書籤/墓碑都要回送一次；負數也要。
        val large = now + 3_600_000L
        assertEquals(
            setOf("bookmark|https://a.example/"),
            timestampClampForceKeys(
                listOf("A\thttps://a.example\t$large"), now,
            ),
        )
        assertEquals(
            setOf("deleted|https://a.example/"),
            timestampClampForceKeys(
                listOf("\thttps://a.example\t$large\tdeleted"), now,
            ),
        )
        assertEquals(
            setOf("bookmark|https://a.example/"),
            timestampClampForceKeys(
                listOf("A\thttps://a.example\t-1"), now,
            ),
        )
        // 已強制回送過的同一 identity 在抑制期內不重送，
        // 即使原始時間戳每輪不同（encode 壓成送出當下）也擋得住。
        val forcedAt = mapOf("bookmark|https://a.example/" to now - 1000)
        assertTrue(
            clampKeysToForce(
                listOf("A\thttps://a.example\t${large + 5000}"),
                forcedAt, now,
            ).isEmpty(),
        )
        // 抑制期過後可再回送一次，不永久放棄收斂。
        val expired = mapOf(
            "bookmark|https://a.example/" to now - CLAMP_FORCE_SUPPRESS_MS - 1,
        )
        assertEquals(
            setOf("bookmark|https://a.example/"),
            clampKeysToForce(
                listOf("A\thttps://a.example\t$large"), expired, now,
            ),
        )
        // 書籤與墓碑分開去重：書籤回送過不擋墓碑回送（刪除要壓正）。
        assertEquals(
            setOf("deleted|https://a.example/"),
            clampKeysToForce(
                listOf("\thttps://a.example\t$large\tdeleted"),
                forcedAt, now,
            ),
        )
    }
}
