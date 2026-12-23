package com.colby.garageheater.ui.screens

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation as MaterialPasswordTransformation
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.colby.garageheater.BuildConfig
import com.colby.garageheater.R
import com.colby.garageheater.data.AppSettings
import com.colby.garageheater.ui.components.SectionHeader
import com.colby.garageheater.ui.theme.argbOf
import com.colby.garageheater.ui.theme.onColorFor
import com.colby.garageheater.vm.HeaterViewModel
import com.colby.garageheater.util.Notifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

@Composable
fun SettingsScreen(
    vm: HeaterViewModel,
    settings: AppSettings,
    snackbar: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    val connection by vm.connection.collectAsState()
    val message by vm.message.collectAsState()
    val info by vm.info.collectAsState()
    val accentInt by settings.accentColorFlow.collectAsState()
    val systemAccent by settings.systemAccentFlow.collectAsState()
    val latestRelease by vm.latestRelease.collectAsState()
    val releaseChecked by vm.releaseChecked.collectAsState()

    // Color shown in the icon preview badge: the Material You primary when
    // following the phone's theme, otherwise the picked accent.
    val previewAccent = if (systemAccent && Build.VERSION.SDK_INT >= 31) {
        val ctx = LocalContext.current
        if (isSystemInDarkTheme()) dynamicDarkColorScheme(ctx).primary
        else dynamicLightColorScheme(ctx).primary
    } else {
        Color(accentInt)
    }

    var host by remember { mutableStateOf(settings.host) }
    var user by remember { mutableStateOf(settings.user) }
    var pass by remember { mutableStateOf(settings.pass) }
    var pollInterval by remember { mutableStateOf(settings.pollIntervalSec.toString()) }
    var maxOnText by remember { mutableStateOf(settings.maxOnMinutes.toString()) }
    var bgCheckText by remember { mutableStateOf(settings.bgCheckMinutes.toString()) }

    var kwText by remember { mutableStateOf(String.format("%.1f", settings.heaterKw)) }
    var priceText by remember { mutableStateOf(String.format("%.3f", settings.pricePerKwh)) }

    var showRebootDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var backupJson by remember { mutableStateOf<String?>(null) }

    // Update plumbing: download into cache, then hand the APK to the installer.
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val updateClient = remember { OkHttpClient() }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.clearMessage()
        }
    }

    LaunchedEffect(backupJson) {
        if (backupJson != null) showBackupDialog = true
    }

    // Vertical scroll: the theme-color card made this page taller than any
    // phone screen, so every card must be reachable.
    Column(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        // --- Connection card ---
        SectionHeader("Connection", modifier = Modifier.padding(horizontal = 16.dp))
        Card(modifier = Modifier.padding(horizontal = 16.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                TextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("Host / IP") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text("Password") },
                    visualTransformation = MaterialPasswordTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = pollInterval,
                    onValueChange = { pollInterval = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text("Poll interval (seconds)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            settings.host = host
                            settings.user = user
                            settings.pass = pass
                            val secs = pollInterval.toIntOrNull()?.coerceIn(1, 60) ?: settings.pollIntervalSec
                            settings.pollIntervalSec = secs
                            settings.maxOnMinutes = maxOnText.toIntOrNull()?.coerceIn(5, 480) ?: settings.maxOnMinutes
                            settings.bgCheckMinutes = bgCheckText.toIntOrNull()?.coerceAtLeast(15) ?: settings.bgCheckMinutes
                            vm.onSettingsChanged()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Apply")
                    }
                    Spacer(modifier = Modifier.height(0.dp))
                    TextButton(onClick = { vm.manualRefresh() }) {
                        Text("Test connection")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- Theme color card ---
        SectionHeader("Theme color", modifier = Modifier.padding(horizontal = 16.dp))
        Card(modifier = Modifier.padding(horizontal = 16.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("Accent color", fontWeight = FontWeight.SemiBold)
                Text(
                    "Pick a swatch, or follow your phone's Material You palette " +
                        "(Android 12+). Highlights, charts and the heater glow all " +
                        "adapt to keep contrast readable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                // Live preview of the launcher icon under the chosen accent: the
                // white glyph on an accent-colored rounded tile, the same way the
                // adaptive icon composites. Android never lets an app repaint the
                // real launcher icon at runtime, so this is the in-app mirror.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(previewAccent, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = "Launcher icon preview",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Text(
                        "Your icon, themed live. On Android 13+ phones with themed " +
                            "icons enabled, the launcher also tints the icon's " +
                            "monochrome layer to your phone's theme.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SystemSwatch(selected = systemAccent) {
                        settings.systemAccent = true
                    }
                    for (s in THEME_SWATCHES.take(5)) {
                        ColorSwatch(s, !systemAccent && accentInt == argbOf(s.color)) {
                            settings.systemAccent = false
                            settings.accentColor = argbOf(s.color)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    for (s in THEME_SWATCHES.drop(5)) {
                        ColorSwatch(s, !systemAccent && accentInt == argbOf(s.color)) {
                            settings.systemAccent = false
                            settings.accentColor = argbOf(s.color)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- Update card ---
        SectionHeader("App update", modifier = Modifier.padding(horizontal = 16.dp))
        Card(modifier = Modifier.padding(horizontal = 16.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                InfoRow(
                    "Latest on GitHub",
                    when {
                        latestRelease != null -> "v${latestRelease!!.tag} available"
                        releaseChecked -> "Up to date"
                        else -> "Not checked yet"
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        val rel = vm.latestRelease.value
                        if (rel == null) {
                            vm.checkForUpdates()
                            scope.launch { snackbar.showSnackbar("Checking GitHub for releases…") }
                        } else {
                            scope.launch {
                                // Network + disk work off the main thread: OkHttp
                                // throws NetworkOnMainThreadException otherwise.
                                val file = withContext(Dispatchers.IO) {
                                    val dir = File(context.cacheDir, "updates")
                                    dir.mkdirs()
                                    val target = File(dir, "release-${rel.tag}.apk")
                                    val resp = updateClient.newCall(
                                        Request.Builder().url(rel.apkUrl).build()
                                    ).execute()
                                    if (!resp.isSuccessful) {
                                        snackbar.showSnackbar("Download failed (HTTP ${resp.code})")
                                        return@withContext null
                                    }
                                    target.writeBytes(resp.body?.bytes() ?: ByteArray(0))
                                    target
                                }
                                if (file == null) return@launch
                                snackbar.showSnackbar("Downloaded v${rel.tag} — tap to confirm install")
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.update", file)
                                val intent = Intent(Intent.ACTION_VIEW, uri)
                                intent.setDataAndType(uri, "application/vnd.android.package-archive")
                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                context.startActivity(intent)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (latestRelease != null) "Update to v${latestRelease!!.tag}"
                        else "Check for updates"
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- Alerts & background card ---
        SectionHeader("Alerts & background", modifier = Modifier.padding(horizontal = 16.dp))
        Card(modifier = Modifier.padding(horizontal = 16.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("Notifications", fontWeight = FontWeight.SemiBold)
                Text(
                    "Alerts for: heater left on past the reminder window, setpoint " +
                        "reached for the first time each cycle, garage below freezing, " +
                        "and app updates. Checks also run in the background while the " +
                        "app is closed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = maxOnText,
                    onValueChange = { maxOnText = it.filter { c -> c.isDigit() }.take(3) },
                    label = { Text("Remind me after heater on for (min)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = bgCheckText,
                    onValueChange = { bgCheckText = it.filter { c -> c.isDigit() }.take(3) },
                    label = { Text("Background check interval (min)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Android caps background checks at a 15-minute minimum.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { Notifier.postTest(context) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Send test alert")
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- Energy cost card ---
        SectionHeader("Energy pricing", modifier = Modifier.padding(horizontal = 16.dp))
        Card(modifier = Modifier.padding(horizontal = 16.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    TextField(
                        value = kwText,
                        onValueChange = { kwText = it },
                        label = { Text("Heater kW") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    TextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("$/kWh") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        val kw = kwText.toFloatOrNull() ?: settings.heaterKw
                        val price = priceText.toFloatOrNull() ?: settings.pricePerKwh
                        settings.heaterKw = kw
                        settings.pricePerKwh = price
                        vm.applyCost(kw, price)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save pricing")
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- Actions card ---
        SectionHeader("Controller actions", modifier = Modifier.padding(horizontal = 16.dp))
        Card(modifier = Modifier.padding(horizontal = 16.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Button(onClick = { vm.refreshWeather() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Refresh weather")
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = { showRebootDialog = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Reboot controller")
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = { vm.fetchBackup(onReady = { backupJson = it }) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Export backup (JSON)")
                }
            }
        }

        // --- Device info card ---
        SectionHeader("Device info", modifier = Modifier.padding(horizontal = 16.dp))
        Card(modifier = Modifier.padding(horizontal = 16.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                info?.let { i ->
                    InfoRow("Firmware", i.version)
                    InfoRow("MAC", i.mac)
                    InfoRow("IP", i.ip)
                    InfoRow("Free heap", "${i.heap / 1024} KB")
                    InfoRow("Uptime", i.uptime)
                }
                InfoRow("App version", "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    // --- Dialogs ---
    if (showRebootDialog) {
        AlertDialog(
            onDismissRequest = { showRebootDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    showRebootDialog = false
                    vm.rebootController()
                }) { Text("Reboot") }
            },
            dismissButton = {
                TextButton(onClick = { showRebootDialog = false }) { Text("Cancel") }
            },
            text = { Text("The heater controller will restart. Status will return in a few seconds.") }
        )
    }

    if (showBackupDialog) {
        AlertDialog(
            onDismissRequest = { showBackupDialog = false; backupJson = null },
            confirmButton = {
                TextButton(onClick = { showBackupDialog = false; backupJson = null }) { Text("Close") }
            },
            text = {
                Column {
                    Text(
                        backupJson ?: "",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        )
    }
}

private data class ThemeSwatch(val name: String, val color: Color)

private val THEME_SWATCHES = listOf(
    ThemeSwatch("Orange", Color(0xFFEF6C00)),
    ThemeSwatch("Amber", Color(0xFFF9A825)),
    ThemeSwatch("Red", Color(0xFFE53935)),
    ThemeSwatch("Pink", Color(0xFFEC407A)),
    ThemeSwatch("Purple", Color(0xFF9C27B0)),
    ThemeSwatch("Indigo", Color(0xFF3F51B5)),
    ThemeSwatch("Blue", Color(0xFF29B6F6)),
    ThemeSwatch("Teal", Color(0xFF009688)),
    ThemeSwatch("Green", Color(0xFF43A047)),
    ThemeSwatch("Slate", Color(0xFF789099))
)

@Composable
private fun ColorSwatch(swatch: ThemeSwatch, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(swatch.color, CircleShape)
            .then(
                if (selected) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = swatch.name,
                tint = onColorFor(swatch.color),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * "Follow system theme" option: a gradient tile (wallpaper-palette colors)
 * that opts the app into Material You on Android 12+.
 */
@Composable
private fun SystemSwatch(selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(
                Brush.horizontalGradient(listOf(Color(0xFF00A6AF), Color(0xFF6750A4))),
                CircleShape
            )
            .then(
                if (selected) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = "Follow system theme",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}