package com.colby.garageheater.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.colby.garageheater.data.AppSettings
import com.colby.garageheater.data.ConnectionState
import com.colby.garageheater.ui.screens.DashboardScreen
import com.colby.garageheater.ui.screens.HistoryScreen
import com.colby.garageheater.ui.screens.ScheduleScreen
import com.colby.garageheater.ui.screens.SettingsScreen
import com.colby.garageheater.vm.HeaterViewModel

private data class Tab(val label: String, val icon: ImageVector, val title: String)

private val TABS = listOf(
    Tab("Dashboard", Icons.Default.Dashboard, "Garage Heater"),
    Tab("History", Icons.Default.ShowChart, "Temperature History"),
    Tab("Schedule", Icons.Default.CalendarToday, "Weekly Schedule"),
    Tab("Settings", Icons.Default.Settings, "Settings")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppShell(
    vm: HeaterViewModel,
    settings: AppSettings,
    navSignal: MutableState<String?> = mutableStateOf(null)
) {
    var selected by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val connection by vm.connection.collectAsState()

    // Notification taps deliver a target tab here; jump to it and clear.
    LaunchedEffect(navSignal.value) {
        val target = navSignal.value ?: return@LaunchedEffect
        selected = when (target) {
            "settings" -> 3
            else -> 0
        }
        navSignal.value = null
    }

    val tab = TABS[selected]

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tab.title) },
                actions = {
                    ConnectionDot(connection)
                    IconButton(onClick = { vm.manualRefresh() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        },
        bottomBar = {
            BottomBar(selected) { selected = it }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        val mod = Modifier.padding(padding)
        when (selected) {
            0 -> DashboardScreen(vm, snackbarHostState, mod)
            1 -> HistoryScreen(vm, mod)
            2 -> ScheduleScreen(vm, snackbarHostState, mod)
            3 -> SettingsScreen(vm, settings, snackbarHostState, mod)
        }
    }
}

@Composable
private fun ConnectionDot(connection: ConnectionState) {
    val color = when (connection) {
        ConnectionState.CONNECTED -> Color(0xFF66BB6A)
        ConnectionState.CONNECTING, ConnectionState.RECONNECTING -> Color(0xFFFB8C00)
        ConnectionState.ERROR -> Color(0xFFE53935)
    }
    Box(
        modifier = Modifier
            .padding(end = 8.dp)
            .size(10.dp)
            .background(color, androidx.compose.foundation.shape.CircleShape)
    )
}

@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(64.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TABS.forEachIndexed { i, t ->
                Column(
                    modifier = Modifier
                        .clickable { onSelect(i) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        t.icon,
                        contentDescription = t.label,
                        tint = if (i == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        t.label,
                        fontSize = 11.sp,
                        color = if (i == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}