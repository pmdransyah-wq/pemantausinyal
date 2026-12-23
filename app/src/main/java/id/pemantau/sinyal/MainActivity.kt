package id.pemantau.sinyal

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private val ui = Handler(Looper.getMainLooper())
    private val bg = Executors.newSingleThreadExecutor()
    private val hm = SimpleDateFormat("HH:mm:ss", Locale.US)

    private lateinit var status: TextView
    private lateinit var summary: TextView
    private lateinit var chart: ChartView
    private lateinit var btnRun: Button
    private lateinit var btnNyala: Button
    private lateinit var btnPadam: Button

    private val loop = object : Runnable {
        override fun run() {
            refresh()
            ui.postDelayed(this, 2000)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Repo.init(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(28))
        }

        fun add(v: View, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT) {
            root.addView(
                v,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h).apply { topMargin = dp(8) }
            )
        }

        fun label(t: String, size: Float, bold: Boolean = false) = TextView(this).apply {
            text = t
            textSize = size
            setTextColor(Color.parseColor("#222222"))
            if (bold) setTypeface(null, Typeface.BOLD)
        }

        fun button(t: String, f: () -> Unit) = Button(this).apply {
            text = t
            isAllCaps = false
            setOnClickListener { f() }
        }

        add(label("Pemantau Sinyal", 22f, true))
        add(label("Mencatat sinyal seluler dan WiFi 2,4 GHz sekitar sebagai bukti interferensi.", 13f))

        status = label("", 14f)
        status.setBackgroundColor(Color.parseColor("#EEF3F8"))
        status.setPadding(dp(10), dp(10), dp(10), dp(10))
        add(status)

        btnRun = button("Mulai pemantauan") { toggle() }
        add(btnRun)

        add(label("Kondisi listrik saat ini (tekan sesuai keadaan):", 13f, true))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnNyala = button("Listrik NYALA") { setTag("Nyala") }
        btnPadam = button("Listrik PADAM") { setTag("Padam") }
        row.addView(btnNyala, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(btnPadam, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        add(row)

        chart = ChartView(this)
        add(chart, dp(230))

        summary = label("", 13f)
        add(summary)

        add(button("Buat laporan PDF") { makePdf() })
        add(button("Ekspor data CSV") { exportCsv() })
        add(button("Bagikan ringkasan teks") { shareText() })
        add(button("Izinkan jalan di latar belakang") { batterySettings() })
        add(button("Hapus semua data") { confirmClear() })
        add(
            label(
                "Tips: biarkan WiFi HP menyala (tidak perlu tersambung) dan Lokasi aktif. " +
                    "Saat listrik padam, tekan PADAM. Setelah listrik kembali, tekan NYALA. " +
                    "Biarkan HP merekam beberapa jam agar data cukup.",
                12f
            )
        )

        val sv = ScrollView(this)
        sv.addView(root)
        setContentView(sv)
    }

    override fun onResume() {
        super.onResume()
        ui.post(loop)
    }

    override fun onPause() {
        ui.removeCallbacks(loop)
        super.onPause()
    }

    private fun toggle() {
        if (Repo.running) {
            stopService(Intent(this, SignalService::class.java))
            Handler(Looper.getMainLooper()).postDelayed({ refresh() }, 400)
        } else {
            startMonitoring()
        }
    }

    private fun setTag(t: String) {
        Repo.setTag(this, t)
        refresh()
    }

    private fun startMonitoring() {
        val need = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.READ_PHONE_STATE
        )
        if (Build.VERSION.SDK_INT >= 33) need.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = need.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            requestPermissions(missing.toTypedArray(), 7)
            return
        }
        launchService()
    }

    private fun launchService() {
        ContextCompat.startForegroundService(this, Intent(this, SignalService::class.java))
        Handler(Looper.getMainLooper()).postDelayed({ refresh() }, 600)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (code == 7) {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                launchService()
            } else {
                toast("Izin lokasi wajib agar sinyal dan WiFi bisa dibaca.")
            }
        }
    }

    private fun locationOn(): Boolean {
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return if (Build.VERSION.SDK_INT >= 28) lm.isLocationEnabled else true
    }

    private fun v(x: Int, unit: String) = if (x == NA) "-" else "$x $unit"

    private fun refresh() {
        btnRun.text = if (Repo.running) "Hentikan pemantauan" else "Mulai pemantauan"
        btnNyala.text = (if (Repo.tag == "Nyala") "● " else "") + "Listrik NYALA"
        btnPadam.text = (if (Repo.tag == "Padam") "● " else "") + "Listrik PADAM"

        val s = Repo.latest
        val sb = StringBuilder()
        if (!locationOn()) {
            sb.append("PERINGATAN: Lokasi (GPS) HP mati. Aktifkan agar daftar WiFi terbaca.\n\n")
        }
        if (s == null) {
            sb.append(if (Repo.running) "Menunggu data pertama..." else "Pemantauan belum berjalan.")
        } else {
            val q = if (s.rsrp == NA) "-" else ReportBuilder.quality(s.rsrp.toDouble())
            sb.append("Operator: ${s.op.ifEmpty { "-" }} | Jaringan: ${s.net}\n")
            sb.append("Band: ${s.band.ifEmpty { "-" }}")
            if (s.earfcn != NA) sb.append(" | EARFCN ${s.earfcn}")
            if (s.pci != NA) sb.append(" | PCI ${s.pci}")
            sb.append("\n")
            sb.append("RSRP: ${v(s.rsrp, "dBm")} ($q) | RSRQ: ${v(s.rsrq, "dB")} | SINR: ${v(s.sinr, "dB")}\n")
            val dekat = if (s.wifi24Strong == NA) "-" else s.wifi24Strong.toString()
            sb.append("WiFi 2,4 GHz: ${v(s.wifi24, "AP")} | terkuat ${v(s.wifi24Max, "dBm")} | $dekat sangat dekat\n")
            sb.append("Pengisi daya: ${if (s.charging) "tercolok" else "tidak"} | Dicatat sebagai: listrik ${s.tag}\n")
            sb.append("Data: ${hm.format(Date(s.ts))}")
            if (!Repo.running) sb.append(" (terakhir)")
        }
        status.text = sb.toString()
        chart.invalidate()
        summary.text = "RINGKASAN\n" + ReportBuilder.lines().joinToString("\n")
    }

    private fun makePdf() {
        if (Repo.all.n == 0) {
            toast("Belum ada data.")
            return
        }
        toast("Membuat PDF...")
        bg.execute {
            try {
                val f = ReportBuilder.pdf(this)
                runOnUiThread { shareFile(f, "application/pdf") }
            } catch (e: Exception) {
                runOnUiThread { toast("Gagal membuat PDF: ${e.message}") }
            }
        }
    }

    private fun exportCsv() {
        val src = File(filesDir, "data.csv")
        if (!src.exists()) {
            toast("Belum ada data.")
            return
        }
        val dst = File(filesDir, "sinyal_export.csv")
        src.copyTo(dst, true)
        shareFile(dst, "text/csv")
    }

    private fun shareText() {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Laporan Pemantauan Sinyal\n" + ReportBuilder.lines().joinToString("\n"))
        }
        startActivity(Intent.createChooser(i, "Bagikan ringkasan"))
    }

    private fun shareFile(f: File, mime: String) {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", f)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(i, "Bagikan / simpan"))
    }

    private fun batterySettings() {
        try {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (e: Exception) {
            toast("Buka Pengaturan > Baterai, lalu izinkan aplikasi ini tanpa batasan.")
        }
    }

    private fun confirmClear() {
        AlertDialog.Builder(this)
            .setTitle("Hapus semua data?")
            .setMessage("Seluruh catatan sinyal akan dihapus permanen.")
            .setPositiveButton("Hapus") { _, _ ->
                Repo.clear()
                refresh()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()
}
