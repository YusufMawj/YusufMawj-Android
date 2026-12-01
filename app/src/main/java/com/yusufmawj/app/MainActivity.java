package com.yusufmawj.app;

import android.app.Activity;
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
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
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
    private TextView status;
    private FrameLayout playerBox;
    private PlayerView playerView;
    private TextView playerTitle;
    private ExoPlayer player;
    private final List<StreamInfoItem> items = new ArrayList<>();
    private ResultAdapter adapter;

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        NewPipe.init(new AppDownloader(), Localization.fromLocale(Locale.getDefault()));
        buildUi();
        handleIntent();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0E1520"));
        root.setPadding(dp(8), dp(28), dp(8), dp(8));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        input = new EditText(this);
        input.setHint("Search YouTube or paste a link");
        input.setHintTextColor(Color.GRAY);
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

        status = new TextView(this);
        status.setTextColor(Color.LTGRAY);
        status.setPadding(dp(4), dp(6), dp(4), dp(6));
        status.setText("Type a search or paste a YouTube link.");
        root.addView(status);

        list = new ListView(this);
        list.setDividerHeight(0);
        adapter = new ResultAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> play(items.get(pos).getUrl(), items.get(pos).getName()));
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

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
        root.addView(playerBox, new LinearLayout.LayoutParams(-1, dp(240)));

        setContentView(root);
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
        if (q.contains("youtu.be/") || q.contains("youtube.com/")) {
            play(q, q);
            return;
        }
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
                    items.clear();
                    items.addAll(out);
                    adapter.notifyDataSetChanged();
                    status.setText(out.size() + " results");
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
                runOnUiThread(() -> status.setText("Could not load: " + e));
            }
        });
    }

    private void startPlayer(StreamInfo s) {
        DefaultHttpDataSource.Factory dsf = new DefaultHttpDataSource.Factory()
                .setUserAgent(AppDownloader.USER_AGENT)
                .setAllowCrossProtocolRedirects(true);
        ProgressiveMediaSource.Factory pf = new ProgressiveMediaSource.Factory(dsf);

        VideoStream bestVideoOnly = null;
        for (VideoStream v : s.getVideoOnlyStreams()) {
            if (v.getFormat() == MediaFormat.MPEG_4 && v.getHeight() <= 720
                    && (bestVideoOnly == null || v.getHeight() > bestVideoOnly.getHeight())) {
                bestVideoOnly = v;
            }
        }
        AudioStream bestAudio = null;
        for (AudioStream a : s.getAudioStreams()) {
            if (a.getFormat() == MediaFormat.M4A
                    && (bestAudio == null || a.getAverageBitrate() > bestAudio.getAverageBitrate())) {
                bestAudio = a;
            }
        }
        VideoStream bestMuxed = null;
        for (VideoStream v : s.getVideoStreams()) {
            if (bestMuxed == null || v.getHeight() > bestMuxed.getHeight()) bestMuxed = v;
        }

        MediaSource src = null;
        String how = "";
        if (bestVideoOnly != null && bestAudio != null) {
            src = new MergingMediaSource(
                    pf.createMediaSource(MediaItem.fromUri(bestVideoOnly.getContent())),
                    pf.createMediaSource(MediaItem.fromUri(bestAudio.getContent())));
            how = bestVideoOnly.getHeight() + "p video+audio";
        } else if (bestMuxed != null) {
            src = pf.createMediaSource(MediaItem.fromUri(bestMuxed.getContent()));
            how = bestMuxed.getHeight() + "p";
        } else if (bestAudio != null) {
            src = pf.createMediaSource(MediaItem.fromUri(bestAudio.getContent()));
            how = "audio only";
        } else if (s.getHlsUrl() != null && !s.getHlsUrl().isEmpty()) {
            src = new HlsMediaSource.Factory(dsf).createMediaSource(MediaItem.fromUri(s.getHlsUrl()));
            how = "HLS";
        }
        if (src == null) {
            status.setText("No playable stream found for this video.");
            return;
        }
        releasePlayer();
        player = new ExoPlayer.Builder(this).build();
        player.addListener(new Player.Listener() {
            @Override
            public void onPlayerError(PlaybackException error) {
                status.setText("Playback error: " + error.getErrorCodeName());
            }
        });
        playerView.setPlayer(player);
        player.setMediaSource(src);
        player.prepare();
        player.setPlayWhenReady(true);
        playerTitle.setText(s.getName());
        playerBox.setVisibility(View.VISIBLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        status.setText("Playing (" + how + "): " + s.getName());
    }

    private void releasePlayer() {
        if (player != null) {
            player.release();
            player = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (playerBox.getVisibility() == View.VISIBLE) {
            releasePlayer();
            playerBox.setVisibility(View.GONE);
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (player != null) player.pause();
    }

    @Override
    protected void onDestroy() {
        releasePlayer();
        io.shutdownNow();
        super.onDestroy();
    }

    private void showAbout() {
        String t = "YusufMawj 0.1.0\n\n"
                + "An unofficial YouTube client. Not affiliated with YouTube or Google, "
                + "and not NewPipe.\n\n"
                + "Licensed under GPL-3.0-or-later. Source code: github.com/YusufMawj/YusufMawj-Android\n\n"
                + "Uses NewPipeExtractor (GPL-3.0) by Team NewPipe, AndroidX Media3 (Apache-2.0), "
                + "OkHttp (Apache-2.0), jsoup (MIT), Rhino (MPL-2.0).\n\n"
                + "Use of YouTube content may be subject to YouTube's Terms of Service; "
                + "you are responsible for how you use this app. No DRM or paywall bypass.";
        new AlertDialog.Builder(this).setTitle("About").setMessage(t)
                .setPositiveButton("OK", null).show();
    }

    private class ResultAdapter extends ArrayAdapter<StreamInfoItem> {
        ResultAdapter() {
            super(MainActivity.this, 0, items);
        }

        @Override
        public View getView(int pos, View cv, ViewGroup parent) {
            LinearLayout row;
            ImageView img;
            TextView title;
            TextView sub;
            if (cv == null) {
                row = new LinearLayout(MainActivity.this);
                row.setPadding(dp(4), dp(6), dp(4), dp(6));
                img = new ImageView(MainActivity.this);
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                img.setBackgroundColor(Color.DKGRAY);
                row.addView(img, new LinearLayout.LayoutParams(dp(128), dp(72)));
                LinearLayout col = new LinearLayout(MainActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setPadding(dp(10), 0, 0, 0);
                title = new TextView(MainActivity.this);
                title.setTextColor(Color.WHITE);
                title.setMaxLines(2);
                sub = new TextView(MainActivity.this);
                sub.setTextColor(Color.LTGRAY);
                sub.setTextSize(12);
                col.addView(title);
                col.addView(sub);
                row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
                row.setTag(new Object[]{img, title, sub});
            } else {
                row = (LinearLayout) cv;
            }
            Object[] h = (Object[]) row.getTag();
            img = (ImageView) h[0];
            title = (TextView) h[1];
            sub = (TextView) h[2];
            StreamInfoItem it = getItem(pos);
            title.setText(it.getName());
            long d = it.getDuration();
            String dur = d > 0 ? String.format(Locale.US, "%d:%02d", d / 60, d % 60) : "live";
            sub.setText(it.getUploaderName() + "  \u2022  " + dur);
            img.setImageBitmap(null);
            final String turl = it.getThumbnails().isEmpty() ? null : it.getThumbnails().get(0).getUrl();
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
