package com.monitorveicular.hondash.auto

import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.ConnectionState
import com.monitorveicular.hondash.model.TelemetrySample
import com.monitorveicular.hondash.model.UnitPrefs

/** Conteúdo da grade do Android Auto, separado da Car App Library para poder ser testado. */
object AutoGrid {
    data class Cell(val title: String, val subtitle: String, val warn: Boolean)

    /** O Android Auto mostra no máximo 6 itens na grade em boa parte dos carros. */
    const val MAX_CELLS = 6

    fun cells(sample: TelemetrySample?, channels: List<Channel>, units: UnitPrefs, alertChannels: Set<Channel>, alert: String?): List<Cell> {
        val out = ArrayList<Cell>()
        if (alert != null) out += Cell("ALERTA", alert.take(40), true)
        channels.take(MAX_CELLS - out.size).forEach { c ->
            val unit = units.unit(c)
            out += Cell(units.format(c, sample?.get(c)) + if (unit.isNotEmpty()) " $unit" else "", c.label, c in alertChannels)
        }
        return out
    }

    fun title(conn: ConnectionState): String = when (conn) {
        is ConnectionState.Connected -> "Monitor Hondash"
        is ConnectionState.Connecting -> "Conectando…"
        is ConnectionState.Error -> "Aguardando o carro"
        ConnectionState.Disconnected -> "Desconectado"
    }

    val defaults = listOf(Channel.VSS, Channel.RPM, Channel.ECT, Channel.BAT, Channel.O2V, Channel.TPS)
}
