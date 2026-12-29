package com.dsh.adblock;

import android.net.Uri;

import java.util.Locale;

/** 網頁層級的廣告請求規則（瀏覽器用），依解鎖狀態分開。 */
public class AdRules {

    /** YouTube 專用（需解鎖 YouTube 功能）。 */
    private static final String[] YT_PATTERNS = {
            "ads.youtube.com",
            "youtube.com/pagead",
            "youtube.com/api/stats/ads",
            "youtube.com/ptracking",
            "youtube.com/get_midroll_info",
            "youtube.com/youtubei/v1/player/ad_break"
    };

    /** 一般網站（網站試用中或已解鎖、或已解鎖 YouTube 功能時）。 */
    private static final String[] GENERAL_PATTERNS = {
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "adservice.google.com",
            "static.doubleclick.net"
    };

    /**
     * @param webActive     網站廣告封鎖是否可用（試用中或已解鎖）
     * @param youtubeActive YouTube 廣告封鎖是否已解鎖
     */
    public static boolean shouldBlock(String url, boolean webActive, boolean youtubeActive) {
        if (url == null) return false;
        String u = url.toLowerCase(Locale.ROOT);

        for (String p : YT_PATTERNS) {
            if (youtubeActive && u.contains(p)) return true;
        }
        if (!webActive && !youtubeActive) return false;

        for (String p : GENERAL_PATTERNS) {
            if (u.contains(p)) return true;
        }
        try {
            String host = Uri.parse(url).getHost();
            if (host != null) {
                host = host.toLowerCase(Locale.ROOT);
                if (AdHosts.isAdHost(host) || Blocklist.isBlocked(host)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
