import sys


def load(p):
    return open(p, encoding="utf-8").read()


def need(s, old, label):
    if s.count(old) != 1:
        print("PATCHFAIL " + label + " count=" + str(s.count(old)))
        sys.exit(1)


S = "app/src/main/java/com/yusufmawj/app/SwipeBackLayout.java"
s = load(S)
old = '''        if (ax > slop && ax > ay * 1.2f) {'''
need(s, old, "claim1")
s = s.replace(old, '''        if (ax > slop && ax >= ay * 0.8f) {''')
old = '''        if (ay > slop && ay > ax * 1.2f || ay > slop * 3 || ax > slop * 3) {
            state = IGNORE;
        }'''
need(s, old, "claim2")
s = s.replace(old, '''        // a thumb swipe starts with some vertical wobble, so only lock to the list once it is clearly vertical
        if (ay > slop * 2 && ay > ax * 1.6f || ay > slop * 6 || ax > slop * 6) {
            state = IGNORE;
        }''')
open(S, "w", encoding="utf-8").write(s)

M = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
m = load(M)
old = '''                    // never start on the video area: seeking, controls and swipe-between-videos stay as they were
'''
need(m, old, "can1")
m = m.replace(old, '''                    // on the video area only a swipe that starts at a screen edge goes back, so seeking, controls and
                    // swipe-between-videos stay as they were; everywhere else on the screen a swipe goes back
''')
old = "                    return !onVideo;"
need(m, old, "can2")
m = m.replace(old, '''                    if (!onVideo) return true;
                    return x <= dp(32) || x >= getResources().getDisplayMetrics().widthPixels - dp(32);''')
open(M, "w", encoding="utf-8").write(m)

T = "app/src/androidTest/java/com/yusufmawj/app/SwipeBackUiTest.java"
t = load(T)
need(t, "    @Test\n    public void homeModeIsNotSwipeable()", "test")
newtests = '''    private static void showPlayer(MainActivity a) throws Exception {
        Field f = MainActivity.class.getDeclaredField("playerBox");
        f.setAccessible(true);
        View box = (View) f.get(a);
        box.setVisibility(View.VISIBLE);
        Method m = MainActivity.class.getDeclaredMethod("applyPlayerLayout");
        m.setAccessible(true);
        m.invoke(a);
    }

    private static int[] playerGeometry(MainActivity a) throws Exception {
        Field f = MainActivity.class.getDeclaredField("playerBox");
        f.setAccessible(true);
        View box = (View) f.get(a);
        int[] loc = new int[2];
        box.getLocationOnScreen(loc);
        return new int[]{loc[0], loc[1], box.getWidth(), box.getHeight()};
    }

    private static boolean playerVisible(MainActivity a) throws Exception {
        Field f = MainActivity.class.getDeclaredField("playerBox");
        f.setAccessible(true);
        return ((View) f.get(a)).getVisibility() == View.VISIBLE;
    }

    @Test
    public void playerScreenSwipeHidesPlayerWithDiagonalThumbSwipe() throws Exception {
        final boolean[] r = new boolean[3];
        final int[] pbh = new int[1];
        ActivityScenario<MainActivity> sc = ActivityScenario.launch(MainActivity.class);
        Thread.sleep(1500);
        sc.onActivity(a -> {
            try {
                showPlayer(a);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(900);
        sc.onActivity(a -> {
            try {
                SwipeBackLayout h = (SwipeBackLayout) get(a, "swipeHost");
                int[] pb = playerGeometry(a);
                pbh[0] = pb[3];
                float w = h.getWidth();
                float y = Math.min(h.getHeight() - 200f, pb[1] + pb[3] + 250f);
                // diagonal thumb swipe over the Feed panel: dx 55% of width, dy about 55% of dx
                swipe(h, w * 0.2f, y, w * 0.75f, y + w * 0.3f, 12, 350);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        settle();
        sc.onActivity(a -> {
            try {
                r[0] = playerVisible(a);
                showPlayer(a);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(900);
        sc.onActivity(a -> {
            try {
                // swipe starting in the middle of the video must not go back
                int[] pb = playerGeometry(a);
                SwipeBackLayout h = (SwipeBackLayout) get(a, "swipeHost");
                float w = h.getWidth(), y = pb[1] + pb[3] / 2f;
                swipe(h, w * 0.2f, y, w * 0.8f, y, 10, 350);
                r[1] = playerVisible(a);
                // but one starting at the screen edge on the video does
                swipe(h, w * 0.01f, y, w * 0.7f, y, 10, 350);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        settle();
        sc.onActivity(a -> {
            try {
                r[2] = playerVisible(a);
            } catch (Throwable e) {
                throw new RuntimeException(e);
            }
        });
        assertTrue("player box has a height (layout ran), got " + pbh[0], pbh[0] > 0);
        assertTrue("diagonal swipe on the Feed panel hides the player", !r[0]);
        assertTrue("swipe in the middle of the video leaves the player alone", r[1]);
        assertTrue("edge swipe on the video hides the player", !r[2]);
    }

'''
t = t.replace("    @Test\n    public void homeModeIsNotSwipeable()", newtests + "    @Test\n    public void homeModeIsNotSwipeable()")
open(T, "w", encoding="utf-8").write(t)

G = "app/build.gradle"
g = load(G)
if g.count("versionCode 37") != 1 or g.count("'0.26.1'") != 1:
    print("PATCHFAIL gradle"); sys.exit(1)
g = g.replace("versionCode 37", "versionCode 38").replace("'0.26.1'", "'0.26.2'")
open(G, "w", encoding="utf-8").write(g)
open("VERSION", "w").write("0.26.2\n")
print("dl27a applied")
