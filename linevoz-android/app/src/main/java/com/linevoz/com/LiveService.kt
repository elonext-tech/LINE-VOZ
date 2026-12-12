package com.linevoz.com

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.launch

/** Serviço em primeiro plano: mantém voz (microfone) e captura de tela (MediaProjection) vivas fora do app. */
class LiveService : Service() {
  override fun onConfigurationChanged(config: android.content.res.Configuration) {
    super.onConfigurationChanged(config)
    Rtc.resizeCapture()
  }

  override fun onBind(i: Intent?): IBinder? = null
  override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
    if (i?.action == "stop") { Rtc.stopShare(); stopSelf(); return START_NOT_STICKY }
    val share = i?.hasExtra("projection") == true
    if (Api.session.isBlank()) {
      stopSelf(id)
      return START_NOT_STICKY
    }
    if (share && i?.getStringExtra("room") != Api.session) return START_NOT_STICKY
    val nm = getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel("live", "Sala ao vivo", NotificationManager.IMPORTANCE_LOW))
    val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
    val n = NotificationCompat.Builder(this, "live").setSmallIcon(android.R.drawable.ic_btn_speak_now).setOngoing(true).setContentIntent(pi)
      .setContentTitle("LineVoz: sala de voz ativa").setContentText("Toque para voltar").build()
    var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
    if (share) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
    if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, type) else startForeground(1, n)
    if (share) { @Suppress("DEPRECATION") val data = i?.getParcelableExtra<Intent>("projection")
      if(data!=null)try{Rtc.startShare(data, i?.getIntExtra("height",720)?:720, i?.getIntExtra("fps",30)?:30)}catch(e:Exception){Rtc.stopShare();Rtc.status.value=e.message?:"Falha na captura"; kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch { runCatching{Api.call("stopShare")} }} }
    return START_NOT_STICKY
  }
  override fun onDestroy() { Rtc.stopShare(); super.onDestroy() }
}
