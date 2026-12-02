package com.monitorveicular.hondash

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Liga o monitoramento depois que o celular reinicia (se o modo segundo plano estiver ativo). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext as App
        if (app.settings.settings.value.backgroundMode) TelemetryService.start(context)
    }
}
