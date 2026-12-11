# Salin GMS ke ZIP

Aplikasi Android yang menyalin APK aplikasi Google (GMS: Play Services, Play Store, GSF, dll)
yang terpasang di HP, lalu mengemasnya jadi satu file ZIP di folder Download.
Aplikasi dengan split APK disimpan dalam subfolder. Ada info.txt berisi daftar versi.

## Cara build
1. Buat repo GitHub baru, unggah seluruh isi folder ini.
2. Buka tab Actions > Build APK > Run workflow.
3. Unduh artifact SalinGMS-apk (app-debug.apk), pasang di HP.

Atau di Android Studio: buka folder ini, lalu Build > Build APK.
