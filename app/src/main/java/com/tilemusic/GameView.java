package com.tilemusic;
import android.content.Context;
import android.graphics.*;
import android.media.MediaPlayer;
import android.os.SystemClock;
import android.util.SparseArray;
import android.view.*;
import java.util.*;

class GameView extends View {
    private static final int FALL = 1500, CYAN = 0xFF5FE8FF, PINK = 0xFFD78BFF, GOLD = 0xFFFFDFA0;
    private static class Note {
        final int t, lane, dur;
        int state; // 0 waiting, 1 holding, 2 hit, 3 missed
        Note(int t, int lane, int dur) { this.t = t; this.lane = lane; this.dur = dur; }
    }
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Note> notes = new ArrayList<>();
    private final SparseArray<Note> held = new SparseArray<>();
    private final int start, len;
    private final Runnable exit;
    private MediaPlayer mp;
    private Bitmap bg;
    private long base;
    private int score, combo, hits, lives = 5, next, now, judgedAt = -9999;
    private String judge = "";
    private boolean running, over;

    GameView(Context c, String path, int start, int len, List<Integer> beats, Runnable exit) throws Exception {
        super(c);
        this.start = start; this.len = len; this.exit = exit;
        Random r = new Random();
        int lane = 0, count = 0, busy = 0;
        for (int i = 0; i < beats.size(); i++) {
            int t = beats.get(i);
            if (t < busy) continue;
            count++;
            lane = (lane + 1 + r.nextInt(3)) % 4;
            int gap = i + 1 < beats.size() ? beats.get(i + 1) - t : 0;
            int dur = gap >= 900 ? Math.min(gap - 350, 1800) : count % 8 == 5 ? 900 : 0;
            dur = Math.max(0, Math.min(dur, len - t - 200));
            notes.add(new Note(t, lane, dur));
            if (dur > 0) busy = t + dur + 300;
            else if (count % 11 == 0) notes.add(new Note(t, (lane + 2) % 4, 0));
        }
        mp = new MediaPlayer();
        mp.setDataSource(path);
        mp.prepare();
        mp.setOnSeekCompleteListener(m -> { if (mp != null) { m.start(); base = SystemClock.uptimeMillis(); running = true; invalidate(); } });
        mp.seekTo(start);
    }

    void release() {
        running = false;
        if (mp != null) { mp.release(); mp = null; }
    }

    private void judge(String s) { judge = s; judgedAt = now; }

    private void tick() {
        now = (int) (SystemClock.uptimeMillis() - base);
        int real = mp.getCurrentPosition() - start;
        if (mp.isPlaying() && Math.abs(real - now) > 80) { base -= real - now; now = real; }
        for (int i = next; i < notes.size() && notes.get(i).t < now; i++) {
            Note n = notes.get(i);
            if (n.state == 0 && now - n.t > 280) { n.state = 3; lives--; combo = 0; judge("MISS"); }
            if (n.state == 1 && now >= n.t + n.dur) { n.state = 2; score += 5 * mult(); judge("PERFECT"); }
        }
        while (next < notes.size() && notes.get(next).state > 1) next++;
        if (lives <= 0 || now >= len || (now > 1000 && !mp.isPlaying())) { over = true; release(); }
    }

    private int mult() { return Math.min(4, 1 + combo / 10); }

