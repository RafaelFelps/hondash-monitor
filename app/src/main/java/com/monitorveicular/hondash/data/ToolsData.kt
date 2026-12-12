package com.monitorveicular.hondash.data

import com.monitorveicular.hondash.domain.FuelEntry
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/** Dados das ferramentas (combustível, estacionamento, medições), cada um num arquivo JSON em [dir]. */
class ToolsData(val dir: File?) {
    val fuel = JsonStore(dir?.let { File(it, "fuel.json") }, ListSerializer(FuelEntry.serializer()), emptyList())

    /** Arquivos que entram no backup. */
    val files: List<File> get() = listOfNotNull(dir).flatMap { d -> listOf("fuel.json").map { File(d, it) } }

    fun reloadAll() { fuel.reload() }
}
