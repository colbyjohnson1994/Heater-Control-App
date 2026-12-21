package com.colby.garageheater.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.unit.dp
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

    Column(modifier = modifier.fillMaxWidth()) {
        Card(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Weekly schedule", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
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

        SectionHeader("Tap cells to set on-hours (24h per day)", modifier = Modifier.padding(horizontal = 16.dp))

        if (hours.isEmpty()) {
            Text(
                "Loading schedule…",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        } else {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                for (d in 0..6) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                    ) {
                        Text(
                            DAY_NAMES[d],
                            modifier = Modifier.padding(end = 6.dp),
                            style = MaterialTheme.typography.bodySmall
                        )
                        for (h in 0..23) {
                            val on = (hours[d] and (1L shl h)) != 0L
                            val cellColor = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(24.dp)
                                    .background(cellColor)
                                    .clickable {
                                        hours = hours.toMutableList().also {
                                            it[d] = it[d] xor (1L shl h)
                                        }
                                    }
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        SectionHeader("Presets", modifier = Modifier.padding(horizontal = 16.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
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