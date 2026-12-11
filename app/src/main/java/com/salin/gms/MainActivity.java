package com.salin.gms;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class MainActivity extends Activity {

    // Paket inti GMS yang dipilih otomatis
    private static final Set<String> INTI = new HashSet<>(Arrays.asList(
            "com.google.android.gms",
            "com.android.vending",
            "com.google.android.gsf",
            "com.google.android.gsf.login",
            "com.google.android.syncadapters.contacts",
            "com.google.android.syncadapters.calendar",
            "com.google.android.backuptransport",
            "com.google.android.configupdater",
            "com.google.android.partnersetup",
            "com.google.android.onetimeinitializer",
            "com.google.android.ext.services",
            "com.google.android.ext.shared",
            "com.google.android.webview"
    ));

    private static class Item {
        String pkg, label, versi;
        PackageInfo info;
        @Override public String toString() { return label + "\n" + pkg + "  (v" + versi + ")"; }
    }

    private final List<Item> items = new ArrayList<>();
    private ListView listView;
    private TextView status;
    private Button btnSalin;
    private ArrayAdapter<Item> adapter;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
        }
        buatUi();
        muatDaftar();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private void buatUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(12));

        TextView judul = new TextView(this);
        judul.setText("Penyalin APK GMS → ZIP");
        judul.setTextSize(20);
        judul.setTextColor(Color.BLACK);
        root.addView(judul);

        status = new TextView(this);
        status.setPadding(0, dp(6), 0, dp(6));
        root.addView(status);

        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.addView(tombol("Inti GMS", v -> pilih(true)), bobot());
        baris.addView(tombol("Semua", v -> pilihSemua(true)), bobot());
        baris.addView(tombol("Kosong", v -> pilihSemua(false)), bobot());
        root.addView(baris);

        listView = new ListView(this);
        listView.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        root.addView(listView, new LinearLayout.LayoutParams(-1, 0, 1f));

        btnSalin = tombol("SALIN & BUAT ZIP", v -> mulaiSalin());
        btnSalin.setGravity(Gravity.CENTER);
        root.addView(btnSalin);

        setContentView(root);
    }

    private LinearLayout.LayoutParams bobot() {
        return new LinearLayout.LayoutParams(0, -2, 1f);
    }

    private Button tombol(String t, View.OnClickListener l) {
        Button x = new Button(this);
        x.setText(t);
        x.setOnClickListener(l);
        return x;
    }

    private void muatDaftar() {
        PackageManager pm = getPackageManager();
        List<PackageInfo> semua = pm.getInstalledPackages(0);
        for (PackageInfo pi : semua) {
            String p = pi.packageName;
            if (p.startsWith("com.google.") || p.equals("com.android.vending")) {
                Item it = new Item();
                it.pkg = p;
                it.info = pi;
                it.versi = pi.versionName == null ? String.valueOf(pi.versionCode) : pi.versionName;
                try {
                    it.label = String.valueOf(pi.applicationInfo.loadLabel(pm));
                } catch (Exception e) {
                    it.label = p;
                }
                items.add(it);
            }
        }
        Collections.sort(items, (a, c) -> a.label.compareToIgnoreCase(c.label));
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_multiple_choice, items);
        listView.setAdapter(adapter);
        pilih(true);
        if (items.isEmpty()) {
            status.setText("Tidak ada aplikasi Google/GMS yang terpasang di perangkat ini.");
        }
    }

    private void pilih(boolean inti) {
        for (int i = 0; i < items.size(); i++) {
            listView.setItemChecked(i, INTI.contains(items.get(i).pkg));
        }
        updateStatus();
    }

    private void pilihSemua(boolean ya) {
        for (int i = 0; i < items.size(); i++) listView.setItemChecked(i, ya);
        updateStatus();
    }

    private void updateStatus() {
        int n = 0;
        for (int i = 0; i < items.size(); i++) if (listView.isItemChecked(i)) n++;
        status.setText(items.size() + " aplikasi ditemukan, " + n + " dipilih.\nHasil: folder Download.");
    }

    private void mulaiSalin() {
        final List<Item> pilihan = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) if (listView.isItemChecked(i)) pilihan.add(items.get(i));
        if (pilihan.isEmpty()) {
            Toast.makeText(this, "Pilih minimal satu aplikasi", Toast.LENGTH_SHORT).show();
            return;
        }
        btnSalin.setEnabled(false);
        new Thread(() -> {
            String hasil;
            try {
                hasil = buatZip(pilihan);
            } catch (Exception e) {
                hasil = "Gagal: " + e.getMessage();
            }
            final String pesan = hasil;
            runOnUiThread(() -> {
                status.setText(pesan);
                btnSalin.setEnabled(true);
            });
        }).start();
    }

    private void tampil(final String s) {
        runOnUiThread(() -> status.setText(s));
    }

    private String buatZip(List<Item> pilihan) throws Exception {
        String nama = "GMS_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".zip";
        OutputStream out;
        String lokasi;

        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Downloads.DISPLAY_NAME, nama);
            cv.put(MediaStore.Downloads.MIME_TYPE, "application/zip");
            cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) throw new Exception("tidak bisa membuat file di Download");
            out = getContentResolver().openOutputStream(uri);
            lokasi = "Download/" + nama;
        } else {
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            dir.mkdirs();
            File f = new File(dir, nama);
            out = new java.io.FileOutputStream(f);
            lokasi = f.getAbsolutePath();
        }

        StringBuilder info = new StringBuilder();
        info.append("Perangkat: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        info.append("Android: ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n");
        info.append("ABI: ").append(Arrays.toString(Build.SUPPORTED_ABIS)).append("\n\n");

        int no = 0;
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.setLevel(1); // APK sudah terkompres
            for (Item it : pilihan) {
                no++;
                tampil("Menyalin " + no + "/" + pilihan.size() + ": " + it.label);
                ApplicationInfo ai = it.info.applicationInfo;
                String dasar = it.pkg + "-" + it.versi.replaceAll("[^A-Za-z0-9._-]", "_");
                List<File> files = new ArrayList<>();
                files.add(new File(ai.sourceDir));
                if (Build.VERSION.SDK_INT >= 21 && ai.splitSourceDirs != null) {
                    for (String s : ai.splitSourceDirs) files.add(new File(s));
                }
                for (int i = 0; i < files.size(); i++) {
                    File f = files.get(i);
                    String entri = (i == 0) ? dasar + ".apk" : dasar + "/" + f.getName();
                    if (files.size() > 1 && i == 0) entri = dasar + "/base.apk";
                    zip.putNextEntry(new ZipEntry(entri));
                    try (InputStream in = new FileInputStream(f)) {
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = in.read(buf)) > 0) zip.write(buf, 0, n);
                    }
                    zip.closeEntry();
                }
                info.append(it.label).append(" | ").append(it.pkg).append(" | v").append(it.versi)
                        .append(" | ").append(files.size()).append(" file APK\n");
            }
            zip.putNextEntry(new ZipEntry("info.txt"));
            zip.write(info.toString().getBytes("UTF-8"));
            zip.closeEntry();
        }
        return "Selesai! " + pilihan.size() + " aplikasi disalin ke:\n" + lokasi;
    }
}
