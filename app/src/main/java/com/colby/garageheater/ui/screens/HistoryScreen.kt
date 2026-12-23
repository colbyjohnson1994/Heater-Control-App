package com.colby.garageheater.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.colby.garageheater.ui.components.BarChart
import com.colby.garageheater.ui.components.ChartSeries
import com.colby.garageheater.ui.components.LineChart
import com.colby.garageheater.ui.components.SectionHeader
import com.colby.garageheater.vm.HeaterViewModel

private fun Float.roundedInt(): Int = kotlin.math.round(this).toInt()

/**
 * Open-Meteo WMO weather code -> emoji, same table as the firmware's web UI,
 * so the app's forecast strip matches what the controller's dashboard shows.
 */
private fun forecastIcon(code: Int): String = when (code) {
    0 -> "☀️"
    in 1..3 -> "⛅"
    in 4..48 -> "🌫️"
    in 49..55 -> "🌦️"
    in 56..65 -> "🌧️"
    in 66..75 -> "❄️"
    in 76..82 -> "🌧️"
    else -> if (code >= 95) "⛈️" else "❓"
}

@Composable
fun HistoryScreen(
    vm: HeaterViewModel,
    modifier: Modifier = Modifier
) {
    val history by vm.history.collectAsState()
    val forecast by vm.forecast.collectAsState()
    val runtime by vm.runtime.collectAsState()

    var rangeHours by remember { mutableStateOf(24) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            for (h in listOf(6, 12, 24)) {
                Button(
                    onClick = { rangeHours = h },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (rangeHours == h) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Text("${h}h")
                }
                Spacer(modifier = Modifier.height(0.dp))
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        SectionHeader("Indoor vs outdoor (last ${rangeHours}h)", modifier = Modifier.padding(horizontal = 16.dp))
        history?.let { h ->
            val total = h.indoor.size
            val from = maxOf(0, total - rangeHours * 12) // 12 samples per hour at 5-min resolution
            val indoor = h.indoor.subList(from, total)
            val outdoor = h.outdoor?.subList(from, total)
            val times = h.times.subList(from, total)

            LineChart(
                series = listOf(
                    ChartSeries("Indoor", indoor, MaterialTheme.colorScheme.primary, filled = true),
                    ChartSeries("Outdoor", outdoor ?: emptyList(), MaterialTheme.colorScheme.secondary, filled = false)
                ),
                timeLabels = times,
                modifier = Modifier.padding(horizontal = 16.dp),
                heightDp = 240f
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        SectionHeader("Forecast (next 12h)", modifier = Modifier.padding(horizontal = 16.dp))
        forecast?.let { f ->
            if (f.temps.isNotEmpty()) {
                LineChart(
                    series = listOf(ChartSeries("Forecast", f.temps, MaterialTheme.colorScheme.secondary, filled = true)),
                    timeLabels = f.hours.map {
                        val hr = it % 12
                        "${if (hr == 0) 12 else hr}${if (it < 12) 'a' else 'p'}"
                    },
                    pointGlyphs = f.codes.map { forecastIcon(it) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    heightDp = 180f
                )
            } else {
                Text(
                    "No forecast available",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        SectionHeader("Heater runtime by hour (today)", modifier = Modifier.padding(horizontal = 16.dp))
        runtime?.let { r ->
            if (r.hourly.isNotEmpty()) {
                BarChart(
                    values = r.hourly,
                    labelFormatter = { i -> "${i}h" },
                    valueFormatter = { v -> if (v >= 60) "${v / 60}m" else "${v}s" },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    heightDp = 160f
                )
            }
            val summary = buildString {
                append("Today: ${r.todaySec / 3600}h ${(r.todaySec % 3600) / 60}m running · ")
                append(String.format("$%.2f", r.todayCost))
                append(" · Lifetime: ${r.totalSec / 3600}h · ")
                append(String.format("$%.2f", r.totalCost))
            }
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}