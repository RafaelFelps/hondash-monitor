package com.monitorveicular.hondash.export

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.monitorveicular.hondash.domain.SessionSummary
import com.monitorveicular.hondash.domain.worstText
import com.monitorveicular.hondash.domain.downsample
import com.monitorveicular.hondash.model.Channel
import com.monitorveicular.hondash.model.TelemetrySample
import com.monitorveicular.hondash.model.UnitPrefs
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Gera relatórios em PDF/CSV e abre o menu de compartilhamento do Android. */
object ReportExporter {
    private val br = Locale("pt", "BR")

    fun shareCsv(context: Context, csv: File, summary: SessionSummary) {
        val out = File(exportDir(context), "${safe(summary.name)}.csv")
        csv.copyTo(out, overwrite = true)
        share(context, out, "text/csv", summary.name)
    }

    fun sharePdf(context: Context, summary: SessionSummary, samples: List<TelemetrySample>, units: UnitPrefs,
                 rules: List<com.monitorveicular.hondash.domain.AlertRule> = com.monitorveicular.hondash.domain.AlertRule.defaults) {
        val out = File(exportDir(context), "${safe(summary.name)}.pdf")
        writePdf(out, summary, samples, units, rules)
        share(context, out, "application/pdf", summary.name)
    }

    private fun exportDir(context: Context) = File(context.cacheDir, "export").apply { mkdirs() }
    private fun safe(s: String) = s.replace(Regex("[^A-Za-z0-9_-]+"), "_")

    private fun share(context: Context, file: File, mime: String, title: String) {
        val uri: Uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Relatório - $title")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Compartilhar relatório").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun formatDuration(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%dh%02dm".format(s / 3600, (s % 3600) / 60) else "%dm%02ds".format(s / 60, s % 60)
    }

