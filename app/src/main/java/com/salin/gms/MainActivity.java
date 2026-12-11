package com.salin.gms;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import android.content.pm.Signature;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class MainActivity extends Activity {

    static final int C_P1 = 0xFF5B3DF5, C_P2 = 0xFF2F80ED, C_BG = 0xFFF4F6FB,
            C_TEXT = 0xFF1B1F3B, C_SUB = 0xFF6B7194, C_OK = 0xFF1FB57A,
            C_ERR = 0xFFE5484D, C_OFF = 0xFFE3E6F3;

    static final String AKSI = "com.salin.gms.INSTALL_HASIL";
    static final int REQ_ZIP = 77;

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
        String pkg, label, versi, prefix = "", note = "";
        PackageInfo info;
        Drawable icon;
        long size, versiKode;
        int apk, minSdk;
        boolean pilih, bisa = true;
    }

    static class Holder {
        LinearLayout outer, card;
        ImageView icon;
        TextView name, sub, meta, check;
    }

    static class Dibatalkan extends Exception {
        private static final long serialVersionUID = 1L;
        Dibatalkan() { super("dibatalkan oleh pengguna"); }
    }

    static final int ERR_DIALOG = -2;

    private final List<Item> localItems = new ArrayList<>();
    private final List<Item> zipItems = new ArrayList<>();
    private List<Item> items = localItems;
    private boolean modeZip = false;
    private volatile Uri zipUri;
    private String zipStatus = "";

    private ListView listView;
    private Adapter adapter;
    private TextView chip, btnSalin, status, resTitle, resPath, badge, btnShare, btnOpen,
            tabSalin, tabPasang, kosong;
    private LinearLayout baris2;
    private SharedPreferences prefs;
    private ProgressBar pb;
    private View resultBox, panel, header;
    private ObjectAnimator pulse;
    private Uri shareUri;
    private boolean bekerja = false;
    private volatile boolean batal = false;

    // status dari PackageInstaller
    private volatile CountDownLatch latch;
    private volatile int statusAkhir;
    private volatile String pesanAkhir;
    private volatile boolean resumed = true;

    private final BroadcastReceiver penerima = new BroadcastReceiver() {
        @Override
        @SuppressWarnings("deprecation")
        public void onReceive(Context c, Intent in) {
            int st = in.getIntExtra(PackageInstaller.EXTRA_STATUS, -999);
            if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent konfirmasi = in.getParcelableExtra(Intent.EXTRA_INTENT);
                if (konfirmasi != null) {
                    konfirmasi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try {
                        startActivity(konfirmasi);
                    } catch (Exception ex) {
                        statusAkhir = ERR_DIALOG;
                        pesanAkhir = "dialog konfirmasi tidak bisa dibuka (biarkan aplikasi ini tetap di layar)";
                        CountDownLatch l = latch;
                        if (l != null) l.countDown();
                    }
                }
            } else {
                statusAkhir = st;
                pesanAkhir = in.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                CountDownLatch l = latch;
                if (l != null) l.countDown();
            }
        }
    };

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
        v.setOnClickListener(x -> { if (!bekerja) aksi.run(); });
        return v;
    }

    @SuppressWarnings("deprecation")
    private static long kode(PackageInfo p) {
        return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode;
    }

    private static int minSdkOf(ApplicationInfo ai) {
        return Build.VERSION.SDK_INT >= 24 ? ai.minSdkVersion : 0;
    }

    private static String grup(String n) {
        int i = n.indexOf('/');
        return i > 0 ? n.substring(0, i) : n;
    }

    private static boolean adalahApk(String n) {
        return n.toLowerCase(Locale.ROOT).endsWith(".apk");
    }

    private static boolean anggota(ZipEntry e, String key) {
        return e != null && !e.isDirectory() && adalahApk(e.getName()) && grup(e.getName()).equals(key);
    }

    private static File berkasDariUri(Uri u) {
        return u != null && "file".equals(u.getScheme()) && u.getPath() != null ? new File(u.getPath()) : null;
    }

    // folder kerja untuk unduhan: cache internal (privat) dulu, cache eksternal bila tidak muat
    private File dirKerja(long butuh) {
        File dalam = getCacheDir();
        if (butuh <= 0 || dalam.getUsableSpace() >= butuh) return dalam;
        File luar = getExternalCacheDir();
        if (luar != null && luar.getUsableSpace() >= butuh) return luar;
        return null;
    }

    // hapus sisa unduhan/pemeriksaan, kecuali berkas yang sedang dipakai
    private void bersihkanCache(File simpan) {
        for (File d : new File[]{getCacheDir(), getExternalCacheDir()}) {
            if (d == null) continue;
            File[] fl = d.listFiles();
            if (fl == null) continue;
            for (File f : fl) {
                String n = f.getName();
                boolean milik = n.startsWith("paket_gms") || n.equals("cek.apk");
                if (milik && (simpan == null || !f.equals(simpan))) f.delete();
            }
        }
    }

    private static int prio(String p) {
        switch (p) {
            case "com.google.android.gsf.login": return 0;
            case "com.google.android.gsf": return 1;
            case "com.google.android.gms": return 2;
            case "com.android.vending": return 3;
            default: return 9;
        }
    }

    private static String dasar(Item it) {
        return it.pkg + "-" + it.versi.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    // ---------- lifecycle ----------
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("salin", MODE_PRIVATE);
        bersihkanCache(null);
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
        IntentFilter f = new IntentFilter(AKSI);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(penerima, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(penerima, f);

        buatUi();
        muatDaftar();
        masukAnimasi();
        setMode(false);
    }

    @Override protected void onResume() { super.onResume(); resumed = true; }
    @Override protected void onPause() { super.onPause(); resumed = false; }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (pulse != null) pulse.cancel();
        if (isFinishing() && !bekerja) bersihkanCache(null);
        try { unregisterReceiver(penerima); } catch (Exception ignored) { }
    }

    @Override
    protected void onActivityResult(int rq, int rs, Intent d) {
        super.onActivityResult(rq, rs, d);
        if (rq == REQ_ZIP && rs == RESULT_OK && d != null && d.getData() != null) muatZip(d.getData());
    }

    // ---------- UI ----------
    private TextView tab(String t, final boolean zip) {
        TextView v = text(t, 14, C_SUB, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(8), dp(10), dp(8), dp(10));
        v.setOnClickListener(x -> { if (!bekerja && modeZip != zip) setMode(zip); });
        return v;
    }

    private void gayaTab(TextView v, boolean sel) {
        v.setBackground(sel ? shape(Color.WHITE, 20) : null);
        v.setTextColor(sel ? C_P1 : C_SUB);
        v.setElevation(sel ? dp(2) : 0);
    }

    private void buatUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);

        // Header gradien
        LinearLayout hd = new LinearLayout(this);
        header = hd;
        hd.setOrientation(LinearLayout.VERTICAL);
        hd.setPadding(dp(22), dp(24), dp(22), dp(24));
        GradientDrawable hg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{C_P1, C_P2});
        float r = dp(28);
        hg.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        hd.setBackground(hg);
        hd.setElevation(dp(6));
        hd.addView(text("Salin & Pasang GMS", 26, Color.WHITE, true));
        TextView sub = text("Salin APK Google Play Services ke ZIP, lalu pasang semuanya di HP lain", 13, 0xCCFFFFFF, false);
        sub.setPadding(0, dp(4), 0, dp(14));
        hd.addView(sub);
        chip = text("", 13, Color.WHITE, true);
        chip.setPadding(dp(14), dp(7), dp(14), dp(7));
        chip.setBackground(shape(0x33FFFFFF, 20));
        hd.addView(chip, new LinearLayout.LayoutParams(-2, -2));
        root.addView(hd, new LinearLayout.LayoutParams(-1, -2));

        // Tab mode
        LinearLayout tabs = new LinearLayout(this);
        tabs.setBackground(shape(C_OFF, 24));
        tabs.setPadding(dp(4), dp(4), dp(4), dp(4));
        tabSalin = tab("Salin ke ZIP", false);
        tabPasang = tab("Pasang dari ZIP", true);
        tabs.addView(tabSalin, new LinearLayout.LayoutParams(0, -2, 1f));
        tabs.addView(tabPasang, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.setMargins(dp(18), dp(16), dp(18), 0);
        root.addView(tabs, tlp);

        // Baris pilihan cepat
        LinearLayout baris = new LinearLayout(this);
        baris.setPadding(dp(14), dp(12), dp(14), dp(6));
        TextView p1 = pill("Inti GMS", this::pilihInti);
        TextView p2 = pill("Semua", () -> pilihSemua(true));
        TextView p3 = pill("Kosongkan", () -> pilihSemua(false));
        for (TextView p : new TextView[]{p1, p2, p3}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins(dp(4), 0, dp(4), 0);
            baris.addView(p, lp);
        }
        root.addView(baris, new LinearLayout.LayoutParams(-1, -2));

        // Baris khusus mode Pasang dari ZIP
        baris2 = new LinearLayout(this);
        baris2.setPadding(dp(14), 0, dp(14), dp(6));
        TextView q1 = pill("Pilih ZIP", this::pilihZip);
        TextView q2 = pill("Unduh otomatis", this::unduhOtomatis);
        TextView q3 = pill("Sumber", () -> dialogSumber(null));
        for (TextView q : new TextView[]{q1, q2, q3}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins(dp(4), 0, dp(4), 0);
            baris2.addView(q, lp);
        }
        baris2.setVisibility(View.GONE);
        root.addView(baris2, new LinearLayout.LayoutParams(-1, -2));

        // Daftar + keadaan kosong
        FrameLayout frame = new FrameLayout(this);
        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setClipToPadding(false);
        listView.setPadding(0, dp(4), 0, dp(16));
        listView.setVerticalScrollBarEnabled(false);
        listView.setSelector(android.R.color.transparent);
        listView.setOnItemClickListener((p, v, pos, id) -> {
            if (bekerja) return;
            Item it = items.get(pos);
            if (!it.bisa) {
                Toast.makeText(this, it.note, Toast.LENGTH_SHORT).show();
                return;
            }
            it.pilih = !it.pilih;
            final Holder h = (Holder) v.getTag();
            terapkanCek(h, it, true);
            h.card.animate().cancel();
            h.card.animate().scaleX(0.97f).scaleY(0.97f).setDuration(80).withEndAction(() ->
                    h.card.animate().scaleX(1f).scaleY(1f).setDuration(140)
                            .setInterpolator(new OvershootInterpolator()).start()).start();
            updateCounter();
            perbaruiTombol();
        });
        frame.addView(listView, new FrameLayout.LayoutParams(-1, -1));
        kosong = text("", 14, C_SUB, false);
        kosong.setGravity(Gravity.CENTER);
        kosong.setPadding(dp(36), dp(36), dp(36), dp(36));
        kosong.setVisibility(View.GONE);
        frame.addView(kosong, new FrameLayout.LayoutParams(-1, -1));
        root.addView(frame, new LinearLayout.LayoutParams(-1, 0, 1f));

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

        status = text("", 13, C_SUB, false);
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
        resPath.setTextIsSelectable(true); // tekan lama untuk menyalin log
        rcol.addView(resTitle);
        rcol.addView(resPath);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2, 1f);
        clp.leftMargin = dp(12);
        rrow.addView(rcol, clp);
        rb.addView(rrow);
        LinearLayout rbtn = new LinearLayout(this);
        rbtn.setPadding(0, dp(12), 0, dp(12));
        btnShare = pill("Bagikan ZIP", this::bagikan);
        btnOpen = pill("Buka Download", this::aksiBuka);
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
        btnSalin.setOnClickListener(v -> aksiUtama());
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

    private void terapkanCek(Holder h, Item it, boolean anim) {
        boolean on = it.pilih;
        GradientDrawable g = shape(Color.WHITE, 16);
        g.setStroke(dp(2), on ? C_P1 : 0x00000000);
        h.card.setBackground(g);
        h.card.setAlpha(it.bisa ? 1f : 0.55f);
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
            StringBuilder m = new StringBuilder("v" + it.versi);
            if (it.size > 0) m.append("  •  ").append(fmt(it.size));
            if (it.apk > 1) m.append("  •  ").append(it.apk).append(" APK");
            if (!it.note.isEmpty()) m.append("  •  ").append(it.note);
            h.meta.setText(m.toString());
            h.meta.setTextColor(it.bisa ? C_P1 : C_ERR);
            terapkanCek(h, it, false);

            cv.animate().cancel();
            if (pos > lastAnim) {
                lastAnim = pos;
                cv.setAlpha(0f);
                cv.setTranslationY(dp(46));
                cv.animate().alpha(1f).translationY(0)
                        .setStartDelay(Math.min(pos, 8) * 60L + 200)
                        .setDuration(380).setInterpolator(new DecelerateInterpolator()).start();
            } else {
                cv.setAlpha(1f);
                cv.setTranslationY(0);
            }
            return cv;
        }
    }

    // ---------- mode ----------
    private void setMode(boolean zip) {
        modeZip = zip;
        gayaTab(tabSalin, !zip);
        gayaTab(tabPasang, zip);
        items = zip ? zipItems : localItems;
        adapter.lastAnim = -1;
        adapter.notifyDataSetChanged();
        listView.setSelection(0);
        baris2.setVisibility(zip ? View.VISIBLE : View.GONE);
        resultBox.setVisibility(View.GONE);
        pb.setVisibility(View.GONE);
        if (!zip) setStatus("Siap menyalin. Hasil disimpan di folder Download.", false);
        else if (zipUri == null) setStatus("Pilih file ZIP hasil salinan dari HP lain.", false);
        else setStatus(zipStatus, zipStatus.contains("Peringatan"));
        perbaruiKosong();
        updateCounter();
        perbaruiTombol();
    }

    private void setStatus(String s, boolean peringatan) {
        status.setText(s);
        status.setTextColor(peringatan ? C_ERR : C_SUB);
    }

    private void perbaruiKosong() {
        if (items.isEmpty()) {
            kosong.setText(modeZip
                    ? "Belum ada file ZIP dimuat.\nKetuk PILIH FILE ZIP, atau Unduh otomatis untuk mencari paket yang cocok dengan CPU dan Android HP ini."
                    : "Tidak ada aplikasi Google/GMS yang terpasang di HP ini.\nPindah ke tab Pasang dari ZIP untuk memasang dari file ZIP.");
            kosong.setVisibility(View.VISIBLE);
        } else {
            kosong.setVisibility(View.GONE);
        }
    }

    private int jumlahPilih() {
        int n = 0;
        for (Item it : items) if (it.pilih) n++;
        return n;
    }

    private void perbaruiTombol() {
        if (bekerja) return;
        String t;
        if (!modeZip) t = "SALIN & BUAT ZIP";
        else if (zipUri == null) t = "PILIH FILE ZIP";
        else {
            int n = jumlahPilih();
            t = n > 0 ? "PASANG " + n + " APLIKASI" : "PASANG";
        }
        btnSalin.setText(t);
    }

    private void aksiUtama() {
        if (bekerja) {
            if (!batal) {
                batal = true;
                setStatus("Membatalkan…", false);
            }
            return;
        }
        if (!modeZip) mulaiSalin();
        else if (zipUri == null) pilihZip();
        else mulaiPasang();
    }

    // ---------- data lokal ----------
    private void muatDaftar() {
        PackageManager pm = getPackageManager();
        for (PackageInfo pi : pm.getInstalledPackages(0)) {
            String p = pi.packageName;
            if (!(p.startsWith("com.google.") || p.equals("com.android.vending"))) continue;
            Item it = new Item();
            it.pkg = p;
            it.info = pi;
            it.versi = pi.versionName == null ? String.valueOf(kode(pi)) : pi.versionName;
            ApplicationInfo ai = pi.applicationInfo;
            try { it.label = String.valueOf(ai.loadLabel(pm)); } catch (Exception e) { it.label = p; }
            try { it.icon = ai.loadIcon(pm); } catch (Exception e) { it.icon = pm.getDefaultActivityIcon(); }
            List<File> fl = daftarApk(ai);
            it.apk = fl.size();
            for (File f : fl) it.size += f.length();
            it.prefix = it.apk == 1 ? dasar(it) + ".apk" : dasar(it);
            localItems.add(it);
        }
        Collections.sort(localItems, (a, c) -> a.label.compareToIgnoreCase(c.label));
        adapter = new Adapter();
        listView.setAdapter(adapter);
        for (Item it : localItems) it.pilih = INTI.contains(it.pkg);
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
        for (Item it : items) it.pilih = it.bisa && INTI.contains(it.pkg);
        adapter.notifyDataSetChanged();
        updateCounter();
        perbaruiTombol();
    }

    private void pilihSemua(boolean ya) {
        for (Item it : items) it.pilih = ya && it.bisa;
        adapter.notifyDataSetChanged();
        updateCounter();
        perbaruiTombol();
    }

    private void updateCounter() {
        if (modeZip && zipUri == null) {
            chip.setText("Belum ada ZIP dipilih");
        } else {
            int n = 0;
            long bytes = 0;
            for (Item it : items) if (it.pilih) { n++; bytes += it.size; }
            chip.setText(n + " dari " + items.size() + " dipilih" + (bytes > 0 ? "  •  " + fmt(bytes) : ""));
        }
        chip.animate().cancel();
        chip.setScaleX(1.1f);
        chip.setScaleY(1.1f);
        chip.animate().scaleX(1f).scaleY(1f).setDuration(220)
                .setInterpolator(new OvershootInterpolator()).start();
    }

    // ---------- kerja umum ----------
    private void mulaiKerja(String teks) {
        bekerja = true;
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        pulse.cancel();
        btnSalin.setScaleX(1f);
        btnSalin.setScaleY(1f);
        batal = false;
        btnSalin.setText("BATALKAN");
        btnSalin.setAlpha(1f);
        setStatus(teks, false);
        resultBox.setVisibility(View.GONE);
        pb.setProgress(0);
        pb.setAlpha(0f);
        pb.setVisibility(View.VISIBLE);
        pb.animate().alpha(1f).setDuration(250).start();
        shareUri = null;
    }

    private void akhiriKerja() {
        bekerja = false;
        batal = false;
        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        btnSalin.setAlpha(1f);
        perbaruiTombol();
        pulse.start();
    }

    private void animasiProgress(final int p) {
        runOnUiThread(() -> {
            ObjectAnimator a = ObjectAnimator.ofInt(pb, "progress", pb.getProgress(), p);
            a.setDuration(160);
            a.start();
        });
    }

    private void tampil(final String s) {
        runOnUiThread(() -> setStatus(s, false));
    }

    private void selesaiUi(boolean ok, String judul, String detail, boolean tbShare, boolean tbBuka, String teksBuka) {
        akhiriKerja();
        status.setText("");
        if (ok) {
            ObjectAnimator.ofInt(pb, "progress", pb.getProgress(), 1000).setDuration(250).start();
            badge.setText("✓");
            badge.setBackground(shape(C_OK, 22));
        } else {
            pb.setVisibility(View.GONE);
            badge.setText("!");
            badge.setBackground(shape(C_ERR, 22));
        }
        resTitle.setText(judul);
        resPath.setText(detail);
        btnShare.setVisibility(tbShare ? View.VISIBLE : View.GONE);
        btnOpen.setText(teksBuka);
        btnOpen.setVisibility(tbBuka ? View.VISIBLE : View.GONE);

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

    private void aksiBuka() {
        if (modeZip) {
            Intent i = getPackageManager().getLaunchIntentForPackage("com.android.vending");
            if (i != null) startActivity(i);
            else Toast.makeText(this, "Play Store belum terpasang", Toast.LENGTH_SHORT).show();
        } else {
            try {
                startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
            } catch (Exception e) {
                Toast.makeText(this, "Buka folder Download lewat aplikasi File", Toast.LENGTH_SHORT).show();
            }
        }
    }

    // ---------- SALIN KE ZIP ----------
    private void mulaiSalin() {
        final List<Item> pilihan = new ArrayList<>();
        for (Item it : items) if (it.pilih) pilihan.add(it);
        if (pilihan.isEmpty()) {
            goyang();
            Toast.makeText(this, "Pilih minimal satu aplikasi", Toast.LENGTH_SHORT).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT < 29
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
            Toast.makeText(this, "Izinkan akses penyimpanan, lalu ketuk SALIN lagi", Toast.LENGTH_LONG).show();
            return;
        }
        mulaiKerja("Menyalin…");
        new Thread(() -> {
            String hasil;
            boolean ok = true, dibatal = false;
            try {
                hasil = buatZip(pilihan);
            } catch (Dibatalkan d) {
                ok = false;
                dibatal = true;
                hasil = "Penyalinan dihentikan. File ZIP yang belum selesai sudah dihapus.";
            } catch (Exception e) {
                ok = false;
                hasil = "Gagal: " + (e.getMessage() == null ? e.toString() : e.getMessage())
                        + "\nFile ZIP yang belum selesai sudah dihapus.";
            }
            final String pesan = hasil;
            final boolean sukses = ok, dihentikan = dibatal;
            runOnUiThread(() -> selesaiUi(sukses,
                    sukses ? "Selesai! " + pilihan.size() + " aplikasi disalin"
                            : (dihentikan ? "Dibatalkan" : "Terjadi kesalahan"),
                    pesan, sukses && shareUri != null, sukses, "Buka Download"));
        }).start();
    }

    private void goyang() {
        ObjectAnimator.ofFloat(btnSalin, View.TRANSLATION_X, 0, -dp(12), dp(12), -dp(8), dp(8), 0)
                .setDuration(400).start();
    }

    private String buatZip(List<Item> pilihan) throws Exception {
        // urutan: GSF, GMS, Play Store dulu agar pemasangan berurutan benar
        List<Item> urut = new ArrayList<>(pilihan);
        Collections.sort(urut, (a, c) -> {
            int d = prio(a.pkg) - prio(c.pkg);
            return d != 0 ? d : a.label.compareToIgnoreCase(c.label);
        });

        String nama = "GMS_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".zip";
        String lokasi = "Download/" + nama;
        OutputStream out;
        Uri uri = null;
        File berkas = null;

        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Downloads.DISPLAY_NAME, nama);
            cv.put(MediaStore.Downloads.MIME_TYPE, "application/zip");
            cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            cv.put(MediaStore.Downloads.IS_PENDING, 1); // tersembunyi sampai selesai
            uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) throw new Exception("tidak bisa membuat file di Download");
            out = getContentResolver().openOutputStream(uri);
            if (out == null) {
                getContentResolver().delete(uri, null, null);
                throw new Exception("tidak bisa menulis ke folder Download");
            }
        } else {
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            dir.mkdirs();
            berkas = new File(dir, nama);
            out = new FileOutputStream(berkas);
        }

        long total = 0;
        for (Item it : urut) total += it.size;
        if (total < 1) total = 1;
        long selesai = 0;
        int lastP = -1;

        // daftar.txt (dibaca saat memasang) harus jadi entri PERTAMA
        StringBuilder d = new StringBuilder("SALINGMS1\n");
        StringBuilder abi = new StringBuilder();
        for (String a : Build.SUPPORTED_ABIS) {
            if (abi.length() > 0) abi.append(',');
            abi.append(a);
        }
        d.append("META|").append(abi).append('|').append(Build.VERSION.SDK_INT).append('\n');
        for (Item it : urut) {
            d.append(it.prefix).append('|')
                    .append(it.pkg).append('|')
                    .append(it.label.replace('|', '/').replace('\n', ' ')).append('|')
                    .append(it.versi.replace('|', '/')).append('|')
                    .append(kode(it.info)).append('|')
                    .append(it.apk).append('|')
                    .append(it.size).append('|')
                    .append(minSdkOf(it.info.applicationInfo)).append('\n');
        }

        StringBuilder info = new StringBuilder();
        info.append("Perangkat: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        info.append("Android: ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n");
        info.append("ABI: ").append(abi).append("\n\n");

        boolean selesaiOk = false;
        try {
            int no = 0;
            try (ZipOutputStream zip = new ZipOutputStream(out)) {
                zip.setLevel(1); // APK sudah terkompres
                zip.putNextEntry(new ZipEntry("daftar.txt"));
                zip.write(d.toString().getBytes("UTF-8"));
                zip.closeEntry();

                for (Item it : urut) {
                    if (batal) throw new Dibatalkan();
                    no++;
                    tampil("Menyalin " + no + " dari " + urut.size() + ": " + it.label);
                    List<File> files = daftarApk(it.info.applicationInfo);
                    for (int i = 0; i < files.size(); i++) {
                        File f = files.get(i);
                        String entri = files.size() == 1 ? it.prefix
                                : it.prefix + "/" + (i == 0 ? "base.apk" : f.getName());
                        zip.putNextEntry(new ZipEntry(entri));
                        try (InputStream in = new FileInputStream(f)) {
                            byte[] buf = new byte[65536];
                            int n;
                            while ((n = in.read(buf)) > 0) {
                                if (batal) throw new Dibatalkan();
                                zip.write(buf, 0, n);
                                selesai += n;
                                int p = (int) (selesai * 1000L / total);
                                if (p != lastP) { lastP = p; animasiProgress(p); }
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
            selesaiOk = true;
        } finally {
            if (!selesaiOk) {
                // gagal atau dibatalkan: buang ZIP yang belum utuh
                try { out.close(); } catch (Exception ignored) { }
                if (uri != null) {
                    try { getContentResolver().delete(uri, null, null); } catch (Exception ignored) { }
                }
                if (berkas != null) berkas.delete();
            }
        }
        if (uri != null) {
            ContentValues sel = new ContentValues();
            sel.put(MediaStore.Downloads.IS_PENDING, 0);
            getContentResolver().update(uri, sel, null, null);
            shareUri = uri;
        }
        return lokasi;
    }

    // ---------- PASANG DARI ZIP ----------
    private void pilihZip() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/zip", "application/x-zip-compressed", "application/octet-stream"});
        startActivityForResult(i, REQ_ZIP);
    }

    private String bacaZip(Uri uri, List<Item> hasil) throws Exception {
        byte[] daftar = null;
        try (ZipInputStream z = new ZipInputStream(
                new BufferedInputStream(getContentResolver().openInputStream(uri), 65536))) {
            ZipEntry e = z.getNextEntry();
            if (e != null && "daftar.txt".equals(e.getName())) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = z.read(b)) > 0) bo.write(b, 0, n);
                daftar = bo.toByteArray();
            }
        }
        return daftar != null
                ? parseDaftar(new String(daftar, "UTF-8"), hasil)
                : scanZip(uri, hasil);
    }

    private void muatZip(final Uri uri) {
        mulaiKerja("Membaca ZIP…");
        pb.setVisibility(View.GONE);
        new Thread(() -> {
            final List<Item> hasil = new ArrayList<>();
            String peringatan = "";
            String err = null;
            try {
                peringatan = bacaZip(uri, hasil);
                if (!hasil.isEmpty()) {
                    tampil("Memeriksa tanda tangan…");
                    int buruk = verifikasi(uri, hasil, false);
                    if (buruk > 0) {
                        peringatan += (peringatan.isEmpty() ? "" : "\n") + "Peringatan: " + buruk
                                + " aplikasi tidak bertanda tangan Google, tidak dipilih otomatis.";
                    }
                }
            } catch (Exception ex) {
                err = ex.getMessage() == null ? ex.toString() : ex.getMessage();
            }
            final String fe = err, fp = peringatan;
            runOnUiThread(() -> {
                akhiriKerja();
                if (fe != null) { setStatus("Gagal membaca ZIP: " + fe, true); return; }
                if (hasil.isEmpty()) { setStatus("Tidak ada file APK di dalam ZIP ini.", true); return; }
                zipUri = uri;
                zipItems.clear();
                zipItems.addAll(hasil);
                zipStatus = "ZIP dimuat: " + hasil.size() + " aplikasi." + (fp.isEmpty() ? "" : "\n" + fp);
                bersihkanCache(berkasDariUri(uri));
                setMode(true);
            });
        }).start();
    }

    private void tandai(Item it) {
        PackageManager pm = getPackageManager();
        try {
            PackageInfo ip = pm.getPackageInfo(it.pkg, 0);
            boolean sama = it.versiKode > 0 ? kode(ip) >= it.versiKode
                    : (ip.versionName != null && ip.versionName.equals(it.versi));
            if (sama) {
                it.note = "Sudah terpasang";
                it.pilih = false;
            } else {
                it.note = "Akan diperbarui (sekarang v" + ip.versionName + ")";
                it.pilih = true;
            }
            try { it.icon = pm.getApplicationIcon(it.pkg); } catch (Exception e) { it.icon = pm.getDefaultActivityIcon(); }
        } catch (PackageManager.NameNotFoundException e) {
            it.note = "Baru";
            it.pilih = true;
            it.icon = pm.getDefaultActivityIcon();
        }
        if (it.minSdk > Build.VERSION.SDK_INT) {
            it.note = "Butuh Android API " + it.minSdk + " (HP ini API " + Build.VERSION.SDK_INT + ")";
            it.pilih = false;
            it.bisa = false;
        }
    }

    private String parseDaftar(String txt, List<Item> out) {
        String warn = "";
        for (String ln : txt.split("\n")) {
            ln = ln.trim();
            if (ln.isEmpty() || ln.equals("SALINGMS1")) continue;
            if (ln.startsWith("META|")) {
                String[] m = ln.split("\\|", -1);
                if (m.length >= 2) {
                    String first = m[1].split(",")[0];
                    boolean cocok = first.isEmpty();
                    for (String a : Build.SUPPORTED_ABIS) if (a.equals(first)) cocok = true;
                    if (!cocok) {
                        warn = "Peringatan: ZIP berasal dari HP ber-ABI " + first + ", HP ini mendukung "
                                + Arrays.toString(Build.SUPPORTED_ABIS)
                                + ". Aplikasi dengan kode native bisa gagal dipasang atau tidak jalan. Ketuk Unduh otomatis untuk mencari paket yang cocok.";
                    }
                }
                continue;
            }
            String[] f = ln.split("\\|", -1);
            if (f.length < 8) continue;
            Item it = new Item();
            it.prefix = f[0];
            it.pkg = f[1];
            it.label = f[2];
            it.versi = f[3];
            try { it.versiKode = Long.parseLong(f[4]); } catch (Exception ignored) { }
            try { it.apk = Integer.parseInt(f[5]); } catch (Exception ignored) { }
            try { it.size = Long.parseLong(f[6]); } catch (Exception ignored) { }
            try { it.minSdk = Integer.parseInt(f[7]); } catch (Exception ignored) { }
            tandai(it);
            out.add(it);
        }
        return warn;
    }

    private String scanZip(Uri uri, List<Item> out) throws Exception {
        Map<String, Item> m = new LinkedHashMap<>();
        try (ZipInputStream z = new ZipInputStream(
                new BufferedInputStream(getContentResolver().openInputStream(uri), 65536))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                String nm = e.getName();
                if (e.isDirectory() || !adalahApk(nm)) continue;
                String key = grup(nm);
                Item it = m.get(key);
                if (it == null) {
                    it = new Item();
                    it.prefix = key;
                    String base = key.endsWith(".apk") ? key.substring(0, key.length() - 4) : key;
                    int d = base.indexOf('-');
                    it.pkg = d > 0 ? base.substring(0, d) : base;
                    it.label = it.pkg;
                    it.versi = d > 0 ? base.substring(d + 1) : "?";
                    m.put(key, it);
                }
                it.apk++;
            }
        }
        for (Item it : m.values()) {
            tandai(it);
            out.add(it);
        }
        return "ZIP ini tidak punya daftar.txt (bukan buatan aplikasi ini), jadi dibaca dari nama file.";
    }

    // ---------- UNDUH OTOMATIS ----------
    private static final String SHA1_GOOGLE = "38918a453d07199354f8b19af05ec6562ced5788";

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format(Locale.US, "%02x", x));
        return sb.toString();
    }

    private void dialogSumber(final Runnable lanjut) {
        final EditText et = new EditText(this);
        et.setHint("https://…/katalog.json");
        et.setSingleLine(true);
        et.setText(prefs.getString("katalog", ""));
        FrameLayout fl = new FrameLayout(this);
        fl.setPadding(dp(20), dp(8), dp(20), 0);
        fl.addView(et, new FrameLayout.LayoutParams(-1, -2));
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Sumber katalog paket")
                .setMessage("Alamat katalog.json (wajib https) yang berisi daftar paket GMS per CPU dan versi Android.")
                .setView(fl)
                .setPositiveButton("Simpan", null)
                .setNegativeButton("Batal", null)
                .create();
        // tombol Simpan ditangani sendiri agar dialog tidak menutup saat alamat salah
        dlg.setOnShowListener(x -> dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String u = et.getText().toString().trim();
            if (!u.startsWith("https://")) {
                et.setError("Harus diawali https://");
                return;
            }
            prefs.edit().putString("katalog", u).apply();
            dlg.dismiss();
            if (lanjut != null) lanjut.run();
        }));
        dlg.show();
    }

    private void unduhOtomatis() {
        if (bekerja) return;
        final String url = prefs.getString("katalog", "");
        if (!url.startsWith("https://")) {
            dialogSumber(this::unduhOtomatis);
            return;
        }
        mulaiKerja("Mencari paket…");
        new Thread(() -> kerjakanUnduh(url)).start();
    }

    private String ambilTeks(String u) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "SalinGMS/1.4");
        try {
            if (c.getResponseCode() != 200) throw new Exception("katalog HTTP " + c.getResponseCode());
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) > 0) {
                    bo.write(b, 0, n);
                    if (bo.size() > 1048576) throw new Exception("katalog terlalu besar");
                }
                return bo.toString("UTF-8");
            }
        } finally {
            c.disconnect();
        }
    }

    private void unduhKe(String u, File out, MessageDigest md, long ukuran) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "SalinGMS/1.4");
        try {
            if (c.getResponseCode() != 200) throw new Exception("unduhan gagal: HTTP " + c.getResponseCode());
            long tot = ukuran > 0 ? ukuran : c.getContentLength();
            long dapat = 0;
            int lastP = -1;
            try (InputStream in = new BufferedInputStream(c.getInputStream(), 65536);
                 OutputStream os = new FileOutputStream(out)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (batal) throw new Dibatalkan();
                    os.write(buf, 0, n);
                    md.update(buf, 0, n);
                    dapat += n;
                    if (tot > 0) {
                        int p = (int) (dapat * 1000L / tot);
                        if (p > 1000) p = 1000;
                        if (p != lastP) { lastP = p; animasiProgress(p); }
                    }
                }
            }
        } finally {
            c.disconnect();
        }
    }

    private void tampilkanGagal(Exception ex) {
        final boolean dibatal = ex instanceof Dibatalkan;
        final String m = ex.getMessage() == null ? ex.toString() : ex.getMessage();
        runOnUiThread(() -> {
            akhiriKerja();
            pb.setVisibility(View.GONE);
            setStatus(dibatal ? "Dibatalkan." : "Gagal: " + m, !dibatal);
        });
    }

    // baca katalog, saring paket yang cocok dengan CPU dan Android HP ini
    private void kerjakanUnduh(String urlKatalog) {
        try {
            tampil("Membaca katalog…");
            JSONArray arr = new JSONObject(ambilTeks(urlKatalog)).getJSONArray("paket");
            final List<String> abis = Arrays.asList(Build.SUPPORTED_ABIS);
            final List<JSONObject> cocok = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject p = arr.getJSONObject(i);
                if (abis.indexOf(p.optString("abi")) < 0 || p.optInt("minSdk", 0) > Build.VERSION.SDK_INT) continue;
                cocok.add(p);
            }
            if (cocok.isEmpty()) {
                throw new Exception("tidak ada paket di katalog yang cocok dengan HP ini (CPU "
                        + abis + ", Android API " + Build.VERSION.SDK_INT
                        + "). Buat paket dari HP dengan CPU yang sama lewat tab Salin ke ZIP, lalu tambahkan ke katalog.");
            }
            // terbaik dulu: CPU paling diutamakan HP ini, lalu versi GMS tertinggi
            Collections.sort(cocok, (a, c) -> {
                int d = abis.indexOf(a.optString("abi")) - abis.indexOf(c.optString("abi"));
                if (d != 0) return d;
                return Long.compare(c.optLong("gmsKode", 0), a.optLong("gmsKode", 0));
            });
            if (batal) throw new Dibatalkan();
            if (cocok.size() == 1) {
                unduhPaket(cocok.get(0));
                return;
            }
            final String[] nama = new String[cocok.size()];
            for (int i = 0; i < nama.length; i++) {
                nama[i] = cocok.get(i).optString("nama", "Paket " + (i + 1)) + (i == 0 ? "  (disarankan)" : "");
            }
            runOnUiThread(() -> new AlertDialog.Builder(this)
                    .setTitle("Pilih paket (" + cocok.size() + " cocok)")
                    .setItems(nama, (dlg, which) -> new Thread(() -> unduhPaket(cocok.get(which))).start())
                    .setOnCancelListener(dlg -> {
                        akhiriKerja();
                        pb.setVisibility(View.GONE);
                        setStatus("Dibatalkan.", false);
                    })
                    .show());
        } catch (Exception ex) {
            tampilkanGagal(ex);
        }
    }

    private void unduhPaket(JSONObject p) {
        try {
            final String nama = p.optString("nama", "paket GMS");
            String purl = p.getString("url");
            String sha = p.getString("sha256").trim().toLowerCase(Locale.US);
            long ukuran = p.optLong("ukuran", 0);
            if (!purl.startsWith("https://")) throw new Exception("alamat paket harus https");
            if (!sha.matches("[0-9a-f]{64}")) throw new Exception("katalog tidak punya sha256 yang valid");

            File dir = dirKerja(ukuran > 0 ? ukuran + 50L * 1024 * 1024 : 0);
            if (dir == null) throw new Exception("ruang penyimpanan kurang untuk mengunduh " + fmt(ukuran));
            String dasarNama = "paket_gms_" + System.currentTimeMillis();
            File tmp = new File(dir, dasarNama + ".zip.tmp");
            File out = new File(dir, dasarNama + ".zip");

            tampil("Mengunduh " + nama + (ukuran > 0 ? " (" + fmt(ukuran) + ")" : "") + "…");
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            unduhKe(purl, tmp, md, ukuran);
            if (!hex(md.digest()).equals(sha)) throw new Exception("checksum tidak cocok, file dibuang");
            if (!tmp.renameTo(out)) throw new Exception("gagal menyimpan file unduhan");

            tampil("Memeriksa isi dan tanda tangan…");
            final Uri u = Uri.fromFile(out);
            final List<Item> hasil = new ArrayList<>();
            String warn = bacaZip(u, hasil);
            verifikasi(u, hasil, true);
            int bukanGoogle = 0;
            for (Item it : hasil) if (it.note.startsWith("Tanda tangan")) bukanGoogle++;
            final String status = "Paket diunduh: " + nama + " (" + hasil.size()
                    + " aplikasi, checksum cocok)."
                    + (bukanGoogle > 0 ? "\nPeringatan: " + bukanGoogle
                            + " aplikasi tidak bertanda tangan Google (paket inti diblokir, lainnya tidak dipilih otomatis)." : "")
                    + (warn.isEmpty() ? "" : "\n" + warn);
            runOnUiThread(() -> {
                akhiriKerja();
                zipUri = u;
                zipItems.clear();
                zipItems.addAll(hasil);
                zipStatus = status;
                bersihkanCache(berkasDariUri(u)); // buang unduhan lama
                setMode(true);
            });
        } catch (Exception ex) {
            bersihkanCache(berkasDariUri(zipUri)); // buang unduhan yang gagal, simpan ZIP yang sedang dimuat
            tampilkanGagal(ex);
        }
    }

    // Periksa tanda tangan Google untuk Play Services dan Play Store di ZIP (cukup APK utama).
    // blokir = true (ZIP unduhan): paket inti (GSF, GMS, Play Store) yang bukan Google ditolak,
    //   paket lain hanya ditandai dan tidak dipilih otomatis.
    // blokir = false (ZIP milik sendiri): semua hanya diberi peringatan dan tidak dipilih otomatis.
    // Mengembalikan jumlah aplikasi yang tanda tangannya bukan Google.
    private int verifikasi(Uri uri, List<Item> hasil, boolean blokir) throws Exception {
        Map<String, Item> m = new HashMap<>();
        for (Item it : hasil) m.put(it.prefix, it);
        Set<String> sudah = new HashSet<>();
        File tmp = new File(getCacheDir(), "cek.apk");
        int buruk = 0;
        try (ZipInputStream z = new ZipInputStream(
                new BufferedInputStream(getContentResolver().openInputStream(uri), 65536))) {
            ZipEntry e;
            byte[] buf = new byte[65536];
            while ((e = z.getNextEntry()) != null) {
                if (batal) throw new Dibatalkan();
                String nm = e.getName();
                if (e.isDirectory() || !adalahApk(nm)) continue;
                String key = grup(nm);
                Item it = m.get(key);
                // aplikasi yang sudah ditolak (Android terlalu lama) tidak perlu diperiksa
                if (it == null || !it.bisa || sudah.contains(key)) continue;
                // hanya Play Services dan Play Store yang kunci Google-nya pasti diketahui;
                // aplikasi lain memakai kunci berbeda, jadi tidak diperiksa (tidak ditandai palsu)
                if (!it.pkg.equals("com.google.android.gms") && !it.pkg.equals("com.android.vending")) continue;
                sudah.add(key);
                try (OutputStream os = new FileOutputStream(tmp)) {
                    int n;
                    while ((n = z.read(buf)) > 0) os.write(buf, 0, n);
                }
                boolean sah = apkGoogle(tmp, it.pkg);
                tmp.delete();
                if (!sah) {
                    buruk++;
                    it.pilih = false;
                    if (blokir && prio(it.pkg) < 9) {
                        it.bisa = false;
                        it.note = "Tanda tangan bukan Google - diblokir";
                    } else {
                        it.note = "Tanda tangan bukan Google - periksa dulu";
                    }
                }
            }
        } finally {
            tmp.delete();
        }
        return buruk;
    }

    @SuppressWarnings("deprecation")
    private boolean apkGoogle(File apk, String pkg) {
        try {
            int flag = Build.VERSION.SDK_INT >= 28
                    ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
            PackageInfo pi = getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), flag);
            if (pi == null || !pkg.equals(pi.packageName)) return false;
            List<Signature> sg = new ArrayList<>();
            if (Build.VERSION.SDK_INT >= 28) {
                if (pi.signingInfo == null) return false;
                Signature[] a = pi.signingInfo.getApkContentsSigners();
                if (a != null) sg.addAll(Arrays.asList(a));
                Signature[] h = pi.signingInfo.getSigningCertificateHistory();
                if (h != null) sg.addAll(Arrays.asList(h));
            } else if (pi.signatures != null) {
                sg.addAll(Arrays.asList(pi.signatures));
            }
            for (Signature sig : sg) {
                if (SHA1_GOOGLE.equals(hex(MessageDigest.getInstance("SHA-1").digest(sig.toByteArray())))) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    private void mulaiPasang() {
        final Set<String> kunci = new HashSet<>();
        final Map<String, Item> peta = new LinkedHashMap<>();
        for (Item it : zipItems) {
            peta.put(it.prefix, it);
            if (it.pilih && it.bisa) kunci.add(it.prefix);
        }
        if (kunci.isEmpty()) {
            goyang();
            Toast.makeText(this, "Pilih minimal satu aplikasi", Toast.LENGTH_SHORT).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(this, "Izinkan aplikasi ini memasang aplikasi, lalu kembali dan ketuk PASANG lagi",
                    Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        mulaiKerja("Memasang…");
        final int total = kunci.size();
        new Thread(() -> pasangDariZip(kunci, peta, total)).start();
    }

    // perbarui label Baru / Sudah terpasang setelah proses pemasangan
    private void segarkanZip() {
        for (Item it : zipItems) {
            if (it.note.startsWith("Tanda tangan")) continue;
            it.bisa = true;
            it.note = "";
            tandai(it);
        }
        adapter.notifyDataSetChanged();
        updateCounter();
    }

    private static String arti(int st, String msg) {
        switch (st) {
            case PackageInstaller.STATUS_FAILURE_ABORTED: return "dibatalkan";
            case PackageInstaller.STATUS_FAILURE_BLOCKED: return "diblokir sistem/HP";
            case PackageInstaller.STATUS_FAILURE_CONFLICT: return "bentrok (tanda tangan beda atau versi lebih lama dari yang terpasang)";
            case PackageInstaller.STATUS_FAILURE_INCOMPATIBLE: return "tidak cocok dengan HP ini (arsitektur CPU atau versi Android)";
            case PackageInstaller.STATUS_FAILURE_INVALID: return "APK tidak valid atau split tidak lengkap";
            case PackageInstaller.STATUS_FAILURE_STORAGE: return "ruang penyimpanan kurang";
            default: return msg == null ? "gagal (kode " + st + ")" : msg;
        }
    }

    private void pasangDariZip(Set<String> pilihKey, Map<String, Item> peta, int total) {
        int berhasil = 0, gagal = 0, no = 0;
        boolean dibatal = false;
        StringBuilder log = new StringBuilder();
        String fatal = null;
        PackageInstaller pin = getPackageManager().getPackageInstaller();
        byte[] buf = new byte[65536];

        try (ZipInputStream z = new ZipInputStream(
                new BufferedInputStream(getContentResolver().openInputStream(zipUri), 65536))) {
            ZipEntry e = z.getNextEntry();
            while (e != null) {
                if (batal) { dibatal = true; break; }
                String nm = e.getName();
                if (e.isDirectory() || !adalahApk(nm)) { e = z.getNextEntry(); continue; }
                String key = grup(nm);

                if (!pilihKey.contains(key)) {
                    do { e = z.getNextEntry(); } while (anggota(e, key));
                    continue;
                }

                Item it = peta.get(key);
                String label = it != null ? it.label : key;
                no++;
                tampil("Memasang " + no + " dari " + total + ": " + label
                        + "\nKonfirmasi dialog pemasangan yang muncul");

                PackageInstaller.Session s = null;
                boolean maju = false;
                try {
                    PackageInstaller.SessionParams sp =
                            new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                    if (it != null && it.versiKode > 0) sp.setAppPackageName(it.pkg);
                    if (Build.VERSION.SDK_INT >= 31) {
                        // pembaruan dari pemasang yang sama bisa jalan tanpa dialog (bila sistem mengizinkan)
                        sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
                    }
                    int id = pin.createSession(sp);
                    s = pin.openSession(id);
                    int idx = 0;
                    do {
                        OutputStream os = s.openWrite("apk" + (idx++) + ".apk", 0, -1);
                        try {
                            int n;
                            while ((n = z.read(buf)) > 0) os.write(buf, 0, n);
                            s.fsync(os);
                        } finally {
                            os.close();
                        }
                        e = z.getNextEntry();
                    } while (anggota(e, key));
                    maju = true;

                    // tunggu layar kembali aktif agar dialog konfirmasi bisa tampil
                    long t0 = SystemClock.uptimeMillis();
                    while (!resumed && !batal && SystemClock.uptimeMillis() - t0 < 20000) Thread.sleep(200);

                    latch = new CountDownLatch(1);
                    statusAkhir = -999;
                    pesanAkhir = null;
                    PendingIntent pend = PendingIntent.getBroadcast(this, id,
                            new Intent(AKSI).setPackage(getPackageName()),
                            PendingIntent.FLAG_UPDATE_CURRENT
                                    | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
                    s.commit(pend.getIntentSender());
                    s.close();
                    s = null;

                    // tunggu hasil (maks 10 menit), tetap bisa dibatalkan
                    boolean datang = false;
                    long mulai = SystemClock.uptimeMillis();
                    while (!datang && !batal && SystemClock.uptimeMillis() - mulai < 600000L) {
                        datang = latch.await(500, TimeUnit.MILLISECONDS);
                    }
                    if (!datang) {
                        try { pin.abandonSession(id); } catch (Exception ignored) { }
                        if (batal) { dibatal = true; break; }
                    }
                    if (datang && statusAkhir == PackageInstaller.STATUS_SUCCESS) {
                        berhasil++;
                    } else {
                        gagal++;
                        log.append("• ").append(label).append(": ")
                                .append(datang ? arti(statusAkhir, pesanAkhir) : "tidak ada respon").append('\n');
                    }
                } catch (Exception ex) {
                    gagal++;
                    log.append("• ").append(label).append(": ")
                            .append(ex.getMessage() == null ? ex.toString() : ex.getMessage()).append('\n');
                    if (s != null) { try { s.abandon(); } catch (Exception ignored) { } }
                    if (!maju) {
                        try {
                            do { e = z.getNextEntry(); } while (anggota(e, key));
                        } catch (Exception x2) { e = null; }
                    }
                }
                animasiProgress(no * 1000 / total);
            }
        } catch (Exception ex) {
            fatal = ex.getMessage() == null ? ex.toString() : ex.getMessage();
        }

        final boolean ok = fatal == null && !dibatal && gagal == 0 && berhasil > 0;
        final StringBuilder judul = new StringBuilder();
        final StringBuilder detail = new StringBuilder();
        if (fatal != null) {
            judul.append("Terjadi kesalahan");
            detail.append(fatal).append('\n');
        } else if (dibatal) {
            judul.append("Dibatalkan: ").append(berhasil).append(" berhasil");
            if (gagal > 0) judul.append(", ").append(gagal).append(" gagal");
            detail.append("Sisa aplikasi tidak dipasang.\n");
        } else {
            judul.append("Selesai: ").append(berhasil).append(" berhasil");
            if (gagal > 0) judul.append(", ").append(gagal).append(" gagal");
        }
        detail.append(log);
        if (berhasil > 0) detail.append("Buka Play Store setelah semua terpasang. Mulai ulang HP bila perlu.");
        if (gagal > 0) detail.append("\nGagal \"tidak cocok\" biasanya karena CPU atau versi Android HP ini beda dengan HP asal.");
        final boolean bukaTombol = berhasil > 0;
        runOnUiThread(() -> {
            selesaiUi(ok, judul.toString(), detail.toString().trim(), false, bukaTombol, "Buka Play Store");
            segarkanZip();
        });
    }
}
