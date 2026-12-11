#!/usr/bin/env python3
"""Buat katalog.json dari kumpulan ZIP hasil aplikasi Salin GMS.

Pemakaian:
    python3 buat_katalog.py FOLDER_ZIP BASE_URL [katalog.json]

Contoh:
    python3 buat_katalog.py ./paket https://github.com/USER/REPO/releases/download/v1/

Tiap ZIP harus dibuat dengan tab "Salin ke ZIP" (aplikasi v1.2 ke atas) agar punya daftar.txt.
Unggah semua ZIP dan katalog.json ke tempat https yang bisa diunduh (mis. GitHub Releases),
lalu isi alamat katalog.json di aplikasi (tombol Sumber).
"""
import hashlib
import json
import os
import sys
import zipfile
from urllib.parse import quote

# paket inti: hanya ini yang menentukan minSdk katalog, supaya aplikasi Google
# tambahan yang butuh Android lebih baru tidak menggugurkan seluruh paket
INTI = {
    "com.google.android.gms",
    "com.android.vending",
    "com.google.android.gsf",
    "com.google.android.gsf.login",
}


def baca_daftar(path):
    try:
        with zipfile.ZipFile(path) as z:
            try:
                txt = z.read("daftar.txt").decode("utf-8")
            except KeyError:
                return None
    except zipfile.BadZipFile:
        return None
    abi, sdk, min_all, min_inti, gms, gms_ver = "", 0, 0, 0, 0, ""
    for ln in txt.splitlines():
        ln = ln.strip()
        if not ln or ln == "SALINGMS1":
            continue
        f = ln.split("|")
        if f[0] == "META" and len(f) >= 3:
            abi = f[1].split(",")[0]
            sdk = int(f[2])
            continue
        if len(f) >= 8:
            try:
                m = int(f[7])
                min_all = max(min_all, m)
                if f[1] in INTI:
                    min_inti = max(min_inti, m)
            except ValueError:
                pass
            if f[1] == "com.google.android.gms":
                try:
                    gms = int(f[4])
                    gms_ver = f[3]
                except ValueError:
                    pass
    return abi, sdk, (min_inti or min_all), gms, gms_ver


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for blok in iter(lambda: fh.read(1 << 20), b""):
            h.update(blok)
    return h.hexdigest()


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        sys.exit(1)
    folder, base = sys.argv[1], sys.argv[2]
    if not base.startswith("https://"):
        sys.exit("BASE_URL harus diawali https://")
    if not base.endswith("/"):
        base += "/"
    keluar = sys.argv[3] if len(sys.argv) > 3 else "katalog.json"

    paket = []
    for nama in sorted(os.listdir(folder)):
        if not nama.lower().endswith(".zip"):
            continue
        path = os.path.join(folder, nama)
        info = baca_daftar(path)
        if not info or not info[0]:
            print("LEWATI (rusak, atau bukan hasil Salin GMS v1.2+):", nama)
            continue
        abi, sdk, min_sdk, gms, gms_ver = info
        paket.append({
            "nama": "GMS %s%s, Android API %d" % (gms_ver + " " if gms_ver else "", abi, sdk),
            "url": base + quote(nama),
            "sha256": sha256(path),
            "ukuran": os.path.getsize(path),
            "abi": abi,
            "sdk": sdk,
            "minSdk": min_sdk,
            "gmsKode": gms,
        })
        print("OK:", nama, abi, "sdk", sdk, "minSdk", min_sdk)

    with open(keluar, "w", encoding="utf-8") as fh:
        json.dump({"versi": 1, "paket": paket}, fh, indent=2, ensure_ascii=False)
    print("Selesai: %d paket -> %s" % (len(paket), keluar))


if __name__ == "__main__":
    main()
