import sys
M = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
s = open(M, encoding="utf-8").read()


def rep(old, new, label):
    global s
    if s.count(old) != 1:
        print("PATCHFAIL " + label + " count=" + str(s.count(old)))
        sys.exit(1)
    s = s.replace(old, new)


rep('''    /** Same as the Back button on the player screen: stops the video and shows the screen underneath. */
    private void closePlayerScreen() {
        releasePlayer();
        playerBox.setVisibility(View.GONE);''', '''    /** Back / swipe on the player screen: hides the player UI and keeps the video playing as audio in the background service. */
    private void closePlayerScreen() {
        playerBox.setVisibility(View.GONE);''', "close")

rep('''    @Override
    protected void onStart() {
        super.onStart();''', '''    /** Brings the hidden player screen back while the same video keeps playing. */
    private void showPlayerScreen() {
        if (player == null || playerBox.getVisibility() == View.VISIBLE) return;
        playerView.setPlayer(player);
        playerBox.setVisibility(View.VISIBLE);
        applyPlayerLayout();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override
    protected void onStart() {
        super.onStart();''', "show")

rep('''        super.onNewIntent(i);
        setIntent(i);
        handleIntent();''', '''        super.onNewIntent(i);
        setIntent(i);
        if (i != null && i.getAction() == null && i.getData() == null) showPlayerScreen();
        handleIntent();''', "newintent")

rep('''        root.addView(status);
        chrome.add(status);''', '''        status.setOnClickListener(v -> showPlayerScreen());
        root.addView(status);
        chrome.add(status);''', "status")
open(M, "w", encoding="utf-8").write(s)
print("dl26d applied")
