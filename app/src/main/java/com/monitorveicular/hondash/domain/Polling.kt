package com.monitorveicular.hondash.domain

import kotlinx.serialization.Serializable

/** Frequência de leitura dos parâmetros da ECU. */
@Serializable
enum class PollRate(val label: String, val intervalMs: Long) {
    MAX("Máxima", 0),
    HZ20("20 por segundo", 50),
    HZ10("10 por segundo", 100),
    HZ5("5 por segundo", 200),
    HZ2("2 por segundo", 500),
    HZ1("1 por segundo", 1000),
}

/**
 * Deixa passar no máximo uma amostra a cada [intervalMs] (0 = todas).
 * Tolera 20% de variação para não descartar amostras de fontes que já seguem o intervalo.
 */
class SampleThrottle(var intervalMs: Long = 0) {
    private var last = Long.MIN_VALUE
    fun accept(ts: Long): Boolean {
        if (intervalMs <= 0 || last == Long.MIN_VALUE || ts - last >= intervalMs * 0.8 || ts < last) { last = ts; return true }
        return false
    }
    fun reset() { last = Long.MIN_VALUE }
}

/** Mede a taxa real de amostras por segundo numa janela deslizante. */
class RateMeter(private val windowMs: Long = 3000) {
    private val times = ArrayDeque<Long>()
    fun add(ts: Long): Float {
        times.addLast(ts)
        while (times.size > 1 && ts - times.first() > windowMs) times.removeFirst()
        return rate()
    }
    fun rate(): Float {
        if (times.size < 2) return 0f
        val span = times.last() - times.first()
        return if (span <= 0) 0f else (times.size - 1) * 1000f / span
    }
    fun reset() = times.clear()
}
