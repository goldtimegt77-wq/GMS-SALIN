package com.salin.gms;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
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

    static final int C_P1 = 0xFF5B3DF5, C_P2 = 0xFF2F80ED, C_BG = 0xFFF4F6FB,
            C_TEXT = 0xFF1B1F3B, C_SUB = 0xFF6B7194, C_OK = 0xFF1FB57A,
            C_ERR = 0xFFE5484D, C_OFF = 0xFFE3E6F3;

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

    static class Item {
        String pkg, label, versi;
        PackageInfo info;
        Drawable icon;
        long size;
        int apk;
    }

    static class Holder {
        LinearLayout outer, card;
        ImageView icon;
        TextView name, sub, meta, check;
    }

    private final List<Item> items = new ArrayList<>();
    private boolean[] checked = new boolean[0];
    private ListView listView;
    private Adapter adapter;
    private TextView chip, btnSalin, status, resTitle, resPath, badge, btnShare, btnOpen;
    private ProgressBar pb;
    private View resultBox, panel, header;
    private ObjectAnimator pulse;
    private Uri shareUri;
    private boolean bekerja = false;

    // ---------- util ----------
    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private GradientDrawable shape(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private Drawable ripple(Drawable content, int color, float radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(color), content, shape(Color.WHITE, radiusDp));
    }

    private String fmt(long b) {
        if (b < 1024 * 1024) return Math.max(1, b / 1024) + " KB";
        return String.format(Locale.US, "%.1f MB", b / 1048576.0);
    }

    private TextView text(String t, float sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private TextView pill(String t, final Runnable aksi) {
        TextView v = text(t, 13, C_P1, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(8), dp(10), dp(8), dp(10));
        GradientDrawable bg = shape(Color.WHITE, 20);
        bg.setStroke(dp(1), C_OFF);
        v.setBackground(ripple(bg, 0x225B3DF5, 20));
        v.setElevation(dp(1));
        v.setOnClickListener(x -> aksi.run());
        return v;
    }

    // ---------- lifecycle ----------
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Window w = getWindow();
        w.setStatusBarColor(C_P1);
        w.setNavigationBarColor(Color.WHITE);
        if (Build.VERSION.SDK_INT >= 26) {
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT < 29
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
        }
        buatUi();
        muatDaftar();
        masukAnimasi();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (pulse != null) pulse.cancel();
    }

    // ---------- UI ----------
    private void buatUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);

        // Header gradien
        header = new LinearLayout(this);
        LinearLayout hd = (LinearLayout) header;
        hd.setOrientation(LinearLayout.VERTICAL);
        hd.setPadding(dp(22), dp(24), dp(22), dp(24));
        GradientDrawable hg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{C_P1, C_P2});
        float r = dp(28);
        hg.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        hd.setBackground(hg);
        hd.setElevation(dp(6));
        hd.addView(text("Salin GMS ke ZIP", 26, Color.WHITE, true));
        TextView sub = text("Cadangkan APK Google Play Services dan kawan-kawan jadi satu file ZIP", 13, 0xCCFFFFFF, false);
        sub.setPadding(0, dp(4), 0, dp(14));
        hd.addView(sub);
        chip = text("", 13, Color.WHITE, true);
        chip.setPadding(dp(14), dp(7), dp(14), dp(7));
        chip.setBackground(shape(0x33FFFFFF, 20));
        hd.addView(chip, new LinearLayout.LayoutParams(-2, -2));
        root.addView(hd, new LinearLayout.LayoutParams(-1, -2));

        // Baris pilihan cepat
        LinearLayout baris = new LinearLayout(this);
        baris.setPadding(dp(14), dp(14), dp(14), dp(6));
        TextView p1 = pill("Inti GMS", this::pilihInti);
        TextView p2 = pill("Semua", () -> pilihSemua(true));
        TextView p3 = pill("Kosongkan", () -> pilihSemua(false));
        for (TextView p : new TextView[]{p1, p2, p3}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins(dp(4), 0, dp(4), 0);
            baris.addView(p, lp);
        }
        root.addView(baris, new LinearLayout.LayoutParams(-1, -2));

        // Daftar
        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setClipToPadding(false);
        listView.setPadding(0, dp(4), 0, dp(16));
        listView.setVerticalScrollBarEnabled(false);
        listView.setSelector(android.R.color.transparent);
        listView.setOnItemClickListener((p, v, pos, id) -> {
            checked[pos] = !checked[pos];
            final Holder h = (Holder) v.getTag();
            terapkanCek(h, checked[pos], true);
            h.card.animate().cancel();
            h.card.animate().scaleX(0.97f).scaleY(0.97f).setDuration(80).withEndAction(() ->
                    h.card.animate().scaleX(1f).scaleY(1f).setDuration(140)
                            .setInterpolator(new OvershootInterpolator()).start()).start();
            updateCounter();
        });
        root.addView(listView, new LinearLayout.LayoutParams(-1, 0, 1f));

        // Panel bawah
        LinearLayout pn = new LinearLayout(this);
        panel = pn;
        pn.setOrientation(LinearLayout.VERTICAL);
        pn.setPadding(dp(20), dp(16), dp(20), dp(18));
        GradientDrawable pg = shape(Color.WHITE, 0);
        float pr = dp(26);
        pg.setCornerRadii(new float[]{pr, pr, pr, pr, 0, 0, 0, 0});
        pn.setBackground(pg);
        pn.setElevation(dp(14));

        pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(1000);
        GradientDrawable fg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{C_P1, C_P2});
        fg.setCornerRadius(dp(5));
        ClipDrawable clip = new ClipDrawable(fg, Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{shape(C_OFF, 5), clip});
        ld.setId(0, android.R.id.background);
        ld.setId(1, android.R.id.progress);
        pb.setProgressDrawable(ld);
        pb.setVisibility(View.GONE);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, dp(10));
        plp.bottomMargin = dp(10);
        pn.addView(pb, plp);

        status = text("Siap menyalin. Hasil disimpan di folder Download.", 13, C_SUB, false);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.bottomMargin = dp(12);
        pn.addView(status, slp);

        // Kotak hasil
        LinearLayout rb = new LinearLayout(this);
        resultBox = rb;
        rb.setOrientation(LinearLayout.VERTICAL);
        rb.setVisibility(View.GONE);
        LinearLayout rrow = new LinearLayout(this);
        rrow.setGravity(Gravity.CENTER_VERTICAL);
        badge = text("✓", 20, Color.WHITE, true);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(shape(C_OK, 22));
        rrow.addView(badge, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout rcol = new LinearLayout(this);
        rcol.setOrientation(LinearLayout.VERTICAL);
        resTitle = text("", 16, C_TEXT, true);
        resPath = text("", 12, C_SUB, false);
        rcol.addView(resTitle);
        rcol.addView(resPath);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
        clp.leftMargin = dp(12);
        rrow.addView(rcol, clp);
        rb.addView(rrow);
        LinearLayout rbtn = new LinearLayout(this);
        rbtn.setPadding(0, dp(12), 0, dp(12));
        btnShare = pill("Bagikan ZIP", this::bagikan);
        btnOpen = pill("Buka Download", this::bukaDownload);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, -2, 1f);
        b1.rightMargin = dp(6);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, -2, 1f);
        b2.leftMargin = dp(6);
        rbtn.addView(btnShare, b1);
        rbtn.addView(btnOpen, b2);
        rb.addView(rbtn);
        pn.addView(rb, new LinearLayout.LayoutParams(-1, -2));

        // Tombol utama
        btnSalin = text("SALIN & BUAT ZIP", 16, Color.WHITE, true);
        btnSalin.setGravity(Gravity.CENTER);
        btnSalin.setLetterSpacing(0.05f);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{C_P1, C_P2});
        bg.setCornerRadius(dp(28));
        btnSalin.setBackground(ripple(bg, 0x55FFFFFF, 28));
        btnSalin.setElevation(dp(6));
        btnSalin.setOnClickListener(v -> mulaiSalin());
        pn.addView(btnSalin, new LinearLayout.LayoutParams(-1, dp(56)));

        root.addView(pn, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);

        pulse = ObjectAnimator.ofPropertyValuesHolder(btnSalin,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.025f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.025f));
        pulse.setDuration(900);
        pulse.setRepeatCount(ObjectAnimator.INFINITE);
        pulse.setRepeatMode(ObjectAnimator.REVERSE);
        pulse.start();
    }

    private void masukAnimasi() {
        header.setAlpha(0f);
        header.setTranslationY(-dp(60));
        header.animate().alpha(1f).translationY(0).setDuration(500)
                .setInterpolator(new DecelerateInterpolator()).start();
        panel.setTranslationY(dp(160));
        panel.animate().translationY(0).setStartDelay(250).setDuration(500)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private void terapkanCek(Holder h, boolean on, boolean anim) {
        GradientDrawable g = shape(Color.WHITE, 16);
        g.setStroke(dp(2), on ? C_P1 : 0x00000000);
        h.card.setBackground(g);
        h.check.setBackground(shape(on ? C_P1 : C_OFF, 14));
        h.check.setText(on ? "✓" : "");
        if (anim) {
            h.check.animate().cancel();
            h.check.setScaleX(0.4f);
            h.check.setScaleY(0.4f);
            h.check.animate().scaleX(1f).scaleY(1f).setDuration(260)
                    .setInterpolator(new OvershootInterpolator(3f)).start();
        } else {
            h.check.setScaleX(1f);
            h.check.setScaleY(1f);
        }
    }

    private class Adapter extends BaseAdapter {
        int lastAnim = -1;

        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int pos, View cv, ViewGroup parent) {
            Holder h;
            if (cv == null) {
                h = new Holder();
                h.outer = new LinearLayout(MainActivity.this);
                h.outer.setPadding(dp(14), dp(5), dp(14), dp(5));
                h.outer.setClipChildren(false);
                h.card = new LinearLayout(MainActivity.this);
                h.card.setOrientation(LinearLayout.HORIZONTAL);
                h.card.setGravity(Gravity.CENTER_VERTICAL);
                h.card.setPadding(dp(12), dp(12), dp(14), dp(12));
                h.card.setElevation(dp(2));
                h.outer.addView(h.card, new LinearLayout.LayoutParams(-1, -2));

                h.icon = new ImageView(MainActivity.this);
                h.card.addView(h.icon, new LinearLayout.LayoutParams(dp(46), dp(46)));

                LinearLayout col = new LinearLayout(MainActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);
                h.name = text("", 15, C_TEXT, true);
                h.sub = text("", 11, C_SUB, false);
                h.meta = text("", 12, C_P1, false);
                for (TextView t : new TextView[]{h.name, h.sub, h.meta}) {
                    t.setSingleLine(true);
                    t.setEllipsize(TextUtils.TruncateAt.END);
                    col.addView(t);
                }
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
                clp.leftMargin = dp(12);
                clp.rightMargin = dp(8);
                h.card.addView(col, clp);

                h.check = text("", 14, Color.WHITE, true);
                h.check.setGravity(Gravity.CENTER);
                h.card.addView(h.check, new LinearLayout.LayoutParams(dp(28), dp(28)));

                cv = h.outer;
                cv.setTag(h);
            } else {
                h = (Holder) cv.getTag();
            }
            Item it = items.get(pos);
            h.icon.setImageDrawable(it.icon);
            h.name.setText(it.label);
            h.sub.setText(it.pkg);
            h.meta.setText("v" + it.versi + "  •  " + fmt(it.size) + (it.apk > 1 ? "  •  " + it.apk + " APK" : ""));
            terapkanCek(h, checked[pos], false);

            cv.animate().cancel();
            if (pos > lastAnim) {
                lastAnim = pos;
                cv.setAlpha(0f);
                cv.setTranslationY(dp(46));
                cv.animate().alpha(1f).translationY(0)
                        .setStartDelay(Math.min(pos, 8) * 60L + 350)
                        .setDuration(380).setInterpolator(new DecelerateInterpolator()).start();
            } else {
                cv.setAlpha(1f);
                cv.setTranslationY(0);
            }
            return cv;
        }
    }

    // ---------- data ----------
    private void muatDaftar() {
        PackageManager pm = getPackageManager();
        for (PackageInfo pi : pm.getInstalledPackages(0)) {
            String p = pi.packageName;
            if (!(p.startsWith("com.google.") || p.equals("com.android.vending"))) continue;
            Item it = new Item();
            it.pkg = p;
            it.info = pi;
            it.versi = pi.versionName == null ? String.valueOf(pi.versionCode) : pi.versionName;
            ApplicationInfo ai = pi.applicationInfo;
            try { it.label = String.valueOf(ai.loadLabel(pm)); } catch (Exception e) { it.label = p; }
            try { it.icon = ai.loadIcon(pm); } catch (Exception e) { it.icon = pm.getDefaultActivityIcon(); }
            List<File> fl = daftarApk(ai);
            it.apk = fl.size();
            for (File f : fl) it.size += f.length();
            items.add(it);
        }
        Collections.sort(items, (a, c) -> a.label.compareToIgnoreCase(c.label));
        checked = new boolean[items.size()];
        adapter = new Adapter();
        listView.setAdapter(adapter);
        pilihInti();
        if (items.isEmpty()) {
            status.setText("Tidak ada aplikasi Google/GMS yang terpasang di perangkat ini.");
        }
    }

    private List<File> daftarApk(ApplicationInfo ai) {
        List<File> files = new ArrayList<>();
        files.add(new File(ai.sourceDir));
        if (ai.splitSourceDirs != null) {
            for (String s : ai.splitSourceDirs) files.add(new File(s));
        }
        return files;
    }

    private void pilihInti() {
        for (int i = 0; i < items.size(); i++) checked[i] = INTI.contains(items.get(i).pkg);
        adapter.notifyDataSetChanged();
        updateCounter();
    }

    private void pilihSemua(boolean ya) {
        for (int i = 0; i < items.size(); i++) checked[i] = ya;
        adapter.notifyDataSetChanged();
        updateCounter();
    }

    private void updateCounter() {
        int n = 0;
        long bytes = 0;
        for (int i = 0; i < items.size(); i++) {
            if (checked[i]) { n++; bytes += items.get(i).size; }
        }
        chip.setText(n + " dari " + items.size() + " dipilih  •  " + fmt(bytes));
        chip.animate().cancel();
        chip.setScaleX(1.1f);
        chip.setScaleY(1.1f);
        chip.animate().scaleX(1f).scaleY(1f).setDuration(220)
                .setInterpolator(new OvershootInterpolator()).start();
    }

    // ---------- aksi ----------
    private void mulaiSalin() {
        if (bekerja) return;
        final List<Item> pilihan = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) if (checked[i]) pilihan.add(items.get(i));
        if (pilihan.isEmpty()) {
            ObjectAnimator.ofFloat(btnSalin, View.TRANSLATION_X, 0, -dp(12), dp(12), -dp(8), dp(8), 0)
                    .setDuration(400).start();
            Toast.makeText(this, "Pilih minimal satu aplikasi", Toast.LENGTH_SHORT).show();
            return;
        }
        bekerja = true;
        pulse.cancel();
        btnSalin.setScaleX(1f);
        btnSalin.setScaleY(1f);
        btnSalin.setText("MENYALIN…");
        btnSalin.setAlpha(0.7f);
        resultBox.setVisibility(View.GONE);
        pb.setProgress(0);
        pb.setAlpha(0f);
        pb.setVisibility(View.VISIBLE);
        pb.animate().alpha(1f).setDuration(250).start();
        shareUri = null;

        new Thread(() -> {
            String hasil;
            boolean ok = true;
            try {
                hasil = buatZip(pilihan);
            } catch (Exception e) {
                ok = false;
                hasil = "Gagal: " + e.getMessage();
            }
            final String pesan = hasil;
            final boolean sukses = ok;
            runOnUiThread(() -> selesai(sukses, pesan, pilihan.size()));
        }).start();
    }

    private void setProgress(final int p) {
        runOnUiThread(() -> {
            ObjectAnimator a = ObjectAnimator.ofInt(pb, "progress", pb.getProgress(), p);
            a.setDuration(160);
            a.start();
        });
    }

    private void tampil(final String s) {
        runOnUiThread(() -> status.setText(s));
    }

    private void selesai(boolean ok, String pesan, int jumlah) {
        bekerja = false;
        btnSalin.setText("SALIN & BUAT ZIP");
        btnSalin.setAlpha(1f);
        pulse.start();

        if (ok) {
            ObjectAnimator.ofInt(pb, "progress", pb.getProgress(), 1000).setDuration(250).start();
            status.setText("");
            badge.setText("✓");
            badge.setBackground(shape(C_OK, 22));
            resTitle.setText("Selesai! " + jumlah + " aplikasi disalin");
        } else {
            pb.setVisibility(View.GONE);
            status.setText("");
            badge.setText("!");
            badge.setBackground(shape(C_ERR, 22));
            resTitle.setText("Terjadi kesalahan");
        }
        resPath.setText(pesan);
        btnShare.setVisibility(ok && shareUri != null ? View.VISIBLE : View.GONE);
        btnOpen.setVisibility(ok ? View.VISIBLE : View.GONE);

        resultBox.setVisibility(View.VISIBLE);
        resultBox.setAlpha(0f);
        resultBox.setTranslationY(dp(24));
        resultBox.animate().alpha(1f).translationY(0).setDuration(380)
                .setInterpolator(new DecelerateInterpolator()).start();
        badge.setScaleX(0f);
        badge.setScaleY(0f);
        badge.animate().scaleX(1f).scaleY(1f).setStartDelay(150).setDuration(420)
                .setInterpolator(new OvershootInterpolator(3f)).start();
    }

    private void bagikan() {
        if (shareUri == null) return;
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("application/zip");
        i.putExtra(Intent.EXTRA_STREAM, shareUri);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(i, "Bagikan ZIP"));
    }

    private void bukaDownload() {
        try {
            startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
        } catch (Exception e) {
            Toast.makeText(this, "Buka folder Download lewat aplikasi File", Toast.LENGTH_SHORT).show();
        }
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
            shareUri = uri;
            lokasi = "Download/" + nama;
        } else {
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            dir.mkdirs();
            File f = new File(dir, nama);
            out = new FileOutputStream(f);
            lokasi = "Download/" + nama;
        }

        long total = 0;
        for (Item it : pilihan) total += it.size;
        if (total < 1) total = 1;
        long selesai = 0;
        int lastP = -1;

        StringBuilder info = new StringBuilder();
        info.append("Perangkat: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        info.append("Android: ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n");
        info.append("ABI: ").append(Arrays.toString(Build.SUPPORTED_ABIS)).append("\n\n");

        int no = 0;
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.setLevel(1); // APK sudah terkompres
            for (Item it : pilihan) {
                no++;
                tampil("Menyalin " + no + " dari " + pilihan.size() + ": " + it.label);
                String dasar = it.pkg + "-" + it.versi.replaceAll("[^A-Za-z0-9._-]", "_");
                List<File> files = daftarApk(it.info.applicationInfo);
                for (int i = 0; i < files.size(); i++) {
                    File f = files.get(i);
                    String entri = files.size() == 1 ? dasar + ".apk"
                            : dasar + "/" + (i == 0 ? "base.apk" : f.getName());
                    zip.putNextEntry(new ZipEntry(entri));
                    try (InputStream in = new FileInputStream(f)) {
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            zip.write(buf, 0, n);
                            selesai += n;
                            int p = (int) (selesai * 1000L / total);
                            if (p != lastP) { lastP = p; setProgress(p); }
                        }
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
        return lokasi;
    }
}
