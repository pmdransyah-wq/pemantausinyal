# AGENT.md - Pemantau Sinyal

Panduan untuk agen/AI yang mengerjakan proyek ini. Baca file ini dan STATUS.md sebelum mengubah apa pun.

## Tujuan
Aplikasi Android native untuk mencatat kekuatan sinyal seluler (RSRP, RSRQ, SINR, band, tower) bersamaan dengan daftar WiFi 2,4 GHz di sekitar. Tujuannya membuktikan dugaan interferensi dari pemancar WiFi voucher: sinyal Telkomsel hanya 1 bar saat listrik nyala dan hampir penuh saat listrik padam (jarak tower sekitar 2 km). Hasil dipakai sebagai bukti laporan ke Telkomsel (188) dan Balai Monitor Spektrum Frekuensi Radio.

## Batasan penting
- Aplikasi tidak bisa menghilangkan interferensi. Ia hanya mengukur, mencatat, dan membuat laporan.
- Tidak memaksa ganti band (butuh root). Hanya menampilkan band yang dipakai.
- Pengguna bekerja dari HP dan mengunggah file manual lewat situs GitHub; APK dibuat oleh GitHub Actions, bukan di komputer lokal.
- Aplikasi ini tidak memakai Cloudflare.
- Bahasa antarmuka dan dokumen: Indonesia.

## Struktur
- settings.gradle.kts, build.gradle.kts, gradle.properties: konfigurasi Gradle (AGP 8.5.2, Kotlin 1.9.24).
- app/build.gradle.kts: namespace id.pemantau.sinyal, minSdk 24, target/compile 34, dependensi hanya androidx.core:core-ktx.
- app/src/main/AndroidManifest.xml: izin lokasi, telepon, WiFi, foreground service (tipe location), FileProvider.
- app/src/main/res/xml/file_paths.xml: jalur berkas yang boleh dibagikan.
- app/src/main/java/id/pemantau/sinyal/
  - Util.kt: bandOf(), tebakan band LTE dari EARFCN.
  - Repo.kt: model Sample, agregat Agg (rata-rata, korelasi), penyimpanan CSV (files/data.csv), tag listrik Nyala/Padam.
  - SignalService.kt: foreground service, sampel tiap 5 detik (sel registered, WiFi scan tiap 30 detik, status pengisi daya).
  - ChartDrawer.kt: gambar grafik RSRP dan jumlah WiFi 2,4 GHz (area merah = listrik padam); ChartView.
  - ReportBuilder.kt: ringkasan teks, kesimpulan otomatis, dan laporan PDF.
  - MainActivity.kt: UI dibuat lewat kode (tanpa XML layout), izin runtime, tombol-tombol.
- .github/workflows/build.yml: build assembleDebug lalu unggah APK sebagai artifact dan GitHub Release.

## Cara build
Push ke branch main atau master memicu GitHub Actions. APK ada di tab Releases (app-debug.apk) atau di artifact workflow. Tidak ada gradle wrapper; workflow memakai Gradle 8.7 lewat gradle/actions/setup-gradle.

## Format data (data.csv)
ts,tag,charging,net,operator,band,earfcn,pci,rsrp,rsrq,sinr,wifi_total,wifi24,wifi24_max,wifi24_strong
Nilai kosong berarti tidak tersedia (konstanta NA = Int.MAX_VALUE di kode). Jangan ubah urutan kolom tanpa memperbarui Sample.parse dan toCsv.

## Aturan kerja
1. Setiap ada perubahan kode, PERBARUI AGENT.md (jika struktur atau aturan berubah) dan STATUS.md (selalu tambah entri riwayat), lalu berikan keduanya kepada pengguna dalam keadaan lengkap dan siap salin.
2. Berikan file lengkap, bukan potongan, dan tunjukkan jalur file dengan jelas agar pengguna bisa membuat atau mengganti file langsung di GitHub dari HP.
3. Jaga dependensi seminimal mungkin agar build di GitHub Actions stabil.
4. Jangan mengklaim perbaikan berhasil sebelum build GitHub Actions hijau; jika gagal, minta log error dari tab Actions.
5. Jangan memakai catch dengan parameter underscore (Kotlin 1.9); pakai catch (e: Exception).
6. Naikkan versionCode dan versionName di app/build.gradle.kts untuk perubahan fitur.
