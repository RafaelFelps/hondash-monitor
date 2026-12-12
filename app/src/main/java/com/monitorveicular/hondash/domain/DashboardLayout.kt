package com.monitorveicular.hondash.domain

import com.monitorveicular.hondash.model.Channel
import kotlinx.serialization.Serializable

@Serializable
enum class GaugeStyle(val label: String) { ARC("Conta-giros"), DIGITAL("Digital"), HIDDEN("Sem mostrador") }

@Serializable
enum class TileSize(val label: String, val valueSp: Int, val padDp: Int) {
    COMPACT("Compacto", 20, 9), NORMAL("Normal", 26, 12), LARGE("Grande", 34, 14)
}

/** Como o Painel é montado: mostrador principal, indicadores e blocos de valores. */
@Serializable
data class DashboardLayout(
    val tiles: List<Channel> = defaultTiles,
    val columns: Int = 2,
    val tileSize: TileSize = TileSize.NORMAL,
    val showTileBar: Boolean = true,
    /** Esconde blocos de parâmetros que a ECU não informa. */
    val hideMissing: Boolean = true,
    val gaugeStyle: GaugeStyle = GaugeStyle.ARC,
    /** Número grande no centro do mostrador. */
    val mainValue: Channel = Channel.VSS,
    /** Número menor embaixo dele. */
    val secondaryValue: Channel = Channel.RPM,
    val gaugeMaxRpm: Float = 9000f,
    val showFlags: Boolean = true,
) {
    fun toggle(c: Channel) = copy(tiles = if (c in tiles) tiles - c else tiles + c)

    /** Move o bloco [c] uma posição para cima (-1) ou para baixo (+1). */
    fun move(c: Channel, delta: Int): DashboardLayout {
        val i = tiles.indexOf(c); val j = i + delta
        if (i < 0 || j !in tiles.indices) return this
        val l = tiles.toMutableList(); l[i] = l[j]; l[j] = c
        return copy(tiles = l)
    }

    companion object {
        val defaultTiles = listOf(Channel.ECT, Channel.IAT, Channel.TPS, Channel.MAP, Channel.AFR, Channel.O2V, Channel.BAT, Channel.IGN,
            Channel.STFT, Channel.LTFT, Channel.INJ, Channel.IAC, Channel.CAM, Channel.LOAD)
        val selectable = Channel.entries.filter { it != Channel.GEAR }
    }
}
