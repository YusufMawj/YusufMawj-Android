import re, sys
M = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
s = open(M, encoding="utf-8").read()

def rep(old, new, count=1):
    global s
    c = s.count(old)
    if c != count:
        print("PATCHFAIL literal x%d (want %d): %s" % (c, count, old[:70])); sys.exit(1)
    s = s.replace(old, new)

def rer(pat, new, count=1):
    global s
    s, n = re.subn(pat, lambda m: new.replace("@@", m.group(0)), s)
    if n != count:
        print("PATCHFAIL regex x%d (want %d): %s" % (n, count, pat[:70])); sys.exit(1)

# --- folders
rep('cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Download");',
    'cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, relPath(mime));', 3)
rer(r'java\.io\.File dir = Environment\.getExternalStoragePublicDirectory\(Environment\.DIRECTORY_DOWNLOADS\);\s+dir\.mkdirs\(\);',
    'java.io.File dir = legacyDir(mime);', 3)

# --- friendly errors (existing sites)
rep('"FAILED: " + e', '"FAILED: " + friendly(e)', 3)

# --- download(): cancel, partial, verify, cleanup
rep('setActive(filename, "0%", again);', 'cancelled.remove(filename);\n        setActive(filename, "0%", again);')
rer(r'java\.io\.InputStream in = resp\.body\(\)\.byteStream\(\);\s+byte\[\] buf = new byte\[65536\];\s+long got = 0;\s+long lastUi = 0;',
    'partial.put(filename, pending != null ? pending.toString() : file.getAbsolutePath());\n                    @@')
rep('setActive(filename, total > 0 ? (got * 100 / total) + "%" : (got / 1048576) + " MB", null);',
    'if (cancelled.contains(filename)) throw new java.io.IOException("Cancelled");\n                            setActive(filename, total > 0 ? (got * 100 / total) + "%" : (got / 1048576) + " MB", null);')
rep('final long fg = got;',
    'if (got == 0 || (total > 0 && got < total)) throw new java.io.IOException("Incomplete download (" + got + " of " + total + " bytes)");\n                    final long fg = got;')
rep('recordDownload(filename, mime, ref, got);', 'partial.remove(filename);\n                    recordDownload(filename, mime, ref, got);')
rer(r'setActive\(filename, "FAILED: " \+ friendly\(e\), null\);\s+runOnUiThread\(\(\) -> fail\("Download failed: " \+ e\)\);',
    'cleanPartial(filename);\n                if (cancelled.remove(filename)) {\n                    clearActive(filename);\n                    runOnUiThread(() -> fail("Download cancelled: " + filename));\n                } else {\n                    setActive(filename, "FAILED: " + friendly(e), null);\n                    runOnUiThread(() -> fail("Download failed: " + friendly(e)));\n                }')

# --- video/audio flows: cancel support
rep('setActive(name, "starting", () -> downloadVideo());', 'cancelled.remove(name);\n            setActive(name, "starting", () -> downloadVideo());')
rep('setActive(name, "starting", () -> downloadAudio());', 'cancelled.remove(name);\n        setActive(name, "starting", () -> downloadAudio());')
rep('java.io.File tv = null, ta = null, to = null;', 'java.io.File tv = null, ta = null, to = null;\n                CUR.set(name);')
rep('java.io.File ta = null, tm = null;', 'java.io.File ta = null, tm = null;\n            CUR.set(name);')
rep('final String msg = label + (total > 0',
    'String cn = CUR.get();\n                    if (cn != null && cancelled.contains(cn)) throw new java.io.IOException("Cancelled");\n                    final String msg = label + (total > 0')
rep('setActive(name, "FAILED: " + friendly(e), null);',
    'if (cancelled.remove(name)) clearActive(name); else setActive(name, "FAILED: " + friendly(e), null);', 2)

