package id.pemantau.sinyal

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

class SignalService : Service() {

    private class Cell(
        val band: String, val earfcn: Int, val pci: Int,
        val rsrp: Int, val rsrq: Int, val sinr: Int
    )

    private val exec = Executors.newSingleThreadScheduledExecutor()
    private val cbExec = Executors.newSingleThreadExecutor()
    @Volatile private var lastCells: List<CellInfo>? = null
    private var tick = 0
    private var future: ScheduledFuture<*>? = null
    private val empty = Cell("", NA, NA, NA, NA, NA)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
        Repo.running = true
        createChannel()
        val n = buildNotif("Memantau sinyal dan WiFi...")
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(1, n)
        }
        future = exec.scheduleWithFixedDelay({
            try {
                sample()
            } catch (e: Throwable) {
            }
        }, 0, 5, TimeUnit.SECONDS)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        Repo.running = false
        future?.cancel(false)
        exec.shutdownNow()
        cbExec.shutdownNow()
        super.onDestroy()
    }

    private fun sample() {
        tick++
        val tm = getSystemService(TELEPHONY_SERVICE) as TelephonyManager
        val wm = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager

        if (Build.VERSION.SDK_INT >= 29) {
            try {
                tm.requestCellInfoUpdate(cbExec, object : TelephonyManager.CellInfoCallback() {
                    override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                        lastCells = cellInfo
                    }

                    override fun onError(errorCode: Int, detail: Throwable?) {}
                })
            } catch (e: Throwable) {
            }
        }
        val cells: List<CellInfo>? = lastCells ?: try {
            tm.allCellInfo
        } catch (e: Throwable) {
            null
        }
        val c = pickCell(cells)

        var wTotal = NA
        var w24 = NA
        var wMax = NA
        var wStrong = NA
        try {
            if (wm.isWifiEnabled) {
                if (tick % 6 == 1) {
                    try {
                        @Suppress("DEPRECATION")
                        wm.startScan()
                    } catch (e: Throwable) {
                    }
                }
                val res = wm.scanResults ?: emptyList()
                val l24 = res.filter { it.frequency in 2400..2500 }
                wTotal = res.size
                w24 = l24.size
                wMax = l24.maxOfOrNull { it.level } ?: NA
                wStrong = l24.count { it.level > -60 }
            }
        } catch (e: Throwable) {
        }

        val b = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val charging = (b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val op = (tm.networkOperatorName ?: "").replace(",", " ")

        Repo.append(
            Sample(
                System.currentTimeMillis(), Repo.tag, charging, netName(tm), op,
                c.band, c.earfcn, c.pci, c.rsrp, c.rsrq, c.sinr,
                wTotal, w24, wMax, wStrong
            )
        )

        if (tick % 12 == 0) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(1, buildNotif("Sampel tercatat: ${Repo.all.n}"))
        }
    }

    private fun pickCell(list: List<CellInfo>?): Cell {
        if (list.isNullOrEmpty()) return empty
        val reg = list.filter { it.isRegistered }
        val lte = reg.filterIsInstance<CellInfoLte>().firstOrNull()
        if (lte != null) return lteCell(lte)
        val other = reg.firstOrNull()
        return when {
            other is CellInfoWcdma -> Cell("3G", NA, NA, other.cellSignalStrength.dbm, NA, NA)
            other is CellInfoGsm -> Cell("2G", NA, NA, other.cellSignalStrength.dbm, NA, NA)
            Build.VERSION.SDK_INT >= 29 && other is CellInfoNr -> {
                val s = other.cellSignalStrength as CellSignalStrengthNr
                Cell("5G", NA, NA, s.ssRsrp, s.ssRsrq, s.ssSinr)
            }
            else -> empty
        }
    }

    private fun lteCell(c: CellInfoLte): Cell {
        val id = c.cellIdentity
        val ss = c.cellSignalStrength
        val earfcn = if (id.earfcn in 0..262143) id.earfcn else NA
        val pci = if (id.pci in 0..503) id.pci else NA
        val rsrp: Int
        val rsrq: Int
        val sinr: Int
        if (Build.VERSION.SDK_INT >= 26) {
            rsrp = ss.rsrp
            rsrq = ss.rsrq
            sinr = ss.rssnr
        } else {
            rsrp = ss.dbm
            rsrq = NA
            sinr = NA
        }
        return Cell(if (earfcn == NA) "4G" else bandOf(earfcn), earfcn, pci, rsrp, rsrq, sinr)
    }

    private fun netName(tm: TelephonyManager): String = try {
        when (tm.dataNetworkType) {
            13, 19 -> "4G"
            20 -> "5G"
            3, 8, 9, 10, 15, 17 -> "3G"
            1, 2, 4, 7, 11 -> "2G"
            0 -> "-"
            else -> "?"
        }
    } catch (e: Throwable) {
        "?"
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel("pantau", "Pemantauan sinyal", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun buildNotif(text: String): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, "pantau")
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("Pemantau Sinyal aktif")
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }
}
