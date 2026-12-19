package com.kuo.wearbrowser

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * Unified loading design language (Material 3 Expressive, round screen).
 *
 * Every loading surface shares the same vocabulary and the same dynamic
 * color roles (primary -> tertiary gradient, tonal containers), so page
 * loads, engine start, translation-model downloads and update downloads
 * read as one system:
 * - [ExpressiveEdgeArc]: progress hugging the round edge (determinate
 *   when Gecko reports real progress, an indeterminate sweeping segment
 *   before the first tick, a completion fill + fade at the end, and a
 *   discreet thin arc in fullscreen instead of covering content).
 * - [MorphingLoadingIndicator]: expressive shape-morphing centre
 *   indicator for indeterminate waits (engine start).
 * - [WavyLinearProgress]: M3 Expressive wavy progress for downloads and
 *   translation; determinate only with a real fraction, never fake %.
 * - [MiniLoadingRing]: address-pill ring showing the same real progress.
 *
 * All colours come from [MaterialTheme.colorScheme] (dynamic colour);
 * nothing here hardcodes a colour. Animations stop under power saving
 * ([reduceMotion]) to avoid continuous redraws.
 */

enum class LoadingPhase { Idle, Indeterminate, Determinate, Error, Offline }

/** Pure phase decision, shared by the arc/ring and unit tests. */
fun pageLoadingPhase(
    isLoading: Boolean,
    progress: Int,
    hasError: Boolean,
    isOnline: Boolean,
    engineStarting: Boolean,
): LoadingPhase = when {
    hasError && !isLoading -> LoadingPhase.Error
    !isOnline && !isLoading && !engineStarting -> LoadingPhase.Offline
    engineStarting -> LoadingPhase.Indeterminate
    !isLoading -> LoadingPhase.Idle
    progress in 1..99 -> LoadingPhase.Determinate
    else -> LoadingPhase.Indeterminate
}

/** Total arc span (degrees) centred on top of the round screen. */
const val LOADING_ARC_SPAN_DEGREES = 140f

fun arcSweepDegrees(progress01: Float): Float =
    LOADING_ARC_SPAN_DEGREES * progress01.coerceIn(0f, 1f)

/** Indeterminate segment: fixed sweep travelling across the arc span. */
const val INDETERMINATE_SEGMENT_DEGREES = 38f

fun indeterminateArcStartDegrees(phase01: Float): Float {
    val start = -90f - LOADING_ARC_SPAN_DEGREES / 2f
    val travel = LOADING_ARC_SPAN_DEGREES - INDETERMINATE_SEGMENT_DEGREES
    return start + travel * phase01.coerceIn(0f, 1f)
}

/** Real download fraction, or null when the total is unknown (chunked). */
fun downloadProgressFraction(downloadedBytes: Long, totalBytes: Long): Float? =
    if (totalBytes > 0L) {
        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }

/** Y offset of the expressive wave at [xPx]. */
fun wavyOffsetY(xPx: Float, phase01: Float, wavelengthPx: Float, amplitudePx: Float): Float {
    if (wavelengthPx <= 0f) return 0f
    val angle = 2.0 * PI * (xPx / wavelengthPx - phase01)
    return (sin(angle) * amplitudePx).toFloat()
}

/** Corner-radius fraction for the morphing indicator, ping-pong 0..1. */
fun morphCornerFraction(t01: Float): Float {
    val t = t01.coerceIn(0f, 1f)
    // Circle-ish (0.5) -> squircle (0.28) -> pill-ish (0.5) is boring;
    // morph between a soft square and a circle instead.
    return 0.24f + 0.26f * (0.5f - 0.5f * kotlin.math.cos(2.0 * PI * t)).toFloat()
}

/**
 * Edge arc progress. [progressProvider] is read only here so progress
 * ticks recompose/redraw just this strip. In fullscreen the arc is thin
 * and trackless so it never covers page content; otherwise it is a
 * thicker gradient arc with a tonal track, clear of TimeText (which
 * sits inside the arc's chord).
 */
