package com.doin.app.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.doin.app.ui.theme.DoinTheme
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

private const val VISIBLE_WHEEL_ITEMS = 5

/**
 * Native-style three-wheel duration selector (Hours 00–99, Minutes 00–59, Seconds 00–59)
 * with infinite looping, automatic center snapping, 5 visible rows per wheel, gradual edge
 * fading, H/M/S unit labels, and subtle tick haptics respecting device settings.
 */
@Composable
fun DurationWheelPicker(
    hours: Int,
    minutes: Int,
    seconds: Int,
    onDurationChange: (hours: Int, minutes: Int, seconds: Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = DoinTheme.colors
    var currentHours by remember { mutableIntStateOf(hours.coerceIn(0, 99)) }
    var currentMinutes by remember { mutableIntStateOf(minutes.coerceIn(0, 59)) }
    var currentSeconds by remember { mutableIntStateOf(seconds.coerceIn(0, 59)) }

    LaunchedEffect(hours) {
        currentHours = hours.coerceIn(0, 99)
    }
    LaunchedEffect(minutes) {
        currentMinutes = minutes.coerceIn(0, 59)
    }
    LaunchedEffect(seconds) {
        currentSeconds = seconds.coerceIn(0, 59)
    }

    val latestOnDurationChange by rememberUpdatedState(onDurationChange)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceStandard,
        border = BorderStroke(1.dp, colors.dividerSubtle)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            val isCompact = maxWidth < 310.dp
            val density = LocalDensity.current
            val fontScale = density.fontScale.coerceAtLeast(1f)
            val baseRowDp = if (isCompact) 42.dp else 48.dp
            val itemHeight = if (fontScale > 1.25f) baseRowDp * 1.08f else baseRowDp
            val selectedFontSize = when {
                isCompact && fontScale > 1.2f -> 22.sp
                isCompact -> 26.sp
                fontScale > 1.25f -> 27.sp
                else -> 32.sp
            }
            val unselectedFontSize = when {
                isCompact && fontScale > 1.2f -> 16.sp
                isCompact -> 19.sp
                fontScale > 1.25f -> 20.sp
                else -> 22.sp
            }
            val unitFontSize = if (isCompact) 13.sp else 15.sp

            val totalSeconds = (currentHours * 3600L) + (currentMinutes * 60L) + currentSeconds
            val isZeroDuration = totalSeconds == 0L

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight * VISIBLE_WHEEL_ITEMS)
                        .alpha(if (enabled) 1f else 0.6f),
                    contentAlignment = Alignment.Center
                ) {
                    // Center selection highlight band matching DOIN dark & light surfaces
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(itemHeight + 4.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surfaceActive,
                        border = BorderStroke(1.dp, colors.dividerSubtle)
                    ) {}

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (isCompact) 4.dp else 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WheelColumnWithUnit(
                            value = currentHours,
                            itemCount = 100,
                            unitShortLabel = "H",
                            unitAccessibilityName = "Hours",
                            itemHeight = itemHeight,
                            selectedFontSize = selectedFontSize,
                            unselectedFontSize = unselectedFontSize,
                            unitFontSize = unitFontSize,
                            enabled = enabled,
                            onValueChange = { nextH ->
                                if (nextH != currentHours) {
                                    currentHours = nextH
                                    latestOnDurationChange(nextH, currentMinutes, currentSeconds)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )

                        WheelColumnWithUnit(
                            value = currentMinutes,
                            itemCount = 60,
                            unitShortLabel = "M",
                            unitAccessibilityName = "Minutes",
                            itemHeight = itemHeight,
                            selectedFontSize = selectedFontSize,
                            unselectedFontSize = unselectedFontSize,
                            unitFontSize = unitFontSize,
                            enabled = enabled,
                            onValueChange = { nextM ->
                                if (nextM != currentMinutes) {
                                    currentMinutes = nextM
                                    latestOnDurationChange(currentHours, nextM, currentSeconds)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )

                        WheelColumnWithUnit(
                            value = currentSeconds,
                            itemCount = 60,
                            unitShortLabel = "S",
                            unitAccessibilityName = "Seconds",
                            itemHeight = itemHeight,
                            selectedFontSize = selectedFontSize,
                            unselectedFontSize = unselectedFontSize,
                            unitFontSize = unitFontSize,
                            enabled = enabled,
                            onValueChange = { nextS ->
                                if (nextS != currentSeconds) {
                                    currentSeconds = nextS
                                    latestOnDurationChange(currentHours, currentMinutes, nextS)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(
                    text = if (isZeroDuration) {
                        "Set duration above 00:00:00 to start"
                    } else {
                        "Duration · ${DoinFormatters.formatHmsCompact(totalSeconds)}"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = if (isZeroDuration) colors.coral else colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun WheelColumnWithUnit(
    value: Int,
    itemCount: Int,
    unitShortLabel: String,
    unitAccessibilityName: String,
    itemHeight: Dp,
    selectedFontSize: TextUnit,
    unselectedFontSize: TextUnit,
    unitFontSize: TextUnit,
    enabled: Boolean,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DoinTheme.colors
    val view = LocalView.current
    val coroutineScope = rememberCoroutineScope()

    val baseOffset = remember(itemCount) {
        val mid = Int.MAX_VALUE / 2
        mid - (mid % itemCount)
    }
    val initialCenterIndex = remember(itemCount) {
        baseOffset + value.coerceIn(0, itemCount - 1)
    }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (initialCenterIndex - 2).coerceAtLeast(0)
    )
    val flingBehavior = rememberSnapFlingBehavior(
        lazyListState = listState,
        snapPosition = SnapPosition.Center
    )

    val centeredIndex by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) {
                initialCenterIndex
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                visible.minByOrNull { item ->
                    val itemCenter = item.offset + item.size / 2
                    abs(itemCenter - viewportCenter)
                }?.index ?: initialCenterIndex
            }
        }
    }

    val centeredValue = ((centeredIndex % itemCount) + itemCount) % itemCount
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    var lastReportedValue by remember { mutableIntStateOf(value.coerceIn(0, itemCount - 1)) }
    var skipNextHaptic by remember { mutableStateOf(false) }

    LaunchedEffect(centeredValue) {
        if (centeredValue != lastReportedValue) {
            lastReportedValue = centeredValue
            if (skipNextHaptic) {
                skipNextHaptic = false
            } else if (enabled) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            latestOnValueChange(centeredValue)
        }
    }

    LaunchedEffect(value) {
        val clamped = value.coerceIn(0, itemCount - 1)
        if (clamped != centeredValue && !listState.isScrollInProgress) {
            val currentMod = ((centeredIndex % itemCount) + itemCount) % itemCount
            var diff = clamped - currentMod
            if (diff > itemCount / 2) diff -= itemCount
            if (diff < -itemCount / 2) diff += itemCount
            val targetCenter = (centeredIndex + diff).coerceIn(2, Int.MAX_VALUE - 3)
            skipNextHaptic = true
            lastReportedValue = clamped
            listState.scrollToItem((targetCenter - 2).coerceAtLeast(0))
        }
    }

    val formattedSelected = remember(centeredValue) {
        String.format(Locale.US, "%02d", centeredValue)
    }

    Row(
        modifier = modifier
            .height(itemHeight * VISIBLE_WHEEL_ITEMS)
            .semantics {
                contentDescription = "$unitAccessibilityName wheel"
                stateDescription = "$formattedSelected $unitAccessibilityName"
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            userScrollEnabled = enabled,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(if (selectedFontSize <= 26.sp) 46.dp else 56.dp)
                .height(itemHeight * VISIBLE_WHEEL_ITEMS)
        ) {
            items(
                count = Int.MAX_VALUE,
                key = { it }
            ) { index ->
                val itemValue = index % itemCount
                val isSelected = index == centeredIndex
                val label = remember(itemValue) {
                    String.format(Locale.US, "%02d", itemValue)
                }
                val interactionSource = remember { MutableInteractionSource() }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .graphicsLayer {
                            val layoutInfo = listState.layoutInfo
                            val info = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                            if (info != null && info.size > 0) {
                                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                                val itemCenter = info.offset + info.size / 2f
                                val distRows = abs(itemCenter - viewportCenter) / info.size.toFloat()
                                val itemAlpha = when {
                                    distRows <= 0.5f -> lerp(1f, 0.58f, distRows / 0.5f)
                                    distRows <= 1.5f -> lerp(0.58f, 0.28f, distRows - 0.5f)
                                    else -> lerp(0.28f, 0.14f, (distRows - 1.5f).coerceIn(0f, 1f))
                                }
                                val itemScale = lerp(1f, 0.76f, (distRows / 2f).coerceIn(0f, 1f))
                                alpha = itemAlpha
                                scaleX = itemScale
                                scaleY = itemScale
                            }
                        }
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            enabled = enabled && !isSelected,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = "Select $label $unitAccessibilityName",
                            onClick = {
                                coroutineScope.launch {
                                    listState.animateScrollToItem((index - 2).coerceAtLeast(0))
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = if (isSelected) selectedFontSize else unselectedFontSize,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontFeatureSettings = "tnum"
                        ),
                        color = if (isSelected) colors.textPrimary else colors.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(3.dp))

        Text(
            text = unitShortLabel,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = unitFontSize,
                fontWeight = FontWeight.Bold
            ),
            color = colors.limeTextOnSurface,
            maxLines = 1
        )
    }
}
