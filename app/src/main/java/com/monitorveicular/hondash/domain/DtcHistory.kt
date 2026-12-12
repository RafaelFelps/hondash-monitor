package com.monitorveicular.hondash.domain

import com.monitorveicular.hondash.model.Dtc
import kotlinx.serialization.Serializable

/** Um código de falha já visto no carro, com quando apareceu e quantas leituras o encontraram. */
@Serializable
data class DtcRecord(
    val code: String,
    val description: String,
    val firstSeenMs: Long,
    val lastSeenMs: Long,
    val occurrences: Int = 1,
    /** Presente na última leitura. */
    val active: Boolean = true,
    val pending: Boolean = false,
    /** Quando foi apagado pelo app (se foi). */
    val clearedMs: Long? = null,
)

/** Resultado de juntar uma leitura ao histórico: o histórico novo e os códigos que acabaram de aparecer. */
data class DtcMerge(val history: List<DtcRecord>, val appeared: List<DtcRecord>)

object DtcHistory {
    /**
     * Junta uma leitura de códigos ao histórico. Um código "aparece" quando não estava ativo antes
     * (novo ou voltou depois de apagado/sumir); códigos que sumiram ficam no histórico como inativos.
     */
    fun merge(history: List<DtcRecord>, read: List<Dtc>, now: Long): DtcMerge {
        val byCode = history.associateBy { it.code }.toMutableMap()
        val readCodes = read.map { it.code }.toSet()
        val appeared = ArrayList<DtcRecord>()
        for (d in read.distinctBy { it.code }) {
            val old = byCode[d.code]
            val rec = if (old == null) DtcRecord(d.code, d.description, now, now, 1, true, d.pending)
                else old.copy(lastSeenMs = now, occurrences = old.occurrences + 1, active = true, pending = d.pending,
                    description = d.description.ifBlank { old.description })
            if (old == null || !old.active) appeared += rec
            byCode[d.code] = rec
        }
        for ((code, rec) in byCode) if (code !in readCodes && rec.active) byCode[code] = rec.copy(active = false)
        return DtcMerge(byCode.values.sortedWith(compareByDescending<DtcRecord> { it.active }.thenByDescending { it.lastSeenMs }), appeared)
    }

    /** Marca todos os códigos ativos como apagados. */
    fun cleared(history: List<DtcRecord>, now: Long) = history.map { if (it.active) it.copy(active = false, clearedMs = now) else it }
}
