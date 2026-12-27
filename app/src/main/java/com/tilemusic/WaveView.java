package com.tilemusic;
import android.content.Context;
import android.graphics.*;
import android.view.*;

/** Waveform with the chosen part highlighted; drag to move it. */
class WaveView extends View {
    Song song;
    int start, len;
    Runnable onChange;
    private final Paint p = new Paint();

    WaveView(Context c, Song s) { super(c); song = s; }

    void select(int s, int l) {
        len = Math.min(l, song.lengthMs());
        start = Math.max(0, Math.min(s, song.lengthMs() - len));
        invalidate();
        if (onChange != null) onChange.run();
    }

    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight(), bars = 100;
        float max = 0.01f;
        for (float v : song.e) max = Math.max(max, v);
        for (int i = 0; i < bars; i++) {
            int a = i * song.e.length / bars, z = Math.max(a + 1, (i + 1) * song.e.length / bars);
            float v = 0;
            for (int j = a; j < z && j < song.e.length; j++) v += song.e[j];
            float half = Math.max(2, v / (z - a) / max * h / 2);
            int t = a * Song.BIN;
            p.setColor(t >= start && t < start + len ? 0xFF4DE8FF : 0x55FFFFFF);
            c.drawRect(i * w / (float) bars, h / 2f - half, (i + .7f) * w / bars, h / 2f + half, p);
        }
    }

    public boolean onTouchEvent(MotionEvent ev) {
        getParent().requestDisallowInterceptTouchEvent(true);
        select((int) (ev.getX() / getWidth() * song.lengthMs()) - len / 2, len);
        return true;
    }
}
