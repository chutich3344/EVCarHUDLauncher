package com.evcar.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONObject;

/** Nhận kết quả của LANE trên điện thoại qua Wi-Fi chung. Cách nói chuyện ghi ở BoxLink.kt trong mã LANE. */
final class LaneLink {
    interface Host { void onLane(); }
    /** Ô LANE đang hiện trên màn: chỉ xin hình khi có ít nhất một ô. */
    interface Viewer { void onPicture(Bitmap b); }

    static final int OFF = 0, SEARCHING = 1, WRONG = 2, WAIT = 3, LIVE = 4;
    private static final byte[] HELLO = {'L', 'A', 'N', 'E', '1'};
    private static final int MAX = 3_000_000;
    static int port = 47620;
    /** Chỉ bài kiểm thử bật: coi địa chỉ nội bộ của máy là một mạng Wi-Fi. */
    static boolean LOOP;

    static final class State {
        boolean run, scan;
        int level, limit;
        /** Khoảng cách tối thiểu nên giữ, chỉ xADAS có. */
        int gap;
        float dist = -1;
        String say = "";
    }

    private final Context c;
    private final Host host;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<Viewer> viewers = new HashSet<>();
    int state = OFF;
    /** null khi chưa nối hoặc vừa mất kết nối, để không bao giờ hiện số cũ. */
    State now;
    private volatile Worker worker;
    /** Box không ở mạng nội bộ nào, ví dụ chỉ có sóng di động: không thể thấy điện thoại. */
    volatile boolean alone;
    /** Địa chỉ của box trên Wi-Fi, và số máy khác thấy được ở lượt dò gần nhất (-1: chưa dò). Để người dùng biết kẹt ở đâu. */
    volatile String me;
    volatile int seen = -1;
    /** Máy đang mở cổng của LANE nhưng chưa nói chuyện xong. */
    volatile String met;

    LaneLink(Context c, Host host) { this.c = c; this.host = host; }

    static String code(Context c) { return c.getSharedPreferences("evlauncher", Context.MODE_PRIVATE).getString("laneCode", ""); }

    void setCode(String code) {
        c.getSharedPreferences("evlauncher", Context.MODE_PRIVATE).edit().putString("laneCode", code).apply();
        if (worker != null) { stop(); start(); }
        host.onLane();
    }

    void start() {
        if (worker != null || code(c).isEmpty()) return;
        state = SEARCHING;
        worker = new Worker(code(c));
        worker.setDaemon(true);
        worker.start();
    }

    void stop() {
        Worker w = worker;
        worker = null;
        state = OFF;
        now = null;
        if (w != null) w.end();
    }

    boolean live() { return state == LIVE && now != null; }

    /** Có ô LANE đang hiện thì bong bóng LANE tự ẩn. */
    boolean watched() { return !viewers.isEmpty(); }

    void watch(Viewer v) { if (viewers.add(v)) { ask(); host.onLane(); } }
    void unwatch(Viewer v) { if (viewers.remove(v)) { ask(); host.onLane(); } }

    private void ask() {
        Worker w = worker;
        if (w != null) w.ask(!viewers.isEmpty());
    }

    private void set(final Worker from, final int to, final State s) {
        main.post(new Runnable() { @Override public void run() {
            if (worker != from) return;
            boolean fresh = to == LIVE && state != LIVE;
            state = to;
            now = to == LIVE ? s : null;
            if (fresh) ask();
            host.onLane();
        } });
    }

