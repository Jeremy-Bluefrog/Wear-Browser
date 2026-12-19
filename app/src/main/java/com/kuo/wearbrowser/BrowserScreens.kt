package com.kuo.wearbrowser

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppCard
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CheckboxButton
import androidx.wear.compose.material3.ChildButton
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButton
import androidx.wear.compose.material3.IconToggleButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.ListSubHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.OutlinedCard
import androidx.wear.compose.material3.OutlinedIconButton
import androidx.wear.compose.material3.RadioButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Slider
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TitleCard
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.ScreenLength
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

enum class BrowserScreen {
    Home,
    Browser,
    Tabs,
    Bookmarks,
    History,
    Settings,
    Search,
    Downloads,
    Translate,
}

data class FindState(
    val query: String = "",
    val current: Int = 0,
    // -1 = result not back yet (searching). A fresh FindState(query,
    // active = true) therefore shows "尋找中…" instead of flashing
    // "找不到"; the caller copies the real total (>= 0) in when the
    // finder returns, which clears the searching state by itself.
    val total: Int = -1,
    val active: Boolean = false,
) {
    val searching: Boolean get() = active && total < 0
}

/**
 * Pairs each item with a stable lazy-list key, namespaced by [section]:
 * the same page can appear in several sections of one lazy list (home
 * bookmarks + recent history + quick sites), and bare identity keys
 * would collide across sections and crash the list. Within a section
 * the first occurrence of an identity keeps the bare key; exact
 * duplicates get an occurrence suffix so keys never collide.
 */
private fun <T> withUniqueKeys(
    items: List<T>,
    section: String,
    key: (T) -> String,
): List<Pair<String, T>> {
    val seen = mutableMapOf<String, Int>()
    return items.map { item ->
        val base = "$section\u0000${key(item)}"
        val occurrence = seen[base] ?: 0
        seen[base] = occurrence + 1
        (if (occurrence == 0) base else "$base\u0000#$occurrence") to item
    }
}

/**
 * Saved-page identity for lazy keys: the normalized URL only (see
 * [UrlTools.identityKey]). Deliberately excludes updatedAt/title, so
 * revisiting or renaming a page keeps its key — and with it the lazy
 * item's focus/scroll state — instead of remounting the row.
 */
private fun savedPageKey(page: SavedPage): String =
    UrlTools.identityKey(page.url)

/**
 * Text-zoom draft normalization: clamp to the slider range and snap to
 * a multiple of 10. Stored/restored values can be off-grid (e.g. 73 or
 * 200); without this the stepper computed from the raw draft and could
 * move the wrong way at a bound (65 − 10 clamped up to 70).
 */
private fun normalizeTextZoom(value: Int): Int =
    ((value.coerceIn(70, 150) + 5) / 10) * 10

