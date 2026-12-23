package id.pemantau.sinyal

import android.content.Context
import java.io.File
import java.io.FileWriter

/** Penanda "data tidak tersedia". */
const val NA = Int.MAX_VALUE

data class Sample(
    val ts: Long,
    val tag: String,
    val charging: Boolean,
    val net: String,
    val op: String,
    val band: String,
    val earfcn: Int,
    val pci: Int,
    val rsrp: Int,
    val rsrq: Int,
    val sinr: Int,
    val wifiTotal: Int,
    val wifi24: Int,
    val wifi24Max: Int,
    val wifi24Strong: Int
) {
    private fun n(v: Int) = if (v == NA) "" else v.toString()

    fun toCsv(): String = listOf(
        ts, tag, if (charging) 1 else 0, net, op, band,
        n(earfcn), n(pci), n(rsrp), n(rsrq), n(sinr),
        n(wifiTotal), n(wifi24), n(wifi24Max), n(wifi24Strong)
    ).joinToString(",")

    companion object {
        const val HEADER =
            "ts,tag,charging,net,operator,band,earfcn,pci,rsrp,rsrq,sinr,wifi_total,wifi24,wifi24_max,wifi24_strong"

        fun parse(line: String): Sample? {
            val p = line.split(",")
            if (p.size < 15) return null
            fun i(s: String) = if (s.isEmpty()) NA else s.toInt()
            return try {
                Sample(
                    p[0].toLong(), p[1], p[2] == "1", p[3], p[4], p[5],
                    i(p[6]), i(p[7]), i(p[8]), i(p[9]), i(p[10]),
                    i(p[11]), i(p[12]), i(p[13]), i(p[14])
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}

/** Agregat berjalan agar ringkasan tidak perlu membaca ulang seluruh file. */
class Agg {
    var n = 0
    var nR = 0
    var sR = 0L
    var minR = NA
    var maxR = Int.MIN_VALUE
    var nS = 0
    var sS = 0L
    var nW = 0
    var sW = 0L
    var nM = 0
    var sM = 0L
    var pn = 0
    var sx = 0.0
    var sy = 0.0
    var sxx = 0.0
    var syy = 0.0
    var sxy = 0.0
    var firstTs = Long.MAX_VALUE
    var lastTs = 0L

    fun add(s: Sample) {
        n++
        if (s.ts < firstTs) firstTs = s.ts
        if (s.ts > lastTs) lastTs = s.ts
        val rOk = s.rsrp != NA && s.rsrp in -140..-30
        if (rOk) {
            nR++
            sR += s.rsrp
            if (s.rsrp < minR) minR = s.rsrp
            if (s.rsrp > maxR) maxR = s.rsrp
        }
        if (s.sinr != NA && s.sinr in -20..40) {
            nS++
            sS += s.sinr
        }
        if (s.wifi24 != NA) {
            nW++
            sW += s.wifi24
        }
        if (s.wifi24Max != NA) {
            nM++
            sM += s.wifi24Max
        }
        if (rOk && s.wifi24 != NA) {
            val x = s.wifi24.toDouble()
            val y = s.rsrp.toDouble()
            pn++
            sx += x
            sy += y
            sxx += x * x
            syy += y * y
            sxy += x * y
        }
    }

    fun avgR(): Double? = if (nR > 0) sR.toDouble() / nR else null
    fun avgS(): Double? = if (nS > 0) sS.toDouble() / nS else null
    fun avgW(): Double? = if (nW > 0) sW.toDouble() / nW else null
    fun avgM(): Double? = if (nM > 0) sM.toDouble() / nM else null

    /** Korelasi Pearson antara jumlah WiFi 2,4 GHz dan RSRP. */
    fun corr(): Double? {
        if (pn < 30) return null
        val cov = sxy - sx * sy / pn
        val vx = sxx - sx * sx / pn
        val vy = syy - sy * sy / pn
        if (vx <= 1e-9 || vy <= 1e-9) return null
        return cov / Math.sqrt(vx * vy)
    }
}

object Repo {
    @Volatile var latest: Sample? = null
    @Volatile var running = false
    @Volatile var tag = "Nyala"
    @Volatile var all = Agg()

    private val recent = ArrayDeque<Sample>()
    private val byTag = HashMap<String, Agg>()
    private val lock = Any()
    private var file: File? = null
    private var inited = false

    fun init(ctx: Context) {
        synchronized(lock) {
            if (inited) return
            inited = true
            file = File(ctx.applicationContext.filesDir, "data.csv")
            tag = ctx.applicationContext.getSharedPreferences("p", 0).getString("tag", "Nyala") ?: "Nyala"
            file?.takeIf { it.exists() }?.forEachLine { ln ->
                Sample.parse(ln)?.let { addMem(it) }
            }
        }
    }

    private fun addMem(s: Sample) {
        all.add(s)
        byTag.getOrPut(s.tag) { Agg() }.add(s)
        recent.addLast(s)
        if (recent.size > 300) recent.removeFirst()
        latest = s
    }

    fun append(s: Sample) {
        synchronized(lock) {
            val f = file ?: return
            val baru = !f.exists() || f.length() == 0L
            FileWriter(f, true).use {
                if (baru) it.write(Sample.HEADER + "\n")
                it.write(s.toCsv() + "\n")
            }
            addMem(s)
        }
    }

    fun setTag(ctx: Context, t: String) {
        tag = t
        ctx.applicationContext.getSharedPreferences("p", 0).edit().putString("tag", t).apply()
    }

    fun agg(t: String): Agg? = synchronized(lock) { byTag[t] }

    fun snapshotRecent(): List<Sample> = synchronized(lock) { recent.toList() }

    fun readAll(): List<Sample> {
        val f = file ?: return emptyList()
        if (!f.exists()) return emptyList()
        val out = ArrayList<Sample>()
        f.forEachLine { ln -> Sample.parse(ln)?.let { out.add(it) } }
        return out
    }

    fun clear() {
        synchronized(lock) {
            file?.delete()
            recent.clear()
            byTag.clear()
            all = Agg()
            latest = null
        }
    }
}
