# Salin & Pasang GMS (v1.4.0)

Aplikasi Android dengan dua mode:

1. **Salin ke ZIP** - menyalin APK aplikasi Google (Play Services, Play Store, GSF, dll) yang terpasang
   ke satu file ZIP di folder Download. Isi ZIP: daftar.txt (daftar paket + versi), APK (split APK
   disimpan dalam subfolder), info.txt.
2. **Pasang dari ZIP** - pilih ZIP hasil salinan di HP lain, centang aplikasinya, lalu aplikasi
   memasang semuanya berurutan (GSF, GMS, Play Store dulu). Android mewajibkan satu dialog konfirmasi
   per aplikasi (pembaruan di Android 12+ kadang bisa tanpa dialog).

## Cara build
1. Buat repo GitHub baru, unggah seluruh isi folder ini (termasuk `app/debug.keystore`).
2. Tab Actions > Build APK > Run workflow.
3. Unduh artifact SalinGMS-apk (app-debug.apk), pasang di HP.

> **Catatan pembaruan v1.4:** APK kini ditandatangani dengan keystore debug tetap (`app/debug.keystore`),
> jadi build berikutnya bisa langsung memperbarui build sebelumnya. Khusus **sekali ini**, jika di HP
> masih terpasang versi lama yang ditandatangani kunci acak, copot dulu versi lama sebelum memasang v1.4.
> Keystore ini bersifat publik (kata sandi `android`), cukup untuk pemakaian pribadi, jangan dipakai untuk rilis toko aplikasi.

## Yang baru di v1.4
- **Tombol BATALKAN** saat menyalin, mengunduh, memeriksa ZIP, atau memasang. ZIP yang belum utuh otomatis dihapus.
- **Pilih paket dari katalog**: bila lebih dari satu paket cocok dengan HP, muncul daftar pilihan
  (yang paling cocok ditandai "disarankan").
- **Pemeriksaan tanda tangan Google** pada setiap aplikasi di ZIP:
  - ZIP unduhan: paket inti (GSF, GMS, Play Store) yang bukan tanda tangan Google **diblokir**, paket lain ditandai.
  - ZIP pilihan sendiri: aplikasi bertanda tangan lain diberi peringatan dan tidak dipilih otomatis.
- **Log hasil bisa disalin**: tekan lama teks hasil/kesalahan untuk memilih dan menyalinnya.
- Sisa unduhan (file ZIP ratusan MB) dibersihkan otomatis; unduhan disimpan di cache privat aplikasi.
- Tombol dan daftar dikunci selama proses berjalan agar pilihan tidak berubah di tengah jalan.

## Perbaikan bug di v1.4
- ZIP yang gagal atau dibatalkan tidak lagi tertinggal setengah jadi di folder Download
  (sekarang tersembunyi sampai selesai, dan dihapus bila gagal).
- Android 9 ke bawah: izin penyimpanan dicek dulu sebelum menyalin, dengan pesan yang jelas.
- Dialog konfirmasi pemasangan yang gagal dibuka tidak lagi membuat aplikasi menunggu 10 menit tanpa kabar.
- Dialog **Sumber** tidak lagi menutup sendiri saat alamat salah.
- Unduhan ke file sementara dulu, baru dipakai setelah checksum cocok; sisa unduhan gagal dihapus.
- File `.APK` berhuruf besar kini ikut terbaca.
- Alat katalog: satu ZIP rusak tidak lagi menghentikan seluruh proses; `minSdk` katalog dihitung dari paket inti
  saja (sebelumnya satu aplikasi Google tambahan yang butuh Android baru bisa membuat seluruh paket "tidak cocok");
  nama file dengan spasi di-encode di URL.

## Batasan
- CPU (ABI) dan versi Android HP tujuan harus cocok dengan HP asal.
- Versi yang sama atau lebih baru yang sudah terpasang dilewati (Android tidak boleh downgrade).
- Pada HP tanpa GMS, GMS terpasang sebagai aplikasi biasa; fitur yang butuh status aplikasi sistem
  bisa terbatas.
- Urutan pemasangan mengikuti urutan di dalam ZIP. ZIP buatan aplikasi ini sudah berurutan
  (GSF, GMS, Play Store dulu); ZIP buatan tangan tidak dijamin.
- Android 9 ke bawah: tombol Bagikan tidak tersedia, ambil ZIP lewat aplikasi File.

## Unduh otomatis paket yang cocok
Di tab **Pasang dari ZIP**, tombol **Unduh otomatis** memilih paket ZIP yang cocok dengan CPU (ABI)
dan versi Android HP, mengunduhnya, memeriksa checksum SHA-256, memeriksa tanda tangan Google,
lalu memuatnya ke daftar pasang.

Google tidak menyediakan API publik untuk APK Play Services, jadi paket diambil dari katalog milik Anda sendiri:
1. Buat ZIP dengan tab **Salin ke ZIP** di beberapa HP (tiap CPU/Android yang dibutuhkan, mis. arm64-v8a dan armeabi-v7a).
2. Kumpulkan semua ZIP dalam satu folder, lalu jalankan:
   `python3 alat/buat_katalog.py FOLDER_ZIP https://github.com/USER/REPO/releases/download/v1/`
3. Unggah semua ZIP dan `katalog.json` ke GitHub Releases (atau hosting https lain).
4. Di aplikasi, ketuk **Sumber**, isi alamat `katalog.json` (alamat raw/unduhan langsung), lalu **Unduh otomatis**.

Contoh format ada di `alat/katalog.contoh.json`.
