import re, sys
M = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
s = open(M, encoding="utf-8").read()

def rep(old, new, count=1):
    global s
    c = s.count(old)
    if c != count:
        print("PATCHFAIL literal x%d (want %d): %s" % (c, count, old[:80])); sys.exit(1)
    s = s.replace(old, new)

def rer(pat, new, count=1):
    global s
    s, n = re.subn(pat, lambda m: new.replace("@@", m.group(0)), s, flags=re.S)
    if n != count:
        print("PATCHFAIL regex x%d (want %d): %s" % (n, count, pat[:80])); sys.exit(1)

# ---- 1. floating control row + collapsed secondary actions + feed panel (UI build)
rep('        box.addView(tb);\n', r'''        final Button tbFeed = new Button(this);
        tbFeed.setText("Feed");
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
''')
rep('        actions.addView(bCast, new LinearLayout.LayoutParams(0, -2, 1f));\n',
    '        final Button bMore = new Button(this);\n        bMore.setText("More \\u25BE");\n        actions.addView(bMore, new LinearLayout.LayoutParams(0, -2, 1f));\n')
rep('        row2.addView(bPl, new LinearLayout.LayoutParams(0, -2, 1f));\n',
    '''        row2.addView(bCast, new LinearLayout.LayoutParams(0, -2, 1f));
        row2.addView(bPl, new LinearLayout.LayoutParams(0, -2, 1f));
        row2.setVisibility(View.GONE);
        bMore.setOnClickListener(v -> {
            boolean o = row2.getVisibility() != View.VISIBLE;
            row2.setVisibility(o ? View.VISIBLE : View.GONE);
            bMore.setText(o ? "More \\u25B4" : "More \\u25BE");
        });
''')
rep('        root.addView(box);\n', r'''        root.addView(box);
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
            queue = new ArrayList<>(panelData);
            queuePos = pos;
            if (lmode() != 2) panelOpen = false;
            play(panelData.get(pos).url, panelData.get(pos).name);
            applyPlayerLayout();
        });
        feedPanel.addView(feedListView, new LinearLayout.LayoutParams(-1, -1));
        root.addView(feedPanel, new LinearLayout.LayoutParams(-1, 0, 1f));
''')

# ---- 2. helpers + layout engine
rep('    private void handleIntent() {', r'''    private LinearLayout rootView, feedPanel;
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
        List<Vid> src = !feedAll.isEmpty() ? feedAll : (queue != null && !queue.isEmpty() ? queue : loadVids("history"));
        for (int i = 0; i < src.size() && i < 150; i++) panelData.add(src.get(i));
        panelAdapter.notifyDataSetChanged();
    }

    private void swipeVideo(int d) {
        if (queue == null || queue.isEmpty()) {
            Toast.makeText(this, "No other video in the queue. Start a video from a list or the Feed panel.", Toast.LENGTH_SHORT).show();
            return;
        }
        int n = queuePos + d;
        if (n < 0 || n >= queue.size()) {
            Toast.makeText(this, d > 0 ? "Last video in the queue" : "First video in the queue", Toast.LENGTH_SHORT).show();
            return;
        }
        queuePos = n;
        play(queue.get(n).url, queue.get(n).name);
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

    private void handleIntent() {''')

# ---- 3. wire into existing flows
rep('            status.setText("Playing: " + PlayerHolder.title);', '            status.setText("Playing: " + PlayerHolder.title);\n            hookVideoSize();\n            applyPlayerLayout();')
rer(r'playerBox\.setVisibility\(View\.VISIBLE\);\s+playerActions\.setVisibility\(View\.VISIBLE\);',
    'hookVideoSize();\n        playerBox.setVisibility(View.VISIBLE);\n        applyPlayerLayout();')
rer(r'int vis = inPip \? View\.GONE : View\.VISIBLE;.*?playerBox\.setLayoutParams\(lp\);',
    'inPipMode = inPip;\n        playerView.setUseController(!inPip);\n        playerTitle.setVisibility(inPip ? View.GONE : View.VISIBLE);\n        applyPlayerLayout();')
s2 = s
rer(r'private void toggleFullscreen\(\) \{.*?\n    \}\n', '''private void toggleFullscreen() {
        fullscreen = !fullscreen;
        setRequestedOrientation(fullscreen ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        ovFs.setText(fullscreen ? "Exit full" : "Full");
        applyPlayerLayout();
    }
''')
rer(r'playerBox\.setVisibility\(View\.GONE\);\s+playerActions\.setVisibility\(View\.GONE\);',
    '@@\n            applyPlayerLayout();')
rep('runOnUiThread(() -> status.setText("Could not load: " + e));',
    'runOnUiThread(() -> {\n                    status.setText("Could not load: " + e);\n                    Toast.makeText(this, "Could not load: " + e, Toast.LENGTH_LONG).show();\n                });')