@Composable
fun HomeScreen(
    settings: BrowserSettings,
    lastPage: SavedPage?,
    bookmarks: List<SavedPage>,
    history: List<SavedPage>,
    onSearch: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenPage: (SavedPage) -> Unit,
    onNavigate: (BrowserScreen) -> Unit,
    onDesktopModeChanged: (Boolean) -> Unit,
    tabCount: Int = 1,
    quickSites: List<QuickSite> = DEFAULT_QUICK_SITES,
    onQuickSiteLongPress: (QuickSite) -> Unit = {},
    onAddQuickSite: () -> Unit = {},
    isOnline: Boolean = true,
    onVoiceSearch: () -> Unit = {},
    onDownloads: () -> Unit = {},
) {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(
                onClick = { onNavigate(BrowserScreen.Settings) },
                buttonSize = EdgeButtonSize.Medium,
                modifier = Modifier.scrollable(
                    listState,
                    orientation = Orientation.Vertical,
                    reverseDirection = true,
                    overscrollEffect = rememberOverscrollEffect(),
                ),
            ) {
                Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("設定")
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            // Crown/bezel scrolling with fling, tuned for round screens.
            rotaryScrollableBehavior = RotaryScrollableDefaults.behavior(listState),
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                // Top actions in the reference layout (Wear Maps screenshot
                // supplied by the user): row 1 is a wide highlighted pill
                // plus a circle, row 2 is two equal wide pills; icon only,
                // no text labels. Height scales with the content width
                // (52-60dp), the circle's diameter equals the row height,
                // so the wide pill ends up roughly twice the circle's
                // width. Inset by the list content padding so the round
                // edge never clips them. Content below is unchanged.
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec),
                ) {
                    val rowHeight = (maxWidth * 0.26f).coerceIn(52.dp, 60.dp)
                    val gap = 8.dp
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(gap),
                        ) {
                            TopPillAction(
                                label = "搜尋",
                                icon = Icons.Filled.Search,
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                height = rowHeight,
                                modifier = Modifier.weight(1f),
                                onClick = onSearch,
                            )
                            TopPillAction(
                                label = "語音搜尋",
                                icon = Icons.Filled.Mic,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                height = rowHeight,
                                modifier = Modifier.width(rowHeight),
                                onClick = onVoiceSearch,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(gap),
                        ) {
                            TopPillAction(
                                label = "歷史紀錄",
                                icon = Icons.Filled.History,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                height = rowHeight,
                                modifier = Modifier.weight(1f),
                                onClick = { onNavigate(BrowserScreen.History) },
                            )
                            TopPillAction(
                                label = "下載紀錄",
                                icon = Icons.Filled.Download,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                height = rowHeight,
                                modifier = Modifier.weight(1f),
                                onClick = onDownloads,
                            )
                        }
                    }
                }
            }

            if (!isOnline) {
                item {
                    // Offline is a state, not an error: tonal secondary
                    // container + cloud-off icon, same language as the
                    // loading/error surfaces (all dynamic colour roles).
                    Card(
                        onClick = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(percent = 50))
                                    .background(MaterialTheme.colorScheme.secondary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.CloudOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "目前離線",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    "連線恢復後會自動重試",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }

            if (lastPage != null) {
                item {
                    ListSubHeader(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(
                                ListHeaderDefaults.minimumTopListContentPadding,
                                ListHeaderDefaults.minimumBottomListContentPadding,
                            ),
                        transformation = SurfaceTransformation(transformationSpec),
                        icon = { Icon(Icons.Filled.History, contentDescription = null) },
                        label = { Text("繼續瀏覽") },
                    )
                }
                item {
                    AppCard(
                        onClick = { onOpenPage(lastPage) },
                        appName = { Text(hostLabel(lastPage.url), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        title = {
                            Text(
                                lastPage.title.ifBlank { hostLabel(lastPage.url) },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        time = { Text(relativeTime(lastPage.updatedAt)) },
                        appImage = {
                            Icon(
                                Icons.Filled.Language,
                                contentDescription = null,
                                modifier = Modifier.size(CardDefaults.AppImageSize),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                    ) {
                        Text(lastPage.url, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = { onNavigate(BrowserScreen.Tabs) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Tab, contentDescription = null) },
                    secondaryLabel = { Text("點一下切換 · 最多 $MAX_TABS 個") },
                    label = { Text("分頁（$tabCount）") },
                )
            }

            item {
                ListSubHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ListHeaderDefaults.minimumTopListContentPadding,
                            ListHeaderDefaults.minimumBottomListContentPadding,
                        ),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Language, contentDescription = null) },
                    label = { Text("快速開啟") },
                )
            }

            items(
                withUniqueKeys(quickSites.withIndex().toList(), "home-quick") {
                    UrlTools.identityKey(it.value.url)
                },
                key = { it.first },
            ) { (_, indexed) ->
                val index = indexed.index
                val site = indexed.value
                TitleCard(
                    onClick = { onOpenUrl(site.url) },
                    onLongClick = { onQuickSiteLongPress(site) },
                    title = {
                        Icon(
                            Icons.Filled.Language,
                            contentDescription = null,
                            tint = when (index % 3) {
                                0 -> MaterialTheme.colorScheme.primary
                                1 -> MaterialTheme.colorScheme.secondary
                                else -> MaterialTheme.colorScheme.tertiary
                            },
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(site.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    subtitle = { Text(hostLabel(site.url), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    // No repeated hint text: long-press actions are in the
                    // dialog, keeping each card short on the round list.
                }
            }

            if (quickSites.size < MAX_QUICK_SITES) {
                item {
                    CompactButton(
                        onClick = onAddQuickSite,
                        modifier = Modifier
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = ButtonDefaults.outlinedButtonColors(),
                        icon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text("新增快速開啟") },
                    )
                }
            }

            if (bookmarks.isNotEmpty()) {
                item {
                    ListSubHeader(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(
                                ListHeaderDefaults.minimumTopListContentPadding,
                                ListHeaderDefaults.minimumBottomListContentPadding,
                            ),
                        transformation = SurfaceTransformation(transformationSpec),
                        icon = { Icon(Icons.Filled.Bookmark, contentDescription = null) },
                        label = { Text("我的書籤") },
                    )
                }
                items(
                    withUniqueKeys(bookmarks.take(3), "home-bookmarks", ::savedPageKey),
                    key = { it.first },
                ) { (_, page) ->
                    PageCard(
                        page = page,
                        compact = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        onOpen = { onOpenPage(page) },
                    )
                }
            }

            val recentHistory = history.filterNot { it.url == lastPage?.url }
            if (recentHistory.isNotEmpty()) {
                item {
                    ListSubHeader(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(
                                ListHeaderDefaults.minimumTopListContentPadding,
                                ListHeaderDefaults.minimumBottomListContentPadding,
                            ),
                        transformation = SurfaceTransformation(transformationSpec),
                        icon = { Icon(Icons.Filled.History, contentDescription = null) },
                        label = { Text("最近瀏覽") },
                    )
                }
                items(
                    withUniqueKeys(recentHistory.take(3), "home-recent", ::savedPageKey),
                    key = { it.first },
                ) { (_, page) ->
                    PageCard(
                        page = page,
                        compact = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        onOpen = { onOpenPage(page) },
                    )
                }
            }

        }
    }
}

/**
 * Icon-only pill (or circle, when the caller fixes the width to the
 * height) for the home top actions. The visible label is gone, so the
 * accessibility label is carried in semantics.
 */
@Composable
private fun TopPillAction(
    label: String,
    icon: ImageVector,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    height: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(percent = 50))
            .background(containerColor)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = label
            }
            .clickable(onClick = onClick),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
fun LibraryScreen(
    title: String,
    emptyTitle: String,
    emptyText: String,
    pages: List<SavedPage>,
    onOpenPage: (SavedPage) -> Unit,
    onDeletePage: (SavedPage) -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    // Both the trash icon and long-press ask first, so a stray tap or
    // long press on the round screen cannot silently drop a bookmark /
    // history entry.
    // Snapshot kept separate from visibility: dismissing/confirming only
    // flips showDeleteDialog, so the exit animation still shows the
    // entry's name instead of blanking the dialog text.
    var pageToDelete by remember { mutableStateOf<SavedPage?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deleteStaleNotice by remember { mutableStateOf(false) }
    // Re-validate the snapshot against the current list by full
    // equality (title + url + updatedAt): if the entry changed in any
    // field or vanished while the dialog is open, cancel instead of
    // deleting whatever the stale snapshot points at.
    LaunchedEffect(pages, pageToDelete, showDeleteDialog) {
        val snapshot = pageToDelete
        if (showDeleteDialog && snapshot != null && pages.none { it == snapshot }) {
            showDeleteDialog = false
            deleteStaleNotice = true
        }
    }

    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(
                onClick = onBack,
                buttonSize = EdgeButtonSize.Medium,
                modifier = Modifier.scrollable(
                    listState,
                    orientation = Orientation.Vertical,
                    reverseDirection = true,
                    overscrollEffect = rememberOverscrollEffect(),
                ),
            ) {
                Icon(Icons.Filled.Home, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("首頁")
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            // Crown/bezel scrolling with fling, tuned for round screens.
            rotaryScrollableBehavior = RotaryScrollableDefaults.behavior(listState),
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ListHeaderDefaults.minimumTopListContentPadding,
                            ListHeaderDefaults.minimumBottomListContentPadding,
                        ),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (pages.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${pages.size}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (pages.isEmpty()) {
                item {
                    OutlinedCard(
                        onClick = onBack,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                Icons.Filled.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(emptyTitle, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                            Text(
                                emptyText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                items(
                    withUniqueKeys(pages, "library:$title", ::savedPageKey),
                    key = { it.first },
                ) { (_, page) ->
                    PageCard(
                        page = page,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        onOpen = { onOpenPage(page) },
                        // Trash icon goes through the same confirmation
                        // dialog as long-press, never deletes directly.
                        onDelete = { pageToDelete = page; showDeleteDialog = true },
                        onLongClick = { pageToDelete = page; showDeleteDialog = true },
                    )
                }
                item {
                    CompactButton(
                        onClick = onClear,
                        modifier = Modifier
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = ButtonDefaults.outlinedButtonColors(),
                        icon = { Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = { Text("全部清除") },
                    )
                }
            }
        }
    }
    androidx.wear.compose.material3.AlertDialog(
        visible = showDeleteDialog,
        onDismissRequest = { showDeleteDialog = false },
        icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
        title = { Text("刪除這筆${title}？") },
        text = {
            Text(
                pageToDelete?.let { page ->
                    "「${page.title.ifBlank { hostLabel(page.url) }}」將從${title}中移除。"
                }.orEmpty(),
            )
        },
        confirmButton = {
            androidx.wear.compose.material3.AlertDialogDefaults.ConfirmButton(
                onClick = {
                    val snapshot = pageToDelete
                    // Hide first so the list update below cannot trip
                    // the stale check; snapshot stays for exit text.
                    showDeleteDialog = false
                    // Delete only a fully equal current entry; no
                    // match means it changed meanwhile.
                    val current = snapshot?.let { snap ->
                        pages.firstOrNull { it == snap }
                    }
                    if (current != null) {
                        onDeletePage(current)
                    } else if (snapshot != null) {
                        deleteStaleNotice = true
                    }
                },
            )
        },
        dismissButton = {
            androidx.wear.compose.material3.AlertDialogDefaults.DismissButton(
                onClick = { showDeleteDialog = false },
            )
        },
    )
    androidx.wear.compose.material3.AlertDialog(
        visible = deleteStaleNotice,
        onDismissRequest = { deleteStaleNotice = false },
        icon = { Icon(Icons.Filled.Warning, contentDescription = null) },
        title = { Text("資料已變更") },
        text = { Text("這筆${title}已變更或不存在，已取消刪除，請重新確認。") },
        // Notice only: a single confirm button, no dismiss twin.
        confirmButton = {
            androidx.wear.compose.material3.AlertDialogDefaults.ConfirmButton(
                onClick = { deleteStaleNotice = false },
            )
        },
    )
}

@Composable
private fun PageCard(
    page: SavedPage,
    modifier: Modifier,
    transformation: SurfaceTransformation,
    onOpen: () -> Unit,
    onDelete: (() -> Unit)? = null,
    // Long press defaults to the delete action; LibraryScreen passes a
    // confirmation-dialog action for both, so neither deletes silently.
    onLongClick: (() -> Unit)? = onDelete,
    // Compact rows (home sections, search suggestions): one title line
    // and no URL row, so several fit the round list without scrolling.
    compact: Boolean = false,
) {
    TitleCard(
        onClick = onOpen,
        onLongClick = onLongClick,
        title = {
            Text(
                page.title.ifBlank { hostLabel(page.url) },
                maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        subtitle = { Text(hostLabel(page.url), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        time = { Text(relativeTime(page.updatedAt)) },
        modifier = modifier,
        transformation = transformation,
    ) {
        if (!compact) Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                page.url,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onDelete != null) {
                IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "刪除",
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    transformationSpec: androidx.wear.compose.material3.lazy.TransformationSpec,
    scope: androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope,
) {
    with(scope) {
        ListSubHeader(
            modifier = Modifier
                .fillMaxWidth()
                .transformedHeight(this, transformationSpec)
                .minimumVerticalContentPadding(
                    ListHeaderDefaults.minimumTopListContentPadding,
                    ListHeaderDefaults.minimumBottomListContentPadding,
                ),
            transformation = SurfaceTransformation(transformationSpec),
            icon = { Icon(icon, contentDescription = null) },
            label = { Text(title) },
        )
    }
}

@Composable
fun SettingsScreen(
    settings: BrowserSettings,
    onSettingsChanged: (BrowserSettings) -> Unit,
    onClearData: () -> Unit,
    onDownloads: () -> Unit = {},
    onTranslateLanguage: () -> Unit = {},
    batteryLevel: Int = -1,
    powerSaving: Boolean = false,
    onSyncBookmarks: () -> Unit = {},
    updateStatus: String? = null,
    updateInProgress: Boolean = false,
    updateProgress: Float? = null,
    onEditUpdateUrl: () -> Unit = {},
    onCheckUpdate: () -> Unit = {},
    onImportApk: () -> Unit = {},
    onAbout: () -> Unit,
    onBack: () -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    // PackageManager lookup is not free; the installed version cannot
    // change while this screen is composed, so cache it once.
    val context = LocalContext.current
    val versionName = remember(context) { installedVersionName(context) }
    // Text-zoom slider edits a local draft while dragging; committing on
    // every step would rewrite settings (and re-apply zoom) per tick.
    // The Wear Slider has no onValueChangeFinished, so the draft is
    // committed after a short pause, and on leaving the screen.
    var textZoomDraft by remember {
        mutableStateOf(normalizeTextZoom(settings.textZoom))
    }
    // Last value this screen itself committed. When settings echoes it
    // back, the sync effect must not overwrite a newer drag that started
    // in the meantime; only genuinely external changes sync the draft.
    val lastCommittedTextZoom = remember { mutableStateOf<Int?>(null) }
    val latestSettings by rememberUpdatedState(settings)
    val latestOnSettingsChanged by rememberUpdatedState(onSettingsChanged)
    val latestTextZoomDraft by rememberUpdatedState(textZoomDraft)
    // External changes (restore, …) sync into the draft, unless the new
    // settings value is just the echo of our own commit above.
    LaunchedEffect(settings.textZoom) {
        val external = normalizeTextZoom(settings.textZoom)
        if (settings.textZoom != lastCommittedTextZoom.value &&
            external != lastCommittedTextZoom.value &&
            textZoomDraft != external
        ) {
            textZoomDraft = external
        }
    }
    LaunchedEffect(textZoomDraft) {
        if (textZoomDraft != latestSettings.textZoom) {
            delay(400)
            lastCommittedTextZoom.value = textZoomDraft
            latestOnSettingsChanged(latestSettings.copy(textZoom = textZoomDraft))
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (latestTextZoomDraft != latestSettings.textZoom) {
                latestOnSettingsChanged(
                    latestSettings.copy(textZoom = latestTextZoomDraft),
                )
            }
        }
    }

    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(
                onClick = onBack,
                buttonSize = EdgeButtonSize.Medium,
                modifier = Modifier.scrollable(
                    listState,
                    orientation = Orientation.Vertical,
                    reverseDirection = true,
                    overscrollEffect = rememberOverscrollEffect(),
                ),
            ) {
                Text("完成")
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            // Crown/bezel scrolling with fling, tuned for round screens.
            rotaryScrollableBehavior = RotaryScrollableDefaults.behavior(listState),
            contentPadding = contentPadding,
            // Search-engine radios are individual lazy items now, so the
            // selectable-group semantics live on the list itself (same
            // approach as the translate language list).
            modifier = Modifier.fillMaxSize().selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ListHeaderDefaults.minimumTopListContentPadding,
                            ListHeaderDefaults.minimumBottomListContentPadding,
                        ),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("設定", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            item {
                ListSubHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ListHeaderDefaults.minimumTopListContentPadding,
                            ListHeaderDefaults.minimumBottomListContentPadding,
                        ),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Palette, contentDescription = null) },
                    label = { Text("外觀") },
                )
            }
            item {
                SwitchButton(
                    checked = settings.dynamicColor,
                    onCheckedChange = { onSettingsChanged(settings.copy(dynamicColor = it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Palette, contentDescription = null) },
                    secondaryLabel = {
                        // Report whether the system palette was actually
                        // read, so "dynamic colour on but brand colours"
                        // is diagnosable on-device.
                        val dynamicAvailable = remember(context) {
                            isSystemDynamicColorAvailable(context)
                        }
                        Text(
                            when {
                                !settings.dynamicColor -> "使用品牌藍綠色"
                                dynamicAvailable -> "跟隨錶面顏色（已取得系統色票）"
                                else -> "跟隨錶面顏色（系統色票不可用，暫用品牌色）"
                            },
                        )
                    },
                    label = { Text("動態色彩") },
                )
            }
            item {
                // Live preview of the active scheme: primary / secondary /
                // tertiary tonal pairs, updating as the toggle flips.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    listOf(
                        MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary,
                        MaterialTheme.colorScheme.secondaryContainer to
                            MaterialTheme.colorScheme.onSecondaryContainer,
                        MaterialTheme.colorScheme.tertiaryContainer to
                            MaterialTheme.colorScheme.onTertiaryContainer,
                    ).forEach { (container, content) ->
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(percent = 50))
                                .background(container),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Language,
                                contentDescription = null,
                                tint = content,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.TextFields,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text("文字大小", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "$textZoomDraft%",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                // Stepper commits immediately, unlike
                                // dragging; at the bound next == draft,
                                // so skip the redundant settings write.
                                val next = normalizeTextZoom(
                                    normalizeTextZoom(textZoomDraft) - 10,
                                )
                                if (next != textZoomDraft) {
                                    textZoomDraft = next
                                    lastCommittedTextZoom.value = next
                                    onSettingsChanged(settings.copy(textZoom = next))
                                }
                            },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "縮小文字")
                        }
                        IconButton(
                            onClick = {
                                val next = normalizeTextZoom(
                                    normalizeTextZoom(textZoomDraft) + 10,
                                )
                                if (next != textZoomDraft) {
                                    textZoomDraft = next
                                    lastCommittedTextZoom.value = next
                                    onSettingsChanged(settings.copy(textZoom = next))
                                }
                            },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "放大文字")
                        }
                    }
                    Slider(
                        value = textZoomDraft,
                        onValueChange = { textZoomDraft = normalizeTextZoom(it) },
                        valueProgression = 70..150 step 10,
                        segmented = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentDescription = "文字大小" },
                    )
                }
            }

            item {
                ListSubHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ListHeaderDefaults.minimumTopListContentPadding,
                            ListHeaderDefaults.minimumBottomListContentPadding,
                        ),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    label = { Text("搜尋引擎") },
                )
            }
            // One lazy item per engine (keyed by the engine), like the
            // translate language list, so the scroll transformation is
            // applied per row instead of to one tall Column item.
            items(SearchEngine.entries.toList(), key = { it }) { engine ->
                RadioButton(
                    selected = settings.searchEngine == engine,
                    onSelect = { onSettingsChanged(settings.copy(searchEngine = engine)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ButtonDefaults.minimumVerticalListContentPadding,
                        ),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    secondaryLabel = { Text(engine.description) },
                    label = { Text(engine.label) },
                )
            }

            item {
                ListSubHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ListHeaderDefaults.minimumTopListContentPadding,
                            ListHeaderDefaults.minimumBottomListContentPadding,
                        ),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Language, contentDescription = null) },
                    label = { Text("瀏覽") },
                )
            }
            item {
                SwitchButton(
                    checked = settings.javaScriptEnabled,
                    onCheckedChange = { onSettingsChanged(settings.copy(javaScriptEnabled = it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Code, contentDescription = null) },
                    secondaryLabel = { Text("多數網站需要開啟") },
                    label = { Text("JavaScript") },
                )
            }
            item {
                SwitchButton(
                    checked = settings.desktopMode,
                    onCheckedChange = { onSettingsChanged(settings.copy(desktopMode = it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.DesktopWindows, contentDescription = null) },
                    secondaryLabel = { Text("要求桌面版網站") },
                    label = { Text("桌面模式") },
                )
            }
            item {
                SwitchButton(
                    checked = settings.fullscreenBrowsing,
                    onCheckedChange = { onSettingsChanged(settings.copy(fullscreenBrowsing = it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Fullscreen, contentDescription = null) },
                    secondaryLabel = { Text("隱藏所有控制，網頁佔滿螢幕；底部上滑或返回鍵喚回") },
                    label = { Text("全螢幕瀏覽") },
                )
            }
            item {
                SwitchButton(
                    checked = settings.loadImages,
                    onCheckedChange = { onSettingsChanged(settings.copy(loadImages = it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Image, contentDescription = null) },
                    secondaryLabel = { Text("關閉可節省流量，重新整理生效") },
                    label = { Text("載入圖片") },
                )
            }
            item {
                SwitchButton(
                    checked = settings.darkWebsites,
                    onCheckedChange = { onSettingsChanged(settings.copy(darkWebsites = it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.DarkMode, contentDescription = null) },
                    secondaryLabel = { Text("要求網站使用深色配色") },
                    label = { Text("深色網站") },
                )
            }
            item {
                SwitchButton(
                    checked = settings.trackingProtection,
                    onCheckedChange = { onSettingsChanged(settings.copy(trackingProtection = it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Shield, contentDescription = null) },
                    secondaryLabel = { Text("阻擋追蹤器與跨站 Cookie") },
                    label = { Text("追蹤保護") },
                )
            }
            item {
                SwitchButton(
                    checked = settings.httpsOnly,
                    onCheckedChange = { onSettingsChanged(settings.copy(httpsOnly = it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                    secondaryLabel = { Text("只允許安全連線，重新整理生效") },
                    label = { Text("只用 HTTPS") },
                )
            }
            item {
                SwitchButton(
                    checked = settings.saveHistory,
                    onCheckedChange = { onSettingsChanged(settings.copy(saveHistory = it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.History, contentDescription = null) },
                    secondaryLabel = { Text("只保存在這支手錶") },
                    label = { Text("儲存歷史紀錄") },
                )
            }
            item {
                CheckboxButton(
                    checked = settings.autoplayMedia,
                    onCheckedChange = { onSettingsChanged(settings.copy(autoplayMedia = it)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.PlayCircle, contentDescription = null) },
                    secondaryLabel = { Text("允許影音自動播放") },
                    label = { Text("媒體自動播放") },
                )
            }

            item {
                ChildButton(
                    onClick = onTranslateLanguage,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Translate, contentDescription = null) },
                    secondaryLabel = {
                        Text("目前：${translateLanguageLabel(settings.translateTargetLanguage)}，離線翻譯")
                    },
                    label = { Text("翻譯目標語言") },
                )
            }
            item {
                ChildButton(
                    onClick = onDownloads,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Download, contentDescription = null) },
                    secondaryLabel = { Text("查看、開啟或刪除已下載檔案") },
                    label = { Text("下載管理") },
                )
            }

            item {
                SettingsSectionHeader("省電模式", Icons.Filled.BatterySaver, transformationSpec, this)
            }
            item {
                SwitchButton(
                    checked = settings.powerSaverManual,
                    onCheckedChange = { onSettingsChanged(settings.copy(powerSaverManual = it)) },
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.BatterySaver, contentDescription = null) },
                    secondaryLabel = {
                        Text(
                            when {
                                powerSaving && settings.powerSaverManual -> "已開啟（手動）· 停圖片/自動播放、減少動畫"
                                powerSaving -> "已自動開啟（電量 ${batteryLevel}%）"
                                batteryLevel >= 0 -> "目前電量 ${batteryLevel}%"
                                else -> "停圖片/自動播放、減少動畫、停預熱"
                            },
                        )
                    },
                    label = { Text("省電模式") },
                )
            }
            item {
                SwitchButton(
                    checked = settings.powerSaverAuto,
                    onCheckedChange = { onSettingsChanged(settings.copy(powerSaverAuto = it)) },
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    secondaryLabel = { Text("電量低於 20% 自動開啟，充電或恢復後解除") },
                    label = { Text("低電量自動省電") },
                )
            }
            item {
                SettingsSectionHeader("手機連動", Icons.Filled.PhoneAndroid, transformationSpec, this)
            }
            item {
                Button(
                    onClick = onSyncBookmarks,
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Sync, contentDescription = null) },
                    secondaryLabel = { Text("手機分享連結到手錶開啟，書籤雙向同步") },
                    label = { Text("同步書籤到手機") },
                )
            }
            item {
                SettingsSectionHeader("更新", Icons.Filled.SystemUpdate, transformationSpec, this)
            }
            item {
                Button(
                    onClick = onEditUpdateUrl,
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Link, contentDescription = null) },
                    secondaryLabel = {
                        Text(
                            settings.updateInfoUrl.ifBlank { "尚未設定（JSON：versionCode/versionName/apkUrl）" },
                            maxLines = 1,
                        )
                    },
                    label = { Text("更新資訊網址") },
                )
            }
            item {
                Button(
                    onClick = onCheckUpdate,
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.SystemUpdate, contentDescription = null) },
                    secondaryLabel = { Text(updateStatus ?: "目前版本 $versionName") },
                    label = { Text("檢查更新") },
                )
            }
            if (updateInProgress) {
                item {
                    // Real download fraction when the server sent a
                    // length; indeterminate wave otherwise (no fake %).
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .clip(MaterialTheme.shapes.large)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        WavyLinearProgress(
                            progress = updateProgress,
                            reduceMotion = powerSaving,
                        )
                        if (updateProgress != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${(updateProgress.coerceIn(0f, 1f) * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item {
                Button(
                    onClick = onImportApk,
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Download, contentDescription = null) },
                    secondaryLabel = { Text("選擇本機 APK 檔案安裝") },
                    label = { Text("匯入 APK 安裝") },
                )
            }
            item {
                ListSubHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ListHeaderDefaults.minimumTopListContentPadding,
                            ListHeaderDefaults.minimumBottomListContentPadding,
                        ),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                    label = { Text("隱私") },
                )
            }
            item {
                Button(
                    onClick = onClearData,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                    secondaryLabel = { Text("歷史、Cookie 與快取") },
                    label = { Text("清除瀏覽資料") },
                )
            }
            item {
                ChildButton(
                    onClick = onAbout,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Info, contentDescription = null) },
                    secondaryLabel = { Text("Wear OS 6+ · Material 3") },
                    label = { Text("關於腕上瀏覽器") },
                )
            }
        }
    }
}

