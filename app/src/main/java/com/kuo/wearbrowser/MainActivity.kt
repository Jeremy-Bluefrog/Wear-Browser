package com.kuo.wearbrowser

import android.app.Activity
import android.app.RemoteInput
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.material3.Text
import androidx.wear.input.RemoteInputIntentHelper
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.TranslationsController
import org.mozilla.geckoview.WebResponse
import java.io.File
import java.io.InputStream
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlinx.coroutines.delay

/**
 * Guards the in-app update check/download across Activity recreation, so a
 * rebuilt UI cannot start a second download into the same .part file.
 */
private val updateCheckInProgress = AtomicBoolean(false)

/** Subdirectory (inside the downloads dir) holding private-tab downloads. */
private const val PRIVATE_DOWNLOAD_DIR_NAME = ".private"

class MainActivity : ComponentActivity() {
    private var incomingUrlEvent by mutableStateOf<Pair<Long, String?>>(0L to null)
    private var tileActionEvent by mutableStateOf<Pair<Long, String?>>(0L to null)
    private var activityVisible by mutableStateOf(true)
    private var trimEvent by mutableStateOf(0L)
    // Bumped on every return to the foreground: re-reads the dynamic
    // color scheme so watch-face color changes apply without a restart.
    private var themeRefreshEvent by mutableStateOf(0L)
    private var dynamicColorEnabled by mutableStateOf(true)
    private var reduceMotion by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only a fresh launch consumes the intent: on recreation (rotation,
        // process restore) the same data/extra must not reopen the old
        // external link or replay the Tile action.
        if (savedInstanceState == null) {
            incomingUrlEvent = System.nanoTime() to intent?.dataString
            tileActionEvent = System.nanoTime() to intent?.getStringExtra(EXTRA_TILE_ACTION)
        }
        clearConsumedIntent()
        dynamicColorEnabled = BrowserStore(applicationContext).loadSettings().dynamicColor
        setContent {
            WearBrowserTheme(
                dynamicColorEnabled = dynamicColorEnabled,
                refreshKey = themeRefreshEvent,
                reduceMotion = reduceMotion,
            ) {
                BrowserApp(
                    incomingUrlEvent = incomingUrlEvent,
                    onIncomingUrlConsumed = {
                        incomingUrlEvent = incomingUrlEvent.first to null
                    },
                    tileActionEvent = tileActionEvent,
                    onTileActionConsumed = {
                        tileActionEvent = tileActionEvent.first to null
                    },
                    activityVisible = activityVisible,
                    trimEvent = trimEvent,
                    onDynamicColorChanged = { dynamicColorEnabled = it },
                    onPowerSavingChanged = { reduceMotion = it },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingUrlEvent = System.nanoTime() to intent.dataString
        tileActionEvent = System.nanoTime() to intent.getStringExtra(EXTRA_TILE_ACTION)
        clearConsumedIntent()
    }

    /** Drops the consumed data/extra so a later recreation cannot replay it. */
    private fun clearConsumedIntent() {
        intent?.let { current ->
            current.data = null
            current.removeExtra(EXTRA_TILE_ACTION)
        }
    }

    override fun onStart() {
        super.onStart()
        activityVisible = true
        themeRefreshEvent = System.nanoTime()
    }

    override fun onStop() {
        // Ambient/background: pause page rendering to save power.
        activityVisible = false
        super.onStop()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) trimEvent = System.nanoTime()
    }

    companion object {
        const val EXTRA_TILE_ACTION = "tile_action"
    }
}

private enum class ClearTarget {
    Bookmarks,
    History,
    BrowsingData,
}

private enum class InputMode { Address, Find, UpdateUrl }

private data class ConfirmationMessage(val text: String, val success: Boolean = true)

@Composable
private fun BrowserApp(
    incomingUrlEvent: Pair<Long, String?>,
    onIncomingUrlConsumed: () -> Unit,
    tileActionEvent: Pair<Long, String?> = 0L to null,
    onTileActionConsumed: () -> Unit = {},
    activityVisible: Boolean = true,
    trimEvent: Long = 0L,
    onDynamicColorChanged: (Boolean) -> Unit = {},
    onPowerSavingChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val store = remember { BrowserStore(context.applicationContext) }
    val callbackHolder = remember {
        EngineCallbackHolder().apply { appContext = context.applicationContext }
    }

    var screen by remember { mutableStateOf(BrowserScreen.Home) }
    // Latest values for effects/callbacks registered once (prewarm,
    // PhoneLink, autoplay) so they never act on stale captures.
    val latestActivityVisible = rememberUpdatedState(activityVisible)
    val latestScreen = rememberUpdatedState(screen)
    // Where overlay screens (tabs/library/search/downloads/settings) return
    // to: the page you came from, not always Home.
    var returnScreen by remember { mutableStateOf(BrowserScreen.Home) }
    fun openOverlay(target: BrowserScreen) {
        if (screen == BrowserScreen.Home || screen == BrowserScreen.Browser) {
            returnScreen = screen
        }
        screen = target
    }
    var settings by remember { mutableStateOf(store.loadSettings()) }
    var batteryLevel by remember { mutableIntStateOf(-1) }
    var batteryCharging by remember { mutableStateOf(false) }
    val powerSaving = isPowerSaving(
        settings.powerSaverManual, settings.powerSaverAuto, batteryLevel, batteryCharging,
    )
    val engineSettings = effectiveSettings(settings, powerSaving)
    val latestPowerSaving = rememberUpdatedState(powerSaving)
    val latestEngineSettings = rememberUpdatedState(engineSettings)
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var updateInProgress by remember { mutableStateOf(false) }
    // Real update-download fraction (null = unknown length / checking).
    var updateProgress by remember { mutableStateOf<Float?>(null) }
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                if (level >= 0 && scale > 0) batteryLevel = level * 100 / scale
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                batteryCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL ||
                    plugged != 0
            }
        }
        val sticky = context.registerReceiver(
            receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        )
        sticky?.let { receiver.onReceive(context, it) }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    LaunchedEffect(powerSaving) {
        onPowerSavingChanged(powerSaving)
        GeckoEngine.applyRuntimeSettings(latestEngineSettings.value)
    }
    var bookmarks by remember { mutableStateOf(store.loadBookmarks()) }
    var history by remember { mutableStateOf(store.loadHistory()) }
    var lastPage by remember { mutableStateOf(store.loadLastPage()) }
    var quickSites by remember { mutableStateOf(store.loadQuickSites()) }
    var downloads by remember { mutableStateOf<List<DownloadItem>>(emptyList()) }
    // .part paths of downloads running in this process, so the downloads
    // scan never treats a live download as a stale orphan. Touched from
    // download threads and the main thread, hence the synchronized set.
    val activeDownloadParts = remember {
        java.util.Collections.synchronizedSet(mutableSetOf<String>())
    }
    // Private-download cancel token: closing the last private tab bumps
    // the generation and closes every in-flight private response body, so
    // a download still streaming then cannot rename a file back into the
    // just-cleared private dir (or report a spurious failure).
    val privateDownloadLock = remember { Any() }
    val privateDownloadGeneration = remember { longArrayOf(0L) }
    val activePrivateDownloadBodies = remember {
        java.util.Collections.synchronizedSet(mutableSetOf<InputStream>())
    }
    // Finished private download awaiting the open/close prompt; cleared
    // with the private downloads themselves.
    var privateDownloadDone by remember { mutableStateOf<DownloadItem?>(null) }
    // Network returned while the app was in the background with an error
    // page up: reload it once when the user comes back to the foreground.
    var pendingNetworkReload by remember { mutableStateOf(false) }
    var isOnline by remember { mutableStateOf(true) }
    var searchInitialQuery by remember { mutableStateOf("") }
    var quickSiteAction by remember { mutableStateOf<QuickSite?>(null) }
    var showAddQuickSite by remember { mutableStateOf(false) }
    var addQuickSiteDraft by remember { mutableStateOf("") }
    // Most-recently-used tab ids; sessions beyond the newest few hibernate.
    val recentTabIds = remember { mutableListOf<Long>() }
    val detectedLanguages = remember { mutableMapOf<Long, String>() }
    // Tabs whose current page is showing a translation, and tabs whose live
    // session must reload on next activation because settings changed.
    val translatedTabs = remember { mutableSetOf<Long>() }
    val dirtyTabs = remember { mutableSetOf<Long>() }
    val crashedTabs = remember { mutableSetOf<Long>() }
    // Per-tab navigation/loading state, restored on tab switch instead of
    // resetting to false (callbacks for background tabs update these too).
    val tabCanGoBack = remember { mutableMapOf<Long, Boolean>() }
    val tabCanGoForward = remember { mutableMapOf<Long, Boolean>() }
    val tabIsLoading = remember { mutableMapOf<Long, Boolean>() }
    // Tabs with a translate/restore request in flight (double-tap guard).
    val translatingTabs = remember { mutableSetOf<Long>() }
    // Per-tab translate/restore request generation: bumped on navigation,
    // hibernation, close, crash and every new request, so a late callback
    // from a superseded request cannot touch the guard, the message or
    // the translated state of the page that replaced it.
    val translationGenerations = remember { mutableMapOf<Long, Long>() }
    fun bumpTranslationGeneration(tabId: Long): Long {
        val next = (translationGenerations[tabId] ?: 0L) + 1L
        translationGenerations[tabId] = next
        return next
    }
    /** Invalidates any in-flight translate/restore request for [tabId]. */
    fun invalidateTranslation(tabId: Long) {
        bumpTranslationGeneration(tabId)
        translatingTabs.remove(tabId)
    }
    var previousPowerSaving by remember { mutableStateOf<Boolean?>(null) }
    var translationMessage by remember { mutableStateOf<String?>(null) }
    var isTranslated by remember { mutableStateOf(false) }
    var translateLanguages by remember { mutableStateOf(TRANSLATE_LANGUAGES) }
    var translateFromBrowser by remember { mutableStateOf(false) }
    var downloadedModels by remember { mutableStateOf<List<TranslateModel>>(emptyList()) }
    var modelsKnown by remember { mutableStateOf(false) }
    var lastRecordedUrl by remember { mutableStateOf<String?>(null) }
    var lastRecordedTitle by remember { mutableStateOf<String?>(null) }
    var lastRecordedAt by remember { mutableStateOf(0L) }
    var lastTileUrl by remember { mutableStateOf<String?>(null) }

    // Tabs: data is persisted; GeckoSessions are created lazily per tab and
    // only the active one is attached/rendered. Inactive sessions stay open
    // but deprioritised; if Gecko kills one under memory pressure it reloads
    // from its URL when reselected.
    val restoredTabs = remember { store.loadTabs() }
    var tabs by remember {
        mutableStateOf(
            restoredTabs.first.ifEmpty {
                listOf(
                    BrowserTab(
                        id = System.currentTimeMillis(),
                        title = lastPage?.title.orEmpty(),
                        url = lastPage?.url ?: "https://www.google.com",
                    ),
                )
            },
        )
    }
    var activeTabId by remember {
        mutableStateOf(
            restoredTabs.second.takeIf { id -> tabs.any { it.id == id } }
                ?: tabs.first().id,
        )
    }
    val sessions = remember { mutableMapOf<Long, GeckoSession>() }
    // Highest tab id ever issued in this process (seeded from restored
    // tabs). New ids always come from nextIssuedTabId() so a closed tab's
    // id is never reused by a later tab, even after closing down to the
    // fresh tab.
    val lastIssuedTabId = remember { longArrayOf(tabs.maxOfOrNull { it.id } ?: 0L) }
    fun nextIssuedTabId(): Long {
        val next = nextTabId(
            tabs.map { it.id } + lastIssuedTabId[0],
            System.currentTimeMillis(),
        )
        lastIssuedTabId[0] = next
        return next
    }
    LaunchedEffect(powerSaving) {
        sessions.values.forEach { applySessionSettings(it, latestEngineSettings.value) }
        val previous = previousPowerSaving
        previousPowerSaving = powerSaving
        if (previous != null && previous != powerSaving) {
            // Effective settings changed (images/autoplay): refresh the
            // visible page, reload the rest when they are next shown.
            sessions.forEach { (id, session) ->
                if (id == activeTabId && screen == BrowserScreen.Browser &&
                    !crashedTabs.contains(id)
                ) {
                    invalidateTranslation(id)
                    translatedTabs.remove(id)
                    isTranslated = false
                    detectedLanguages.remove(id)
                    tabIsLoading[id] = true
                    session.reload()
                } else {
                    // Consumed when the tab is next shown (activateTab or
                    // returning to the Browser screen).
                    dirtyTabs.add(id)
                }
            }
        }
    }
    var activeSession by remember { mutableStateOf<GeckoSession?>(null) }
    // True when activeTabId changed without activating it yet (closing the
    // active tab from the tab list stays in the list); the next return to
    // the Browser screen activates it then.
    var activeTabActivationPending by remember { mutableStateOf(false) }
    var engineStarting by remember { mutableStateOf(false) }

    val initialTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()

    var currentUrl by remember { mutableStateOf(initialTab.url) }
    var currentTitle by remember { mutableStateOf(initialTab.title) }
    var progress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var findState by remember { mutableStateOf(FindState()) }

    var showMenu by remember { mutableStateOf(false) }
    // Fullscreen browsing: controls recalled on demand, auto-hide again.
    var controlsVisible by remember { mutableStateOf(true) }
    var videoFullscreen by remember { mutableStateOf(false) }
    var fullscreenHintShown by remember { mutableStateOf(false) }
    var showAddressDialog by remember { mutableStateOf(false) }
    var addressDraft by remember { mutableStateOf("") }
    var inputMode by remember { mutableStateOf(InputMode.Address) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var clearTarget by remember { mutableStateOf<ClearTarget?>(null) }
    var linkActionUrl by remember { mutableStateOf<String?>(null) }
    var confirmation by remember { mutableStateOf<ConfirmationMessage?>(null) }
    var pendingPrompt by remember { mutableStateOf<PendingPrompt?>(null) }
    var promptDraft by remember { mutableStateOf("") }
    var filePromptComplete by remember { mutableStateOf<((Array<Uri>?) -> Unit)?>(null) }

    fun showConfirmation(text: String, success: Boolean = true) {
        confirmation = ConfirmationMessage(text, success)
    }

    fun requestTileUpdate() {
        runCatching {
            androidx.wear.tiles.TileService.getUpdater(context)
                .requestUpdate(BrowserTileService::class.java)
        }
    }

    /** Drops every per-tab bookkeeping entry for a closed/hibernated tab. */
    fun cleanupTabState(tabId: Long) {
        recentTabIds.remove(tabId)
        detectedLanguages.remove(tabId)
        translatedTabs.remove(tabId)
        dirtyTabs.remove(tabId)
        tabCanGoBack.remove(tabId)
        tabCanGoForward.remove(tabId)
        tabIsLoading.remove(tabId)
        // Close/hibernate: a late translate callback must not resurrect
        // per-tab state for a tab that is gone or will reload fresh.
        invalidateTranslation(tabId)
    }

    /**
     * Hibernates oldest non-active sessions BEFORE a new one is created,
     * so at most 3 sessions are ever alive at once (creating first and
     * hibernating after briefly held 4 renderers). The target tab and a
     * window.open opener are never chosen as victims.
     */
    fun hibernateOldestSessions(excludeTabIds: Set<Long>) {
        while (sessions.size >= 3) {
            val victim = recentTabIds.asReversed().firstOrNull {
                it in sessions && it !in excludeTabIds && it != activeTabId
            } ?: sessions.keys.firstOrNull {
                it !in excludeTabIds && it != activeTabId
            } ?: break
            sessions.remove(victim)?.let { runCatching { it.close() } }
            crashedTabs.remove(victim)
            cleanupTabState(victim)
        }
    }

    fun downloadDir(): File =
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "downloads").apply { mkdirs() }

