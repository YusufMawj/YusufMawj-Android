package com.yusufmawj.app;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import net.qiujuer.lame.Lame;

/** Decodes an audio file (m4a/AAC) with MediaCodec and encodes it to MP3 with LAME. */
public final class Mp3Encoder {
    private Mp3Encoder() {
    }

    public static void encode(File in, File out, int kbps) throws IOException {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec dec = null;
        FileOutputStream fos = null;
        Lame lame = null;
        try {
            ex.setDataSource(in.getAbsolutePath());
            int track = -1;
            MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    track = i;
                    fmt = f;
                    break;
                }
            }
            if (track < 0) throw new IOException("no audio track in file");
            ex.selectTrack(track);
            dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));
            dec.configure(fmt, null, null, 0);
            dec.start();
            fos = new FileOutputStream(out);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inDone = false, outDone = false;
            int rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            int ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            byte[] mp3 = new byte[0];
            while (!outDone) {
                if (!inDone) {
                    int ii = dec.dequeueInputBuffer(10000);
                    if (ii >= 0) {
                        ByteBuffer ib = dec.getInputBuffer(ii);
                        int n = ex.readSampleData(ib, 0);
                        if (n < 0) {
                            dec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inDone = true;
                        } else {
                            dec.queueInputBuffer(ii, 0, n, ex.getSampleTime(), 0);
                            ex.advance();
                        }
                    }
                }
                int oi = dec.dequeueOutputBuffer(info, 10000);
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat of = dec.getOutputFormat();
                    rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                } else if (oi >= 0) {
                    if (info.size > 0) {
                        if (lame == null) {
                            if (ch > 2) throw new IOException("more than 2 audio channels not supported");
                            lame = new Lame(rate, ch, rate, kbps, Lame.LameModel.AUTO, Lame.LameQuality.GOOD);
                        }
                        ByteBuffer ob = dec.getOutputBuffer(oi);
                        ob.position(info.offset);
                        ob.limit(info.offset + info.size);
                        short[] pcm = new short[info.size / 2];
                        ob.order(ByteOrder.nativeOrder()).asShortBuffer().get(pcm);
                        int samples = pcm.length / ch;
                        int need = lame.getMp3bufferSize(samples) + 7200;
                        if (mp3.length < need) mp3 = new byte[need];
                        int w = ch == 1 ? lame.encode(pcm, pcm, samples, mp3) : lame.encodeInterleaved(pcm, samples, mp3);
                        if (w < 0) throw new IOException("LAME encode error " + w);
                        if (w > 0) fos.write(mp3, 0, w);
                    }
                    dec.releaseOutputBuffer(oi, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true;
                }
            }
            if (lame == null) throw new IOException("decoder produced no audio");
            if (mp3.length < 7200) mp3 = new byte[7200];
            int w = lame.flush(mp3);
            if (w > 0) fos.write(mp3, 0, w);
        } catch (RuntimeException e) {
            throw new IOException("MP3 encode failed: " + e, e);
        } finally {
            try {
                if (lame != null) lame.close();
            } catch (Throwable ignored) {
            }
            try {
                if (dec != null) {
                    dec.stop();
                    dec.release();
                }
            } catch (Throwable ignored) {
            }
            ex.release();
            if (fos != null) fos.close();
        }
    }
}
