package com.monitorveicular.hondash

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.monitorveicular.hondash.data.SettingsStore
import com.monitorveicular.hondash.data.TelemetryRepository
import com.monitorveicular.hondash.domain.ActiveAlert
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Som, vibração e notificação de alerta, funcionando com o app aberto ou em segundo plano. */
class AlertNotifier(private val context: Context, private val repo: TelemetryRepository, private val settings: SettingsStore) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val tone by lazy { runCatching { ToneGenerator(AudioManager.STREAM_ALARM, 100) }.getOrNull() }
    /** Bipe da troca de marcha no canal de mídia, para sair no som do carro. */
    private val shiftTone by lazy { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 100) }.getOrNull() }

    fun start() {
        createChannels(context)
        scope.launch { repo.alertEvents.collect { fire(it) } }
        scope.launch { repo.dtcEvents.collect { list ->
            val text = list.joinToString("\n") { "${it.code}: ${it.description}" }
            fire(ActiveAlert("dtc_" + list.joinToString("_") { it.code }, "Novo código de falha na ECU\n$text", null, System.currentTimeMillis(),
                critical = list.any { !it.pending }))
        } }
        scope.launch {
            repo.shiftEvents.collect {
                val s = settings.settings.value
                if (s.shiftLightEnabled && s.shiftLightSound) shiftTone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 180)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun fire(a: ActiveAlert) {
        val s = settings.settings.value
        if (s.alertSound) tone?.startTone(if (a.critical) ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD else ToneGenerator.TONE_PROP_BEEP2, 900)
        if (s.alertVibration) context.getSystemService(Vibrator::class.java)?.vibrate(
            VibrationEffect.createWaveform(if (a.critical) longArrayOf(0, 400, 150, 400, 150, 400) else longArrayOf(0, 250), -1))
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, CH_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_gauge)
            .setContentTitle(if (a.critical) "Alerta do motor" else "Aviso do carro")
            .setContentText(a.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(a.message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(context).notify(a.id.hashCode(), n)
    }

    companion object {
        const val CH_ALERTS = "alertas"
        const val CH_SERVICE = "conexao"

        fun createChannels(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(NotificationChannel(CH_ALERTS, "Alertas do motor", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Temperatura, rotação, bateria, mistura e luz de injeção"
                enableVibration(true)
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            })
            nm.createNotificationChannel(NotificationChannel(CH_SERVICE, "Conexão com o carro", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Mostra que o app está monitorando o carro em segundo plano"
                setShowBadge(false)
            })
        }
    }
}