    /** Private-tab downloads live apart so they never enter the list. */
    fun privateDownloadDir(): File =
        File(downloadDir(), PRIVATE_DOWNLOAD_DIR_NAME).apply { mkdirs() }

    /**
     * Removes private downloads when the last private tab closes: cancels
     * every in-flight private download (generation bump + closing its
     * response body, so its thread drops the .part instead of renaming a
     * finished file back in afterwards), then clears the .private dir
     * under BOTH possible download roots — external files and the internal
     * fallback — since availability can differ between the download and
     * the cleanup. [cancelInFlight] is false only for the startup sweep
     * of stale files from a killed process, which must not cancel a
     * download the user somehow already started in this process.
     */
    fun clearPrivateDownloads(cancelInFlight: Boolean = true) {
        if (cancelInFlight) {
            val bodies = synchronized(privateDownloadLock) {
                privateDownloadGeneration[0]++
                activePrivateDownloadBodies.toList()
            }
            bodies.forEach { runCatching { it.close() } }
        }
        if (privateDownloadDone != null) privateDownloadDone = null
        val roots = listOfNotNull(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            File(context.filesDir, "downloads"),
        ).distinctBy { it.absolutePath }
        roots.forEach { root ->
            val dir = File(root, PRIVATE_DOWNLOAD_DIR_NAME)
            if (dir.isDirectory) {
                dir.listFiles()?.forEach { file ->
                    if (file.isFile) runCatching { file.delete() }
                }
            }
        }
    }

    /**
     * Tombstones for [urls] merged over the stored ones, without saving:
     * callers persist bookmarks + tombstones in one commit via
     * [BrowserStore.saveBookmarksAndTombstones] so phone sync can never
     * observe one without the other and resurrect a deleted bookmark.
     */
    fun mergedBookmarkTombstones(urls: Collection<String>): Map<String, Long> {
        val now = System.currentTimeMillis()
        return mergeTombstones(
            store.loadBookmarkTombstones(),
            urls.associateWith { now },
        )
    }

    fun persistTabs() {
        store.saveTabs(tabs, activeTabId)
    }

    fun updateTab(tabId: Long, title: String? = null, url: String? = null) {
        val existing = tabs.firstOrNull { it.id == tabId } ?: return
        if ((title == null || title == existing.title) &&
            (url == null || url == existing.url)
        ) {
            return // no change: skip the prefs write (callbacks fire often)
        }
        tabs = tabs.map { tab ->
            if (tab.id == tabId) {
                tab.copy(
                    title = title ?: tab.title,
                    url = url ?: tab.url,
                    updatedAt = System.currentTimeMillis(),
                )
            } else {
                tab
            }
        }
        persistTabs()
    }

    /**
     * Returns the (lazily created/opened) session for a tab, plus whether it
     * was newly created (hibernated / crashed / cold-start restore) and so
     * still needs its URL loaded by the caller.
     */
    fun sessionFor(
        tabId: Long,
        openerTabId: Long? = null,
    ): Pair<GeckoSession, Boolean> {
        sessions[tabId]?.let { existing ->
            if (!crashedTabs.contains(tabId) && existing.isOpen) {
                return existing to false
            }
            runCatching { existing.close() }
            sessions.remove(tabId)
            crashedTabs.remove(tabId)
        }
        // Free a slot first: never hold a 4th live session, even briefly.
        hibernateOldestSessions(setOfNotNull(tabId, openerTabId))
        if (!GeckoEngine.isInitialised) engineStarting = true
        try {
            // Read the latest settings: callers registered once (PhoneLink,
            // network callback) captured this function on the first frame,
            // so the captured engineSettings could be stale.
            val currentSettings = latestEngineSettings.value
            val runtime = GeckoEngine.runtime(context, currentSettings)
            val session = createTabSession(
                tabId,
                callbackHolder,
                currentSettings,
                isPrivate = tabs.firstOrNull { it.id == tabId }?.isPrivate ?: false,
            )
            try {
                session.open(runtime)
            } catch (e: Exception) {
                // Do not leak a half-open session that nothing tracks.
                runCatching { session.close() }
                throw e
            }
            sessions[tabId] = session
            // A fresh session has no history or translation yet: drop any
            // can-go-back/forward (and in-flight translation) left over
            // from the crashed/hibernated session it replaces, instead of
            // showing stale navigation state until Gecko reports anew.
            tabCanGoBack.remove(tabId)
            tabCanGoForward.remove(tabId)
            invalidateTranslation(tabId)
            return session to true
        } finally {
            engineStarting = false
        }
    }

