package com.colby.garageheater

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.colby.garageheater.data.AppSettings
import com.colby.garageheater.ui.AppShell
import com.colby.garageheater.ui.theme.GarageHeaterTheme
import com.colby.garageheater.vm.HeaterViewModel

class MainActivity : ComponentActivity() {

    companion object {
        /** Extra carried by notification PendingIntents: tab to open on tap. */
        const val EXTRA_NAV_TAB = "navigate_tab"
    }

    private lateinit var settings: AppSettings

    /** Signal from onCreate/onNewIntent that AppShell should jump tabs. */
    private val navSignal = mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        navSignal.value = intent.getStringExtra(EXTRA_NAV_TAB)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = AppSettings(applicationContext)
        navSignal.value = intent.getStringExtra(EXTRA_NAV_TAB)

        // Android 13+ gates notifications behind a runtime permission; ask once
        // on first launch so heater alerts can actually be shown.
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val vm = ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    HeaterViewModel(application, settings) as T
            }
        )[HeaterViewModel::class.java]

        setContent {
            val accentInt by settings.accentColorFlow.collectAsState()
            val systemAccent by settings.systemAccentFlow.collectAsState()
            GarageHeaterTheme(accent = Color(accentInt), followSystem = systemAccent) {
                AppShell(vm, settings, navSignal)
            }
        }
    }
}