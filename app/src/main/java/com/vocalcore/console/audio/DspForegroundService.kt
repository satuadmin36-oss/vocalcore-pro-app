package com.vocalcore.console.audio

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.vocalcore.console.R

class DspForegroundService : Service() {
    companion object {
        private const val CHANNEL_ID = "vocalcore_dsp_live"
        private const val NOTIF_ID = 1048
    }

    override fun onCreate() {
        super.onCreate()
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasMic) {
            stopSelf()
            return
        }

        try {
            val mgr = getSystemService(NotificationManager::class.java)
            if (mgr != null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "VocalCore Live DSP Engine",
                    NotificationManager.IMPORTANCE_LOW
                )
                mgr.createNotificationChannel(ch)
            }

            val notification = Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("VocalCore Broadcast Console")
                .setContentText("48kHz Low-Latency USB OTG Vocal DSP Active")
                .setSmallIcon(R.drawable.ic_console_mic)
                .setOngoing(true)
                .build()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        } catch (_: Throwable) {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