    fun activateTab(tabId: Long, loadUrl: String? = null) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        activeTabActivationPending = false
        try {
            // Deactivate the previous tab so only one session renders.
            sessions.forEach { (id, session) ->
                val isTarget = id == tabId
                session.setActive(isTarget)
                session.setPriorityHint(
                    if (isTarget) GeckoSession.PRIORITY_HIGH else GeckoSession.PRIORITY_DEFAULT,
                )
            }
            activeSession?.let { runCatching { it.finder.clear() } }
            activeTabId = tabId
            currentUrl = loadUrl ?: tab.url
            currentTitle = tab.title
            errorMessage = null
            linkActionUrl = null
            canGoBack = tabCanGoBack[tabId] ?: false
            canGoForward = tabCanGoForward[tabId] ?: false
            isLoading = tabIsLoading[tabId] ?: false
            progress = 0
            findState = FindState()
            translationMessage = null
            isTranslated = translatedTabs.contains(tabId)
            val (session, isNewSession) = sessionFor(tabId)
            session.setActive(true)
            activeSession = session
            // Hibernate sessions beyond the 3 most recently used tabs: closing
            // the GeckoSession frees its renderer; the tab reloads from its URL
            // when reselected. Keeps at most 3 live sessions on 2 GB RAM
            // (was up to 5).
            recentTabIds.remove(tabId)
            recentTabIds.add(0, tabId)
            val keepLive = recentTabIds.take(3).toSet()
            sessions.keys.filter { it !in keepLive }.forEach { hibernateId ->
                sessions.remove(hibernateId)?.let { runCatching { it.close() } }
                crashedTabs.remove(hibernateId)
                cleanupTabState(hibernateId)
            }
            persistTabs()
            if (isNewSession) {
                // sessionFor already dropped the per-tab maps; mirror that
                // in the UI state read from them before it ran.
                canGoBack = false
                canGoForward = false
            }
            when {
                loadUrl != null -> {
                    invalidateTranslation(tabId)
                    translatedTabs.remove(tabId)
                    detectedLanguages.remove(tabId)
                    isTranslated = false
                    dirtyTabs.remove(tabId)
                    isLoading = true
                    tabIsLoading[tabId] = true
                    progress = 0
                    session.loadUri(loadUrl)
                }
                // Hibernated / crashed / cold-start restored tab: the fresh
                // session is blank until its URL is loaded.
                isNewSession -> {
                    invalidateTranslation(tabId)
                    translatedTabs.remove(tabId)
                    detectedLanguages.remove(tabId)
                    isTranslated = false
                    dirtyTabs.remove(tabId)
                    isLoading = true
                    tabIsLoading[tabId] = true
                    progress = 0
                    session.loadUri(tab.url)
                }
                // Settings changed while this tab was in the background.
                dirtyTabs.remove(tabId) -> {
                    invalidateTranslation(tabId)
                    translatedTabs.remove(tabId)
                    isTranslated = false
                    detectedLanguages.remove(tabId)
                    isLoading = true
                    tabIsLoading[tabId] = true
                    progress = 0
                    session.reload()
                }
            }
            screen = BrowserScreen.Browser
        } catch (_: Exception) {
            engineStarting = false
            isLoading = false
            tabIsLoading[tabId] = false
            progress = 0
            // activeTabId already points at the target tab; never leave
            // activeSession pointing at the previous tab's session, and
            // mark the tab crashed so the next reload rebuilds it.
            if (activeTabId == tabId) activeSession = null
            crashedTabs.add(tabId)
            errorMessage = "開啟網頁失敗，請再試一次"
            screen = BrowserScreen.Browser
        }
    }

    /**
     * Reloads the active tab, rebuilding its session when it crashed, is
     * missing, or was never activated. Every reload entry point (bottom
     * reload button, menu, settings change, clear-data, network return)
     * goes through here so the crashed path cannot diverge.
     * [preserveScreen] reloads in the background without leaving the
     * current overlay (clear-data from Settings); a tab that was never
     * opened has nothing to reload and is left alone.
     */
    fun reloadActive(preserveScreen: Boolean = false) {
        val previousScreen = screen
        errorMessage = null
        val session = activeSession
        val mismatched = session != null && sessions[activeTabId] !== session
        when {
            activeTabActivationPending -> {
                if (preserveScreen) {
                    dirtyTabs.add(activeTabId)
                } else {
                    activateTab(activeTabId)
                }
            }
            crashedTabs.contains(activeTabId) || session == null || mismatched -> {
                if (preserveScreen && session == null &&
                    !crashedTabs.contains(activeTabId)
                ) {
                    // Fresh/never-opened tab: nothing live to reload.
                } else {
                    activateTab(
                        activeTabId,
                        loadUrl = if (mismatched) null else currentUrl,
                    )
                    if (preserveScreen) screen = previousScreen
                }
            }
            else -> {
                dirtyTabs.remove(activeTabId)
                invalidateTranslation(activeTabId)
                translatedTabs.remove(activeTabId)
                isTranslated = false
                detectedLanguages.remove(activeTabId)
                isLoading = true
                tabIsLoading[activeTabId] = true
                progress = 0
                session.reload()
            }
        }
    }

    /**
     * Shows the active tab on the Browser screen, consuming any pending
     * activation, crash rebuild, or settings-change dirty flag. Every
     * return-to-Browser path (overlay back, tapping the active tab in the
     * tab list, leaving the translate screen) goes through here.
     */
    fun showActiveBrowser(openIfNeverOpened: Boolean = true) {
        val session = activeSession
        if (!openIfNeverOpened && session == null &&
            !activeTabActivationPending &&
            !crashedTabs.contains(activeTabId) &&
            sessions[activeTabId] == null
        ) {
            // Returning from an overlay to a tab that was never opened
            // (e.g. the fresh tab after closing the last one) goes Home
            // instead of suddenly loading its page.
            screen = BrowserScreen.Home
            return
        }
        val mismatched = session != null && sessions[activeTabId] !== session
        if (activeTabActivationPending || crashedTabs.contains(activeTabId) ||
            session == null || mismatched
        ) {
            activateTab(
                activeTabId,
                loadUrl = if (!activeTabActivationPending && !mismatched &&
                    crashedTabs.contains(activeTabId)
                ) {
                    currentUrl
                } else {
                    null
                },
            )
            return
        }
        if (dirtyTabs.remove(activeTabId)) {
            errorMessage = null
            invalidateTranslation(activeTabId)
            translatedTabs.remove(activeTabId)
            isTranslated = false
            detectedLanguages.remove(activeTabId)
            isLoading = true
            tabIsLoading[activeTabId] = true
            progress = 0
            session.reload()
        }
        screen = BrowserScreen.Browser
    }

    fun goBackFromOverlay() {
        if (returnScreen == BrowserScreen.Browser) {
            showActiveBrowser(openIfNeverOpened = false)
        } else {
            screen = returnScreen
        }
    }

    fun updateSettings(newSettings: BrowserSettings) {
        val previous = settings
        settings = newSettings
        store.saveSettings(newSettings)
        if (previous.dynamicColor != newSettings.dynamicColor) {
            // Theme lives above BrowserApp: lift the change up so it
            // applies immediately, and refresh the Tile to match.
            onDynamicColorChanged(newSettings.dynamicColor)
            runCatching {
                androidx.wear.tiles.TileService.getUpdater(context)
                    .requestUpdate(BrowserTileService::class.java)
            }
        }
        // Compare effective settings (power saving applied) so toggling a
        // setting that power saving already overrides does not reload, and
        // a power-saver toggle that changes the effective page does.
        val newPowerSaving = isPowerSaving(
            newSettings.powerSaverManual, newSettings.powerSaverAuto,
            batteryLevel, batteryCharging,
        )
        val previousEffective = effectiveSettings(previous, powerSaving)
        val effective = effectiveSettings(newSettings, newPowerSaving)
        GeckoEngine.applyRuntimeSettings(effective)
        sessions.values.forEach { applySessionSettings(it, effective) }
        val needsReload = previousEffective.desktopMode != effective.desktopMode ||
            previousEffective.javaScriptEnabled != effective.javaScriptEnabled ||
            previousEffective.loadImages != effective.loadImages ||
            previousEffective.trackingProtection != effective.trackingProtection ||
            previousEffective.httpsOnly != effective.httpsOnly
        if (needsReload) {
            sessions.keys.forEach { id ->
                if (id != activeTabId || screen != BrowserScreen.Browser) {
                    // Reloaded when the tab is next shown; returning to the
                    // Browser screen consumes the active tab's dirty flag.
                    dirtyTabs.add(id)
                }
            }
            if (screen == BrowserScreen.Browser) {
                // Also rebuilds a crashed/missing active session instead
                // of reloading a dead one.
                reloadActive()
            }
        }
        if (newPowerSaving != powerSaving) {
            // Handled here; do not reload a second time from the
            // powerSaving effect when the state recomposes.
            previousPowerSaving = newPowerSaving
        }
    }

    /**
     * The one scheme gate every tab-creating/using entry point goes
     * through (context-menu link, window.open, openUrl, openInNewTab).
     * Returns true when [url] may load in a tab: http/https, plus the
     * legal window.open about:blank when [allowAboutBlank]. Allowlisted
     * external schemes (tel:, mailto:, …) are handed to another app only
     * under a real user gesture and never create or overwrite a tab;
     * javascript:/file:/intent:/… are rejected. Either way the tab state
     * is left untouched and false is returned.
     */
    fun passSchemeGate(
        url: String,
        userGesture: Boolean,
        allowAboutBlank: Boolean = false,
        notify: Boolean = true,
    ): Boolean {
        if (UrlTools.isWebUrl(url)) return true
        if (allowAboutBlank && url.equals("about:blank", ignoreCase = true)) {
            return true
        }
        val scheme = urlSchemeOf(url)
        if (scheme != null && scheme in EXTERNAL_LINK_SCHEMES) {
            if (userGesture) {
                if (!openExternalLink(context, Uri.parse(url.trim())) && notify) {
                    showConfirmation("找不到可開啟的應用程式", success = false)
                }
            } else if (notify) {
                showConfirmation("已阻止自動開啟外部連結", success = false)
            }
        } else if (notify) {
            showConfirmation("不支援的連結類型", success = false)
        }
        return false
    }

    /**
     * Same-tab navigation initiated from the Browser screen itself
     * (address bar, menu, page link actions): stays in the active tab,
     * including a private one. Non-Browser entry points must use
     * [openUrlOutsideBrowser] instead.
     */
    fun openUrl(url: String, title: String = "", userGesture: Boolean = true) {
        if (url.isBlank()) return
        if (!passSchemeGate(url, userGesture)) return
        currentTitle = title
        updateTab(activeTabId, title = title, url = url)
        activateTab(activeTabId, loadUrl = url)
    }

    fun openInNewTab(
        url: String,
        title: String = "",
        isPrivate: Boolean = false,
        openerTabId: Long? = null,
        notifyOnFull: Boolean = true,
        notifyOnFailure: Boolean = true,
        userGesture: Boolean = true,
        allowAboutBlank: Boolean = false,
    ): Pair<BrowserTab, GeckoSession>? {
        if (!passSchemeGate(
                url,
                userGesture,
                allowAboutBlank = allowAboutBlank,
                notify = notifyOnFailure,
            )
        ) {
            return null
        }
        if (tabs.size >= MAX_TABS) {
            if (notifyOnFull) {
                showConfirmation("分頁已達上限（$MAX_TABS 個）", success = false)
            }
            return null
        }
        val tab = BrowserTab(
            id = nextIssuedTabId(),
            title = title,
            url = url,
            isPrivate = isPrivate,
        )
        tabs = tabs + tab
        persistTabs()
        // For window.open / target=_blank Gecko loads the URI itself in the
        // returned session; for our own UI we load explicitly via activateTab.
        return try {
            tab to sessionFor(tab.id, openerTabId = openerTabId).first
        } catch (_: Exception) {
            tabs = tabs.filterNot { it.id == tab.id }
            cleanupTabState(tab.id)
            persistTabs()
            if (notifyOnFailure) {
                showConfirmation("開啟分頁失敗，請再試一次", success = false)
            }
            null
        }
    }

    fun newTabFromUi(url: String = "https://www.google.com", isPrivate: Boolean = false) {
        val (tab, _) = openInNewTab(url, isPrivate = isPrivate) ?: return
        activateTab(tab.id, loadUrl = url)
    }

    /**
     * Opens a URL initiated outside the Browser screen (home, bookmarks,
     * history, search submit, Tile, phone, intent). Never overwrites a
     * private tab: it goes to a new non-private tab instead. If tabs are
     * full the user is told and the private tab is kept, rather than
     * silently replacing some other tab. Non-web URLs never reach a tab:
     * the scheme gate in openUrl/openInNewTab hands allowlisted external
     * schemes to another app (these entry points are user-initiated) and
     * rejects the rest.
     */
    fun openUrlOutsideBrowser(url: String, title: String = "") {
        if (url.isBlank()) return
        val activePrivate = tabs.firstOrNull { it.id == activeTabId }?.isPrivate == true
        if (activePrivate) {
            val (tab, _) = openInNewTab(url, title = title, isPrivate = false)
                ?: return
            activateTab(tab.id, loadUrl = url)
        } else {
            openUrl(url, title)
        }
    }

    fun openInput(input: String) {
        openUrlOutsideBrowser(UrlTools.normalize(input, settings.searchEngine))
    }

    fun openPage(page: SavedPage) = openUrlOutsideBrowser(page.url, page.title)

    fun openExternalUrl(url: String) = openUrlOutsideBrowser(url)

    // Latest entry points for callbacks registered once (PhoneLink,
    // network): the first frame's captures must not act on stale state.
    val latestOpenExternalUrl =
        rememberUpdatedState { url: String -> openExternalUrl(url) }
    val latestReloadActive = rememberUpdatedState { reloadActive() }


    fun closeTab(tab: BrowserTab) {
        val wasActive = activeTabId == tab.id
        val wasPrivate = tab.isPrivate
        sessions.remove(tab.id)?.let { session ->
            runCatching { session.close() }
        }
        crashedTabs.remove(tab.id)
        cleanupTabState(tab.id)
        val remaining = tabs.filterNot { it.id == tab.id }
        if (remaining.isEmpty()) {
            val fresh = BrowserTab(
                id = nextIssuedTabId(),
                url = "https://www.google.com",
            )
            tabs = listOf(fresh)
            activeTabId = fresh.id
            activeSession = null
            activeTabActivationPending = false
            currentUrl = fresh.url
            currentTitle = ""
            canGoBack = false
            canGoForward = false
            isLoading = false
            progress = 0
            errorMessage = null
            linkActionUrl = null
            findState = FindState()
            isTranslated = false
            translationMessage = null
            persistTabs()
            if (wasPrivate) clearPrivateDownloads()
            if (screen == BrowserScreen.Tabs) {
                // Stay in the tab list; back returns Home, not to the
                // fresh tab's page.
                returnScreen = BrowserScreen.Home
            } else {
                screen = BrowserScreen.Home
            }
            return
        }
        tabs = remaining
        if (wasPrivate && remaining.none { it.isPrivate }) {
            clearPrivateDownloads()
        }
        if (wasActive && screen == BrowserScreen.Tabs) {
            // Stay in the tab list: only move the active marker and reset
            // the per-tab UI state; activation is deferred until the tab
            // is opened or the user returns to the Browser screen.
            val next = remaining.last()
            activeTabId = next.id
            activeSession = null
            activeTabActivationPending = true
            currentUrl = next.url
            currentTitle = next.title
            canGoBack = tabCanGoBack[next.id] ?: false
            canGoForward = tabCanGoForward[next.id] ?: false
            isLoading = tabIsLoading[next.id] ?: false
            progress = 0
            errorMessage = null
            linkActionUrl = null
            findState = FindState()
            isTranslated = translatedTabs.contains(next.id)
            translationMessage = null
            persistTabs()
        } else if (wasActive) {
            activateTab(remaining.last().id)
        } else {
            persistTabs()
        }
        showConfirmation("已關閉分頁")
    }

    fun recordPage(url: String, title: String, tabId: Long = activeTabId) {
        if (!UrlTools.isWebUrl(url)) return
        // Unknown tab (e.g. a private tab already closed, late onVisited):
        // record nothing. Private tabs never write history or the
        // continue-browsing page, and with history saving off nothing at
        // all is recorded (no last page, no Tile update).
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        if (tab.isPrivate) return
        if (!settings.saveHistory) return
        val now = System.currentTimeMillis()
        if (!shouldRecordPage(lastRecordedUrl, lastRecordedTitle, lastRecordedAt, url, title, now)) {
            return
        }
        lastRecordedUrl = url
        lastRecordedTitle = title
        lastRecordedAt = now
        val page = SavedPage(
            title = title.ifBlank { hostLabel(url) },
            url = url,
            updatedAt = System.currentTimeMillis(),
        )
        lastPage = page
        store.saveLastPage(page)
        if (url != lastTileUrl) {
            lastTileUrl = url
            // Keep the Tile's continue pill current without periodic polling.
            requestTileUpdate()
        }
        val updated = (listOf(page) + history.filterNot { it.url == url }).take(50)
        history = updated
        store.saveHistory(updated)
    }

    fun toggleBookmark(url: String = currentUrl, title: String = currentTitle) {
        if (!UrlTools.isWebUrl(url)) return
        // Re-read the store inside the lock and apply only this identity
        // delta: writing the UI list back wholesale could overwrite a
        // bookmark change merged from the phone in the meantime.
        var removed = false
        synchronized(bookmarksSyncLock) {
            val current = store.loadBookmarks()
            if (current.any { UrlTools.identityKey(it.url) == UrlTools.identityKey(url) }) {
                val updated = current.filterNot {
                    UrlTools.identityKey(it.url) == UrlTools.identityKey(url)
                }
                val tombstones = mergedBookmarkTombstones(listOf(url))
                store.saveBookmarksAndTombstones(updated, tombstones)
                bookmarks = updated
                PhoneLink.syncBookmarks(context, updated, tombstones)
                removed = true
            } else {
                val page = SavedPage(
                    title = title.ifBlank { hostLabel(url) },
                    url = url,
                    updatedAt = System.currentTimeMillis(),
                )
                val updated = (listOf(page) + current).take(100)
                val tombstones = store.loadBookmarkTombstones()
                    .filterKeys { UrlTools.identityKey(it) != UrlTools.identityKey(url) }
                store.saveBookmarksAndTombstones(updated, tombstones)
                bookmarks = updated
                PhoneLink.syncBookmarks(context, updated, tombstones)
            }
        }
        showConfirmation(if (removed) "已移除書籤" else "已加入書籤")
    }

    fun copyText(text: String, message: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("網址", text))
        showConfirmation(message)
    }

    fun shareUrl(url: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
            putExtra(Intent.EXTRA_SUBJECT, currentTitle.ifBlank { hostLabel(url) })
        }
        try {
            context.startActivity(Intent.createChooser(intent, "分享網址"))
        } catch (_: ActivityNotFoundException) {
            showConfirmation("找不到分享應用程式", success = false)
        }
    }

    /**
     * Lists finished downloads. A file with a same-name ".part" sibling is
     * an in-progress download (or a legacy empty name-claim from before
     * downloads claimed only the .part), so it is hidden. Orphaned .part
     * files not belonging to a download running in this process and idle
     * for over a day (app killed mid-download) are removed together with
     * any legacy 0-byte claimed name, so they neither show nor block the
     * file name forever. A finished 0-byte download has no .part sibling
     * and is listed normally.
     */
    fun scanDownloads(dir: File): List<DownloadItem> {
        val staleBefore = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".part") }
            ?.forEach { part ->
                if (part.absolutePath !in activeDownloadParts &&
                    part.lastModified() < staleBefore
                ) {
                    val claimed = File(dir, part.name.removeSuffix(".part"))
                    runCatching { part.delete() }
                    if (claimed.isFile && claimed.length() == 0L) {
                        runCatching { claimed.delete() }
                    }
                }
            }
        val files = dir.listFiles()?.filter { it.isFile } ?: return emptyList()
        val partNames = files.filter { it.name.endsWith(".part") }
            .map { it.name }
            .toSet()
        return files
            .filter {
                it.name != PRIVATE_DOWNLOAD_DIR_NAME &&
                    !it.name.endsWith(".part") && (it.name + ".part") !in partNames
            }
            .sortedByDescending { it.lastModified() }
            .map { DownloadItem(it.name, it.absolutePath, it.length(), it.lastModified()) }
    }

    fun refreshDownloads() {
        downloads = scanDownloads(downloadDir())
    }

    fun openDownload(item: DownloadItem) {
        val file = File(item.path)
        if (!file.exists()) {
            refreshDownloads()
            showConfirmation("檔案已不存在", success = false)
            return
        }
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val mime = context.contentResolver.getType(uri) ?: "*/*"
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
        } catch (_: Exception) {
            showConfirmation("找不到可開啟的應用程式", success = false)
        }
    }

    fun deleteDownload(item: DownloadItem) {
        val deleted = runCatching { File(item.path).delete() }.getOrDefault(false)
        refreshDownloads()
        showConfirmation(
            if (deleted) "已刪除 ${item.name}" else "刪除失敗",
            success = deleted,
        )
    }

    fun downloadResponse(response: WebResponse, isPrivate: Boolean = false) {
        val disposition = response.headers["content-disposition"]
        val contentType = response.headers["content-type"]
        val fileName = DownloadTools.guessFileName(response.uri, disposition, contentType)
        // Private downloads never show their file name in prompts.
        showConfirmation(if (isPrivate) "開始下載" else "開始下載 $fileName")
        // Capture the private cancel token and register the body before
        // the thread starts, so closing the last private tab can cancel
        // (and close the body of) even a download that has not claimed
        // its .part yet.
        val generation = synchronized(privateDownloadLock) {
            privateDownloadGeneration[0]
        }
        val body = response.body
        if (isPrivate && body != null) activePrivateDownloadBodies.add(body)
        fun checkNotCancelled() {
            if (isPrivate && synchronized(privateDownloadLock) {
                    privateDownloadGeneration[0]
                } != generation
            ) {
                throw CancellationException("private download cancelled")
            }
        }
        thread(name = "wear-download") {
            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            var part: File? = null
            try {
                checkNotCancelled()
                // Private-tab downloads go to the private subdir, outside
                // the downloads list, and are cleared with the last
                // private tab.
                val dir = if (isPrivate) privateDownloadDir() else downloadDir()
                dir.mkdirs()
                fun candidateName(number: Int): String = if (number == 1) {
                    fileName
                } else {
                    val dot = fileName.lastIndexOf('.')
                    if (dot > 0) {
                        "${fileName.substring(0, dot)} ($number)${fileName.substring(dot)}"
                    } else {
                        "$fileName ($number)"
                    }
                }
                // Claim only the ".part" name atomically with
                // createNewFile: two same-name downloads can never share
                // it, and no empty placeholder file ever appears in the
                // downloads list while downloading (or after the app is
                // killed mid-download). Names whose finished file already
                // exists are skipped.
                var claimedName = fileName
                var number = 1
                while (part == null) {
                    val name = candidateName(number)
                    val candidatePart = File(dir, name + ".part")
                    // Claim under the private cancel lock (token check +
                    // createNewFile atomic against the clear): either the
                    // cancel already landed and nothing is claimed, or
                    // the .part exists before the clear lists the dir
                    // and is deleted by it. No orphan .part either way.
                    val claimed = synchronized(privateDownloadLock) {
                        if (isPrivate &&
                            privateDownloadGeneration[0] != generation
                        ) {
                            throw CancellationException(
                                "private download cancelled",
                            )
                        }
                        !File(dir, name).exists() &&
                            candidatePart.createNewFile()
                    }
                    if (claimed) {
                        claimedName = name
                        part = candidatePart
                        activeDownloadParts.add(candidatePart.absolutePath)
                    }
                    number++
                }
                val partFile = part!!
                checkNotCancelled()
                val maxBytes = 500L * 1024 * 1024
                (body ?: throw IllegalStateException("empty body")).use { input ->
                    partFile.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            checkNotCancelled()
                            val read = input.read(buffer)
                            if (read < 0) break
                            // The body may have been closed by the cancel
                            // while read() was blocked; drop the chunk.
                            checkNotCancelled()
                            total += read
                            check(total <= maxBytes) { "檔案太大" }
                            output.write(buffer, 0, read)
                        }
                    }
                }
                checkNotCancelled()
                // Pick the final name and rename under a lock so a
                // same-name download finishing at the same moment (or a
                // file appearing meanwhile) is never overwritten; names
                // claimed by another in-progress download are skipped too.
                // For private downloads the rename also holds the cancel
                // lock and re-checks the token inside it: either the
                // rename lands before the cancel (and the clear that
                // follows deletes the finished file) or the cancel lands
                // first and no file is renamed back into the cleared dir.
                fun renameToFinal(): File = synchronized(activeDownloadParts) {
                    var destNumber = 1
                    var dest = File(dir, candidateName(destNumber))
                    while (dest.exists() ||
                        (dest.name != claimedName &&
                            File(dir, dest.name + ".part").exists())
                    ) {
                        destNumber++
                        dest = File(dir, candidateName(destNumber))
                    }
                    check(partFile.renameTo(dest)) { "無法儲存下載檔" }
                    dest
                }
                val file = if (isPrivate) {
                    synchronized(privateDownloadLock) {
                        if (privateDownloadGeneration[0] != generation) {
                            throw CancellationException("private download cancelled")
                        }
                        renameToFinal()
                    }
                } else {
                    renameToFinal()
                }
                handler.post {
                    if (isPrivate) {
                        // Offer to open it now: private downloads are not
                        // in the downloads list and are cleared when the
                        // last private tab closes. Skip the prompt if
                        // that already happened meanwhile.
                        if (synchronized(privateDownloadLock) {
                                privateDownloadGeneration[0]
                            } == generation && file.exists()
                        ) {
                            privateDownloadDone = DownloadItem(
                                file.name,
                                file.absolutePath,
                                file.length(),
                                file.lastModified(),
                            )
                        }
                    } else {
                        refreshDownloads()
                        showConfirmation("已下載 ${file.name}")
                    }
                }
            } catch (_: CancellationException) {
                // Cancelled with the last private tab: the clear already
                // removed (or will remove) the .part; do not delete by
                // path again — a new private download may have claimed
                // the same name since — and do not report a failure.
                runCatching { body?.close() }
            } catch (_: Exception) {
                // Do not leave a truncated .part behind. A failure caused
                // by the cancel closing the body mid-read is a cancel,
                // not a download failure.
                val cancelled = isPrivate &&
                    synchronized(privateDownloadLock) {
                        privateDownloadGeneration[0]
                    } != generation
                if (!cancelled) {
                    part?.let { runCatching { it.delete() } }
                    handler.post { showConfirmation("下載失敗", success = false) }
                }
            } finally {
                part?.let { activeDownloadParts.remove(it.absolutePath) }
                if (body != null) activePrivateDownloadBodies.remove(body)
            }
        }
    }

    fun clearBrowsingData() {
        GeckoEngine.peekRuntime()?.storageController?.clearData(
            StorageController.ClearFlags.ALL,
        )
        sessions.values.forEach { runCatching { it.purgeHistory() } }
        history = emptyList()
        store.saveHistory(emptyList())
        lastPage = null
        store.clearLastPage()
        canGoBack = false
        canGoForward = false
        tabCanGoBack.clear()
        tabCanGoForward.clear()
        tabIsLoading.clear()
        detectedLanguages.clear()
        translatedTabs.clear()
        sessions.keys.forEach { invalidateTranslation(it) }
        isTranslated = false
        translationMessage = null
        sessions.values.forEach { runCatching { it.finder.clear() } }
        findState = FindState()
        lastRecordedUrl = null
        lastRecordedTitle = null
        lastTileUrl = null
        requestTileUpdate()
        // Reload so the translated/old page disappears; other live
        // sessions reload when next shown. Stay on the current screen
        // (Settings) instead of jumping to the Browser screen.
        sessions.keys.forEach { id ->
            if (id != activeTabId) dirtyTabs.add(id)
        }
        reloadActive(preserveScreen = true)
        showConfirmation("已清除瀏覽資料")
    }

    fun translationErrorMessage(error: Throwable?): String {
        val code = (error as? TranslationsController.TranslationsException)?.code
        return when (code) {
            TranslationsController.TranslationsException.ERROR_ENGINE_NOT_SUPPORTED ->
                "此裝置不支援離線翻譯引擎"
            TranslationsController.TranslationsException.ERROR_LANGUAGE_NOT_SUPPORTED ->
                "不支援這個語言組合"
            TranslationsController.TranslationsException.ERROR_MODEL_COULD_NOT_DOWNLOAD,
            TranslationsController.TranslationsException.ERROR_MODEL_DOWNLOAD_REQUIRED,
            -> "翻譯模型下載失敗，請檢查網路後再試"
            TranslationsController.TranslationsException.ERROR_COULD_NOT_RESTORE ->
                "還原原文失敗"
            else -> "翻譯失敗，請稍後再試"
        }
    }

    fun refreshDownloadedModels() {
        if (!GeckoEngine.isInitialised) {
            modelsKnown = false
            return
        }
        TranslationsController.RuntimeTranslation.listModelDownloadStates()
            .accept({ models ->
                downloadedModels = models.orEmpty()
                    .filter { it.isDownloaded == true && it.language != null }
                    .map {
                        val language = it.language!!
                        TranslateModel(
                            code = normalizeTranslateLanguage(language.code),
                            label = language.localizedDisplayName ?: language.code,
                            sizeBytes = it.size,
                        )
                    }
                    .distinctBy { it.code }
                    .sortedBy { it.label }
                modelsKnown = true
                translateLanguages = orderTranslateLanguages(
                    translateLanguages,
                    settings.translateTargetLanguage,
                    downloadedModels.map { it.code }.toSet(),
                )
            }, { modelsKnown = false })
    }

    fun deleteTranslateModel(model: TranslateModel) {
        val options = TranslationsController.RuntimeTranslation.ModelManagementOptions
            .Builder()
            .languageToManage(model.code)
            .operation(TranslationsController.RuntimeTranslation.DELETE)
            .operationLevel(TranslationsController.RuntimeTranslation.LANGUAGE)
            .build()
        TranslationsController.RuntimeTranslation.manageLanguageModel(options)
            .accept({
                showConfirmation("已刪除${model.label}翻譯模型")
                refreshDownloadedModels()
            }, {
                showConfirmation("刪除模型失敗，請稍後再試", success = false)
            })
    }

    fun translateCurrentPage(targetLanguage: String = settings.translateTargetLanguage) {
        if (translatingTabs.contains(activeTabId)) {
            showConfirmation("翻譯進行中，請稍候", success = false)
            return
        }
        if (isLoading) {
            // The detected language may still belong to the previous page.
            showConfirmation("頁面載入中，請稍候再翻譯", success = false)
            return
        }
        val session = activeSession
        if (session == null || !session.isOpen ||
            sessions[activeTabId] !== session ||
            session.sessionTranslation == null
        ) {
            translationMessage = null
            showConfirmation("請先開啟網頁再翻譯", success = false)
            return
        }
        val target = normalizeTranslateLanguage(targetLanguage)
        val source = detectedLanguages[activeTabId]?.let { normalizeTranslateLanguage(it) }
        if (source == null) {
            showConfirmation("尚未偵測到頁面語言，等頁面載入完成再試", success = false)
            return
        }
        if (source == target) {
            showConfirmation("頁面已是${translateLanguageLabel(target)}")
            return
        }
        // Capture tab+URL+session: the per-tab result is recorded even if
        // the user switches tab while translating, as long as that tab is
        // still on the same URL in the same live session (a late callback
        // after navigation, hibernation, or close must not mark the new
        // page). Only UI flags/messages are limited to the active tab.
        val requestTabId = activeTabId
        val requestUrl = currentUrl
        // New request supersedes any earlier one for this tab; navigation,
        // hibernation, close and crash bump the generation too. A callback
        // whose generation no longer matches must not touch the guard, the
        // message or the translated state — they belong to the newer
        // request (or to no request, after invalidation cleared them).
        val generation = bumpTranslationGeneration(requestTabId)
        fun generationCurrent() =
            translationGenerations[requestTabId] == generation
        fun sessionStillValid() =
            sessions[requestTabId] === session && session.isOpen
        fun requestTabOnUrl() =
            tabs.firstOrNull { it.id == requestTabId }?.url == requestUrl
        fun isActiveRequest() =
            activeTabId == requestTabId && currentUrl == requestUrl
        fun clearMessageIfActive() {
            if (generationCurrent() && isActiveRequest()) {
                translationMessage = null
            }
        }
        fun abandon() {
            if (!generationCurrent()) return
            translatingTabs.remove(requestTabId)
            clearMessageIfActive()
        }
        fun doTranslate() {
            if (!generationCurrent()) return
            if (!sessionStillValid() || !requestTabOnUrl()) {
                abandon()
                return
            }
            val translation = session.sessionTranslation
            if (translation == null) {
                translatingTabs.remove(requestTabId)
                if (isActiveRequest()) {
                    translationMessage = null
                    showConfirmation("翻譯尚未就緒，請稍後再試", success = false)
                }
                return
            }
            try {
                translation.translate(
                    source,
                    target,
                    TranslationsController.SessionTranslation.TranslationOptions.Builder()
                        .downloadModel(true)
                        .build(),
                ).accept({
                    if (!generationCurrent()) return@accept
                    translatingTabs.remove(requestTabId)
                    if (!sessionStillValid() || !requestTabOnUrl()) {
                        clearMessageIfActive()
                        return@accept
                    }
                    translatedTabs.add(requestTabId)
                    detectedLanguages[requestTabId] = source
                    if (isActiveRequest()) {
                        translationMessage = null
                        isTranslated = true
                        showConfirmation("已翻譯成${translateLanguageLabel(target)}")
                    }
                    refreshDownloadedModels()
                }, { error ->
                    if (!generationCurrent()) return@accept
                    translatingTabs.remove(requestTabId)
                    if (!sessionStillValid()) {
                        clearMessageIfActive()
                        return@accept
                    }
                    if (!isActiveRequest()) return@accept
                    translationMessage = null
                    showConfirmation(translationErrorMessage(error), success = false)
                })
            } catch (_: Exception) {
                if (!generationCurrent()) return
                translatingTabs.remove(requestTabId)
                if (isActiveRequest()) {
                    translationMessage = null
                    showConfirmation("翻譯失敗，請稍後再試", success = false)
                }
            }
        }
        translatingTabs.add(requestTabId)
        translationMessage =
            "偵測到${translateLanguageLabel(source)}，準備翻譯成${translateLanguageLabel(target)}…"
        try {
            TranslationsController.RuntimeTranslation.isTranslationsEngineSupported()
                .accept({ supported ->
                    if (!generationCurrent()) return@accept
                    if (!sessionStillValid() || !requestTabOnUrl()) {
                        abandon()
                        return@accept
                    }
                    if (supported != true) {
                        translatingTabs.remove(requestTabId)
                        if (isActiveRequest()) {
                            translationMessage = null
                            showConfirmation("此裝置不支援離線翻譯引擎", success = false)
                        }
                        return@accept
                    }
                    TranslationsController.RuntimeTranslation
                        .checkPairDownloadSize(source, target)
                        .accept({ size ->
                            if (!generationCurrent()) return@accept
                            if (!sessionStillValid() || !requestTabOnUrl()) {
                                abandon()
                                return@accept
                            }
                            if (isActiveRequest()) {
                                translationMessage = if (size != null && size > 0) {
                                    "下載翻譯模型約 ${size / 1048576} MB…"
                                } else {
                                    "翻譯中（${translateLanguageLabel(source)} → " +
                                        "${translateLanguageLabel(target)}）…"
                                }
                            }
                            doTranslate()
                        }, {
                            if (!generationCurrent()) return@accept
                            if (!sessionStillValid() || !requestTabOnUrl()) {
                                abandon()
                                return@accept
                            }
                            if (isActiveRequest()) translationMessage = "翻譯中…"
                            doTranslate()
                        })
                }, { error ->
                    if (!generationCurrent()) return@accept
                    translatingTabs.remove(requestTabId)
                    if (!sessionStillValid()) {
                        clearMessageIfActive()
                        return@accept
                    }
                    if (!isActiveRequest()) return@accept
                    translationMessage = null
                    showConfirmation(translationErrorMessage(error), success = false)
                })
        } catch (_: Exception) {
            abandon()
            if (generationCurrent() && isActiveRequest()) {
                showConfirmation("翻譯失敗，請稍後再試", success = false)
            }
        }
    }

    fun restoreOriginalPage() {
        if (translatingTabs.contains(activeTabId)) {
            showConfirmation("翻譯進行中，請稍候", success = false)
            return
        }
        val session = activeSession
        val translation = session?.sessionTranslation
        if (session == null || translation == null || !session.isOpen ||
            sessions[activeTabId] !== session
        ) {
            translationMessage = null
            showConfirmation("翻譯尚未就緒，請稍後再試", success = false)
            return
        }
        val requestTabId = activeTabId
        val requestUrl = currentUrl
        // Same generation rule as translate: a superseded restore callback
        // must not touch the guard, the message or the translated state.
        val generation = bumpTranslationGeneration(requestTabId)
        fun generationCurrent() =
            translationGenerations[requestTabId] == generation
        fun sessionStillValid() =
            sessions[requestTabId] === session && session.isOpen
        fun requestTabOnUrl() =
            tabs.firstOrNull { it.id == requestTabId }?.url == requestUrl
        fun isActiveRequest() =
            activeTabId == requestTabId && currentUrl == requestUrl
        fun clearMessageIfActive() {
            if (generationCurrent() && isActiveRequest()) {
                translationMessage = null
            }
        }
        translatingTabs.add(requestTabId)
        translationMessage = "還原原文…"
        try {
            translation.restoreOriginalPage().accept({
                if (!generationCurrent()) return@accept
                translatingTabs.remove(requestTabId)
                // Record the per-tab result even after a tab switch, as
                // long as that tab has not navigated away or had its
                // session replaced meanwhile.
                if (!sessionStillValid() || !requestTabOnUrl()) {
                    clearMessageIfActive()
                    return@accept
                }
                translatedTabs.remove(requestTabId)
                if (isActiveRequest()) {
                    translationMessage = null
                    isTranslated = false
                    showConfirmation("已還原原文")
                }
            }, { error ->
                if (!generationCurrent()) return@accept
                translatingTabs.remove(requestTabId)
                if (!sessionStillValid()) {
                    clearMessageIfActive()
                    return@accept
                }
                if (!isActiveRequest()) return@accept
                translationMessage = null
                showConfirmation(translationErrorMessage(error), success = false)
            })
        } catch (_: Exception) {
            if (!generationCurrent()) return
            translatingTabs.remove(requestTabId)
            clearMessageIfActive()
            showConfirmation("還原原文失敗", success = false)
        }
    }

    fun loadTranslateLanguages() {
        refreshDownloadedModels()
        if (!GeckoEngine.isInitialised) return
        TranslationsController.RuntimeTranslation.listSupportedLanguages()
            .accept({ support ->
                val languages = support?.toLanguages
                    ?.map { normalizeTranslateLanguage(it.code) to (it.localizedDisplayName ?: it.code) }
                    ?.distinctBy { it.first }
                if (!languages.isNullOrEmpty()) {
                    val curatedCodes = TRANSLATE_LANGUAGES.map { it.first }.toSet()
                    val merged = TRANSLATE_LANGUAGES +
                        languages.filter { it.first !in curatedCodes }
                    translateLanguages = orderTranslateLanguages(
                        merged,
                        settings.translateTargetLanguage,
                        downloadedModels.map { it.code }.toSet(),
                    )
                }
            }, { /* keep curated list */ })
    }

    fun startFind(query: String) {
        val session = activeSession ?: return
        if (query.isBlank()) return
        val requestTabId = activeTabId
        // total defaults to -1 (unknown), which the UI shows as searching.
        findState = FindState(query = query, active = true)
        session.finder.setDisplayFlags(
            GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL,
        )
        session.finder.find(
            query,
            GeckoSession.FINDER_FIND_FORWARD,
        ).accept { result ->
            // Ignore late results after a tab switch or a new query.
            if (activeTabId == requestTabId &&
                findState.query == query && findState.active
            ) {
                findState = if (result != null) {
                    findState.copy(
                        current = result.current,
                        total = result.total,
                        active = true,
                    )
                } else {
                    // No result: leave the unknown (-1) state so the UI
                    // does not stay on "searching" forever.
                    findState.copy(current = 0, total = 0)
                }
            }
        }
    }

    fun findStep(forward: Boolean) {
        val session = activeSession ?: return
        if (findState.query.isBlank()) return
        val requestTabId = activeTabId
        val query = findState.query
        session.finder.find(
            query,
            if (forward) {
                GeckoSession.FINDER_FIND_FORWARD
            } else {
                GeckoSession.FINDER_FIND_BACKWARDS
            },
        ).accept { result ->
            if (activeTabId == requestTabId &&
                findState.query == query && findState.active
            ) {
                if (result != null) {
                    findState = findState.copy(
                        current = result.current,
                        total = result.total,
                    )
                }
            }
        }
    }

    fun closeFind() {
        activeSession?.finder?.clear()
        findState = FindState()
    }

    val addressLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val text = RemoteInput.getResultsFromIntent(result.data)
                ?.getCharSequence(KEY_ADDRESS_INPUT)
                ?.toString()
                ?.trim()
            if (!text.isNullOrBlank()) {
                when (inputMode) {
                    InputMode.Address -> openInput(text)
                    InputMode.Find -> startFind(text)
                    InputMode.UpdateUrl -> {
                        updateSettings(settings.copy(updateInfoUrl = text))
                        updateStatus = "已設定更新資訊網址"
                    }
                }
            }
        }
    }

    fun launchInput(mode: InputMode) {
        inputMode = mode
        addressDraft = when (mode) {
            InputMode.Address -> if (screen == BrowserScreen.Browser) currentUrl else ""
            InputMode.Find -> findState.query
            InputMode.UpdateUrl -> settings.updateInfoUrl
        }
        try {
            val remoteInput = RemoteInput.Builder(KEY_ADDRESS_INPUT)
                .setLabel(
                    when (mode) {
                        InputMode.Address -> "搜尋或輸入網址"
                        InputMode.Find -> "在頁面中尋找"
                        InputMode.UpdateUrl -> "更新資訊 JSON 網址"
                    },
                )
                .build()
            val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
            RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(remoteInput))
            addressLauncher.launch(intent)
        } catch (_: Exception) {
            showAddressDialog = true
        }
    }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val complete = filePromptComplete
        filePromptComplete = null
        val uris = if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val clip = data?.clipData
            when {
                clip != null -> Array(clip.itemCount) { clip.getItemAt(it).uri }
                data?.data != null -> arrayOf(data.data!!)
                else -> null
            }
        } else {
            null
        }
        complete?.invoke(uris)
    }

    DisposableEffect(Unit) {
        PhoneLink.onOpenUrl = { url ->
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (latestActivityVisible.value) {
                    latestOpenExternalUrl.value(url)
                    showConfirmation("已從手機開啟連結")
                } else {
                    // Background: do not yank the UI around; open it when
                    // the user next brings the app to the foreground.
                    PhoneLink.stashPendingUrl(context, url)
                }
            }
        }
        PhoneLink.onBookmarksReceived = {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                // Re-read the store (merged under lock) instead of applying
                // the posted snapshot, which could overwrite a bookmark
                // change the user made while this callback was queued.
                synchronized(bookmarksSyncLock) {
                    bookmarks = store.loadBookmarks()
                }
            }
        }
        if (latestActivityVisible.value) {
            PhoneLink.takePendingUrl(context)?.let { latestOpenExternalUrl.value(it) }
        }
        onDispose {
            PhoneLink.onOpenUrl = null
            PhoneLink.onBookmarksReceived = null
        }
    }

    LaunchedEffect(activityVisible) {
        if (activityVisible) {
            PhoneLink.takePendingUrl(context)?.let { url ->
                latestOpenExternalUrl.value(url)
                showConfirmation("已從手機開啟連結")
            }
        }
    }

    // Connectivity returned while backgrounded with an error page up:
    // reload it exactly once when the user is back looking at it.
    LaunchedEffect(activityVisible, screen, pendingNetworkReload) {
        if (activityVisible && screen == BrowserScreen.Browser &&
            pendingNetworkReload
        ) {
            pendingNetworkReload = false
            if (errorMessage != null) reloadActive()
        }
    }

    // --- In-app update: user-supplied update-info JSON, or import an APK.
    fun installApk(uri: Uri) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            updateStatus = "請先允許安裝未知應用程式，再重新檢查更新"
            try {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (_: Exception) {
                updateStatus = "請到系統設定允許本 App 安裝未知應用程式"
            }
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            updateStatus = "無法開啟安裝程式"
        }
    }
    val importApkLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) installApk(uri) }
    fun finishUpdateCheck() {
        updateInProgress = false
        updateProgress = null
        updateCheckInProgress.set(false)
    }

    fun checkForUpdate() {
        val url = settings.updateInfoUrl.trim()
        if (url.isBlank()) {
            updateStatus = "先設定更新資訊網址"
            return
        }
        if (!isHttpsUrl(url)) {
            updateStatus = "更新資訊網址必須是 https://"
            return
        }
        // File-level guard: Activity recreation must not start a second
        // check/download into the same .part file.
        if (!updateCheckInProgress.compareAndSet(false, true)) return
        val current = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.longVersionCode.toInt() to (info.versionName ?: "")
        }.getOrDefault(0 to "")
        updateInProgress = true
        updateProgress = null
        updateStatus = "檢查中…"
        thread(name = "wear-update-check") {
            val result = runCatching {
                val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 10000
                check(conn.responseCode in 200..299) { "HTTP ${conn.responseCode}" }
                // Cap the metadata read at 64 KB; it is a tiny JSON
                // document, read in a loop so a chunked/slow body is
                // not truncated at the first read.
                val body = conn.inputStream.bufferedReader().use { reader ->
                    val builder = StringBuilder()
                    val buffer = CharArray(8192)
                    while (true) {
                        val count = reader.read(buffer)
                        if (count < 0) break
                        builder.append(buffer, 0, count)
                        check(builder.length <= 64 * 1024) { "更新資訊太大" }
                    }
                    builder.toString()
                }
                parseUpdateInfo(body) ?: error("格式不正確")
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                result.onSuccess { info ->
                    when {
                        info.versionCode <= current.first -> {
                            finishUpdateCheck()
                            updateStatus = "已是最新版（${current.second}）"
                        }
                        !isHttpsUrl(info.apkUrl) -> {
                            finishUpdateCheck()
                            updateStatus = "有新版 ${info.versionName}，但 apkUrl 不是 https://，已停止"
                        }
                        else -> {
                            updateStatus = "有新版 ${info.versionName}，下載中…"
                            thread(name = "wear-update-download") {
                                val file = runCatching {
                                    val dir = File(
                                        downloadDir(),
                                        "updates",
                                    ).apply { mkdirs() }
                                    // Drop stale downloads from earlier runs.
                                    dir.listFiles()?.forEach { old ->
                                        if (old.name.endsWith(".apk") ||
                                            old.name.endsWith(".part")
                                        ) {
                                            runCatching { old.delete() }
                                        }
                                    }
                                    val target = File(dir, safeUpdateApkFileName(info.versionName))
                                    val part = File(dir, target.name + ".part")
                                    val conn = java.net.URL(info.apkUrl).openConnection()
                                        as java.net.HttpURLConnection
                                    conn.connectTimeout = 15000
                                    conn.readTimeout = 30000
                                                        check(conn.responseCode in 200..299) {
                                        "HTTP ${conn.responseCode}"
                                    }
                                    // ~98 MB today; cap well above that so a
                                    // wrong URL cannot fill the watch.
                                    val maxBytes = 300L * 1024 * 1024
                                    // Chunked responses report -1; accept
                                    // those and rely on the streaming cap.
                                    val contentLength = conn.contentLengthLong
                                    check(contentLength == -1L ||
                                        contentLength in 1..maxBytes) {
                                        "檔案大小異常"
                                    }
                                    val deadline =
                                        System.currentTimeMillis() + 10 * 60 * 1000L
                                    try {
                                        conn.inputStream.use { input ->
                                            part.outputStream().use { output ->
                                                val buffer = ByteArray(64 * 1024)
                                                var total = 0L
                                                var lastReportedPercent = -1
                                                while (true) {
                                                    val read = input.read(buffer)
                                                    if (read < 0) break
                                                    total += read
                                                    val fraction = downloadProgressFraction(
                                                        total, contentLength,
                                                    )
                                                    val percent = fraction
                                                        ?.let { (it * 100).toInt() } ?: -1
                                                    if (percent != lastReportedPercent) {
                                                        lastReportedPercent = percent
                                                        android.os.Handler(
                                                            android.os.Looper.getMainLooper(),
                                                        ).post { updateProgress = fraction }
                                                    }
                                                    check(total <= maxBytes) { "檔案太大" }
                                                    check(
                                                        System.currentTimeMillis() <= deadline,
                                                    ) { "下載逾時" }
                                                    output.write(buffer, 0, read)
                                                }
                                            }
                                        }
                                        check(contentLength < 0 ||
                                            part.length() == contentLength) {
                                            "下載不完整"
                                        }
                                        // Verify it really is a newer build of
                                        // this app before handing to installer.
                                        val archive = context.packageManager
                                            .getPackageArchiveInfo(part.absolutePath, 0)
                                        check(archive != null &&
                                            archive.packageName == context.packageName &&
                                            archive.longVersionCode > current.first) {
                                            "下載的 APK 不是本 App 的新版"
                                        }
                                        if (target.exists()) target.delete()
                                        check(part.renameTo(target)) { "無法儲存更新檔" }
                                    } catch (e: Exception) {
                                        runCatching { part.delete() }
                                        throw e
                                    }
                                    target
                                }
                                android.os.Handler(android.os.Looper.getMainLooper()).post {
                                    finishUpdateCheck()
                                    file.onSuccess { downloaded ->
                                        if (latestActivityVisible.value) {
                                            updateStatus = "已下載 ${info.versionName}，開啟安裝"
                                            installApk(
                                                FileProvider.getUriForFile(
                                                    context,
                                                    "${context.packageName}.fileprovider",
                                                    downloaded,
                                                ),
                                            )
                                        } else {
                                            // Do not pop the installer over
                                            // whatever the user is doing.
                                            updateStatus =
                                                "已下載 ${info.versionName}，回到 App 後重新檢查即可安裝"
                                        }
                                    }.onFailure {
                                        updateStatus = "下載新版失敗：${it.message ?: "網路錯誤"}"
                                    }
                                }
                            }
                        }
                    }
                }.onFailure {
                    finishUpdateCheck()
                    updateStatus = "檢查失敗：${it.message ?: "網路錯誤"}"
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            // Never leave a file prompt hanging if the UI goes away.
            filePromptComplete?.invoke(null)
            filePromptComplete = null
            pendingPrompt?.complete(null)
            pendingPrompt = null
            sessions.values.forEach { runCatching { it.close() } }
            sessions.clear()
            activeSession = null
            callbackHolder.callbacks = null
        }
    }

    val callbacks = EngineCallbacks(
        onLocationChange = { tabId, url ->
            updateTab(tabId, url = url)
            if (tabId == activeTabId) currentUrl = url
        },
        onCanGoBack = { tabId, value ->
            if (tabs.any { it.id == tabId }) tabCanGoBack[tabId] = value
            if (tabId == activeTabId) canGoBack = value
        },
        onCanGoForward = { tabId, value ->
            if (tabs.any { it.id == tabId }) tabCanGoForward[tabId] = value
            if (tabId == activeTabId) canGoForward = value
        },
        onPageStart = { tabId, url ->
            // Navigation supersedes any translate/restore in flight for
            // the old page; its late callback must not mark this one.
            invalidateTranslation(tabId)
            translatedTabs.remove(tabId)
            if (tabs.any { it.id == tabId }) tabIsLoading[tabId] = true
            if (tabId == activeTabId) {
                currentUrl = url
                isLoading = true
                progress = 0
                errorMessage = null
                isTranslated = false
                translationMessage = null
                findState = FindState()
                sessions[tabId]?.let { runCatching { it.finder.clear() } }
            }
            detectedLanguages.remove(tabId)
        },
        onPageStop = { tabId, success ->
            if (tabs.any { it.id == tabId }) tabIsLoading[tabId] = false
            if (tabId == activeTabId) {
                isLoading = false
                progress = 100
                if (success) {
                    val tab = tabs.firstOrNull { it.id == tabId }
                    recordPage(currentUrl, tab?.title.orEmpty(), tabId)
                }
            }
        },
        onProgress = { tabId, value ->
            if (tabs.any { it.id == tabId }) {
                if (value in 1..99) tabIsLoading[tabId] = true
                if (value >= 100) tabIsLoading[tabId] = false
            }
            if (tabId == activeTabId) {
                progress = value
                if (value in 1..99) isLoading = true
                if (value >= 100) isLoading = false
            }
        },
        onTitleChange = { tabId, title ->
            updateTab(tabId, title = title)
            if (tabId == activeTabId) currentTitle = title
        },
        onVisited = { tabId, url ->
            val tab = tabs.firstOrNull { it.id == tabId }
            recordPage(url, tab?.title.orEmpty(), tabId)
        },
        onLoadError = { tabId, _, message ->
            if (tabs.any { it.id == tabId }) tabIsLoading[tabId] = false
            if (tabId == activeTabId) {
                isLoading = false
                errorMessage = message
            }
        },
        onCrash = { tabId ->
            crashedTabs.add(tabId)
            // The dead session's navigation/translation state must not
            // survive into the rebuilt one.
            tabCanGoBack.remove(tabId)
            tabCanGoForward.remove(tabId)
            detectedLanguages.remove(tabId)
            translatedTabs.remove(tabId)
            dirtyTabs.remove(tabId)
            invalidateTranslation(tabId)
            if (tabs.any { it.id == tabId }) tabIsLoading[tabId] = false
            if (tabId == activeTabId) {
                isLoading = false
                canGoBack = false
                canGoForward = false
                isTranslated = false
                translationMessage = null
                findState = FindState()
                errorMessage = "網頁程序已結束，點一下重新載入"
            }
        },
        onContextMenuLink = { tabId, url ->
            if (tabId == activeTabId) {
                // Same scheme gate as every other entry point: only web
                // links get the action dialog. A long-press is a user
                // gesture, so allowlisted external schemes (tel:,
                // mailto:, …) go straight to the other app without
                // creating or overwriting a tab; javascript:/file:/
                // intent:/… are rejected with a prompt.
                if (UrlTools.isWebUrl(url)) {
                    linkActionUrl = url
                } else {
                    passSchemeGate(url, userGesture = true)
                }
            }
        },
        onExternalResponse = { tabId, response ->
            // A download the user already started is not dropped just
            // because they switched tab or went Home meanwhile; only a
            // closed tab cancels it, and then the user is told.
            val ownerTab = tabs.firstOrNull { it.id == tabId }
            if (ownerTab != null) {
                downloadResponse(response, isPrivate = ownerTab.isPrivate)
            } else {
                runCatching { response.body?.close() }
                showConfirmation("分頁已關閉，已取消下載", success = false)
            }
        },
        onNewTabRequest = { tabId, url ->
            // window.open inherits the opener's private mode.
            val openerPrivate =
                tabs.firstOrNull { it.id == tabId }?.isPrivate ?: false
            // Only pull the UI to the new tab when the opener is the tab
            // being viewed; a background page (or another screen, or the
            // app in the background) must not yank the user away.
            val foreground = tabId == activeTabId &&
                latestScreen.value == BrowserScreen.Browser &&
                latestActivityVisible.value
            val created = openInNewTab(
                url,
                isPrivate = openerPrivate,
                openerTabId = tabId,
                // "Tabs full" is only announced on the Browser screen.
                notifyOnFull = latestScreen.value == BrowserScreen.Browser &&
                    latestActivityVisible.value,
                notifyOnFailure = latestActivityVisible.value,
                // window.open carries no proof of a user gesture here, so
                // external schemes are never handed to another app from
                // it, and javascript:/file:/intent:/… are rejected by
                // the gate; http/https and about:blank get a tab.
                userGesture = false,
                allowAboutBlank = true,
            )
            if (created != null) {
                val (tab, session) = created
                if (!foreground) {
                    // Background tab: Gecko loads the URI into the returned
                    // session itself; only the tab list and a prompt change.
                    session.setActive(false)
                    session.setPriorityHint(GeckoSession.PRIORITY_DEFAULT)
                    tabIsLoading[tab.id] = true
                    // Not most-recently-used: the user never viewed it.
                    // Recency is only earned on a real activation
                    // (activateTab / foreground window.open), so a
                    // background tab cannot push viewed tabs out of the
                    // live-session keep set; it queues at the tail.
                    if (tab.id !in recentTabIds) recentTabIds.add(tab.id)
                    persistTabs()
                    if (latestActivityVisible.value) {
                        showConfirmation("已在背景開啟新分頁")
                    }
                    session
                } else {
                    // Gecko loads the URI into the returned session itself;
                    // switch the UI to the new tab without reloading, and
                    // run the same bookkeeping as a manual tab switch.
                    // Clear the opener's find highlights first, like a
                    // manual tab switch does, so they do not linger on
                    // the page the user returns to.
                    sessions[tabId]?.let { runCatching { it.finder.clear() } }
                    sessions.forEach { (id, existing) ->
                        existing.setActive(id == tab.id)
                        existing.setPriorityHint(
                            if (id == tab.id) {
                                GeckoSession.PRIORITY_HIGH
                            } else {
                                GeckoSession.PRIORITY_DEFAULT
                            },
                        )
                    }
                    activeTabId = tab.id
                    activeTabActivationPending = false
                    currentUrl = url
                    currentTitle = ""
                    errorMessage = null
                    linkActionUrl = null
                    findState = FindState()
                    translationMessage = null
                    isTranslated = false
                    canGoBack = false
                    canGoForward = false
                    isLoading = true
                    tabIsLoading[tab.id] = true
                    progress = 0
                    activeSession = session
                    recentTabIds.remove(tab.id)
                    recentTabIds.add(0, tab.id)
                    val keepLive = recentTabIds.take(3).toSet()
                    sessions.keys.filter { it !in keepLive }.forEach { hibernateId ->
                        sessions.remove(hibernateId)?.let { runCatching { it.close() } }
                        crashedTabs.remove(hibernateId)
                        cleanupTabState(hibernateId)
                    }
                    persistTabs()
                    screen = BrowserScreen.Browser
                    session
                }
            } else {
                null
            }
        },
        onCloseTabRequest = { tabId ->
            tabs.firstOrNull { it.id == tabId }?.let { closeTab(it) }
        },
        onPrompt = { prompt ->
            if (prompt.tabId != activeTabId) {
                prompt.complete(null)
            } else {
                pendingPrompt?.complete(null)
                promptDraft = prompt.defaultValue
                pendingPrompt = prompt
            }
        },
        onFilePrompt = { tabId, mimeTypes, complete ->
            if (tabId != activeTabId) {
                complete(null)
            } else {
                filePromptComplete?.invoke(null)
                filePromptComplete = complete
                val type = mimeTypes.firstOrNull { it.contains('/') } ?: "*/*"
                val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    this.type = type
                    addCategory(Intent.CATEGORY_OPENABLE)
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
                try {
                    fileChooserLauncher.launch(intent)
                } catch (_: Exception) {
                    filePromptComplete = null
                    complete(null)
                }
            }
        },
        onPermissionDenied = { tabId, message ->
            if (tabId == activeTabId) showConfirmation(message, success = false)
        },
        autoplayAllowed = { latestEngineSettings.value.autoplayMedia },
        onFullScreen = { tabId, fullScreen ->
            if (tabId == activeTabId) {
                videoFullscreen = fullScreen
                if (fullScreen) {
                    controlsVisible = false
                } else if (!latestEngineSettings.value.fullscreenBrowsing) {
                    controlsVisible = true
                }
            }
        },
        onDynamicToolbar = { tabId, show ->
            // Scroll-driven chrome: Gecko asks to hide the toolbar while
            // scrolling down and show it scrolling up. Only honoured in
            // fullscreen mode; otherwise chrome is always visible.
            if (tabId == activeTabId &&
                latestEngineSettings.value.fullscreenBrowsing &&
                latestScreen.value == BrowserScreen.Browser
            ) {
                controlsVisible = show
            }
        },
        onTranslationState = { tabId, state ->
            // Record per-tab detection/translation state for background
            // tabs too, so switching back shows the right translate chip;
            // only UI flags/messages are limited to the active tab. For
            // the active tab, a late state from before a navigation must
            // not label the new page, so wait until loading finishes
            // (onPageStart clears the per-tab entries on navigation).
            if (tabs.any { it.id == tabId } &&
                (tabId != activeTabId || !isLoading)
            ) {
                state.detectedLanguage?.let { detectedLanguages[tabId] = it }
                if (state.hasVisibleChange) {
                    translatedTabs.add(tabId)
                    if (tabId == activeTabId) {
                        isTranslated = true
                        translationMessage = null
                    }
                }
            }
            if (tabId == activeTabId) {
                if (!state.error.isNullOrBlank() && translationMessage != null) {
                    translationMessage = null
                    showConfirmation("翻譯失敗：${state.error}", success = false)
                }
            }
        },
    )
    SideEffect { callbackHolder.callbacks = callbacks }

    LaunchedEffect(incomingUrlEvent.first) {
        val url = incomingUrlEvent.second
        if (!url.isNullOrBlank()) {
            // A non-web intent URI (tel:, mailto:, javascript:, …) goes to
            // the scheme gate as-is instead of being normalised into a
            // web search; only web/host input is normalised.
            val scheme = urlSchemeOf(url)
            if (scheme != null && scheme != "http" && scheme != "https") {
                latestOpenExternalUrl.value(url)
            } else {
                latestOpenExternalUrl.value(
                    UrlTools.normalize(url, settings.searchEngine),
                )
            }
            onIncomingUrlConsumed()
        }
    }

    // Engine prewarm: once the home screen has been idle a moment, start
    // Gecko in the background so the first page open is faster. Home still
    // shows instantly; this never blocks first composition.
    LaunchedEffect(Unit) {
        thread(name = "wear-downloads-scan") {
            // Private tabs are never restored, so any private downloads left
            // by a killed process are stale and must not linger.
            clearPrivateDownloads(cancelInFlight = false)
            val items = scanDownloads(downloadDir())
            android.os.Handler(android.os.Looper.getMainLooper()).post { downloads = items }
        }
        delay(2500)
        // Only prewarm if the user is still looking at Home: opening the app
        // just to glance and leave should not spend battery on the engine.
        // Read the latest values, not the ones captured at first composition.
        if (latestActivityVisible.value && latestScreen.value == BrowserScreen.Home) {
            if (!latestPowerSaving.value) {
                GeckoEngine.prewarm(context, latestEngineSettings.value)
            }
        }
    }

    // Ambient/background power saving: pause rendering when not visible.
    LaunchedEffect(activityVisible, screen, activeSession) {
        activeSession?.setActive(activityVisible && screen == BrowserScreen.Browser)
    }

    // Low-memory: hibernate every inactive session immediately.
    LaunchedEffect(trimEvent) {
        if (trimEvent != 0L) {
            sessions.keys.filter { it != activeTabId }.forEach { id ->
                sessions.remove(id)?.let { runCatching { it.close() } }
                crashedTabs.remove(id)
                cleanupTabState(id)
            }
        }
    }

    // Network state (Wi-Fi / Bluetooth tethering): show offline state and
    // retry once automatically when connectivity returns after an error.
    DisposableEffect(Unit) {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? ConnectivityManager
        fun currentlyOnline(): Boolean {
            val network = manager?.activeNetwork ?: return false
            val caps = manager.getNetworkCapabilities(network) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        isOnline = currentlyOnline()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val wasOffline = !isOnline
                isOnline = true
                if (wasOffline && errorMessage != null) {
                    if (latestActivityVisible.value &&
                        latestScreen.value == BrowserScreen.Browser
                    ) {
                        latestReloadActive.value()
                    } else {
                        // Background (or another screen): do not reload
                        // behind the user's back; remember it and reload
                        // the error page once on return to the foreground.
                        pendingNetworkReload = true
                    }
                }
            }

            override fun onLost(network: Network) {
                isOnline = currentlyOnline()
                if (!isOnline) pendingNetworkReload = false
            }

            override fun onCapabilitiesChanged(
                network: Network,
                capabilities: NetworkCapabilities,
            ) {
                isOnline = capabilities.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_INTERNET,
                ) || currentlyOnline()
            }
        }
        runCatching {
            manager?.registerNetworkCallback(
                NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build(),
                callback,
            )
        }
        onDispose { runCatching { manager?.unregisterNetworkCallback(callback) } }
    }

    LaunchedEffect(tileActionEvent.first) {
        when (tileActionEvent.second) {
            "search" -> {
                searchInitialQuery = ""
                screen = BrowserScreen.Search
            }
            "bookmarks" -> screen = BrowserScreen.Bookmarks
            "downloads" -> {
                refreshDownloads()
                screen = BrowserScreen.Downloads
            }
            "continue" -> lastPage?.let { openPage(it) } ?: run { screen = BrowserScreen.Home }
            "home" -> screen = BrowserScreen.Home
        }
        if (tileActionEvent.second != null) onTileActionConsumed()
    }

    val fullscreenActive = screen == BrowserScreen.Browser && isFullscreenActive(
        fullscreenSetting = settings.fullscreenBrowsing,
        controlsVisible = controlsVisible,
        videoFullscreen = videoFullscreen,
        findActive = findState.active,
        menuOpen = showMenu,
    )

    // Entering the browser in fullscreen mode starts immersive; leaving
    // the browser or turning the setting off restores chrome.
    LaunchedEffect(screen, settings.fullscreenBrowsing) {
        if (screen == BrowserScreen.Browser && settings.fullscreenBrowsing) {
            controlsVisible = false
        } else if (!settings.fullscreenBrowsing) {
            controlsVisible = true
            videoFullscreen = false
        }
        if (screen != BrowserScreen.Browser) videoFullscreen = false
    }
    // Recalled controls auto-hide again unless menu/find keeps them up.
    LaunchedEffect(controlsVisible, screen, settings.fullscreenBrowsing, showMenu, findState.active) {
        if (controlsVisible && screen == BrowserScreen.Browser &&
            settings.fullscreenBrowsing && !showMenu && !findState.active &&
            !videoFullscreen
        ) {
            delay(4000)
            controlsVisible = false
        }
    }
    LaunchedEffect(fullscreenActive) {
        if (fullscreenActive && !fullscreenHintShown) {
            fullscreenHintShown = true
            showConfirmation("全螢幕瀏覽：底部上滑顯示控制")
        }
    }

    BackHandler(
        enabled = showMenu || findState.active || screen != BrowserScreen.Home,
    ) {
        when {
            showMenu -> showMenu = false
            // Back exits video fullscreen first, then recalls chrome;
            // only the next back navigates page history.
            videoFullscreen && screen == BrowserScreen.Browser -> {
                activeSession?.exitFullScreen()
                videoFullscreen = false
                controlsVisible = true
            }
            fullscreenActive -> controlsVisible = true
            findState.active -> closeFind()
            screen == BrowserScreen.Browser && canGoBack -> activeSession?.goBack()
            screen == BrowserScreen.Browser -> screen = BrowserScreen.Home
            screen == BrowserScreen.Translate -> {
                if (translateFromBrowser) {
                    showActiveBrowser()
                } else {
                    screen = BrowserScreen.Settings
                }
            }
            screen != BrowserScreen.Home -> goBackFromOverlay()
        }
    }

    // Transient status pill auto-dismiss (replaces full-screen confirmation
    // dialogs for frequent actions like bookmark/copy/download).
    LaunchedEffect(confirmation) {
        if (confirmation != null) {
            delay(2200)
            confirmation = null
        }
    }

    AppScaffold(
        timeText = { if (!fullscreenActive) TimeText() },
    ) {
        when (screen) {
            BrowserScreen.Home -> HomeScreen(
                settings = settings,
                lastPage = lastPage,
                bookmarks = bookmarks,
                history = history,
                tabCount = tabs.size,
                quickSites = quickSites,
                isOnline = isOnline,
                onQuickSiteLongPress = { quickSiteAction = it },
                onAddQuickSite = {
                    addQuickSiteDraft = ""
                    showAddQuickSite = true
                },
                onSearch = {
                    searchInitialQuery = ""
                    openOverlay(BrowserScreen.Search)
                },
                onOpenUrl = { openUrlOutsideBrowser(it) },
                onOpenPage = { openPage(it) },
                onNavigate = { openOverlay(it) },
                onDesktopModeChanged = { enabled ->
                    updateSettings(settings.copy(desktopMode = enabled))
                    showConfirmation(if (enabled) "已開啟桌面模式" else "已關閉桌面模式")
                },
                onVoiceSearch = { launchInput(InputMode.Address) },
                onDownloads = {
                    refreshDownloads()
                    openOverlay(BrowserScreen.Downloads)
                },
            )

            BrowserScreen.Browser -> BrowserWebScreen(
                currentUrl = currentUrl,
                currentTitle = currentTitle,
                progressProvider = { progress },
                isLoading = isLoading,
                canGoBack = canGoBack,
                isBookmarked = bookmarks.any { UrlTools.identityKey(it.url) == UrlTools.identityKey(currentUrl) },
                errorMessage = errorMessage,
                session = activeSession,
                engineStarting = engineStarting,
                tabCount = tabs.size,
                findState = findState,
                isPrivate = tabs.firstOrNull { it.id == activeTabId }?.isPrivate ?: false,
                isOnline = isOnline,
                translationMessage = translationMessage,
                isTranslated = isTranslated,
                translateChipLabel = run {
                    val detected = detectedLanguages[activeTabId]
                        ?.let { normalizeTranslateLanguage(it) }
                    val target = normalizeTranslateLanguage(settings.translateTargetLanguage)
                    if (!isTranslated && detected != null && detected != target) {
                        "偵測到${translateLanguageLabel(detected)} · 翻譯成" +
                            translateLanguageLabel(target)
                    } else {
                        null
                    }
                },
                onTranslateClick = { translateCurrentPage() },
                onRestoreTranslation = { restoreOriginalPage() },
                onAddressClick = {
                    // Empty query: recent pages + bookmarks are one tap away,
                    // no need to clear the current URL first.
                    searchInitialQuery = ""
                    openOverlay(BrowserScreen.Search)
                },
                onBack = {
                    if (canGoBack) activeSession?.goBack() else screen = BrowserScreen.Home
                },
                onTabs = { openOverlay(BrowserScreen.Tabs) },
                onReloadOrStop = {
                    if (isLoading) {
                        activeSession?.stop()
                        isLoading = false
                        tabIsLoading[activeTabId] = false
                    } else {
                        reloadActive()
                    }
                },
                onHome = { screen = BrowserScreen.Home },
                onToggleBookmark = { toggleBookmark() },
                onMenu = { showMenu = true },
                onFindPrevious = { findStep(forward = false) },
                onFindNext = { findStep(forward = true) },
                onFindClose = { closeFind() },
                fullscreen = fullscreenActive,
                onShowControls = { controlsVisible = true },
                reduceMotion = powerSaving,
            )

            BrowserScreen.Tabs -> TabsScreen(
                tabs = tabs,
                activeTabId = activeTabId,
                onOpenTab = { tab ->
                    if (tab.id == activeTabId) {
                        // Consumes pending activation / crash / dirty flag
                        // instead of just flipping the screen.
                        showActiveBrowser()
                    } else {
                        activateTab(tab.id)
                    }
                },
                onCloseTab = { closeTab(it) },
                onNewTab = { newTabFromUi() },
                onNewPrivateTab = { newTabFromUi(isPrivate = true) },
                onBack = { goBackFromOverlay() },
            )

            BrowserScreen.Bookmarks -> LibraryScreen(
                title = "書籤",
                emptyTitle = "還沒有書籤",
                emptyText = "瀏覽網頁時點下方書籤圖示即可加入。",
                pages = bookmarks,
                onOpenPage = { openPage(it) },
                onDeletePage = { page ->
                    synchronized(bookmarksSyncLock) {
                        val updated = store.loadBookmarks().filterNot {
                            UrlTools.identityKey(it.url) == UrlTools.identityKey(page.url)
                        }
                        val tombstones = mergedBookmarkTombstones(listOf(page.url))
                        store.saveBookmarksAndTombstones(updated, tombstones)
                        bookmarks = updated
                        PhoneLink.syncBookmarks(context, updated, tombstones)
                    }
                    showConfirmation("已刪除書籤")
                },
                onClear = { clearTarget = ClearTarget.Bookmarks },
                onBack = { goBackFromOverlay() },
            )

            BrowserScreen.History -> LibraryScreen(
                title = "歷史紀錄",
                emptyTitle = "還沒有歷史紀錄",
                emptyText = "你瀏覽過的網站會出現在這裡。",
                pages = history,
                onOpenPage = { openPage(it) },
                onDeletePage = { page ->
                    history = history.filterNot { it.url == page.url }
                    store.saveHistory(history)
                    if (lastPage?.url == page.url) {
                        lastPage = null
                        store.clearLastPage()
                        lastTileUrl = null
                    }
                    requestTileUpdate()
                    showConfirmation("已刪除紀錄")
                },
                onClear = { clearTarget = ClearTarget.History },
                onBack = { goBackFromOverlay() },
            )

            BrowserScreen.Search -> SearchScreen(
                initialQuery = searchInitialQuery,
                searchEngineLabel = settings.searchEngine.label,
                suggestions = { query ->
                    SuggestionEngine.suggest(query, bookmarks, history, quickSites)
                },
                bookmarks = bookmarks,
                history = history,
                quickSites = quickSites,
                onSubmit = { openInput(it) },
                onOpenPage = { openPage(it) },
                onVoiceInput = { launchInput(InputMode.Address) },
                onBack = { goBackFromOverlay() },
            )

            BrowserScreen.Downloads -> DownloadsScreen(
                downloads = downloads,
                onOpenDownload = { openDownload(it) },
                onDeleteDownload = { deleteDownload(it) },
                onBack = { goBackFromOverlay() },
            )

            BrowserScreen.Translate -> TranslateScreen(
                selectedLanguage = settings.translateTargetLanguage,
                languages = translateLanguages,
                downloadedModels = downloadedModels,
                modelsKnown = modelsKnown,
                onDeleteModel = { deleteTranslateModel(it) },
                onSelectLanguage = { code ->
                    updateSettings(settings.copy(translateTargetLanguage = code))
                    translateLanguages = orderTranslateLanguages(
                        translateLanguages,
                        code,
                        downloadedModels.map { it.code }.toSet(),
                    )
                    if (translateFromBrowser) {
                        showActiveBrowser()
                        // If returning triggered a reload (dirty/crashed/
                        // pending), isLoading is true and this prompts to
                        // wait instead of using the old detected language.
                        translateCurrentPage(code)
                    }
                },
                onBack = {
                    if (translateFromBrowser) {
                        showActiveBrowser()
                    } else {
                        screen = BrowserScreen.Settings
                    }
                },
            )

            BrowserScreen.Settings -> SettingsScreen(
                settings = settings,
                onSettingsChanged = { updateSettings(it) },
                onClearData = { clearTarget = ClearTarget.BrowsingData },
                onDownloads = {
                    refreshDownloads()
                    openOverlay(BrowserScreen.Downloads)
                },
                onTranslateLanguage = {
                    translateFromBrowser = false
                    loadTranslateLanguages()
                    screen = BrowserScreen.Translate
                },
                batteryLevel = batteryLevel,
                powerSaving = powerSaving,
                onSyncBookmarks = {
                    synchronized(bookmarksSyncLock) {
                        val current = store.loadBookmarks()
                        bookmarks = current
                        PhoneLink.syncBookmarks(
                            context, current, store.loadBookmarkTombstones(),
                            onPartial = {
                                android.os.Handler(android.os.Looper.getMainLooper()).post {
                                    showConfirmation(
                                        "書籤部分同步（部分項目未送出）",
                                        success = false,
                                    )
                                }
                            },
                        ) { success ->
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                showConfirmation(
                                    if (success) "已同步書籤到手機" else "同步書籤失敗，請確認手機連線",
                                    success = success,
                                )
                            }
                        }
                    }
                },
                updateStatus = updateStatus,
                updateInProgress = updateInProgress,
                updateProgress = updateProgress,
                onEditUpdateUrl = { launchInput(InputMode.UpdateUrl) },
                onCheckUpdate = { checkForUpdate() },
                onImportApk = {
                    runCatching {
                        importApkLauncher.launch(arrayOf("application/vnd.android.package-archive"))
                    }
                },
                onAbout = { showAboutDialog = true },
                onBack = { goBackFromOverlay() },
            )
        }

        BrowserMenuDialog(
            visible = showMenu,
            currentUrl = currentUrl,
            canGoForward = canGoForward,
            isBookmarked = bookmarks.any { UrlTools.identityKey(it.url) == UrlTools.identityKey(currentUrl) },
            desktopMode = settings.desktopMode,
            fullscreenBrowsing = settings.fullscreenBrowsing,
            tabCount = tabs.size,
            onDismiss = { showMenu = false },
            onReload = {
                showMenu = false
                reloadActive()
            },
            onForward = {
                showMenu = false
                if (canGoForward) activeSession?.goForward()
            },
            onSearch = {
                showMenu = false
                searchInitialQuery = ""
                openOverlay(BrowserScreen.Search)
            },
            onNewPrivateTab = {
                showMenu = false
                newTabFromUi(isPrivate = true)
            },
            onDownloads = {
                showMenu = false
                refreshDownloads()
                openOverlay(BrowserScreen.Downloads)
            },
            isTranslated = isTranslated,
            detectedLanguageLabel = detectedLanguages[activeTabId]
                ?.let { translateLanguageLabel(normalizeTranslateLanguage(it)) },
            translateTargetLabel = translateLanguageLabel(settings.translateTargetLanguage),
            onTranslate = {
                showMenu = false
                if (isTranslated) restoreOriginalPage() else translateCurrentPage()
            },
            onTranslateLanguage = {
                showMenu = false
                translateFromBrowser = true
                loadTranslateLanguages()
                screen = BrowserScreen.Translate
            },
            onFind = {
                showMenu = false
                launchInput(InputMode.Find)
            },
            onTabs = {
                showMenu = false
                openOverlay(BrowserScreen.Tabs)
            },
            onNewTab = {
                showMenu = false
                newTabFromUi()
            },
            onToggleBookmark = {
                showMenu = false
                toggleBookmark()
            },
            onBookmarks = {
                showMenu = false
                openOverlay(BrowserScreen.Bookmarks)
            },
            onHistory = {
                showMenu = false
                openOverlay(BrowserScreen.History)
            },
            onSettings = {
                showMenu = false
                openOverlay(BrowserScreen.Settings)
            },
            onShare = {
                showMenu = false
                shareUrl(currentUrl)
            },
            onCopy = {
                showMenu = false
                copyText(currentUrl, "已複製網址")
            },
            onDesktopModeChanged = { enabled ->
                updateSettings(settings.copy(desktopMode = enabled))
            },
            onFullscreenChanged = { enabled ->
                updateSettings(settings.copy(fullscreenBrowsing = enabled))
                if (!enabled) controlsVisible = true
            },
        )

        AddressInputDialog(
            visible = showAddressDialog,
            title = when (inputMode) {
                InputMode.Address -> "搜尋或輸入網址"
                InputMode.Find -> "在頁面中尋找"
                InputMode.UpdateUrl -> "更新資訊 JSON 網址"
            },
            value = addressDraft,
            onValueChange = { addressDraft = it },
            onDismiss = { showAddressDialog = false },
            onConfirm = {
                val input = addressDraft.trim()
                showAddressDialog = false
                if (input.isNotBlank()) {
                    when (inputMode) {
                        InputMode.Address -> openInput(input)
                        InputMode.Find -> startFind(input)
                        InputMode.UpdateUrl -> {
                            updateSettings(settings.copy(updateInfoUrl = input))
                            updateStatus = "已設定更新資訊網址"
                        }
                    }
                }
            },
        )

        LinkActionDialog(
            url = linkActionUrl,
            onDismiss = { linkActionUrl = null },
            onOpen = { url ->
                linkActionUrl = null
                openUrl(url)
            },
            onOpenNewTab = { url ->
                linkActionUrl = null
                newTabFromUi(
                    url,
                    isPrivate = tabs.firstOrNull { it.id == activeTabId }?.isPrivate
                        ?: false,
                )
            },
            onBookmark = { url ->
                linkActionUrl = null
                toggleBookmark(url, hostLabel(url))
            },
            onCopy = { url ->
                linkActionUrl = null
                copyText(url, "已複製連結")
            },
            onShare = { url ->
                linkActionUrl = null
                shareUrl(url)
            },
        )

        // Private downloads never enter the downloads list, so completion
        // offers the only open entry point; the file is cleared when the
        // last private tab closes.
        AlertDialog(
            visible = privateDownloadDone != null,
            onDismissRequest = { privateDownloadDone = null },
            icon = { Icon(Icons.Filled.Download, contentDescription = null) },
            title = { Text("下載完成") },
            text = { Text("私密下載會在關閉最後一個私密分頁時清除。") },
            confirmButton = {
                AlertDialogDefaults.ConfirmButton(
                    onClick = { privateDownloadDone = null },
                )
            },
            dismissButton = {
                AlertDialogDefaults.DismissButton(
                    onClick = { privateDownloadDone = null },
                )
            },
        ) {
            privateDownloadDone?.let { download ->
                item {
                    MenuButton(
                        "開啟",
                        Icons.Filled.Download,
                        onClick = {
                            privateDownloadDone = null
                            openDownload(download)
                        },
                    )
                }
                item {
                    MenuButton(
                        "關閉",
                        Icons.Filled.CheckCircle,
                        onClick = { privateDownloadDone = null },
                    )
                }
            }
        }

        ClearConfirmationDialog(
            target = clearTarget,
            onDismiss = { clearTarget = null },
            onConfirm = { target ->
                clearTarget = null
                when (target) {
                    ClearTarget.Bookmarks -> {
                        synchronized(bookmarksSyncLock) {
                            val tombstones = mergedBookmarkTombstones(
                                store.loadBookmarks().map { it.url },
                            )
                            bookmarks = emptyList()
                            store.saveBookmarksAndTombstones(emptyList(), tombstones)
                            PhoneLink.syncBookmarks(context, emptyList(), tombstones)
                        }
                        showConfirmation("已清除全部書籤")
                    }
                    ClearTarget.History -> {
                        if (lastPage != null &&
                            history.any { it.url == lastPage?.url }
                        ) {
                            lastPage = null
                            store.clearLastPage()
                            lastTileUrl = null
                        }
                        history = emptyList()
                        store.saveHistory(emptyList())
                        requestTileUpdate()
                        showConfirmation("已清除歷史紀錄")
                    }
                    ClearTarget.BrowsingData -> clearBrowsingData()
                }
            },
        )

        AboutDialog(
            visible = showAboutDialog,
            onDismiss = { showAboutDialog = false },
        )

        PromptDialog(
            prompt = pendingPrompt,
            draft = promptDraft,
            onDraftChange = { promptDraft = it },
            onDismiss = {
                val prompt = pendingPrompt
                pendingPrompt = null
                prompt?.complete(null)
            },
            onConfirm = {
                val prompt = pendingPrompt
                pendingPrompt = null
                prompt?.complete(
                    if (prompt.kind == PromptKind.Text) promptDraft else "",
                )
            },
        )

        QuickSiteActionDialog(
            site = quickSiteAction,
            canMoveUp = quickSiteAction?.let { site ->
                quickSites.indexOfFirst { it.url == site.url } > 0
            } ?: false,
            onDismiss = { quickSiteAction = null },
            onMoveUp = { site ->
                val index = quickSites.indexOfFirst { it.url == site.url }
                if (index > 0) {
                    val reordered = quickSites.toMutableList()
                    reordered.removeAt(index)
                    reordered.add(index - 1, site)
                    quickSites = reordered
                    store.saveQuickSites(reordered)
                }
                quickSiteAction = null
            },
            onDelete = { site ->
                quickSites = quickSites.filterNot { it.url == site.url }
                store.saveQuickSites(quickSites)
                quickSiteAction = null
                showConfirmation("已刪除快速開啟")
            },
        )

        AddressInputDialog(
            visible = showAddQuickSite,
            title = "新增快速開啟",
            value = addQuickSiteDraft,
            onValueChange = { addQuickSiteDraft = it },
            onDismiss = { showAddQuickSite = false },
            onConfirm = {
                val input = addQuickSiteDraft.trim()
                showAddQuickSite = false
                if (input.isNotBlank()) {
                    val url = UrlTools.normalize(input, settings.searchEngine)
                    if (UrlTools.isWebUrl(url) && quickSites.none { it.url == url }) {
                        quickSites = (quickSites + QuickSite(hostLabel(url), url))
                            .take(MAX_QUICK_SITES)
                        store.saveQuickSites(quickSites)
                        showConfirmation("已新增快速開啟")
                    } else {
                        showConfirmation("這個網站已在快速開啟中", success = false)
                    }
                }
            },
        )

        val confirmationMessage = confirmation
        if (confirmationMessage != null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 34.dp)
                        .padding(bottom = 76.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (confirmationMessage.success) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.errorContainer
                            },
                        )
                        .semantics { contentDescription = confirmationMessage.text }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (confirmationMessage.success) {
                            Icons.Filled.CheckCircle
                        } else {
                            Icons.Filled.Warning
                        },
                        contentDescription = null,
                        tint = if (confirmationMessage.success) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        confirmationMessage.text,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (confirmationMessage.success) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowserMenuDialog(
    visible: Boolean,
    currentUrl: String,
    canGoForward: Boolean,
    isBookmarked: Boolean,
    desktopMode: Boolean,
    tabCount: Int,
    onDismiss: () -> Unit,
    onReload: () -> Unit,
    onForward: () -> Unit,
    onSearch: () -> Unit,
    onFind: () -> Unit,
    onTabs: () -> Unit,
    onNewTab: () -> Unit,
    onToggleBookmark: () -> Unit,
    onBookmarks: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onDesktopModeChanged: (Boolean) -> Unit,
    fullscreenBrowsing: Boolean = true,
    onFullscreenChanged: (Boolean) -> Unit = {},
    onNewPrivateTab: () -> Unit = {},
    onDownloads: () -> Unit = {},
    isTranslated: Boolean = false,
    detectedLanguageLabel: String? = null,
    translateTargetLabel: String = "繁體中文",
    onTranslate: () -> Unit = {},
    onTranslateLanguage: () -> Unit = {},
) {
    AlertDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.MoreVert, contentDescription = null) },
        title = { Text("瀏覽器選單") },
        text = { Text(currentUrl, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        confirmButton = { AlertDialogDefaults.ConfirmButton(onClick = onDismiss) },
        dismissButton = { AlertDialogDefaults.DismissButton(onClick = onDismiss) },
    ) {
        // Frequent actions first: translate / find / tabs are one scroll
        // (or none) away; settings and sharing sit at the bottom.
        item {
            MenuButton(
                if (isTranslated) "還原原文" else "翻譯成$translateTargetLabel",
                Icons.Filled.Translate,
                onTranslate,
                secondaryLabel = when {
                    isTranslated -> "目前顯示譯文"
                    detectedLanguageLabel != null -> "偵測到$detectedLanguageLabel"
                    else -> "離線翻譯，文字不離開手錶"
                },
            )
        }
        item {
            MenuButton("在頁面中尋找", Icons.Filled.ManageSearch, onFind)
        }
        item {
            MenuButton("新增分頁", Icons.Filled.Add, onNewTab)
        }
        item {
            MenuButton("分頁（$tabCount/$MAX_TABS）", Icons.Filled.Tab, onTabs)
        }
        item {
            MenuButton(
                if (isBookmarked) "移除書籤" else "加入書籤",
                Icons.Filled.Bookmark,
                onToggleBookmark,
            )
        }
        item {
            MenuButton("重新整理", Icons.Filled.Refresh, onReload)
        }
        if (canGoForward) {
            item {
                MenuButton("下一頁", Icons.AutoMirrored.Filled.ArrowForward, onForward)
            }
        }
        item {
            MenuButton("搜尋或輸入網址", Icons.Filled.Search, onSearch)
        }
        item {
            MenuButton("新增私密分頁", Icons.Filled.Lock, onNewPrivateTab)
        }
        item {
            SwitchButton(
                checked = desktopMode,
                onCheckedChange = onDesktopModeChanged,
                modifier = Modifier.fillMaxWidth(),
                icon = { Icon(Icons.Filled.DesktopWindows, contentDescription = null) },
                secondaryLabel = { Text("要求桌面版網站") },
                label = { Text("桌面模式") },
            )
        }
        item {
            SwitchButton(
                checked = fullscreenBrowsing,
                onCheckedChange = onFullscreenChanged,
                modifier = Modifier.fillMaxWidth(),
                icon = { Icon(Icons.Filled.Fullscreen, contentDescription = null) },
                secondaryLabel = { Text("隱藏控制，底部上滑喚回") },
                label = { Text("全螢幕瀏覽") },
            )
        }
        item {
            MenuButton("翻譯語言與模型", Icons.Filled.Language, onTranslateLanguage)
        }
        item {
            MenuButton("下載管理", Icons.Filled.Download, onDownloads)
        }
        item {
            MenuButton("書籤", Icons.Filled.Bookmark, onBookmarks)
        }
        item {
            MenuButton("歷史紀錄", Icons.Filled.History, onHistory)
        }
        item {
            MenuButton("分享網址", Icons.Filled.Share, onShare)
        }
        item {
            MenuButton("複製網址", Icons.Filled.ContentCopy, onCopy)
        }
        item {
            MenuButton("設定", Icons.Filled.Settings, onSettings)
        }
    }
}

