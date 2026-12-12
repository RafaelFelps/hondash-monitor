package com.monitorveicular.hondash.source

import kotlin.math.abs

/**
 * Descarta respostas "fora de ordem" do scanner Hondash.
 *
 * Quando uma resposta da ECU chega atrasada, ela fica no buffer e é entregue como resposta do
 * pedido seguinte: a linha 0x00 recebe os dados da 0x20, a 0x10 recebe os da 0x00 etc. O checksum
 * continua válido, então o quadro parece certo, mas vira rotação de 8000+ rpm, 128 km/h e
 * bateria em 0 V. Aqui cada resposta é comparada com a última leitura aceita de cada endereço:
 * se ela se parece mais com outra linha do que com a sua, é descartada.
 */
class RowGuard(private val maxRejects: Int = 5) {
    private val ref = HashMap<Int, IntArray>()
    private val rejects = HashMap<Int, Int>()

    /** true se [data] pode ser usado como a linha [addr]. */
    fun accept(addr: Int, data: IntArray): Boolean {
        val own = ref[addr]
        // Depois de várias recusas seguidas a referência pode estar errada: aceita e recomeça.
        if (own != null && (rejects[addr] ?: 0) < maxRejects) {
            val dOwn = distance(data, own)
            val misplaced = ref.any { (a, r) -> a != addr && distance(data, r) < dOwn }
            if (misplaced) {
                rejects[addr] = (rejects[addr] ?: 0) + 1
                return false
            }
        }
        ref[addr] = data.copyOf()
        rejects[addr] = 0
        return true
    }

    fun reset() { ref.clear(); rejects.clear() }

    companion object {
        fun distance(a: IntArray, b: IntArray): Int {
            var d = 0
            for (i in 0 until minOf(a.size, b.size)) d += abs(a[i] - b[i])
            return d
        }
    }
}
