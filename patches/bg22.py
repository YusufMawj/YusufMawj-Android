import sys
def rd(p): return open(p, encoding="utf-8").read()
def wr(p, s): open(p, "w", encoding="utf-8").write(s)
def rep(s, a, b, label):
    if s.count(a) != 1:
        print("PATCHFAIL anchor", label, s.count(a)); sys.exit(1)
    return s.replace(a, b)

# version + dependency
g = rd("app/build.gradle")
g = rep(g, "versionCode 30", "versionCode 31", "vc")
g = rep(g, "versionName '0.21.1'", "versionName '0.22.0'", "vn")
g = rep(g, "    implementation 'androidx.media3:media3-ui:1.3.1'\n",
        "    implementation 'androidx.media3:media3-ui:1.3.1'\n    implementation 'androidx.media3:media3-session:1.3.1'\n", "dep")
wr("app/build.gradle", g)
wr("VERSION", "0.22.0\n")

# service
S = "app/src/main/java/com/yusufmawj/app/PlaybackService.java"
s = rd(S)
s = rep(s, "import androidx.media3.common.Player;\n",
        "import androidx.core.app.NotificationCompat;\nimport androidx.media3.common.ForwardingPlayer;\nimport androidx.media3.common.MediaMetadata;\nimport androidx.media3.common.Player;\nimport androidx.media3.session.MediaSession;\n", "imp")
s = rep(s, "    private PlayerNotificationManager pnm;\n",
        "    private PlayerNotificationManager pnm;\n    private MediaSession session;\n", "field")
s = rep(s, "        pnm.setPlayer(p);\n",
        """        pnm.setUseStopAction(true);
        pnm.setVisibility(NotificationCompat.VISIBILITY_PUBLIC);
        try {
            // Exposes title/artist and transport controls to the lock screen,
            // Bluetooth and headset buttons (needed on Android 13+).
            session = new MediaSession.Builder(this, new ForwardingPlayer(p) {
                @Override
                public MediaMetadata getMediaMetadata() {
                    return new MediaMetadata.Builder()
                            .setTitle(PlayerHolder.title)
                            .setArtist(PlayerHolder.uploader)
                            .build();
                }
            }).build();
            pnm.setMediaSessionToken(session.getSessionCompatToken());
        } catch (Throwable e) {
            session = null;
        }
        pnm.setPlayer(p);
""", "setplayer")
s = rep(s, "        if (pnm != null) {\n            pnm.setPlayer(null);\n            pnm = null;\n        }\n",
        "        if (pnm != null) {\n            pnm.setPlayer(null);\n            pnm = null;\n        }\n        if (session != null) {\n            session.release();\n            session = null;\n        }\n", "destroy")
wr(S, s)

# activity
M = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
m = rd(M)
m = rep(m, "        player.setMediaSource(src);\n        player.prepare();\n",
        "        PlayerHolder.title = s.getName();\n        PlayerHolder.uploader = s.getUploaderName() == null ? \"\" : s.getUploaderName();\n        player.setMediaSource(src);\n        player.prepare();\n", "title-first")
m = rep(m, "            @Override\n            public void onPlaybackStateChanged(int st) {\n",
        """            @Override
            public void onIsPlayingChanged(boolean playing) {
                if (playing) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }

            @Override
            public void onPlaybackStateChanged(int st) {
""", "isplaying")
old = "        if (player != null && !prefs.getBoolean(\"bg\", true) && !(android.os.Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode())) player.pause();\n"
new = """        if (player != null) {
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
"""
m = rep(m, old, new, "onstop")
m = rep(m, "    @Override\n    protected void onStop() {\n",
        """    @Override
    protected void onStart() {
        super.onStart();
        if (player != null) {
            player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                    .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_VIDEO, false).build());
        }
    }

    @Override
    protected void onStop() {
""", "onstart")
wr(M, m)
print("bg22 applied: media session, public lock-screen, stop action, keep-screen-on only while playing, video track off in background, 0.22.0/31")
