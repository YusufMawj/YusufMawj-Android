package com.yusufmawj.app;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Environment;
import android.content.Intent;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.HashSet;
import java.util.Set;
import org.schabi.newpipe.extractor.channel.ChannelInfo;
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.MergingMediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.ui.PlayerView;

import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.MediaFormat;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.localization.Localization;
import org.schabi.newpipe.extractor.search.SearchInfo;
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.VideoStream;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private final ExecutorService io = Executors.newFixedThreadPool(4);
    private EditText input;
    private ListView list;
    private SwipeBackLayout swipeHost;
    private TextView status;
    private FrameLayout playerBox;
    private PlayerView playerView;
    private TextView playerTitle, playerChan;
    private LinearLayout playerActions;
    private final okhttp3.OkHttpClient dlClient = new okhttp3.OkHttpClient.Builder()
            .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS).build();
    private ExoPlayer player;
    private Player.Listener listener;
    private final List<View> chrome = new ArrayList<>();
    private LinearLayout dlBar;
    private Button dlViewBtn;
    private android.widget.ProgressBar dlProgress;
    private boolean dlCompact = false;
    private final List<Vid> items = new ArrayList<>();
    private final List<Vid> searchAll = new ArrayList<>();
    private LinearLayout sortBar;
    private Button bSort;
    private String listKind = "search";
    private LinearLayout liveTabs;
    private Button retryBtn;
    private String lastKioskId, lastKioskLabel;
    private Button ccBtn;
    private int kioskReq = 0;
    /** Source-aware playback context (queue, source type, source channel, autoplay). */
    private final PlaybackContext ctx = new PlaybackContext();
    private org.schabi.newpipe.extractor.linkhandler.ListLinkHandler ctxTab;
    private org.schabi.newpipe.extractor.Page ctxNext;
    private boolean ctxLoading;
    private int skipBudget;
    private boolean panelIsCtx;
    private ProfileScreen hiddenProfile;
    private final List<String[]> dls = new ArrayList<>();

    static class Vid {
        String url, name, uploader, thumb, when;
        long dur;
        long ts; // publish time in epoch millis, 0 = unknown
        String chan; // subscribed channel this item came from (feed only)
        String chUrl; // canonical channel url (uploader), used to open the channel profile
        boolean fresh;
        long views = -1; // -1 = view count unavailable

        /** Newest first by real publish time; unknown dates go last; stable for equal times. */
        static void sortNewest(List<Vid> l) {
            java.util.Collections.sort(l, (a, b) -> {
                if (a.ts == b.ts) return 0;
                if (a.ts == 0) return 1;
                if (b.ts == 0) return -1;
                return a.ts > b.ts ? -1 : 1;
            });
        }

        /** Removes later duplicates of the same url, keeping first occurrence. */
        static List<Vid> dedupe(List<Vid> l) {
            java.util.LinkedHashMap<String, Vid> m = new java.util.LinkedHashMap<>();
            for (Vid v : l) if (v.url != null && !m.containsKey(v.url)) m.put(v.url, v);
            return new ArrayList<>(m.values());
        }

        /** Sort mode: 0 keep source (relevance) order, 1 newest, 2 oldest, 3 most viewed, 4 least viewed. Unknown dates/views always go last. */
        static void sortBy(List<Vid> l, int mode) {
            if (mode == 1) {
                sortNewest(l);
                return;
            }
            if (mode < 2 || mode > 4) return;
            java.util.Collections.sort(l, (a, b) -> {
                if (mode == 2) {
                    if (a.ts == b.ts) return 0;
                    if (a.ts == 0) return 1;
                    if (b.ts == 0) return -1;
                    return a.ts < b.ts ? -1 : 1;
                }
                if (a.views == b.views) return 0;
                if (a.views < 0) return 1;
                if (b.views < 0) return -1;
                return mode == 3 ? Long.compare(b.views, a.views) : Long.compare(a.views, b.views);
            });
        }

        /** Abbreviated view count with label, English or Arabic by content language. */
        static String fmtViews(long v, boolean ar) {
            java.text.DecimalFormat df = new java.text.DecimalFormat("0.#", java.text.DecimalFormatSymbols.getInstance(Locale.US));
            if (v >= 1000000000L) return df.format(v / 1e9) + (ar ? " \u0645\u0644\u064A\u0627\u0631 \u0645\u0634\u0627\u0647\u062F\u0629" : "B views");
            if (v >= 1000000L) return df.format(v / 1e6) + (ar ? " \u0645\u0644\u064A\u0648\u0646 \u0645\u0634\u0627\u0647\u062F\u0629" : "M views");
            if (v >= 1000L) return df.format(v / 1e3) + (ar ? " \u0623\u0644\u0641 \u0645\u0634\u0627\u0647\u062F\u0629" : "K views");
            return v + (ar ? " \u0645\u0634\u0627\u0647\u062F\u0629" : " views");
        }

        static Vid of(StreamInfoItem it) {
            Vid v = new Vid();
            v.url = it.getUrl();
            v.name = it.getName();
            v.uploader = it.getUploaderName();
            v.chUrl = it.getUploaderUrl();
            v.when = it.getTextualUploadDate();
            try {
                v.views = it.getViewCount();
            } catch (Throwable ignored) {
            }
            try {
                if (it.getUploadDate() != null) v.ts = it.getUploadDate().offsetDateTime().toInstant().toEpochMilli();
            } catch (Throwable ignored) {
            }
            v.dur = it.getDuration();
            v.thumb = it.getThumbnails().isEmpty() ? null : it.getThumbnails().get(0).getUrl();
            return v;
        }

        static Vid of(StreamInfo it) {
            Vid v = new Vid();
            v.url = it.getUrl();
            v.name = it.getName();
            v.uploader = it.getUploaderName();
            v.chUrl = it.getUploaderUrl();
            v.dur = it.getDuration();
            v.thumb = it.getThumbnails().isEmpty() ? null : it.getThumbnails().get(0).getUrl();
            return v;
        }

        JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("url", url);
            o.put("name", name);
            o.put("up", uploader == null ? "" : uploader);
            o.put("upu", chUrl == null ? "" : chUrl);
            o.put("thumb", thumb == null ? "" : thumb);
            o.put("when", when == null ? "" : when);
            o.put("dur", dur);
            o.put("vw", views);
            return o;
        }

        static Vid from(JSONObject o) {
            Vid v = new Vid();
            v.url = o.optString("url");
            v.name = o.optString("name");
            v.uploader = o.optString("up");
            v.chUrl = o.optString("upu").isEmpty() ? null : o.optString("upu");
            v.thumb = o.optString("thumb").isEmpty() ? null : o.optString("thumb");
            v.when = o.optString("when").isEmpty() ? null : o.optString("when");
            v.dur = o.optLong("dur");
            v.views = o.optLong("vw", -1);
            return v;
        }
    }

    private List<Vid> vids(List<StreamInfoItem> l) {
        List<Vid> r = new ArrayList<>();
        for (StreamInfoItem i : l) r.add(Vid.of(i));
        return r;
    }

    private List<Vid> loadVids(String key) {
        List<Vid> r = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.getString(key, "[]"));
            for (int i = 0; i < a.length(); i++) r.add(Vid.from(a.getJSONObject(i)));
        } catch (Exception ignored) {
        }
        return r;
    }

    private void saveVids(String key, List<Vid> l) {
        try {
            JSONArray a = new JSONArray();
            for (Vid v : l) a.put(v.toJson());
            prefs.edit().putString(key, a.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private int qOverride = 0;
    private String qUrl = null;
    private String playingUrl = null;
    private long resumeMs = 0;
    private org.schabi.newpipe.extractor.stream.SubtitlesStream playSub = null;
    private String playSubUrl = null;
    private int dlHeight = 0;
    private String dlName = "";
    private Button tbCc, tbQ, tbSp;
    private final float[] speeds = {0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f};
    private int speedIdx = 2;

    private int maxHeight() {
        if (qOverride > 0 && qUrl != null && qUrl.equals(playingUrl)) return qOverride;
        if (dlHeight > 0) return dlHeight;
        return prefs.getInt("maxh", 720);
    }

    private String baseName(StreamInfo s) {
        return dlName != null && !dlName.trim().isEmpty() ? safeName(dlName.trim()) : safeName(s.getName());
    }
    private ResultAdapter adapter;
    private SharedPreferences prefs;
    private StreamInfo current;
    private int mode = 0; // 0 search, 1 feed, 2 subs
    private final List<String[]> subs = new ArrayList<>();
    private ArrayAdapter<String> subAdapter;
    private final List<String> subLabels = new ArrayList<>();
    private final List<Boolean> newFlags = new ArrayList<>();

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("mawj", MODE_PRIVATE);
        loadSubs();
        NewPipe.init(new AppDownloader(), Localization.fromLocale(Locale.getDefault()));
        applyContentLocale();
        buildUi();
        if (android.os.Build.VERSION.SDK_INT < 29) {
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
        }
        if (PlayerHolder.player != null) {
            player = PlayerHolder.player;
            playerView.setPlayer(player);
            playerTitle.setText(PlayerHolder.title);
            playerBox.setVisibility(View.VISIBLE);
            status.setText("Playing: " + PlayerHolder.title);
            hookVideoSize();
            applyPlayerLayout();
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        }
        handleIntent();
    }

    @Override
    protected void onNewIntent(android.content.Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        if (i != null && i.getAction() == null && i.getData() == null) showPlayerScreen();
        handleIntent();
    }

    @Override
    public void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (android.os.Build.VERSION.SDK_INT >= 26 && prefs.getBoolean("pip", true)
                && player != null && player.isPlaying() && playerBox.getVisibility() == View.VISIBLE) {
            try {
                enterPictureInPictureMode(new android.app.PictureInPictureParams.Builder()
                        .setAspectRatio(new android.util.Rational(16, 9)).build());
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean inPip, android.content.res.Configuration c) {
        super.onPictureInPictureModeChanged(inPip, c);
        inPipMode = inPip;
        playerView.setUseController(!inPip);
        playerTitle.setVisibility(inPip ? View.GONE : View.VISIBLE);
        applyPlayerLayout();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0E1520"));
        root.setPadding(dp(8), dp(28), dp(8), dp(8));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(Color.parseColor("#E53935"));
        top.setPadding(dp(4), dp(4), dp(4), dp(4));
        Button burger = new Button(this);
        burger.setText("\u2630");
        burger.setTextSize(20);
        burger.setTextColor(Color.WHITE);
        burger.setBackgroundColor(Color.TRANSPARENT);
        burger.setOnClickListener(v -> showDrawer());
        top.addView(burger, new LinearLayout.LayoutParams(dp(52), -2));

        input = new EditText(this);
        input.setHint("Search YouTube or paste a link");
        input.setHintTextColor(Color.parseColor("#FFCDD2"));
        input.setTextColor(Color.WHITE);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        input.setOnEditorActionListener((v, actionId, e) -> {
            go();
            return true;
        });
        top.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button go = new Button(this);
        go.setText("Go");
        go.setOnClickListener(v -> go());
        top.addView(go);

        Button about = new Button(this);
        about.setText("i");
        about.setOnClickListener(v -> showAbout());
        top.addView(about);
        root.addView(top);
        chrome.add(top);

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {"Search", "Feed", "Subs", "More"};
        for (int k = 0; k < 4; k++) {
            final int kk = k;
            Button nb = new Button(this);
            nb.setText(names[k]);
            nb.setOnClickListener(v -> { if (kk == 3) showMore(); else setMode(kk); });
            nav.addView(nb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(nav);
        chrome.add(nav);

        status = new TextView(this);
        status.setTextColor(Color.LTGRAY);
        status.setPadding(dp(4), dp(6), dp(4), dp(6));
        status.setText("Type a search or paste a YouTube link.");
        status.setOnClickListener(v -> showPlayerScreen());
        root.addView(status);
        chrome.add(status);

        liveTabs = new LinearLayout(this);
        liveTabs.setOrientation(LinearLayout.HORIZONTAL);
        liveTabs.setBackgroundColor(Color.parseColor("#B71C1C"));
        liveTabs.setVisibility(View.GONE);
        final String[][] lt = {{"live", "Live"}, {"trending_music", "Music"}, {"trending_gaming", "Gaming"}, {"Trending", "Trending"}};
        for (final String[] t : lt) {
            Button tb = new Button(this);
            tb.setText(t[1]);
            tb.setAllCaps(true);
            tb.setTextSize(12);
            tb.setTextColor(Color.WHITE);
            tb.setBackgroundColor(Color.TRANSPARENT);
            tb.setOnClickListener(v -> loadKiosk(t[0], t[1]));
            liveTabs.addView(tb, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        ccBtn = new Button(this);
        ccBtn.setAllCaps(false);
        ccBtn.setTextSize(12);
        ccBtn.setTextColor(Color.WHITE);
        ccBtn.setBackgroundColor(Color.parseColor("#7F0000"));
        ccBtn.setContentDescription("country selector");
        ccBtn.setOnClickListener(v -> showCountryPicker(() -> {
            if (lastKioskId != null) loadKiosk(lastKioskId, lastKioskLabel);
        }));
        refreshCc();
        liveTabs.addView(ccBtn, new LinearLayout.LayoutParams(0, -2, 1.1f));
        root.addView(liveTabs);
        chrome.add(liveTabs);
        retryBtn = new Button(this);
        retryBtn.setText("Retry / \u0625\u0639\u0627\u062F\u0629 \u0627\u0644\u0645\u062D\u0627\u0648\u0644\u0629");
        retryBtn.setVisibility(View.GONE);
        retryBtn.setOnClickListener(v -> {
            if (lastKioskId != null) loadKiosk(lastKioskId, lastKioskLabel);
        });
        root.addView(retryBtn);
        chrome.add(retryBtn);

        feedBar = new LinearLayout(this);
        feedBar.setOrientation(LinearLayout.HORIZONTAL);
        feedBar.setVisibility(View.GONE);
        bFfChan = new Button(this);
        bFfChan.setAllCaps(false);
        bFfChan.setOnClickListener(v -> pickFeedChannel());
        bFfOrder = new Button(this);
        bFfOrder.setAllCaps(false);
        bFfOrder.setOnClickListener(v -> {
            prefs.edit().putInt("ff_order", ffOrder() == FeedFilter.NEWEST ? FeedFilter.OLDEST : FeedFilter.NEWEST).apply();
            applyFeedFilter();
        });
        bFfWatch = new Button(this);
        bFfWatch.setAllCaps(false);
        bFfWatch.setOnClickListener(v -> {
            prefs.edit().putInt("ff_watch", (ffWatch() + 1) % 3).apply();
            applyFeedFilter();
        });
        Button bFfReset = new Button(this);
        bFfReset.setText("\u00D7");
        bFfReset.setOnClickListener(v -> {
            prefs.edit().remove("ff_chan").remove("ff_order").remove("ff_watch").apply();
            applyFeedFilter();
        });
        feedBar.addView(bFfChan, new LinearLayout.LayoutParams(0, -2, 2.2f));
        feedBar.addView(bFfOrder, new LinearLayout.LayoutParams(0, -2, 1.2f));
        feedBar.addView(bFfWatch, new LinearLayout.LayoutParams(0, -2, 1.5f));
        feedBar.addView(bFfReset, new LinearLayout.LayoutParams(0, -2, 0.7f));
        root.addView(feedBar);
        chrome.add(feedBar);

        sortBar = new LinearLayout(this);
        sortBar.setOrientation(LinearLayout.HORIZONTAL);
        sortBar.setVisibility(View.GONE);
        bSort = new Button(this);
        bSort.setAllCaps(false);
        bSort.setContentDescription("sort order");
        bSort.setOnClickListener(v -> showSortPicker());
        sortBar.addView(bSort, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(sortBar);
        chrome.add(sortBar);
        list = new ListView(this);
        list.setDividerHeight(0);
        adapter = new ResultAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            if (mode == 2) {
                openChannelProfile(subs.get(pos)[0], subs.get(pos)[1]);
            } else if (mode == 3) {
                openPlaylist(subLabels.get(pos));
            } else if (mode == 4) {
                openDownload(pos);
            } else if (pos < items.size()) {
                dropHiddenProfile();
                ctx.startGlobal(items, pos);
                skipBudget = 0;
                play(items.get(pos).url, items.get(pos).name);
            }
        });
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            if (mode == 2 && pos < subs.size()) {
                subs.remove(pos);
                saveSubs();
                showSubs();
                Toast.makeText(this, "Unsubscribed", Toast.LENGTH_SHORT).show();
            } else if (mode == 3 && pos < subLabels.size()) {
                String nm = subLabels.get(pos);
                List<String> pln = plNames();
                pln.remove(nm);
                savePlNames(pln);
                prefs.edit().remove("pl_" + nm).apply();
                showPlaylists();
                Toast.makeText(this, "Playlist deleted", Toast.LENGTH_SHORT).show();
            } else if (mode == 0 && pos < items.size()) {
                if (listKind.equals("history")) {
                    items.remove(pos);
                    saveVids("history", items);
                    adapter.notifyDataSetChanged();
                } else if (listKind.startsWith("playlist:")) {
                    items.remove(pos);
                    saveVids("pl_" + listKind.substring(9), items);
                    adapter.notifyDataSetChanged();
                    Toast.makeText(this, "Removed from playlist", Toast.LENGTH_SHORT).show();
                }
            }
            return true;
        });
        dlBar = new LinearLayout(this);
        dlBar.setOrientation(LinearLayout.VERTICAL);
        dlBar.setVisibility(View.GONE);
        LinearLayout dlBtns = new LinearLayout(this);
        dlBtns.setOrientation(LinearLayout.HORIZONTAL);
        Button clr = new Button(this);
        clr.setText("Clear completed");
        clr.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Clear completed downloads?")
                .setMessage("Remove every finished item from the list. Choose whether to delete the files too.")
                .setPositiveButton("List only", (d1, w1) -> clearDownloads(false))
                .setNeutralButton("List + files", (d1, w1) -> clearDownloads(true))
                .setNegativeButton("Cancel", null).show());
        dlBtns.addView(clr, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dlViewBtn = new Button(this);
        dlViewBtn.setText("View: detailed");
        dlViewBtn.setOnClickListener(v -> {
            dlCompact = !dlCompact;
            dlViewBtn.setText(dlCompact ? "View: compact" : "View: detailed");
            showDownloads();
        });
        dlBtns.addView(dlViewBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dlBar.addView(dlBtns);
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
        dlBar.addView(dlBtns2);
        dlProgress = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        dlProgress.setMax(100);
        dlProgress.setVisibility(View.GONE);
        dlBar.addView(dlProgress, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)));
        root.addView(dlBar);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        chrome.add(list);

        playerBox = new FrameLayout(this);
        playerBox.setVisibility(View.GONE);
        playerBox.setBackgroundColor(Color.BLACK);
        playerView = new PlayerView(this);
        playerBox.addView(playerView, new FrameLayout.LayoutParams(-1, -1));
        playerTitle = new TextView(this);
        playerTitle.setTextColor(Color.WHITE);
        playerTitle.setBackgroundColor(Color.parseColor("#88000000"));
        playerTitle.setPadding(dp(8), dp(4), dp(8), dp(4));
        playerBox.addView(playerTitle, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        LinearLayout ov = new LinearLayout(this);
        ov.setOrientation(LinearLayout.HORIZONTAL);
        ovFs = new Button(this);
        ovFs.setText("Full");
        ovFs.setOnClickListener(v -> toggleFullscreen());
        ovRot = new Button(this);
        ovRot.setText("Rotate");
        ovRot.setOnClickListener(v -> setRequestedOrientation(
                getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                        ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
                        : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE));
        ovFit = new Button(this);
        ovFit.setText("Fit");
        ovFit.setOnClickListener(v -> {
            resizeIdx = (resizeIdx + 1) % 3;
            int[] md = {androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,
                    androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL,
                    androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM};
            String[] nm = {"Fit", "Fill", "Zoom"};
            playerView.setResizeMode(md[resizeIdx]);
            ovFit.setText(nm[resizeIdx]);
        });
        Button ovPop = new Button(this);
        ovPop.setText("Popup");
        ovPop.setOnClickListener(v -> {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                try {
                    enterPictureInPictureMode(new android.app.PictureInPictureParams.Builder()
                            .setAspectRatio(new android.util.Rational(16, 9)).build());
                } catch (Throwable e) {
                    Toast.makeText(this, "Popup (PiP) not available: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            } else {
                Toast.makeText(this, "Popup needs Android 8+", Toast.LENGTH_LONG).show();
            }
        });
        for (Button ob : new Button[]{ovPop, ovFit, ovRot, ovFs}) {
            ob.setAllCaps(false);
            ob.setTextSize(12);
            ob.setMinWidth(0);
            ob.setMinHeight(0);
            ob.setPadding(dp(10), dp(4), dp(10), dp(4));
            ov.addView(ob, new LinearLayout.LayoutParams(-2, dp(34)));
        }
        FrameLayout.LayoutParams ovLp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        ovLp.topMargin = dp(34);
        playerBox.addView(ov, ovLp);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button bSub = new Button(this);
        bSub.setText("Subscribe");
        bSub.setOnClickListener(v -> subscribeCurrent());
        Button bDl = new Button(this);
        bDl.setText("Download");
        bDl.setOnClickListener(v -> showDownloadDialog());
        Button bCast = new Button(this);
        bCast.setText("Cast");
        bCast.setOnClickListener(v -> showCastDialog());
        actions.addView(bSub, new LinearLayout.LayoutParams(0, -2, 1f));
        actions.addView(bDl, new LinearLayout.LayoutParams(0, -2, 1f));
        final Button bMore = new Button(this);
        bMore.setText("More \u25BE");
        actions.addView(bMore, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        Button bPl = new Button(this);
        bPl.setText("Add to playlist");
        bPl.setOnClickListener(v -> addToPlaylist());
        row2.addView(bCast, new LinearLayout.LayoutParams(0, -2, 1f));
        row2.addView(bPl, new LinearLayout.LayoutParams(0, -2, 1f));
        row2.setVisibility(View.GONE);
        bMore.setOnClickListener(v -> {
            boolean o = row2.getVisibility() != View.VISIBLE;
            row2.setVisibility(o ? View.VISIBLE : View.GONE);
            bMore.setText(o ? "More \u25B4" : "More \u25BE");
        });
        LinearLayout tb = new LinearLayout(this);
        tb.setOrientation(LinearLayout.HORIZONTAL);
        tbCc = new Button(this);
        tbCc.setText("CC");
        tbCc.setOnClickListener(v -> pickPlayCaption());
        tbQ = new Button(this);
        tbQ.setText("Quality");
        tbQ.setOnClickListener(v -> pickQuality());
        tbSp = new Button(this);
        tbSp.setText("1x");
        tbSp.setOnClickListener(v -> {
            speedIdx = (speedIdx + 1) % speeds.length;
            if (player != null) player.setPlaybackParameters(new androidx.media3.common.PlaybackParameters(speeds[speedIdx]));
            refreshToolbar();
        });
        Button tbList = new Button(this);
        tbList.setText("Queue");
        tbList.setOnClickListener(v -> showQueue());
        Button tbAu = new Button(this);
        tbAu.setText("Audio");
        tbAu.setOnClickListener(v -> pickAudioTrack());
        tb.addView(tbCc, new LinearLayout.LayoutParams(0, -2, 1f));
        tb.addView(tbAu, new LinearLayout.LayoutParams(0, -2, 1.1f));
        tb.addView(tbQ, new LinearLayout.LayoutParams(0, -2, 1.2f));
        tb.addView(tbSp, new LinearLayout.LayoutParams(0, -2, 1f));
        tb.addView(tbList, new LinearLayout.LayoutParams(0, -2, 1.2f));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        playerChan = new TextView(this);
        playerChan.setTextColor(Color.parseColor("#8AB4F8"));
        playerChan.setTextSize(14);
        playerChan.setSingleLine(true);
        playerChan.setEllipsize(android.text.TextUtils.TruncateAt.END);
        playerChan.setPadding(dp(10), dp(8), dp(10), dp(8));
        playerChan.setContentDescription("player channel link");
        playerChan.setOnClickListener(v -> {
            if (current != null) openChannelProfile(current.getUploaderUrl(), current.getUploaderName());
        });
        final Button tbFeed = new Button(this);
        tbFeed.setText("Feed list");
        tbFeed.setOnClickListener(v -> {
            if (lmode() == 1) setLayoutMode(0);
            panelOpen = !panelOpen;
            applyPlayerLayout();
        });
        final Button tbMode = new Button(this);
        tbMode.setText("Mode");
        tbMode.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Layout mode")
                .setItems(new String[]{"Immersive (default)", "Standard", "Browse"}, (d1, w1) -> setLayoutMode(w1)).show());
        LinearLayout ctlRow = new LinearLayout(this);
        ctlRow.setOrientation(LinearLayout.HORIZONTAL);
        for (Button cb : new Button[]{tbCc, tbAu, tbQ, tbSp, tbList, ovPop, ovFit, ovRot, ovFs, tbFeed, tbMode}) {
            if (cb.getParent() instanceof ViewGroup) ((ViewGroup) cb.getParent()).removeView(cb);
            cb.setAllCaps(false);
            cb.setTextSize(12);
            cb.setMinWidth(0);
            cb.setMinHeight(0);
            cb.setPadding(dp(10), dp(4), dp(10), dp(4));
            ctlRow.addView(cb, new LinearLayout.LayoutParams(-2, dp(34)));
        }
        ctlScroll = new android.widget.HorizontalScrollView(this);
        ctlScroll.setHorizontalScrollBarEnabled(false);
        ctlScroll.setBackgroundColor(Color.parseColor("#99000000"));
        ctlScroll.addView(ctlRow);
        ctlScroll.setVisibility(View.GONE);
        FrameLayout.LayoutParams cLp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        cLp.topMargin = dp(30);
        playerBox.addView(ctlScroll, cLp);
        ov.setVisibility(View.GONE);
        tb.setVisibility(View.GONE);
        TextView ctlToggle = new TextView(this);
        ctlToggle.setText("\u22EF");
        ctlToggle.setTextColor(Color.WHITE);
        ctlToggle.setTextSize(20);
        ctlToggle.setGravity(Gravity.CENTER);
        ctlToggle.setBackgroundColor(Color.parseColor("#66000000"));
        ctlToggle.setContentDescription("player controls");
        ctlToggle.setOnClickListener(v -> {
            if (ctlScroll.getVisibility() == View.VISIBLE) playerView.hideController();
            else playerView.showController();
        });
        playerBox.addView(ctlToggle, new FrameLayout.LayoutParams(dp(40), dp(30), Gravity.TOP | Gravity.END));
        playerView.setControllerShowTimeoutMs(3500);
        playerView.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener) vv ->
                ctlScroll.setVisibility(vv == View.VISIBLE ? View.VISIBLE : View.GONE));
        final android.view.GestureDetector gd = new android.view.GestureDetector(this, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(android.view.MotionEvent e1, android.view.MotionEvent e2, float vx, float vy) {
                if (e1 == null || e2 == null) return false;
                float dx = e2.getX() - e1.getX(), dy = e2.getY() - e1.getY();
                if (Math.abs(dx) < dp(120) || Math.abs(dx) < 2 * Math.abs(dy) || Math.abs(vx) < 800) return false;
                if (e1.getY() > playerView.getHeight() - dp(72)) return false;
                swipeVideo(dx < 0 ? 1 : -1);
                return true;
            }
        });
        playerView.setOnTouchListener((vv, ev) -> {
            gd.onTouchEvent(ev);
            return false;
        });
        box.addView(tb);
        box.addView(playerChan);
        box.addView(actions);
        box.addView(row2);
        playerActions = box;
        box.setVisibility(View.GONE);
        root.addView(playerBox, new LinearLayout.LayoutParams(-1, dp(240)));
        root.addView(box);
        rootView = root;
        feedHandle = new TextView(this);
        feedHandle.setGravity(Gravity.CENTER);
        feedHandle.setTextColor(Color.WHITE);
        feedHandle.setBackgroundColor(Color.parseColor("#1B2636"));
        feedHandle.setText("\u25B2 Feed  /  \u0627\u0644\u0641\u064A\u062F");
        feedHandle.setVisibility(View.GONE);
        final float[] y0 = new float[1];
        feedHandle.setOnTouchListener((vv, ev) -> {
            if (ev.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                y0[0] = ev.getRawY();
                return true;
            }
            if (ev.getAction() == android.view.MotionEvent.ACTION_UP) {
                float dy = ev.getRawY() - y0[0];
                boolean open = dy < -dp(24) ? true : dy > dp(24) ? false : !(lmode() == 2 || panelOpen);
                panelOpen = open;
                if (!open && lmode() == 2) setLayoutMode(0);
                else applyPlayerLayout();
            }
            return true;
        });
        root.addView(feedHandle, new LinearLayout.LayoutParams(-1, dp(36)));
        feedPanel = new LinearLayout(this);
        feedPanel.setOrientation(LinearLayout.VERTICAL);
        feedPanel.setVisibility(View.GONE);
        feedListView = new ListView(this);
        feedListView.setDividerHeight(0);
        panelAdapter = new ResultAdapter(panelData);
        feedListView.setAdapter(panelAdapter);
        feedListView.setOnItemClickListener((p, v, pos, id) -> {
            if (pos >= panelData.size()) return;
            skipBudget = 0;
            if (panelIsCtx && ctx.sourceType() != PlaybackContext.Source.GLOBAL_FEED) {
                ctx.moveTo(pos);
            } else {
                dropHiddenProfile();
                ctx.startGlobal(panelData, pos);
            }
            if (lmode() != 2) panelOpen = false;
            play(panelData.get(pos).url, panelData.get(pos).name);
            applyPlayerLayout();
        });
        feedPanel.addView(feedListView, new LinearLayout.LayoutParams(-1, -1));
        root.addView(feedPanel, new LinearLayout.LayoutParams(-1, 0, 1f));

        swipeHost = new SwipeBackLayout(this, root, new SwipeBackLayout.Host() {
            @Override
            public boolean canSwipe(android.view.MotionEvent ev) {
                swipeHost.configure(prefs.getInt("sb_dist_pct", 30) / 100f, prefs.getInt("sb_vel_dp", 800));
                if (fullscreen || playerBox == null) return false;
                if (playerBox.getVisibility() == View.VISIBLE) {
                    // on the video area only a swipe that starts at a screen edge goes back, so seeking, controls and
                    // swipe-between-videos stay as they were; everywhere else on the screen a swipe goes back
                    int[] loc = new int[2];
                    playerBox.getLocationOnScreen(loc);
                    float x = ev.getRawX(), y = ev.getRawY();
                    boolean onVideo = x >= loc[0] && x <= loc[0] + playerBox.getWidth() && y >= loc[1] && y <= loc[1] + playerBox.getHeight();
                    if (!onVideo) return true;
                    return x <= dp(32) || x >= getResources().getDisplayMetrics().widthPixels - dp(32);
                }
                return mode != 0;
            }

            @Override
            public void onSwipeBack() {
                if (playerBox.getVisibility() == View.VISIBLE) closePlayerScreen();
                else setMode(0);
            }
        });
        setContentView(swipeHost);
    }

    private LinearLayout rootView, feedPanel;
    private TextView feedHandle;
    private ListView feedListView;
    private android.widget.HorizontalScrollView ctlScroll;
    private ResultAdapter panelAdapter;
    private final List<Vid> panelData = new ArrayList<>();
    private boolean inPipMode = false, chromeHidden = false, sysHidden = false, panelOpen = false;
    private float vidAr = 16f / 9f;
    private Object hookedPlayer;
    private final java.util.HashMap<View, Integer> chromeSaved = new java.util.HashMap<>();

    /** 0 = Immersive (default), 1 = Standard, 2 = Browse. */
    private int lmode() {
        return prefs.getInt("lmode", 0);
    }

    private void setLayoutMode(int m) {
        prefs.edit().putInt("lmode", m).apply();
        if (m == 2) panelOpen = true;
        else if (m == 1) panelOpen = false;
        applyPlayerLayout();
    }

    private void setChrome(boolean show) {
        if (!show && !chromeHidden) {
            chromeSaved.clear();
            for (View v : chrome) chromeSaved.put(v, v.getVisibility());
            for (View v : chrome) v.setVisibility(View.GONE);
            if (dlBar != null) dlBar.setVisibility(View.GONE);
            chromeHidden = true;
        } else if (show && chromeHidden) {
            for (View v : chrome) {
                Integer o = chromeSaved.get(v);
                v.setVisibility(o == null ? View.VISIBLE : o);
            }
            if (dlBar != null) dlBar.setVisibility(mode == 4 && playerBox.getVisibility() != View.VISIBLE ? View.VISIBLE : View.GONE);
            chromeHidden = false;
        }
    }

    private void refreshPanelData() {
        panelData.clear();
        List<Vid> src = !feedAll.isEmpty() ? feedAll : (ctx.size() > 0 ? ctx.queue() : loadVids("history"));
        panelIsCtx = feedAll.isEmpty() && ctx.size() > 0;
        for (int i = 0; i < src.size() && i < 150; i++) panelData.add(src.get(i));
        panelAdapter.notifyDataSetChanged();
    }

    private void swipeVideo(int d) {
        if (ctx.size() == 0) {
            Toast.makeText(this, "No other video in the queue. Start a video from a list or the Feed panel.", Toast.LENGTH_SHORT).show();
            return;
        }
        Vid n = ctx.step(d);
        if (n == null) {
            if (d > 0 && ctx.sourceType() == PlaybackContext.Source.CHANNEL && ctx.hasMore()) {
                loadMoreChannel(() -> {
                    Vid m = ctx.step(1);
                    if (m != null) {
                        skipBudget = 0;
                        play(m.url, m.name);
                    } else {
                        endOfQueue();
                    }
                });
                return;
            }
            Toast.makeText(this, d > 0 ? (ctx.sourceType() == PlaybackContext.Source.CHANNEL ? "End of this channel's videos" : "Last video in the queue") : "First video in the queue", Toast.LENGTH_SHORT).show();
            return;
        }
        skipBudget = 0;
        play(n.url, n.name);
    }

    /** Called when a video ends. Channel context stays in the channel; feed context follows the feed order. */
    private void autoAdvance() {
        ctx.setAutoplayEnabled(prefs.getBoolean("autonext", true));
        if (!ctx.autoplayEnabled()) return;
        Vid n = ctx.nextForAutoplay();
        if (n != null) {
            skipBudget = 3;
            play(n.url, n.name);
            return;
        }
        if (ctx.sourceType() == PlaybackContext.Source.CHANNEL && ctx.hasMore()) {
            loadMoreChannel(() -> {
                Vid m = ctx.nextForAutoplay();
                if (m != null) {
                    skipBudget = 3;
                    play(m.url, m.name);
                } else {
                    endOfQueue();
                }
            });
            return;
        }
        endOfQueue();
    }

    private void endOfQueue() {
        if (ctx.sourceType() == PlaybackContext.Source.CHANNEL) {
            Toast.makeText(this, "End of this channel's videos", Toast.LENGTH_SHORT).show();
        } else if (ctx.size() > 1) {
            Toast.makeText(this, "End of the queue", Toast.LENGTH_SHORT).show();
        }
    }

    /** Loads the next page of the source channel into the queue (once at a time, only for the current context). */
    private void loadMoreChannel(final Runnable done) {
        if (ctxLoading || ctxTab == null || ctxNext == null || ctx.sourceType() != PlaybackContext.Source.CHANNEL) return;
        ctxLoading = true;
        final int gen = ctx.generation();
        final org.schabi.newpipe.extractor.linkhandler.ListLinkHandler tab = ctxTab;
        final org.schabi.newpipe.extractor.Page np = ctxNext;
        status.setText("Loading more channel videos...");
        io.execute(() -> {
            final List<Vid> add = new ArrayList<>();
            org.schabi.newpipe.extractor.Page nn = null;
            boolean ok = true;
            try {
                org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage<InfoItem> pg =
                        ChannelTabInfo.getMoreItems(ServiceList.YouTube, tab, np);
                for (InfoItem it : pg.getItems()) {
                    if (it instanceof StreamInfoItem) add.add(Vid.of((StreamInfoItem) it));
                }
                nn = pg.getNextPage();
            } catch (Throwable e) {
                android.util.Log.w("Mawj", "channel queue page failed: " + e);
                ok = false;
            }
            final org.schabi.newpipe.extractor.Page fnn = nn;
            final boolean fok = ok;
            runOnUiThread(() -> {
                ctxLoading = false;
                if (gen != ctx.generation()) return;
                ctxNext = fok ? fnn : null;
                ctx.appendPage(add, ctxNext != null);
                done.run();
            });
        });
    }

    private void dropHiddenProfile() {
        ProfileScreen h = hiddenProfile;
        hiddenProfile = null;
        if (h != null) h.dlg.dismiss();
    }

    private void hookVideoSize() {
        if (player == null || hookedPlayer == player) return;
        hookedPlayer = player;
        player.addListener(new Player.Listener() {
            @Override
            public void onVideoSizeChanged(androidx.media3.common.VideoSize vs) {
                if (vs.width > 0 && vs.height > 0) {
                    vidAr = vs.width * vs.pixelWidthHeightRatio / vs.height;
                    runOnUiThread(() -> applyPlayerLayout());
                }
            }
        });
        androidx.media3.common.VideoSize now = player.getVideoSize();
        if (now.width > 0 && now.height > 0) vidAr = now.width * now.pixelWidthHeightRatio / now.height;
    }

    @SuppressWarnings("deprecation")
    private void applyPlayerLayout() {
        if (playerBox == null || rootView == null || feedPanel == null) return;
        boolean vis = playerBox.getVisibility() == View.VISIBLE;
        boolean land = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        int lm = lmode();
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) playerBox.getLayoutParams();
        View decor = getWindow().getDecorView();
        boolean wantSys = vis && (fullscreen || land) && !inPipMode;
        if (wantSys) {
            decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            sysHidden = true;
        } else if (sysHidden) {
            decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
            sysHidden = false;
        }
        if (!vis) {
            setChrome(true);
            playerActions.setVisibility(View.GONE);
            feedHandle.setVisibility(View.GONE);
            feedPanel.setVisibility(View.GONE);
            rootView.setPadding(dp(8), dp(28), dp(8), dp(8));
            return;
        }
        if (inPipMode || fullscreen || land) {
            setChrome(false);
            playerActions.setVisibility(View.GONE);
            feedHandle.setVisibility(View.GONE);
            feedPanel.setVisibility(View.GONE);
            rootView.setPadding(0, 0, 0, 0);
            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            playerBox.setLayoutParams(lp);
            return;
        }
        rootView.setPadding(0, dp(28), 0, 0);
        setChrome(lm == 1);
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        float frac = lm == 0 ? 0.62f : lm == 1 ? 0.42f : 0.32f;
        int maxH = (int) (dm.heightPixels * frac);
        int h = (int) (dm.widthPixels / vidAr);
        h = Math.max(Math.min(h, maxH), Math.min(dp(160), maxH));
        lp.height = h;
        playerBox.setLayoutParams(lp);
        playerActions.setVisibility(lm == 1 && current != null ? View.VISIBLE : View.GONE);
        boolean open = lm == 2 || (lm == 0 && panelOpen);
        feedHandle.setVisibility(lm == 1 ? View.GONE : View.VISIBLE);
        feedHandle.setText((open ? "\u25BC Feed  /  \u0627\u0644\u0641\u064A\u062F" : "\u25B2 Feed  /  \u0627\u0644\u0641\u064A\u062F"));
        feedPanel.setVisibility(open ? View.VISIBLE : View.GONE);
        if (open) refreshPanelData();
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        applyPlayerLayout();
    }

    private void handleIntent() {
        android.content.Intent i = getIntent();
        if (i == null) return;
        String t = null;
        if (android.content.Intent.ACTION_SEND.equals(i.getAction())) {
            t = i.getStringExtra(android.content.Intent.EXTRA_TEXT);
        } else if (i.getData() != null) {
            t = i.getData().toString();
        }
        if (t != null) {
            input.setText(t);
            go();
        }
    }

    private void hideKeyboard() {
        InputMethodManager m = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (m != null) m.hideSoftInputFromWindow(input.getWindowToken(), 0);
    }

    private void go() {
        final String q = input.getText().toString().trim();
        if (q.isEmpty()) return;
        hideKeyboard();
        if (q.contains("youtube.com/@") || q.contains("youtube.com/channel/") || q.contains("youtube.com/c/")) {
            subscribeUrl(q);
            return;
        }
        if (q.contains("youtu.be/") || q.contains("youtube.com/")) {
            dropHiddenProfile();
            ctx.startStandalone(q);
            skipBudget = 0;
            play(q, q);
            return;
        }
        setModeQuiet(0);
        status.setText("Searching...");
        io.execute(() -> {
            try {
                SearchInfo si = SearchInfo.getInfo(ServiceList.YouTube,
                        ServiceList.YouTube.getSearchQHFactory().fromQuery(q,
                                Collections.singletonList(YoutubeSearchQueryHandlerFactory.VIDEOS), ""));
                final List<StreamInfoItem> out = new ArrayList<>();
                for (InfoItem it : si.getRelatedItems()) {
                    if (it instanceof StreamInfoItem) out.add((StreamInfoItem) it);
                }
                runOnUiThread(() -> {
                    searchAll.clear();
                    searchAll.addAll(Vid.dedupe(vids(out)));
                    listKind = "search";
                    applySort();
                    status.setText(searchAll.size() + " results");
                });
            } catch (Throwable e) {
                runOnUiThread(() -> status.setText("Search failed: " + e));
            }
        });
    }

    private void play(final String url, final String name) {
        hideKeyboard();
        status.setText("Loading stream...");
        io.execute(() -> {
            try {
                final StreamInfo s = StreamInfo.getInfo(ServiceList.YouTube, url);
                runOnUiThread(() -> startPlayer(s));
            } catch (Throwable e) {
                runOnUiThread(() -> {
                    if (skipBudget > 0 && ctx.size() > 0) {
                        skipBudget--;
                        ctx.markFailed(url);
                        Vid nx = ctx.nextForAutoplay();
                        if (nx != null) {
                            Toast.makeText(this, "Skipped an unavailable video", Toast.LENGTH_SHORT).show();
                            play(nx.url, nx.name);
                            return;
                        }
                    }
                    status.setText("Could not load: " + e);
                    Toast.makeText(this, "Could not load: " + e, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    static String dbg(String u) {
        int i = u.indexOf("c=");
        String c = "?";
        if (i >= 0) {
            int e = u.indexOf('&', i);
            c = e < 0 ? u.substring(i + 2) : u.substring(i + 2, e);
        }
        return "[client " + c + (u.contains("clen=") ? ", clen" : ", no-clen") + "]";
    }

    static String uaFor(String url) {
        if (url.contains("c=ANDROID")) return "com.google.android.youtube/19.28.35 (Linux; U; Android 14; GB) gzip";
        if (url.contains("c=IOS")) return "com.google.ios.youtube/19.45.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)";
        return AppDownloader.USER_AGENT;
    }

    private ProgressiveMediaSource.Factory pfFor(final String url) {
        DefaultHttpDataSource.Factory f = new DefaultHttpDataSource.Factory()
                .setUserAgent(uaFor(url))
                .setAllowCrossProtocolRedirects(true);
        androidx.media3.datasource.ResolvingDataSource.Factory r =
                new androidx.media3.datasource.ResolvingDataSource.Factory(f, spec -> {
                    String u = spec.uri.toString();
                    int ci = u.indexOf("clen=");
                    if (ci < 0 || u.contains("range=") || !u.contains("googlevideo.com")) return spec;
                    int e = u.indexOf('&', ci);
                    String num = e < 0 ? u.substring(ci + 5) : u.substring(ci + 5, e);
                    long clen;
                    try {
                        clen = Long.parseLong(num);
                    } catch (NumberFormatException ex) {
                        return spec;
                    }
                    long end = clen - 1;
                    if (spec.length != androidx.media3.common.C.LENGTH_UNSET) {
                        end = Math.min(end, spec.position + spec.length - 1);
                    }
                    if (spec.position > end) return spec;
                    return spec.buildUpon()
                            .setUri(Uri.parse(u + "&range=" + spec.position + "-" + end))
                            .setPosition(0)
                            .setLength(androidx.media3.common.C.LENGTH_UNSET)
                            .build();
                });
        return new ProgressiveMediaSource.Factory(r);
    }

    private void startPlayer(StreamInfo s) {
        playingUrl = s.getUrl();
        DefaultHttpDataSource.Factory dsf = new DefaultHttpDataSource.Factory()
                .setUserAgent(AppDownloader.USER_AGENT)
                .setAllowCrossProtocolRedirects(true);

        VideoStream bestVideoOnly = null;
        for (VideoStream v : s.getVideoOnlyStreams()) {
            if (v.getFormat() == MediaFormat.MPEG_4 && v.getHeight() <= maxHeight()
                    && (bestVideoOnly == null || v.getHeight() > bestVideoOnly.getHeight())) {
                bestVideoOnly = v;
            }
        }
        AudioStream bestAudio = AudioPick.pick(s.getAudioStreams(), audioTrackFor(s.getUrl()));
        VideoStream bestMuxed = null;
        for (VideoStream v : s.getVideoStreams()) {
            if (bestMuxed == null || v.getHeight() > bestMuxed.getHeight()) bestMuxed = v;
        }

        MediaSource src = null;
        String how = "";
        if (bestVideoOnly != null && bestAudio != null) {
            src = new MergingMediaSource(
                    pfFor(bestVideoOnly.getContent()).createMediaSource(MediaItem.fromUri(bestVideoOnly.getContent())),
                    pfFor(bestAudio.getContent()).createMediaSource(MediaItem.fromUri(bestAudio.getContent())));
            how = bestVideoOnly.getHeight() + "p video+audio " + dbg(bestVideoOnly.getContent());
        } else if (bestMuxed != null) {
            src = pfFor(bestMuxed.getContent()).createMediaSource(MediaItem.fromUri(bestMuxed.getContent()));
            how = bestMuxed.getHeight() + "p " + dbg(bestMuxed.getContent());
        } else if (bestAudio != null) {
            src = pfFor(bestAudio.getContent()).createMediaSource(MediaItem.fromUri(bestAudio.getContent()));
            how = "audio only";
        } else if (s.getHlsUrl() != null && !s.getHlsUrl().isEmpty()) {
            src = new HlsMediaSource.Factory(dsf).createMediaSource(MediaItem.fromUri(s.getHlsUrl()));
            how = "HLS";
        }
        if (bestAudio != null && how.contains("video+audio")) how += " | audio " + AudioPick.label(bestAudio);
        if (src != null && playSub != null && playSubUrl != null && playSubUrl.equals(s.getUrl())) {
            String sfx = playSub.getFormat().getSuffix();
            String mt = "vtt".equals(sfx) ? "text/vtt" : "ttml".equals(sfx) ? "application/ttml+xml" : null;
            if (mt != null) {
                androidx.media3.common.MediaItem.SubtitleConfiguration sc =
                        new androidx.media3.common.MediaItem.SubtitleConfiguration.Builder(Uri.parse(playSub.getContent()))
                                .setMimeType(mt).setLanguage(playSub.getLanguageTag())
                                .setSelectionFlags(androidx.media3.common.C.SELECTION_FLAG_DEFAULT).build();
                src = new MergingMediaSource(src,
                        new androidx.media3.exoplayer.source.SingleSampleMediaSource.Factory(dsf)
                                .createMediaSource(sc, androidx.media3.common.C.TIME_UNSET));
                how += " +CC " + playSub.getLanguageTag();
            } else {
                how += " (caption format " + sfx + " can't be shown in player)";
            }
        }
        if (src == null) {
            status.setText("No playable stream found for this video.");
            return;
        }
        player = PlayerHolder.get(this);
        if (listener != null) player.removeListener(listener);
        listener = new Player.Listener() {
            @Override
            public void onPlayerError(PlaybackException error) {
                Throwable c = error.getCause();
                status.setText("Playback error: " + error.getErrorCodeName()
                        + (c != null ? " / " + c : ""));
            }

            @Override
            public void onIsPlayingChanged(boolean playing) {
                if (playing) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }

            @Override
            public void onPlaybackStateChanged(int st) {
                if (st == Player.STATE_BUFFERING) status.setText("Buffering...");
                else if (st == Player.STATE_READY) status.setText("Playing: " + playerTitle.getText());
                else if (st == Player.STATE_ENDED) autoAdvance();
            }
        };
        skipBudget = 0;
        player.addListener(listener);
        playerView.setPlayer(player);
        PlayerHolder.title = s.getName();
        PlayerHolder.uploader = s.getUploaderName() == null ? "" : s.getUploaderName();
        player.setMediaSource(src);
        player.prepare();
        if (resumeMs > 0) {
            player.seekTo(resumeMs);
            resumeMs = 0;
        }
        player.setPlaybackParameters(new androidx.media3.common.PlaybackParameters(speeds[speedIdx]));
        player.setPlayWhenReady(true);
        PlayerHolder.title = s.getName();
        PlayerHolder.uploader = s.getUploaderName() == null ? "" : s.getUploaderName();
        startPlaybackService();
        playerTitle.setText(s.getName());
        current = s;
        playerChan.setText(s.getUploaderName() == null || s.getUploaderName().isEmpty() ? "" : "\u2197 " + s.getUploaderName());
        refreshToolbar();
        addHistory(Vid.of(s));
        hookVideoSize();
        playerBox.setVisibility(View.VISIBLE);
        applyPlayerLayout();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        status.setText("Playing (" + how + "): " + s.getName());
    }

    private void startPlaybackService() {
        try {
            android.content.Intent i = new android.content.Intent(this, PlaybackService.class);
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
        } catch (Throwable e) {
            status.setText("Background service could not start: " + e);
        }
    }

    private void releasePlayer() {
        if (player != null && listener != null) player.removeListener(listener);
        listener = null;
        player = null;
        stopService(new android.content.Intent(this, PlaybackService.class));
        PlayerHolder.release();
    }

    @Override
    public void onBackPressed() {
        if (fullscreen) {
            toggleFullscreen();
            return;
        }
        if (playerBox.getVisibility() == View.VISIBLE) {
            closePlayerScreen();
        } else if (mode != 0) {
            setMode(0);
        } else {
            super.onBackPressed();
        }
    }

    /** Back / swipe on the player screen: hides the player UI and keeps the video playing as audio in the background service. */
    private void closePlayerScreen() {
        playerBox.setVisibility(View.GONE);
        playerActions.setVisibility(View.GONE);
        applyPlayerLayout();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    /** Brings the hidden player screen back while the same video keeps playing. */
    private void showPlayerScreen() {
        if (player == null || playerBox.getVisibility() == View.VISIBLE) return;
        playerView.setPlayer(player);
        playerBox.setVisibility(View.VISIBLE);
        applyPlayerLayout();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (player != null) {
            player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                    .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_VIDEO, false).build());
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (player != null) {
            boolean pip = android.os.Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode();
            if (!pip) {
                if (!prefs.getBoolean("bg", true)) {
                    player.pause();
                } else {
                    // Audio keeps playing; stop decoding video while nothing is visible.
                    player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_VIDEO, true).build());
                }
            }
        }
    }

    @Override
    protected void onDestroy() {
        if (player != null && listener != null) player.removeListener(listener);
        if (player == null || !player.getPlayWhenReady()) releasePlayer();
        if (hasActiveDownloads()) io.shutdown();
        else io.shutdownNow();
        super.onDestroy();
    }

    private void setModeQuiet(int m) {
        mode = m;
        refreshSortBar();
        kioskReq++;
        if (liveTabs != null) liveTabs.setVisibility(View.GONE);
        if (retryBtn != null) retryBtn.setVisibility(View.GONE);
        if (feedBar != null) feedBar.setVisibility(m == 1 ? View.VISIBLE : View.GONE);
        if (dlBar != null) dlBar.setVisibility(m == 4 && playerBox.getVisibility() != View.VISIBLE ? View.VISIBLE : View.GONE);
        list.setAdapter(m >= 2 ? subAdapterGet() : adapter);
    }

    private ArrayAdapter<String> subAdapterGet() {
        if (subAdapter == null) {
            subAdapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, subLabels) {
                @Override
                public View getView(int pos, View cv, ViewGroup parent) {
                    TextView tv = (TextView) super.getView(pos, cv, parent);
                    tv.setTextColor(Color.WHITE);
                    return tv;
                }
            };
        }
        return subAdapter;
    }

    private void setMode(int m) {
        setModeQuiet(m);
        if (m == 0) {
            status.setText("Type a search or paste a YouTube link.");
        } else if (m == 1) {
            loadFeed();
        } else {
            showSubs();
        }
    }

    private void loadSubs() {
        subs.clear();
        try {
            JSONArray a = new JSONArray(prefs.getString("subs", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                subs.add(new String[]{o.getString("url"), o.getString("name")});
            }
        } catch (Exception ignored) {
        }
    }

    private void saveSubs() {
        try {
            JSONArray a = new JSONArray();
            for (String[] s : subs) {
                JSONObject o = new JSONObject();
                o.put("url", s[0]);
                o.put("name", s[1]);
                a.put(o);
            }
            prefs.edit().putString("subs", a.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    static String cid(String u) {
        if (u == null) return "";
        int i = u.indexOf("/channel/");
        if (i < 0) return u;
        String r = u.substring(i + 9);
        int e = 0;
        while (e < r.length() && "/?#".indexOf(r.charAt(e)) < 0) e++;
        return r.substring(0, e);
    }

    private boolean isSubscribed(String url) {
        for (String[] s : subs) if (s[0].equals(url) || cid(s[0]).equals(cid(url))) return true;
        return false;
    }

    private void removeSubUrl(String url) {
        java.util.Iterator<String[]> itr = subs.iterator();
        while (itr.hasNext()) {
            String[] x = itr.next();
            if (x[0].equals(url) || cid(x[0]).equals(cid(url))) itr.remove();
        }
        saveSubs();
        if (mode == 2) showSubs();
    }

    private void showSubs() {
        subLabels.clear();
        for (String[] s : subs) subLabels.add(s[1]);
        subAdapterGet().notifyDataSetChanged();
        status.setText(subs.isEmpty()
                ? "No subscriptions yet. Open a video and tap Subscribe, or paste a channel link."
                : subs.size() + " subscriptions. Tap to open, long-press to unsubscribe.");
    }

    private void subscribeCurrent() {
        if (current == null || current.getUploaderUrl() == null || current.getUploaderUrl().isEmpty()) {
            Toast.makeText(this, "Channel not available", Toast.LENGTH_SHORT).show();
            return;
        }
        String u = current.getUploaderUrl();
        if (isSubscribed(u)) {
            Toast.makeText(this, "Already subscribed", Toast.LENGTH_SHORT).show();
            return;
        }
        subs.add(new String[]{u, current.getUploaderName()});
        saveSubs();
        Toast.makeText(this, "Subscribed to " + current.getUploaderName(), Toast.LENGTH_SHORT).show();
    }

    private void subscribeUrl(final String url) {
        status.setText("Loading channel...");
        io.execute(() -> {
            try {
                ChannelInfo ci = ChannelInfo.getInfo(ServiceList.YouTube, url);
                final String u = ci.getUrl();
                final String n = ci.getName();
                runOnUiThread(() -> {
                    if (!isSubscribed(u)) {
                        subs.add(new String[]{u, n});
                        saveSubs();
                    }
                    setModeQuiet(2);
                    showSubs();
                    status.setText("Subscribed to " + n);
                });
            } catch (Throwable e) {
                runOnUiThread(() -> status.setText("Channel failed: " + e));
            }
        });
    }

    private List<StreamInfoItem> channelVideos(String url, int max) throws Exception {
        ChannelInfo ci = ChannelInfo.getInfo(ServiceList.YouTube, url);
        List<StreamInfoItem> out = new ArrayList<>();
        ListLinkHandler pick = null;
        for (ListLinkHandler h : ci.getTabs()) {
            if (h.getContentFilters().contains("videos")) {
                pick = h;
                break;
            }
        }
        if (pick == null && !ci.getTabs().isEmpty()) pick = ci.getTabs().get(0);
        if (pick == null) return out;
        ChannelTabInfo ti = ChannelTabInfo.getInfo(ServiceList.YouTube, pick);
        for (InfoItem it : ti.getRelatedItems()) {
            if (it instanceof StreamInfoItem) {
                out.add((StreamInfoItem) it);
                if (out.size() >= max) break;
            }
        }
        return out;
    }

    private void openChannel(final String url, final String name) {
        status.setText("Loading " + name + "...");
        io.execute(() -> {
            try {
                final List<StreamInfoItem> v = channelVideos(url, 30);
                runOnUiThread(() -> {
                    setModeQuiet(0);
                    items.clear();
                    items.addAll(vids(v));
                    listKind = "channel";
                    adapter.notifyDataSetChanged();
                    status.setText(name + ": " + v.size() + " videos");
                });
            } catch (Throwable e) {
                runOnUiThread(() -> status.setText("Channel failed: " + e));
            }
        });
    }

    private android.app.Dialog profileDlg;

    private void loadInto(final ImageView iv, final String u) {
        if (u == null || u.isEmpty()) return;
        iv.setTag(u);
        io.execute(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                InputStream in = c.getInputStream();
                final Bitmap bm = BitmapFactory.decodeStream(in);
                in.close();
                runOnUiThread(() -> {
                    if (bm != null && u.equals(iv.getTag())) {
                        iv.setImageBitmap(bm);
                        iv.setVisibility(View.VISIBLE);
                    }
                });
            } catch (Throwable ignored) {
            }
        });
    }

    /** Opens the channel profile as a full-screen page over the current screen, so the list and scroll position underneath stay as they were. */
    private void openChannelProfile(final String url, final String nameHint) {
        if (url == null || url.isEmpty()) {
            Toast.makeText(this, "Channel not available", Toast.LENGTH_SHORT).show();
            return;
        }
        if (profileDlg != null && profileDlg.isShowing()) return;
        if (hiddenProfile != null) {
            String cid = PlaybackContext.channelIdOf(url);
            if (url.equals(hiddenProfile.url) || (cid != null && cid.equals(ctx.sourceChannelId()))) {
                hiddenProfile.dlg.show();
                return;
            }
            dropHiddenProfile();
        }
        new ProfileScreen(url, nameHint == null ? "" : nameHint);
    }

    private class ProfileScreen {
        final String url;
        final android.app.Dialog dlg;
        final ListView lv;
        final List<Vid> vl = new ArrayList<>();
        final ResultAdapter ad;
        final TextView tName, tSubs, tDesc, tStatus;
        final ImageView banner, avatar;
        final Button bSub, bRetry;
        ChannelInfo ci;
        org.schabi.newpipe.extractor.linkhandler.ListLinkHandler tab;
        org.schabi.newpipe.extractor.Page next;
        boolean busy;

        ProfileScreen(String url, String nameHint) {
            this.url = url;
            dlg = new android.app.Dialog(MainActivity.this, android.R.style.Theme_Material_NoActionBar_Fullscreen);
            LinearLayout rt = new LinearLayout(MainActivity.this);
            rt.setOrientation(LinearLayout.VERTICAL);
            rt.setBackgroundColor(Color.parseColor("#121212"));
            rt.setPadding(0, dp(24), 0, 0);
            LinearLayout bar = new LinearLayout(MainActivity.this);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setBackgroundColor(Color.parseColor("#E53935"));
            Button back = new Button(MainActivity.this);
            back.setText("\u2190");
            back.setTextColor(Color.WHITE);
            back.setBackgroundColor(Color.TRANSPARENT);
            back.setContentDescription("Back");
            back.setOnClickListener(v -> dlg.dismiss());
            bar.addView(back, new LinearLayout.LayoutParams(dp(56), -2));
            TextView tt = new TextView(MainActivity.this);
            tt.setText("Channel / \u0627\u0644\u0642\u0646\u0627\u0629");
            tt.setTextColor(Color.WHITE);
            tt.setTextSize(16);
            bar.addView(tt);
            rt.addView(bar, new LinearLayout.LayoutParams(-1, dp(48)));

            lv = new ListView(MainActivity.this);
            lv.setDividerHeight(0);
            LinearLayout head = new LinearLayout(MainActivity.this);
            head.setOrientation(LinearLayout.VERTICAL);
            banner = new ImageView(MainActivity.this);
            banner.setScaleType(ImageView.ScaleType.CENTER_CROP);
            banner.setVisibility(View.GONE);
            head.addView(banner, new LinearLayout.LayoutParams(-1, dp(100)));
            LinearLayout who = new LinearLayout(MainActivity.this);
            who.setGravity(Gravity.CENTER_VERTICAL);
            who.setPadding(dp(12), dp(12), dp(12), dp(4));
            avatar = new ImageView(MainActivity.this);
            avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
            avatar.setBackgroundColor(Color.DKGRAY);
            who.addView(avatar, new LinearLayout.LayoutParams(dp(72), dp(72)));
            tName = new TextView(MainActivity.this);
            tName.setText(nameHint);
            tName.setTextColor(Color.WHITE);
            tName.setTextSize(20);
            tName.setMaxLines(2);
            tName.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tName.setPadding(dp(12), 0, 0, 0);
            tName.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
            tName.setTextAlignment(View.TEXT_ALIGNMENT_TEXT_START);
            who.addView(tName, new LinearLayout.LayoutParams(0, -2, 1f));
            head.addView(who);
            tSubs = new TextView(MainActivity.this);
            tSubs.setTextColor(Color.LTGRAY);
            tSubs.setPadding(dp(12), dp(2), dp(12), dp(2));
            tSubs.setVisibility(View.GONE);
            head.addView(tSubs);
            tDesc = new TextView(MainActivity.this);
            tDesc.setTextColor(Color.LTGRAY);
            tDesc.setTextSize(13);
            tDesc.setMaxLines(3);
            tDesc.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tDesc.setPadding(dp(12), dp(4), dp(12), dp(4));
            tDesc.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
            tDesc.setTextAlignment(View.TEXT_ALIGNMENT_TEXT_START);
            tDesc.setVisibility(View.GONE);
            tDesc.setOnClickListener(v -> tDesc.setMaxLines(tDesc.getMaxLines() == 3 ? 40 : 3));
            head.addView(tDesc);
            bSub = new Button(MainActivity.this);
            bSub.setText("Subscribe");
            bSub.setEnabled(false);
            bSub.setOnClickListener(v -> toggleSub());
            head.addView(bSub, new LinearLayout.LayoutParams(-1, -2));
            TextView note = new TextView(MainActivity.this);
            note.setText("Local follow saved in this app, not a YouTube subscription. / \u0645\u062A\u0627\u0628\u0639\u0629 \u0645\u062D\u0644\u064A\u0629 \u062F\u0627\u062E\u0644 \u0627\u0644\u062A\u0637\u0628\u064A\u0642 (\u0644\u064A\u0633\u062A \u0627\u0634\u062A\u0631\u0627\u0643\u064B\u0627 \u0641\u064A \u064A\u0648\u062A\u064A\u0648\u0628).");
            note.setTextColor(Color.GRAY);
            note.setTextSize(11);
            note.setPadding(dp(12), dp(2), dp(12), dp(8));
            head.addView(note);
            tStatus = new TextView(MainActivity.this);
            tStatus.setTextColor(Color.LTGRAY);
            tStatus.setPadding(dp(12), dp(8), dp(12), dp(8));
            head.addView(tStatus);
            bRetry = new Button(MainActivity.this);
            bRetry.setText("Retry / \u0625\u0639\u0627\u062F\u0629 \u0627\u0644\u0645\u062D\u0627\u0648\u0644\u0629");
            bRetry.setVisibility(View.GONE);
            bRetry.setOnClickListener(v -> load());
            head.addView(bRetry, new LinearLayout.LayoutParams(-1, -2));
            lv.addHeaderView(head, null, false);
            ad = new ResultAdapter(vl);
            lv.setAdapter(ad);
            lv.setOnItemClickListener((p, v, pos, id) -> {
                int i = pos - lv.getHeaderViewsCount();
                if (i < 0 || i >= vl.size()) return;
                Vid pick = vl.get(i);
                ctx.startChannel(ci != null && ci.getId() != null ? ci.getId() : PlaybackContext.channelIdOf(url), vl, i, next != null);
                ctxTab = tab;
                ctxNext = next;
                skipBudget = 0;
                if (hiddenProfile != null && hiddenProfile != ProfileScreen.this) dropHiddenProfile();
                hiddenProfile = ProfileScreen.this;
                dlg.hide();
                play(pick.url, pick.name);
            });
            lv.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
                @Override
                public void onScrollStateChanged(android.widget.AbsListView v, int st) {
                }

                @Override
                public void onScroll(android.widget.AbsListView v, int first, int visible, int total) {
                    if (next != null && !busy && total > 0 && first + visible >= total - 3) more();
                }
            });
            rt.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1f));
            dlg.setContentView(rt);
            dlg.setOnDismissListener(d -> {
                if (profileDlg == dlg) profileDlg = null;
                if (hiddenProfile != null && hiddenProfile.dlg == dlg) hiddenProfile = null;
            });
            profileDlg = dlg;
            dlg.show();
            load();
        }

        void refreshSub() {
            bSub.setText(ci != null && isSubscribed(ci.getUrl()) ? "Unsubscribe" : "Subscribe");
        }

        void toggleSub() {
            if (ci == null) return;
            String u = ci.getUrl();
            if (isSubscribed(u)) {
                removeSubUrl(u);
            } else {
                subs.add(new String[]{u, ci.getName()});
                saveSubs();
                if (mode == 2) showSubs();
            }
            refreshSub();
        }

        void load() {
            tStatus.setVisibility(View.VISIBLE);
            tStatus.setText("Loading channel...");
            bRetry.setVisibility(View.GONE);
            io.execute(() -> {
                try {
                    final ChannelInfo c = ChannelInfo.getInfo(ServiceList.YouTube, url);
                    org.schabi.newpipe.extractor.linkhandler.ListLinkHandler pick = null;
                    for (org.schabi.newpipe.extractor.linkhandler.ListLinkHandler h : c.getTabs()) {
                        if (h.getContentFilters().contains("videos")) {
                            pick = h;
                            break;
                        }
                    }
                    if (pick == null && !c.getTabs().isEmpty()) pick = c.getTabs().get(0);
                    final List<Vid> first = new ArrayList<>();
                    org.schabi.newpipe.extractor.Page np = null;
                    if (pick != null) {
                        ChannelTabInfo ti = ChannelTabInfo.getInfo(ServiceList.YouTube, pick);
                        for (InfoItem it : ti.getRelatedItems()) {
                            if (it instanceof StreamInfoItem) first.add(Vid.of((StreamInfoItem) it));
                        }
                        np = ti.getNextPage();
                    }
                    final org.schabi.newpipe.extractor.linkhandler.ListLinkHandler ptab = pick;
                    final org.schabi.newpipe.extractor.Page pnp = np;
                    runOnUiThread(() -> {
                        if (!dlg.isShowing()) return;
                        ci = c;
                        tab = ptab;
                        next = pnp;
                        tName.setText(c.getName());
                        if (c.getSubscriberCount() >= 0) {
                            tSubs.setText(String.format(Locale.getDefault(), "%,d subscribers", c.getSubscriberCount()));
                            tSubs.setVisibility(View.VISIBLE);
                        }
                        String d = c.getDescription();
                        if (d != null && !d.trim().isEmpty()) {
                            tDesc.setText(d.trim());
                            tDesc.setVisibility(View.VISIBLE);
                        }
                        if (!c.getAvatars().isEmpty()) loadInto(avatar, c.getAvatars().get(0).getUrl());
                        if (!c.getBanners().isEmpty()) loadInto(banner, c.getBanners().get(0).getUrl());
                        bSub.setEnabled(true);
                        refreshSub();
                        vl.clear();
                        vl.addAll(Vid.dedupe(first));
                        ad.notifyDataSetChanged();
                        if (vl.isEmpty()) {
                            tStatus.setText("No videos available for this channel.");
                        } else {
                            tStatus.setVisibility(View.GONE);
                        }
                    });
                } catch (Throwable e) {
                    android.util.Log.w("Mawj", "channel profile failed: " + e);
                    runOnUiThread(() -> {
                        if (!dlg.isShowing()) return;
                        tStatus.setText("Could not load this channel (" + (online() ? "YouTube or network error" : "no internet connection") + "). Press Retry.");
                        bRetry.setVisibility(View.VISIBLE);
                    });
                }
            });
        }

        void more() {
            if (next == null || tab == null) return;
            busy = true;
            final org.schabi.newpipe.extractor.Page np = next;
            io.execute(() -> {
                try {
                    org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage<InfoItem> pg =
                            ChannelTabInfo.getMoreItems(ServiceList.YouTube, tab, np);
                    final List<Vid> add = new ArrayList<>();
                    for (InfoItem it : pg.getItems()) {
                        if (it instanceof StreamInfoItem) add.add(Vid.of((StreamInfoItem) it));
                    }
                    final org.schabi.newpipe.extractor.Page nn = pg.getNextPage();
                    runOnUiThread(() -> {
                        if (!dlg.isShowing()) return;
                        List<Vid> all = new ArrayList<>(vl);
                        all.addAll(add);
                        vl.clear();
                        vl.addAll(Vid.dedupe(all));
                        next = nn;
                        busy = false;
                        ad.notifyDataSetChanged();
                    });
                } catch (Throwable e) {
                    android.util.Log.w("Mawj", "channel page failed: " + e);
                    runOnUiThread(() -> {
                        next = null;
                        busy = false;
                    });
                }
            });
        }
    }

    private LinearLayout feedBar;
    private Button bFfChan, bFfOrder, bFfWatch;
    private List<Vid> feedAll = new ArrayList<>();

    private String ffChan() {
        String c = prefs.getString("ff_chan", "");
        return c.isEmpty() ? null : c;
    }

    private int ffOrder() {
        return prefs.getInt("ff_order", FeedFilter.NEWEST);
    }

    private int ffWatch() {
        return prefs.getInt("ff_watch", FeedFilter.WATCH_ALL);
    }

    private void updateFeedBar(int shown) {
        if (bFfChan == null) return;
        String c = ffChan();
        String cn = c == null ? "\u0643\u0644 \u0627\u0644\u0642\u0646\u0648\u0627\u062A" : FeedFilter.UNCLASSIFIED.equals(c) ? "\u0645\u0635\u0627\u062F\u0631 \u063A\u064A\u0631 \u0645\u0635\u0646\u0641\u0629" : c;
        bFfChan.setText(cn + " \u25BC");
        bFfOrder.setText(ffOrder() == FeedFilter.NEWEST ? "\u0627\u0644\u0623\u062D\u062F\u062B" : "\u0627\u0644\u0623\u0642\u062F\u0645");
        int w = ffWatch();
        bFfWatch.setText(w == FeedFilter.WATCH_ALL ? "\u0627\u0644\u0643\u0644" : w == FeedFilter.WATCH_UNWATCHED ? "\u063A\u064A\u0631 \u0627\u0644\u0645\u0634\u0627\u0647\u062F\u0629" : "\u0627\u0644\u0645\u0634\u0627\u0647\u062F\u0629");
    }

    private void applyFeedFilter() {
        if (mode != 1) return;
        Set<String> watched = new HashSet<>();
        for (Vid h : loadVids("history")) watched.add(h.url);
        String ch = ffChan();
        if (ch != null && !FeedFilter.channelCounts(feedAll).containsKey(ch) && !feedAll.isEmpty()) ch = null;
        List<Vid> out = FeedFilter.apply(feedAll, ch, ffOrder(), ffWatch(), watched);
        int idx = list.getFirstVisiblePosition();
        View c0 = list.getChildAt(0);
        int top = c0 == null ? 0 : c0.getTop();
        items.clear();
        newFlags.clear();
        items.addAll(out);
        for (Vid x : out) newFlags.add(x.fresh);
        adapter.notifyDataSetChanged();
        if (!out.isEmpty()) list.setSelectionFromTop(Math.min(idx, out.size() - 1), top);
        updateFeedBar(out.size());
        if (out.isEmpty() && !feedAll.isEmpty()) {
            status.setText("\u0644\u0627 \u064A\u0648\u062C\u062F \u0645\u062D\u062A\u0648\u0649 \u0645\u0637\u0627\u0628\u0642 \u0644\u0644\u0641\u0644\u0627\u062A\u0631 \u0627\u0644\u0645\u062D\u062F\u062F\u0629.");
        } else if (!out.isEmpty() && !feedAll.isEmpty()) {
            status.setText(out.size() + "/" + feedAll.size());
        }
    }

    private void pickFeedChannel() {
        if (feedAll.isEmpty()) {
            Toast.makeText(this, "Feed is empty", Toast.LENGTH_SHORT).show();
            return;
        }
        final java.util.LinkedHashMap<String, Integer> counts = FeedFilter.channelCounts(feedAll);
        final List<String> allLabels = new ArrayList<>();
        final List<String> allKeys = new ArrayList<>();
        allLabels.add("\u0643\u0644 \u0627\u0644\u0642\u0646\u0648\u0627\u062A (" + feedAll.size() + ")");
        allKeys.add("");
        for (java.util.Map.Entry<String, Integer> e : counts.entrySet()) {
            String nm = FeedFilter.UNCLASSIFIED.equals(e.getKey()) ? "\u0645\u0635\u0627\u062F\u0631 \u063A\u064A\u0631 \u0645\u0635\u0646\u0641\u0629" : e.getKey();
            allLabels.add(nm + " (" + e.getValue() + ")");
            allKeys.add(e.getKey());
        }
        final List<String> shown = new ArrayList<>(allLabels);
        final List<String> shownKeys = new ArrayList<>(allKeys);
        final ArrayAdapter<String> ad = darkAdapter(shown);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), dp(8), dp(12), 0);
        col.setBackgroundColor(Color.WHITE);
        final EditText q = new EditText(this);
        q.setHint("\u0627\u0628\u062D\u062B \u0639\u0646 \u0642\u0646\u0627\u0629 / search");
        q.setTextColor(DLG_TEXT);
        q.setHintTextColor(0xFF777777);
        q.setSingleLine(true);
        col.addView(q);
        final ListView lv = new ListView(this);
        lv.setAdapter(ad);
        col.addView(lv, new LinearLayout.LayoutParams(-1, dp(320)));
        final AlertDialog dlg = new AlertDialog.Builder(this).setTitle("\u0627\u0644\u0642\u0646\u0627\u0629").setView(col)
                .setNegativeButton("Cancel", null).create();
        q.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b, int c, int d) {
            }

            public void onTextChanged(CharSequence a, int b, int c, int d) {
            }

            public void afterTextChanged(android.text.Editable e) {
                List<String> m = FeedFilter.matchNames(allLabels, e.toString());
                shown.clear();
                shownKeys.clear();
                for (String l : m) {
                    shown.add(l);
                    shownKeys.add(allKeys.get(allLabels.indexOf(l)));
                }
                ad.notifyDataSetChanged();
            }
        });
        lv.setOnItemClickListener((p, v, pos, id) -> {
            prefs.edit().putString("ff_chan", shownKeys.get(pos)).apply();
            dlg.dismiss();
            applyFeedFilter();
        });
        dlg.show();
    }

    private void loadFeed() {
        if (subs.isEmpty()) {
            items.clear();
            adapter.notifyDataSetChanged();
            status.setText("Feed is empty. Subscribe to channels first.");
            return;
        }
        status.setText("Syncing feed...");
        feedAll = new ArrayList<>();
        items.clear();
        newFlags.clear();
        adapter.notifyDataSetChanged();
        updateFeedBar(0);
        final List<String[]> copy = new ArrayList<>(subs);
        final Set<String> seen = new HashSet<>(prefs.getStringSet("seen", new HashSet<String>()));
        io.execute(() -> {
            int done = 0, failed = 0;
            StringBuilder failedNames = new StringBuilder();
            Set<String> nowSeen = new HashSet<>(seen);
            final List<Vid> all = new ArrayList<>();
            for (String[] sub : copy) {
                try {
                    final List<StreamInfoItem> v = channelVideos(sub[0], 4);
                    List<Vid> vs = vids(v);
                    for (Vid x : vs) {
                        x.chan = sub[1];
                        x.chUrl = sub[0];
                        x.fresh = !seen.contains(x.url) && !seen.isEmpty();
                        nowSeen.add(x.url);
                    }
                    all.addAll(vs);
                    final List<Vid> snap = Vid.dedupe(all);
                    Vid.sortNewest(snap);
                    runOnUiThread(() -> {
                        if (mode != 1) return;
                        feedAll = snap;
                        applyFeedFilter();
                    });
                } catch (Throwable e) {
                    failed++;
                    if (failedNames.length() < 120) failedNames.append(failedNames.length() > 0 ? ", " : "").append(sub[1]);
                }
                done++;
                final int d = done;
                runOnUiThread(() -> {
                    if (mode == 1) status.setText("Syncing: " + d + "/" + copy.size() + " channels");
                });
            }
            prefs.edit().putStringSet("seen", nowSeen).putLong("lastSync", System.currentTimeMillis()).apply();
            final int f = failed, total = copy.size(), nv = Vid.dedupe(all).size();
            final String fn = failedNames.toString();
            final String hm = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date());
            runOnUiThread(() -> {
                if (mode != 1) return;
                if (f == total) {
                    status.setText("Sync failed for all " + total + " channels (network or YouTube error). Showing nothing new. Try again.");
                } else {
                    status.setText("Synced " + hm + ": " + nv + " videos from " + (total - f) + "/" + total + " channels"
                            + (f > 0 ? ". Failed: " + fn : "."));
                    if (items.isEmpty() && !feedAll.isEmpty()) status.setText("\u0644\u0627 \u064A\u0648\u062C\u062F \u0645\u062D\u062A\u0648\u0649 \u0645\u0637\u0627\u0628\u0642 \u0644\u0644\u0641\u0644\u0627\u062A\u0631 \u0627\u0644\u0645\u062D\u062F\u062F\u0629.");
                }
            });
        });
    }

    private void download(final String url, final String filename, final String mime, final String label) {
        status.setText("Starting download: " + filename);
        final Runnable again = () -> download(url, filename, mime, label);
        cancelled.remove(filename);
        setActive(filename, "0%", again);
        io.execute(() -> {
            try {
                String u = url;
                int ci = u.indexOf("clen=");
                if (ci >= 0 && !u.contains("range=") && u.contains("googlevideo.com")) {
                    int e = u.indexOf('&', ci);
                    String num = e < 0 ? u.substring(ci + 5) : u.substring(ci + 5, e);
                    try {
                        u = u + "&range=0-" + (Long.parseLong(num) - 1);
                    } catch (NumberFormatException ignored) {
                    }
                }
                okhttp3.Request req = new okhttp3.Request.Builder().url(u)
                        .header("User-Agent", uaFor(url)).build();
                try (okhttp3.Response resp = dlClient.newCall(req).execute()) {
                    if (!resp.isSuccessful() || resp.body() == null) {
                        throw new java.io.IOException("HTTP " + resp.code() + " " + resp.message());
                    }
                    final long total = resp.body().contentLength();
                    java.io.OutputStream out;
                    Uri pending = null;
                    java.io.File file = null;
                    if (android.os.Build.VERSION.SDK_INT >= 29) {
                        android.content.ContentValues cv = new android.content.ContentValues();
                        cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, filename);
                        cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime);
                        cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, relPath(mime));
                        cv.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1);
                        pending = getContentResolver().insert(
                                android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                        if (pending == null) throw new java.io.IOException("could not create file in Downloads");
                        out = getContentResolver().openOutputStream(pending);
                    } else {
                        java.io.File dir = legacyDir(mime);
                        file = new java.io.File(dir, filename);
                        out = new java.io.FileOutputStream(file);
                    }
                    partial.put(filename, pending != null ? pending.toString() : file.getAbsolutePath());
                    java.io.InputStream in = resp.body().byteStream();
                    byte[] buf = new byte[65536];
                    long got = 0;
                    long lastUi = 0;
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        got += n;
                        long now = System.currentTimeMillis();
                        if (now - lastUi > 700) {
                            lastUi = now;
                            final String msg = total > 0
                                    ? "Downloading " + (got * 100 / total) + "% (" + (got / 1048576) + " MB)"
                                    : "Downloading " + (got / 1048576) + " MB";
                            runOnUiThread(() -> status.setText(msg));
                            if (cancelled.contains(filename)) throw new java.io.IOException("Cancelled");
                            setActive(filename, total > 0 ? (got * 100 / total) + "%" : (got / 1048576) + " MB", null);
                        }
                    }
                    out.close();
                    if (pending != null) {
                        android.content.ContentValues cv = new android.content.ContentValues();
                        cv.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0);
                        getContentResolver().update(pending, cv, null, null);
                    }
                    if (got == 0 || (total > 0 && got < total)) throw new java.io.IOException("Incomplete download (" + got + " of " + total + " bytes)");
                    final long fg = got;
                    final String ref = pending != null ? pending.toString() : file.getAbsolutePath();
                    partial.remove(filename);
                    recordDownload(filename, mime, ref, got);
                    clearActive(filename);
                    runOnUiThread(() -> {
                        status.setText("Saved to Downloads: " + filename + " (" + (fg / 1024) + " KB)");
                        Toast.makeText(this, "Saved to Downloads: " + filename, Toast.LENGTH_LONG).show();
                    });
                }
            } catch (final Throwable e) {
                cleanPartial(filename);
                if (cancelled.remove(filename)) {
                    clearActive(filename);
                    runOnUiThread(() -> fail("Download cancelled: " + filename));
                } else {
                    setActive(filename, "FAILED: " + friendly(e), null);
                    runOnUiThread(() -> fail("Download failed: " + friendly(e)));
                }
            }
        });
    }

    private void downloadCaptions() {
        if (current == null) return;
        final List<org.schabi.newpipe.extractor.stream.SubtitlesStream> subsList = current.getSubtitles();
        if (subsList == null || subsList.isEmpty()) {
            fail("This video has no captions available (the extractor returned 0 subtitle tracks).");
            return;
        }
        String[] labels = new String[subsList.size()];
        for (int i = 0; i < labels.length; i++) {
            org.schabi.newpipe.extractor.stream.SubtitlesStream st = subsList.get(i);
            labels[i] = st.getDisplayLanguageName() + (st.isAutoGenerated() ? " (auto)" : "")
                    + " [" + st.getFormat().getSuffix() + "]";
        }
        new AlertDialog.Builder(this).setTitle("Captions").setItems(labels, (d, which) -> {
            dlName = "";
            downloadCaption(subsList.get(which));
        }).show();
    }

    private void downloadCaption(final org.schabi.newpipe.extractor.stream.SubtitlesStream st) {
        {
            final String srcSuffix = st.getFormat().getSuffix();
            final String baseN = baseName(current) + "." + st.getLanguageTag();
            final String url = st.getContent();
            status.setText("Downloading captions...");
            io.execute(() -> {
                try {
                    okhttp3.Request req = new okhttp3.Request.Builder().url(url)
                            .header("User-Agent", AppDownloader.USER_AGENT).build();
                    try (okhttp3.Response resp = dlClient.newCall(req).execute()) {
                        if (!resp.isSuccessful() || resp.body() == null) {
                            throw new java.io.IOException("HTTP " + resp.code());
                        }
                        final byte[] data = resp.body().bytes();
                        if (data.length == 0) {
                            throw new java.io.IOException("YouTube returned an empty caption file (HTTP "
                                    + resp.code() + ")");
                        }
                        String srt = SrtConverter.convert(new String(data, java.nio.charset.StandardCharsets.UTF_8), srcSuffix);
                        final String name;
                        byte[] outBytes;
                        String outMime;
                        if (srt.isEmpty()) {
                            name = baseN + "." + srcSuffix;
                            outBytes = data;
                            outMime = "text/plain";
                        } else {
                            name = baseN + ".srt";
                            outBytes = srt.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                            outMime = "application/x-subrip";
                        }
                        String cref = saveBytes(outBytes, name, outMime);
                        recordDownload(name, outMime, cref, outBytes.length);
                        runOnUiThread(() -> status.setText("Saved to Downloads: " + name));
                    }
                } catch (final Throwable e) {
                    runOnUiThread(() -> fail("Caption download failed: " + e));
                }
            });
        }
    }

    private String saveBytes(byte[] data, String filename, String mime) throws java.io.IOException {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, filename);
            cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime);
            cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, relPath(mime));
            Uri u = getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (u == null) throw new java.io.IOException("could not create file");
            java.io.OutputStream o = getContentResolver().openOutputStream(u);
            o.write(data);
            o.close();
            return u.toString();
        } else {
            java.io.File dir = legacyDir(mime);
            java.io.File ff = new java.io.File(dir, filename);
            java.io.FileOutputStream o = new java.io.FileOutputStream(ff);
            o.write(data);
            o.close();
            return ff.getAbsolutePath();
        }
    }

    private String safeName(String n) {
        String r = n.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return r.length() > 80 ? r.substring(0, 80) : r;
    }

    private void fail(String msg) {
        status.setText(msg);
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    private String rangedUrl(String url) {
        int ci = url.indexOf("clen=");
        if (ci >= 0 && !url.contains("range=") && url.contains("googlevideo.com")) {
            int e = url.indexOf('&', ci);
            String num = e < 0 ? url.substring(ci + 5) : url.substring(ci + 5, e);
            try {
                return url + "&range=0-" + (Long.parseLong(num) - 1);
            } catch (NumberFormatException ignored) {
            }
        }
        return url;
    }

    private void fetchToFile(String url, java.io.File dst, String label) throws java.io.IOException {
        okhttp3.Request req = new okhttp3.Request.Builder().url(rangedUrl(url))
                .header("User-Agent", uaFor(url)).build();
        try (okhttp3.Response resp = dlClient.newCall(req).execute()) {
            if (!resp.isSuccessful() || resp.body() == null) {
                throw new java.io.IOException(label + ": HTTP " + resp.code() + " " + resp.message());
            }
            final long total = resp.body().contentLength();
            java.io.InputStream in = resp.body().byteStream();
            java.io.FileOutputStream out = new java.io.FileOutputStream(dst);
            byte[] buf = new byte[65536];
            long got = 0, lastUi = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                got += n;
                long now = System.currentTimeMillis();
                if (now - lastUi > 700) {
                    lastUi = now;
                    String cn = CUR.get();
                    if (cn != null && cancelled.contains(cn)) throw new java.io.IOException("Cancelled");
                    final String msg = label + (total > 0 ? " " + (got * 100 / total) + "%" : " " + (got / 1048576) + " MB");
                    runOnUiThread(() -> status.setText(msg));
                }
            }
            out.close();
            if (got == 0) throw new java.io.IOException(label + ": empty response");
        }
    }

    private String copyToDownloads(java.io.File src, String filename, String mime) throws java.io.IOException {
        java.io.OutputStream out;
        Uri pending = null;
        java.io.File file = null;
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, filename);
            cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime);
            cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, relPath(mime));
            cv.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1);
            pending = getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (pending == null) throw new java.io.IOException("could not create file in Downloads");
            out = getContentResolver().openOutputStream(pending);
        } else {
            java.io.File dir = legacyDir(mime);
            file = new java.io.File(dir, filename);
            out = new java.io.FileOutputStream(file);
        }
        try {
            java.io.InputStream in = new java.io.FileInputStream(src);
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        out.close();
        } catch (java.io.IOException | RuntimeException ex) {
            try {
                if (pending != null) getContentResolver().delete(pending, null, null);
                else if (file != null) file.delete();
            } catch (Throwable ignored) {
            }
            throw ex;
        }
        if (pending != null) {
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0);
            getContentResolver().update(pending, cv, null, null);
            return pending.toString();
        }
        return file.getAbsolutePath();
    }

    private void muxMp4(java.io.File video, java.io.File audio, java.io.File out) throws java.io.IOException {
        android.media.MediaExtractor ve = new android.media.MediaExtractor();
        android.media.MediaExtractor ae = new android.media.MediaExtractor();
        android.media.MediaMuxer mm = null;
        boolean started = false;
        try {
            ve.setDataSource(video.getAbsolutePath());
            ae.setDataSource(audio.getAbsolutePath());
            int vt = -1, at = -1;
            for (int i = 0; i < ve.getTrackCount(); i++) {
                String m = ve.getTrackFormat(i).getString(android.media.MediaFormat.KEY_MIME);
                if (m != null && m.startsWith("video/")) {
                    vt = i;
                    break;
                }
            }
            for (int i = 0; i < ae.getTrackCount(); i++) {
                String m = ae.getTrackFormat(i).getString(android.media.MediaFormat.KEY_MIME);
                if (m != null && m.startsWith("audio/")) {
                    at = i;
                    break;
                }
            }
            if (vt < 0 || at < 0) throw new java.io.IOException("mux: missing video or audio track");
            ve.selectTrack(vt);
            ae.selectTrack(at);
            mm = new android.media.MediaMuxer(out.getAbsolutePath(),
                    android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int vo = mm.addTrack(ve.getTrackFormat(vt));
            int ao = mm.addTrack(ae.getTrackFormat(at));
            mm.start();
            started = true;
            java.nio.ByteBuffer buf = java.nio.ByteBuffer.allocate(4 * 1024 * 1024);
            android.media.MediaCodec.BufferInfo info = new android.media.MediaCodec.BufferInfo();
            copySamples(ve, mm, vo, buf, info);
            copySamples(ae, mm, ao, buf, info);
        } catch (RuntimeException e) {
            throw new java.io.IOException("mux failed: " + e);
        } finally {
            try {
                if (mm != null) {
                    if (started) mm.stop();
                    mm.release();
                }
            } catch (Throwable ignored) {
            }
            ve.release();
            ae.release();
        }
    }

    private void copySamples(android.media.MediaExtractor ex, android.media.MediaMuxer mm, int track,
                             java.nio.ByteBuffer buf, android.media.MediaCodec.BufferInfo info) {
        while (true) {
            buf.clear();
            int size = ex.readSampleData(buf, 0);
            if (size < 0) break;
            info.offset = 0;
            info.size = size;
            info.presentationTimeUs = ex.getSampleTime();
            info.flags = (ex.getSampleFlags() & android.media.MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                    ? android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
            mm.writeSampleData(track, buf, info);
            ex.advance();
        }
    }

    private void downloadVideo() {
        if (current == null) return;
        final StreamInfo s = current;
        VideoStream muxed = null;
        for (VideoStream v : s.getVideoStreams()) {
            if (muxed == null || v.getHeight() > muxed.getHeight()) muxed = v;
        }
        VideoStream vo = null;
        for (VideoStream v : s.getVideoOnlyStreams()) {
            String codec = v.getCodec() == null ? "" : v.getCodec();
            if (v.getFormat() == MediaFormat.MPEG_4 && codec.startsWith("avc1") && v.getHeight() <= maxHeight()
                    && (vo == null || v.getHeight() > vo.getHeight())) {
                vo = v;
            }
        }
        AudioStream au = AudioPick.pick(s.getAudioStreams(), audioTrackFor(s.getUrl()));
        if (vo != null && au != null && (muxed == null || vo.getHeight() > muxed.getHeight())) {
            final String vu = vo.getContent();
            final String auu = au.getContent();
            final int h = vo.getHeight();
            final String name = dlName != null && !dlName.trim().isEmpty() ? baseName(s) + ".mp4" : safeName(s.getName()) + " " + h + "p.mp4";
            fail0("Downloading " + h + "p video + audio, then merging...");
            cancelled.remove(name);
            setActive(name, "starting", () -> downloadVideo());
            io.execute(() -> {
                java.io.File tv = null, ta = null, to = null;
                CUR.set(name);
                try {
                    tv = java.io.File.createTempFile("yvid", ".mp4", getCacheDir());
                    ta = java.io.File.createTempFile("yaud", ".m4a", getCacheDir());
                    to = java.io.File.createTempFile("yout", ".mp4", getCacheDir());
                    setActive(name, "video part", null);
                    fetchToFile(vu, tv, "Video part");
                    setActive(name, "audio part", null);
                    fetchToFile(auu, ta, "Audio part");
                    setActive(name, "merging", null);
                    runOnUiThread(() -> status.setText("Merging video and audio..."));
                    muxMp4(tv, ta, to);
                    final String ref = copyToDownloads(to, name, "video/mp4");
                    recordDownload(name, "video/mp4", ref, to.length());
                    clearActive(name);
                    runOnUiThread(() -> {
                        status.setText("Saved to Downloads: " + name);
                        Toast.makeText(this, "Saved to Downloads: " + name, Toast.LENGTH_LONG).show();
                    });
                } catch (final Throwable e) {
                    if (cancelled.remove(name)) clearActive(name); else setActive(name, "FAILED: " + friendly(e), null);
                    runOnUiThread(() -> fail("Video download failed: " + e));
                } finally {
                    if (tv != null) tv.delete();
                    if (ta != null) ta.delete();
                    if (to != null) to.delete();
                }
            });
            return;
        }
        if (muxed == null) {
            fail("No downloadable video stream (muxed=" + s.getVideoStreams().size() + ", video-only="
                    + s.getVideoOnlyStreams().size() + ", audio=" + s.getAudioStreams().size() + "). Try Download audio.");
            return;
        }
        String ext = muxed.getFormat() == MediaFormat.WEBM ? "webm" : "mp4";
        download(muxed.getContent(), (dlName != null && !dlName.trim().isEmpty() ? baseName(s) : safeName(s.getName()) + " " + muxed.getHeight() + "p") + "." + ext,
                "video/" + ext, s.getName());
    }

    private void fail0(String msg) {
        status.setText(msg);
    }

    private void downloadAudio() {
        if (current == null) return;
        AudioStream best = AudioPick.pick(current.getAudioStreams(), audioTrackFor(current.getUrl()));
        if (best == null) {
            status.setText("No m4a audio stream available.");
            return;
        }
        final String url = best.getContent();
        final String name = baseName(current) + ".mp3";
        cancelled.remove(name);
        setActive(name, "starting", () -> downloadAudio());
        io.execute(() -> {
            java.io.File ta = null, tm = null;
            CUR.set(name);
            try {
                ta = java.io.File.createTempFile("yaud", ".m4a", getCacheDir());
                tm = java.io.File.createTempFile("ymp3", ".mp3", getCacheDir());
                setActive(name, "audio part", null);
                fetchToFile(url, ta, "Audio");
                setActive(name, "converting to mp3", null);
                Mp3Encoder.encode(ta, tm, 128);
                if (tm.length() < 1024) throw new java.io.IOException("mp3 output is empty");
                final String ref = copyToDownloads(tm, name, "audio/mpeg");
                recordDownload(name, "audio/mpeg", ref, tm.length());
                clearActive(name);
                runOnUiThread(() -> {
                    status.setText("Saved to Downloads: " + name);
                    Toast.makeText(this, "Saved to Downloads: " + name, Toast.LENGTH_LONG).show();
                });
            } catch (final Throwable e) {
                if (cancelled.remove(name)) clearActive(name); else setActive(name, "FAILED: " + friendly(e), null);
                runOnUiThread(() -> fail("MP3 download failed: " + e));
            } finally {
                if (ta != null) ta.delete();
                if (tm != null) tm.delete();
            }
        });
    }

    private List<String> plNames() {
        List<String> r = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.getString("plnames", "[]"));
            for (int i = 0; i < a.length(); i++) r.add(a.getString(i));
        } catch (Exception ignored) {
        }
        return r;
    }

    private void savePlNames(List<String> n) {
        JSONArray a = new JSONArray();
        for (String x : n) a.put(x);
        prefs.edit().putString("plnames", a.toString()).apply();
    }

    private void showPlaylists() {
        setModeQuiet(3);
        subLabels.clear();
        subLabels.addAll(plNames());
        subAdapterGet().notifyDataSetChanged();
        status.setText(subLabels.isEmpty()
                ? "No playlists. Open a video and tap Add to playlist."
                : "Playlists. Tap to open, long-press to delete.");
    }

    private void openPlaylist(String name) {
        setModeQuiet(0);
        items.clear();
        items.addAll(loadVids("pl_" + name));
        listKind = "playlist:" + name;
        adapter.notifyDataSetChanged();
        status.setText("Playlist " + name + ": " + items.size() + " videos. Tap plays and continues to the next. Long-press removes.");
    }

    private void addToPlaylist() {
        if (current == null) return;
        final List<String> names = plNames();
        String[] labels = new String[names.size() + 1];
        for (int i = 0; i < names.size(); i++) labels[i] = names.get(i);
        labels[names.size()] = "+ New playlist...";
        new AlertDialog.Builder(this).setTitle("Add to playlist").setItems(labels, (d, which) -> {
            if (which < names.size()) {
                addTo(names.get(which));
            } else {
                final EditText et = new EditText(this);
                et.setTextColor(DLG_TEXT);
                new AlertDialog.Builder(this).setTitle("Playlist name").setView(et)
                        .setPositiveButton("Create", (d2, w2) -> {
                            String n = et.getText().toString().trim();
                            if (n.isEmpty()) return;
                            List<String> nn = plNames();
                            if (!nn.contains(n)) {
                                nn.add(n);
                                savePlNames(nn);
                            }
                            addTo(n);
                        }).setNegativeButton("Cancel", null).show();
            }
        }).show();
    }

    private void addTo(String name) {
        List<Vid> l = loadVids("pl_" + name);
        Vid v = Vid.of(current);
        for (Vid x : l) {
            if (x.url.equals(v.url)) {
                Toast.makeText(this, "Already in " + name, Toast.LENGTH_SHORT).show();
                return;
            }
        }
        l.add(v);
        saveVids("pl_" + name, l);
        Toast.makeText(this, "Added to " + name, Toast.LENGTH_SHORT).show();
    }

    private void addHistory(Vid v) {
        List<Vid> h = loadVids("history");
        for (int i = h.size() - 1; i >= 0; i--) {
            if (h.get(i).url.equals(v.url)) h.remove(i);
        }
        h.add(0, v);
        while (h.size() > 200) h.remove(h.size() - 1);
        saveVids("history", h);
    }

    private void showHistory() {
        setModeQuiet(0);
        items.clear();
        items.addAll(loadVids("history"));
        listKind = "history";
        adapter.notifyDataSetChanged();
        status.setText(items.isEmpty() ? "History is empty." : "History: " + items.size() + " videos. Long-press removes one.");
    }

    private static final java.util.LinkedHashMap<String, String> active = new java.util.LinkedHashMap<>();
    private final java.util.Map<String, Runnable> retries = new java.util.HashMap<>();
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
    }

    private void setActive(final String name, final String st, Runnable retry) {
        synchronized (active) {
            active.put(name, st);
            if (retry != null) retries.put(name, retry);
        }
        runOnUiThread(() -> {
            syncService();
            if (mode == 4) showDownloads();
        });
    }

    private void clearActive(final String name) {
        synchronized (active) {
            active.remove(name);
            retries.remove(name);
            cancelled.remove(name);
        }
        runOnUiThread(() -> {
            syncService();
            if (mode == 4) showDownloads();
        });
    }

    private void recordDownload(String name, String mime, String ref, long size) {
        try {
            JSONArray a = new JSONArray(prefs.getString("dls", "[]"));
            JSONObject o = new JSONObject();
            o.put("name", name);
            o.put("mime", mime);
            o.put("ref", ref);
            o.put("size", size);
            o.put("time", System.currentTimeMillis());
            o.put("id", java.util.UUID.randomUUID().toString());
            o.put("status", "completed");
            JSONArray n = new JSONArray();
            n.put(o);
            for (int i = 0; i < a.length() && i < 1000; i++) {
                if (a.getJSONObject(i).optString("ref").equals(ref)) continue;
                n.put(a.get(i));
            }
            prefs.edit().putString("dls", n.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private static String sizeText(long b) {
        if (b <= 0) return "";
        if (b >= 1048576) return String.format(Locale.US, "%.2f MB", b / 1048576.0);
        return String.format(Locale.US, "%.1f KB", b / 1024.0);
    }

    private void showDownloads() {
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
            subLabels.add("\u0644\u0627 \u062A\u0648\u062C\u062F \u062A\u0646\u0632\u064A\u0644\u0627\u062A \u0628\u0639\u062F  /  No downloads (list is empty)");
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
                ? "No downloads yet."
                : "Downloads: " + recs.size() + " files (" + fn[dlFilter] + ", " + sn[dlSort] + ")  \u2022  " + sizeText(totalSize) + free
                + (activeCount > 0 ? "  \u2022  " + activeCount + " active" : ""));
    }

    private List<Integer> heightsFor(StreamInfo s) {
        java.util.TreeSet<Integer> hs = new java.util.TreeSet<>(java.util.Collections.reverseOrder());
        for (VideoStream v : s.getVideoOnlyStreams()) {
            String codec = v.getCodec() == null ? "" : v.getCodec();
            if (v.getFormat() == MediaFormat.MPEG_4 && codec.startsWith("avc1")) hs.add(v.getHeight());
        }
        for (VideoStream v : s.getVideoStreams()) hs.add(v.getHeight());
        return new ArrayList<>(hs);
    }

    private void refreshToolbar() {
        if (tbSp == null) return;
        tbSp.setText(speeds[speedIdx] + "x");
        boolean q = qOverride > 0 && qUrl != null && qUrl.equals(playingUrl);
        tbQ.setText(q ? qOverride + "p" : "Quality");
        boolean c = playSub != null && playSubUrl != null && playSubUrl.equals(playingUrl);
        tbCc.setText(c ? "CC " + playSub.getLanguageTag() : "CC");
    }

    private void pickQuality() {
        if (current == null) return;
        final List<Integer> hs = heightsFor(current);
        if (hs.isEmpty()) {
            Toast.makeText(this, "No quality choices for this video", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[hs.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = hs.get(i) + "p";
        new AlertDialog.Builder(this).setTitle("Quality").setItems(labels, (d1, w) -> {
            qOverride = hs.get(w);
            qUrl = current.getUrl();
            resumeMs = player != null ? player.getCurrentPosition() : 0;
            play(current.getUrl(), current.getName());
        }).show();
    }

    private String audioTrackId = null;
    private String audioTrackUrl = null;

    private String audioTrackFor(String url) {
        return audioTrackId != null && url != null && url.equals(audioTrackUrl) ? audioTrackId : null;
    }

    private void pickAudioTrack() {
        if (current == null) return;
        final java.util.LinkedHashMap<String, String> tr = AudioPick.tracks(current.getAudioStreams());
        if (tr.size() < 2) {
            Toast.makeText(this, "This video has one audio track" + (tr.isEmpty() ? "" : ": " + tr.values().iterator().next()), Toast.LENGTH_LONG).show();
            return;
        }
        final List<String> ids = new ArrayList<>(tr.keySet());
        String[] labels = new String[ids.size() + 1];
        labels[0] = "Auto: original audio";
        for (int i = 0; i < ids.size(); i++) labels[i + 1] = tr.get(ids.get(i));
        new AlertDialog.Builder(this).setTitle("Audio track").setItems(labels, (d1, w) -> {
            audioTrackId = w == 0 ? null : ids.get(w - 1);
            audioTrackUrl = current.getUrl();
            resumeMs = player != null ? player.getCurrentPosition() : 0;
            play(current.getUrl(), current.getName());
        }).show();
    }

    private void pickPlayCaption() {
        if (current == null) return;
        final List<org.schabi.newpipe.extractor.stream.SubtitlesStream> sl = current.getSubtitles();
        if (sl == null || sl.isEmpty()) {
            Toast.makeText(this, "This video has no captions", Toast.LENGTH_LONG).show();
            return;
        }
        String[] labels = new String[sl.size() + 1];
        labels[0] = "Off";
        for (int i = 0; i < sl.size(); i++) {
            org.schabi.newpipe.extractor.stream.SubtitlesStream st = sl.get(i);
            labels[i + 1] = st.getDisplayLanguageName() + (st.isAutoGenerated() ? " (auto)" : "") + " [" + st.getFormat().getSuffix() + "]";
        }
        new AlertDialog.Builder(this).setTitle("Captions").setItems(labels, (d1, w) -> {
            playSub = w == 0 ? null : sl.get(w - 1);
            playSubUrl = current.getUrl();
            resumeMs = player != null ? player.getCurrentPosition() : 0;
            play(current.getUrl(), current.getName());
        }).show();
    }

    private void showQueue() {
        if (ctx.size() == 0) {
            Toast.makeText(this, "Queue is empty. Start a video from a list to build a queue.", Toast.LENGTH_LONG).show();
            return;
        }
        final List<Vid> q = ctx.queue();
        String[] labels = new String[q.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = (i == ctx.currentQueueIndex() ? "\u25B6 " : "") + q.get(i).name;
        String src = ctx.sourceType() == PlaybackContext.Source.CHANNEL ? " - channel" : "";
        new AlertDialog.Builder(this).setTitle("Queue (" + q.size() + ")" + src).setItems(labels, (d1, w) -> {
            Vid p = ctx.moveTo(w);
            if (p != null) {
                skipBudget = 0;
                play(p.url, p.name);
            }
        }).show();
    }

    private static final int DLG_TEXT = 0xFF202124;

    private ArrayAdapter<String> darkAdapter(List<String> items) {
        return new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, items) {
            @Override
            public View getView(int pos, View cv, ViewGroup parent) {
                TextView tv = (TextView) super.getView(pos, cv, parent);
                tv.setTextColor(DLG_TEXT);
                return tv;
            }

            @Override
            public View getDropDownView(int pos, View cv, ViewGroup parent) {
                TextView tv = (TextView) super.getDropDownView(pos, cv, parent);
                tv.setTextColor(DLG_TEXT);
                tv.setBackgroundColor(Color.WHITE);
                return tv;
            }
        };
    }

    private void showDownloadDialog() {
        if (current == null) return;
        final StreamInfo s = current;
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(8), dp(20), dp(4));
        final EditText fn = new EditText(this);
        fn.setText(safeName(s.getName()));
        fn.setTextColor(DLG_TEXT);
        fn.setSingleLine(true);
        col.addView(fn);
        final android.widget.RadioGroup rg = new android.widget.RadioGroup(this);
        rg.setOrientation(android.widget.RadioGroup.VERTICAL);
        String[] labels = {"Video (mp4)", "Audio (mp3)", "Captions (srt)"};
        for (int i = 0; i < 3; i++) {
            android.widget.RadioButton rb = new android.widget.RadioButton(this);
            rb.setText(labels[i]);
            rb.setTextColor(DLG_TEXT);
            rb.setId(100 + i);
            rg.addView(rb);
        }
        rg.check(100);
        col.addView(rg);
        final List<Integer> hs = heightsFor(s);
        final Spinner qs = new Spinner(this);
        List<String> ql = new ArrayList<>();
        int sel = 0;
        for (int i = 0; i < hs.size(); i++) {
            ql.add(hs.get(i) + "p");
            if (hs.get(i) <= maxHeight() && sel == 0 && (i == 0 || hs.get(i - 1) > maxHeight())) sel = i;
        }
        qs.setAdapter(darkAdapter(ql));
        qs.setSelection(sel);
        col.addView(qs);
        final List<org.schabi.newpipe.extractor.stream.SubtitlesStream> sl = s.getSubtitles() == null
                ? new ArrayList<org.schabi.newpipe.extractor.stream.SubtitlesStream>() : s.getSubtitles();
        final Spinner ls = new Spinner(this);
        List<String> ll = new ArrayList<>();
        for (org.schabi.newpipe.extractor.stream.SubtitlesStream st : sl) {
            ll.add(st.getDisplayLanguageName() + (st.isAutoGenerated() ? " (auto)" : "") + " [" + st.getFormat().getSuffix() + "]");
        }
        if (ll.isEmpty()) ll.add("(no captions for this video)");
        ls.setAdapter(darkAdapter(ll));
        ls.setVisibility(View.GONE);
        col.addView(ls);
        rg.setOnCheckedChangeListener((g, id) -> {
            qs.setVisibility(id == 100 ? View.VISIBLE : View.GONE);
            ls.setVisibility(id == 102 ? View.VISIBLE : View.GONE);
        });
        new AlertDialog.Builder(this).setTitle("Download").setView(col)
                .setPositiveButton("OK", (d1, w1) -> {
                    int c = rg.getCheckedRadioButtonId();
                    String typed = fn.getText().toString().trim();
                    dlName = typed.equals(safeName(s.getName())) ? "" : typed;
                    if (c == 100) {
                        dlHeight = hs.isEmpty() ? 0 : hs.get(qs.getSelectedItemPosition());
                        downloadVideo();
                    } else if (c == 101) {
                        downloadAudio();
                    } else if (!sl.isEmpty()) {
                        downloadCaption(sl.get(ls.getSelectedItemPosition()));
                    } else {
                        fail("This video has no captions available (the extractor returned 0 subtitle tracks).");
                    }
                    dlHeight = 0;
                    dlName = "";
                }).setNegativeButton("Cancel", null).show();
    }

    private CastBridge castBridge;

    private void showCastChooser() {
        if (castBridge == null) castBridge = new CastBridge(this);
        castBridge.showChooser();
    }

    CastBridge.Host castHost() { return castHostImpl; }

    private final CastBridge.Host castHostImpl = new CastBridge.Host() {
        public StreamInfo current() { return current; }
        public ExoPlayer player() { return player; }
        public int maxHeightPx() { return maxHeight(); }
        public void setStatus(String t) { status.setText(t); }
    };

    private Button ovFs, ovRot, ovFit;
    private boolean fullscreen = false;
    private int resizeIdx = 0;

    @SuppressWarnings("deprecation")
    private void toggleFullscreen() {
        fullscreen = !fullscreen;
        setRequestedOrientation(fullscreen ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        ovFs.setText(fullscreen ? "Exit full" : "Full");
        applyPlayerLayout();
    }

    private void showCastDialog() {
        if (current == null) return;
        String[] opts = {"Cast to Chromecast / Google TV device (Google Cast)", "Cast screen (system, mirrors this phone)", "Open in YouTube app (has Cast button)", "Send stream to another player app"};
        new AlertDialog.Builder(this).setTitle("Cast / external").setItems(opts, (d1, w) -> {
            try {
                if (w == 0) {
                    showCastChooser();
                } else if (w == 1) {
                    startActivity(new android.content.Intent(android.provider.Settings.ACTION_CAST_SETTINGS));
                } else if (w == 2) {
                    android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(current.getUrl()));
                    startActivity(i);
                } else {
                    VideoStream m = null;
                    for (VideoStream v : current.getVideoStreams()) {
                        if (m == null || v.getHeight() > m.getHeight()) m = v;
                    }
                    if (m == null) {
                        Toast.makeText(this, "No single-file stream for this video; use the other options.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_VIEW);
                    i.setDataAndType(Uri.parse(m.getContent()), "video/*");
                    startActivity(android.content.Intent.createChooser(i, "Play / cast with"));
                }
            } catch (Throwable e) {
                Toast.makeText(this, "Cast failed: " + e, Toast.LENGTH_LONG).show();
            }
        }).show();
    }

    private void clearDownloads(boolean files) {
        try {
            JSONArray a = new JSONArray(prefs.getString("dls", "[]"));
            if (files) {
                for (int i = 0; i < a.length(); i++) {
                    String ref = a.getJSONObject(i).optString("ref");
                    try {
                        if (ref.startsWith("content:")) getContentResolver().delete(Uri.parse(ref), null, null);
                        else if (!ref.isEmpty()) new java.io.File(ref).delete();
                    } catch (Throwable ignored) {
                    }
                }
            }
            prefs.edit().putString("dls", "[]").apply();
        } catch (Exception e) {
            Toast.makeText(this, "Clear failed: " + e, Toast.LENGTH_LONG).show();
        }
        synchronized (active) {
            java.util.Iterator<java.util.Map.Entry<String, String>> it = active.entrySet().iterator();
            while (it.hasNext()) if (it.next().getValue().startsWith("FAILED")) it.remove();
        }
        showDownloads();
    }

    private void openDownload(final int pos) {
        if (pos >= dls.size()) return;
        final String[] d = dls.get(pos);
        final boolean inProgress = !d[5].isEmpty();
        final boolean failed = d[5].startsWith("FAILED");
        String[] opts = inProgress
                ? (failed ? new String[]{"Retry", "Remove from list"} : new String[]{"Cancel download", "Keep downloading"})
                : new String[]{"Open", "Share", "Rename", "Info", "Delete file"};
        new AlertDialog.Builder(this).setTitle(d[0]).setItems(opts, (dlg, w) -> {
            if (inProgress) {
                if (!failed) {
                    if (w == 0) cancelDownload(d[0]);
                    return;
                }
                if (w == 0) {
                    Runnable r;
                    synchronized (active) {
                        r = retries.get(d[0]);
                    }
                    if (r != null) {
                        clearActive(d[0]);
                        r.run();
                    }
                } else {
                    clearActive(d[0]);
                }
                return;
            }
            Uri u = d[2].startsWith("content:") ? Uri.parse(d[2]) : null;
            if (w == 0) {
                if (u == null) {
                    Toast.makeText(this, d[2], Toast.LENGTH_LONG).show();
                    return;
                }
                try {
                    String mime = d[1].equals("text/plain") ? "text/plain" : d[1];
                    android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_VIEW);
                    i.setDataAndType(u, mime);
                    i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(i);
                } catch (Throwable e) {
                    Toast.makeText(this, "No app to open it. File is in Downloads: " + d[0], Toast.LENGTH_LONG).show();
                }
            } else if (w == 1) {
                if (u == null) {
                    Toast.makeText(this, "Share needs Android 10 or newer", Toast.LENGTH_LONG).show();
                    return;
                }
                try {
                    android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_SEND);
                    i.setType(d[1]);
                    i.putExtra(android.content.Intent.EXTRA_STREAM, u);
                    i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(android.content.Intent.createChooser(i, "Share"));
                } catch (Throwable e) {
                    Toast.makeText(this, "Share failed: " + e, Toast.LENGTH_LONG).show();
                }
            } else if (w == 2) {
                renameDownload(d);
            } else if (w == 3) {
                infoDownload(d);
            } else {
                try {
                    if (u != null) getContentResolver().delete(u, null, null);
                    else new java.io.File(d[2]).delete();
                } catch (Throwable e) {
                    Toast.makeText(this, "Delete failed: " + e, Toast.LENGTH_LONG).show();
                }
                try {
                    JSONArray a = new JSONArray(prefs.getString("dls", "[]"));
                    JSONArray n = new JSONArray();
                    for (int i = 0; i < a.length(); i++) {
                        if (!a.getJSONObject(i).getString("ref").equals(d[2])) n.put(a.get(i));
                    }
                    prefs.edit().putString("dls", n.toString()).apply();
                } catch (Exception ignored) {
                }
                showDownloads();
            }
        }).show();
    }

    private boolean online() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            android.net.NetworkInfo ni = cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected();
        } catch (Throwable e) {
            return true;
        }
    }

    private List<StreamInfoItem> kioskItems(String id) throws Exception {
        org.schabi.newpipe.extractor.kiosk.KioskExtractor<?> ke =
                ServiceList.YouTube.getKioskList().getExtractorById(id, null);
        ke.fetchPage();
        List<StreamInfoItem> out = new ArrayList<>();
        for (InfoItem it : ke.getInitialPage().getItems()) {
            if (it instanceof StreamInfoItem) out.add((StreamInfoItem) it);
        }
        return out;
    }

    private List<StreamInfoItem> searchItems(String q, String filter) throws Exception {
        SearchInfo si = SearchInfo.getInfo(ServiceList.YouTube,
                ServiceList.YouTube.getSearchQHFactory().fromQuery(q, Collections.singletonList(filter), ""));
        List<StreamInfoItem> out = new ArrayList<>();
        for (InfoItem it : si.getRelatedItems()) {
            if (it instanceof StreamInfoItem) out.add((StreamInfoItem) it);
        }
        return out;
    }

    /** Loads a YouTube kiosk. YouTube retired its Trending page and the Music trends list is empty, so those two fall back to a labelled search. */
    private void loadKiosk(final String id, final String label) {
        setModeQuiet(0);
        lastKioskId = id;
        lastKioskLabel = label;
        final int req = kioskReq;
        if (liveTabs != null) liveTabs.setVisibility(View.VISIBLE);
        items.clear();
        adapter.notifyDataSetChanged();
        status.setText("Loading " + label + "...");
        io.execute(() -> {
            try {
                List<StreamInfoItem> out = new ArrayList<>();
                String note = "";
                try {
                    out = kioskItems(id);
                } catch (Throwable e) {
                    android.util.Log.w("Mawj", "kiosk " + id + " failed: " + e);
                    if (!"Trending".equals(id) && !"trending_music".equals(id)) throw e;
                }
                if (out.isEmpty() && ("Trending".equals(id) || "trending_music".equals(id))) {
                    android.util.Log.w("Mawj", "kiosk " + id + " is empty on YouTube, using search fallback");
                    if ("Trending".equals(id)) {
                        out = searchItems("ar".equals(contentLang()) ? "\u0627\u0644\u0623\u0643\u062B\u0631 \u0645\u0634\u0627\u0647\u062F\u0629 \u0641\u064A " + ccNameForQuery() : "trending in " + ccNameForQuery(), YoutubeSearchQueryHandlerFactory.VIDEOS);
                    } else {
                        final String mq = "ar".equals(contentLang()) ? "\u0623\u063A\u0627\u0646\u064A \u062A\u0631\u0646\u062F " + ccNameForQuery() : "top music hits " + ccNameForQuery();
                        out = searchItems(mq, YoutubeSearchQueryHandlerFactory.MUSIC_VIDEOS);
                        if (out.isEmpty()) out = searchItems(mq, YoutubeSearchQueryHandlerFactory.VIDEOS);
                    }
                    note = " (search-based for " + contentCountry() + ", not official YouTube trending: YouTube no longer publishes this list)";
                }
                java.util.LinkedHashMap<String, StreamInfoItem> uniq = new java.util.LinkedHashMap<>();
                for (StreamInfoItem it : out) {
                    if (!uniq.containsKey(it.getUrl())) uniq.put(it.getUrl(), it);
                }
                final List<StreamInfoItem> fin = new ArrayList<>(uniq.values());
                final String fnote = note;
                runOnUiThread(() -> {
                    if (req != kioskReq) return;
                    items.clear();
                    items.addAll(vids(fin));
                    listKind = "kiosk";
                    adapter.notifyDataSetChanged();
                    refreshSortBar();
                    if (fin.isEmpty()) {
                        status.setText(label + ": YouTube returned no videos for " + ccName(contentCountry()) + " (not a connection error). Press Retry or choose another country.");
                        retryBtn.setVisibility(View.VISIBLE);
                    } else {
                        status.setText(label + ": " + fin.size() + " videos | Country: " + ccName(contentCountry()) + " (" + contentCountry() + ")" + fnote);
                        retryBtn.setVisibility(View.GONE);
                    }
                });
            } catch (Throwable e) {
                android.util.Log.w("Mawj", "kiosk " + id + " error: " + e);
                runOnUiThread(() -> {
                    if (req != kioskReq) return;
                    items.clear();
                    adapter.notifyDataSetChanged();
                    status.setText((online() ? label + " could not be loaded (YouTube or network error). " : "Offline: no internet connection. ") + "Press Retry.");
                    retryBtn.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private static final String CATALOG_URL = "https://raw.githubusercontent.com/YusufMawj/YusufMawj-Android/main/catalog/channels.json";

    private String readCatalog(boolean remote) {
        try {
            if (remote) {
                HttpURLConnection c = (HttpURLConnection) new URL(CATALOG_URL).openConnection();
                c.setConnectTimeout(4000);
                c.setReadTimeout(5000);
                InputStream in = c.getInputStream();
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                byte[] b = new byte[4096];
                int n;
                while ((n = in.read(b)) > 0) bo.write(b, 0, n);
                in.close();
                String t = bo.toString("UTF-8");
                new JSONObject(t).getJSONArray("channels");
                return t;
            }
        } catch (Throwable ignored) {
        }
        try {
            InputStream in = getAssets().open("channels.json");
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            in.close();
            return bo.toString("UTF-8");
        } catch (Throwable e) {
            return null;
        }
    }

    private static String chUrl(String id) {
        return "https://www.youtube.com/channel/" + id;
    }

    private void showArabicChannels() {
        status.setText("Loading channel catalog...");
        io.execute(() -> {
            final String json = readCatalog(true);
            runOnUiThread(() -> buildChannelsDialog(json));
        });
    }

    private void buildChannelsDialog(String json) {
        if (json == null) {
            status.setText("Channel catalog could not be loaded.");
            return;
        }
        final List<JSONObject> all = new ArrayList<>();
        try {
            JSONArray a = new JSONObject(json).getJSONArray("channels");
            for (int i = 0; i < a.length(); i++) all.add(a.getJSONObject(i));
        } catch (Throwable e) {
            status.setText("Catalog error: " + e);
            return;
        }
        status.setText("Arabic channels: " + all.size() + " (IDs checked against YouTube; country/category are labels)");
        final java.util.TreeSet<String> cs = new java.util.TreeSet<>();
        final java.util.TreeSet<String> ks = new java.util.TreeSet<>();
        for (JSONObject o : all) {
            cs.add(o.optString("country"));
            ks.add(o.optString("category"));
        }
        final List<String> cl = new ArrayList<>();
        cl.add("All countries");
        cl.addAll(cs);
        final List<String> kl = new ArrayList<>();
        kl.add("All categories");
        kl.addAll(ks);
        final String[] countries = cl.toArray(new String[0]);
        final String[] cats = kl.toArray(new String[0]);
        final int dark = Color.parseColor("#202124");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(8), dp(12), 0);
        final EditText q = new EditText(this);
        q.setHint("Search channels");
        q.setTextColor(dark);
        q.setHintTextColor(Color.GRAY);
        q.setSingleLine(true);
        box.addView(q);
        LinearLayout fr = new LinearLayout(this);
        final Spinner sc = new Spinner(this);
        final Spinner sk = new Spinner(this);
        sc.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, countries));
        sk.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, cats));
        fr.addView(sc, new LinearLayout.LayoutParams(0, -2, 1f));
        fr.addView(sk, new LinearLayout.LayoutParams(0, -2, 1f));
        box.addView(fr);
        final CheckBox onlyFollowed = new CheckBox(this);
        onlyFollowed.setText("Only followed (local)");
        onlyFollowed.setTextColor(dark);
        box.addView(onlyFollowed);
        final ListView lv = new ListView(this);
        lv.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        box.addView(lv, new LinearLayout.LayoutParams(-1, dp(300)));
        final List<JSONObject> shown = new ArrayList<>();
        final Set<String> sel = new HashSet<>();
        final ArrayAdapter<JSONObject> ad = new ArrayAdapter<JSONObject>(this, android.R.layout.simple_list_item_multiple_choice, shown) {
            @Override
            public View getView(int pos, View cv, ViewGroup parent) {
                android.widget.CheckedTextView t = (android.widget.CheckedTextView) super.getView(pos, cv, parent);
                JSONObject o = getItem(pos);
                String id = o.optString("id");
                t.setText(o.optString("name") + "\n" + o.optString("country") + " \u2022 " + o.optString("category")
                        + (isSubscribed(chUrl(id)) ? "  \u2022  \u0645\u062a\u0627\u0628\u064e\u0639 \u0645\u062d\u0644\u064a\u064b\u0627 (local follow)" : ""));
                t.setTextColor(dark);
                t.setTextSize(14);
                return t;
            }
        };
        lv.setAdapter(ad);
        final Runnable refilter = () -> {
            shown.clear();
            String qs = q.getText().toString().trim().toLowerCase(Locale.ROOT);
            String cc = countries[sc.getSelectedItemPosition()];
            String ck = cats[sk.getSelectedItemPosition()];
            for (JSONObject o : all) {
                if (!qs.isEmpty() && !o.optString("name").toLowerCase(Locale.ROOT).contains(qs)) continue;
                if (sc.getSelectedItemPosition() > 0 && !cc.equals(o.optString("country"))) continue;
                if (sk.getSelectedItemPosition() > 0 && !ck.equals(o.optString("category"))) continue;
                if (onlyFollowed.isChecked() && !isSubscribed(chUrl(o.optString("id")))) continue;
                shown.add(o);
            }
            ad.notifyDataSetChanged();
            for (int i = 0; i < shown.size(); i++) lv.setItemChecked(i, sel.contains(shown.get(i).optString("id")));
        };
        lv.setOnItemClickListener((p, v, pos, id) -> {
            String cid = shown.get(pos).optString("id");
            if (lv.isItemChecked(pos)) sel.add(cid); else sel.remove(cid);
        });
        q.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(android.text.Editable e) {
                refilter.run();
            }
        });
        android.widget.AdapterView.OnItemSelectedListener fl = new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(android.widget.AdapterView<?> p, View v, int pos, long id) {
                refilter.run();
            }

            public void onNothingSelected(android.widget.AdapterView<?> p) {
            }
        };
        sc.setOnItemSelectedListener(fl);
        sk.setOnItemSelectedListener(fl);
        onlyFollowed.setOnCheckedChangeListener((b, c) -> refilter.run());
        refilter.run();
        final AlertDialog dlg = new AlertDialog.Builder(this).setTitle("\u0627\u0644\u0642\u0646\u0648\u0627\u062a \u0627\u0644\u0639\u0631\u0628\u064a\u0629")
                .setView(box)
                .setPositiveButton("Follow selected", null)
                .setNeutralButton("Select all / clear", null)
                .setNegativeButton("More", null).create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            boolean allSel = !shown.isEmpty();
            for (JSONObject o : shown) if (!sel.contains(o.optString("id"))) allSel = false;
            for (JSONObject o : shown) {
                if (allSel) sel.remove(o.optString("id")); else sel.add(o.optString("id"));
            }
            refilter.run();
        });
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            final List<JSONObject> pick = new ArrayList<>();
            for (JSONObject o : all) if (sel.contains(o.optString("id")) && !isSubscribed(chUrl(o.optString("id")))) pick.add(o);
            if (pick.isEmpty()) {
                Toast.makeText(this, "Nothing new selected", Toast.LENGTH_SHORT).show();
                return;
            }
            new AlertDialog.Builder(this).setTitle("Follow " + pick.size() + " channels locally?")
                    .setMessage("Adds them to your Subs tab in this app only. This does NOT subscribe your YouTube account.")
                    .setPositiveButton("Follow", (d, w) -> {
                        for (JSONObject o : pick) subs.add(new String[]{chUrl(o.optString("id")), o.optString("name")});
                        saveSubs();
                        sel.clear();
                        refilter.run();
                        Toast.makeText(this, "Followed " + pick.size() + " (local)", Toast.LENGTH_SHORT).show();
                    }).setNegativeButton("Cancel", null).show();
        });
        dlg.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v -> {
            final String[] more = {"Unfollow selected", "Open first selected channel", "Reload catalog"};
            new AlertDialog.Builder(this).setItems(more, (d, w) -> {
                if (w == 0) {
                    final List<String> ids = new ArrayList<>();
                    for (JSONObject o : all) if (sel.contains(o.optString("id")) && isSubscribed(chUrl(o.optString("id")))) ids.add(o.optString("id"));
                    if (ids.isEmpty()) {
                        Toast.makeText(this, "No followed channel selected", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    new AlertDialog.Builder(this).setTitle("Unfollow " + ids.size() + " channels?")
                            .setPositiveButton("Unfollow", (d2, w2) -> {
                                for (String id : ids) {
                                    String u = chUrl(id);
                                    for (int i = subs.size() - 1; i >= 0; i--) if (subs.get(i)[0].equals(u)) subs.remove(i);
                                }
                                saveSubs();
                                sel.clear();
                                refilter.run();
                            }).setNegativeButton("Cancel", null).show();
                } else if (w == 1) {
                    for (JSONObject o : all) {
                        if (sel.contains(o.optString("id"))) {
                            dlg.dismiss();
                            openChannel(chUrl(o.optString("id")), o.optString("name"));
                            return;
                        }
                    }
                    Toast.makeText(this, "Select a channel first", Toast.LENGTH_SHORT).show();
                } else {
                    dlg.dismiss();
                    showArabicChannels();
                }
            }).show();
        });
    }

    private void showDrawer() {
        final FrameLayout scrim = new FrameLayout(this);
        scrim.setBackgroundColor(Color.parseColor("#99000000"));
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Color.parseColor("#F5F5F5"));
        TextView head = new TextView(this);
        head.setText("YusufMawj");
        head.setTextColor(Color.WHITE);
        head.setTextSize(24);
        head.setTypeface(null, android.graphics.Typeface.BOLD);
        head.setBackgroundColor(Color.parseColor("#E53935"));
        head.setPadding(dp(20), dp(48), dp(20), dp(24));
        panel.addView(head, new LinearLayout.LayoutParams(-1, -2));
        final String[] labels = {"Subscriptions", "What's New", "Bookmarked Playlists", "Downloads", "History",
                "Gaming trends", "Trending music", "Trending", "Live", "Arabic channels / \u0627\u0644\u0642\u0646\u0648\u0627\u062a \u0627\u0644\u0639\u0631\u0628\u064a\u0629", "Settings", "About & FAQ", "Sync feed now / \u0645\u0632\u0627\u0645\u0646\u0629 \u0627\u0644\u0622\u0646"};
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView t = new TextView(this);
            t.setText(labels[i]);
            t.setTextColor(Color.parseColor("#202124"));
            t.setTextSize(16);
            t.setPadding(dp(20), dp(14), dp(20), dp(14));
            t.setOnClickListener(v -> {
                ((ViewGroup) scrim.getParent()).removeView(scrim);
                switch (idx) {
                    case 0: setMode(2); break;
                    case 1: setMode(1); break;
                    case 2: showPlaylists(); break;
                    case 3: showDownloads(); break;
                    case 4: showHistory(); break;
                    case 5: loadKiosk("trending_gaming", "Gaming trends"); break;
                    case 6: loadKiosk("trending_music", "Trending music"); break;
                    case 7: loadKiosk("Trending", "Trending"); break;
                    case 8: loadKiosk("live", "Live"); break;
                    case 9: showArabicChannels(); break;
                    case 10: showSettings(); break;
                    case 12: setMode(1); break;
                    default: showAbout();
                }
            });
            panel.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(panel);
        sv.setBackgroundColor(Color.parseColor("#F5F5F5"));
        scrim.addView(sv, new FrameLayout.LayoutParams(dp(280), -1));
        scrim.setOnClickListener(v -> ((ViewGroup) scrim.getParent()).removeView(scrim));
        addContentView(scrim, new ViewGroup.LayoutParams(-1, -1));
    }

    private void showMore() {
        final String[] labels = {"Playlists", "History", "Downloads", "Trending", "Trending music", "Trending gaming", "Live", "Settings"};
        new AlertDialog.Builder(this).setItems(labels, (d, w) -> {
            switch (w) {
                case 0: showPlaylists(); break;
                case 1: showHistory(); break;
                case 2: showDownloads(); break;
                case 3: loadKiosk("Trending", "Trending"); break;
                case 4: loadKiosk("trending_music", "Trending music"); break;
                case 5: loadKiosk("trending_gaming", "Trending gaming"); break;
                case 6: loadKiosk("live", "Live"); break;
                default: showSettings();
            }
        }).show();
    }

    private static final String[][] COUNTRIES = {
            {"SA", "Saudi Arabia"}, {"EG", "Egypt"}, {"AE", "United Arab Emirates"}, {"KW", "Kuwait"}, {"QA", "Qatar"},
            {"BH", "Bahrain"}, {"OM", "Oman"}, {"JO", "Jordan"}, {"LB", "Lebanon"}, {"IQ", "Iraq"}, {"SY", "Syria"},
            {"PS", "Palestine"}, {"YE", "Yemen"}, {"SD", "Sudan"}, {"LY", "Libya"}, {"TN", "Tunisia"}, {"DZ", "Algeria"},
            {"MA", "Morocco"}, {"TR", "Turkey"}, {"US", "United States"}, {"GB", "United Kingdom"}, {"CA", "Canada"},
            {"AU", "Australia"}, {"DE", "Germany"}, {"FR", "France"}, {"ES", "Spain"}, {"IT", "Italy"}, {"RU", "Russia"},
            {"IN", "India"}, {"PK", "Pakistan"}, {"ID", "Indonesia"}, {"BR", "Brazil"}, {"JP", "Japan"}, {"KR", "South Korea"}};

    private String contentCountry() {
        return prefs.getString("cc", "SA");
    }

    private String contentLang() {
        return prefs.getString("cl", "ar");
    }

    private void applyContentLocale() {
        try {
            NewPipe.setupLocalization(new Localization(contentLang(), contentCountry()),
                    new org.schabi.newpipe.extractor.localization.ContentCountry(contentCountry()));
        } catch (Throwable ignored) {
        }
    }

    private String ccName(String code) {
        String en = new Locale("", code).getDisplayCountry(Locale.ENGLISH);
        String ar = new Locale("", code).getDisplayCountry(new Locale("ar"));
        if (en == null || en.isEmpty()) en = code;
        if (ar == null || ar.isEmpty() || ar.equals(en)) return en;
        return en + " / " + ar;
    }

    private String ccNameForQuery() {
        String n = new Locale("", contentCountry()).getDisplayCountry("ar".equals(contentLang()) ? new Locale("ar") : Locale.ENGLISH);
        return (n == null || n.isEmpty()) ? contentCountry() : n;
    }

    private void refreshCc() {
        if (ccBtn != null) ccBtn.setText("\uD83C\uDF10 " + contentCountry() + " \u25BE");
    }

    private void showCountryPicker() {
        showCountryPicker(null);
    }

    private void showCountryPicker(final Runnable after) {
        String[] names = new String[COUNTRIES.length];
        for (int i = 0; i < names.length; i++) {
            String mark = COUNTRIES[i][0].equals(contentCountry()) ? "\u2714 " : "";
            names[i] = mark + ccName(COUNTRIES[i][0]) + " (" + COUNTRIES[i][0] + ")";
        }
        new AlertDialog.Builder(this).setTitle("Country / \u0627\u0644\u062F\u0648\u0644\u0629").setItems(names, (d, w) -> {
            prefs.edit().putString("cc", COUNTRIES[w][0]).apply();
            applyContentLocale();
            refreshCc();
            if (after != null) after.run();
            else Toast.makeText(this, "Content country: " + ccName(COUNTRIES[w][0]) + ". Reload Trending / Live / search.", Toast.LENGTH_LONG).show();
        }).show();
    }

    private void showSettings() {
        final String[] labels = {
                "Content country (now " + contentCountry() + "): tap to change",
                "Content language (now " + ("ar".equals(contentLang()) ? "Arabic" : "English") + "): tap to toggle",
                "Max video quality (now " + maxHeight() + "p): tap to change",
                "Autoplay next in list (now " + (prefs.getBoolean("autonext", true) ? "on" : "off") + "): tap to toggle",
                "Background play (now " + (prefs.getBoolean("bg", true) ? "on" : "off") + "): tap to toggle",
                "Picture-in-picture on Home (now " + (prefs.getBoolean("pip", true) ? "on" : "off") + "): tap to toggle",
                "Clear history",
                "Export follows, history, bookmarks & settings (file)",
                "Import from a backup file"};
        new AlertDialog.Builder(this).setTitle("Settings").setItems(labels, (d, w) -> {
            if (w == 0) {
                showCountryPicker();
            } else if (w == 1) {
                prefs.edit().putString("cl", "ar".equals(contentLang()) ? "en" : "ar").apply();
                applyContentLocale();
                Toast.makeText(this, "Content language: " + ("ar".equals(contentLang()) ? "Arabic" : "English"), Toast.LENGTH_SHORT).show();
            } else if (w == 2) {
                final int[] opts = {360, 480, 720, 1080};
                String[] ol = {"360p", "480p", "720p", "1080p"};
                new AlertDialog.Builder(this).setTitle("Max video quality").setItems(ol, (d2, w2) -> {
                    prefs.edit().putInt("maxh", opts[w2]).apply();
                    Toast.makeText(this, "Max quality " + opts[w2] + "p", Toast.LENGTH_SHORT).show();
                }).show();
            } else if (w == 3) {
                prefs.edit().putBoolean("autonext", !prefs.getBoolean("autonext", true)).apply();
                Toast.makeText(this, "Autoplay next: " + (prefs.getBoolean("autonext", true) ? "on" : "off"), Toast.LENGTH_SHORT).show();
            } else if (w == 4) {
                prefs.edit().putBoolean("bg", !prefs.getBoolean("bg", true)).apply();
                Toast.makeText(this, "Background play: " + (prefs.getBoolean("bg", true) ? "on" : "off"), Toast.LENGTH_SHORT).show();
            } else if (w == 5) {
                prefs.edit().putBoolean("pip", !prefs.getBoolean("pip", true)).apply();
                Toast.makeText(this, "Picture-in-picture: " + (prefs.getBoolean("pip", true) ? "on" : "off"), Toast.LENGTH_SHORT).show();
            } else if (w == 6) {
                prefs.edit().putString("history", "[]").apply();
                Toast.makeText(this, "History cleared", Toast.LENGTH_SHORT).show();
            } else if (w == 7) {
                Intent ei = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json").putExtra(Intent.EXTRA_TITLE, "YusufMawj-backup.json");
                try {
                    startActivityForResult(ei, REQ_EXPORT);
                } catch (Exception e) {
                    Toast.makeText(this, "No file picker available: " + e, Toast.LENGTH_LONG).show();
                }
            } else {
                Intent ii = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                try {
                    startActivityForResult(ii, REQ_IMPORT);
                } catch (Exception e) {
                    Toast.makeText(this, "No file picker available: " + e, Toast.LENGTH_LONG).show();
                }
            }
        }).show();
    }

    private static final int REQ_EXPORT = 7001, REQ_IMPORT = 7002;

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri u = data.getData();
        if (req == REQ_EXPORT) {
            try {
                String text = BackupData.toJson(prefs.getAll()).toString(2);
                try (java.io.OutputStream o = getContentResolver().openOutputStream(u, "wt")) {
                    o.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                Toast.makeText(this, "Backup saved (" + text.length() + " characters)", Toast.LENGTH_LONG).show();
            } catch (Throwable e) {
                Toast.makeText(this, "Export failed: " + e, Toast.LENGTH_LONG).show();
            }
        } else if (req == REQ_IMPORT) {
            try {
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                try (java.io.InputStream in = getContentResolver().openInputStream(u)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0 && bo.size() < 5_000_000) bo.write(buf, 0, n);
                }
                java.util.Map<String, Object> out = BackupData.importMerge(
                        new JSONObject(new String(bo.toByteArray(), java.nio.charset.StandardCharsets.UTF_8)), prefs.getAll());
                android.content.SharedPreferences.Editor ed = prefs.edit();
                for (java.util.Map.Entry<String, Object> e : out.entrySet()) {
                    Object v = e.getValue();
                    if (v instanceof String) ed.putString(e.getKey(), (String) v);
                    else if (v instanceof Boolean) ed.putBoolean(e.getKey(), (Boolean) v);
                    else if (v instanceof Integer) ed.putInt(e.getKey(), (Integer) v);
                }
                ed.apply();
                loadSubs();
                Toast.makeText(this, "Imported " + out.size() + " items. Follows now: " + subs.size(), Toast.LENGTH_LONG).show();
            } catch (Throwable e) {
                Toast.makeText(this, "Import failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    private void showAbout() {
        String vn = "";
        try { vn = " " + getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { }
        String t = "YusufMawj" + vn + "\n\n"
                + "An unofficial YouTube client. Not affiliated with YouTube or Google, "
                + "and not NewPipe.\n\n"
                + "Licensed under GPL-3.0-or-later. Source code: github.com/YusufMawj/YusufMawj-Android\n\n"
                + "Uses NewPipeExtractor (GPL-3.0) by Team NewPipe, AndroidX Media3 (Apache-2.0), "
                + "OkHttp (Apache-2.0), jsoup (MIT), Rhino (MPL-2.0).\n\n"
                + "Use of YouTube content may be subject to YouTube's Terms of Service; "
                + "you are responsible for how you use this app. No DRM or paywall bypass.";
        final float dn = getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding((int) (20 * dn), (int) (8 * dn), (int) (20 * dn), 0);
        TextView body = new TextView(this);
        body.setText(t);
        body.setTextColor(DLG_TEXT);
        body.setTextSize(14);
        box.addView(body);
        box.addView(ContactLinks.build(this, DLG_TEXT, dn));
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(box);
        new AlertDialog.Builder(this).setTitle("About").setIcon(R.mipmap.ic_launcher).setView(sv)
                .setPositiveButton("OK", null).show();
    }

    private static final String[] SORT_LABELS = {"Most relevant / \u0627\u0644\u0623\u0643\u062B\u0631 \u0635\u0644\u0629", "Newest first / \u0627\u0644\u0623\u062D\u062F\u062B \u0623\u0648\u0644\u0627\u064B", "Oldest first / \u0627\u0644\u0623\u0642\u062F\u0645 \u0623\u0648\u0644\u0627\u064B", "Most viewed / \u0627\u0644\u0623\u0643\u062B\u0631 \u0645\u0634\u0627\u0647\u062F\u0629", "Least viewed / \u0627\u0644\u0623\u0642\u0644 \u0645\u0634\u0627\u0647\u062F\u0629"};

    private int sortMode() {
        return prefs.getInt("sort_mode", 1);
    }

    private void applySort() {
        List<Vid> srt = new ArrayList<>(searchAll);
        Vid.sortBy(srt, sortMode());
        items.clear();
        items.addAll(srt);
        adapter.notifyDataSetChanged();
        refreshSortBar();
    }

    private void refreshSortBar() {
        if (bSort == null || sortBar == null) return;
        boolean show = mode == 0 && "search".equals(listKind) && !searchAll.isEmpty();
        sortBar.setVisibility(show ? View.VISIBLE : View.GONE);
        bSort.setText("Sort / \u062A\u0631\u062A\u064A\u0628: " + SORT_LABELS[sortMode()] + " \u25BE");
    }

    private void showSortPicker() {
        new AlertDialog.Builder(this).setTitle("Sort results / \u062A\u0631\u062A\u064A\u0628 \u0627\u0644\u0646\u062A\u0627\u0626\u062C")
                .setItems(SORT_LABELS, (d, w) -> {
                    prefs.edit().putInt("sort_mode", w).apply();
                    applySort();
                }).show();
    }

    /** Meta line: "125K views  \u2022  3 days ago"; views hidden when unavailable. */
    private String metaFor(Vid it, boolean noUploader) {
        StringBuilder sb = new StringBuilder();
        androidx.core.text.BidiFormatter bf = androidx.core.text.BidiFormatter.getInstance("ar".equals(contentLang()));
        if (it.views >= 0) sb.append(bf.unicodeWrap(Vid.fmtViews(it.views, "ar".equals(contentLang()))));
        if (it.when != null && !it.when.isEmpty()) {
            if (sb.length() > 0) sb.append("  \u2022  ");
            sb.append(bf.unicodeWrap(it.when));
        }
        if (sb.length() == 0) return "";
        return noUploader ? sb.toString() : "  \u2022  " + sb;
    }

    private class ResultAdapter extends ArrayAdapter<Vid> {
        private boolean plain;

        ResultAdapter() {
            super(MainActivity.this, 0, items);
        }

        ResultAdapter(List<Vid> data) {
            super(MainActivity.this, 0, data);
            plain = true;
        }

        @Override
        public View getView(int pos, View cv, ViewGroup parent) {
            LinearLayout row;
            ImageView img;
            TextView title;
            TextView sub;
            TextView badge = null;
            if (cv == null) {
                row = new LinearLayout(MainActivity.this);
                row.setPadding(dp(4), dp(6), dp(4), dp(6));
                img = new ImageView(MainActivity.this);
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                img.setBackgroundColor(Color.DKGRAY);
                FrameLayout fl = new FrameLayout(MainActivity.this);
                fl.addView(img, new FrameLayout.LayoutParams(-1, -1));
                badge = new TextView(MainActivity.this);
                badge.setTextColor(Color.WHITE);
                badge.setTextSize(11);
                badge.setPadding(dp(4), dp(1), dp(4), dp(1));
                FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
                blp.setMargins(0, 0, dp(3), dp(3));
                fl.addView(badge, blp);
                row.addView(fl, new LinearLayout.LayoutParams(dp(128), dp(72)));
                LinearLayout col = new LinearLayout(MainActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setPadding(dp(10), 0, 0, 0);
                title = new TextView(MainActivity.this);
                title.setTextColor(Color.WHITE);
                title.setMaxLines(2);
                sub = new TextView(MainActivity.this);
                sub.setTextColor(Color.LTGRAY);
                sub.setTextSize(12);
                TextView up = new TextView(MainActivity.this);
                up.setTextSize(12);
                up.setSingleLine(true);
                up.setEllipsize(android.text.TextUtils.TruncateAt.END);
                up.setMaxWidth(dp(170));
                up.setPadding(0, dp(6), dp(4), dp(6));
                up.setContentDescription("channel link");
                LinearLayout subRow = new LinearLayout(MainActivity.this);
                subRow.setOrientation(LinearLayout.HORIZONTAL);
                subRow.setGravity(Gravity.CENTER_VERTICAL);
                subRow.addView(up);
                subRow.addView(sub);
                col.addView(title);
                col.addView(subRow);
                row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
                row.setTag(new Object[]{img, title, sub, badge, up});
            } else {
                row = (LinearLayout) cv;
            }
            Object[] h = (Object[]) row.getTag();
            img = (ImageView) h[0];
            title = (TextView) h[1];
            sub = (TextView) h[2];
            badge = (TextView) h[3];
            TextView up = (TextView) h[4];
            Vid it = getItem(pos);
            boolean isNew = !plain && mode == 1 && pos < newFlags.size() && newFlags.get(pos);
            title.setText((isNew ? "[NEW] " : "") + it.name);
            long d = it.dur;
            String dur = d > 0 ? String.format(Locale.US, "%d:%02d", d / 60, d % 60) : "live";
            String when = it.when == null ? "" : "  \u2022  " + it.when;
            final String upName = it.uploader == null ? "" : it.uploader;
            final String chu = it.chUrl;
            up.setText(upName);
            up.setVisibility(upName.isEmpty() ? View.GONE : View.VISIBLE);
            sub.setTextDirection("ar".equals(contentLang()) ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
            sub.setText(metaFor(it, upName.isEmpty()));
            boolean link = !plain && chu != null && !chu.isEmpty();
            up.setTextColor(link ? Color.parseColor("#8AB4F8") : Color.LTGRAY);
            up.setPaintFlags(link ? (up.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG) : (up.getPaintFlags() & ~android.graphics.Paint.UNDERLINE_TEXT_FLAG));
            up.setClickable(link);
            up.setOnClickListener(link ? v -> openChannelProfile(chu, upName) : null);
            if (d > 0) {
                badge.setText(dur);
                badge.setBackgroundColor(Color.parseColor("#CC000000"));
            } else {
                badge.setText("LIVE");
                badge.setBackgroundColor(Color.parseColor("#E53935"));
            }
            img.setImageBitmap(null);
            final String turl = it.thumb;
            img.setTag(turl);
            if (turl != null) {
                final ImageView fi = img;
                io.execute(() -> {
                    try {
                        HttpURLConnection c = (HttpURLConnection) new URL(turl).openConnection();
                        InputStream in = c.getInputStream();
                        final Bitmap bm = BitmapFactory.decodeStream(in);
                        in.close();
                        runOnUiThread(() -> {
                            if (turl.equals(fi.getTag())) fi.setImageBitmap(bm);
                        });
                    } catch (Throwable ignored) {
                    }
                });
            }
            return row;
        }
    }
}