# --- copyToDownloads: remove orphan on failure
rer(r'java\.io\.InputStream in = new java\.io\.FileInputStream\(src\);\s+byte\[\] buf = new byte\[65536\];\s+int n;\s+while \(\(n = in\.read\(buf\)\) > 0\) out\.write\(buf, 0, n\);\s+in\.close\(\);\s+out\.close\(\);',
    'try {\n            @@\n        } catch (java.io.IOException | RuntimeException ex) {\n            try {\n                if (pending != null) getContentResolver().delete(pending, null, null);\n                else if (file != null) file.delete();\n            } catch (Throwable ignored) {\n            }\n            throw ex;\n        }')

# --- active map static, service sync, helpers
rep('private final java.util.LinkedHashMap<String, String> active = new java.util.LinkedHashMap<>();',
    'private static final java.util.LinkedHashMap<String, String> active = new java.util.LinkedHashMap<>();')
rep('''        runOnUiThread(() -> {
            if (mode == 4) showDownloads();
        });''', '''        runOnUiThread(() -> {
            syncService();
            if (mode == 4) showDownloads();
        });''', 2)
rep('''            active.remove(name);
            retries.remove(name);''', '''            active.remove(name);
            retries.remove(name);
            cancelled.remove(name);''')
rep('private final java.util.Map<String, Runnable> retries = new java.util.HashMap<>();', r'''private final java.util.Map<String, Runnable> retries = new java.util.HashMap<>();
    private static final java.util.Set<String> cancelled = java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
    private static final java.util.Map<String, String> partial = new java.util.concurrent.ConcurrentHashMap<>();
    private static final ThreadLocal<String> CUR = new ThreadLocal<>();
    private int dlFilter = 0, dlSort = 0;
    private long lastRecon = 0;

    private static String relFolder(String mime) {
        return mime != null && mime.startsWith("video") ? "Videos" : mime != null && mime.startsWith("audio") ? "Music" : "Other";
    }

    private static String relPath(String mime) {
        return "Download/YusufMawj/" + relFolder(mime);
    }

    private java.io.File legacyDir(String mime) {
        java.io.File d = new java.io.File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "YusufMawj/" + relFolder(mime));
        d.mkdirs();
        return d;
    }

    private static String friendly(Throwable e) {
        String m = String.valueOf(e.getMessage());
        if (m.contains("ENOSPC") || m.toLowerCase(Locale.US).contains("no space")) return "Not enough storage space";
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.SocketTimeoutException
                || e instanceof java.net.ConnectException || e instanceof java.net.SocketException) return "Network lost or unavailable";
        if (m.contains("HTTP 403") || m.contains("HTTP 410") || m.contains("HTTP 404")) return "Link expired or unavailable, reopen the video and retry";
        if (m.equals("Cancelled")) return "Cancelled";
        return e.toString();
    }

    private void markPartialNoop() {
    }

    private void cleanPartial(String name) {
        String ref = partial.remove(name);
        if (ref == null) return;
        try {
            if (ref.startsWith("content:")) getContentResolver().delete(Uri.parse(ref), null, null);
            else new java.io.File(ref).delete();
        } catch (Throwable ignored) {
        }
    }

    private boolean hasActiveDownloads() {
        synchronized (active) {
            for (String v : active.values()) if (!v.startsWith("FAILED")) return true;
        }
        return false;
    }

    private void syncService() {
        int n = 0;
        String first = "";
        synchronized (active) {
            for (java.util.Map.Entry<String, String> e : active.entrySet()) {
                if (e.getValue().startsWith("FAILED")) continue;
                n++;
                if (first.isEmpty()) first = e.getKey() + "  " + e.getValue();
            }
        }
        try {
            android.content.Intent i = new android.content.Intent(getApplicationContext(), DownloadService.class);
            if (n > 0) {
                i.putExtra("n", n);
                i.putExtra("text", first);
                if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(i);
                else startService(i);
            } else {
                stopService(i);
            }
        } catch (Throwable ignored) {
        }
    }

    private void cancelDownload(String name) {
        cancelled.add(name);
        Toast.makeText(this, "Cancelling... / \u062C\u0627\u0631\u064A \u0627\u0644\u0625\u0644\u063A\u0627\u0621", Toast.LENGTH_SHORT).show();
    }

    private boolean dlExists(String ref) {
        try {
            if (ref == null || ref.isEmpty()) return false;
            if (ref.startsWith("content:")) {
                try (android.database.Cursor c = getContentResolver().query(Uri.parse(ref), new String[]{"_id"}, null, null, null)) {
                    return c != null && c.moveToFirst();
                }
            }
            return new java.io.File(ref).exists();
        } catch (Throwable e) {
            return false;
        }
    }

    private void rediscover(JSONArray keep) {
        if (android.os.Build.VERSION.SDK_INT < 29) return;
        try {
            java.util.HashSet<String> known = new java.util.HashSet<>();
            for (int i = 0; i < keep.length(); i++) {
                String r = keep.getJSONObject(i).optString("ref");
                if (r.startsWith("content:")) known.add(r.substring(r.lastIndexOf('/') + 1));
            }
            Uri base = android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI;
            try (android.database.Cursor c = getContentResolver().query(base,
                    new String[]{"_id", "_display_name", "mime_type", "_size", "date_added"},
                    "relative_path LIKE ? AND is_pending=0", new String[]{"Download/YusufMawj/%"}, null)) {
                while (c != null && c.moveToNext()) {
                    String id = String.valueOf(c.getLong(0));
                    if (known.contains(id)) continue;
                    JSONObject o = new JSONObject();
                    o.put("id", java.util.UUID.randomUUID().toString());
                    o.put("name", c.getString(1));
                    o.put("mime", c.getString(2) == null ? "" : c.getString(2));
                    o.put("ref", android.content.ContentUris.withAppendedId(base, c.getLong(0)).toString());
                    o.put("size", c.getLong(3));
                    o.put("time", c.getLong(4) * 1000L);
                    o.put("status", "completed");
                    keep.put(o);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void renameDownload(final String[] d) {
        final android.widget.EditText et = new android.widget.EditText(this);
        et.setText(d[0]);
        et.setSingleLine(true);
        new AlertDialog.Builder(this).setTitle("Rename / \u0625\u0639\u0627\u062F\u0629 \u062A\u0633\u0645\u064A\u0629").setView(et)
                .setPositiveButton("OK", (x, w) -> {
                    String nn = safeName(et.getText().toString().trim());
                    int dot = d[0].lastIndexOf('.');
                    if (!nn.contains(".") && dot > 0) nn = nn + d[0].substring(dot);
                    if (nn.isEmpty() || nn.equals(d[0])) return;
                    try {
                        String newRef = d[2];
                        if (d[2].startsWith("content:")) {
                            android.content.ContentValues cv = new android.content.ContentValues();
                            cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, nn);
                            if (getContentResolver().update(Uri.parse(d[2]), cv, null, null) <= 0) throw new java.io.IOException("rename refused");
                        } else {
                            java.io.File f = new java.io.File(d[2]);
                            java.io.File t = new java.io.File(f.getParentFile(), nn);
                            if (!f.renameTo(t)) throw new java.io.IOException("rename failed");
                            newRef = t.getAbsolutePath();
                        }
                        JSONArray a = new JSONArray(prefs.getString("dls", "[]"));
                        for (int i = 0; i < a.length(); i++) {
                            JSONObject o = a.getJSONObject(i);
                            if (o.optString("ref").equals(d[2])) {
                                o.put("name", nn);
                                o.put("ref", newRef);
                            }
                        }
                        prefs.edit().putString("dls", a.toString()).apply();
                    } catch (Throwable e) {
                        Toast.makeText(this, "Rename failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                    lastRecon = 0;
                    showDownloads();
                }).setNegativeButton("Cancel", null).show();
    }

    private void infoDownload(String[] d) {
        String loc = relPath(d[1]);
        if (d[2].startsWith("content:")) {
            try (android.database.Cursor c = getContentResolver().query(Uri.parse(d[2]), new String[]{"relative_path"}, null, null, null)) {
                if (c != null && c.moveToFirst() && c.getString(0) != null) loc = c.getString(0);
            } catch (Throwable ignored) {
            }
        } else {
            loc = d[2];
        }
        long t = 0;
        try {
            t = Long.parseLong(d[4]);
        } catch (Exception ignored) {
        }
        String msg = "Name: " + d[0] + "\nType: " + d[1] + "\nSize: " + sizeText(Long.parseLong(d[3].isEmpty() ? "0" : d[3]))
                + "\nDate: " + (t > 0 ? new java.util.Date(t).toString() : "?") + "\nLocation: " + loc + "\nStatus: Completed / \u0645\u0643\u062A\u0645\u0644";
        new AlertDialog.Builder(this).setTitle("Info / \u0645\u0639\u0644\u0648\u0645\u0627\u062A").setMessage(msg).setPositiveButton("OK", null).show();
    }''')

