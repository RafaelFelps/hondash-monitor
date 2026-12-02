package com.monitorveicular.hondash.source

import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.Dtc
import com.monitorveicular.hondash.model.Flag
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Protocolo de diagnóstico Honda PGM-FI (linha K, 9600 baud) usado pelas ECUs OBD1/OBD2A/OBD2B
 * de 1992-2001 no conector DLC de 3 ou 5 pinos. O scanner Hondash ("OBD", PIN 1234) faz a ponte
 * Bluetooth SPP <-> linha K.
 *
 * Pedido de leitura de memória:  20 05 <endereço> <qtd> <checksum>
 * Resposta da ECU:               00 <qtd+3> <dados...> <checksum>
 * checksum = 0x100 - soma dos bytes anteriores (8 bits).
 * Como a linha K é de fio único, o eco do pedido pode aparecer antes da resposta.
 *
 * Endereços e fórmulas conferidos com projetos abertos (kerpz/ArduinoHondaOBD,
 * fedorenkoalex/CIVP30OBD_BT, mr-sneezy/ArduinoHondaOBD1_to_OBD2_BT).
 */
object HondaDlcProtocol {
    const val ROW_LEN = 0x10
    val dataRows = listOf(0x00, 0x10, 0x20)
    val dtcRows = listOf(0x40, 0x50)

    /** Sequência de inicialização das ECUs OBD2A/2B (ignorada pelas OBD1). */
    val obd2Init = byteArrayOf(0x68, 0x6a, 0xf5.toByte(), 0xaf.toByte(), 0xbf.toByte(), 0xb3.toByte(),
        0xb2.toByte(), 0xc1.toByte(), 0xdb.toByte(), 0xb3.toByte(), 0xe9.toByte())

    fun checksum(bytes: IntArray, count: Int = bytes.size): Int {
        var sum = 0
        for (i in 0 until count) sum += bytes[i]
        return (0x100 - (sum and 0xFF)) and 0xFF
    }

    fun readRequest(address: Int, length: Int): ByteArray {
        val b = intArrayOf(0x20, 0x05, address and 0xFF, length and 0xFF)
        return (b + checksum(b)).map { it.toByte() }.toByteArray()
    }

    /** Comando de reset da ECU: apaga os códigos de falha e os aprendizados (correção longa, marcha lenta). */
    fun resetRequest(): ByteArray {
        val b = intArrayOf(0x21, 0x04, 0x01, 0x00)
        return (b + checksum(b)).map { it.toByte() }.toByteArray()
    }

    /**
     * Procura uma resposta válida de [length] bytes em [buf] (pode conter eco e lixo).
     * Retorna só os bytes de dados, ou null se ainda não chegou um quadro completo e válido.
     */
    fun extractResponse(buf: IntArray, size: Int, length: Int): IntArray? {
        val frameLen = length + 3
        var i = 0
        while (i + frameLen <= size) {
            if (buf[i] == 0x00 && buf[i + 1] == frameLen) {
                val crc = checksum(buf.copyOfRange(i, i + frameLen - 1))
                if (crc == buf[i + frameLen - 1]) return buf.copyOfRange(i + 2, i + 2 + length)
            }
            i++
        }
        return null
    }

    enum class EcuKind { UNKNOWN, OBD1, OBD2 }

    /** Detecta OBD1 x OBD2A pelo formato do valor bruto de rotação. */
    fun detectKind(rawRpm: Int, current: EcuKind): EcuKind = when {
        current != EcuKind.UNKNOWN -> current
        rawRpm == 0 -> EcuKind.OBD2                // OBD2 parado = 0
        rawRpm >= 0xF000 -> EcuKind.OBD1           // OBD1 parado = FFFF
        rawRpm in 1..2300 -> EcuKind.OBD1          // OBD1: período, 600-9000 rpm => 208-3125
        rawRpm in 3200..0xEFFF -> EcuKind.OBD2     // OBD2: rpm*4
        else -> EcuKind.UNKNOWN
    }

    fun rpm(raw: Int, kind: EcuKind): Float = when (kind) {
        EcuKind.OBD2 -> raw / 4f
        else -> if (raw >= 0xF000 || raw == 0) 0f else 1_875_000f / (raw + 1)
    }

    /** Termistor Honda (ECT/IAT): polinômio de calibração, resultado em °C. */
    fun thermistor(x: Int): Float {
        val f = x.toDouble()
        return (155.04149 - f * 3.0414878 + f.pow(2) * 0.03952185 - f.pow(3) * 0.00029383913 +
            f.pow(4) * 0.0000010792568 - f.pow(5) * 0.0000000015618437).toFloat()
    }

    data class Decoded(val values: Map<Channel, Float>, val flags: Set<Flag>, val rawRpm: Int?)