open(M, "w", encoding="utf-8").write(s)

# ---- 4. instrumented layout test
T = '''package com.yusufmawj.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.UiDevice;

import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Layout-engine checks with the player box forced visible (no network video needed). */
public class PlayerLayoutTest {
    private static Object get(Object o, String n) throws Exception {
        Field f = MainActivity.class.getDeclaredField(n);
        f.setAccessible(true);
        return f.get(o);
    }

    private static void call(Object o, String n, Class<?>[] t, Object... a) throws Exception {
        Method m = MainActivity.class.getDeclaredMethod(n, t);
        m.setAccessible(true);
        m.invoke(o, a);
    }

    private static void shot(UiDevice d, String name) throws Exception {
        d.executeShellCommand("mkdir -p /data/local/tmp/shots");
        d.executeShellCommand("screencap -p /data/local/tmp/shots/" + name + ".png");
    }

    private static void layout(ActivityScenario<MainActivity> sc, int mode, boolean open) throws Exception {
        sc.onActivity(a -> {
            try {
                ((View) get(a, "playerBox")).setVisibility(View.VISIBLE);
                Field f = MainActivity.class.getDeclaredField("panelOpen");
                f.setAccessible(true);
                f.setBoolean(a, open);
                call(a, "setLayoutMode", new Class<?>[]{int.class}, mode);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(900);
    }

    @Test
    public void immersiveStandardBrowseLayouts() throws Exception {
        UiDevice d = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        ActivityScenario<MainActivity> sc = ActivityScenario.launch(MainActivity.class);
        Thread.sleep(1500);
        layout(sc, 0, false);
        shot(d, "20_player_immersive");
        sc.onActivity(a -> {
            try {
                View pb = (View) get(a, "playerBox");
                View root = (View) get(a, "rootView");
                assertEquals("player uses full width", root.getWidth(), pb.getWidth());
                assertTrue("player is tall enough", pb.getHeight() >= 150 * a.getResources().getDisplayMetrics().density * 0.9f);
                assertEquals("chrome hidden in immersive", View.GONE, ((View) get(a, "status")).getVisibility());
                assertEquals("handle visible", View.VISIBLE, ((View) get(a, "feedHandle")).getVisibility());
                assertEquals("feed panel collapsed by default", View.GONE, ((View) get(a, "feedPanel")).getVisibility());
                assertEquals("controls hidden by default", View.GONE, ((View) get(a, "ctlScroll")).getVisibility());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        layout(sc, 0, true);
        shot(d, "21_player_feed_open");
        sc.onActivity(a -> {
            try {
                assertEquals("panel expands", View.VISIBLE, ((View) get(a, "feedPanel")).getVisibility());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        layout(sc, 1, false);
        shot(d, "22_player_standard");
        sc.onActivity(a -> {
            try {
                assertEquals("chrome back in standard", View.VISIBLE, ((View) get(a, "status")).getVisibility());
                assertEquals("no handle in standard", View.GONE, ((View) get(a, "feedHandle")).getVisibility());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        layout(sc, 2, false);
        shot(d, "23_player_browse");
        sc.onActivity(a -> {
            try {
                assertEquals("browse shows the feed list", View.VISIBLE, ((View) get(a, "feedPanel")).getVisibility());
                assertEquals("browse hides chrome", View.GONE, ((View) get(a, "status")).getVisibility());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        layout(sc, 0, false);
        sc.close();
    }

    @Test
    public void landscapeIsFullscreenVideo() throws Exception {
        UiDevice d = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        ActivityScenario<MainActivity> sc = ActivityScenario.launch(MainActivity.class);
        Thread.sleep(1500);
        layout(sc, 0, false);
        sc.onActivity(a -> a.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
        Thread.sleep(2500);
        shot(d, "24_player_landscape");
        sc.onActivity(a -> {
            try {
                View pb = (View) get(a, "playerBox");
                View root = (View) get(a, "rootView");
                assertEquals("landscape: video fills the height", root.getHeight(), pb.getHeight());
                assertEquals("landscape: nav hidden", View.GONE, ((View) get(a, "status")).getVisibility());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        sc.onActivity(a -> a.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
        Thread.sleep(1500);
        sc.close();
    }
}
'''
open("app/src/androidTest/java/com/yusufmawj/app/PlayerLayoutTest.java", "w", encoding="utf-8").write(T)

G = "app/build.gradle"
g = open(G, encoding="utf-8").read()
if g.count("versionCode 32") != 1 or g.count("'0.23.0'") != 1: print("PATCHFAIL gradle"); sys.exit(1)
g = g.replace("versionCode 32", "versionCode 33").replace("'0.23.0'", "'0.24.0'")
open(G, "w", encoding="utf-8").write(g)
open("VERSION", "w").write("0.24.0\n")
print("dl24 applied")
