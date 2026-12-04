package com.vocalcore.console.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

class DspForegroundService : Service() {
    companion object {
        private const val CHANNEL_ID = "vocalcore_dsp_live"
        private const val NOTIF_ID = 1048
    }

    override fun onCreate() {
        super.onCreate()
        val mgr = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(
            CHANNEL_ID,
            "VocalCore Live DSP Engine",
            NotificationManager.IMPORTANCE_LOW
        )
        mgr.createNotificationChannel(ch)

        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("VocalCore Broadcast Console")
            .setContentText("48kHz Low-Latency USB OTG Vocal DSP Active")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null
}