@Composable
private fun MenuButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    secondaryLabel: String? = null,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        icon = { Icon(icon, contentDescription = null) },
        secondaryLabel = secondaryLabel?.let {
            { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    )
}

@Composable
private fun AddressInputDialog(
    visible: Boolean,
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Search, contentDescription = null) },
        title = { Text(title) },
        confirmButton = { AlertDialogDefaults.ConfirmButton(onClick = onConfirm) },
        dismissButton = { AlertDialogDefaults.DismissButton(onClick = onDismiss) },
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                if (value.isEmpty()) {
                    Text(
                        "例如 example.com",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go,
                    ),
                    keyboardActions = KeyboardActions(onGo = { onConfirm() }),
                )
            }
        }
    }
}

@Composable
private fun LinkActionDialog(
    url: String?,
    onDismiss: () -> Unit,
    onOpen: (String) -> Unit,
    onOpenNewTab: (String) -> Unit,
    onBookmark: (String) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
) {
    AlertDialog(
        visible = url != null,
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Link, contentDescription = null) },
        title = { Text("連結選項") },
        text = { Text(url.orEmpty(), maxLines = 3, overflow = TextOverflow.Ellipsis) },
        confirmButton = { AlertDialogDefaults.ConfirmButton(onClick = onDismiss) },
        dismissButton = { AlertDialogDefaults.DismissButton(onClick = onDismiss) },
    ) {
        if (url != null) {
            item { MenuButton("開啟連結", Icons.Filled.Language, onClick = { onOpen(url) }) }
            item { MenuButton("在新分頁開啟", Icons.Filled.Tab, onClick = { onOpenNewTab(url) }) }
            item { MenuButton("加入或移除書籤", Icons.Filled.Bookmark, onClick = { onBookmark(url) }) }
            item { MenuButton("複製連結", Icons.Filled.ContentCopy, onClick = { onCopy(url) }) }
            item { MenuButton("分享連結", Icons.Filled.Share, onClick = { onShare(url) }) }
        }
    }
}

