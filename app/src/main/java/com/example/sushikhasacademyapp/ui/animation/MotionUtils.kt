package com.example.sushikhasacademyapp.ui.animation

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin

/**
 * Modern tactile spring-bounce click interaction modifier for Compose elements.
 */
fun Modifier.bounceClick(
    scaleDown: Float = 0.94f,
    onClick: (() -> Unit)? = null
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) scaleDown else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "bounceScale"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
            } else {
                Modifier
            }
        )
}

/**
 * Press scale modifier for elements that already handle click elsewhere or need visual scaling feedback.
 */
fun Modifier.pressScale(
    isPressed: Boolean,
    scaleDown: Float = 0.95f
): Modifier = composed {
    val scale by animateFloatAsState(
        targetValue = if (isPressed) scaleDown else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "pressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Shimmer loading placeholder modifier for elegant loading states.
 */
fun Modifier.shimmerLoading(
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(12.dp)
): Modifier = composed {
    if (!enabled) return@composed this

    val transition = rememberInfiniteTransition(label = "shimmerTransition")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerTranslate"
    )

    val shimmerColors = listOf(
        Color.LightGray.copy(alpha = 0.25f),
        Color.White.copy(alpha = 0.8f),
        Color.LightGray.copy(alpha = 0.25f)
    )

    val brush = Brush.linearGradient(
        colors = shimmerColors,
        start = Offset(translateAnim - 250f, translateAnim - 250f),
        end = Offset(translateAnim, translateAnim)
    )

    this
        .clip(shape)
        .background(brush)
}

/**
 * Animated Pulse Ring modifier for "Live", "Active", or "New" notification indicators.
 */
fun Modifier.pulseGlow(
    color: Color = Color(0xFF16A34A),
    minAlpha: Float = 0.35f,
    maxAlpha: Float = 1.0f,
    minScale: Float = 0.88f,
    maxScale: Float = 1.14f,
    durationMillis: Int = 900
): Modifier = composed {
    val infiniteTransition = rememberInfiniteTransition(label = "pulseGlow")
    val alpha by infiniteTransition.animateFloat(
        initialValue = minAlpha,
        targetValue = maxAlpha,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    val scale by infiniteTransition.animateFloat(
        initialValue = minScale,
        targetValue = maxScale,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
        this.alpha = alpha
    }
}

/**
 * Animated moving gradient border for premium featured cards and highlights.
 */
fun Modifier.animatedGradientBorder(
    borderWidth: Dp = 1.5.dp,
    shape: Shape = RoundedCornerShape(16.dp),
    colors: List<Color> = listOf(Color(0xFF0284C7), Color(0xFF38BDF8), Color(0xFF818CF8), Color(0xFF0284C7)),
    durationMillis: Int = 3000
): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "gradientBorder")
    val offset by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "borderOffset"
    )

    val brush = Brush.linearGradient(
        colors = colors,
        start = Offset(offset, 0f),
        end = Offset(offset + 300f, 600f)
    )

    this.border(width = borderWidth, brush = brush, shape = shape)
}

/**
 * Slide and Fade animation container for switching tabs smoothly with directional awareness.
 */
@Composable
fun <T> AnimatedTabContent(
    targetState: T,
    modifier: Modifier = Modifier,
    getTabIndex: (T) -> Int = { 0 },
    content: @Composable (T) -> Unit
) {
    var previousIndex by remember { mutableIntStateOf(getTabIndex(targetState)) }
    val currentIndex = getTabIndex(targetState)
    val isForward = currentIndex >= previousIndex

    SideEffect {
        previousIndex = currentIndex
    }

    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            if (isForward) {
                (slideInHorizontally(
                    initialOffsetX = { it / 3 },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                ) + fadeIn(animationSpec = tween(220))) togetherWith
                        (slideOutHorizontally(
                            targetOffsetX = { -it / 3 },
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        ) + fadeOut(animationSpec = tween(180)))
            } else {
                (slideInHorizontally(
                    initialOffsetX = { -it / 3 },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                ) + fadeIn(animationSpec = tween(220))) togetherWith
                        (slideOutHorizontally(
                            targetOffsetX = { it / 3 },
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        ) + fadeOut(animationSpec = tween(180)))
            }
        },
        label = "AnimatedTabContent"
    ) { state ->
        content(state)
    }
}

/**
 * Staggered entrance animation wrapper for list items and cards.
 */
