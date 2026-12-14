package eu.kanade.presentation.library.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.roundedfilled.Visibility
import mihon.icons.materialsymbols.roundedfilled.VisibilityOff
import kotlin.math.abs
import kotlin.math.min

/**
 * SY-specific file
 *
 * A left-to-right drag on the first library category pushes the shelf to the right and
 * reveals a panel on the left. The eye fades in at full size once the panel is wide
 * enough to hold it. Releasing at full width holds the panel while the slashed eye
 * crossfades to the open eye, then opens the hidden library. Releasing earlier lets
 * the shelf spring back.
 *
 * The pager takes the drag first. Leftover movement on the first category opens the
 * panel, so a swipe toward the next category still changes pages. Keep the category
 * tabs outside this host, or their sideways scroll opens the panel too.
 */
private val RevealWidth = 96.dp

private val SettleSpec = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMedium,
)

private val EyeSize = 28.dp

private val EyeFade = tween<Float>(durationMillis = 180)

private const val EyeSwapMillis = 360

private val EyeSwap = tween<Float>(durationMillis = EyeSwapMillis)

@Composable
fun HiddenLibraryRevealHost(
    enabled: Boolean,
    pagerAtStart: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    interceptPager: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val maxWidth = with(density) { RevealWidth.toPx() }
    val eyeSize = with(density) { EyeSize.toPx() }
    var width by remember { mutableFloatStateOf(0f) }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reveal = remember { RevealController { width = it } }
    reveal.enabled = enabled
    reveal.pagerAtStart = pagerAtStart
    reveal.interceptPager = interceptPager
    reveal.max = maxWidth
    var showOpenEye by remember { mutableStateOf(false) }
    reveal.onOpen = onOpen
    reveal.onPeek = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    reveal.onShowOpenEye = { showOpenEye = it }

    val dragModifier = if (interceptPager || !enabled) {
        Modifier
    } else {
        Modifier.pointerInput(reveal) {
            detectHorizontalDragGestures(
                onDragEnd = { scope.launch { reveal.settle() } },
                onDragCancel = { scope.launch { reveal.settle() } },
                onHorizontalDrag = { change, amount ->
                    if (!reveal.enabled || reveal.settling) {
                        return@detectHorizontalDragGestures
                    }
                    change.consume()
                    reveal.dragBy(amount)
                },
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .nestedScroll(reveal)
            .then(dragModifier),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = width },
            content = content,
        )
        if (width > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(with(LocalDensity.current) { width.toDp() })
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                val open by animateFloatAsState(
                    targetValue = if (showOpenEye) 1f else 0f,
                    animationSpec = EyeSwap,
                    label = "hidden-library-eye-swap",
                )
                AnimatedVisibility(
                    visible = width >= eyeSize,
                    enter = fadeIn(EyeFade),
                    exit = fadeOut(EyeFade),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = MaterialSymbols.RoundedFilled.VisibilityOff,
                            contentDescription = null,
                            modifier = Modifier
                                .size(EyeSize)
                                .graphicsLayer { alpha = 1f - open },
                        )
                        Icon(
                            imageVector = MaterialSymbols.RoundedFilled.Visibility,
                            contentDescription = null,
                            modifier = Modifier
                                .size(EyeSize)
                                .graphicsLayer { alpha = open },
                        )
                    }
                }
            }
        }
    }
}

private class RevealController(
    private val setWidth: (Float) -> Unit,
) : NestedScrollConnection {
    var width = 0f
    var max = 0f
    var settling = false
    var enabled = false
    var pagerAtStart = false
    var interceptPager = true
    var onOpen: () -> Unit = {}
    var onPeek: () -> Unit = {}
    var onShowOpenEye: (Boolean) -> Unit = {}
    private var openSign = -1f

    fun dragBy(delta: Float) {
        val next = (width + delta).coerceIn(0f, max)
        if (width < max && next >= max) {
            onPeek()
        }
        width = next
        setWidth(next)
    }

    suspend fun settle(velocity: Float = 0f) {
        if (settling || width <= 0f) {
            return
        }
        settling = true
        val open = width >= max - 1f
        if (open) {
            onShowOpenEye(true)
            delay(EyeSwapMillis.toLong())
            onOpen()
        }
        // A fling that is still opening would carry the shelf further open. The shelf is
        // returning, so only keep velocity that is already heading back.
        val returnVelocity = min(velocity * openSign, 0f)
        Animatable(width).animateTo(
            targetValue = 0f,
            animationSpec = SettleSpec,
            initialVelocity = returnVelocity,
        ) {
            width = value
            setWidth(value)
        }
        onShowOpenEye(false)
        settling = false
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (!canTrack(source) || width <= 0f || available.x * openSign >= 0f) {
            return Offset.Zero
        }
        dragBy(-abs(available.x))
        return Offset(available.x, 0f)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (!canTrack(source) || available.x == 0f || (!pagerAtStart && width <= 0f)) {
            return Offset.Zero
        }
        if (width <= 0f) {
            openSign = if (available.x < 0f) -1f else 1f
        }
        if (available.x * openSign <= 0f) {
            return Offset.Zero
        }
        dragBy(abs(available.x))
        return Offset(available.x, 0f)
    }

    private fun canTrack(source: NestedScrollSource): Boolean {
        return interceptPager && enabled && !settling && source == NestedScrollSource.UserInput
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (!interceptPager || width <= 0f) {
            return Velocity.Zero
        }
        settle(available.x)
        return available
    }
}
