package com.monitorveicular.hondash.auto

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator

/**
 * Android Auto: mostra uma grade simples com os valores do carro na multimídia.
 * O app é instalado fora da Play Store, então aceita qualquer host do Android Auto
 * (é preciso ativar "Fontes desconhecidas" nas configurações de desenvolvedor do Android Auto).
 */
class HondashCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = GridScreen(carContext)
    }
}
