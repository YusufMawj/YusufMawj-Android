package com.yusufmawj.app;

import static org.junit.Assert.assertTrue;

import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;

public class Mp3EncoderTest {
    /** Builds a 3 second AAC (m4a) tone, encodes it to MP3 with the app's encoder and checks the MP3 bytes. */
    @Test
    public void aacToMp3ProducesValidMp3() throws Exception {
        File dir = InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir();
        File m4a = new File(dir, "tone.m4a");
        File mp3 = new File(dir, "tone.mp3");
        int rate = 44100;
        MediaFormat f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 1);
        f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        f.setInteger(MediaFormat.KEY_BIT_RATE, 64000);
        MediaCodec enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
        enc.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        enc.start();
        MediaMuxer mux = new MediaMuxer(m4a.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int track = -1;
        boolean started = false, inDone = false, outDone = false;
        long totalSamples = rate * 3L, sent = 0;
        MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
        while (!outDone) {
            if (!inDone) {
                int ii = enc.dequeueInputBuffer(10000);
                if (ii >= 0) {
                    ByteBuffer ib = enc.getInputBuffer(ii);
                    ib.clear();
                    int n = Math.min(ib.capacity() / 2, (int) Math.min(2048, totalSamples - sent));
                    if (n <= 0) {
                        enc.queueInputBuffer(ii, 0, 0, sent * 1000000L / rate, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        inDone = true;
                    } else {
                        for (int i = 0; i < n; i++) {
                            short s = (short) (Math.sin(2 * Math.PI * 440 * (sent + i) / rate) * 8000);
                            ib.putShort(s);
                        }
                        enc.queueInputBuffer(ii, 0, n * 2, sent * 1000000L / rate, 0);
                        sent += n;
                    }
                }
            }
            int oi = enc.dequeueOutputBuffer(bi, 10000);
            if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = mux.addTrack(enc.getOutputFormat());
                mux.start();
                started = true;
            } else if (oi >= 0) {
                ByteBuffer ob = enc.getOutputBuffer(oi);
                if ((bi.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) bi.size = 0;
                if (bi.size > 0 && started) {
                    ob.position(bi.offset);
                    ob.limit(bi.offset + bi.size);
                    mux.writeSampleData(track, ob, bi);
                }
                enc.releaseOutputBuffer(oi, false);
                if ((bi.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true;
            }
        }
        enc.stop();
        enc.release();
        mux.stop();
        mux.release();
        assertTrue("m4a built", m4a.length() > 1000);

        Mp3Encoder.encode(m4a, mp3, 128);

        assertTrue("mp3 size " + mp3.length(), mp3.length() > 20000);
        byte[] head = new byte[3];
        try (FileInputStream in = new FileInputStream(mp3)) {
            assertTrue(in.read(head) == 3);
        }
        boolean id3 = head[0] == 'I' && head[1] == 'D' && head[2] == '3';
        boolean sync = (head[0] & 0xFF) == 0xFF && (head[1] & 0xE0) == 0xE0;
        assertTrue("mp3 header bytes " + head[0] + "," + head[1] + "," + head[2], id3 || sync);
    }
}
