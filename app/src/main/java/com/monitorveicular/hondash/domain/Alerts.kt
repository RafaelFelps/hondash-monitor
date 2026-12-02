package com.monitorveicular.hondash.domain

import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.Flag
import com.monitorveicular.hondash.model.TelemetrySample
import kotlinx.serialization.Serializable

@Serializable
data class AlertRule(
    val id: String,
    val channel: Channel,
    val above: Boolean,
    val threshold: Float,
    val enabled: Boolean = true,
    /** Só avalia quando o acelerador estiver acima deste valor (ex.: mistura pobre sob carga). */
    val onlyWhenTpsAbove: Float? = null,
    /** Só avalia com o motor girando acima disto (ex.: bateria baixa = alternador não carrega). */
    val onlyWhenRpmAbove: Float? = null,
) {
    fun describe(): String {
        val op = if (above) ">" else "<"
        val cond = (onlyWhenTpsAbove?.let { " com acelerador > ${it.toInt()}%" } ?: "") +
            (onlyWhenRpmAbove?.let { " com motor ligado" } ?: "")
        return "${channel.label} $op ${channel.format(threshold)} ${channel.unit}$cond"
    }

    companion object {
        val defaults = listOf(
            AlertRule("ect_high", Channel.ECT, above = true, threshold = 103f),
            AlertRule("rpm_high", Channel.RPM, above = true, threshold = 7800f),
            AlertRule("bat_low_running", Channel.BAT, above = false, threshold = 12.8f, onlyWhenRpmAbove = 600f),
            AlertRule("bat_high", Channel.BAT, above = true, threshold = 15.2f),
            AlertRule("o2_lean_wot", Channel.O2V, above = false, threshold = 0.6f, onlyWhenTpsAbove = 80f),
            AlertRule("ltft_lean", Channel.LTFT, above = true, threshold = 15f, onlyWhenRpmAbove = 600f),
            AlertRule("ltft_rich", Channel.LTFT, above = false, threshold = -15f, onlyWhenRpmAbove = 600f),
            AlertRule("iat_high", Channel.IAT, above = true, threshold = 60f),
        )
    }
}

data class ActiveAlert(val id: String, val message: String, val value: Float?, val sinceMs: Long, val critical: Boolean)

/**
 * Avalia as regras a cada amostra, com histerese (2% da escala) para não "piscar".
 * Também gera alerta para a luz de injeção (MIL) acesa.
 */
class AlertEngine(rules: List<AlertRule> = AlertRule.defaults) {
    var rules: List<AlertRule> = rules
        set(value) { field = value; active.keys.retainAll(value.map { it.id }.toSet() + MIL_ID) }

    private val active = LinkedHashMap<String, ActiveAlert>()
    var triggeredCount = 0; private set

    /** Retorna os alertas ativos e a lista de alertas que acabaram de disparar. */
    fun evaluate(s: TelemetrySample): Pair<List<ActiveAlert>, List<ActiveAlert>> {
        val fresh = ArrayList<ActiveAlert>()
        for (r in rules) {
            if (!r.enabled) { active.remove(r.id); continue }
            val v = s[r.channel] ?: continue
            val tps = s[Channel.TPS]
            val rpm = s[Channel.RPM]
            val conditionOk = (r.onlyWhenTpsAbove?.let { tps != null && tps > it } ?: true) &&
                (r.onlyWhenRpmAbove?.let { rpm != null && rpm > it } ?: true)
            val hyst = (r.channel.max - r.channel.min) * 0.02f
            val isActive = active.containsKey(r.id)
            val triggered = conditionOk && if (r.above) v > r.threshold else v < r.threshold
            val cleared = !conditionOk || if (r.above) v < r.threshold - hyst else v > r.threshold + hyst
            if (!isActive && triggered) {
                val a = ActiveAlert(r.id, r.describe(), v, s.timestampMs, critical = r.channel in criticalChannels)
                active[r.id] = a; fresh += a; triggeredCount++
            } else if (isActive && cleared) {
                active.remove(r.id)
            } else if (isActive) {
                active[r.id] = active.getValue(r.id).copy(value = v)
            }
        }
        if (s.has(Flag.MIL)) {
            if (!active.containsKey(MIL_ID)) {
                val a = ActiveAlert(MIL_ID, "Luz de injeção (MIL) acesa: verifique os códigos de falha", null, s.timestampMs, true)
                active[MIL_ID] = a; fresh += a; triggeredCount++
            }
        } else active.remove(MIL_ID)
        return active.values.toList() to fresh
    }

    fun reset() { active.clear(); triggeredCount = 0 }

