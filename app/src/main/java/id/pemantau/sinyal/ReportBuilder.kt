package id.pemantau.sinyal

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportBuilder {
    private val df = SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID"))

    private fun f1(v: Double?): String =
        if (v == null) "-" else String.format(Locale.US, "%.1f", v)

    private fun sg(v: Double): String = String.format(Locale.US, "%+.1f", v)

    fun quality(rsrp: Double?): String = when {
        rsrp == null -> "-"
        rsrp >= -85 -> "baik"
        rsrp >= -100 -> "sedang"
        rsrp >= -110 -> "lemah"
        else -> "sangat lemah"
    }

    fun lines(): List<String> {
        val a = Repo.all
        val out = mutableListOf<String>()
        out += "Perangkat: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}"
        out += "Operator: ${Repo.latest?.op?.ifEmpty { "-" } ?: "-"}"
        if (a.n == 0) {
            out += "Belum ada data. Mulai pemantauan dulu."
            return out
        }
        out += "Periode: ${df.format(Date(a.firstTs))} s.d. ${df.format(Date(a.lastTs))}"
        out += "Jumlah sampel: ${a.n} (1 sampel tiap 5 detik)"
        out += ""
        out += "Ringkasan per kondisi listrik:"
        for (t in listOf("Nyala", "Padam")) {
            val g = Repo.agg(t)
            if (g == null || g.n == 0) {
                out += "- Listrik $t: belum ada data"
            } else {
                val minTxt = if (g.nR > 0) g.minR.toString() else "-"
                out += "- Listrik $t: ${g.n} sampel. RSRP rata-rata ${f1(g.avgR())} dBm (${quality(g.avgR())}), " +
                    "terendah $minTxt dBm. SINR rata-rata ${f1(g.avgS())} dB. " +
                    "WiFi 2,4 GHz rata-rata ${f1(g.avgW())} AP, sinyal WiFi terkuat rata-rata ${f1(g.avgM())} dBm."
            }
        }
        val rn = Repo.agg("Nyala")?.avgR()
        val rp = Repo.agg("Padam")?.avgR()
        val wn = Repo.agg("Nyala")?.avgW()
        val wp = Repo.agg("Padam")?.avgW()
        var diff: Double? = null
        if (rn != null && rp != null) {
            diff = rp - rn
            out += ""
            out += "Selisih RSRP saat padam dibanding nyala: ${sg(diff)} dB"
            if (wn != null && wp != null) {
                out += "Selisih jumlah WiFi 2,4 GHz terdeteksi saat padam dibanding nyala: ${sg(wp - wn)} AP"
            }
        }
        out += ""
        val r = a.corr()
        if (r == null) {
            out += "Korelasi RSRP vs jumlah WiFi 2,4 GHz: belum cukup data (minimal 30 sampel)."
        } else {
            out += "Korelasi RSRP vs jumlah WiFi 2,4 GHz: r = ${String.format(Locale.US, "%.2f", r)} " +
                "(negatif berarti makin banyak WiFi, sinyal seluler makin lemah)."
        }
        out += ""
        out += when {
            diff == null ->
                "Kesimpulan otomatis: belum ada data pembanding. Tekan tombol Listrik PADAM saat listrik mati agar data dipisah."
            diff >= 6 ->
                "Kesimpulan otomatis: sinyal membaik 6 dB atau lebih saat listrik padam. Konsisten dengan dugaan interferensi dari perangkat yang ikut mati saat padam (misalnya pemancar WiFi voucher)."
            diff >= 3 ->
                "Kesimpulan otomatis: sinyal membaik cukup terlihat saat listrik padam. Perlu data lebih banyak untuk memastikan."
            else ->
                "Kesimpulan otomatis: tidak ada selisih berarti antara listrik nyala dan padam pada data ini."
        }
        out += "Catatan: korelasi tidak membuktikan sebab-akibat. Bukti paling kuat adalah uji mematikan pemancar terdekat sambil memantau sinyal. Data berasal dari satu perangkat dan satu lokasi."
        out += "Acuan RSRP: -85 dBm atau lebih = baik, -85 s.d. -100 = sedang, -100 s.d. -110 = lemah, di bawah -110 = sangat lemah."
        return out
    }

    private fun wrap(s: String, p: Paint, maxW: Float): List<String> {
        if (s.isEmpty()) return listOf("")
        val out = mutableListOf<String>()
        var cur = ""
        for (word in s.split(" ")) {
            val t = if (cur.isEmpty()) word else "$cur $word"
            if (p.measureText(t) <= maxW) {
                cur = t
            } else {
                if (cur.isNotEmpty()) out += cur
                cur = word
            }
        }
        if (cur.isNotEmpty()) out += cur
        return out
    }

    private fun downsample(d: List<Sample>, max: Int): List<Sample> {
        if (d.size <= max) return d
        val step = d.size.toDouble() / max
        return List(max) { d[(it * step).toInt()] }
    }

    fun pdf(ctx: Context): File {
        val doc = PdfDocument()
        val pw = 595
        val ph = 842
        val m = 40f
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 16f
            isFakeBoldText = true
        }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.5f }
        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, pageNo).create())
        var c = page.canvas
        var y = m + 16f

        fun newPage() {
            doc.finishPage(page)
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, pageNo).create())
            c = page.canvas
            y = m + 10f
        }

        c.drawText("Laporan Pemantauan Sinyal Seluler dan WiFi", m, y, title)
        y += 24f
        for (ln in lines()) {
            for (w in wrap(ln, body, pw - 2 * m)) {
                if (y > ph - m) newPage()
                c.drawText(w, m, y, body)
                y += 14f
            }
        }
        if (y + 240f > ph - m) newPage()
        y += 10f
        val data = downsample(Repo.readAll(), 700)
        c.save()
        c.translate(m, y)
        ChartDrawer.draw(c, pw - 2 * m, 220f, data, 1f)
        c.restore()
        doc.finishPage(page)

        val f = File(ctx.filesDir, "laporan_sinyal.pdf")
        FileOutputStream(f).use { doc.writeTo(it) }
        doc.close()
        return f
    }
}
