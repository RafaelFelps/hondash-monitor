package com.monitorveicular.hondash.source

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Conexão Bluetooth clássico SPP com fallbacks (alguns módulos HC-05/HC-06 só aceitam
 * socket inseguro ou o canal RFCOMM 1 direto).
 */
class BluetoothLink private constructor(val socket: BluetoothSocket, val device: BluetoothDevice) {
    val input: InputStream = socket.inputStream
    val output: OutputStream = socket.outputStream

    fun close() { runCatching { socket.close() } }

    val name: String @SuppressLint("MissingPermission") get() = runCatching { device.name }.getOrNull() ?: device.address

    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

        @SuppressLint("MissingPermission")
        fun open(adapter: BluetoothAdapter?, address: String, log: (String) -> Unit): BluetoothLink {
            val bt = adapter ?: throw IOException("Bluetooth indisponível neste aparelho")
            if (!bt.isEnabled) throw IOException("Bluetooth desligado")
            if (address.isBlank()) throw IOException("Escolha o scanner em Ajustes")
            val device = bt.getRemoteDevice(address)
            runCatching { bt.cancelDiscovery() }
            val attempts = listOf<Pair<String, () -> BluetoothSocket>>(
                "SPP seguro" to { device.createRfcommSocketToServiceRecord(SPP_UUID) },
                "SPP inseguro" to { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) },
                "RFCOMM canal 1" to {
                    device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType).invoke(device, 1) as BluetoothSocket
                },
            )
            var last: Exception? = null
            for ((label, make) in attempts) {
                try {
                    log("Conectando por $label…")
                    val s = make()
                    s.connect()
                    log("Bluetooth conectado ($label)")
                    return BluetoothLink(s, device)
                } catch (e: Exception) {
                    log("$label falhou: ${e.message}")
                    last = e
                }
            }
            throw IOException("Não conectou ao scanner: ${last?.message ?: "sem resposta"}. Ele está ligado no carro e fora de outro app?")
        }

        /** Procura o scanner Hondash entre os pareados ("OBD" nas versões V2-V4, "HONDASH" na V1). */
        @SuppressLint("MissingPermission")
        fun findHondash(adapter: BluetoothAdapter?): BluetoothDevice? = runCatching {
            adapter?.bondedDevices?.firstOrNull { d -> d.name?.trim()?.uppercase() in setOf("OBD", "HONDASH") }
                ?: adapter?.bondedDevices?.firstOrNull { d -> d.name?.uppercase()?.contains("OBD") == true || d.name?.uppercase()?.contains("HONDASH") == true }
        }.getOrNull()
    }
}