@Composable
fun TabsScreen(
    tabs: List<BrowserTab>,
    activeTabId: Long,
    onOpenTab: (BrowserTab) -> Unit,
    onCloseTab: (BrowserTab) -> Unit,
    onNewTab: () -> Unit,
    onBack: () -> Unit,
    onNewPrivateTab: () -> Unit = {},
) {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(
                onClick = onNewTab,
                buttonSize = EdgeButtonSize.Medium,
                modifier = Modifier.scrollable(
                    listState,
                    orientation = Orientation.Vertical,
                    reverseDirection = true,
                    overscrollEffect = rememberOverscrollEffect(),
                ),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("新分頁")
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            rotaryScrollableBehavior = RotaryScrollableDefaults.behavior(listState),
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ListHeaderDefaults.minimumTopListContentPadding,
                            ListHeaderDefaults.minimumBottomListContentPadding,
                        ),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Icon(
                        Icons.Filled.Tab,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "分頁 ${tabs.size}/$MAX_TABS",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            items(
                withUniqueKeys(tabs, "tabs") { it.id.toString() },
                key = { it.first },
            ) { (_, tab) ->
                val isActive = tab.id == activeTabId
                TitleCard(
                    onClick = { onOpenTab(tab) },
                    onLongClick = { onCloseTab(tab) },
                    title = {
                        Text(
                            tab.title.ifBlank { hostLabel(tab.url) },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    subtitle = {
                        Text(
                            when {
                                tab.isPrivate && isActive -> "私密分頁 · 目前 · ${hostLabel(tab.url)}"
                                tab.isPrivate -> "私密分頁 · ${hostLabel(tab.url)}"
                                isActive -> "目前分頁 · ${hostLabel(tab.url)}"
                                else -> hostLabel(tab.url)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = if (isActive) {
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    } else {
                        CardDefaults.cardColors()
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            tab.url,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                            // On the highlighted active card the variant
                            // color is too faint; match the container pair.
                            color = if (isActive) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        IconButton(onClick = { onCloseTab(tab) }, modifier = Modifier.size(44.dp)) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "關閉分頁",
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            item {
                CompactButton(
                    onClick = onNewPrivateTab,
                    modifier = Modifier
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = ButtonDefaults.outlinedButtonColors(),
                    icon = { Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text("新增私密分頁") },
                )
            }
            item {
                CompactButton(
                    onClick = onBack,
                    modifier = Modifier
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = ButtonDefaults.outlinedButtonColors(),
                    icon = { Icon(Icons.Filled.Home, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text("回首頁") },
                )
            }
        }
    }
}

/**
 * Compatibility overload keeping the old [progress]: Int signature so
 * existing callers keep compiling unchanged. Prefer the
 * progressProvider overload: reading progress in the caller and passing
 * an Int recomposes the caller (and recreates its lambdas) on every
 * tick, while progressProvider = { progress } defers the read to the
 * arc. Switching the call site is a one-line change.
 */
@Composable
fun BrowserWebScreen(
    currentUrl: String,
    currentTitle: String,
    progress: Int,
    isLoading: Boolean,
    canGoBack: Boolean,
    isBookmarked: Boolean,
    errorMessage: String?,
    session: GeckoSession?,
    engineStarting: Boolean,
    tabCount: Int,
    findState: FindState,
    isPrivate: Boolean = false,
    isOnline: Boolean = true,
    translationMessage: String? = null,
    isTranslated: Boolean = false,
    translateChipLabel: String? = null,
    onTranslateClick: () -> Unit = {},
    onRestoreTranslation: () -> Unit = {},
    onAddressClick: () -> Unit,
    onBack: () -> Unit,
    onTabs: () -> Unit,
    onReloadOrStop: () -> Unit,
    onHome: () -> Unit,
    onToggleBookmark: () -> Unit,
    onMenu: () -> Unit,
    onFindPrevious: () -> Unit,
    onFindNext: () -> Unit,
    onFindClose: () -> Unit,
    fullscreen: Boolean = false,
    onShowControls: () -> Unit = {},
    reduceMotion: Boolean = false,
) {
    // Stable provider reading the latest value, so this wrapper's own
    // recomposition on each tick does not hand the screen a new lambda.
    val latestProgress = rememberUpdatedState(progress)
    val progressProvider = remember { { latestProgress.value } }
    BrowserWebScreen(
        currentUrl = currentUrl,
        currentTitle = currentTitle,
        progressProvider = progressProvider,
        isLoading = isLoading,
        canGoBack = canGoBack,
        isBookmarked = isBookmarked,
        errorMessage = errorMessage,
        session = session,
        engineStarting = engineStarting,
        tabCount = tabCount,
        findState = findState,
        isPrivate = isPrivate,
        isOnline = isOnline,
        translationMessage = translationMessage,
        isTranslated = isTranslated,
        translateChipLabel = translateChipLabel,
        onTranslateClick = onTranslateClick,
        onRestoreTranslation = onRestoreTranslation,
        onAddressClick = onAddressClick,
        onBack = onBack,
        onTabs = onTabs,
        onReloadOrStop = onReloadOrStop,
        onHome = onHome,
        onToggleBookmark = onToggleBookmark,
        onMenu = onMenu,
        onFindPrevious = onFindPrevious,
        onFindNext = onFindNext,
        onFindClose = onFindClose,
        fullscreen = fullscreen,
        onShowControls = onShowControls,
        reduceMotion = reduceMotion,
    )
}

@Composable
fun BrowserWebScreen(
    currentUrl: String,
    currentTitle: String,
    // Deferred read: the caller passes { progress } without reading the
    // state during composition, so progress ticks only recompose the
    // small arc composable that invokes this, not the whole screen.
    progressProvider: () -> Int,
    isLoading: Boolean,
    canGoBack: Boolean,
    isBookmarked: Boolean,
    errorMessage: String?,
    session: GeckoSession?,
    engineStarting: Boolean,
    tabCount: Int,
    findState: FindState,
    isPrivate: Boolean = false,
    isOnline: Boolean = true,
    translationMessage: String? = null,
    isTranslated: Boolean = false,
    translateChipLabel: String? = null,
    onTranslateClick: () -> Unit = {},
    onRestoreTranslation: () -> Unit = {},
    onAddressClick: () -> Unit,
    onBack: () -> Unit,
    onTabs: () -> Unit,
    onReloadOrStop: () -> Unit,
    onHome: () -> Unit,
    onToggleBookmark: () -> Unit,
    onMenu: () -> Unit,
    onFindPrevious: () -> Unit,
    onFindNext: () -> Unit,
    onFindClose: () -> Unit,
    fullscreen: Boolean = false,
    onShowControls: () -> Unit = {},
    reduceMotion: Boolean = false,
) {
    // Find-result timeout, handled in the UI layer so the caller/API
    // stays unchanged: if the finder never reports back (total stays
    // -1), stop showing "尋找中…" after 5s and fall back to "找不到"
    // with prev/next re-enabled as a retry. Keyed by active/query/
    // total, so a new search — or the result finally landing — resets
    // the flag and the timer.
    var findTimedOut by remember(
        findState.active,
        findState.query,
        findState.total,
    ) { mutableStateOf(false) }
    LaunchedEffect(findState.active, findState.query, findState.total) {
        if (findState.searching) {
            delay(5_000)
            findTimedOut = true
        }
    }
    // Round-screen layout: every bar is inset by a fraction of the width so
    // it sits inside the circle's chord instead of being clipped by the
    // curved edge, on both small (~192dp) and large (~213dp+) watches.
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .then(
                if (fullscreen) {
                    Modifier.edgeRecallGesture(onShowControls)
                } else {
                    Modifier
                },
            ),
    ) {
        val sideInset = (maxWidth * 0.13f).coerceAtLeast(22.dp)
        val bottomInset = (maxWidth * 0.10f).coerceAtLeast(16.dp)
        // Five controls follow the bottom arc (ends higher, centre lowest)
        // instead of a straight capsule: a straight row wide enough for
        // 44dp targets spills outside the circle's chord at that height.
        val controlSize = (maxWidth * 0.21f).coerceIn(40.dp, 48.dp)
        val reloadSize = 44.dp
        val screenWidth = maxWidth
        val rotaryFocus = remember { FocusRequester() }

        Column(modifier = Modifier.fillMaxSize()) {
          if (!fullscreen) {
            Spacer(Modifier.height(26.dp))

            // Address pill, centred and clear of the curved top edge.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = sideInset)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .semantics {
                        role = Role.Button
                        contentDescription =
                            "目前網站 ${hostLabel(currentUrl)}，點一下搜尋或輸入網址"
                    }
                    .clickable(onClick = onAddressClick)
                    .heightIn(min = 52.dp)
                    .padding(start = 14.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isLoading || engineStarting) {
                    MiniLoadingRing(
                        progressProvider = progressProvider,
                        isLoading = isLoading,
                        engineStarting = engineStarting,
                        reduceMotion = reduceMotion,
                    )
                } else {
                    Icon(
                        if (currentUrl.startsWith("https://")) Icons.Filled.Lock else Icons.Filled.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(7.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            engineStarting -> "引擎啟動中…"
                            !isOnline -> "離線 · ${hostLabel(currentUrl)}"
                            isPrivate -> "私密 · ${hostLabel(currentUrl)}"
                            else -> hostLabel(currentUrl)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (currentTitle.isNotBlank() && currentTitle != hostLabel(currentUrl)) {
                        Text(
                            currentTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = onReloadOrStop, modifier = Modifier.size(reloadSize)) {
                    Icon(
                        if (isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                        contentDescription = if (isLoading) "停止載入" else "重新整理",
                        modifier = Modifier.size(21.dp),
                    )
                }
            }

            Spacer(Modifier.height(5.dp))
          }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = if (fullscreen) 0.dp else 2.dp)
                    .clip(RoundedCornerShape(if (fullscreen) 0.dp else 24.dp))
                    // Dynamic background behind the page canvas instead of
                    // a fixed white flash while Gecko paints.
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                if (session != null) {
                    key(session) {
                        AndroidView(
                            factory = { context ->
                                GeckoView(context).apply {
                                    setSession(session)
                                }
                            },
                            update = { view ->
                                if (view.session !== session) view.setSession(session)
                            },
                            onRelease = { view ->
                                // Detach without closing: the tab keeps its
                                // session (and page state) while other
                                // screens are shown.
                                view.releaseSession()
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                // Crown/bezel scrolls the page through
                                // Gecko's PanZoomController. The factor
                                // keeps high-resolution crowns from
                                // crawling while staying precise.
                                .onRotaryScrollEvent { event ->
                                    val delta = rotaryScrollDelta(event.verticalScrollPixels)
                                    if (delta != 0f) {
                                        session.panZoomController.scrollBy(
                                            ScreenLength.zero(),
                                            ScreenLength.fromPixels(delta.toDouble()),
                                        )
                                    }
                                    true
                                }
                                .focusRequester(rotaryFocus)
                                .requestFocusOnHierarchyActive(),
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        EngineStartingContent(reduceMotion = reduceMotion)
                    }
                }

                Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                    ErrorCard(
                        errorMessage = errorMessage,
                        visible = errorMessage != null && !isLoading,
                        onClick = onReloadOrStop,
                    )
                }
            }

            // Hidden while the find bar is up: address pill + translate
            // chip/message + two-row find bar exceeds a 192dp round
            // screen and clips the find buttons at the bottom.
            if (!fullscreen && !findState.active && translationMessage == null &&
                (isTranslated || translateChipLabel != null)
            ) {
                // One-tap translate / restore without opening the menu.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = bottomInset, vertical = 4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .clickable(
                            onClick = if (isTranslated) onRestoreTranslation else onTranslateClick,
                        )
                        .semantics {
                            role = Role.Button
                            contentDescription = if (isTranslated) {
                                "已翻譯，點一下還原原文"
                            } else {
                                translateChipLabel.orEmpty()
                            }
                        }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        Icons.Filled.Translate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        if (isTranslated) "已翻譯 · 點一下還原原文" else translateChipLabel.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (!fullscreen && !findState.active && translationMessage != null) {
                LoadingStatusBanner(
                    message = translationMessage,
                    reduceMotion = reduceMotion,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = bottomInset, vertical = 4.dp),
                )
            }

            if (!fullscreen && findState.active) {
                // Find-in-page bar, inset like the control capsule. Two
                // rows: a single row left the query/count column only a
                // few dp on a 192dp watch (three 42dp buttons plus
                // insets/padding), squeezing the text to invisibility.
                // Row 1 gives the query the full inner width (~130dp at
                // 192dp) with the count at its end; row 2 holds buttons.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = bottomInset, vertical = 6.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            findState.query,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                findState.searching && !findTimedOut ->
                                    "尋找中…"
                                findState.total > 0 ->
                                    // Clamp: a stale/racing callback can
                                    // report current outside 1..total.
                                    "${findState.current.coerceIn(1, findState.total)}" +
                                        "/${findState.total}"
                                else -> "找不到"
                            },
                            // Announce the result count when it lands.
                            modifier = Modifier.semantics {
                                liveRegion = LiveRegionMode.Polite
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "頁內尋找",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(
                            onClick = onFindPrevious,
                            // Nothing to step to while searching / no
                            // hits; after a timeout re-enable as retry.
                            enabled = findState.total > 0 || findTimedOut,
                            modifier = Modifier.size(42.dp),
                        ) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "上一筆", modifier = Modifier.size(24.dp))
                        }
                        IconButton(
                            onClick = onFindNext,
                            enabled = findState.total > 0 || findTimedOut,
                            modifier = Modifier.size(42.dp),
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "下一筆", modifier = Modifier.size(24.dp))
                        }
                        IconButton(onClick = onFindClose, modifier = Modifier.size(42.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "關閉尋找", modifier = Modifier.size(22.dp))
                        }
                    }
                }
            } else if (!fullscreen) {
                // Bottom controls on an arc hugging the round edge: end
                // buttons sit higher where the chord is wider, centre
                // button lowest. Each is a tonal circle, 40-48dp.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(controlSize + 22.dp)
                        .padding(bottom = 4.dp),
                ) {
                    val positions = listOf(
                        0.115f to 0.dp,
                        0.307f to 11.dp,
                        0.5f to 18.dp,
                        0.693f to 11.dp,
                        0.885f to 0.dp,
                    )
                    fun arcModifier(index: Int): Modifier {
                        val (fraction, topOffset) = positions[index]
                        return Modifier
                            .align(Alignment.TopStart)
                            .offset(
                                x = screenWidth * fraction - controlSize / 2,
                                y = topOffset,
                            )
                            .size(controlSize)
                    }
                    FilledTonalIconButton(onClick = onBack, modifier = arcModifier(0)) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (canGoBack) "上一頁" else "回首頁",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    FilledTonalIconButton(onClick = onTabs, modifier = arcModifier(1)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.Tab,
                                contentDescription = "分頁，共 $tabCount 個",
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                "$tabCount",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clearAndSetSemantics {},
                            )
                        }
                    }
                    FilledIconButton(onClick = onHome, modifier = arcModifier(2)) {
                        Icon(Icons.Filled.Home, contentDescription = "首頁", modifier = Modifier.size(22.dp))
                    }
                    IconToggleButton(
                        checked = isBookmarked,
                        onCheckedChange = { onToggleBookmark() },
                        modifier = arcModifier(3),
                    ) {
                        Icon(
                            if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = if (isBookmarked) "移除書籤" else "加入書籤",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    FilledTonalIconButton(onClick = onMenu, modifier = arcModifier(4)) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "更多選項", modifier = Modifier.size(22.dp))
                    }
                }
            }
        }

        // Loading progress arc: progressProvider is invoked only inside
        // ExpressiveEdgeArc, so a progress tick recomposes that
        // small composable (and redraws the Canvas) instead of this
        // whole screen.
        ExpressiveEdgeArc(
            progressProvider = progressProvider,
            isLoading = isLoading,
            fullscreen = fullscreen,
            reduceMotion = reduceMotion,
            // Only the top strip the arc actually paints, not a
            // full-screen canvas (progress ticks redraw just this
            // strip). Strip height scales with width: the 140-degree
            // arc's endpoints sit at ~0.33 * width (plus stroke/cap),
            // so a fixed 72dp clipped the arc ends on large round
            // screens; 0.36 * width keeps a margin, capped at 96dp.
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height((maxWidth * 0.36f).coerceIn(48.dp, 96.dp)),
        )
    }
}

