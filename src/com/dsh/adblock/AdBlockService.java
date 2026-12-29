package com.dsh.adblock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

/**
 * 以本機 VPN 攔截 DNS 查詢的廣告封鎖服務（免 Root）。
 * 只把傳往本機 DNS 伺服器 10.111.222.2 的 53 埠 UDP 查詢導進 TUN，
 * 命中的查詢直接回 NXDOMAIN，其餘轉送到上游 DNS，其他流量完全不經過 VPN。
 */
public class AdBlockService extends VpnService {

    public static final String ACTION_START = "com.dsh.adblock.action.START";
    public static final String ACTION_STOP = "com.dsh.adblock.action.STOP";
    private static final String PREF = "adblock_prefs";

    public static volatile boolean running = false;
    public static volatile long totalQueries = 0;
    public static volatile long blockedCount = 0;

    private static final LinkedList<String> recent = new LinkedList<>();

    private ParcelFileDescriptor vpn;
    private Thread worker;
    private volatile boolean stopping = false;
    private int notifyTick = 0;

    public static List<String> getRecent() {
        synchronized (recent) {
            return new ArrayList<>(recent);
        }
    }

    private static void addRecent(String domain) {
        synchronized (recent) {
            recent.addFirst(domain);
            while (recent.size() > 100) recent.removeLast();
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Blocklist.init(this);
        createChannel();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            NotificationChannel ch = new NotificationChannel(
                    "adblock", "廣告封鎖", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    private Notification buildNotification(String text) {
        PendingIntent stopPi = PendingIntent.getService(this, 0,
                new Intent(this, AdBlockService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent openPi = PendingIntent.getActivity(this, 1,
                new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, "adblock")
                : new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle("廣告封鎖執行中")
                .setContentText(text)
                .setContentIntent(openPi)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_menu_close_clear_cancel, "停止", stopPi).build())
                .build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopVpn();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        startForeground(1, buildNotification("正在攔截廣告網域"));
        if (vpn == null) startVpn();
        return START_NOT_STICKY;
    }

    private void startVpn() {
        stopping = false;
        Builder b = new Builder();
        b.setSession("廣告封鎖");
        b.addAddress("10.111.222.1", 32);
        b.addDnsServer("10.111.222.2");
        b.addRoute("10.111.222.2", 32);
        b.setMetered(false);
        try {
            vpn = b.establish();
        } catch (Throwable t) {
            vpn = null;
        }
        if (vpn == null) {
            running = false;
            stopForeground(true);
            stopSelf();
            return;
        }
        running = true;
        worker = new Thread(new Runnable() {
            @Override
            public void run() {
                loop(vpn);
            }
        }, "adblock-dns");
        worker.start();
    }

    private void loop(ParcelFileDescriptor pfd) {
        FileInputStream in = new FileInputStream(pfd.getFileDescriptor());
        FileOutputStream out = new FileOutputStream(pfd.getFileDescriptor());
        byte[] buf = new byte[32767];
        while (!stopping) {
            int len;
            try {
                len = in.read(buf);
            } catch (Throwable t) {
                break;
            }
            if (len <= 0) continue;
            try {
                handle(buf, len, out);
            } catch (Throwable ignored) {
                // 單一封包錯誤不影響整體
            }
        }
    }

    private void handle(byte[] buf, int len, FileOutputStream out) {
        if (len < 28) return;
        if (((buf[0] >> 4) & 0xF) != 4) return;
        int ihl = (buf[0] & 0xF) * 4;
        if (ihl < 20 || len < ihl + 8) return;
        if ((buf[9] & 0xFF) != 17) return; // 只處理 UDP

        int u = ihl;
        int srcPort = ((buf[u] & 0xFF) << 8) | (buf[u + 1] & 0xFF);
        int dstPort = ((buf[u + 2] & 0xFF) << 8) | (buf[u + 3] & 0xFF);
        if (dstPort != 53) return;

        int dnsOff = ihl + 8;
        int dnsLen = len - dnsOff;
        if (dnsLen < 12) return;
        byte[] dns = new byte[dnsLen];
        System.arraycopy(buf, dnsOff, dns, 0, dnsLen);

        DnsQuery q = parseQuery(dns, dnsLen);
        if (q == null) return;

        byte[] srcIp = new byte[4];
        byte[] dstIp = new byte[4];
        System.arraycopy(buf, 12, srcIp, 0, 4);
        System.arraycopy(buf, 16, dstIp, 0, 4);
        totalQueries++;

        if (Blocklist.isBlocked(q.name)) {
            blockedCount++;
            addRecent(q.name);
            notifyTick++;
            if (notifyTick >= 20) {
                notifyTick = 0;
                updateNotification();
            }
            byte[] resp = buildNxDomain(dns, q.end);
            if (resp != null) {
                try {
                    writePacket(out, resp, srcIp, srcPort, dstIp, 53);
                } catch (Throwable ignored) {
                }
            }
            return;
        }

        forward(dns, out, srcIp, srcPort, dstIp);
    }

    private void forward(byte[] dns, FileOutputStream out, byte[] clientIp, int clientPort, byte[] serverIp) {
        DatagramSocket s = null;
        try {
            s = new DatagramSocket();
            if (!protect(s)) return;
            s.setSoTimeout(2000);
            InetAddress up = InetAddress.getByName(upstream());
            s.send(new DatagramPacket(dns, dns.length, up, 53));
            byte[] rbuf = new byte[4096];
            DatagramPacket rp = new DatagramPacket(rbuf, rbuf.length);
            s.receive(rp);
            int rlen = rp.getLength();
            if (rlen <= 0) return;
            byte[] payload = new byte[rlen];
            System.arraycopy(rbuf, 0, payload, 0, rlen);
            writePacket(out, payload, clientIp, clientPort, serverIp, 53);
        } catch (Throwable ignored) {
        } finally {
            if (s != null) {
                try { s.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private String upstream() {
        return getSharedPreferences(PREF, MODE_PRIVATE).getString("upstream", "1.1.1.1");
    }

    private void updateNotification() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.notify(1, buildNotification("已攔截 " + blockedCount + " 次廣告查詢"));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onRevoke() {
        stopVpn();
        stopForeground(true);
        stopSelf();
        super.onRevoke();
    }

    private void stopVpn() {
        stopping = true;
        running = false;
        try {
            if (vpn != null) vpn.close();
        } catch (Throwable ignored) {
        }
        vpn = null;
    }

    @Override
    public void onDestroy() {
        stopVpn();
        super.onDestroy();
    }

    private static final class DnsQuery {
        String name;
        int end;
    }

    /** 解析 DNS 查詢，回傳網域名稱與問題區段結尾。 */
    private static DnsQuery parseQuery(byte[] dns, int len) {
        if (len < 13) return null;
        int flags = ((dns[2] & 0xFF) << 8) | (dns[3] & 0xFF);
        if ((flags & 0x8000) != 0) return null;
        int qd = ((dns[4] & 0xFF) << 8) | (dns[5] & 0xFF);
        if (qd < 1) return null;
        int off = 12;
        StringBuilder sb = new StringBuilder();
        for (int guard = 0; guard < 128; guard++) {
            if (off >= len) return null;
            int l = dns[off] & 0xFF;
            off++;
            if (l == 0) break;
            if ((l & 0xC0) != 0) return null;
            if (off + l > len) return null;
            sb.append(new String(dns, off, l, StandardCharsets.ISO_8859_1));
            sb.append('.');
            off += l;
        }
        if (sb.length() == 0) return null;
        String name = sb.substring(0, sb.length() - 1);
        if (off + 4 > len) return null;
        DnsQuery q = new DnsQuery();
        q.name = name;
        q.end = off + 4;
        return q;
    }

    private static byte[] buildNxDomain(byte[] dns, int qEnd) {
        if (qEnd <= 12 || qEnd > dns.length) return null;
        byte[] resp = new byte[qEnd];
        System.arraycopy(dns, 0, resp, 0, qEnd);
        resp[2] = (byte) 0x81;
        resp[3] = (byte) 0x83; // QR=1, RD=1, RA=1, RCODE=3 (NXDOMAIN)
        resp[4] = 0;
        resp[5] = 1; // QDCOUNT = 1
        for (int i = 6; i < 12; i++) resp[i] = 0;
        return resp;
    }

    /** 把 DNS 回應封包包成 IPv4/UDP 寫回 TUN（UDP checksum 設 0）。 */
    private static void writePacket(FileOutputStream out, byte[] payload,
                                    byte[] clientIp, int clientPort, byte[] serverIp, int serverPort)
            throws IOException {
        int total = 20 + 8 + payload.length;
        byte[] p = new byte[total];
        p[0] = 0x45;
        p[2] = (byte) (total >> 8);
        p[3] = (byte) total;
        p[8] = 64;
        p[9] = 17;
        System.arraycopy(serverIp, 0, p, 12, 4);
        System.arraycopy(clientIp, 0, p, 16, 4);

        int sum = 0;
        for (int i = 0; i < 20; i += 2) {
            sum += ((p[i] & 0xFF) << 8) | (p[i + 1] & 0xFF);
        }
        while ((sum >> 16) != 0) sum = (sum & 0xFFFF) + (sum >> 16);
        sum = (~sum) & 0xFFFF;
        p[10] = (byte) (sum >> 8);
        p[11] = (byte) sum;

        int u = 20;
        p[u] = (byte) (serverPort >> 8);
        p[u + 1] = (byte) serverPort;
        p[u + 2] = (byte) (clientPort >> 8);
        p[u + 3] = (byte) clientPort;
        int ulen = 8 + payload.length;
        p[u + 4] = (byte) (ulen >> 8);
        p[u + 5] = (byte) ulen;
        System.arraycopy(payload, 0, p, 28, payload.length);
        out.write(p);
    }
}