@Composable
fun StaggeredAnimatedItem(
    index: Int,
    modifier: Modifier = Modifier,
    delayMultiplier: Int = 35,
    content: @Composable () -> Unit
) {
    var isVisible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay((index * delayMultiplier).coerceAtMost(300).toLong())
        isVisible = true
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(animationSpec = tween(320, easing = LinearOutSlowInEasing)) +
                slideInVertically(
                    initialOffsetY = { (28 * (index % 5 + 1)) },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessLow
                    )
                ) +
                scaleIn(initialScale = 0.94f, animationSpec = tween(300, easing = LinearOutSlowInEasing)),
        exit = fadeOut(animationSpec = tween(150)),
        modifier = modifier
    ) {
        content()
    }
}

/**
 * Animated Smooth Progress Bar with Spring Animation.
 */
@Composable
fun AnimatedProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF16A34A),
    trackColor: Color = Color(0xFFE2E8F0),
    height: Dp = 8.dp,
    shape: Shape = CircleShape
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "progressBar"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(animatedProgress)
                .clip(shape)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(color.copy(alpha = 0.8f), color)
                    )
                )
        )
    }
}

/**
 * Smooth Animated Number Counter for stats (e.g., 0 -> 450+ students).
 */
@Composable
fun AnimatedNumberCounter(
    targetNumber: Int,
    modifier: Modifier = Modifier,
    prefix: String = "",
    suffix: String = "",
    style: TextStyle = TextStyle.Default,
    color: Color = Color.Unspecified
) {
    val animatedValue by animateIntAsState(
        targetValue = targetNumber,
        animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
        label = "numberCounter"
    )

    Text(
        text = "$prefix$animatedValue$suffix",
        style = style,
        color = color,
        modifier = modifier
    )
}

/**
 * Animated Audio Wave Visualizer Bars for TTS and Audio player states.
 */
@Composable
fun AudioWaveVisualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    barColor: Color = Color(0xFF0284C7),
    barCount: Int = 5,
    maxHeight: Dp = 20.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "audioWave")

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until barCount) {
            val scale by if (isPlaying) {
                infiniteTransition.animateFloat(
                    initialValue = 0.2f,
                    targetValue = 1.0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(
                            durationMillis = 350 + (i * 90) % 400,
                            easing = FastOutSlowInEasing
                        ),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "waveBar_$i"
                )
            } else {
                remember { mutableFloatStateOf(0.25f) }
            }

            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(maxHeight * scale)
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
    }
}

/**
 * Smooth Expandable Card wrapper with AnimatedVisibility expand/collapse.
 */
@Composable
fun AnimatedExpandableCard(
    isExpanded: Boolean,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    Column(modifier = modifier) {
        header()
        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(animationSpec = tween(250)),
            exit = shrinkVertically(
                animationSpec = tween(200, easing = FastOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(180))
        ) {
            content()
        }
    }
}

/**
 * Parallax Y translation scrolling modifier for top banners and hero cards.
 */
fun Modifier.parallaxScroll(
    scrollState: ScrollState,
    rate: Float = 0.35f
): Modifier = composed {
    this.graphicsLayer {
        translationY = (scrollState.value * rate).coerceAtMost(250f)
        alpha = (1f - (scrollState.value.toFloat() / 700f) * rate).coerceIn(0.25f, 1f)
    }
}

/**
 * Scroll-driven entrance modifier for vertical list items and sections.
 * Dynamically adjusts scale and opacity based on scroll state value.
 */
fun Modifier.scrollEntranceEffect(
    scrollState: ScrollState,
    thresholdOffset: Float = 300f
): Modifier = composed {
    val scrollOffset = scrollState.value.toFloat()
    val scaleFactor by animateFloatAsState(
        targetValue = if (scrollOffset > thresholdOffset) 0.98f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "scrollEntranceScale"
    )
    this.graphicsLayer {
        scaleX = scaleFactor
        scaleY = scaleFactor
    }
}

/**
 * Dynamic scale & fade animation for LazyColumn / LazyRow items based on scroll visibility.
 */
