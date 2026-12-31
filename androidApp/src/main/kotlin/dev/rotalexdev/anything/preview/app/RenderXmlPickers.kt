package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rotalexdev.anything.preview.xml.CalendarViewNode
import dev.rotalexdev.anything.preview.xml.DatePickerMode
import dev.rotalexdev.anything.preview.xml.DatePickerNode
import dev.rotalexdev.anything.preview.xml.NumberPickerNode
import dev.rotalexdev.anything.preview.xml.PreviewDate
import dev.rotalexdev.anything.preview.xml.TimePickerMode
import dev.rotalexdev.anything.preview.xml.TimePickerNode
import kotlin.math.cos
import kotlin.math.sin

/**
 * Realistic picker previews: calendar grids from [PreviewDate.weeks], a
 * clock face with hands for the declared time, and selector wheels. A
 * picker with no declared date/time says so instead of inventing "today".
 */

private val MONTH_NAMES = listOf(
    "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
    "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre",
)

/** Weekday initials indexed by Calendar day-of-week (1 = Sunday). */
private val WEEKDAY_INITIALS = listOf("", "D", "L", "M", "X", "J", "V", "S")

@Composable
internal fun RenderDatePicker(node: DatePickerNode, modifier: Modifier) {
    Column(
        modifier.fillMaxWidth()
            .border(1.dp, Color.Gray, RoundedCornerShape(8.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val date = node.date
        if (date == null) {
            Text("DatePicker", fontWeight = FontWeight.Bold)
            Text("Sin fecha declarada (tools:date)", fontSize = 12.sp, color = Color.Gray)
        } else if (node.mode == DatePickerMode.SPINNER) {
            Text(
                "${date.day} de ${MONTH_NAMES[date.month - 1].lowercase()} de ${date.year}",
                fontWeight = FontWeight.Bold,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                WheelColumn(
                    (date.day - 2..date.day + 2).map { day ->
                        day.takeIf { it in 1..date.daysInMonth }?.toString()
                    },
                )
                WheelColumn(
                    (date.month - 2..date.month + 2).map { month ->
                        month.takeIf { it in 1..12 }?.let { MONTH_NAMES[it - 1].take(3) }
                    },
                )
                WheelColumn((date.year - 2..date.year + 2).map { it.toString() })
            }
        } else {
            CalendarGrid(date = date, firstDayOfWeek = 1)
        }
        val range = listOfNotNull(
            node.minDate?.let { "desde ${it.toIsoString()}" },
            node.maxDate?.let { "hasta ${it.toIsoString()}" },
        )
        if (range.isNotEmpty()) {
            Text(range.joinToString(" · "), fontSize = 12.sp, color = Color.Gray)
        }
    }
}

@Composable
internal fun RenderCalendarView(node: CalendarViewNode, modifier: Modifier) {
    Column(
        modifier.fillMaxWidth()
            .border(1.dp, Color.Gray, RoundedCornerShape(8.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val date = node.date
        if (date == null) {
            Text("CalendarView", fontWeight = FontWeight.Bold)
            Text("Sin fecha declarada (android:date)", fontSize = 12.sp, color = Color.Gray)
        } else {
            CalendarGrid(date = date, firstDayOfWeek = node.firstDayOfWeek)
        }
    }
}

/** Month grid with weekday header and the selected day circled. */
@Composable
private fun CalendarGrid(date: PreviewDate, firstDayOfWeek: Int) {
    Text(
        "${MONTH_NAMES[date.month - 1]} ${date.year}",
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
    )
    Row(Modifier.fillMaxWidth()) {
        repeat(7) { index ->
            val weekday = (firstDayOfWeek - 1 + index) % 7 + 1
            Text(
                WEEKDAY_INITIALS[weekday],
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 12.sp,
                color = Color.Gray,
                fontWeight = FontWeight.Bold,
            )
        }
    }
    for (week in date.weeks(firstDayOfWeek)) {
        Row(Modifier.fillMaxWidth()) {
            for (day in week) {
                Box(
                    Modifier.weight(1f).height(40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (day != null) {
                        val selected = day == date.day
                        Box(
                            Modifier.size(36.dp).then(
                                if (selected) {
                                    Modifier.background(Color(0xFF3F51B5), CircleShape)
                                } else {
                                    Modifier
                                },
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                day.toString(),
                                color = if (selected) Color.White else Color.Unspecified,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RenderTimePicker(node: TimePickerNode, modifier: Modifier) {
    Column(
        modifier.fillMaxWidth()
            .border(1.dp, Color.Gray, RoundedCornerShape(8.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val label = node.timeLabel()
        if (label == null) {
            Text("TimePicker", fontWeight = FontWeight.Bold)
            Text("Sin hora declarada (tools:time)", fontSize = 12.sp, color = Color.Gray)
        } else {
            Text(label, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            if (node.mode == TimePickerMode.SPINNER) {
                Row(horizontalArrangement = Arrangement.SpaceEvenly) {
                    WheelColumn(
                        ((node.hour12 ?: 12) - 2..(node.hour12 ?: 12) + 2).map { hour ->
                            ((hour + 11) % 12 + 1).toString()
                        },
                    )
                    WheelColumn(
                        ((node.minute ?: 0) - 2..(node.minute ?: 0) + 2).map { minute ->
                            "%02d".format(((minute % 60) + 60) % 60)
                        },
                    )
                    if (!node.is24HourView) {
                        WheelColumn(
                            listOf(null, null, if (node.isPm == true) "PM" else "AM", null, null),
                        )
                    }
                }
            } else {
                ClockFace(hour = node.hour ?: 0, minute = node.minute ?: 0)
            }
        }
    }
}

/** Analog clock face with hour/minute hands at the declared time. */
@Composable
private fun ClockFace(hour: Int, minute: Int) {
    val faceSize = 240.dp
    Box(Modifier.size(faceSize)) {
        Canvas(Modifier.size(faceSize)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f
            drawCircle(Color(0xFFE8EAF6), radius = radius, center = center)
            // Minute ticks.
            repeat(60) { tick ->
                val angle = Math.toRadians(tick * 6.0 - 90.0)
                val outer = radius * 0.96f
                val inner = radius * if (tick % 5 == 0) 0.88f else 0.93f
                drawLine(
                    color = Color.Gray,
                    start = Offset(
                        center.x + (cos(angle) * inner).toFloat(),
                        center.y + (sin(angle) * inner).toFloat(),
                    ),
                    end = Offset(
                        center.x + (cos(angle) * outer).toFloat(),
                        center.y + (sin(angle) * outer).toFloat(),
                    ),
                    strokeWidth = if (tick % 5 == 0) 3f else 1.5f,
                )
            }
            val minuteAngle = Math.toRadians(minute * 6.0 - 90.0)
            val hourAngle = Math.toRadians(((hour % 12) + minute / 60.0) * 30.0 - 90.0)
            drawLine(
                color = Color(0xFF3F51B5),
                start = center,
                end = Offset(
                    center.x + (cos(hourAngle) * radius * 0.52).toFloat(),
                    center.y + (sin(hourAngle) * radius * 0.52).toFloat(),
                ),
                strokeWidth = 10f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color(0xFF3F51B5),
                start = center,
                end = Offset(
                    center.x + (cos(minuteAngle) * radius * 0.78).toFloat(),
                    center.y + (sin(minuteAngle) * radius * 0.78).toFloat(),
                ),
                strokeWidth = 6f,
                cap = StrokeCap.Round,
            )
            drawCircle(Color(0xFF3F51B5), radius = 8f, center = center)
        }
        // Hour numbers around the face.
        for (number in 1..12) {
            val angle = Math.toRadians(number * 30.0 - 90.0)
            val distance = 96f
            Text(
                number.toString(),
                modifier = Modifier
                    .offset(
                        x = (120f + cos(angle).toFloat() * distance - 10f).dp,
                        y = (120f + sin(angle).toFloat() * distance - 10f).dp,
                    )
                    .width(20.dp),
                textAlign = TextAlign.Center,
                fontSize = 14.sp,
                color = Color.DarkGray,
            )
        }
    }
}

@Composable
internal fun RenderNumberPicker(node: NumberPickerNode, modifier: Modifier) {
    Column(
        modifier.width(96.dp)
            .border(1.dp, Color.Gray, RoundedCornerShape(8.dp))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WheelColumn(node.visibleValues().map { it?.toString() })
    }
}

/**
 * Selector wheel: values fade with distance from the centered selection,
 * which sits between two divider lines. `null` entries are blank slots.
 */
@Composable
private fun WheelColumn(values: List<String?>) {
    val center = values.size / 2
    Column(
        Modifier.width(72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        values.forEachIndexed { index, value ->
            if (index == center) HorizontalDivider(color = Color(0xFF3F51B5))
            Text(
                value ?: "",
                modifier = Modifier
                    .height(36.dp)
                    .alpha(
                        when (kotlin.math.abs(index - center)) {
                            0 -> 1f
                            1 -> 0.55f
                            else -> 0.3f
                        },
                    )
                    .padding(top = 6.dp),
                fontSize = if (index == center) 20.sp else 16.sp,
                fontWeight = if (index == center) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center,
            )
            if (index == center) HorizontalDivider(color = Color(0xFF3F51B5))
        }
    }
}
