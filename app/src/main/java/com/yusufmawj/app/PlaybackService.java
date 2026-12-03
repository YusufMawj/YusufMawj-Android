package com.yusufmawj.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;
import androidx.media3.common.ForwardingPlayer;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.session.MediaSession;
import androidx.media3.ui.PlayerNotificationManager;

/** Foreground service that keeps playback alive and shows media controls in the notification. */
public class PlaybackService extends Service {
    private static final String CHANNEL = "mawj_playback";
    private static final int ID = 7;
    private PlayerNotificationManager pnm;
    private MediaSession session;

    @Override
    public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Playback",
                    NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE))
                    .createNotificationChannel(ch);
        }
        startForeground(ID, placeholder());
        final Player p = PlayerHolder.player;
        if (p == null) {
            stopSelf();
            return;
        }
        pnm = new PlayerNotificationManager.Builder(this, ID, CHANNEL)
                .setMediaDescriptionAdapter(new PlayerNotificationManager.MediaDescriptionAdapter() {
                    @Override
                    public CharSequence getCurrentContentTitle(Player player) {
                        return PlayerHolder.title;
                    }

                    @Override
                    public PendingIntent createCurrentContentIntent(Player player) {
                        Intent i = new Intent(PlaybackService.this, MainActivity.class);
                        i.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                        return PendingIntent.getActivity(PlaybackService.this, 0, i,
                                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                    }

                    @Override
                    public CharSequence getCurrentContentText(Player player) {
                        return PlayerHolder.uploader;
                    }

                    @Override
                    public Bitmap getCurrentLargeIcon(Player player,
                                                      PlayerNotificationManager.BitmapCallback cb) {
                        return null;
                    }
                })
                .setNotificationListener(new PlayerNotificationManager.NotificationListener() {
                    @Override
                    public void onNotificationPosted(int id, Notification n, boolean ongoing) {
                        if (ongoing) {
                            startForeground(id, n);
                        } else {
                            stopForeground(false);
                        }
                    }

                    @Override
                    public void onNotificationCancelled(int id, boolean dismissedByUser) {
                        stopSelf();
                    }
                })
                .build();
        pnm.setUseStopAction(true);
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
    }

    private Notification placeholder() {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setContentTitle("YusufMawj")
                .setContentText("Playing")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_NOT_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        Player p = PlayerHolder.player;
        if (p == null || !p.isPlaying()) {
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        if (pnm != null) {
            pnm.setPlayer(null);
            pnm = null;
        }
        if (session != null) {
            session.release();
            session = null;
        }
        stopForeground(true);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