fun Modifier.lazyItemScrollAnimation(
    lazyListState: LazyListState,
    index: Int
): Modifier = composed {
    val layoutInfo = lazyListState.layoutInfo
    val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }

    val animationPercent = if (visibleItem != null) {
        val viewportHeight = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).toFloat().coerceAtLeast(1f)
        val itemOffset = visibleItem.offset.toFloat()
        val itemSize = visibleItem.size.toFloat()
        val distanceFromBottom = viewportHeight - itemOffset
        (distanceFromBottom / (itemSize + 50f)).coerceIn(0.5f, 1f)
    } else {
        1f
    }

    val scale by animateFloatAsState(
        targetValue = 0.92f + (0.08f * animationPercent),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "lazyItemScale"
    )
    val alpha by animateFloatAsState(
        targetValue = (0.5f + (0.5f * animationPercent)).coerceIn(0.5f, 1f),
        animationSpec = tween(220),
        label = "lazyItemAlpha"
    )

    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
        this.alpha = alpha
    }
}

/**
 * Animated Gradient Scroll Progress Indicator Bar.
 */
@Composable
fun ScrollProgressIndicator(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF16A34A),
    trackColor: Color = Color.Transparent,
    height: Dp = 3.5.dp
) {
    val maxScroll = scrollState.maxValue.takeIf { it > 0 } ?: 1
    val progress = (scrollState.value.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)

    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "scrollProgress"
    )

    if (maxScroll > 10) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .background(trackColor)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedProgress)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                color.copy(alpha = 0.6f),
                                color,
                                Color(0xFF38BDF8)
                            )
                        )
                    )
            )
        }
    }
}

/**
 * Animated Gradient Scroll Progress Indicator Bar for LazyList.
 */
@Composable
fun ScrollProgressIndicator(
    lazyListState: LazyListState,
    totalItems: Int,
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF16A34A),
    height: Dp = 3.5.dp
) {
    val firstVisibleIndex = lazyListState.firstVisibleItemIndex
    val progress = if (totalItems > 1) (firstVisibleIndex.toFloat() / (totalItems - 1).toFloat()).coerceIn(0f, 1f) else 0f

    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "lazyScrollProgress"
    )

    if (totalItems > 1) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .background(Color.Transparent)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedProgress.coerceAtLeast(0.04f))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(color.copy(alpha = 0.6f), color, Color(0xFF38BDF8))
                        )
                    )
            )
        }
    }
}

/**
 * Scroll to Top Floating Action Button with spring animation for ScrollState.
 */
@Composable
fun ScrollToTopFAB(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    threshold: Int = 300,
    coroutineScope: CoroutineScope = rememberCoroutineScope()
) {
    val isVisible = scrollState.value > threshold

    AnimatedVisibility(
        visible = isVisible,
        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(250)) + scaleIn(initialScale = 0.8f),
        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(tween(200)) + scaleOut(targetScale = 0.8f),
        modifier = modifier
    ) {
        SmallFloatingActionButton(
            onClick = {
                coroutineScope.launch {
                    scrollState.animateScrollTo(0, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                }
            },
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = CircleShape,
            modifier = Modifier.bounceClick()
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowUp,
                contentDescription = "Scroll to top"
            )
        }
    }
}

/**
 * Scroll to Top Floating Action Button with spring animation for LazyListState.
 */
@Composable
fun ScrollToTopFAB(
    lazyListState: LazyListState,
    modifier: Modifier = Modifier,
    threshold: Int = 3,
    coroutineScope: CoroutineScope = rememberCoroutineScope()
) {
    val isVisible = lazyListState.firstVisibleItemIndex > threshold || lazyListState.firstVisibleItemScrollOffset > 300

    AnimatedVisibility(
        visible = isVisible,
        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(250)) + scaleIn(initialScale = 0.8f),
        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(tween(200)) + scaleOut(targetScale = 0.8f),
        modifier = modifier
    ) {
        SmallFloatingActionButton(
            onClick = {
                coroutineScope.launch {
                    lazyListState.animateScrollToItem(0)
                }
            },
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = CircleShape,
            modifier = Modifier.bounceClick()
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowUp,
                contentDescription = "Scroll to top"
            )
        }
    }
}

/**
 * Dynamic Top Bar Elevation Modifier based on scroll offset.
 */
fun Modifier.elevateOnScroll(
    scrollState: ScrollState,
    maxElevation: Dp = 6.dp
): Modifier = composed {
    val elevation by animateDpAsState(
        targetValue = if (scrollState.value > 10) maxElevation else 0.dp,
        animationSpec = tween(200),
        label = "scrollElevation"
    )
    this.graphicsLayer {
        shadowElevation = elevation.toPx()
    }
}