/**
 * Fullscreen control recall: observe (never consume) touches in the
 * Initial pass; a vertical drag starting at the bottom edge moving up,
 * or the top edge moving down, recalls the chrome. Not consuming keeps
 * page taps/scrolls and the system right-swipe-back untouched; crown
 * scrolling is rotary, unaffected.
 */
private fun Modifier.edgeRecallGesture(onShowControls: () -> Unit): Modifier =
    pointerInput(onShowControls) {
        val edgeZonePx = 44.dp.toPx()
        val thresholdPx = 32.dp.toPx()
        awaitPointerEventScope {
            var downY: Float? = null
            var downX = 0f
            var triggered = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull() ?: continue
                when {
                    change.pressed && downY == null -> {
                        downY = change.position.y
                        downX = change.position.x
                        triggered = false
                    }
                    change.pressed && downY != null && !triggered -> {
                        if (isEdgeRecallSwipe(
                                startY = downY!!,
                                deltaX = change.position.x - downX,
                                deltaY = change.position.y - downY!!,
                                heightPx = size.height.toFloat(),
                                edgeZonePx = edgeZonePx,
                                thresholdPx = thresholdPx,
                            )
                        ) {
                            triggered = true
                            onShowControls()
                        }
                    }
                    !change.pressed -> downY = null
                }
            }
        }
    }

