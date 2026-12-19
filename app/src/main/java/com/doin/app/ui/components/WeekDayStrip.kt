package com.doin.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doin.app.model.DoinDate
import com.doin.app.ui.theme.DoinTheme

enum class WeekStripStyle {
    CAPSULE,
    CIRCLE
}

@Composable
fun WeekDayStrip(
    selectedDate: DoinDate,
    dotColorsByDateIso: Map<String, Color>,
    onSelectDate: (DoinDate) -> Unit,
    style: WeekStripStyle,
    modifier: Modifier = Modifier
) {
    val colors = DoinTheme.colors
    val weekDates = selectedDate.weekDates()

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        weekDates.forEach { date ->
            val iso = date.toIsoString()
            val isSelected = date == selectedDate
            val dotColor = dotColorsByDateIso[iso]

            when (style) {
                WeekStripStyle.CAPSULE -> {
                    val containerColor by animateColorAsState(
                        targetValue = if (isSelected) colors.lime else Color.Transparent,
                        animationSpec = tween(durationMillis = 180),
                        label = "capsuleBg"
                    )
                    val letterColor = if (isSelected) colors.onLime else colors.textSecondary
                    val numberColor = if (isSelected) colors.onLime else colors.textPrimary

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minWidth = 44.dp, minHeight = 64.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(containerColor)
                            .clickable(
                                role = Role.Tab,
                                onClick = { onSelectDate(date) }
                            )
                            .semantics {
                                selected = isSelected
                                contentDescription = "${date.fullDayName()} ${date.shortMonthName()} ${date.dayOfMonth}"
                            }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = date.dayOfWeekLetter(),
                            color = letterColor,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = date.dayOfMonth.toString(),
                            color = numberColor,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        if (dotColor != null) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) colors.onLime else dotColor)
                            )
                        } else {
                            Spacer(modifier = Modifier.size(5.dp))
                        }
                    }
                }

                WeekStripStyle.CIRCLE -> {
                    val circleBg by animateColorAsState(
                        targetValue = if (isSelected) colors.lime else Color.Transparent,
                        animationSpec = tween(durationMillis = 180),
                        label = "circleBg"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minWidth = 44.dp, minHeight = 56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(
                                role = Role.Tab,
                                onClick = { onSelectDate(date) }
                            )
                            .semantics {
                                selected = isSelected
                                contentDescription = "${date.fullDayName()} ${date.shortMonthName()} ${date.dayOfMonth}"
                            }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(42.dp)
                                .height(46.dp)
                                .clip(CircleShape)
                                .background(circleBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = date.dayOfWeekLetter(),
                                    color = if (isSelected) colors.onLime else colors.textSecondary,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        letterSpacing = 0.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = date.dayOfMonth.toString(),
                                    color = if (isSelected) colors.onLime else colors.textPrimary,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                        }
                        if (dotColor != null && !isSelected) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        }
                    }
                }
            }
        }
    }
}