    fun writePdf(out: File, summary: SessionSummary, samples: List<TelemetrySample>, units: UnitPrefs,
                 rules: List<com.monitorveicular.hondash.domain.AlertRule> = com.monitorveicular.hondash.domain.AlertRule.defaults) {
        val doc = PdfDocument()
        val w = 595; val h = 842 // A4 em pontos
        val title = Paint().apply { textSize = 20f; isFakeBoldText = true; color = Color.rgb(20, 20, 20) }
        val text = Paint().apply { textSize = 10.5f; color = Color.rgb(40, 40, 40) }
        val muted = Paint().apply { textSize = 9f; color = Color.rgb(110, 110, 110) }
        val bold = Paint(text).apply { isFakeBoldText = true }
        val accent = Color.rgb(214, 40, 40)

        var page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, 1).create())
        var c = page.canvas
        c.drawRect(0f, 0f, w.toFloat(), 6f, Paint().apply { color = accent })
        c.drawText("Relatório de sessão", 40f, 50f, title)
        c.drawText(summary.name + "  •  " + SimpleDateFormat("dd/MM/yyyy HH:mm", br).format(Date(summary.startMs)) +
            "  •  Fonte: " + summary.source, 40f, 70f, muted)

        // Cartões de resumo
        val cards = listOf(
            "Duração" to formatDuration(summary.durationMs),
            "Distância" to "%.1f km".format(br, if (units.mph) summary.distanceKm * 0.621371 else summary.distanceKm).let { if (units.mph) it.replace("km", "mi") else it },
            "Rotação máx." to (summary.stats[Channel.RPM]?.max?.let { "${it.toInt()} rpm" } ?: "--"),
            "Vel. máx." to (summary.stats[Channel.VSS]?.max?.let { units.format(Channel.VSS, it) + " " + units.unit(Channel.VSS) } ?: "--"),
            "0-100 km/h" to (summary.best0to100Ms?.let { "%.1f s".format(br, it / 1000f) } ?: "--"),
            "Tempo em VTEC" to formatDuration(summary.vtecMs),
            "Alertas" to summary.alerts.toString(),
            "Amostras" to summary.samples.toString(),
        )
        var y = 95f
        cards.chunked(4).forEach { row ->
            row.forEachIndexed { i, (k, v) ->
                val x = 40f + i * 130f
                c.drawRoundRect(x, y, x + 120f, y + 48f, 6f, 6f, Paint().apply { color = Color.rgb(244, 244, 246) })
                c.drawText(k, x + 8f, y + 16f, muted)
                c.drawText(v, x + 8f, y + 36f, Paint(bold).apply { textSize = 13f })
            }
            y += 58f
        }

        // Resumo de alertas (logo no início do relatório)
        val al = com.monitorveicular.hondash.domain.sessionAlerts(summary, samples, rules)!!
        y += 6f
        val nAl = if (al.reconstructed) maxOf(al.recordedCount, al.events.distinctBy { it.id }.size + al.discarded.size) else al.events.size
        c.drawText(if (nAl == 0) "Alertas" else "Alertas ($nAl)", 40f, y, bold); y += 16f
        if (al.events.isEmpty()) {
            val msg = if (al.discarded.isNotEmpty()) "Nenhum alerta real. Os da gravação vieram de leituras erradas:"
            else if (al.reconstructed && al.recordedCount > 0)
                "Foram contados ${al.recordedCount} alerta(s) na gravação, mas nenhum se confirma com as leituras corrigidas."
            else "Nenhum alerta nesta sessão."
            c.drawText(msg, 40f, y, text); y += 14f
        } else {
            val tf = SimpleDateFormat("HH:mm:ss", br)
            val groups = al.events.groupBy { it.id }.values.toList()
            for (g in groups.take(8)) {
                val e = g.first()
                val above = rules.find { it.id == e.id }?.above ?: true
                val worst = g.mapNotNull { it.worstValue }.let { vs -> if (vs.isEmpty()) null else if (above) vs.max() else vs.min() }
                val p = Paint(bold).apply { color = if (e.critical) accent else Color.rgb(190, 120, 0) }
                c.drawText(tf.format(Date(e.startMs)), 40f, y, text)
                c.drawText(e.message + if (g.size > 1) "  (${g.size}x)" else "", 100f, y, p); y += 12f
                val det = listOfNotNull(
                    e.copy(worstValue = worst).worstText(rules)?.let { "pior valor $it" },
                    "total " + com.monitorveicular.hondash.domain.formatAlertDuration(g.sumOf { it.endMs - it.startMs }),
                ).joinToString("  •  ")
                c.drawText(det, 100f, y, muted); y += 15f
            }
            if (groups.size > 8) { c.drawText("… e mais ${groups.size - 8} tipos de alerta", 100f, y, muted); y += 14f }
            if (al.reconstructed) { c.drawText("Reconstruído a partir dos dados gravados com as regras atuais.", 40f, y, muted); y += 14f }
        }

        for ((e, reason) in al.discarded) {
            c.drawText(SimpleDateFormat("HH:mm:ss", br).format(Date(e.startMs)), 40f, y, muted)
            c.drawText(e.message + " (descartado)", 100f, y, muted); y += 12f
            c.drawText(reason, 100f, y, muted); y += 15f
        }

        // Tabela mín/média/máx
        y += 10f
        c.drawText("Estatísticas por canal", 40f, y, bold); y += 16f
        c.drawText("Canal", 40f, y, muted); c.drawText("Mín.", 250f, y, muted); c.drawText("Média", 340f, y, muted); c.drawText("Máx.", 430f, y, muted)
        y += 6f
        val line = Paint().apply { color = Color.rgb(220, 220, 220); strokeWidth = 0.7f }
        for (ch in Channel.entries) {
            val st = summary.stats[ch] ?: continue
            if (ch == Channel.GEAR) continue
            if (y + 20f > h - 40f) {
                doc.finishPage(page)
                page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, doc.pages.size + 1).create())
                c = page.canvas; y = 50f
            }
            c.drawLine(40f, y, 555f, y, line); y += 14f
            c.drawText("${ch.label} (${units.unit(ch)})", 40f, y, text)
            c.drawText(units.format(ch, st.min), 250f, y, text)
            c.drawText(units.format(ch, st.avg), 340f, y, text)
            c.drawText(units.format(ch, st.max), 430f, y, text)
        }
        y += 24f
        if (summary.dtcs.isNotEmpty()) {
            c.drawText("Códigos de falha lidos: " + summary.dtcs.joinToString(", "), 40f, y, Paint(bold).apply { color = accent }); y += 20f
        }

        // Gráficos
        val charts = listOf(Channel.RPM, Channel.VSS, Channel.ECT, Channel.MAP, Channel.TPS, Channel.O2V, Channel.STFT, Channel.LTFT, Channel.IGN, Channel.BAT, Channel.AFR)
            .filter { ch -> samples.any { s -> s[ch]?.let { ch != Channel.LTFT || it > -99f } == true } }
        for (ch in charts) {
            if (y + 120f > h - 40f) {
                doc.finishPage(page)
                page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, doc.pages.size + 1).create())
                c = page.canvas; y = 50f
            }
            drawChart(c, ch, samples, units, 40f, y, 515f, 100f, accent, muted, bold)
            y += 125f
        }
        c.drawText("Gerado por Monitor Hondash", 40f, h - 24f, muted)
        doc.finishPage(page)
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
    }

    private fun drawChart(
        c: android.graphics.Canvas, ch: Channel, samples: List<TelemetrySample>, units: UnitPrefs,
        x: Float, y: Float, w: Float, h: Float, color: Int, muted: Paint, bold: Paint,
    ) {
        val pts = downsample(samples.mapNotNull { s -> s[ch]?.let { s.timestampMs to units.convert(ch, it) } }, 600)
        c.drawText("${ch.label} (${units.unit(ch)})", x, y + 10f, bold)
        val top = y + 18f; val bottom = y + h
        c.drawRect(x, top, x + w, bottom, Paint().apply { this.color = Color.rgb(248, 248, 250) })
        if (pts.size < 2) return
        val t0 = pts.first().first; val t1 = pts.last().first.coerceAtLeast(t0 + 1)
        var mn = pts.minOf { it.second }; var mx = pts.maxOf { it.second }
        if (mx - mn < 0.001f) { mx += 1f; mn -= 1f }
        val path = Path()
        pts.forEachIndexed { i, (t, v) ->
            val px = x + (t - t0).toFloat() / (t1 - t0) * w
            val py = bottom - (v - mn) / (mx - mn) * (bottom - top)
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        c.drawPath(path, Paint().apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = 1.2f; isAntiAlias = true })
        c.drawText(ch.format(mx), x + w + 4f, top + 8f, muted)
        c.drawText(ch.format(mn), x + w + 4f, bottom, muted)
    }
}
