package com.dsh.adblock;

import android.content.Context;
import android.content.SharedPreferences;

/** 試用期與解鎖狀態（目前為本機測試版，之後改接 Google Play Billing）。 */
public class Entitlements {

    private static final String PREF = "entitlements";
    private static final long DAY_MS = 24L * 60L * 60L * 1000L;
    public static final int TRIAL_DAYS = 20;

    private static final String K_START = "trial_start";
    private static final String K_YOUTUBE = "youtube_unlocked";
    private static final String K_WEB = "web_unlocked";

    private static SharedPreferences prefs;

    public static synchronized void init(Context ctx) {
        if (prefs != null) return;
        prefs = ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
        if (!prefs.contains(K_START)) {
            prefs.edit().putLong(K_START, System.currentTimeMillis()).apply();
        }
    }

    private static SharedPreferences p(Context ctx) {
        if (prefs == null) init(ctx);
        return prefs;
    }

    public static long trialStart(Context ctx) {
        return p(ctx).getLong(K_START, System.currentTimeMillis());
    }

    public static long trialEnd(Context ctx) {
        return trialStart(ctx) + TRIAL_DAYS * DAY_MS;
    }

    public static boolean isTrialActive(Context ctx) {
        return BuildConfig.FULL_UNLOCKED || System.currentTimeMillis() < trialEnd(ctx);
    }

    /** 剩餘天數（無條件進位），已結束回 0。 */
    public static int trialDaysLeft(Context ctx) {
        long left = trialEnd(ctx) - System.currentTimeMillis();
        if (left <= 0) return 0;
        return (int) Math.ceil(left / (double) DAY_MS);
    }

    public static boolean isYoutubeUnlocked(Context ctx) {
        return BuildConfig.FULL_UNLOCKED || p(ctx).getBoolean(K_YOUTUBE, false);
    }

    public static boolean isWebUnlocked(Context ctx) {
        return BuildConfig.FULL_UNLOCKED || p(ctx).getBoolean(K_WEB, false);
    }

    /** 網站廣告封鎖目前是否可用（試用中或已解鎖）。 */
    public static boolean isWebActive(Context ctx) {
        return isWebUnlocked(ctx) || isTrialActive(ctx);
    }

    public static void setUnlocked(Context ctx, boolean youtube) {
        p(ctx).edit().putBoolean(youtube ? K_YOUTUBE : K_WEB, true).apply();
    }

    /** 這筆 TXID 是否已經用過（避免同一筆付款解鎖多次）。 */
    public static boolean isTxUsed(Context ctx, String txid) {
        return p(ctx).contains("tx_" + txid);
    }

    public static void markTxUsed(Context ctx, String txid, String product) {
        p(ctx).edit().putString("tx_" + txid, product).apply();
    }

    /** 測試用：重設 20 天試用期。 */
    public static void resetTrial(Context ctx) {
        p(ctx).edit().putLong(K_START, System.currentTimeMillis()).apply();
    }

    /** 測試用：清除所有解鎖與試用紀錄。 */
    public static void resetAll(Context ctx) {
        p(ctx).edit().clear().putLong(K_START, System.currentTimeMillis()).apply();
    }
}