@Composable
fun ExpressiveEdgeArc(
    progressProvider: () -> Int,
    isLoading: Boolean,
    fullscreen: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val progress = progressProvider()
    val phase = pageLoadingPhase(
        isLoading = isLoading,
        progress = progress,
        hasError = false,
        isOnline = true,
        engineStarting = false,
    )

    // Completion: fill to the end and fade, instead of snapping away.
    var completing by remember { mutableStateOf(false) }
    var wasLoading by remember { mutableStateOf(false) }
    LaunchedEffect(isLoading) {
        if (isLoading) {
            wasLoading = true
            completing = false
        } else if (wasLoading) {
            wasLoading = false
            completing = true
            delay(if (reduceMotion) 150 else 480)
            completing = false
        }
    }

    val motionScheme = MaterialTheme.motionScheme
    val animatedProgress = animateFloatAsState(
        targetValue = when {
            completing -> 1f
            isLoading -> progress.coerceIn(0, 100) / 100f
            else -> 0f
        },
        animationSpec = motionScheme.defaultSpatialSpec(),
        label = "edgeArcProgress",
    )
    val alpha = animateFloatAsState(
        targetValue = if (isLoading || completing) 1f else 0f,
        animationSpec = motionScheme.defaultEffectsSpec(),
        label = "edgeArcAlpha",
    )

    val indeterminatePhase: State<Float> = if (
        phase == LoadingPhase.Indeterminate && !reduceMotion
    ) {
        val transition = rememberInfiniteTransition(label = "edgeArcIndeterminate")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1300, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "edgeArcPhase",
        )
    } else {
        remember { mutableStateOf(0.5f) }
    }

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val description = when (phase) {
        LoadingPhase.Determinate -> "載入中 $progress%"
        LoadingPhase.Indeterminate -> "載入中"
        else -> ""
    }

    Canvas(
        modifier = modifier.semantics {
            if (description.isNotEmpty()) contentDescription = description
        },
    ) {
        // Draw-phase reads only: animation frames redraw this strip,
        // never recompose the screen.
        val a = alpha.value
        if (a <= 0.01f) return@Canvas
        val strokeWidth = (if (fullscreen) 3.dp else 5.dp).toPx()
        val inset = strokeWidth / 2f + 1.dp.toPx()
        val diameter = size.width - inset * 2
        val arcSize = Size(diameter, diameter)
        val topLeft = Offset(inset, inset)
        val brush = Brush.sweepGradient(
            colors = listOf(primary, tertiary, primary),
            center = Offset(size.width / 2f, diameter / 2f + inset),
        )
        if (!fullscreen) {
            drawArc(
                color = track.copy(alpha = 0.55f * a),
                startAngle = -90f - LOADING_ARC_SPAN_DEGREES / 2f,
                sweepAngle = LOADING_ARC_SPAN_DEGREES,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }
        if (phase == LoadingPhase.Indeterminate && !completing) {
            drawArc(
                brush = brush,
                alpha = a,
                startAngle = indeterminateArcStartDegrees(indeterminatePhase.value),
                sweepAngle = INDETERMINATE_SEGMENT_DEGREES,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        } else {
            val sweep = arcSweepDegrees(animatedProgress.value)
            if (sweep > 0f) {
                drawArc(
                    brush = brush,
                    alpha = a,
                    startAngle = -90f - sweep / 2f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
        }
    }
}

/**
 * Expressive morphing centre indicator: a tonal disc holding a shape
 * that morphs soft-square <-> circle while slowly rotating (the Wear
 * equivalent of the M3 Expressive loading indicator). Static under
 * power saving.
 */
@Composable
fun MorphingLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    reduceMotion: Boolean = false,
) {
    val container = MaterialTheme.colorScheme.primaryContainer
    val shapeColor = MaterialTheme.colorScheme.primary
    val dotColor = MaterialTheme.colorScheme.tertiary

    val rotation: State<Float>
    val morph: State<Float>
    if (reduceMotion) {
        rotation = remember { mutableStateOf(0f) }
        morph = remember { mutableStateOf(0.5f) }
    } else {
        val transition = rememberInfiniteTransition(label = "morphingIndicator")
        rotation = transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "morphRotation",
        )
        morph = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "morphShape",
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(percent = 50))
            .background(container)
            .semantics { contentDescription = "載入中" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size * 0.58f)) {
            val side = this.size.minDimension
            val corner = side * morphCornerFraction(morph.value)
            rotate(rotation.value) {
                drawRoundRect(
                    color = shapeColor,
                    topLeft = Offset(
                        (this.size.width - side) / 2f,
                        (this.size.height - side) / 2f,
                    ),
                    size = Size(side, side),
                    cornerRadius = CornerRadius(corner, corner),
                )
            }
            drawCircle(
                color = dotColor,
                radius = side * 0.13f,
                center = center,
            )
        }
    }
}

/**
 * M3 Expressive wavy linear progress. [progress] null = indeterminate
 * (a travelling wave segment; used when no real fraction exists, e.g.
 * translation-model downloads). Determinate fills the wave up to the
 * real fraction with an end dot, over a flat tonal track.
 */
