package com.dsh.adblock;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

/**
 * 收費方案 UI：USDT（TRC20）轉帳後輸入 TXID 驗證。
 * 網站廣告封鎖：試用 20 天後 1.5 USDT 一次買斷。
 * YouTube 廣告封鎖：2.5 USDT 一次買斷。
 */
public class Paywall {

    public static final String PRODUCT_YOUTUBE = "youtube_unlock";
    public static final String PRODUCT_WEB = "web_unlock";

    public static String webStatus(Activity a) {
        if (Entitlements.isWebUnlocked(a)) return "已解鎖（無限用）";
        if (Entitlements.isTrialActive(a)) return "試用中，剩 " + Entitlements.trialDaysLeft(a) + " 天";
        return "試用已結束，未解鎖";
    }

    public static String youtubeStatus(Activity a) {
        return Entitlements.isYoutubeUnlocked(a) ? "已解鎖" : "未解鎖";
    }

    public static void show(final Activity activity, final Runnable onChanged) {
        String msg = "網站廣告封鎖（1.5 USDT，一次買斷）\n"
                + "　狀態：" + webStatus(activity) + "\n\n"
                + "YouTube 廣告封鎖（2.5 USDT，一次買斷）\n"
                + "　狀態：" + youtubeStatus(activity) + "\n\n"
                + "付款方式：USDT（TRC20 網路），付款後輸入交易 TXID 驗證。";
        new AlertDialog.Builder(activity)
                .setTitle("解鎖方案")
                .setMessage(msg)
                .setPositiveButton("YouTube 2.5 USDT", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        buy(activity, true, onChanged);
                    }
                })
                .setNeutralButton("網站 1.5 USDT", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        buy(activity, false, onChanged);
                    }
                })
                .setNegativeButton("關閉", null)
                .show();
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
        showPayment(activity, youtube, onChanged);
    }

    private static void showPayment(final Activity activity, final boolean youtube, final Runnable onChanged) {
        final String product = youtube ? "YouTube 廣告封鎖" : "網站廣告封鎖";
        final String price = youtube ? UsdtVerifier.PRICE_YOUTUBE_TEXT : UsdtVerifier.PRICE_WEB_TEXT;
        String msg = "方案：" + product + "\n"
                + "金額：" + price + " USDT（一次買斷）\n\n"
                + "收款地址（TRC20）：\n" + UsdtVerifier.RECEIVE_ADDRESS + "\n\n"
                + "步驟：\n"
                + "1. 用支援 Tron 的錢包（如 TronLink）轉 USDT，網路選 TRC20。\n"
                + "2. 金額不可少於 " + price + " USDT。\n"
                + "3. 完成後按「我已付款」，貼上交易 TXID 驗證。\n\n"
                + "只接受 TRC20 USDT；用其他網路（ERC20／BEP20）轉帳無法自動驗證。";
        new AlertDialog.Builder(activity)
                .setTitle("USDT 付款")
                .setMessage(msg)
                .setPositiveButton("我已付款", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        askTxid(activity, youtube, onChanged);
                    }
                })
                .setNeutralButton("複製地址", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        copyAddress(activity);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private static void copyAddress(Activity activity) {
        try {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("USDT TRC20", UsdtVerifier.RECEIVE_ADDRESS));
            Toast.makeText(activity, "已複製收款地址", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(activity, "無法複製", Toast.LENGTH_SHORT).show();
        }
    }

    private static void askTxid(final Activity activity, final boolean youtube, final Runnable onChanged) {
        final EditText input = new EditText(activity);
        input.setHint("64 位交易雜湊（TXID）");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        input.setSingleLine(true);
        int pad = Math.round(16 * activity.getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(activity)
                .setTitle("輸入交易 TXID")
                .setMessage("付款後在錢包或 Tronscan 複製交易雜湊（Transaction Hash），貼到這裡驗證。")
                .setView(input)
                .setPositiveButton("驗證", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String txid = input.getText() == null ? "" : input.getText().toString().trim().toLowerCase();
                        if (!txid.matches("[0-9a-f]{64}")) {
                            Toast.makeText(activity, "TXID 格式錯誤（需 64 位英數）", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (Entitlements.isTxUsed(activity, txid)) {
                            Toast.makeText(activity, "這筆交易已經使用過", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        verifyAsync(activity, txid, youtube, onChanged);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private static void verifyAsync(final Activity activity, final String txid,
                                    final boolean youtube, final Runnable onChanged) {
        Toast.makeText(activity, "正在驗證交易…", Toast.LENGTH_SHORT).show();
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override public void run() {
                long need = youtube ? UsdtVerifier.PRICE_YOUTUBE_MICRO : UsdtVerifier.PRICE_WEB_MICRO;
                final UsdtVerifier.Result r = UsdtVerifier.verify(txid, need);
                main.post(new Runnable() {
                    @Override public void run() {
                        if (r.ok) {
                            Entitlements.setUnlocked(activity, youtube);
                            Entitlements.markTxUsed(activity, txid, youtube ? "youtube" : "web");
                            String name = youtube ? "YouTube 廣告封鎖" : "網站廣告封鎖";
                            new AlertDialog.Builder(activity)
                                    .setTitle("驗證成功")
                                    .setMessage(name + " 已解鎖。")
                                    .setPositiveButton("好", null)
                                    .show();
                            if (onChanged != null) onChanged.run();
                        } else {
                            new AlertDialog.Builder(activity)
                                    .setTitle("驗證失敗")
                                    .setMessage(r.message)
                                    .setPositiveButton("關閉", null)
                                    .show();
                        }
                    }
                });
            }
        }).start();
    }
}