# --- record: id, status, dedupe, cap
rep('o.put("time", System.currentTimeMillis());', 'o.put("time", System.currentTimeMillis());\n            o.put("id", java.util.UUID.randomUUID().toString());\n            o.put("status", "completed");')
rep('for (int i = 0; i < a.length() && i < 200; i++) n.put(a.get(i));',
    'for (int i = 0; i < a.length() && i < 1000; i++) {\n                if (a.getJSONObject(i).optString("ref").equals(ref)) continue;\n                n.put(a.get(i));\n            }')

# --- onDestroy
rep('        io.shutdownNow();\n        super.onDestroy();', '        if (hasActiveDownloads()) io.shutdown();\n        else io.shutdownNow();\n        super.onDestroy();')

# --- showDownloads rewrite
i0 = s.index('    private void showDownloads() {')
i1 = s.index('    private List<Integer> heightsFor(StreamInfo s) {')
NEW = r'''    private void showDownloads() {
        setModeQuiet(4);
        dls.clear();
        subLabels.clear();
        java.text.DateFormat df = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM);
        int pct = 0;
        boolean any = false;
        synchronized (active) {
            for (java.util.Map.Entry<String, String> e : active.entrySet()) {
                dls.add(new String[]{e.getKey(), "", "", "", "", e.getValue()});
                String sv = e.getValue();
                String ic = sv.startsWith("FAILED") ? "\u26A0\uFE0F  " : "\u23F3  ";
                subLabels.add(ic + e.getKey() + (dlCompact ? "  " : "\n") + sv);
                if (sv.endsWith("%")) {
                    try { pct = Math.max(pct, Integer.parseInt(sv.substring(0, sv.length() - 1))); any = true; } catch (Exception ignored2) { }
                }
            }
        }
        int activeCount = dls.size();
        List<JSONObject> recs = new ArrayList<>();
        long totalSize = 0;
        try {
            JSONArray a = new JSONArray(prefs.getString("dls", "[]"));
            JSONArray keep = a;
            long now = System.currentTimeMillis();
            if (now - lastRecon > 3000) {
                lastRecon = now;
                keep = new JSONArray();
                boolean changed = false;
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    if (dlExists(o.optString("ref"))) keep.put(o);
                    else changed = true;
                }
                int before = keep.length();
                rediscover(keep);
                if (keep.length() != before) changed = true;
                if (changed) prefs.edit().putString("dls", keep.toString()).apply();
            }
            for (int i = 0; i < keep.length(); i++) {
                JSONObject o = keep.getJSONObject(i);
                String mime = o.optString("mime");
                boolean v = mime.startsWith("video"), au = mime.startsWith("audio");
                if (dlFilter == 1 && !v) continue;
                if (dlFilter == 2 && !au) continue;
                if (dlFilter == 3 && (v || au)) continue;
                recs.add(o);
                totalSize += o.optLong("size");
            }
        } catch (Exception ignored) {
        }
        final int so = dlSort;
        java.util.Collections.sort(recs, (x, y) -> {
            if (so == 1) return Long.compare(x.optLong("time"), y.optLong("time"));
            if (so == 2) return Long.compare(y.optLong("size"), x.optLong("size"));
            if (so == 3) return x.optString("name").compareToIgnoreCase(y.optString("name"));
            return Long.compare(y.optLong("time"), x.optLong("time"));
        });
        for (JSONObject o : recs) {
            String mime = o.optString("mime");
            String icon = mime.startsWith("video") ? "\uD83C\uDFAC" : mime.startsWith("audio") ? "\uD83C\uDFA7" : "\uD83D\uDCDD";
            long size = o.optLong("size");
            long t = o.optLong("time");
            String nm = o.optString("name");
            int dot = nm.lastIndexOf('.');
            String ext = dot > 0 ? nm.substring(dot + 1).toUpperCase(Locale.US) : "";
            dls.add(new String[]{nm, mime, o.optString("ref"), String.valueOf(size), String.valueOf(t), ""});
            subLabels.add(icon + "  " + nm + (dlCompact ? "  " : "\n") + ext + (ext.isEmpty() ? "" : "  \u2022  ") + sizeText(size)
                    + (size > 0 ? "  \u2022  " : "") + (t > 0 ? df.format(new java.util.Date(t)) : "") + "  \u2022  " + relFolder(mime) + "  \u2022  \u2714");
        }
        if (recs.isEmpty() && activeCount == 0) {
            subLabels.add("No downloads yet. / \u0644\u0627 \u062A\u0648\u062C\u062F \u062A\u0646\u0632\u064A\u0644\u0627\u062A \u0628\u0639\u062F.");
        }
        if (dlProgress != null) {
            dlProgress.setVisibility(any ? View.VISIBLE : View.GONE);
            dlProgress.setProgress(pct);
        }
        subAdapterGet().notifyDataSetChanged();
        String free = "";
        try {
            android.os.StatFs sf = new android.os.StatFs(Environment.getExternalStorageDirectory().getPath());
            free = "  \u2022  free " + sizeText(sf.getAvailableBytes());
        } catch (Throwable ignored) {
        }
        String[] fn = {"All", "Videos", "Music", "Other"};
        String[] sn = {"Newest", "Oldest", "Largest", "A-Z"};
        status.setText(recs.isEmpty() && activeCount == 0
                ? "No downloads yet. / \u0644\u0627 \u062A\u0648\u062C\u062F \u062A\u0646\u0632\u064A\u0644\u0627\u062A \u0628\u0639\u062F."
                : "Downloads: " + recs.size() + " files (" + fn[dlFilter] + ", " + sn[dlSort] + ")  \u2022  " + sizeText(totalSize) + free
                + (activeCount > 0 ? "  \u2022  " + activeCount + " active" : ""));
    }

'''
s = s[:i0] + NEW + s[i1:]