@Composable
private fun ErrorCard(errorMessage: String?, visible: Boolean, onClick: () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
            initialScale = 0.85f,
        ),
        exit = fadeOut(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()),
    ) {
        Card(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(MaterialTheme.colorScheme.error),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onError,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("載入遇到問題", style = MaterialTheme.typography.titleSmall)
                    Text(
                        errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "點一下重新整理",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

private fun relativeTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    val diff = System.currentTimeMillis() - timestamp
    return when {
        // Clock skew / restored data can carry future timestamps: only
        // treat the next minute as "剛剛", anything further shows its date
        // instead of claiming "剛剛" forever.
        diff < -60_000 ->
            DateFormat.getDateInstance(DateFormat.SHORT).format(Date(timestamp))
        diff < 60_000 -> "剛剛"
        diff < 3_600_000 -> "${diff / 60_000} 分鐘前"
        diff < 86_400_000 -> "${diff / 3_600_000} 小時前"
        diff < 604_800_000 -> "${diff / 86_400_000} 天前"
        else -> DateFormat.getDateInstance(DateFormat.SHORT).format(Date(timestamp))
    }
}


data class DownloadItem(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val updatedAt: Long,
)

/**
 * Address/search entry with local-only suggestions (bookmarks, quick sites,
 * history). The voice button still opens the system RemoteInput UI.
 */
@Composable
fun SearchScreen(
    initialQuery: String,
    searchEngineLabel: String,
    suggestions: (String) -> List<SavedPage>,
    onSubmit: (String) -> Unit,
    onOpenPage: (SavedPage) -> Unit,
    onVoiceInput: () -> Unit,
    onBack: () -> Unit,
    // The lists behind [suggestions], passed so the cached suggestions
    // refresh when the underlying data changes, not only when the query
    // does. Defaults keep existing callers compiling; callers should
    // pass the real lists.
    bookmarks: List<SavedPage> = emptyList(),
    history: List<SavedPage> = emptyList(),
    quickSites: List<QuickSite> = emptyList(),
) {
    var query by remember { mutableStateOf(initialQuery) }
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val currentSuggestions = remember(query, bookmarks, history, quickSites) {
        suggestions(query)
    }

    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            // Blank query: the button goes home instead of sitting there
            // doing nothing; with text it submits as before.
            val hasQuery = query.isNotBlank()
            EdgeButton(
                onClick = { if (hasQuery) onSubmit(query) else onBack() },
                buttonSize = EdgeButtonSize.Medium,
                modifier = Modifier.scrollable(
                    listState,
                    orientation = Orientation.Vertical,
                    reverseDirection = true,
                    overscrollEffect = rememberOverscrollEffect(),
                ),
            ) {
                Icon(
                    if (hasQuery) Icons.Filled.Search else Icons.Filled.Home,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(if (hasQuery) "開啟" else "回首頁")
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            rotaryScrollableBehavior = RotaryScrollableDefaults.behavior(listState),
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ListHeaderDefaults.minimumTopListContentPadding,
                            ListHeaderDefaults.minimumBottomListContentPadding,
                        ),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        "搜尋或輸入網址",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .heightIn(min = 56.dp)
                        .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                "用 $searchEngineLabel 搜尋",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics {
                                    contentDescription =
                                        "搜尋或輸入網址，用 $searchEngineLabel 搜尋"
                                },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go,
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = { if (query.isNotBlank()) onSubmit(query) },
                            ),
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "清除輸入", modifier = Modifier.size(20.dp))
                        }
                    }
                    FilledIconButton(onClick = onVoiceInput, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Mic, contentDescription = "語音輸入", modifier = Modifier.size(22.dp))
                    }
                }
            }
            if (currentSuggestions.isNotEmpty()) {
                item {
                    ListSubHeader(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(
                                ListHeaderDefaults.minimumTopListContentPadding,
                                ListHeaderDefaults.minimumBottomListContentPadding,
                            ),
                        transformation = SurfaceTransformation(transformationSpec),
                        icon = { Icon(Icons.Filled.History, contentDescription = null) },
                        label = { Text(if (query.isBlank()) "最近瀏覽與書籤" else "建議（只用本機紀錄）") },
                    )
                }
                items(
                    withUniqueKeys(currentSuggestions, "suggestions", ::savedPageKey),
                    key = { it.first },
                ) { (_, page) ->
                    PageCard(
                        page = page,
                        compact = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        onOpen = { onOpenPage(page) },
                    )
                }
            } else if (query.isNotBlank()) {
                item {
                    OutlinedCard(
                        onClick = { onSubmit(query) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "用 $searchEngineLabel 搜尋「$query」",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            item {
                CompactButton(
                    onClick = onBack,
                    modifier = Modifier
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = ButtonDefaults.outlinedButtonColors(),
                    icon = { Icon(Icons.Filled.Home, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text("回首頁") },
                )
            }
        }
    }
}

@Composable
fun DownloadsScreen(
    downloads: List<DownloadItem>,
    onOpenDownload: (DownloadItem) -> Unit,
    onDeleteDownload: (DownloadItem) -> Unit,
    onBack: () -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    // Trash icon and long-press both ask first; deleting a file is not
    // undoable.
    // Snapshot separate from visibility (exit animation keeps its text).
    var downloadToDelete by remember { mutableStateOf<DownloadItem?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deleteStaleNotice by remember { mutableStateOf(false) }
    // Re-validate the snapshot by full equality (name + path + size +
    // updatedAt); a changed/vanished file cancels the pending delete.
    LaunchedEffect(downloads, downloadToDelete, showDeleteDialog) {
        val snapshot = downloadToDelete
        if (showDeleteDialog && snapshot != null &&
            downloads.none { it == snapshot }
        ) {
            showDeleteDialog = false
            deleteStaleNotice = true
        }
    }
    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(
                onClick = onBack,
                buttonSize = EdgeButtonSize.Medium,
                modifier = Modifier.scrollable(
                    listState,
                    orientation = Orientation.Vertical,
                    reverseDirection = true,
                    overscrollEffect = rememberOverscrollEffect(),
                ),
            ) {
                Icon(Icons.Filled.Home, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("首頁")
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            rotaryScrollableBehavior = RotaryScrollableDefaults.behavior(listState),
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ListHeaderDefaults.minimumTopListContentPadding,
                            ListHeaderDefaults.minimumBottomListContentPadding,
                        ),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Icon(
                        Icons.Filled.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("下載", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (downloads.isEmpty()) {
                item {
                    OutlinedCard(
                        onClick = onBack,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                Icons.Filled.Download,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text("還沒有下載", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                            Text(
                                "下載的檔案會出現在這裡，可開啟或刪除。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                items(
                    withUniqueKeys(downloads, "downloads") { it.path },
                    key = { it.first },
                ) { (_, item) ->
                    TitleCard(
                        onClick = { onOpenDownload(item) },
                        onLongClick = { downloadToDelete = item; showDeleteDialog = true },
                        title = { Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        subtitle = {
                            Text(
                                "${formatBytes(item.sizeBytes)} · ${relativeTime(item.updatedAt)}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "點一下開啟",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            // Same confirmation dialog as long-press.
                            IconButton(
                                onClick = { downloadToDelete = item; showDeleteDialog = true },
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "刪除下載",
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    androidx.wear.compose.material3.AlertDialog(
        visible = showDeleteDialog,
        onDismissRequest = { showDeleteDialog = false },
        icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
        title = { Text("刪除下載檔案？") },
        text = {
            Text(
                downloadToDelete?.let { item ->
                    "「${item.name}」（${formatBytes(item.sizeBytes)}）將從手錶刪除，無法復原。"
                }.orEmpty(),
            )
        },
        confirmButton = {
            androidx.wear.compose.material3.AlertDialogDefaults.ConfirmButton(
                onClick = {
                    val snapshot = downloadToDelete
                    showDeleteDialog = false
                    val current = snapshot?.let { snap ->
                        downloads.firstOrNull { it == snap }
                    }
                    if (current != null) {
                        onDeleteDownload(current)
                    } else if (snapshot != null) {
                        deleteStaleNotice = true
                    }
                },
            )
        },
        dismissButton = {
            androidx.wear.compose.material3.AlertDialogDefaults.DismissButton(
                onClick = { showDeleteDialog = false },
            )
        },
    )
    androidx.wear.compose.material3.AlertDialog(
        visible = deleteStaleNotice,
        onDismissRequest = { deleteStaleNotice = false },
        icon = { Icon(Icons.Filled.Warning, contentDescription = null) },
        title = { Text("資料已變更") },
        text = { Text("這個下載檔案已變更或不存在，已取消刪除，請重新確認。") },
        // Notice only: a single confirm button, no dismiss twin.
        confirmButton = {
            androidx.wear.compose.material3.AlertDialogDefaults.ConfirmButton(
                onClick = { deleteStaleNotice = false },
            )
        },
    )
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format(java.util.Locale.ROOT, "%.1f MB", bytes / 1048576.0)
}


@Composable
fun TranslateScreen(
    selectedLanguage: String,
    languages: List<Pair<String, String>>,
    onSelectLanguage: (String) -> Unit,
    onBack: () -> Unit,
    downloadedModels: List<TranslateModel> = emptyList(),
    modelsKnown: Boolean = false,
    onDeleteModel: (TranslateModel) -> Unit = {},
) {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    // Snapshot separate from visibility (exit animation keeps its text).
    var modelToDelete by remember { mutableStateOf<TranslateModel?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deleteStaleNotice by remember { mutableStateOf(false) }
    // Re-validate the snapshot by full equality (code + label + size)
    // against the current downloaded list; a changed/vanished model
    // cancels the pending delete.
    LaunchedEffect(downloadedModels, modelToDelete, showDeleteDialog) {
        val snapshot = modelToDelete
        if (showDeleteDialog && snapshot != null &&
            downloadedModels.none { it == snapshot }
        ) {
            showDeleteDialog = false
            deleteStaleNotice = true
        }
    }
    val downloadedByCode = downloadedModels.associateBy { it.code }
    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(
                onClick = onBack,
                buttonSize = EdgeButtonSize.Medium,
                modifier = Modifier.scrollable(
                    listState,
                    orientation = Orientation.Vertical,
                    reverseDirection = true,
                    overscrollEffect = rememberOverscrollEffect(),
                ),
            ) {
                Text("完成")
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            state = listState,
            rotaryScrollableBehavior = RotaryScrollableDefaults.behavior(listState),
            contentPadding = contentPadding,
            // Language rows are individual lazy items now, so the
            // selectable-group semantics live on the list itself.
            modifier = Modifier.fillMaxSize().selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ListHeaderDefaults.minimumTopListContentPadding,
                            ListHeaderDefaults.minimumBottomListContentPadding,
                        ),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Icon(
                        Icons.Filled.Translate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "翻譯目標語言",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            item {
                OutlinedCard(
                    onClick = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                ) {
                    Text(
                        "Firefox 離線翻譯（Bergamot）：首次翻譯某語言需下載模型" +
                            "（約 20–50 MB，繁中約 47 MB），之後離線可用，文字不離開手錶。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (modelsKnown) {
                item {
                    ListSubHeader(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(
                                ListHeaderDefaults.minimumTopListContentPadding,
                                ListHeaderDefaults.minimumBottomListContentPadding,
                            ),
                        transformation = SurfaceTransformation(transformationSpec),
                        icon = { Icon(Icons.Filled.Download, contentDescription = null) },
                        label = {
                            Text(
                                if (downloadedModels.isEmpty()) {
                                    "已下載模型：無"
                                } else {
                                    "已下載模型（共 ${formatBytes(downloadedModels.sumOf { it.sizeBytes })}）"
                                },
                            )
                        },
                    )
                }
                items(
                    withUniqueKeys(downloadedModels, "models") { it.code },
                    key = { it.first },
                ) { (_, model) ->
                    TitleCard(
                        onClick = { modelToDelete = model; showDeleteDialog = true },
                        title = {
                            Text(
                                translateLanguageLabel(model.code)
                                    .takeIf { it != model.code } ?: model.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        subtitle = {
                            Text(
                                "${model.code} · ${formatBytes(model.sizeBytes)} · 點一下刪除",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "刪除可釋放空間，之後翻譯需重新下載",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            IconButton(
                                onClick = { modelToDelete = model; showDeleteDialog = true },
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "刪除${model.label}翻譯模型",
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
            item {
                ListSubHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ListHeaderDefaults.minimumTopListContentPadding,
                            ListHeaderDefaults.minimumBottomListContentPadding,
                        ),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Translate, contentDescription = null) },
                    label = { Text("目標語言（常用置頂）") },
                )
            }
            // One lazy item per language (keyed by code) instead of the
            // whole list in a single Column item, so off-screen rows are
            // not composed. Spacing stays 8dp via the column arrangement.
            items(
                withUniqueKeys(languages, "languages") { it.first },
                key = { it.first },
            ) { (_, language) ->
                val (code, label) = language
                val model = downloadedByCode[code]
                RadioButton(
                    selected = selectedLanguage == code,
                    onSelect = { onSelectLanguage(code) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ButtonDefaults.minimumVerticalListContentPadding,
                        ),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Filled.Translate, contentDescription = null) },
                    secondaryLabel = {
                        Text(
                            if (model != null) {
                                "$code · 已下載 ${formatBytes(model.sizeBytes)}"
                            } else {
                                code
                            },
                        )
                    },
                    label = { Text(label) },
                )
            }
        }
    }
    androidx.wear.compose.material3.AlertDialog(
        visible = showDeleteDialog,
        onDismissRequest = { showDeleteDialog = false },
        icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
        title = { Text("刪除翻譯模型？") },
        text = {
            Text(
                modelToDelete?.let {
                    "${it.label}模型約 ${formatBytes(it.sizeBytes)}，刪除後翻譯此語言需重新下載。"
                }.orEmpty(),
            )
        },
        confirmButton = {
            androidx.wear.compose.material3.AlertDialogDefaults.ConfirmButton(
                onClick = {
                    val snapshot = modelToDelete
                    showDeleteDialog = false
                    val current = snapshot?.let { snap ->
                        downloadedModels.firstOrNull { it == snap }
                    }
                    if (current != null) {
                        onDeleteModel(current)
                    } else if (snapshot != null) {
                        deleteStaleNotice = true
                    }
                },
            )
        },
        dismissButton = {
            androidx.wear.compose.material3.AlertDialogDefaults.DismissButton(
                onClick = { showDeleteDialog = false },
            )
        },
    )
    androidx.wear.compose.material3.AlertDialog(
        visible = deleteStaleNotice,
        onDismissRequest = { deleteStaleNotice = false },
        icon = { Icon(Icons.Filled.Warning, contentDescription = null) },
        title = { Text("資料已變更") },
        text = { Text("這個翻譯模型已變更或不存在，已取消刪除，請重新確認。") },
        // Notice only: a single confirm button, no dismiss twin.
        confirmButton = {
            androidx.wear.compose.material3.AlertDialogDefaults.ConfirmButton(
                onClick = { deleteStaleNotice = false },
            )
        },
    )
}
