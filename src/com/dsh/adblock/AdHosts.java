package com.dsh.adblock;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.HashSet;

/** 瀏覽器用的廣告主機清單（來自開源 hosts 清單，資產檔 ad_hosts.txt）。 */
public class AdHosts {

    private static final HashSet<String> hosts = new HashSet<>();
    private static volatile boolean loaded = false;
    private static volatile boolean loading = false;

    public static synchronized void load(Context ctx) {
        if (loaded || loading) return;
        loading = true;
        BufferedReader r = null;
        try {
            r = new BufferedReader(new InputStreamReader(
                    ctx.getAssets().open("ad_hosts.txt"), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim().toLowerCase(java.util.Locale.ROOT);
                if (!line.isEmpty() && !line.startsWith("#")) hosts.add(line);
            }
            loaded = true;
        } catch (Throwable ignored) {
        } finally {
            if (r != null) {
                try { r.close(); } catch (Throwable ignored) {}
            }
        }
        loading = false;
    }

    public static boolean isLoaded() {
        return loaded;
    }

    public static boolean isAdHost(String host) {
        if (!loaded || host == null || host.isEmpty()) return false;
        String d = Blocklist.normalize(host);
        for (String s = d; ; ) {
            if (hosts.contains(s)) return true;
            int i = s.indexOf('.');
            if (i < 0) break;
            s = s.substring(i + 1);
        }
        return false;
    }

    public static int size() {
        return hosts.size();
    }
}
