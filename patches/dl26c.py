import sys
M = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
s = open(M, encoding="utf-8").read()


def rep(old, new, label):
    global s
    if s.count(old) != 1:
        print("PATCHFAIL " + label + " count=" + str(s.count(old)))
        sys.exit(1)
    s = s.replace(old, new)


# the swipe layer now wraps the whole screen (root), so the player + Feed panel screen follows the finger too
i0 = s.index("        swipeHost = new SwipeBackLayout(this, list, new SwipeBackLayout.Host() {")
i1 = s.index("        chrome.add(swipeHost);\n") + len("        chrome.add(swipeHost);\n")
s = s[:i0] + '''        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        chrome.add(list);
''' + s[i1:]

rep("        setContentView(root);", '''        swipeHost = new SwipeBackLayout(this, root, new SwipeBackLayout.Host() {
            @Override
            public boolean canSwipe(android.view.MotionEvent ev) {
                swipeHost.configure(prefs.getInt("sb_dist_pct", 30) / 100f, prefs.getInt("sb_vel_dp", 800));
                if (fullscreen || playerBox == null) return false;
                if (playerBox.getVisibility() == View.VISIBLE) {
                    // never start on the video area: seeking, controls and swipe-between-videos stay as they were
                    int[] loc = new int[2];
                    playerBox.getLocationOnScreen(loc);
                    float x = ev.getRawX(), y = ev.getRawY();
                    boolean onVideo = x >= loc[0] && x <= loc[0] + playerBox.getWidth() && y >= loc[1] && y <= loc[1] + playerBox.getHeight();
                    return !onVideo;
                }
                return mode != 0;
            }

            @Override
            public void onSwipeBack() {
                if (playerBox.getVisibility() == View.VISIBLE) closePlayerScreen();
                else setMode(0);
            }
        });
        setContentView(swipeHost);''', "setContentView")

rep('''        if (playerBox.getVisibility() == View.VISIBLE) {
            releasePlayer();
            playerBox.setVisibility(View.GONE);
            playerActions.setVisibility(View.GONE);
            applyPlayerLayout();
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else if (mode != 0) {''', '''        if (playerBox.getVisibility() == View.VISIBLE) {
            closePlayerScreen();
        } else if (mode != 0) {''', "onBackPressed")

rep('''    @Override
    protected void onStart() {
        super.onStart();''', '''    /** Same as the Back button on the player screen: stops the video and shows the screen underneath. */
    private void closePlayerScreen() {
        releasePlayer();
        playerBox.setVisibility(View.GONE);
        playerActions.setVisibility(View.GONE);
        applyPlayerLayout();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override
    protected void onStart() {
        super.onStart();''', "closePlayerScreen")
open(M, "w", encoding="utf-8").write(s)

L = "app/src/main/java/com/yusufmawj/app/SwipeBackLayout.java"
l = open(L, encoding="utf-8").read()
if l.count("boolean canSwipe();") != 1 or l.count("host.canSwipe()") != 1:
    print("PATCHFAIL layout"); sys.exit(1)
l = l.replace("boolean canSwipe();", "boolean canSwipe(MotionEvent downEvent);").replace("host.canSwipe()", "host.canSwipe(ev)")
open(L, "w", encoding="utf-8").write(l)

T = "app/src/androidTest/java/com/yusufmawj/app/SwipeBackUiTest.java"
t = open(T, encoding="utf-8").read()
old = '((View) get(a, "list")).getTranslationX()'
if t.count(old) != 2:
    print("PATCHFAIL test list count=" + str(t.count(old))); sys.exit(1)
t = t.replace(old, '((SwipeBackLayout) get(a, "swipeHost")).getChildAt(1).getTranslationX()')
open(T, "w", encoding="utf-8").write(t)
print("dl26c applied")
