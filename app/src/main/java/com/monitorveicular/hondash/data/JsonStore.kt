package com.monitorveicular.hondash.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** Valor salvo num arquivo JSON e exposto como StateFlow. Sem arquivo (testes/prévias) fica só em memória. */
class JsonStore<T>(private val file: File?, private val serializer: KSerializer<T>, private val default: T) {
    private val _value = MutableStateFlow(load())
    val value: StateFlow<T> = _value

    private fun load(): T = file?.takeIf { it.exists() }
        ?.let { runCatching { json.decodeFromString(serializer, it.readText()) }.getOrNull() } ?: default

    @Synchronized
    fun update(transform: (T) -> T) {
        val next = transform(_value.value)
        _value.value = next
        file?.let { f -> runCatching { f.parentFile?.mkdirs(); f.writeText(json.encodeToString(serializer, next)) } }
    }

    fun set(v: T) = update { v }

    /** Relê o arquivo (depois de restaurar um backup). */
    fun reload() { _value.value = load() }

    companion object {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}
