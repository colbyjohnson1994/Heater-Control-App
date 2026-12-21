package com.colby.garageheater

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.colby.garageheater.data.AppSettings
import com.colby.garageheater.ui.AppShell
import com.colby.garageheater.ui.theme.GarageHeaterTheme
import com.colby.garageheater.vm.HeaterViewModel

class MainActivity : ComponentActivity() {

    private lateinit var settings: AppSettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = AppSettings(applicationContext)

        val vm = ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    HeaterViewModel(application, settings) as T
            }
        )[HeaterViewModel::class.java]

        setContent {
            GarageHeaterTheme {
                AppShell(vm, settings)
            }
        }
    }
}