package com.tilemusic;
import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public class MainActivity extends Activity {
    private File dir;
    private GameView game;
    private String screen = "list";

    public void onCreate(Bundle b) {
        super.onCreate(b);
        dir = new File(getFilesDir(), "songs");
        dir.mkdirs();
        showList();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private GradientDrawable box(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(0xFFFFFFFF);
        t.setPadding(dp(16), dp(12), dp(16), dp(12));
        return t;
    }

    private TextView button(String s, Runnable r) {
        TextView t = text(s, 16);
        t.setGravity(Gravity.CENTER);
        t.setBackground(box(0xFF7B4DFF, 28));
        t.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(16), dp(6), dp(16), dp(6));
        t.setLayoutParams(lp);
        return t;
    }

    private LinearLayout page(String title) {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF2A1854, 0xFF0E1038}));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int width = Math.min(getResources().getDisplayMetrics().widthPixels, dp(640));
        root.addView(col, new FrameLayout.LayoutParams(width, -1, Gravity.CENTER_HORIZONTAL));
        col.addView(text(title, 26));
        setContentView(root);
        return col;
    }

    private void showList() {
        if (game != null) { game.release(); game = null; }
        screen = "list";
        getWindow().getDecorView().setSystemUiVisibility(0);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout col = page("Tile Music");
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(rows);
        col.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        File[] songs = dir.listFiles();
        if (songs == null || songs.length == 0) rows.addView(text("No songs yet. Tap + to add songs or a ZIP.", 16));
        else {
            Arrays.sort(songs);
            for (File f : songs) {
                TextView t = text("♫  " + f.getName().replaceFirst("\\.[^.]+$", "") + "   ▶", 17);
                t.setBackground(box(0x22FFFFFF, 14));
                t.setOnClickListener(v -> load(f));
                t.setOnLongClickListener(v -> {
                    new AlertDialog.Builder(this).setMessage("Delete " + f.getName() + "?")
                        .setPositiveButton("Delete", (d, w) -> { f.delete(); showList(); })
                        .setNegativeButton("Cancel", null).show();
                    return true;
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.setMargins(dp(12), dp(5), dp(12), dp(5));
                rows.addView(t, lp);
            }
        }
        TextView add = button("+", () -> new AlertDialog.Builder(this)
            .setItems(new String[]{"Add songs", "Add ZIP file"}, (d, w) -> pick(w)).show());
        add.setTextSize(30);
        add.setPadding(0, 0, 0, dp(4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(64), dp(64));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.setMargins(0, dp(8), 0, dp(16));
        col.addView(add, lp);
    }

    private void pick(int kind) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(kind == 0 ? "audio/*" : "*/*");
        if (kind == 0) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        else i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        startActivityForResult(i, kind);
    }

    protected void onActivityResult(int req, int res, Intent data) {
        if (res != RESULT_OK || data == null) return;
        List<Uri> uris = new ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null) for (int i = 0; i < clip.getItemCount(); i++) uris.add(clip.getItemAt(i).getUri());
        else if (data.getData() != null) uris.add(data.getData());
        ProgressDialog wait = ProgressDialog.show(this, null, "Adding songs…");
        new Thread(() -> {
            int added = 0;
            for (Uri u : uris) {
                try (InputStream in = getContentResolver().openInputStream(u)) {
                    if (req == 0) { save(in, name(u)); added++; }
                    else {
                        ZipInputStream z = new ZipInputStream(in);
                        for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                            String n = new File(e.getName()).getName();
                            if (!e.isDirectory() && !n.startsWith(".") && n.toLowerCase().matches(".*\\.(mp3|m4a|aac|wav|ogg|flac|opus)")) { save(z, n); added++; }
                        }
                    }
                } catch (Exception ignored) { }
            }
            int total = added;
            runOnUiThread(() -> {
                wait.dismiss();
                Toast.makeText(this, total + " songs added", Toast.LENGTH_SHORT).show();
                showList();
            });
        }).start();
    }

    private String name(Uri u) {
        try (Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0).replace('/', '_');
        }
        return "song" + System.currentTimeMillis() + ".mp3";
    }

    private void save(InputStream in, String name) throws IOException {
        try (OutputStream out = new FileOutputStream(new File(dir, name))) {
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        }
    }

    private void load(File f) {
        ProgressDialog wait = ProgressDialog.show(this, null, "Finding the peak moments…");
        new Thread(() -> {
            try {
                Song s = Song.decode(f.getPath());
                runOnUiThread(() -> { wait.dismiss(); showPicker(f, s); });
            } catch (Exception | OutOfMemoryError ex) {
                runOnUiThread(() -> { wait.dismiss(); Toast.makeText(this, "This file can't be played. Try another song.", Toast.LENGTH_LONG).show(); });
            }
        }).start();
    }

    private static String time(int ms) { return String.format(Locale.US, "%d:%02d", ms / 60000, ms / 1000 % 60); }

    private void showPicker(File f, Song s) {
        screen = "picker";
        LinearLayout col = page(f.getName().replaceFirst("\\.[^.]+$", ""));
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        col.addView(scroll);
        WaveView wave = new WaveView(this, s);
        TextView range = text("", 18);
        LinearLayout lengths = new LinearLayout(this), peaks = new LinearLayout(this);
        peaks.setOrientation(LinearLayout.VERTICAL);
        wave.onChange = () -> range.setText("Selected " + time(wave.start) + " to " + time(wave.start + wave.len));
        body.addView(wave, new LinearLayout.LayoutParams(-1, dp(120)));
        body.addView(range);
        body.addView(lengths);
        body.addView(peaks);
        int[] options = {60000, 90000, 120000};
        String[] labels = {"1 min", "1.5 min", "2 min"};
        for (int i = 0; i < 3; i++) {
            int l = options[i];
            TextView t = button(labels[i], () -> setLength(wave, peaks, l));
            lengths.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        body.addView(button("Play", () -> play(f, s, wave.start, wave.len)));
        setLength(wave, peaks, 60000);
    }

    private void setLength(WaveView wave, LinearLayout peaks, int len) {
        List<Integer> found = wave.song.peaks(len);
        peaks.removeAllViews();
        for (int i = 0; i < found.size(); i++) {
            int at = found.get(i);
            peaks.addView(button("Peak " + (i + 1) + " at " + time(at), () -> wave.select(at, len)));
        }
        wave.select(found.get(0), len);
    }

    private void play(File f, Song s, int start, int len) {
        try {
            game = new GameView(this, f.getPath(), start, len, s.beats(start, len), this::showList);
            screen = "game";
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            setContentView(game);
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        } catch (Exception ex) {
            Toast.makeText(this, "Couldn't start this song.", Toast.LENGTH_LONG).show();
        }
    }

    public void onBackPressed() {
        if (screen.equals("list")) super.onBackPressed();
        else showList();
    }

    protected void onPause() {
        super.onPause();
        if (game != null) showList();
    }
}