    static byte[] proof(String code, String who, byte[] nonce) throws IOException {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(code.getBytes("UTF-8"), "HmacSHA256"));
            m.update(who.getBytes("UTF-8"));
            return m.doFinal(nonce);
        } catch (java.security.GeneralSecurityException e) { throw new IOException(e); }
    }

    private final class Worker extends Thread {
        private final String code;
        private volatile boolean over;
        private volatile Socket socket;
        private boolean want, open;
        private final Object lock = new Object();
        private final Bitmap[] ring = new Bitmap[3];
        private int at;

        Worker(String code) { super("lane"); this.code = code; }

        void end() {
            over = true;
            interrupt();
            // Đóng ở luồng khác, vì luồng chính không được đụng tới mạng.
            new Thread("lane-close") { @Override public void run() { shut(); } }.start();
        }

        private void shut() {
            try { Socket s = socket; if (s != null) s.close(); } catch (IOException e) { /* Đã đóng. */ }
            synchronized (lock) { lock.notifyAll(); }
        }

        void ask(boolean on) { synchronized (lock) { want = open = on; lock.notifyAll(); } }

        @Override public void run() {
            while (!over) {
                int result = SEARCHING;
                try {
                    met = null;
                    Socket s = find();
                    if (s != null) result = talk(s);
                } catch (IOException e) { Log.d("EVLauncher", "LANE: " + e.getMessage()); }
                finally { shut(); socket = null; }
                if (over) return;
                set(this, result, null);
                // Thử lại mã sai thì LANE khoá: chờ người dùng nhập mã khác.
                if (result == WRONG) { synchronized (this) { while (!over) try { wait(); } catch (InterruptedException e) { /* Đổi mã hoặc dừng. */ } } return; }
                try { sleep(result == SEARCHING ? 1500 : result == WAIT ? 30_000 : 10_000); } catch (InterruptedException e) { /* Dừng, hoặc đổi mã. */ }
            }
        }

        private Socket open(Network n, InetAddress to) {
            Socket s = null;
            try {
                s = n == null ? new Socket() : n.getSocketFactory().createSocket();
                s.connect(new InetSocketAddress(to, port), 1500);
                return s;
            } catch (IOException | RuntimeException e) {
                try { if (s != null) s.close(); } catch (IOException x) { /* Chưa mở được. */ }
                return null;
            }
        }

        private int tries;

        /** Điện thoại phát Wi-Fi thì nó chính là cổng mạng của box. Không phải thì hỏi cả mạng. */
        private Socket find() {
            // Có mạng và điện thoại lọc bỏ lời hỏi chung: cứ ba lượt thì một lượt gõ cửa từng địa chỉ trong mạng.
            boolean each = ++tries % 3 == 2;
            int others = 0;
            String mine = null;
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities has = cm.getNetworkCapabilities(n);
                LinkProperties l = cm.getLinkProperties(n);
                if (l == null || has == null || has.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) || has.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue;
                for (RouteInfo r : l.getRoutes()) {
                    if (over) return null;
                    if (!r.isDefaultRoute() || !(r.getGateway() instanceof Inet4Address) || r.getGateway().isAnyLocalAddress()) continue;
                    Socket s = open(n, r.getGateway());
                    if (s != null) return s;
                }
                // Hỏi đúng trên mạng này: Wi-Fi xe không có Internet thì Android đẩy gói thường sang sóng di động.
                List<InetAddress> to = new ArrayList<>(), all = new ArrayList<>();
                for (LinkAddress a : l.getLinkAddresses()) if (a.getAddress() instanceof Inet4Address && (LOOP || !a.getAddress().isLoopbackAddress())) {
                    mine = me = a.getAddress().getHostAddress();
                    to.addAll(around(a.getAddress().getAddress(), a.getPrefixLength(), false));
                    if (each) all.addAll(around(a.getAddress().getAddress(), a.getPrefixLength(), true));
                }
                InetAddress a = to.isEmpty() || over ? null : ask(n, to);
                Socket s = a == null || over ? null : open(n, a);
                if (s != null) return s;
                if (all.isEmpty() || over) continue;
                all.removeAll(to);
                for (RouteInfo r : l.getRoutes()) if (r.getGateway() != null) all.remove(r.getGateway());
                AtomicInteger near = new AtomicInteger();
                if ((s = knock(n, all, near)) != null) return s;
                others += near.get();
            }
            me = mine;
            if (each) seen = others;
            // Box tự phát Wi-Fi thì mạng đó không nằm trong danh sách trên.
            InetAddress a = over ? null : shout();
            return a == null || over ? null : open(null, a);
        }

        /** Gõ cổng của LANE ở mọi địa chỉ cùng lúc. Máy có mặt mà không mở LANE thì từ chối ngay, nên đếm được số máy trong mạng. */
        private Socket knock(final Network n, List<InetAddress> all, final AtomicInteger near) {
            final java.util.concurrent.ConcurrentLinkedQueue<InetAddress> left = new java.util.concurrent.ConcurrentLinkedQueue<>(all);
            final java.util.concurrent.atomic.AtomicReference<Socket> got = new java.util.concurrent.atomic.AtomicReference<>();
            List<Thread> team = new ArrayList<>();
            for (int i = 0; i < 32; i++) {
                Thread t = new Thread("lane-knock") { @Override public void run() {
                    InetAddress a;
                    while (!over && got.get() == null && (a = left.poll()) != null) {
                        Socket s = null;
                        try {
                            s = n.getSocketFactory().createSocket();
                            s.connect(new InetSocketAddress(a, port), 500);
                            if (got.compareAndSet(null, s)) s = null;
                        } catch (java.net.ConnectException e) { if (String.valueOf(e.getMessage()).toLowerCase(java.util.Locale.ROOT).contains("refused")) near.incrementAndGet(); }
                        catch (IOException | RuntimeException e) { /* Không có máy ở địa chỉ này. */ }
                        if (s != null) try { s.close(); } catch (IOException e) { /* Đã đóng. */ }
                    }
                } };
                t.setDaemon(true);
                t.start();
                team.add(t);
            }
            for (Thread t : team) try { t.join(); } catch (InterruptedException e) { interrupt(); break; }
            return got.get();
        }

        private InetAddress ask(Network n, List<InetAddress> to) {
            try (DatagramSocket u = new DatagramSocket()) {
                n.bindSocket(u);
                u.setBroadcast(true);
                u.setSoTimeout(700);
                byte[] q = "LANE?".getBytes("UTF-8");
                for (InetAddress a : to) try { u.send(new DatagramPacket(q, q.length, a, port)); } catch (IOException e) { /* Địa chỉ này không gửi được. */ }
                return answer(u);
            } catch (IOException | RuntimeException e) { return null; }
        }

        private InetAddress answer(DatagramSocket u) throws IOException {
            DatagramPacket p = new DatagramPacket(new byte[16], 16);
            u.receive(p);
            return "LANE!".equals(new String(p.getData(), 0, p.getLength(), "UTF-8")) ? p.getAddress() : null;
        }

        private InetAddress shout() {
            try (DatagramSocket u = new DatagramSocket()) {
                u.setBroadcast(true);
                u.setSoTimeout(700);
                byte[] q = "LANE?".getBytes("UTF-8");
                int asked = 0;
                for (NetworkInterface i : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                    if (!i.isUp()) continue;
                    for (InterfaceAddress a : i.getInterfaceAddresses()) {
                        InetAddress to = i.isLoopback() ? a.getAddress() : a.getBroadcast();
                        if (!(to instanceof Inet4Address)) continue;
                        if (!i.isLoopback()) asked++;
                        try { u.send(new DatagramPacket(q, q.length, to, port)); } catch (IOException e) { /* Mạng này không cho phát. */ }
                    }
                }
                alone = asked == 0;
                return answer(u);
            } catch (IOException | RuntimeException e) { return null; }
        }

        private int talk(Socket s) throws IOException {
            socket = s;
            if (over) return SEARCHING;
            met = s.getInetAddress().getHostAddress();
            s.setTcpNoDelay(true);
            // Điện thoại gửi trạng thái 5 lần mỗi giây. Im 2 giây là mất kết nối.
            s.setSoTimeout(4000);
            DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(s.getInputStream(), 65536));
            final OutputStream out = s.getOutputStream();
            byte[] hello = new byte[HELLO.length], nonce = new byte[16], back = new byte[32];
            in.readFully(hello);
            if (!java.util.Arrays.equals(hello, HELLO)) return SEARCHING;
            in.readFully(nonce);
            out.write(proof(code, "box", nonce));
            out.flush();
            int ok = in.read();
            if (ok == 'W') return WAIT;
            if (ok != 'O') return ok == 'N' ? WRONG : SEARCHING;
            in.readFully(back);
            if (!MessageDigest.isEqual(back, proof(code, "phone", nonce))) return WRONG;
            s.setSoTimeout(2000);
            met = null;
            seen = -1;
            asker(s, out);
            byte[] body = new byte[256 * 1024];
            while (!over) {
                int type;
                try { type = in.read(); } catch (SocketTimeoutException e) { return SEARCHING; }
                if (type < 0) return SEARCHING;
                int len = in.readInt();
                if (len < 0 || len > MAX) throw new IOException("gói hỏng");
                if (len > body.length) body = new byte[len];
                in.readFully(body, 0, len);
                if (type == 'S') set(this, LIVE, read(new String(body, 0, len, "UTF-8")));
                else if (type == 'P') picture(body, len);
            }
            return SEARCHING;
        }

        /** Xin hình mới sau khi đã hiện hình trước, nên mạng chậm thì hình thưa đi chứ không trễ dần. */
        private void asker(final Socket s, final OutputStream out) {
            new Thread("lane-ask") { @Override public void run() {
                try {
                    while (!over && !s.isClosed()) {
                        boolean one;
                        synchronized (lock) {
                            if (!want) lock.wait(1000);
                            one = want;
                            want = false;
                        }
                        out.write(one ? 'P' : 'A');
                        out.flush();
                    }
                } catch (IOException | InterruptedException e) { /* Luồng đọc tự nối lại. */ }
            } }.start();
        }

        private void picture(byte[] body, int len) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inMutable = true;
            o.inSampleSize = 1;
            o.inBitmap = ring[at];
            Bitmap b;
            try { b = BitmapFactory.decodeByteArray(body, 0, len, o); }
            catch (IllegalArgumentException e) { o.inBitmap = null; b = BitmapFactory.decodeByteArray(body, 0, len, o); }
            ring[at] = b;
            at = (at + 1) % ring.length;
            final Bitmap got = b;
            main.post(new Runnable() { @Override public void run() {
                if (worker != Worker.this) return;
                if (got != null) for (Viewer v : viewers) v.onPicture(got);
                synchronized (lock) { want = open; lock.notifyAll(); }
            } });
        }
    }

    /** Địa chỉ gọi chung của mạng, thêm từng máy trong cụm 256 địa chỉ quanh box khi each. */
    static List<InetAddress> around(byte[] me, int bits, boolean each) {
        List<InetAddress> out = new ArrayList<>();
        if (me.length != 4 || bits < 8 || bits > 30) return out;
        int ip = (me[0] & 255) << 24 | (me[1] & 255) << 16 | (me[2] & 255) << 8 | me[3] & 255;
        int all = ip | -1 >>> bits;
        out.add(address(all));
        if (!each) return out;
        int wide = Math.max(bits, 24), first = ip & ~(-1 >>> wide), last = ip | -1 >>> wide;
        for (int i = first + 1; i < last; i++) if (i != ip) out.add(address(i));
        return out;
    }

    private static InetAddress address(int ip) {
        try { return InetAddress.getByAddress(new byte[] {(byte) (ip >> 24), (byte) (ip >> 16), (byte) (ip >> 8), (byte) ip}); }
        catch (java.net.UnknownHostException e) { throw new IllegalStateException(e); }
    }

    static State read(String json) throws IOException {
        try {
            JSONObject o = new JSONObject(json);
            State s = new State();
            s.run = o.optBoolean("run");
            s.scan = o.optBoolean("scan");
            s.level = o.optInt("level");
            s.limit = o.optInt("limit");
            s.dist = (float) o.optDouble("dist", -1);
            s.say = o.optString("say");
            return s;
        } catch (org.json.JSONException e) { throw new IOException(e); }
    }
}