    /** Converte as linhas de memória lidas (endereço -> 16 bytes) em valores físicos. */
    fun decode(rows: Map<Int, IntArray>, kind: EcuKind): Decoded {
        val v = HashMap<Channel, Float>()
        val flags = HashSet<Flag>()
        var rawRpm: Int? = null
        rows[0x00]?.let { r ->
            rawRpm = r[0] * 256 + r[1]
            v[Channel.RPM] = rpm(rawRpm!!, kind)
            v[Channel.VSS] = r[2].toFloat()
            val f08 = r[0x08]; val f0a = r[0x0A]; val f0b = r[0x0B]; val f0c = r[0x0C]
            if (f08 and 0x08 != 0) flags += Flag.BRAKE
            if (f08 and 0x02 != 0) flags += Flag.AC
            // VTEC: bit 3 de 0x0C (VTEC engatado). Só faz sentido com o motor em giro alto;
            // nas gravações reais o bit de 0x0A ficava ligado até com o motor parado.
            val rpmNow = v[Channel.RPM] ?: 0f
            if (f0c and 0x08 != 0 && rpmNow > 2300f) flags += Flag.VTEC
            if (f0b and 0x01 != 0) flags += Flag.FUEL_RELAY
            if (f0b and 0x20 != 0) flags += Flag.MIL
        }
        rows[0x10]?.let { r ->
            v[Channel.ECT] = thermistor(r[0])
            v[Channel.IAT] = thermistor(r[1])
            v[Channel.MAP] = ((r[2] * 0.716f - 5f) / 100f).coerceAtLeast(0f)   // kPa -> bar
            v[Channel.TPS] = ((r[4] - 24) / 2f).coerceIn(0f, 100f)
            // Sonda narrowband (0–1 V). Acima de ~1,2 V é aquecimento/partida: descarta.
            val o2 = r[5] / 51.3f
            if (o2 <= 1.2f) v[Channel.O2V] = o2
            v[Channel.BAT] = r[7] / 10.45f
        }
        rows[0x20]?.let { r ->
            v[Channel.STFT] = (r[0] / 128f - 1f) * 100f
            // Algumas ECUs não têm correção longa neste endereço (byte sempre 0 = -100%).
            if (r[1] != 0) v[Channel.LTFT] = (r[1] / 128f - 1f) * 100f
            v[Channel.INJ] = (r[4] * 256 + r[5]) / 250f
            v[Channel.IGN] = (r[6] - 24) / 4f
            v[Channel.IAC] = r[8] / 2.55f
        }
        // Carga aproximada a partir do MAP (100 kPa = 100%).
        v[Channel.MAP]?.let { v[Channel.LOAD] = (it * 100f).coerceIn(0f, 100f) }
        return Decoded(v, flags, rawRpm)
    }

    /**
     * Códigos de piscadas da Honda: cada byte das linhas 0x40/0x50 guarda dois códigos
     * (nibble alto = código par, nibble baixo = código ímpar).
     */
    fun decodeDtcs(rows: Map<Int, IntArray>): List<Dtc> {
        val out = ArrayList<Int>()
        rows[0x40]?.forEachIndexed { i, b ->
            if (b shr 4 != 0) out += i * 2
            if (b and 0x0F != 0) out += i * 2 + 1
        }
        rows[0x50]?.forEachIndexed { i, b ->
            if (b shr 4 != 0) out += 32 + i * 2
            if (b and 0x0F != 0) out += 32 + i * 2 + 1
        }
        return out.distinct().sorted().map { Dtc("Honda ${it.toString().padStart(2, '0')}", hondaCodes[it] ?: "Código Honda $it (consulte o manual)") }
    }

    val hondaCodes = mapOf(
        0 to "ECU (módulo de injeção)",
        1 to "Sonda lambda (O2) primária",
        2 to "Sonda lambda (O2) secundária",
        3 to "Sensor MAP - sinal elétrico",
        4 to "Sensor de rotação (CKP)",
        5 to "Sensor MAP - mangueira/vácuo",
        6 to "Sensor de temperatura do motor (ECT)",
        7 to "Sensor de posição da borboleta (TPS)",
        8 to "Sensor TDC (ponto morto superior)",
        9 to "Sensor de posição do cilindro (CYP)",
        10 to "Sensor de temperatura do ar (IAT)",
        12 to "Sistema EGR",
        13 to "Sensor de pressão atmosférica (BARO)",
        14 to "Válvula de marcha lenta (IAC)",
        15 to "Sinal de saída da ignição",
        16 to "Bicos injetores",
        17 to "Sensor de velocidade (VSS)",
        19 to "Solenoide de travamento (câmbio automático)",
        20 to "Carga elétrica (ELD)",
        21 to "Solenoide do VTEC",
        22 to "Pressostato do VTEC",
        23 to "Sensor de detonação",
        30 to "Sinal A do câmbio automático",
        31 to "Sinal B do câmbio automático",
        36 to "Controle de tração",
        41 to "Aquecedor da sonda lambda primária",
        43 to "Sistema de alimentação de combustível",
        45 to "Sistema de combustível muito pobre/rico",
        48 to "Sonda lambda de faixa larga (LAF)",
        54 to "Sensor de rotação (CKF)",
        61 to "Aquecedor da sonda lambda",
        67 to "Catalisador",
        70 to "Câmbio automático",
        71 to "Falha de combustão - cilindro 1",
        72 to "Falha de combustão - cilindro 2",
        73 to "Falha de combustão - cilindro 3",
        74 to "Falha de combustão - cilindro 4",
        86 to "Sensor de temperatura do motor (faixa)",
    )

    fun hex(bytes: ByteArray, count: Int = bytes.size) = (0 until count).joinToString(" ") { "%02X".format(bytes[it].toInt() and 0xFF) }
    fun hex(ints: IntArray, count: Int = ints.size) = (0 until count).joinToString(" ") { "%02X".format(ints[it]) }

    @Suppress("unused")
    private fun Float.r1() = (this * 10).roundToInt() / 10f
}