@Composable
private fun ClearConfirmationDialog(
    target: ClearTarget?,
    onDismiss: () -> Unit,
    onConfirm: (ClearTarget) -> Unit,
) {
    val title = when (target) {
        ClearTarget.Bookmarks -> "清除全部書籤？"
        ClearTarget.History -> "清除歷史紀錄？"
        ClearTarget.BrowsingData -> "清除瀏覽資料？"
        null -> ""
    }
    val text = when (target) {
        ClearTarget.Bookmarks -> "所有書籤都會被刪除，無法復原。"
        ClearTarget.History -> "所有歷史紀錄都會被刪除，無法復原。"
        ClearTarget.BrowsingData -> "歷史紀錄、Cookie、快取與網站資料都會被刪除。書籤會保留。"
        null -> ""
    }
    AlertDialog(
        visible = target != null,
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Warning, contentDescription = null) },
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            AlertDialogDefaults.ConfirmButton(onClick = { target?.let(onConfirm) })
        },
        dismissButton = { AlertDialogDefaults.DismissButton(onClick = onDismiss) },
    )
}

@Composable
private fun AboutDialog(visible: Boolean, onDismiss: () -> Unit) {
    AlertDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Info, contentDescription = null) },
        title = { Text("腕上瀏覽器 ${installedVersionName(LocalContext.current)}") },
        text = {
            Text(
                "專為 Wear OS 6 以上設計，使用 Wear Compose Material 3 Expressive，針對圓形螢幕優化。" +
                    "瀏覽引擎為打包進 App 的 Mozilla GeckoView，不依賴手錶系統 WebView。" +
                    "支援分頁與私密分頁、搜尋建議、書籤、歷史、頁內尋找、離線翻譯、追蹤保護、桌面模式、深色網站、下載管理與動態色彩。",
            )
        },
        confirmButton = { AlertDialogDefaults.ConfirmButton(onClick = onDismiss) },
        dismissButton = { AlertDialogDefaults.DismissButton(onClick = onDismiss) },
    )
}

