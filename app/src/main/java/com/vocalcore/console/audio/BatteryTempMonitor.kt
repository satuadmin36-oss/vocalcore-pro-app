package com.vocalcore.console.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class BatteryTempMonitor(private val context: Context) {
    private val _tempCelsius = MutableStateFlow(32.5f)
    val tempCelsius: StateFlow<Float> = _tempCelsius.asStateFlow()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val rawTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 325) ?: 325
            _tempCelsius.value = rawTenths / 10f
        }
    }

    fun start() {
        runCatching {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val sticky = ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            if (sticky != null) {
                val rawTenths = sticky.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 325)
                _tempCelsius.value = rawTenths / 10f
            }
        }
    }

    fun stop() {
        runCatching { context.unregisterReceiver(receiver) }
    }
}
