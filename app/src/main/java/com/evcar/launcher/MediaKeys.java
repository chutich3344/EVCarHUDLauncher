package com.evcar.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.view.KeyEvent;

/**
 * Nhận nút chuyển bài trên vô lăng cho ô YouTube. Trang web trong ô không tự đăng ký với Android như app YouTube,
 * nên EVLauncher phải đứng ra nhận rồi bấm giúp trong trang.
 */
final class MediaKeys extends MediaSession.Callback {
    interface Target { boolean onMediaKey(String key); }
    /** Trang gán nút đang mở: nhận mã của nút vừa bấm. */
    interface Learner { void onCode(int code); }

    static final String TOGGLE = "toggle", NEXT = "next", PREV = "prev", VOICE = "voice", FIND = "find", PANE = "pane", NOTHING = "", CAR = "car";
    /** Các nút trên hình vô lăng VF7, mã và việc ban đầu của chúng. */
    static final String[] BUTTONS = {"prev", "next", "ok", "voice", "up", "down", "tel", "src"};
    private static final int[] CODES = {KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_VOICE_ASSIST, 0, 0, 0, 0};
    private static final String[] DOES = {PREV, NEXT, TOGGLE, VOICE, CAR, CAR, CAR, NOTHING};
    /** Ô bản đồ đang chọn thì ‹ › điều khiển bản đồ thay vì chuyển bài. */
    interface Pilot {
        boolean on();
        boolean counting();
        /** NEXT hiện bảng hoặc đi ngay, PREV ẩn bảng hoặc huỷ, VOICE nói nơi đến. */
        void tap(String key);
        /** › đang được giữ bao lâu. true khi xong việc, không cần báo nữa. */
        boolean hold(long ms);
    }
    Pilot pilot;
    private final android.content.SharedPreferences own;
    private Learner learner;

    private static final String CHANNEL = "youtube";
    private static final int NOTE = 7;
    private final Context c;
    private final MediaSession session;
    private final Target target;
    private int last = -1, real;
    private String title = "";

    MediaKeys(Context c, Target target) {
        this.target = target;
        this.c = c;
        own = c.getSharedPreferences("wheel", Context.MODE_PRIVATE);
        session = new MediaSession(c, "EVLauncher");
        session.setCallback(this);
        state(0);
    }

    /** 0 không có video, 1 đang dừng, 2 đang phát. */
    void state(int now) {
        if (now <= 0 || now == 2 && real == 1) rest = false;
        real = now;
        // Nút phát nhạc chỉ tới app đang phát, nên lúc gán thì tạm báo là đang phát.
        show(learner != null ? 2 : now);
    }

    /** Trạng thái thật của ô YouTube, kể cả khi đang gán nút. */
    int real() { return real; }