# --- openDownload
rep('new String[]{"In progress..."}', 'new String[]{"Cancel download", "Keep downloading"}')
rep('if (!failed) return;', 'if (!failed) {\n                    if (w == 0) cancelDownload(d[0]);\n                    return;\n                }')
rep('new String[]{"Open", "Share", "Delete file"}', 'new String[]{"Open", "Share", "Rename", "Info", "Delete file"}')
rer(r'\} else \{\s+try \{\s+if \(u != null\) getContentResolver\(\)\.delete\(u, null, null\);',
    '} else if (w == 2) {\n                renameDownload(d);\n            } else if (w == 3) {\n                infoDownload(d);\n            } else {\n                try {\n                    if (u != null) getContentResolver().delete(u, null, null);')
# clear completed wording and reconcile after delete/clear
rep('clr.setText("Clear all");', 'clr.setText("Clear completed");')
rep('"Clear all downloads?"', '"Clear completed downloads?"')
rep('        dlBar.addView(dlBtns);', r'''        dlBar.addView(dlBtns);
        LinearLayout dlBtns2 = new LinearLayout(this);
        dlBtns2.setOrientation(LinearLayout.HORIZONTAL);
        Button bFilter = new Button(this);
        bFilter.setText("Filter / \u062A\u0635\u0641\u064A\u0629");
        bFilter.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Filter")
                .setItems(new String[]{"All / \u0627\u0644\u0643\u0644", "Videos / \u0641\u064A\u062F\u064A\u0648", "Music / \u0645\u0648\u0633\u064A\u0642\u0649", "Other / \u0623\u062E\u0631\u0649"},
                        (d1, w1) -> { dlFilter = w1; showDownloads(); }).show());
        dlBtns2.addView(bFilter, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button bSortDl = new Button(this);
        bSortDl.setText("Sort / \u062A\u0631\u062A\u064A\u0628");
        bSortDl.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Sort")
                .setItems(new String[]{"Newest / \u0627\u0644\u0623\u062D\u062F\u062B", "Oldest / \u0627\u0644\u0623\u0642\u062F\u0645", "Largest / \u0627\u0644\u0623\u0643\u0628\u0631", "A-Z"},
                        (d1, w1) -> { dlSort = w1; showDownloads(); }).show());
        dlBtns2.addView(bSortDl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button bRef = new Button(this);
        bRef.setText("Refresh / \u062A\u062D\u062F\u064A\u062B");
        bRef.setOnClickListener(v -> { lastRecon = 0; showDownloads(); });
        dlBtns2.addView(bRef, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dlBar.addView(dlBtns2);''')
