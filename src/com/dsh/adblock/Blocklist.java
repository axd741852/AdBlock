package com.dsh.adblock;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 廣告/追蹤網域清單：內建 + 使用者自訂（封鎖 / 允許），以網域後綴比對。 */
public class Blocklist {

    private static final String PREF = "adblock_rules";
    private static final String KEY_BLOCK = "blocked";
    private static final String KEY_ALLOW = "allowed";

    private static final String[] BUILTIN = {
            // Google / AdMob / AdSense
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adservice.google.com", "2mdn.net", "admob.com",
            // AppLovin
            "applovin.com", "applovin.video",
            // Unity Ads
            "unityads.unity3d.com",
            // ironSource
            "ironsrc.com", "applixir.com",
            // Vungle
            "vungle.com",
            // Chartboost
            "chartboost.com",
            // AdColony
            "adcolony.com",
            // InMobi
            "inmobi.com", "inmobicdn.net",
            // MoPub
            "mopub.com",
            // Tapjoy
            "tapjoy.com", "tapjoyads.com",
            // Fyber
            "fyber.com", "inner-active.mobi",
            // Pangle（字節跳動）
            "pangle.io", "pangleglobal.com",
            // Mintegral
            "mintegral.com", "mintegral.net",
            // Smaato
            "smaato.com", "smaato.net",
            // Criteo
            "criteo.com", "criteo.net",
            // Outbrain / Taboola
            "outbrain.com", "taboola.com",
            // Amazon Ads
            "amazon-adsystem.com",
            // Xandr / PubMatic / OpenX / Rubicon / Magnite
            "adnxs.com", "pubmatic.com", "openx.net", "rubiconproject.com", "magnite.com",
            // Sharethrough / Supersonic / StartApp
            "sharethrough.com", "supersonicads.com", "startapp.com",
            "startappexchange.com", "startappservice.com",
            // Leadbolt / Airpush / Mobvista
            "leadbolt.com", "airpush.com", "mobvista.com",
            // 中國廣告平台
            "gdt.qq.com", "union.baidu.com", "cpro.baidu.com", "pos.baidu.com",
            // 手機廠商廣告
            "ads.huawei.com", "ads.hicloud.com", "ad.xiaomi.com", "ad.mi.com",
            "ads.oppomobile.com", "adsfs.oppomobile.com", "ads.vivo.com.cn",
            "adsdk.vivo.com.cn", "ad.meizu.com", "sigmob.com",
            // 大型平台廣告後台
            "an.facebook.com", "ads-twitter.com", "ads.twitter.com",
            "ads.linkedin.com", "ads.snapchat.com", "ads.pinterest.com",
            "ads.tiktok.com"
    };

    private static final Set<String> blocked = new HashSet<>();
    private static final Set<String> allowed = new HashSet<>();
    private static boolean loaded = false;
    private static SharedPreferences prefs;

    public static synchronized void init(Context ctx) {
        if (loaded) return;
        prefs = ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
        for (String d : BUILTIN) blocked.add(normalize(d));
        addAll(blocked, prefs.getString(KEY_BLOCK, ""));
        addAll(allowed, prefs.getString(KEY_ALLOW, ""));
        loaded = true;
    }

    public static String normalize(String host) {
        if (host == null) return "";
        String d = host.trim().toLowerCase(Locale.ROOT);
        while (d.startsWith(".")) d = d.substring(1);
        while (d.endsWith(".")) d = d.substring(0, d.length() - 1);
        return d;
    }

    private static void addAll(Set<String> set, String csv) {
        if (csv == null || csv.isEmpty()) return;
        for (String s : csv.split(",")) {
            String d = normalize(s);
            if (!d.isEmpty()) set.add(d);
        }
    }

    /** 網域本身或其任一後綴命中允許清單就放行；否則命中封鎖清單就封鎖。 */
    public static synchronized boolean isBlocked(String host) {
        String d = normalize(host);
        if (d.isEmpty()) return false;
        for (String s = d; s.indexOf('.') >= 0; s = s.substring(s.indexOf('.') + 1)) {
            if (allowed.contains(s)) return false;
        }
        if (allowed.contains(d)) return false;
        for (String s = d; ; ) {
            if (blocked.contains(s)) return true;
            int i = s.indexOf('.');
            if (i < 0) break;
            s = s.substring(i + 1);
        }
        return false;
    }

    public static synchronized void addBlocked(Context ctx, String host) {
        init(ctx);
        String d = normalize(host);
        if (d.isEmpty()) return;
        blocked.add(d);
        allowed.remove(d);
        save(ctx);
    }

    public static synchronized void addAllowed(Context ctx, String host) {
        init(ctx);
        String d = normalize(host);
        if (d.isEmpty()) return;
        allowed.add(d);
        blocked.remove(d);
        save(ctx);
    }

    public static synchronized void removeBlocked(Context ctx, String host) {
        init(ctx);
        blocked.remove(normalize(host));
        save(ctx);
    }

    public static synchronized void removeAllowed(Context ctx, String host) {
        init(ctx);
        allowed.remove(normalize(host));
        save(ctx);
    }

    public static synchronized List<String> customBlocked() {
        List<String> out = new ArrayList<>();
        for (String d : blocked) {
            if (!isBuiltin(d)) out.add(d);
        }
        return out;
    }

    public static synchronized List<String> customAllowed() {
        List<String> out = new ArrayList<>();
        for (String d : allowed) out.add(d);
        return out;
    }

    private static boolean isBuiltin(String d) {
        for (String b : BUILTIN) {
            if (b.equals(d)) return true;
        }
        return false;
    }

    private static void save(Context ctx) {
        if (prefs == null) prefs = ctx.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE);
        prefs.edit()
                .putString(KEY_BLOCK, join(blocked))
                .putString(KEY_ALLOW, join(allowed))
                .apply();
    }

    private static String join(Set<String> set) {
        StringBuilder sb = new StringBuilder();
        for (String d : set) {
            if (sb.length() > 0) sb.append(',');
            sb.append(d);
        }
        return sb.toString();
    }

    public static synchronized int blockedCount() {
        return blocked.size();
    }
}
