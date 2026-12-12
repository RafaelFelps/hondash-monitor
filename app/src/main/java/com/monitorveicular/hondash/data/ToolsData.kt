package com.monitorveicular.hondash.data

import com.monitorveicular.hondash.domain.FuelEntry
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/** Dados das ferramentas (combustível, estacionamento, medições), cada um num arquivo JSON em [dir]. */
class ToolsData(val dir: File?) {
    val fuel = JsonStore(dir?.let { File(it, "fuel.json") }, ListSerializer(FuelEntry.serializer()), emptyList())
    val performance = JsonStore(dir?.let { File(it, "performance.json") }, ListSerializer(com.monitorveicular.hondash.domain.PerfResult.serializer()), emptyList())
    val parking = JsonStore(dir?.let { File(it, "parking.json") }, ListSerializer(com.monitorveicular.hondash.domain.ParkingSpot.serializer()), emptyList())

    /** Arquivos que entram no backup. */
    val files: List<File> get() = listOfNotNull(dir).flatMap { d -> listOf("fuel.json", "parking.json", "performance.json").map { File(d, it) } }

    fun reloadAll() { fuel.reload(); parking.reload(); performance.reload() }
}
