package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rotalexdev.anything.preview.compose.UiNode
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/*
 * Pickers draw the calendar month / clock for the extracted initial
 * state. When the source gave no state, the declared default applies:
 * current month/time, no selection — the same default the real
 * remember*State functions use. Interaction is not simulated.
 */

@Composable
internal fun RenderDatePickerNode(node: UiNode.DatePicker, modifier: Modifier, onAction: (String) -> Unit) {
    val month = monthOf(node.displayedMonthMillis ?: node.selectedDateMillis)
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        node.children.forEach { RenderComposeNode(it, onAction) }
        CalendarMonth(
            month = month,
            selected = node.selectedDateMillis?.let { dateOf(it) },
            rangeStart = null,
            rangeEnd = null,
        )
    }
}

@Composable
internal fun RenderDateRangePickerNode(node: UiNode.DateRangePicker, modifier: Modifier, onAction: (String) -> Unit) {
    val month = monthOf(
        node.displayedMonthMillis ?: node.selectedStartDateMillis ?: node.selectedEndDateMillis,
    )
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        node.children.forEach { RenderComposeNode(it, onAction) }
        CalendarMonth(
            month = month,
            selected = null,
            rangeStart = node.selectedStartDateMillis?.let { dateOf(it) },
            rangeEnd = node.selectedEndDateMillis?.let { dateOf(it) },
        )
    }
}

private fun dateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

/** Displayed month: source value, else the current month (declared default). */
private fun monthOf(millis: Long?): YearMonth =
    if (millis == null) YearMonth.now(ZoneOffset.UTC) else YearMonth.from(dateOf(millis))

@Composable
private fun CalendarMonth(month: YearMonth, selected: LocalDate?, rangeStart: LocalDate?, rangeEnd: LocalDate?) {
    val locale = Locale.getDefault()
    Text(
        text = "${month.month.getDisplayName(TextStyle.FULL, locale)} ${month.year}",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
    Row(Modifier.fillMaxWidth()) {
        for (day in 1..7) {
            Text(
                text = java.time.DayOfWeek.of(day).getDisplayName(TextStyle.NARROW, locale),
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val first = month.atDay(1)
    val leadingBlanks = first.dayOfWeek.value - 1 // Monday-first grid
    val cells = leadingBlanks + month.lengthOfMonth()
    val rows = (cells + 6) / 7
    for (row in 0 until rows) {
        Row(Modifier.fillMaxWidth()) {
            for (column in 0 until 7) {
                val dayNumber = row * 7 + column - leadingBlanks + 1
                Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                    if (dayNumber in 1..month.lengthOfMonth()) {
                        val date = month.atDay(dayNumber)
                        val isSelected = date == selected || date == rangeStart || date == rangeEnd
                        val inRange = rangeStart != null &&
                            rangeEnd != null &&
                            !date.isBefore(rangeStart) &&
                            !date.isAfter(rangeEnd)
                        if (isSelected) {
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                                Text(
                                    text = dayNumber.toString(),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            Text(
                                text = dayNumber.toString(),
                                color = if (inRange) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                fontWeight = if (inRange) FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RenderTimePickerNode(node: UiNode.TimePicker, modifier: Modifier, onAction: (String) -> Unit) {
    // Declared default when the source gave no state: the current time,
    // like the real rememberTimePickerState default.
    val now = java.time.LocalTime.now()
    val hour = node.hour ?: now.hour
    val minute = node.minute ?: now.minute
    Column(
        modifier.padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        node.children.forEach { RenderComposeNode(it, onAction) }
        if (node.variant == "TimeInput") {
            TimeInputFields(hour, minute, node.is24Hour)
        } else {
            ClockFace(hour, minute)
            Text(
                text = formatTime(hour, minute, node.is24Hour),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private fun formatTime(hour: Int, minute: Int, is24Hour: Boolean): String {
    val minuteText = minute.toString().padStart(2, '0')
    return if (is24Hour) {
        "${hour.toString().padStart(2, '0')}:$minuteText"
    } else {
        val displayHour = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        "$displayHour:$minuteText ${if (hour < 12) "AM" else "PM"}"
    }
}

@Composable
private fun TimeInputFields(hour: Int, minute: Int, is24Hour: Boolean) {
    val displayHour = if (is24Hour) {
        hour
    } else {
        when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TimeField(displayHour.toString().padStart(2, '0'))
        Text(":", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        TimeField(minute.toString().padStart(2, '0'))
        if (!is24Hour) {
            Text(if (hour < 12) "AM" else "PM", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TimeField(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun ClockFace(hour: Int, minute: Int) {
    val faceColor = MaterialTheme.colorScheme.surfaceVariant
    val handColor = MaterialTheme.colorScheme.primary
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(200.dp)) {
        val radius = size.minDimension / 2f
        drawCircle(color = faceColor, radius = radius, center = center)
        for (tick in 0 until 12) {
            val angle = Math.toRadians((tick * 30 - 90).toDouble())
            val outer = Offset(
                center.x + (radius * 0.92f * cos(angle)).toFloat(),
                center.y + (radius * 0.92f * sin(angle)).toFloat(),
            )
            val inner = Offset(
                center.x + (radius * 0.82f * cos(angle)).toFloat(),
                center.y + (radius * 0.82f * sin(angle)).toFloat(),
            )
            drawLine(tickColor, inner, outer, strokeWidth = 3f, cap = StrokeCap.Round)
        }
        val hourAngle = Math.toRadians(((hour % 12) + minute / 60.0) * 30.0 - 90.0)
        drawLine(
            color = handColor,
            start = center,
            end = Offset(
                center.x + (radius * 0.55f * cos(hourAngle)).toFloat(),
                center.y + (radius * 0.55f * sin(hourAngle)).toFloat(),
            ),
            strokeWidth = 8f,
            cap = StrokeCap.Round,
        )
        val minuteAngle = Math.toRadians(minute * 6.0 - 90.0)
        drawLine(
            color = handColor,
            start = center,
            end = Offset(
                center.x + (radius * 0.8f * cos(minuteAngle)).toFloat(),
                center.y + (radius * 0.8f * sin(minuteAngle)).toFloat(),
            ),
            strokeWidth = 5f,
            cap = StrokeCap.Round,
        )
        drawCircle(color = handColor, radius = 8f, center = center)
    }
}
