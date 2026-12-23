package id.pemantau.sinyal

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View

object ChartDrawer {
    fun draw(c: Canvas, w: Float, h: Float, data: List<Sample>, sc: Float) {
        c.drawRect(0f, 0f, w, h, Paint().apply { color = Color.parseColor("#F7F7F7") })
        val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 9f * sc
        }
        if (data.size < 2) {
            c.drawText("Belum ada data", 10f * sc, h / 2, txt)
            return
        }
        val l = 34f * sc
        val r = w - 24f * sc
        val t = 16f * sc
        val b = h - 8f * sc
        val n = data.size
        fun x(i: Int): Float = l + (r - l) * i / (n - 1)

        val shade = Paint().apply { color = Color.parseColor("#33E53935") }
        var i = 0
        while (i < n) {
            if (data[i].tag == "Padam") {
                var j = i
                while (j + 1 < n && data[j + 1].tag == "Padam") j++
                c.drawRect(x(i), t, maxOf(x(j), x(i) + 2f * sc), b, shade)
                i = j + 1
            } else {
                i++
            }
        }

        val grid = Paint().apply {
            color = Color.LTGRAY
            strokeWidth = 1f
        }
        fun yr(v: Int): Float = t + (b - t) * ((-60 - v) / 70f).coerceIn(0f, 1f)
        for (g in intArrayOf(-70, -85, -100, -115)) {
            c.drawLine(l, yr(g), r, yr(g), grid)
            c.drawText("$g", 2f * sc, yr(g) + 3f * sc, txt)
        }

        val wmax = maxOf(5, data.maxOf { if (it.wifi24 == NA) 0 else it.wifi24 })
        fun yw(v: Int): Float = b - (b - t) * (v.toFloat() / wmax).coerceIn(0f, 1f)
        c.drawText("$wmax", r + 3f * sc, t + 8f * sc, txt)
        c.drawText("0", r + 3f * sc, b, txt)

        fun line(color: Int, ys: List<Float?>) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.STROKE
                strokeWidth = 1.6f * sc
            }
            val path = Path()
            var pen = false
            for (k in 0 until n) {
                val v = ys[k]
                if (v == null) {
                    pen = false
                    continue
                }
                if (!pen) {
                    path.moveTo(x(k), v)
                    pen = true
                } else {
                    path.lineTo(x(k), v)
                }
            }
            c.drawPath(path, p)
        }
        line(Color.parseColor("#1565C0"), data.map {
            if (it.rsrp == NA || it.rsrp > -30 || it.rsrp < -140) null else yr(it.rsrp)
        })
        line(Color.parseColor("#EF6C00"), data.map {
            if (it.wifi24 == NA) null else yw(it.wifi24)
        })
        c.drawText("biru=RSRP dBm  jingga=WiFi 2,4GHz  merah=listrik padam", l, 10f * sc, txt)
    }
}

class ChartView(ctx: Context) : View(ctx) {
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        ChartDrawer.draw(
            canvas, width.toFloat(), height.toFloat(),
            Repo.snapshotRecent(), resources.displayMetrics.density
        )
    }
}
