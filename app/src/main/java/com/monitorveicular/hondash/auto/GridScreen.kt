package com.monitorveicular.hondash.auto

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.GridItem
import androidx.car.app.model.GridTemplate
import androidx.car.app.model.ItemList
import androidx.car.app.model.Template
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.monitorveicular.hondash.App
import com.monitorveicular.hondash.R
import com.monitorveicular.hondash.TelemetryService
import com.monitorveicular.hondash.model.ConnectionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Grade com os parâmetros escolhidos em Personalizar painel, atualizada uma vez por segundo. */
class GridScreen(carContext: CarContext) : Screen(carContext) {
    private val app = carContext.applicationContext as App
    private var job: Job? = null

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                job = lifecycleScope.launch {
                    // Templates do Android Auto têm limite de atualização: 1 por segundo é suficiente.
                    while (isActive) { invalidate(); delay(1000) }
                }
            }
            override fun onStop(owner: LifecycleOwner) { job?.cancel(); job = null }
        })
    }

    override fun onGetTemplate(): Template {
        val settings = app.settings.settings.value
        val repo = app.repo
        val sample = repo.latest.value
        val alerts = repo.alerts.value
        val alertChannels = alerts.mapNotNull { a -> settings.alertRules.find { it.id == a.id }?.channel }.toSet()
        val cells = AutoGrid.cells(sample, settings.autoTiles, settings.units, alertChannels, alerts.firstOrNull()?.message)

        val list = ItemList.Builder()
        cells.forEach { c ->
            val icon = CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_stat_gauge))
                .setTint(if (c.warn) CarColor.RED else CarColor.DEFAULT).build()
            list.addItem(GridItem.Builder().setTitle(c.title).setText(c.subtitle).setImage(icon, GridItem.IMAGE_TYPE_ICON).build())
        }
        if (cells.isEmpty()) list.setNoItemsMessage("Sem itens")

        val connected = repo.connection.value !is ConnectionState.Disconnected
        val toggle = Action.Builder()
            .setTitle(if (connected) "Desconectar" else "Conectar")
            .setOnClickListener {
                if (connected) { TelemetryService.stop(carContext); repo.disconnect() }
                else if (settings.backgroundMode) TelemetryService.start(carContext) else repo.connect()
                invalidate()
            }.build()

        return GridTemplate.Builder()
            .setTitle(AutoGrid.title(repo.connection.value))
            .setHeaderAction(Action.APP_ICON)
            .setActionStrip(ActionStrip.Builder().addAction(toggle).build())
            .setSingleList(list.build())
            .build()
    }
}