open(M, "w", encoding="utf-8").write(s)

# --- manifest
P = "app/src/main/AndroidManifest.xml"
m = open(P, encoding="utf-8").read()
a = '    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />\n'
if m.count(a) != 1: print("PATCHFAIL manifest"); sys.exit(1)
m = m.replace(a, a + '    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />\n')
b = '    </application>'
if m.count(b) != 1: print("PATCHFAIL manifest2"); sys.exit(1)
m = m.replace(b, '        <service\n            android:name=".DownloadService"\n            android:exported="false"\n            android:foregroundServiceType="dataSync" />\n' + b)
open(P, "w", encoding="utf-8").write(m)

open("app/src/main/java/com/yusufmawj/app/DownloadService.java", "w", encoding="utf-8").write('''package com.yusufmawj.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/** Keeps the process alive and shows a progress notification while downloads run. */
public class DownloadService extends Service {
    static final String CH = "ym_downloads";

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        int n = intent != null ? intent.getIntExtra("n", 1) : 1;
        String text = intent != null && intent.getStringExtra("text") != null ? intent.getStringExtra("text") : "Downloading";
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
            nm.createNotificationChannel(new NotificationChannel(CH, "Downloads", NotificationManager.IMPORTANCE_LOW));
        }
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("YusufMawj: downloading " + n + (n == 1 ? " file" : " files"))
                .setContentText(text).setOngoing(true).setContentIntent(pi).setOnlyAlertOnce(true);
        Notification no = b.build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(7201, no, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(7201, no);
        return START_NOT_STICKY;
    }
}
''')

# --- version
G = "app/build.gradle"
g = open(G, encoding="utf-8").read()
if g.count("versionCode 31") != 1 or g.count("'0.22.0'") != 1: print("PATCHFAIL gradle"); sys.exit(1)
g = g.replace("versionCode 31", "versionCode 32").replace("'0.22.0'", "'0.23.0'")
open(G, "w", encoding="utf-8").write(g)
open("VERSION", "w").write("0.23.0\n")
print("dl23 applied")