@Composable
private fun PromptDialog(
    prompt: PendingPrompt?,
    draft: String,
    onDraftChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        visible = prompt != null,
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Language, contentDescription = null) },
        title = { Text(prompt?.title?.ifBlank { "網頁訊息" } ?: "網頁訊息") },
        text = { Text(prompt?.message.orEmpty()) },
        confirmButton = { AlertDialogDefaults.ConfirmButton(onClick = onConfirm) },
        dismissButton = { AlertDialogDefaults.DismissButton(onClick = onDismiss) },
    ) {
        if (prompt?.kind == PromptKind.Text) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    BasicTextField(
                        value = draft,
                        onValueChange = onDraftChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { onConfirm() }),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickSiteActionDialog(
    site: QuickSite?,
    canMoveUp: Boolean,
    onDismiss: () -> Unit,
    onMoveUp: (QuickSite) -> Unit,
    onDelete: (QuickSite) -> Unit,
) {
    AlertDialog(
        visible = site != null,
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Language, contentDescription = null) },
        title = { Text(site?.name ?: "快速開啟") },
        text = { Text(site?.url.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        confirmButton = { AlertDialogDefaults.ConfirmButton(onClick = onDismiss) },
        dismissButton = { AlertDialogDefaults.DismissButton(onClick = onDismiss) },
    ) {
        if (site != null) {
            if (canMoveUp) {
                item {
                    MenuButton("上移排序", Icons.Filled.KeyboardArrowUp, onClick = { onMoveUp(site) })
                }
            }
            item {
                MenuButton("刪除快速開啟", Icons.Filled.Delete, onClick = { onDelete(site) })
            }
        }
    }
}

private const val KEY_ADDRESS_INPUT = "address_input"
