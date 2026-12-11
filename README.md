# Salin & Pasang GMS

Aplikasi Android dengan dua mode:

1. **Salin ke ZIP** - menyalin APK aplikasi Google (Play Services, Play Store, GSF, dll) yang terpasang
   ke satu file ZIP di folder Download. Isi ZIP: daftar.txt (daftar paket + versi), APK (split APK
   disimpan dalam subfolder), info.txt.
2. **Pasang dari ZIP** - pilih ZIP hasil salinan di HP lain, centang aplikasinya, lalu aplikasi
   memasang semuanya berurutan (GSF, GMS, Play Store dulu). Android mewajibkan satu dialog konfirmasi
   per aplikasi.

## Cara build
1. Buat repo GitHub baru, unggah seluruh isi folder ini.
2. Tab Actions > Build APK > Run workflow.
3. Unduh artifact SalinGMS-apk (app-debug.apk), pasang di HP.

## Batasan
- CPU (ABI) dan versi Android HP tujuan harus cocok dengan HP asal.
- Versi yang sama atau lebih baru yang sudah terpasang dilewati (Android tidak boleh downgrade).
- Pada HP tanpa GMS, GMS terpasang sebagai aplikasi biasa; fitur yang butuh status aplikasi sistem
  bisa terbatas.
