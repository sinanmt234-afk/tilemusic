package com.tilemusic;
import android.media.*;
import java.nio.*;
import java.util.*;

/** Decodes a song into 20 ms loudness bins, then finds peaks and beats. */
class Song {
    static final int BIN = 20;
    final float[] e;
    Song(float[] e) { this.e = e; }
    int lengthMs() { return e.length * BIN; }

    static Song decode(String path) throws Exception {
        MediaExtractor x = new MediaExtractor();
        MediaCodec c = null;
        try {
            x.setDataSource(path);
            MediaFormat f = null;
            for (int i = 0; i < x.getTrackCount(); i++) {
                MediaFormat t = x.getTrackFormat(i);
                if (t.getString(MediaFormat.KEY_MIME).startsWith("audio/")) { x.selectTrack(i); f = t; break; }
            }
            if (f == null) throw new Exception("No audio");
            int bins = (int) (f.getLong(MediaFormat.KEY_DURATION) / (BIN * 1000)) + 1;
            float[] sum = new float[bins];
            int[] n = new int[bins];
            int rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE), ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            c = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME));
            c.configure(f, null, null, 0);
            c.start();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inDone = false;
            int idle = 0;
            while (idle < 500) {
                if (!inDone) {
                    int in = c.dequeueInputBuffer(5000);
                    if (in >= 0) {
                        int size = x.readSampleData(c.getInputBuffer(in), 0);
                        inDone = size < 0;
                        c.queueInputBuffer(in, 0, inDone ? 0 : size, inDone ? 0 : x.getSampleTime(), inDone ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                        if (!inDone) x.advance();
                    }
                }
                int out = c.dequeueOutputBuffer(info, 5000);
                if (out >= 0) {
                    idle = 0;
                    ByteBuffer b = c.getOutputBuffer(out);
                    b.position(info.offset);
                    b.limit(info.offset + info.size);
                    ShortBuffer s = b.order(ByteOrder.nativeOrder()).asShortBuffer();
                    int frames = s.remaining() / ch;
                    for (int i = 0; i < frames; i += 4) {
                        float v = s.get(i * ch) / 32768f;
                        int k = (int) ((info.presentationTimeUs + i * 1000000L / rate) / (BIN * 1000));
                        if (k >= 0 && k < bins) { sum[k] += v * v; n[k]++; }
                    }
                    c.releaseOutputBuffer(out, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                } else if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = c.getOutputFormat().getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    ch = c.getOutputFormat().getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                } else idle++;
            }
            for (int i = 0; i < bins; i++) if (n[i] > 0) sum[i] = (float) Math.sqrt(sum[i] / n[i]);
            return new Song(sum);
        } finally {
            if (c != null) c.release();
            x.release();
        }
    }

    /** Start times (ms) of up to 3 loudest, non-overlapping windows. */
    List<Integer> peaks(int lenMs) {
        List<Integer> res = new ArrayList<>();
        int w = lenMs / BIN;
        if (w >= e.length) { res.add(0); return res; }
        double[] p = new double[e.length + 1];
        for (int i = 0; i < e.length; i++) p[i + 1] = p[i] + e[i];
        for (int r = 0; r < 3; r++) {
            int best = -1;
            double top = -1;
            for (int s = 0; s + w <= e.length; s += 25) {
                boolean free = true;
                for (int q : res) if (Math.abs(q / BIN - s) < w * 3 / 4) free = false;
                if (free && p[s + w] - p[s] > top) { top = p[s + w] - p[s]; best = s; }
            }
            if (best < 0) break;
            res.add(best * BIN);
        }
        return res;
    }

    /** Beat times (ms, relative to start) where loudness jumps. */
    List<Integer> beats(int start, int len) {
        List<Integer> res = new ArrayList<>();
        int a = start / BIN, z = Math.min(e.length, (start + len) / BIN), last = -10000;
        for (int i = a + 1; i < z; i++) {
            float local = 0;
            int lo = Math.max(1, i - 25), hi = Math.min(e.length, i + 25);
            for (int j = lo; j < hi; j++) local += Math.max(0, e[j] - e[j - 1]);
            float rise = e[i] - e[i - 1];
            int t = (i - a) * BIN;
            boolean onset = rise > 0.008f && rise > 1.6f * local / (hi - lo);
            boolean fill = t - last > 1200 && e[i] > 0.03f;
            if (t > 1500 && t - last >= 300 && (onset || fill)) { res.add(t); last = t; }
        }
        return res;
    }
}
