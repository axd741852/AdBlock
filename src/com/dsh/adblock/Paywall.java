package com.dsh.adblock;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.widget.Toast;

/**
 * 收費方案 UI：YouTube 一次買斷 US$2.50；網站廣告封鎖試用 20 天後一次買斷 US$1.50。
 *
 * 目前 TEST_MODE = true：按確認直接解鎖（本機），不會真的收費。
 * 上架前把 TEST_MODE 改成 false，並在 confirmPurchase() 裡改接 Google Play Billing
 * （商品 ID：PRODUCT_YOUTUBE / PRODUCT_WEB，皆為 INAPP 一次性商品）。
 */
public class Paywall {

    public static final String PRODUCT_YOUTUBE = "youtube_unlock";
    public static final String PRODUCT_WEB = "web_unlock";
    public static final String PRICE_YOUTUBE = "US$2.50";
    public static final String PRICE_WEB = "US$1.50";

    /** 測試模式：不經過 Google Play，直接本機解鎖。上架前改為 false。 */
    public static final boolean TEST_MODE = true;

    public static String webStatus(Activity a) {
        if (Entitlements.isWebUnlocked(a)) return "已解鎖（無限用）";
        if (Entitlements.isTrialActive(a)) return "試用中，剩 " + Entitlements.trialDaysLeft(a) + " 天";
        return "試用已結束，未解鎖";
    }

    public static String youtubeStatus(Activity a) {
        return Entitlements.isYoutubeUnlocked(a) ? "已解鎖" : "未解鎖";
    }

    public static void show(final Activity activity, final Runnable onChanged) {
        String msg = "網站廣告封鎖（" + PRICE_WEB + "，一次買斷）\n"
                + "　狀態：" + webStatus(activity) + "\n\n"
                + "YouTube 廣告封鎖（" + PRICE_YOUTUBE + "，一次買斷）\n"
                + "　狀態：" + youtubeStatus(activity) + "\n\n"
                + (TEST_MODE
                ? "目前是測試模式：按購買會直接解鎖，不會收費。\n正式上架後改由 Google Play 結帳（商品：web_unlock、youtube_unlock）。"
                : "購買會透過 Google Play 結帳。");
        AlertDialog.Builder b = new AlertDialog.Builder(activity)
                .setTitle("解鎖方案")
                .setMessage(msg)
                .setPositiveButton("YouTube " + PRICE_YOUTUBE, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        buy(activity, true, onChanged);
                    }
                })
                .setNeutralButton("網站 " + PRICE_WEB, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        buy(activity, false, onChanged);
                    }
                })
                .setNegativeButton("關閉", null);
        b.show();
    }

    private static void buy(final Activity activity, final boolean youtube, final Runnable onChanged) {
        if (youtube && Entitlements.isYoutubeUnlocked(activity)) {
            Toast.makeText(activity, "YouTube 已經解鎖", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!youtube && Entitlements.isWebUnlocked(activity)) {
            Toast.makeText(activity, "網站廣告封鎖已經解鎖", Toast.LENGTH_SHORT).show();
            return;
        }
        final String name = youtube ? "YouTube 廣告封鎖" : "網站廣告封鎖";
        final String price = youtube ? PRICE_YOUTUBE : PRICE_WEB;
        if (!TEST_MODE) {
            // TODO 上架前：這裡改成 billingClient.launchBillingFlow(...)，
            // 商品 ID 用 PRODUCT_YOUTUBE / PRODUCT_WEB，並在 purchasesUpdated 回呼確認。
            Toast.makeText(activity, "Google Play 結帳尚未接入", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle("測試結帳")
                .setMessage(name + "：" + price + "（一次買斷）\n\n目前是測試模式，按「確認解鎖」會直接開啟功能，不會收費。")
                .setPositiveButton("確認解鎖", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Entitlements.setUnlocked(activity, youtube);
                        Toast.makeText(activity, name + " 已解鎖（測試）", Toast.LENGTH_SHORT).show();
                        if (onChanged != null) onChanged.run();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }
}
