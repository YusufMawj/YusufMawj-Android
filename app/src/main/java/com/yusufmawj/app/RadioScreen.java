package com.yusufmawj.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Radio stations page. Data: radio-browser.info (free community directory). Only fields the directory returns are shown. */
public class RadioScreen {
    public interface Host {
        String cc();

        void pickCountry(Runnable after);
    }

    private static final int NAVY = Color.parseColor("#0B1020");
    private static final int CARD = Color.parseColor("#1A1535");
    private static final int BORDER = Color.parseColor("#3A3560");
    private static final int LAVENDER = Color.parseColor("#A9A3D1");
    private static final int TURQ = Color.parseColor("#2DD4BF");
    private static final int PINK = Color.parseColor("#FF5C8A");
    private static final String[] SERVERS = {"https://de1.api.radio-browser.info", "https://de2.api.radio-browser.info", "https://fi1.api.radio-browser.info"};

    static class Station {
        String id = "", name = "", url = "", icon = "", country = "", lang = "", tags = "";
        boolean ok;

        JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("id", id).put("name", name).put("url", url).put("icon", icon).put("country", country)
                    .put("lang", lang).put("tags", tags).put("ok", ok);
            return o;
        }

        static Station fromJson(JSONObject o) {
            Station s = new Station();
            s.id = o.optString("id");
            s.name = o.optString("name");
            s.url = o.optString("url");
            s.icon = o.optString("icon");
            s.country = o.optString("country");
            s.lang = o.optString("lang");
            s.tags = o.optString("tags");
            s.ok = o.optBoolean("ok");
            return s;
        }
    }

    private final Activity act;
    private final SharedPreferences prefs;
    private final Host host;
    private final Dialog dlg;
    private final ListView lv;
    private final TextView status;
    private final Button bRetry, bCountry, bFav;
    private final List<Station> shown = new ArrayList<>();
    private final List<Station> loaded = new ArrayList<>();
    private final ExecutorService io = Executors.newFixedThreadPool(3);
    private final Map<String, Bitmap> icons = new HashMap<>();
    private final Set<String> iconBusy = new HashSet<>();
    private final BaseAdapter adapter;
    private ExoPlayer player;
    private String playingId = null;
    private boolean favOnly = false;
    private int req = 0;

    private int dp(int v) {
        return (int) (v * act.getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable box(int color, int radiusDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) g.setStroke(dp(1), strokeColor);
        return g;
    }

    public RadioScreen(Activity a, SharedPreferences p, Host h) {
        act = a;
        prefs = p;
        host = h;
        dlg = new Dialog(a, android.R.style.Theme_Material_NoActionBar_Fullscreen);
        LinearLayout rt = new LinearLayout(a);
        rt.setOrientation(LinearLayout.VERTICAL);
        rt.setBackgroundColor(NAVY);
        rt.setPadding(0, dp(24), 0, 0);
        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Color.parseColor("#141032"));
        Button back = new Button(a);
        back.setText("\u2190");
        back.setTextColor(Color.WHITE);
        back.setBackgroundColor(Color.TRANSPARENT);
        back.setContentDescription("Back");
        back.setOnClickListener(v -> dlg.dismiss());
        bar.addView(back, new LinearLayout.LayoutParams(dp(56), -2));
        TextView tt = new TextView(a);
        tt.setText("Radio / \u0627\u0644\u0631\u0627\u062F\u064A\u0648");
        tt.setTextColor(Color.WHITE);
        tt.setTextSize(17);
        bar.addView(tt, new LinearLayout.LayoutParams(0, -2, 1f));
        bFav = new Button(a);
        bFav.setAllCaps(false);
        bFav.setTextSize(12);
        bFav.setTextColor(Color.WHITE);
        bFav.setBackgroundColor(Color.TRANSPARENT);
        bFav.setContentDescription("favorites filter");
        bFav.setOnClickListener(v -> {
            favOnly = !favOnly;
            applyFilter();
        });
        bar.addView(bFav, new LinearLayout.LayoutParams(-2, -2));
        bCountry = new Button(a);
        bCountry.setAllCaps(false);
        bCountry.setTextSize(12);
        bCountry.setTextColor(Color.WHITE);
        bCountry.setBackgroundColor(Color.TRANSPARENT);
        bCountry.setContentDescription("radio country selector");
        bCountry.setOnClickListener(v -> host.pickCountry(this::reload));
        bar.addView(bCountry, new LinearLayout.LayoutParams(-2, -2));
        rt.addView(bar, new LinearLayout.LayoutParams(-1, dp(52)));
        status = new TextView(a);
        status.setTextColor(LAVENDER);
        status.setTextSize(13);
        status.setPadding(dp(14), dp(8), dp(14), dp(4));
        rt.addView(status);
        bRetry = new Button(a);
        bRetry.setText("Retry / \u0625\u0639\u0627\u062F\u0629 \u0627\u0644\u0645\u062D\u0627\u0648\u0644\u0629");
        bRetry.setVisibility(View.GONE);
        bRetry.setOnClickListener(v -> reload());
        rt.addView(bRetry);
        lv = new ListView(a);
        lv.setDivider(null);
        lv.setDividerHeight(0);
        lv.setClipToPadding(false);
        lv.setPadding(dp(12), dp(4), dp(12), dp(16));
        adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return shown.size();
            }

            @Override
            public Object getItem(int i) {
                return shown.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public View getView(int i, View cv, ViewGroup parent) {
                return card(shown.get(i));
            }
        };
        lv.setAdapter(adapter);
        rt.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1f));
        dlg.setContentView(rt);
        dlg.setOnDismissListener(d -> stopPlayback(true));
    }

    public void show() {
        dlg.show();
        reload();
    }

    private TextView badge(String text, int fg, int bg) {
        TextView t = new TextView(act);
        t.setText(text);
        t.setTextColor(fg);
        t.setTextSize(12);
        t.setSingleLine(true);
        t.setPadding(dp(10), dp(4), dp(10), dp(4));
        t.setBackground(box(bg, 14, 0));
        return t;
    }

    private View card(final Station s) {
        final boolean playing = s.id.equals(playingId);
        LinearLayout c = new LinearLayout(act);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        c.setBackground(box(CARD, 18, playing ? TURQ : BORDER));
        AbsListLP.apply(c, dp(6));
        LinearLayout top = new LinearLayout(act);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout info = new LinearLayout(act);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(act);
        name.setText(s.name);
        name.setTextColor(Color.WHITE);
        name.setTextSize(17);
        name.setTypeface(null, android.graphics.Typeface.BOLD);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(name);
        LinearLayout r1 = new LinearLayout(act);
        r1.setPadding(0, dp(6), 0, 0);
        if (!s.country.isEmpty()) r1.addView(badge(s.country, LAVENDER, Color.parseColor("#2A2450")));
        String lang = s.lang.split(",")[0].trim();
        if (!lang.isEmpty()) {
            TextView lb = badge(lang, LAVENDER, Color.parseColor("#2A2450"));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = dp(6);
            r1.addView(lb, lp);
        }
        info.addView(r1);
        LinearLayout r2 = new LinearLayout(act);
        r2.setPadding(0, dp(6), 0, 0);
        int shownTags = 0;
        for (String tg : s.tags.split(",")) {
            tg = tg.trim();
            if (tg.isEmpty() || shownTags >= 2) continue;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            if (shownTags > 0) lp.leftMargin = dp(6);
            r2.addView(badge(tg, LAVENDER, Color.parseColor("#2A2450")), lp);
            shownTags++;
        }
        if (shownTags > 0) info.addView(r2);
        top.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView logo = new ImageView(act);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setBackground(box(Color.parseColor("#3B2F8F"), 14, 0));
        logo.setClipToOutline(true);
        Bitmap bm = icons.get(s.icon);
        if (bm != null) logo.setImageBitmap(bm);
        else loadIcon(s.icon);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(dp(64), dp(64));
        llp.leftMargin = dp(10);
        top.addView(logo, llp);
        c.addView(top);
        LinearLayout st = new LinearLayout(act);
        st.setPadding(0, dp(8), 0, 0);
        st.addView(s.ok ? badge("\u25CF Working (last check) / \u064A\u0639\u0645\u0644", TURQ, Color.parseColor("#0F3A3A"))
                : badge("\u25CF Not confirmed at last check", PINK, Color.parseColor("#3A1530")));
        c.addView(st);
        LinearLayout acts = new LinearLayout(act);
        acts.setGravity(Gravity.CENTER_VERTICAL);
        acts.setPadding(0, dp(12), 0, 0);
        final boolean fav = isFav(s.id);
        Button fb = new Button(act);
        fb.setText(fav ? "\u2665" : "\u2661");
        fb.setTextSize(20);
        fb.setTextColor(fav ? PINK : LAVENDER);
        fb.setContentDescription("favorite");
        fb.setBackground(box(Color.parseColor("#141032"), 14, fav ? PINK : BORDER));
        fb.setOnClickListener(v -> {
            toggleFav(s);
            if (favOnly) applyFilter();
            else adapter.notifyDataSetChanged();
        });
        acts.addView(fb, new LinearLayout.LayoutParams(dp(52), dp(52)));
        Button pb = new Button(act);
        pb.setAllCaps(false);
        pb.setText(playing ? "\u25A0 Stop / \u0625\u064A\u0642\u0627\u0641" : "\u25B6 Play / \u062A\u0634\u063A\u064A\u0644");
        pb.setTextColor(Color.WHITE);
        pb.setTextSize(16);
        pb.setContentDescription("play station");
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.parseColor("#8B5CF6"), Color.parseColor("#3B82F6")});
        g.setCornerRadius(dp(14));
        pb.setBackground(g);
        pb.setOnClickListener(v -> {
            if (s.id.equals(playingId)) stopPlayback(false);
            else play(s);
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, dp(52), 1f);
        plp.leftMargin = dp(10);
        acts.addView(pb, plp);
        c.addView(acts);
        return c;
    }

    /** ListView rows need AbsListView layout params; helper keeps margins via padding wrapper. */
    private static class AbsListLP {
        static void apply(View v, int gap) {
            v.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1, -2));
        }
    }

    private void loadIcon(final String url) {
        if (url == null || url.isEmpty() || iconBusy.contains(url)) return;
        iconBusy.add(url);
        io.execute(() -> {
            try {
                HttpURLConnection cn = (HttpURLConnection) new URL(url).openConnection();
                cn.setConnectTimeout(8000);
                cn.setReadTimeout(8000);
                cn.setRequestProperty("User-Agent", "YusufWave/0.21");
                InputStream in = cn.getInputStream();
                Bitmap b = BitmapFactory.decodeStream(in);
                in.close();
                if (b != null) {
                    icons.put(url, b);
                    act.runOnUiThread(adapter::notifyDataSetChanged);
                }
            } catch (Throwable ignored) {
            }
        });
    }

    // favorites
    private List<Station> favs() {
        List<Station> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.getString("radiofav", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(Station.fromJson(a.getJSONObject(i)));
        } catch (Throwable ignored) {
        }
        return out;
    }

    private boolean isFav(String id) {
        for (Station f : favs()) if (f.id.equals(id)) return true;
        return false;
    }

    private void toggleFav(Station s) {
        List<Station> all = favs();
        boolean had = false;
        for (int i = all.size() - 1; i >= 0; i--) {
            if (all.get(i).id.equals(s.id)) {
                all.remove(i);
                had = true;
            }
        }
        if (!had) all.add(s);
        try {
            JSONArray a = new JSONArray();
            for (Station f : all) a.put(f.toJson());
            prefs.edit().putString("radiofav", a.toString()).apply();
        } catch (Throwable ignored) {
        }
        refreshTop();
    }

    private void refreshTop() {
        bCountry.setText("\uD83C\uDF10 " + host.cc() + " \u25BE");
        bFav.setText((favOnly ? "\u2665 " : "\u2661 ") + favs().size());
    }

    private void applyFilter() {
        shown.clear();
        if (favOnly) shown.addAll(favs());
        else shown.addAll(loaded);
        adapter.notifyDataSetChanged();
        refreshTop();
        if (favOnly) {
            status.setText(shown.isEmpty() ? "No favorites yet. Tap the heart on a station." : "Favorites: " + shown.size());
            bRetry.setVisibility(View.GONE);
        } else if (!loaded.isEmpty()) {
            status.setText("Radio: " + loaded.size() + " stations | Country: " + host.cc()
                    + " | source: radio-browser.info");
        }
    }

    public void reload() {
        refreshTop();
        final int my = ++req;
        final String cc = host.cc();
        status.setText("Loading radio stations for " + cc + "...");
        bRetry.setVisibility(View.GONE);
        loaded.clear();
        if (!favOnly) {
            shown.clear();
            adapter.notifyDataSetChanged();
        }
        io.execute(() -> {
            String err = "";
            List<Station> out = null;
            for (String base : SERVERS) {
                try {
                    out = fetch(base + "/json/stations/search?countrycode=" + cc
                            + "&order=clickcount&reverse=true&hidebroken=true&limit=60");
                    break;
                } catch (Throwable e) {
                    err = String.valueOf(e);
                }
            }
            final List<Station> fo = out;
            final String ferr = err;
            act.runOnUiThread(() -> {
                if (my != req) return;
                if (fo == null) {
                    status.setText("Could not load radio stations (network or directory error). Press Retry.");
                    bRetry.setVisibility(View.VISIBLE);
                    return;
                }
                loaded.addAll(fo);
                if (loaded.isEmpty()) {
                    status.setText("The directory has no working stations for " + cc + ". Choose another country.");
                    bRetry.setVisibility(View.VISIBLE);
                }
                applyFilter();
            });
        });
    }

    private List<Station> fetch(String u) throws Exception {
        HttpURLConnection cn = (HttpURLConnection) new URL(u).openConnection();
        cn.setConnectTimeout(10000);
        cn.setReadTimeout(15000);
        cn.setRequestProperty("User-Agent", "YusufWave/0.21");
        InputStream in = cn.getInputStream();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        JSONArray a = new JSONArray(bo.toString("UTF-8"));
        List<Station> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            String url = o.optString("url_resolved", "");
            if (url.isEmpty()) url = o.optString("url", "");
            String name = o.optString("name", "").trim();
            if (url.isEmpty() || name.isEmpty()) continue;
            if (!seen.add(name.toLowerCase(Locale.ROOT) + "|" + url)) continue;
            Station s = new Station();
            s.id = o.optString("stationuuid", url);
            s.name = name;
            s.url = url;
            s.icon = o.optString("favicon", "");
            s.country = o.optString("country", "");
            s.lang = o.optString("language", "");
            s.tags = o.optString("tags", "");
            s.ok = o.optInt("lastcheckok", 0) == 1;
            out.add(s);
        }
        return out;
    }

    // playback (own player; the video player is paused while radio plays)
    private void play(Station s) {
        try {
            if (PlayerHolder.player != null) PlayerHolder.player.pause();
        } catch (Throwable ignored) {
        }
        stopPlayback(false);
        DefaultHttpDataSource.Factory hf = new DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true).setUserAgent("YusufWave/0.21");
        player = new ExoPlayer.Builder(act).setMediaSourceFactory(new DefaultMediaSourceFactory(hf)).build();
        player.setAudioAttributes(new AudioAttributes.Builder().setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA).build(), true);
        final String nm = s.name;
        player.addListener(new Player.Listener() {
            @Override
            public void onPlayerError(PlaybackException e) {
                status.setText("Could not play " + nm + ": " + e.getErrorCodeName());
            }

            @Override
            public void onPlaybackStateChanged(int st) {
                if (st == Player.STATE_BUFFERING) status.setText("Buffering " + nm + "...");
                else if (st == Player.STATE_READY) status.setText("Playing: " + nm);
            }
        });
        playingId = s.id;
        status.setText("Connecting to " + nm + "...");
        player.setMediaItem(MediaItem.fromUri(s.url));
        player.prepare();
        player.setPlayWhenReady(true);
        adapter.notifyDataSetChanged();
    }

    private void stopPlayback(boolean closing) {
        if (player != null) {
            try {
                player.stop();
                player.release();
            } catch (Throwable ignored) {
            }
            player = null;
        }
        playingId = null;
        if (!closing) {
            adapter.notifyDataSetChanged();
        }
    }
}
