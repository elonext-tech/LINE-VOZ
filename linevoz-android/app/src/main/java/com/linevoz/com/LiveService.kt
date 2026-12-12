package com.linevoz.com

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

class LiveService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        if (intent?.action == "stop") {
            Rtc.stopShare()
            stopSelf()
            return START_NOT_STICKY
        }

        val share = intent?.hasExtra("projection") == true

        val manager = getSystemService(
            NotificationManager::class.java
        )

        manager.createNotificationChannel(
            NotificationChannel(
                "live",
                "Sala ao vivo",
                NotificationManager.IMPORTANCE_LOW
            )
        )

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, "live")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setContentTitle(
                if (share) "LineVoz: compartilhando tela"
                else "LineVoz: sala de voz ativa"
            )
            .setContentText("Toque para voltar")
            .build()

        var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE

        if (share) {
            type = type or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        }

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, notification, type)
        } else {
            startForeground(1, notification)
        }

        if (share) {

            @Suppress("DEPRECATION")
            val data = intent?.getParcelableExtra<Intent>(
                "projection"
            )

            if (data != null) {
                Rtc.startShare(
                    data,
                    intent.getIntExtra("height", 720),
                    intent.getIntExtra("fps", 30)
                )
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        Rtc.stopShare()
        super.onDestroy()
    }
}
