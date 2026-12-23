# STATUS.md - Pemantau Sinyal

Versi: 1.0 (versionCode 1)
Terakhir diperbarui: 2026-12-23

## Sudah ada
- Pencatatan tiap 5 detik: operator, jenis jaringan, band (dari EARFCN), PCI, RSRP, RSRQ, SINR.
- Pemindaian WiFi: jumlah AP total, jumlah AP 2,4 GHz, sinyal terkuat, jumlah AP sangat dekat (lebih kuat dari -60 dBm).
- Status pengisi daya tercolok atau tidak.
- Tombol penanda kondisi listrik NYALA / PADAM (tersimpan walau aplikasi ditutup).
- Grafik live RSRP dan jumlah WiFi 2,4 GHz, area merah untuk periode padam.
- Ringkasan per kondisi listrik, selisih RSRP, korelasi RSRP vs jumlah WiFi, kesimpulan otomatis.
- Ekspor CSV, laporan PDF, bagikan ringkasan teks, hapus data.
- Foreground service dengan notifikasi; tombol pintasan pengaturan baterai.
- Build otomatis GitHub Actions dengan Release APK.

## Belum diuji
- Build pertama di GitHub Actions belum pernah dijalankan; kemungkinan perlu perbaikan kecil jika ada error kompilasi.
- Perilaku di berbagai merek HP (Xiaomi, Oppo, Vivo dll) yang agresif mematikan aplikasi latar belakang.

## Keterbatasan diketahui
- WiFi scan dibatasi sistem Android (sekitar 4 kali per 2 menit); aplikasi memindai tiap 30 detik, sehingga data WiFi diperbarui per 30 detik, bukan per 5 detik.
- WiFi HP harus menyala dan Lokasi harus aktif, kalau tidak daftar WiFi kosong (dicatat sebagai tidak tersedia).
- Pembacaan sel di Android 10 ke atas memakai pembaruan asinkron; nilai bisa tertinggal sampai sekitar 5 detik.
- Penanda NYALA/PADAM masih manual.
- Aplikasi tidak bisa memaksa ganti band tanpa root.

## Ide berikutnya
- Penanda otomatis listrik padam (misalnya dari perubahan jumlah WiFi mendadak).
- Peta sinyal per titik di dalam rumah (mode jalan keliling).
- Perbandingan dua operator (SIM ganda).
- Kirim laporan langsung ke WhatsApp.

## Riwayat perubahan
- 2026-12-23 v1.0: paket zip lengkap untuk diunggah manual ke GitHub.
- 2026-12-20 v1.0: versi awal lengkap (pencatat, grafik, ringkasan, PDF, CSV, workflow build).