    companion object {
        const val MIL_ID = "mil"
        private val criticalChannels = setOf(Channel.ECT, Channel.RPM, Channel.AFR, Channel.O2V)

        /** Mantém os ajustes do usuário nas regras que continuam existindo e acrescenta as novas. */
        fun mergeWithDefaults(saved: List<AlertRule>): List<AlertRule> {
            val byId = saved.associateBy { it.id }
            return AlertRule.defaults.map { d -> byId[d.id]?.let { d.copy(threshold = it.threshold, enabled = it.enabled) } ?: d }
        }
    }
}

/** Um alerta que ocorreu durante uma gravação: quando começou, quanto durou e o pior valor. */
@Serializable
data class AlertEvent(
    val id: String,
    val message: String,
    val startMs: Long,
    val endMs: Long,
    val firstValue: Float? = null,
    val worstValue: Float? = null,
    val critical: Boolean = false,
)

/** Acumula os alertas de uma gravação a partir do resultado do [AlertEngine] em cada amostra. */
class AlertLog(private val rules: () -> List<AlertRule>) {
    private val open = LinkedHashMap<String, AlertEvent>()
    private val done = ArrayList<AlertEvent>()

    fun add(ts: Long, active: List<ActiveAlert>) {
        val ids = active.map { it.id }.toSet()
        open.keys.filter { it !in ids }.forEach { id -> done += open.remove(id)!!.copy(endMs = ts) }
        for (a in active) {
            val cur = open[a.id]
            if (cur == null) {
                open[a.id] = AlertEvent(a.id, a.message, a.sinceMs, ts, a.value, a.value, a.critical)
            } else {
                val above = rules().find { it.id == a.id }?.above ?: true
                val worst = when {
                    a.value == null -> cur.worstValue
                    cur.worstValue == null -> a.value
                    above -> maxOf(cur.worstValue, a.value)
                    else -> minOf(cur.worstValue, a.value)
                }
                open[a.id] = cur.copy(endMs = ts, worstValue = worst)
            }
        }
    }

    fun events(): List<AlertEvent> = (done + open.values).sortedBy { it.startMs }
    fun reset() { open.clear(); done.clear() }

    companion object {
        /**
         * Reconstrói os alertas de uma gravação antiga a partir das amostras salvas.
         * Descarta leituras que a 1.0.3 passou a ignorar (correção longa -100% e sonda O2 aquecendo).
         */
        fun replay(samples: List<TelemetrySample>, rules: List<AlertRule>, sanitize: Boolean = true): List<AlertEvent> {
            val engine = AlertEngine(rules)
            val log = AlertLog { rules }
            for (s in samples) {
                val clean = if (!sanitize) s else s.copy(values = s.values.filterNot { (c, v) -> isBogus(c, v) })
                log.add(s.timestampMs, engine.evaluate(clean).first)
            }
            return log.events()
        }

        /** Leituras que versões antigas gravavam erradas (corrigidas na 1.0.3). */
        fun isBogus(c: Channel, v: Float) = (c == Channel.LTFT && v <= -99f) || (c == Channel.O2V && v > 1.2f)

        fun bogusReason(c: Channel?): String = when (c) {
            Channel.LTFT -> "leitura falsa de −100%: esta ECU não informa a correção longa"
            Channel.O2V -> "sonda O2 ainda aquecendo na partida"
            else -> "leitura inválida corrigida na 1.0.3"
        }
    }
}

/** Alertas de uma sessão: os gravados ou, em sessões antigas, os reconstruídos a partir das amostras. */
data class SessionAlerts(
    val events: List<AlertEvent>,
    val reconstructed: Boolean,
    val recordedCount: Int,
    /** Sessões antigas: alertas que dispararam por leituras erradas, com o motivo. */
    val discarded: List<Pair<AlertEvent, String>> = emptyList(),
)

fun sessionAlerts(summary: SessionSummary, samples: List<TelemetrySample>?, rules: List<AlertRule>): SessionAlerts? {
    summary.alertEvents?.let { return SessionAlerts(it, false, summary.alerts) }
    if (samples == null) return null
    val good = AlertLog.replay(samples, rules)
    val goodIds = good.map { it.id }.toSet()
    val discarded = AlertLog.replay(samples, rules, sanitize = false)
        .filter { it.id !in goodIds }
        .distinctBy { it.id }
        .map { e -> e to AlertLog.bogusReason(rules.find { it.id == e.id }?.channel) }
    return SessionAlerts(good, true, summary.alerts, discarded)
}

/** Pior valor do alerta com a unidade, ex.: "11.8 V". */
fun AlertEvent.worstText(rules: List<AlertRule>): String? {
    val ch = rules.find { it.id == id }?.channel ?: return null
    val v = worstValue ?: return null
    return "${ch.format(v)} ${ch.unit}"
}

fun formatAlertDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(1)
    return if (s < 60) "${s}s" else "${s / 60}min ${s % 60}s"
}