    private void line(Canvas c, float x1, float y1, float x2, float y2, int color, float w) {
        p.setStyle(Paint.Style.STROKE);
        p.setColor(color & 0x33FFFFFF);
        p.setStrokeWidth(w * 5);
        c.drawLine(x1, y1, x2, y2, p);
        p.setColor(color);
        p.setStrokeWidth(w);
        c.drawLine(x1, y1, x2, y2, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void star(Canvas c, float x, float y, float r, int color) {
        Path s = new Path();
        s.moveTo(x, y - r);
        s.quadTo(x, y, x + r, y);
        s.quadTo(x, y, x, y + r);
        s.quadTo(x, y, x - r, y);
        s.quadTo(x, y, x, y - r);
        p.setColor(color);
        c.drawPath(s, p);
    }

    private void wave(Canvas c, float cx, float cy, float w, float h, int color) {
        p.setColor(color);
        for (int i = -12; i <= 12; i++) {
            float half = h * (1 - Math.abs(i) / 14f) * (.3f + .7f * Math.abs((float) Math.sin(i * 1.9 + now / 120.0)));
            float x = cx + i * w / 25;
            c.drawRect(x, cy - half, x + w / 70, cy + half, p);
        }
    }

    protected void onSizeChanged(int w, int h, int ow, int oh) {
        bg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bg);
        p.setShader(new LinearGradient(0, 0, w, h, new int[]{0xFF0E1038, 0xFF2A1854, 0xFF14123C}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        Random r = new Random(7);
        for (int i = 0; i < 12; i++) {
            float x = r.nextFloat() * w, y = r.nextFloat() * h, rad = w * (.2f + r.nextFloat() * .3f);
            p.setShader(new RadialGradient(x, y, rad, i % 2 == 0 ? 0x44A0308C : 0x333050C0, 0, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, rad, p);
        }
        p.setShader(null);
        for (int i = 0; i < 220; i++) {
            p.setColor((60 + r.nextInt(150)) << 24 | 0xCFE0FF);
            c.drawCircle(r.nextFloat() * w, r.nextFloat() * h, 1 + r.nextFloat() * w / 400, p);
        }
        for (int i = 0; i < 12; i++) star(c, r.nextFloat() * w, r.nextFloat() * h, w / 60f, 0xCCD8E8FF);
        float[][] sky = {{.08f, .13f, .13f, .16f, .2f, .17f}, {.84f, .07f, .91f, .09f, .88f, .14f, .8f, .11f}, {.09f, .51f, .06f, .59f, .12f, .61f, .17f, .58f}};
        for (float[] k : sky)
            for (int i = 0; i < k.length; i += 2) {
                if (i > 0) line(c, k[i - 2] * w, k[i - 1] * h, k[i] * w, k[i + 1] * h, 0x558FB8FF, 1.5f);
                star(c, k[i] * w, k[i + 1] * h, w / 55f, 0xFFDDEBFF);
            }
    }

    private Path gem(float l, float t, float r, float b, float k) {
        Path g = new Path();
        g.moveTo(l + k, t); g.lineTo(r - k, t); g.lineTo(r, t + k); g.lineTo(r, b - k);
        g.lineTo(r - k, b); g.lineTo(l + k, b); g.lineTo(l, b - k); g.lineTo(l, t + k);
        g.close();
        return g;
    }

    private void crystal(Canvas c, float l, float t, float r, float b, int color, int alpha) {
        float w = r - l, k = w * .17f, in = w * .11f;
        Path outer = gem(l, t, r, b, k);
        p.setStyle(Paint.Style.STROKE);
        for (int i = 3; i > 0; i--) {
            p.setStrokeWidth(i * w * .06f);
            p.setColor((alpha / 9) << 24 | color & 0xFFFFFF);
            c.drawPath(outer, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(l, t, r, b, (alpha * 2 / 3) << 24 | color & 0xFFFFFF, (alpha / 3) << 24 | 0x6A5CFF, Shader.TileMode.CLAMP));
        c.drawPath(outer, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w * .025f);
        p.setColor(alpha << 24 | color & 0xFFFFFF);
        c.drawPath(outer, p);
        p.setColor((alpha * 3 / 4) << 24 | 0xFFFFFF);
        p.setStrokeWidth(w * .012f);
        c.drawPath(gem(l + in, t + in, r - in, b - in, k * .7f), p);
        float[] f = {l, t + k, l + in, t + in + k * .7f, l + k, t, l + in + k * .7f, t + in, r, t + k, r - in, t + in + k * .7f,
                l, b - k, l + in, b - in - k * .7f, r, b - k, r - in, b - in - k * .7f, r - k, b, r - in - k * .7f, b - in};
        c.drawLines(f, p);
        p.setStyle(Paint.Style.FILL);
        Path gloss = new Path();
        gloss.moveTo(l + in, t + in + w * .5f); gloss.lineTo(l + in + w * .5f, t + in);
        gloss.lineTo(l + in + w * .68f, t + in); gloss.lineTo(l + in, t + in + w * .68f);
        p.setColor((alpha / 6) << 24 | 0xFFFFFF);
        c.drawPath(gloss, p);
    }

    protected void onDraw(Canvas c) {
        if (running) tick();
        float w = getWidth(), h = getHeight(), col = w / 4, hitY = h * .81f, th = h * .22f;
        float s = Math.min(w, h * .56f), mid = w / 2;
        c.drawBitmap(bg, 0, 0, null);
        for (int i = 1; i < 4; i++) line(c, i * col, 0, i * col, h, 0x7778C8FF, 2);
        line(c, 0, hitY, w, hitY, 0xCC8FEFFF, 3);
        for (int i = Math.max(0, next - 4); i < notes.size(); i++) {
            Note n = notes.get(i);
            float y = hitY - (n.t - now) / (float) FALL * hitY;
            if (y + th / 2 < 0) break;
            if (n.state == 2) continue;
            float l = n.lane * col + col * .03f, r = l + col * .94f, x = (l + r) / 2;
            int color = n.dur > 0 || n.lane % 2 == 0 ? CYAN : PINK, alpha = n.state == 3 ? 90 : 255;
            if (n.dur == 0) {
                crystal(c, l, y - th / 2, r, y + th / 2, color, alpha);
                wave(c, x, y, col * .65f, th * .13f, 0xBBFFFFFF);
            } else {
                float head = n.state == 1 ? hitY : y, tail = y - n.dur / (float) FALL * hitY;
                crystal(c, l, tail - th / 2, r, head + th / 2, color, alpha);
                float[][] crack = {{-.45f, -.3f, -.2f, -.05f, -.25f, .2f, -.05f, .45f}, {.45f, -.2f, .2f, .05f, .3f, .25f, .1f, .45f}, {-.25f, .2f, -.45f, .3f}};
                for (float[] k : crack)
                    for (int j = 2; j < k.length; j += 2)
                        line(c, x + k[j - 2] * col, head + k[j - 1] * th, x + k[j] * col, head + k[j + 1] * th, 0xAAFFDFA0, 1.5f);
                line(c, x, tail, x, head, 0xFFCFFBFF, col * .04f);
                p.setColor(0x665FE8FF);
                c.drawCircle(x, head, col * (n.state == 1 ? .27f + .04f * (float) Math.sin(now / 60.0) : .2f), p);
                p.setColor(0xFFFFFFFF);
                c.drawCircle(x, head, col * .1f, p);
                if (n.state == 1) { wave(c, x - col * .75f, head, col * .5f, th * .12f, 0x885FE8FF); wave(c, x + col * .75f, head, col * .5f, th * .12f, 0x885FE8FF); }
            }
        }

        // progress bar and score
        float top = h * .035f, barL = mid - s * .23f, barR = mid + s * .23f, bh = s * .016f;
        p.setColor(0x44FFFFFF);
        c.drawRoundRect(new RectF(barL, top, barR, top + bh), bh, bh, p);
        p.setColor(0xFF000000);
        p.setShader(new LinearGradient(barL, 0, barR, 0, new int[]{CYAN, PINK, GOLD}, null, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(barL, top, barL + (barR - barL) * Math.min(1, now / (float) len), top + bh), bh, bh, p);
        p.setShader(null);
        float py = h * .105f;
        RectF pill = new RectF(mid - s * .165f, py - s * .058f, mid + s * .165f, py + s * .058f);
        p.setColor(0x66B0B8E0);
        c.drawRoundRect(pill, s * .06f, s * .06f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3);
        p.setColor(0xCCFFEFCF);
        c.drawRoundRect(pill, s * .06f, s * .06f, p);
        p.setStyle(Paint.Style.FILL);
        text(c, String.valueOf(score), mid, py + s * .03f, s * .088f, Color.WHITE);
        if (mult() > 1) text(c, "x" + mult(), mid + s * .18f, py - s * .045f, s * .042f, GOLD);
        star(c, mid - s * .17f, py, s * .028f, GOLD);
        star(c, mid + s * .17f, py, s * .028f, GOLD);
        text(c, "♥♥♥♥♥".substring(0, Math.max(0, lives)), mid, py + s * .1f, s * .035f, 0x99FF9AD5);

        int age = now - judgedAt;
        if (age < 650 && !over) {
            float y = h * .235f, a = 1 - age / 650f, size = s * (.105f + (age < 100 ? (100 - age) * .0002f : 0));
            for (int i = 0; i < 24; i++) {
                double q = i * Math.PI / 12;
                float from = s * (.1f + age / 4000f), to = from + s * (i % 2 == 0 ? .1f : .05f);
                line(c, mid + (float) Math.cos(q) * from, y + (float) Math.sin(q) * from * .6f, mid + (float) Math.cos(q) * to,
                        y + (float) Math.sin(q) * to * .6f, (int) (a * 150) << 24 | 0xFFDFA0, 1.5f);
            }
            p.setShader(new LinearGradient(0, y - size / 2, 0, y + size / 2, GOLD, CYAN, Shader.TileMode.CLAMP));
            text(c, judge, mid, y + size * .35f, size, Color.WHITE);
            p.setShader(null);
            text(c, "♫", mid + s * .17f, y - s * .08f, s * .065f, GOLD);
            text(c, "♪", mid - s * .16f, y + s * .11f, s * .065f, GOLD);
            wave(c, mid - s * .38f, y, s * .2f, s * .05f, 0x995FE8FF);
            wave(c, mid + s * .38f, y, s * .2f, s * .05f, 0x99D78BFF);
        }
        if (over) {
            c.drawColor(0xAA000018);
            text(c, lives > 0 ? "Song complete!" : "Game over", mid, h * .4f, s * .09f, GOLD);
            text(c, "Score " + score, mid, h * .5f, s * .075f, Color.WHITE);
            text(c, hits + " of " + notes.size() + " tiles", mid, h * .56f, s * .05f, CYAN);
            text(c, "Tap to go back", mid, h * .66f, s * .045f, Color.WHITE);
        }
        if (running) postInvalidateOnAnimation();
    }

    private void text(Canvas c, String t, float x, float y, float size, int color) {
        p.setColor(color);
        p.setTextSize(size);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        c.drawText(t, x, y, p);
    }

    public boolean onTouchEvent(MotionEvent ev) {
        int a = ev.getActionMasked(), i = ev.getActionIndex(), id = ev.getPointerId(i);
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_POINTER_UP || a == MotionEvent.ACTION_CANCEL) {
            Note n = held.get(id);
            held.remove(id);
            if (n != null && n.state == 1) {
                n.state = 2;
                if (now < n.t + n.dur - 180) { combo = 0; judge("EARLY"); }
                else score += 5 * mult();
            }
            return true;
        }
        if (a != MotionEvent.ACTION_DOWN && a != MotionEvent.ACTION_POINTER_DOWN) return true;
        if (over) { exit.run(); return true; }
        if (!running) return true;
        int lane = Math.max(0, Math.min(3, (int) (ev.getX(i) * 4 / getWidth())));
        for (int j = next; j < notes.size() && notes.get(j).t - now < 400; j++) {
            Note n = notes.get(j);
            if (n.state != 0 || n.lane != lane) continue;
            int off = Math.abs(n.t - now);
            combo++;
            hits++;
            score += (off <= 100 ? 3 : off <= 200 ? 2 : 1) * mult();
            judge(off <= 100 ? "PERFECT" : off <= 200 ? "GREAT" : "GOOD");
            if (n.dur > 0) { n.state = 1; held.put(id, n); }
            else n.state = 2;
            return true;
        }
        lives--;
        combo = 0;
        judge("MISS");
        return true;
    }
}
