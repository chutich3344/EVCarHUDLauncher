package com.evcar.launcher;

import android.content.Context;
import android.media.AudioManager;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Ô nhạc: điều khiển YouTube trong ô trước, không có thì gửi phím nhạc của Android cho app đang phát. */
final class MediaControls extends LinearLayout {
    interface Local { boolean send(String key); }

    private final AudioManager audio;
    private final Local local;
    private final Ui ui;
    private final TextView volume;

    MediaControls(Context c, Theme t, Local local) {
        super(c);
        this.local = local;
        ui = new Ui(c, t);
        audio = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        setOrientation(VERTICAL);
        LinearLayout play = new LinearLayout(c);
        key(play, R.drawable.ic_song_prev, R.string.song_prev, new Runnable() { @Override public void run() { send(MediaKeys.PREV, KeyEvent.KEYCODE_MEDIA_PREVIOUS); } });
        key(play, R.drawable.ic_play, R.string.song_play, new Runnable() { @Override public void run() { send(MediaKeys.PLAY, KeyEvent.KEYCODE_MEDIA_PLAY); } });
        key(play, R.drawable.ic_pause, R.string.song_pause, new Runnable() { @Override public void run() { send(MediaKeys.PAUSE, KeyEvent.KEYCODE_MEDIA_PAUSE); } });
        key(play, R.drawable.ic_song_next, R.string.song_next, new Runnable() { @Override public void run() { send(MediaKeys.NEXT, KeyEvent.KEYCODE_MEDIA_NEXT); } });
        addView(play, new LayoutParams(-1, ui.dp(56)));
        LinearLayout row = new LinearLayout(c);
        key(row, R.drawable.ic_minus, R.string.volume_down, new Runnable() { @Override public void run() { adjust(AudioManager.ADJUST_LOWER); } });
        volume = ui.text("", 16, t.ink);
        volume.setGravity(Gravity.CENTER);
        row.addView(volume, new LayoutParams(0, -1, 2));
        key(row, R.drawable.ic_plus, R.string.volume_up, new Runnable() { @Override public void run() { adjust(AudioManager.ADJUST_RAISE); } });
        addView(row, new LayoutParams(-1, ui.dp(56)));
        refresh();
    }

    private void key(LinearLayout row, int icon, int what, Runnable run) {
        ImageView v = new ImageView(getContext());
        v.setImageResource(icon);
        v.setColorFilter(ui.t.ink);
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setContentDescription(getContext().getString(what));
        v.setBackground(ui.touch(0, 14));
        Ui.click(v, run);
        row.addView(v, new LayoutParams(0, -1, 1));
    }

    void refresh() {
        try {
            volume.setText(audio.isVolumeFixed() ? getContext().getString(R.string.volume_fixed)
                    : getContext().getString(R.string.volume_now, audio.getStreamVolume(AudioManager.STREAM_MUSIC), audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)));
        } catch (RuntimeException e) { volume.setText(R.string.volume_fixed); }
    }

    private void adjust(int way) {
        try { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, way, AudioManager.FLAG_SHOW_UI); refresh(); }
        catch (RuntimeException e) { Toast.makeText(getContext(), R.string.volume_fixed, Toast.LENGTH_SHORT).show(); }
    }

    private void send(String action, int code) {
        if (local.send(action)) return;
        long now = SystemClock.uptimeMillis();
        try {
            audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0));
            audio.dispatchMediaKeyEvent(new KeyEvent(now, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, code, 0));
        } catch (RuntimeException e) { Toast.makeText(getContext(), R.string.song_failed, Toast.LENGTH_SHORT).show(); }
    }

    @Override public void onWindowFocusChanged(boolean focus) { super.onWindowFocusChanged(focus); if (focus) refresh(); }
}
