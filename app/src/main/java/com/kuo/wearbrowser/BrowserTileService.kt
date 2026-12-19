package com.kuo.wearbrowser

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

/**
 * Wear OS Tile: one swipe from the watch face to search, continue the last
 * page, or open bookmarks. Layout is text pills sized for round displays;
 * each pill launches MainActivity with a tile_action extra.
 *
 * Colors follow the system dynamic palette (android.R.color.system_*)
 * when the dynamic-color setting is on, so the Tile matches the watch
 * face like the app does; off (or if the resources are unavailable) it
 * uses the brand scheme. Foregrounds pass a contrast guard because the
 * system-resource mapping to Material roles is approximate.
 */
class BrowserTileService : TileService() {

    override fun onTileRequest(
        requestParams: RequestBuilders.TileRequest,
    ): ListenableFuture<TileBuilders.Tile> {
        val store = BrowserStore(applicationContext)
        val lastPage = store.loadLastPage()
        val colors = tileColors(store.loadSettings().dynamicColor)
        // Size from the actual device instead of fixed dp: on a small
        // (~192dp) round watch a fixed 150dp pill sits close to the
        // curved edge where the chord narrows, and large font scales
        // overflow it. Compact screens / large fonts shrink gaps and
        // nominal text size (sp already scales with fontScale, so
        // dividing by a capped factor offsets it; the cap is 1.3, the
        // usual Wear font-scale maximum, so text keeps its nominal dp
        // size instead of growing the stack past the chord).
        val device = requestParams.deviceConfiguration
        val screenWidthDp = device.screenWidthDp.takeIf { it > 0 } ?: 192
        val screenHeightDp = device.screenHeightDp.takeIf { it > 0 } ?: screenWidthDp
        val fontScale = device.fontScale.takeIf { it > 0f } ?: 1f
        val compact = screenWidthDp <= 200 || screenHeightDp <= 200
        val fontAdjust = 1f / fontScale.coerceIn(1f, 1.3f)
        var pillHeightDp = if (compact) 42f else 44f
        var titleSizeSp = (if (compact) 15f else 17f) * fontAdjust
        var pillTextSizeSp = (if (compact) 13.5f else 15f) * fontAdjust
        var titleGapDp = if (compact) 6f else 8f
        var pillGapDp = if (compact) 5f else 6f
        val radiusDp = minOf(screenWidthDp, screenHeightDp) / 2f
        // Pill width cap from the round chord at the bottom pill, the
        // farthest from centre. Two points must stay inside the
        // circle: the pill's side midpoint (centre offset below the
        // screen centre) and its far-edge corner — the stadium shape's
        // flat bottom edge ends at (width/2 − height/2, far-edge
        // offset), where the chord is narrower than at the centre, so
        // checking only the centre chord clipped the corners. Also
        // cap by a width fraction (0.70 compact, where 0.74 clipped
        // the bottom pill's ends) and by 150dp; 8dp total margin.
        fun widthCapDp(): Float {
            val titleHeightDp = titleSizeSp * fontScale * 1.25f
            val stackHeightDp = titleHeightDp + titleGapDp +
                pillHeightDp * 3f + pillGapDp * 2f
            val centreOffsetDp =
                (stackHeightDp / 2f - pillHeightDp / 2f).coerceAtMost(radiusDp)
            val farEdgeOffsetDp = centreOffsetDp + pillHeightDp / 2f
            val sideChordDp = 2f * sqrt(
                (radiusDp * radiusDp - centreOffsetDp * centreOffsetDp)
                    .coerceAtLeast(0f),
            )
            val cornerChordDp = 2f * (pillHeightDp / 2f + sqrt(
                (radiusDp * radiusDp - farEdgeOffsetDp * farEdgeOffsetDp)
                    .coerceAtLeast(0f),
            ))
            return minOf(
                150f,
                screenWidthDp * if (compact) 0.70f else 0.74f,
                sideChordDp - 8f,
                cornerChordDp - 8f,
            )
        }
        var widthCap = widthCapDp()
        // Extremely small display: the cap can go near or below zero
        // (the old coerceAtLeast(minOf(96f, cap)) was a no-op and let
        // a negative width through). Shrink text, gaps and pill height
        // in gentle steps (with floors), recomputing after each: a
        // shorter stack moves the far edge back inside the circle and
        // widens the chord, so one step often suffices — scaling
        // straight by cap/96 over-shrank, because the corner chord
        // collapses to the pill height once the far edge passes the
        // radius even when the stack is only slightly too tall.
        var shrinkPasses = 0
        while (widthCap < 96f && shrinkPasses < 6) {
            if (pillHeightDp <= 28f && titleSizeSp <= 10f &&
                pillTextSizeSp <= 9f
            ) {
                break
            }
            pillHeightDp = (pillHeightDp * 0.88f).coerceAtLeast(28f)
            titleSizeSp = (titleSizeSp * 0.88f).coerceAtLeast(10f)
            pillTextSizeSp = (pillTextSizeSp * 0.88f).coerceAtLeast(9f)
            titleGapDp = (titleGapDp * 0.88f).coerceAtLeast(2f)
            pillGapDp = (pillGapDp * 0.88f).coerceAtLeast(2f)
            widthCap = widthCapDp()
            shrinkPasses++
        }
        // Never negative, whatever the device reports.
        val pillWidthDp = widthCap.coerceAtLeast(0f)
        val column = LayoutElementBuilders.Column.Builder()
            .setWidth(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(text("腕上瀏覽器", titleSizeSp, colors.onSurface, bold = true))
            .addContent(spacer(titleGapDp))
            .addContent(
                pill(
                    "搜尋", "search", colors.primaryContainer,
                    colors.onPrimaryContainer, pillWidthDp, pillHeightDp, pillTextSizeSp,
                ),
            )
            .addContent(spacer(pillGapDp))
            .addContent(
                pill(
                    if (lastPage != null) {
                        "繼續 · ${hostLabel(lastPage.url)}"
                    } else {
                        "開啟瀏覽器"
                    },
                    if (lastPage != null) "continue" else "home",
                    colors.surfaceContainer,
                    colors.onSurface,
                    pillWidthDp, pillHeightDp, pillTextSizeSp,
                ),
            )
            .addContent(spacer(pillGapDp))
            .addContent(
                pill(
                    "書籤", "bookmarks", colors.surfaceContainer, colors.onSurface,
                    pillWidthDp, pillHeightDp, pillTextSizeSp,
                ),
            )
            .build()
        // Column has no vertical alignment; wrap in a full-size Box so
        // the stack is vertically centred and the top/bottom pills stay
        // inside the round chord instead of hugging the top edge.
        val layout = LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .addContent(column)
            .build()

        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            // Fallback refresh only; the app requests an update whenever the
            // continue-browsing page changes, so no frequent polling.
            .setFreshnessIntervalMillis(6 * 60 * 60 * 1000L)
            .setTileTimeline(
                TimelineBuilders.Timeline.Builder()
                    .addTimelineEntry(
                        TimelineBuilders.TimelineEntry.Builder()
                            .setLayout(
                                LayoutElementBuilders.Layout.Builder()
                                    .setRoot(layout)
                                    .build(),
                            )
                            .build(),
                    )
                    .build(),
            )
            .build()
        return ImmediateFuture(tile)
    }

    private fun pill(
        label: String,
        action: String,
        background: Int,
        foreground: Int,
        widthDp: Float,
        heightDp: Float,
        textSizeSp: Float,
    ): LayoutElementBuilders.LayoutElement {
        val launch = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName(MainActivity::class.java.name)
                    .addKeyToExtraMapping(
                        MainActivity.EXTRA_TILE_ACTION,
                        ActionBuilders.AndroidStringExtra.Builder()
                            .setValue(action)
                            .build(),
                    )
                    .build(),
            )
            .build()
        return LayoutElementBuilders.Box.Builder()
            .setWidth(dp(widthDp))
            .setHeight(dp(heightDp))
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(
                        ModifiersBuilders.Clickable.Builder()
                            .setId(action)
                            .setOnClick(launch)
                            .build(),
                    )
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(background))
                            .setCorner(
                                ModifiersBuilders.Corner.Builder()
                                    .setRadius(dp(heightDp / 2f))
                                    .build(),
                            )
                            .build(),
                    )
                    .setPadding(
                        // Proportional, capped at 12dp and at a quarter
                        // of the width per side, so a very narrow pill
                        // keeps room for its (ellipsized) label instead
                        // of fixed 8dp padding eating the whole width.
                        ModifiersBuilders.Padding.Builder()
                            .setStart(
                                dp(
                                    (widthDp * 0.08f)
                                        .coerceIn(0f, minOf(12f, widthDp / 4f)),
                                ),
                            )
                            .setEnd(
                                dp(
                                    (widthDp * 0.08f)
                                        .coerceIn(0f, minOf(12f, widthDp / 4f)),
                                ),
                            )
                            .build(),
                    )
                    .build(),
            )
            .addContent(text(label, textSizeSp, foreground, bold = false))
            .build()
    }

    private fun text(
        value: String,
        sizeSp: Float,
        color: Int,
        bold: Boolean,
    ): LayoutElementBuilders.Text {
        val style = LayoutElementBuilders.FontStyle.Builder()
            .setSize(sp(sizeSp))
            .setColor(argb(color))
            .setWeight(
                if (bold) {
                    LayoutElementBuilders.FONT_WEIGHT_BOLD
                } else {
                    LayoutElementBuilders.FONT_WEIGHT_MEDIUM
                },
            )
            .build()
        return LayoutElementBuilders.Text.Builder()
            .setText(value)
            .setFontStyle(style)
            .setMaxLines(1)
            .setOverflow(LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE_END)
            .build()
    }

    private fun spacer(heightDp: Float): LayoutElementBuilders.Spacer =
        LayoutElementBuilders.Spacer.Builder()
            .setHeight(dp(heightDp))
            .build()

    private data class TileColors(
        val primaryContainer: Int,
        val onPrimaryContainer: Int,
        val surfaceContainer: Int,
        val onSurface: Int,
    )

    private fun tileColors(dynamicColor: Boolean): TileColors {
        if (dynamicColor) {
            // Same system dynamic role resources the app theme reads
            // (Theme.kt systemDynamicColorScheme), so Tile and app
            // follow the watch face identically. Read directly: the
            // Settings.Global dynamic-theming gate does not apply to
            // resource reads.
            val dynamic = runCatching {
                TileColors(
                    primaryContainer =
                        getColor(android.R.color.system_primary_container_dark),
                    onPrimaryContainer =
                        getColor(android.R.color.system_on_primary_container_dark),
                    surfaceContainer =
                        getColor(android.R.color.system_surface_container_dark),
                    onSurface = getColor(android.R.color.system_on_surface_dark),
                )
            }.getOrNull()
            if (dynamic != null) {
                return dynamic.copy(
                    onPrimaryContainer = readableOnColor(
                        dynamic.primaryContainer,
                        dynamic.onPrimaryContainer,
                    ),
                    onSurface = readableOnColor(
                        dynamic.surfaceContainer,
                        dynamic.onSurface,
                    ),
                )
            }
        }
        // Brand scheme fallback (Theme.kt), also used when the user
        // turns dynamic color off so Tile and app stay in sync.
        return TileColors(
            primaryContainer = 0xFF0842A0.toInt(),
            onPrimaryContainer = 0xFFD3E3FD.toInt(),
            surfaceContainer = 0xFF1B2436.toInt(),
            onSurface = 0xFFF2F5FF.toInt(),
        )
    }

    private companion object {
        const val RESOURCES_VERSION = "2"
    }
}

/** Already-completed future (avoids pulling in full Guava for one call). */
private class ImmediateFuture<T>(private val value: T) : ListenableFuture<T> {
    override fun addListener(listener: Runnable, executor: Executor) {
        executor.execute(listener)
    }

    override fun cancel(mayInterruptIfRunning: Boolean): Boolean = false
    override fun isCancelled(): Boolean = false
    override fun isDone(): Boolean = true
    override fun get(): T = value
    override fun get(timeout: Long, unit: TimeUnit): T = value
}
