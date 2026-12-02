package com.yusufmawj.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.Toast;

import androidx.media3.exoplayer.ExoPlayer;

import org.schabi.newpipe.extractor.MediaFormat;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.VideoStream;

/** Google Cast support (regular build only). */
public class CastBridge {
    public interface Host {
        StreamInfo current();
        ExoPlayer player();
        int maxHeightPx();
        void setStatus(String text);
    }

    private final Activity activity;
    private final Host host;
    private com.google.android.gms.cast.framework.CastContext castContext;
    private androidx.media3.cast.CastPlayer castPlayer;
    private String castError = "";

    CastBridge(Activity activity) {
        this.activity = activity;
        this.host = ((MainActivity) activity).castHost();
    }

    private boolean initCast() {
        if (castContext != null && castPlayer != null) return true;
        try {
            castContext = com.google.android.gms.cast.framework.CastContext.getSharedInstance(activity);
            castPlayer = new androidx.media3.cast.CastPlayer(castContext);
            castPlayer.setSessionAvailabilityListener(new androidx.media3.cast.SessionAvailabilityListener() {
                @Override
                public void onCastSessionAvailable() {
                    activity.runOnUiThread(() -> startCasting());
                }

                @Override
                public void onCastSessionUnavailable() {
                    activity.runOnUiThread(() -> stopCasting());
                }
            });
            return true;
        } catch (Throwable e) {
            castError = e.toString();
            castContext = null;
            castPlayer = null;
            return false;
        }
    }

    void showChooser() {
        if (!initCast()) {
            Toast.makeText(activity, "Google Cast is not available on this phone: " + castError, Toast.LENGTH_LONG).show();
            return;
        }
        try {
            if (castPlayer.isCastSessionAvailable()) {
                new AlertDialog.Builder(activity).setTitle("Casting").setMessage("A Cast device is connected.")
                        .setPositiveButton("Stop casting", (d1, w1) -> castContext.getSessionManager().endCurrentSession(true))
                        .setNeutralButton("Cast this video again", (d1, w1) -> startCasting())
                        .setNegativeButton("Close", null).show();
                return;
            }
            androidx.mediarouter.app.MediaRouteChooserDialog d = new androidx.mediarouter.app.MediaRouteChooserDialog(activity);
            d.setRouteSelector(castContext.getMergedSelector());
            d.show();
        } catch (Throwable e) {
            Toast.makeText(activity, "Cast chooser failed: " + e, Toast.LENGTH_LONG).show();
        }
    }

    private void startCasting() {
        StreamInfo current = host.current();
        ExoPlayer player = host.player();
        if (castPlayer == null || current == null) {
            host.setStatus("Cast device connected. Play a video, then tap Cast to send it.");
            return;
        }
        try {
            int maxH = Math.max(host.maxHeightPx(), 360);
            String url = null, mime = null;
            VideoStream m = null;
            for (VideoStream v : current.getVideoStreams()) {
                boolean ok = v.getHeight() <= maxH;
                if (m == null || (ok && v.getHeight() > m.getHeight()) || (m.getHeight() > maxH && v.getHeight() < m.getHeight())) m = v;
            }
            if (m != null) {
                url = m.getContent();
                mime = m.getFormat() == MediaFormat.WEBM ? androidx.media3.common.MimeTypes.VIDEO_WEBM : androidx.media3.common.MimeTypes.VIDEO_MP4;
            } else if (current.getHlsUrl() != null && !current.getHlsUrl().isEmpty()) {
                url = current.getHlsUrl();
                mime = androidx.media3.common.MimeTypes.APPLICATION_M3U8;
            }
            if (url == null) {
                Toast.makeText(activity, "This video has no single-file stream (video and audio are separate), so Chromecast cannot play it from here.", Toast.LENGTH_LONG).show();
                return;
            }
            long pos = player != null ? player.getCurrentPosition() : 0;
            androidx.media3.common.MediaItem item = new androidx.media3.common.MediaItem.Builder().setUri(url).setMimeType(mime)
                    .setMediaMetadata(new androidx.media3.common.MediaMetadata.Builder().setTitle(current.getName()).build()).build();
            castPlayer.setMediaItem(item, pos);
            castPlayer.prepare();
            castPlayer.setPlayWhenReady(true);
            if (player != null) player.pause();
            String dev = "device";
            try {
                dev = castContext.getSessionManager().getCurrentCastSession().getCastDevice().getFriendlyName();
            } catch (Throwable ignored) {
            }
            host.setStatus("Casting to " + dev + ": " + current.getName());
        } catch (Throwable e) {
            Toast.makeText(activity, "Cast failed: " + e, Toast.LENGTH_LONG).show();
        }
    }

    private void stopCasting() {
        try {
            ExoPlayer player = host.player();
            if (castPlayer != null && player != null) {
                long p = castPlayer.getCurrentPosition();
                if (p > 0) player.seekTo(p);
                host.setStatus("Cast ended. Tap play to continue on the phone.");
            }
        } catch (Throwable ignored) {
        }
    }
}
