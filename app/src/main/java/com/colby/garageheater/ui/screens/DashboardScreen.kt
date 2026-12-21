package com.colby.garageheater.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Power
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.colby.garageheater.data.ConnectionState
import com.colby.garageheater.ui.components.HeatGlowCard
import com.colby.garageheater.ui.components.SectionHeader
import com.colby.garageheater.ui.components.StatCard
import com.colby.garageheater.ui.components.StatusPill
import com.colby.garageheater.vm.HeaterViewModel

private fun formatRuntime(sec: Long): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

private fun Float.roundedInt(): Int = kotlin.math.round(this).toInt()

@Composable
fun DashboardScreen(
    vm: HeaterViewModel,
    snackbar: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    val status by vm.status.collectAsState()
    val weather by vm.weather.collectAsState()
    val runtime by vm.runtime.collectAsState()
    val connection by vm.connection.collectAsState()
    val error by vm.lastError.collectAsState()
    val message by vm.message.collectAsState()

    // Show transient command feedback as a snackbar, then clear it.
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.clearMessage()
        }
    }

    val connected = connection == ConnectionState.CONNECTED || connection == ConnectionState.RECONNECTING
    val heating = status?.relay == true
    val enabled = status?.enabled == true

    // Local slider state, synced from device unless the user is editing
    var spLocal by remember { mutableFloatStateOf(50f) }
    var histLocal by remember { mutableFloatStateOf(3f) }
    var dirty by remember { mutableStateOf(false) }
    LaunchedEffect(status?.sp, status?.hist) {
        if (!dirty) {
            status?.let { spLocal = it.sp.toFloat(); histLocal = it.hist.toFloat() }
        }
    }

    val powerColor by animateColorAsState(
        targetValue = if (heating) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
        label = "powerColor"
    )

    // Vertical scroll: on short screens the lower tiles must stay reachable.
    Column(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        // Device clock / location line
        status?.let { s ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.dateLine, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text(s.timeLine, style = MaterialTheme.typography.bodySmall)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        HeatGlowCard(
            temp = status?.temp,
            sp = status?.sp ?: 50,
            hist = status?.hist ?: 3,
            heating = heating,
            connected = connected,
            estMin = status?.estMin ?: -1,
            rate = status?.rate ?: 0f,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Button(
                onClick = { vm.toggleHeater() },
                enabled = connected,
                colors = ButtonDefaults.buttonColors(containerColor = powerColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Power, contentDescription = "Power")
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (enabled) "Turn Heater Off" else "Turn Heater On",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Weather strip
        Card(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    weather?.icon ?: "❓",
                    fontSize = 28.sp,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        weather?.let { "${it.temp.roundedInt()}°F outdoor" } ?: "Outdoor: --",
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        weather?.condition ?: "Weather unavailable",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    weather?.let { "${it.humidity}% RH" } ?: "",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        SectionHeader("Control", modifier = Modifier.padding(horizontal = 16.dp))
        Card(modifier = Modifier.padding(horizontal = 16.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("Setpoint: ${spLocal.roundedInt()}°F", fontWeight = FontWeight.SemiBold)
                Slider(
                    value = spLocal,
                    onValueChange = { dirty = true; spLocal = it },
                    valueRange = 35f..80f
                )
                Text("Hysteresis band: ±${histLocal.roundedInt()}°F", fontWeight = FontWeight.SemiBold)
                Slider(
                    value = histLocal,
                    onValueChange = { dirty = true; histLocal = it },
                    valueRange = 1f..10f
                )
                Button(
                    onClick = {
                        vm.applySetpoint(spLocal.roundedInt(), histLocal.roundedInt())
                        dirty = false
                    },
                    enabled = connected,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Apply setpoint")
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Auto-shutdown only applies while the heater is enabled; hide the whole
        // section otherwise, the same way the firmware's own web UI does.
        if (enabled) {
            SectionHeader("Auto-shutdown", modifier = Modifier.padding(horizontal = 16.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val options = listOf(0, 15, 30, 60, 120)
                for (min in options) {
                    Button(
                        onClick = { vm.setShutdown(min) },
                        enabled = connected,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (min == 0) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text(if (min == 0) "Off" else "${min}m")
                    }
                }
            }
            status?.let { s ->
                if (s.shutdownRemainSec > 0) {
                    Text(
                        "Shutting off in ${s.shutdownRemainSec / 60} min ${s.shutdownRemainSec % 60} sec",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        SectionHeader("Today & lifetime", modifier = Modifier.padding(horizontal = 16.dp))
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard(
                    title = "Runtime today",
                    value = runtime?.let { formatRuntime(it.todaySec) } ?: "--",
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = "Cost today",
                    value = runtime?.let { String.format("$%.2f", it.todayCost) } ?: "--",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard(
                    title = "Lifetime runtime",
                    value = runtime?.let { formatRuntime(it.totalSec) } ?: "--",
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = "Lifetime cost",
                    value = runtime?.let { String.format("$%.2f", it.totalCost) } ?: "--",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Connection / error banner
        if (!connected) {
            Card(modifier = Modifier.padding(horizontal = 16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = if (connection == ConnectionState.CONNECTING) "CONNECTING…" else "OFFLINE",
                        color = Color(0xFF9E9E9E)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        error ?: "Waiting for controller…",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}