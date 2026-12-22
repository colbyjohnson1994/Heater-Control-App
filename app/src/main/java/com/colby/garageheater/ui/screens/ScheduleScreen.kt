package com.colby.garageheater.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.colby.garageheater.ui.components.SectionHeader
import com.colby.garageheater.vm.HeaterViewModel

private val DAY_NAMES = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

@Composable
fun ScheduleScreen(
    vm: HeaterViewModel,
    snackbar: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    val schedule by vm.schedule.collectAsState()
    val message by vm.message.collectAsState()

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.clearMessage()
        }
    }

    // Local editable copy of the 7 day-masks (bit h = heater on during hour h)
    var hours by remember { mutableStateOf<List<Long>>(emptyList()) }
    var enabled by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(schedule) {
        schedule?.let {
            if (!loaded) {
                hours = it.hours
                enabled = it.enabled
                loaded = true
            }
        }
    }

    // Vertical scroll: seven day cards plus presets and save must all be
    // reachable on short screens.
    Column(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Card(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Weekly schedule", fontWeight = FontWeight.SemiBold)
                    Text(
                        if (enabled) "Heater follows the grid below" else "Schedule disabled — manual control only",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        SectionHeader("Tap an hour to toggle it on or off", modifier = Modifier.padding(horizontal = 16.dp))

        if (hours.isEmpty()) {
            Text(
                "Loading schedule…",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        } else {
            // One card per day: the hour strip scrolls sideways instead of being
            // squeezed into unreadably thin cells, and each day shows a plain-language
            // summary of its on-hours.
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (d in 0..6) {
                    DayCard(d, hours[d]) { h ->
                        hours = hours.toMutableList().also { it[d] = it[d] xor (1L shl h) }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        SectionHeader("Presets", modifier = Modifier.padding(horizontal = 16.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Weekdays 6a–8p: bits 6..20
            val weekdayMask = (0x001_FFC0L) // bits 6..20 inclusive
            Button(onClick = {
                val list = hours.toMutableList()
                for (d in 1..5) list[d] = weekdayMask
                hours = list
            }) { Text("Weekdays 6a–8p") }
            Button(onClick = {
                val list = hours.toMutableList()
                list[0] = 0L; list[6] = 0L
                hours = list
            }) { Text("Clear weekend") }
            Button(onClick = {
                hours = List(7) { 0L }
            }) { Text("Clear all") }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { vm.applySchedule(enabled, hours) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        ) {
            Text("Save schedule")
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

/** "12a" / "6a" / "12p" / "9p" style label for an hour 0-23 (24 reads as 12p). */
private fun hourLabel(h: Int): String {
    val suffix = if (h < 12) "a" else "p"
    val num = if (h % 12 == 0) 12 else h % 12
    return "$num$suffix"
}

/** Compact plain-language summary of a day-mask, e.g. "6a–8p · 5p–9p". */
private fun summarize(mask: Long): String {
    if (mask == 0L) return "Off all day"
    if (mask == 0xFFFFFFL) return "All day"
    val runs = mutableListOf<Pair<Int, Int>>()
    var start = -1
    for (h in 0..23) {
        val on = (mask and (1L shl h)) != 0L
        if (on && start < 0) start = h
        if (!on && start >= 0) {
            runs.add(start to h)
            start = -1
        }
    }
    if (start >= 0) runs.add(start to 24)
    return runs.joinToString(" · ") { (a, b) -> "${hourLabel(a)}–${hourLabel(b)}" }
}

@Composable
private fun DayCard(day: Int, mask: Long, onToggle: (Int) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(DAY_NAMES[day], fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                    summarize(mask),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            ) {
                for (h in 0..23) {
                    val on = (mask and (1L shl h)) != 0L
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(36.dp, 32.dp)
                                .background(
                                    if (on) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable { onToggle(h) }
                        )
                        // Hour ticks under every third cell keep the strip readable.
                        Text(
                            if (h % 3 == 0) hourLabel(h) else "",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                // Trailing gap so the end of the strip doesn't sit flush
                // against the card edge when scrolled to the right.
                Spacer(modifier = Modifier.width(8.dp))
            }
        }
    }
}