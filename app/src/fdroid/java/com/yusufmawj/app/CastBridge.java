package com.yusufmawj.app;

import android.app.Activity;
import android.widget.Toast;

import androidx.media3.exoplayer.ExoPlayer;

import org.schabi.newpipe.extractor.stream.StreamInfo;

/** F-Droid build: Google Cast (a Google Play services library) is not included. */
public class CastBridge {
    public interface Host {
        StreamInfo current();
        ExoPlayer player();
        int maxHeightPx();
        void setStatus(String text);
    }

    private final Activity activity;

    CastBridge(Activity activity) {
        this.activity = activity;
    }

    void showChooser() {
        Toast.makeText(activity, "Google Cast is not included in the F-Droid build. Use \"Cast screen\" or \"Send stream to another player app\".", Toast.LENGTH_LONG).show();
    }
}