@Composable
fun WavyLinearProgress(
    progress: Float?,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val track = MaterialTheme.colorScheme.surfaceContainerHigh

    val animatedProgress = animateFloatAsState(
        targetValue = progress?.coerceIn(0f, 1f) ?: 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "wavyProgress",
    )
    val phase: State<Float> = if (!reduceMotion) {
        val transition = rememberInfiniteTransition(label = "wavyPhase")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "wavyPhaseValue",
        )
    } else {
        remember { mutableStateOf(0f) }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .semantics {
                contentDescription = if (progress != null) {
                    "下載中 ${(progress.coerceIn(0f, 1f) * 100).toInt()}%"
                } else {
                    "處理中"
                }
            },
    ) {
        val centerY = size.height / 2f
        val amplitude = 2.2.dp.toPx()
        val wavelength = 18.dp.toPx()
        val stroke = 3.dp.toPx()
        // Flat tonal track with round caps.
        drawLine(
            color = track,
            start = Offset(stroke / 2f, centerY),
            end = Offset(size.width - stroke / 2f, centerY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        val fraction = animatedProgress.value
        val segmentStart: Float
        val segmentEnd: Float
        if (progress != null) {
            segmentStart = 0f
            segmentEnd = size.width * fraction
        } else {
            // Indeterminate: a 38%-wide wave travelling left -> right.
            val travel = size.width * 1.38f
            segmentEnd = travel * phase.value
            segmentStart = segmentEnd - size.width * 0.38f
        }
        val from = segmentStart.coerceIn(0f, size.width)
        val to = segmentEnd.coerceIn(0f, size.width)
        if (to > from) {
            val path = Path()
            var x = from
            path.moveTo(x, centerY + wavyOffsetY(x, phase.value, wavelength, amplitude))
            while (x < to) {
                x = (x + 2f).coerceAtMost(to)
                path.lineTo(x, centerY + wavyOffsetY(x, phase.value, wavelength, amplitude))
            }
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(
                    colors = listOf(primary, tertiary),
                    startX = 0f,
                    endX = size.width,
                ),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            if (progress != null && fraction > 0f) {
                drawCircle(
                    color = tertiary,
                    radius = stroke * 0.9f,
                    center = Offset(
                        to,
                        centerY + wavyOffsetY(to, phase.value, wavelength, amplitude),
                    ),
                )
            }
        }
    }
}

/** Address-pill mini ring: same real progress as the edge arc. */
@Composable
fun MiniLoadingRing(
    progressProvider: () -> Int,
    isLoading: Boolean,
    engineStarting: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val progress = progressProvider()
    val phase = pageLoadingPhase(
        isLoading = isLoading,
        progress = progress,
        hasError = false,
        isOnline = true,
        engineStarting = engineStarting,
    )
    val animatedProgress = animateFloatAsState(
        targetValue = if (phase == LoadingPhase.Determinate) {
            progress.coerceIn(0, 100) / 100f
        } else {
            0f
        },
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "miniRingProgress",
    )
    val rotation: State<Float> = if (
        phase == LoadingPhase.Indeterminate && !reduceMotion
    ) {
        val transition = rememberInfiniteTransition(label = "miniRingSpin")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "miniRingRotation",
        )
    } else {
        remember { mutableStateOf(0f) }
    }
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val track = MaterialTheme.colorScheme.outlineVariant

    Canvas(modifier = modifier.size(20.dp)) {
        val stroke = 2.6.dp.toPx()
        val inset = stroke / 2f
        val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
        drawArc(
            color = track,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke),
        )
        if (phase == LoadingPhase.Indeterminate) {
            drawArc(
                color = primary,
                startAngle = -90f + rotation.value,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        } else if (animatedProgress.value > 0f) {
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(primary, tertiary, primary),
                    center = center,
                ),
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress.value,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        drawCircle(color = tertiary, radius = 2.dp.toPx(), center = center)
    }
}

/** Centre engine-start state, kept inside the round screen's chord. */
@Composable
fun EngineStartingContent(reduceMotion: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        MorphingLoadingIndicator(size = 58.dp, reduceMotion = reduceMotion)
        Spacer(Modifier.height(12.dp))
        Text(
            "正在啟動瀏覽引擎",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            "首次開啟需要幾秒鐘",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Translation / model-download banner: tonal pill, morphing mini
 * indicator, message, and an indeterminate wavy bar (Gecko exposes no
 * model-download percentage, so none is invented).
 */
@Composable
fun LoadingStatusBanner(
    message: String,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MorphingLoadingIndicator(size = 24.dp, reduceMotion = reduceMotion)
            Spacer(Modifier.width(9.dp))
            Text(
                message,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(7.dp))
        WavyLinearProgress(progress = null, reduceMotion = reduceMotion)
    }
}