    /** Tên bài: box và xe dựa vào đây để nhận ra trình phát nhạc. */
    void title(String t) {
        if (t == null || t.equals(title)) return;
        title = t;
        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, t)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "YouTube").build());
        if (last > 0) note(true);
    }

    /** Thông báo trình phát, như mọi app nhạc: nhiều box chỉ gửi nút tới app có thông báo này. */
    private void note(boolean on) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        try {
            if (!on) { nm.cancel(NOTE); return; }
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, c.getString(R.string.wheel_channel), NotificationManager.IMPORTANCE_LOW));
            nm.notify(NOTE, new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_play)
                    .setContentTitle(title.isEmpty() ? "YouTube" : title).setContentText("EVLauncher").setOnlyAlertOnce(true).setOngoing(last == 2)
                    .setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_TRANSPORT)
                    .setContentIntent(PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
                    .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken())).build());
        } catch (RuntimeException e) { android.util.Log.w("EVLauncher", "thông báo trình phát", e); }
    }

    private void show(int now) {
        if (now == last) return;
        last = now;
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                        | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS)
                .setState(now == 2 ? PlaybackState.STATE_PLAYING : now == 1 ? PlaybackState.STATE_PAUSED : PlaybackState.STATE_NONE,
                        0, now == 2 ? 1 : 0).build());
        session.setActive(now > 0);
        note(now > 0);
    }

    void learn(Learner l) {
        learner = l;
        state(real);
    }

    /** Xe giữ nút OK, nên ‹ hai lần là dừng, đang dừng thì › là phát. Chỉ ‹ phải chờ lần bấm thứ hai. */
    private static final int TWICE = 800;
    /** Một lần bấm có thể tới bằng hai đường gần như cùng lúc: chỉ tính một. */
    private static final long SAME = 60;
    private String before;
    private long beforeAt = -SAME;
    /** Chờ lần bấm thứ hai bao lâu. Xe chuyển nút tới box nhanh chậm khác nhau nên đo được trên trang gán nút. */
    int wait2() { return Math.min(1200, own.getInt("gap", TWICE)); }
    /** Nhớ nhịp bấm đôi vừa đo. false khi hai lần cách quá gần hoặc quá xa, không phải bấm đôi. */
    boolean pace(long gap) {
        if (gap < SAME || gap > 2000) return false;
        own.edit().putInt("gap", (int) Math.max(600, Math.min(1200, gap * 5 / 4 + 100))).apply();
        return true;
    }
    static final String PLAY = "play", PAUSE = "pause";
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private String waiting;
    /** Vừa dừng bằng vô lăng: vẫn nhận nút để bấm phát lại được. */
    private boolean rest;
    /** Lần bấm ‹ trước tới lúc nào, và tới lúc nào thì › còn tính là lần hai của "phát". */
    private long backAt = -10_000, playedTill;
    private static final long LATE = 2200;
    static final long HOLD = 3000;
    private final Runnable single = new Runnable() { @Override public void run() {
        // Máy đang bận thì lần bấm thứ hai có thể đã tới mà chưa kịp đọc: nhường một nhịp rồi mới quyết.
        main.postDelayed(settle, 60);
    } };
    private final Runnable settle = new Runnable() { @Override public void run() { String k = waiting; waiting = null; if (k != null) doIt(k, false, k); } };
    boolean twice() { return own.getBoolean("fast", true); }
    void twice(boolean on) { own.edit().putBoolean("fast", on).apply(); }
    boolean resting() { return rest && real == 1; }

    /** Báo mỗi lần nhận nút, để người lái thấy nút có tới app không và app hiểu thành gì. done rỗng là đang chờ bấm lần hai. */
    interface Echo { void onPress(String button, boolean two, String done); }
    Echo echo;
    private boolean doIt(String button, boolean two, String done) {
        if (echo != null) echo.onPress(button, two, done);
        boolean ok = target.onMediaKey(done);
        String sign = NEXT.equals(button) ? "›" : PREV.equals(button) ? "‹" : button;
        log(c.getString(ok ? R.string.log_did : R.string.log_nobody, two ? sign + " " + sign : sign, c.getString(WheelPage.name(done)), page()));
        return ok;
    }

    /** Nhật ký nút: từng tín hiệu tới box và app đã làm gì, để tìm ra vì sao nút lúc ăn lúc không. Chỉ giữ khi app đang mở. */
    private final java.util.ArrayDeque<String> log = new java.util.ArrayDeque<>();
    Runnable logged;
    private int held;
    String page() { return c.getString(real == 2 ? R.string.log_on : real == 1 ? R.string.log_off : R.string.log_none); }
    void log(String what) {
        log.addFirst(new java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.ROOT).format(new java.util.Date()) + "  " + what);
        while (log.size() > 60) log.removeLast();
        if (logged != null) logged.run();
    }
    String log() { return android.text.TextUtils.join("\n", log); }
    void clearLog() { log.clear(); }
    /** Ghi phím thô. Phím gõ chữ và phím âm lượng thì không ghi. */
    void saw(KeyEvent e, int via) {
        if (e == null || e.isPrintingKey() || volume(e.getKeyCode())) return;
        int id = id(e);
        String from = c.getString(via);
        if (e.getAction() == KeyEvent.ACTION_UP) { held = 0; log(c.getString(R.string.log_up, id, Math.max(0, e.getEventTime() - e.getDownTime()), from)); }
        else if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) { held = 0; log(c.getString(R.string.log_down, id, from)); }
        else if (e.getAction() == KeyEvent.ACTION_DOWN && held != id) { held = id; log(c.getString(R.string.log_hold, id, from)); }
    }

    private boolean fire(String k) {
        long now = android.os.SystemClock.uptimeMillis();
        if (k.equals(before) && now - beforeAt < SAME) { log(c.getString(R.string.log_same, now - beforeAt)); return true; }
        before = k;
        beforeAt = now;
        if (PAUSE.equals(k) || TOGGLE.equals(k) && real == 2) rest = true;
        if (!NEXT.equals(k) && !PREV.equals(k) || real <= 0 || !twice()) return doIt(k, false, k);
        if (NEXT.equals(k)) {
            flush();
            // Đang dừng thì › là phát ngay, lần bấm thứ hai theo sau thì bỏ qua. Đang phát thì qua bài liền, khỏi chờ.
            if (rest || real == 1) { rest = false; playedTill = now + LATE; return doIt(k, false, PLAY); }
            if (now < playedTill) { playedTill = 0; log(c.getString(R.string.log_second)); return true; }
            return doIt(k, false, NEXT);
        }
        // ‹ lần hai tới trễ vẫn là dừng: lần đầu cùng lắm mới tua về đầu bài.
        if (now - backAt < LATE) { drop(); backAt = -10_000; rest = true; return doIt(k, true, PAUSE); }
        flush();
        waiting = k;
        backAt = now;
        if (echo != null) echo.onPress(k, false, "");
        log(c.getString(R.string.log_wait, wait2()));
        main.postDelayed(single, wait2());
        return true;
    }

    boolean maps() { return own.getBoolean("maps", true); }
    void maps(boolean on) { own.edit().putBoolean("maps", on).apply(); }

    private boolean steers(String k) { return (NEXT.equals(k) || PREV.equals(k)) && learner == null && maps() && pilot != null && pilot.on(); }
    boolean steers(KeyEvent e) { return steers(action(id(e))); }

    private long nextAt = -10_000;
    private boolean heldDone;

    /** Lần bấm đầu làm ngay, lần hai theo sau mới là nói nơi đến hoặc dừng nhạc: xe chuyển lần hai tới trễ cũng không sao. */
    private void steer(String k) {
        long now = android.os.SystemClock.uptimeMillis();
        if (k.equals(before) && now - beforeAt < SAME) { log(c.getString(R.string.log_same, now - beforeAt)); return; }
        before = k;
        beforeAt = now;
        flush();
        boolean next = NEXT.equals(k), two = now - (next ? nextAt : backAt) < LATE;
        if (pilot.counting()) two = false;
        nextAt = backAt = -10_000;
        if (two && !next) { rest = real > 0; doIt(k, true, PAUSE); return; }
        if (!two && !pilot.counting()) { if (next) nextAt = now; else backAt = now; }
        String sign = next ? "›" : "‹";
        log(c.getString(R.string.log_maps, two ? sign + " " + sign : sign));
        pilot.tap(two ? VOICE : k);
    }

    /** Chỉ tin vào thời gian do phím báo, không tự đếm: xe không báo nhả nút thì không bao giờ tự đi. */
    private void held(KeyEvent e) {
        long ms = e.getEventTime() - e.getDownTime();
        if (heldDone || ms < 700) return;
        nextAt = -10_000;
        heldDone = pilot.hold(ms);
    }

    private void drop() { main.removeCallbacks(single); main.removeCallbacks(settle); waiting = null; }
    private void flush() { String k = waiting; drop(); if (k != null) { backAt = -10_000; doIt(k, false, k); } }

    boolean learning() { return learner != null; }

    /** Có gì khác lúc ban đầu không. */
    boolean assigned() { return !own.getAll().isEmpty(); }

    void forget() { own.edit().clear().apply(); }

    private static int at(String button) {
        for (int i = 0; i < BUTTONS.length; i++) if (BUTTONS[i].equals(button)) return i;
        return 0;
    }

    /** Mã của nút này, 0 là chưa biết. */
    int code(String button) { return own.getInt("c_" + button, CODES[at(button)]); }

    /** Việc của nút này: CAR là để xe dùng, NOTHING là không dùng. */
    String act(String button) { return own.getString("a_" + button, DOES[at(button)]); }

    void act(String button, String action) { own.edit().putString("a_" + button, action).apply(); }

    /** Nhớ mã của nút. Mã đang thuộc nút khác thì chuyển hẳn sang nút này. */
    void bind(String button, int code) {
        android.content.SharedPreferences.Editor e = own.edit();
        for (String b : BUTTONS) if (!b.equals(button) && code(b) == code) e.putInt("c_" + b, 0);
        e.putInt("c_" + button, code).remove("k" + code);
        if (CAR.equals(act(button))) e.putString("a_" + button, NOTHING);
        e.apply();
    }

    /** Nút nào trên hình có mã này, null nếu không có. */
    String button(int code) {
        if (code > 0) for (String b : BUTTONS) if (code(b) == code) return b;
        return null;
    }

    String action(int code) {
        // Nút đã gán ở bản 0.6.6 trở về trước.
        String mine = own.getString("k" + code, null), b = button(code);
        if (mine != null) return mine;
        if (b != null) { String a = act(b); return CAR.equals(a) || NOTHING.equals(a) ? null : a; }
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_CENTER: return null;
            case KeyEvent.KEYCODE_VOICE_ASSIST: case KeyEvent.KEYCODE_ASSIST: case KeyEvent.KEYCODE_SEARCH: return VOICE;
            default: return name(code);
        }
    }

    /** Nút không phải nút phát nhạc chuẩn: Android không tự chuyển cho app nào, EVLauncher phải tự nhận. */
    boolean extra(int code) { String a = action(code); return a != null && !a.equals(name(code)); }

    /** Việc không cần YouTube đang mở. */
    private static boolean free(String action) { return VOICE.equals(action) || FIND.equals(action) || PANE.equals(action); }

    private static boolean volume(int code) {
        return code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_MUTE;
    }

    void release() { drop(); note(false); session.release(); }

    static String name(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_MEDIA_NEXT: case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: return "next";
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: case KeyEvent.KEYCODE_MEDIA_REWIND: return "prev";
            case KeyEvent.KEYCODE_MEDIA_PLAY: return "play";
            case KeyEvent.KEYCODE_MEDIA_PAUSE: case KeyEvent.KEYCODE_MEDIA_STOP: return "pause";
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_HEADSETHOOK: return "toggle";
            default: return null;
        }
    }

    /** Nút lạ không có mã chuẩn thì lấy số của phần cứng. */
    static int id(KeyEvent e) { return e.getKeyCode() != 0 || e.getScanCode() == 0 ? e.getKeyCode() : 10_000 + e.getScanCode(); }

    boolean playing() { return real == 2; }

    /** true khi phím đã được dùng. Chỉ làm một lần lúc nhấn xuống, giữ phím không chuyển liên tục. */
    boolean key(KeyEvent e) {
        if (e == null) return false;
        if (learner != null) {
            if (volume(e.getKeyCode())) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) learner.onCode(id(e));
            return true;
        }
        String k = action(id(e));
        if (k == null) return false;
        if (steers(k)) {
            boolean first = e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0;
            if (first) { heldDone = false; steer(k); }
            else if (NEXT.equals(k) && (e.getAction() == KeyEvent.ACTION_DOWN || e.getEventTime() - e.getDownTime() >= HOLD)) held(e);
            return true;
        }
        if (free(k)) return e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() > 0 || target.onMediaKey(k);
        if (real <= 0 && extra(id(e))) return false;
        if (e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() > 0) return real > 0;
        return fire(k);
    }

    @Override public boolean onMediaButtonEvent(Intent i) {
        KeyEvent e = i.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
        saw(e, R.string.log_media);
        return key(e) || super.onMediaButtonEvent(i);
    }
    // Bộ điều khiển của box có thể gọi thẳng lệnh thay vì gửi phím.
    @Override public void onSkipToNext() { command(KeyEvent.KEYCODE_MEDIA_NEXT); }
    @Override public void onSkipToPrevious() { command(KeyEvent.KEYCODE_MEDIA_PREVIOUS); }
    @Override public void onPlay() { command(KeyEvent.KEYCODE_MEDIA_PLAY); }
    @Override public void onPause() { command(KeyEvent.KEYCODE_MEDIA_PAUSE); }
    @Override public void onStop() { command(KeyEvent.KEYCODE_MEDIA_STOP); }
    @Override public void onFastForward() { command(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD); }
    @Override public void onRewind() { command(KeyEvent.KEYCODE_MEDIA_REWIND); }

    /** Đi cùng đường với phím, để trang gán nút cũng thấy và nút đã gán cũng có tác dụng. */
    private void command(int code) {
        log(c.getString(R.string.log_command, code));
        if (learner != null) learner.onCode(code); else if (steers(action(code))) steer(action(code)); else if (action(code) != null) fire(action(code));
    }
}
