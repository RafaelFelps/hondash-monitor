package com.monitorveicular.hondash

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Serviço em primeiro plano que mantém a conexão com o scanner Hondash.
 * Fica tentando conectar (o scanner fica sempre alimentado no carro); quando a ignição liga,
 * a ECU responde, a gravação começa e os alertas funcionam mesmo com o app fechado.
 */
class TelemetryService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as App
        if (intent?.action == ACTION_STOP) {
            app.settings.update { it.copy(backgroundMode = false) }
            app.repo.disconnect()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        AlertNotifier.createChannels(this)
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
        try {
            ServiceCompat.startForeground(this, NOTIF_ID, build("Procurando o scanner Hondash…"), type)
        } catch (e: Exception) {
            app.repo.log("Não foi possível iniciar em segundo plano: ${e.message}")
            stopSelf(); return START_NOT_STICKY
        }
        if (!app.repo.isActive) app.repo.connect()
        if (!started) {
            started = true
            scope.launch {
                var last = ""
                while (isActive) {
                    val text = statusText(app)
                    if (text != last) {
                        last = text
                        runCatching { NotificationManagerCompat.from(this@TelemetryService).notify(NOTIF_ID, build(text)) }
                    }
                    delay(2000)
                }
            }
        }
        return START_STICKY
    }

    private var started = false

    private fun statusText(app: App): String {
        val s = app.repo.latest.value
        return when (val c = app.repo.connection.value) {
            is ConnectionState.Connected -> {
                val rec = if (app.repo.recording.value != null) " • gravando" else ""
                "${Channel.RPM.format(s?.get(Channel.RPM))} rpm • ${Channel.ECT.format(s?.get(Channel.ECT))} °C • " +
                    "${Channel.BAT.format(s?.get(Channel.BAT))} V$rec"
            }
            is ConnectionState.Connecting -> "Procurando o scanner Hondash…"
            is ConnectionState.Error -> if (c.message.contains("ECU")) "Scanner conectado. Aguardando a ignição." else "Aguardando o carro (scanner fora de alcance)"
            ConnectionState.Disconnected -> "Desconectado"
        }
    }

    private fun build(text: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, TelemetryService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, AlertNotifier.CH_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_gauge)
            .setContentTitle("Monitor Hondash")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, "Parar monitoramento", stop)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object {
        const val NOTIF_ID = 42
        const val ACTION_STOP = "com.monitorveicular.hondash.STOP"

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, TelemetryService::class.java)) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, TelemetryService::class.java))
        }
    }
}
