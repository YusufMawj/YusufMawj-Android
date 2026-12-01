package com.yusufmawj.app;

import android.content.Context;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.exoplayer.ExoPlayer;

/** One shared player so playback can continue when the activity is in the background. */
public final class PlayerHolder {
    public static ExoPlayer player;
    public static String title = "";
    public static String uploader = "";

    private PlayerHolder() {
    }

    public static synchronized ExoPlayer get(Context ctx) {
        if (player == null) {
            player = new ExoPlayer.Builder(ctx.getApplicationContext()).build();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(), true);
            player.setHandleAudioBecomingNoisy(true);
            player.setWakeMode(C.WAKE_MODE_NETWORK);
        }
        return player;
    }

    public static synchronized void release() {
        if (player != null) {
            player.release();
            player = null;
        }
    }
}
