package com.dsh.adblock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * 用公開的 Tronscan API 驗證 TRC20 USDT 轉帳：
 * 交易已確認、成功、轉入指定地址、金額足夠。
 */
public class UsdtVerifier {

    /** 收款錢包（TRC20）。 */
    public static final String RECEIVE_ADDRESS = "TDuML2o2rBnf7HLiZiG83jLj8yWKUkLSsc";
    /** Tether USD (TRC20) 合約。 */
    public static final String USDT_CONTRACT = "TR7NHqjeKQxGTCi8q8ZY4pL8otSzgjLj6t";
    /** 價格（USDT 最小單位 10^-6）。 */
    public static final long PRICE_YOUTUBE_MICRO = 2500000L;
    public static final long PRICE_WEB_MICRO = 1500000L;
    public static final String PRICE_YOUTUBE_TEXT = "2.5";
    public static final String PRICE_WEB_TEXT = "1.5";

    private static final String API = "https://apilist.tronscanapi.com/api/transaction-info?hash=";

    public static class Result {
        public boolean ok;
        public String message;
        public long amountMicro;

        static Result fail(String msg) {
            Result r = new Result();
            r.ok = false;
            r.message = msg;
            return r;
        }

        static Result success(long micro) {
            Result r = new Result();
            r.ok = true;
            r.amountMicro = micro;
            return r;
        }
    }

    public static Result verify(String txid, long minMicro) {
        if (txid == null || !txid.matches("[0-9a-fA-F]{64}")) {
            return Result.fail("TXID 格式不正確（應為 64 位英數）。");
        }
        try {
            String body = httpGet(API + URLEncoder.encode(txid, "UTF-8"));
            JSONObject o = new JSONObject(body);

            if (!o.optBoolean("confirmed", false)) {
                return Result.fail("交易尚未確認上鏈，請等 1 分鐘後再按驗證。");
            }
            if (!"SUCCESS".equals(o.optString("contractRet"))) {
                return Result.fail("這筆交易沒有成功（" + o.optString("contractRet") + "）。");
            }
            JSONArray arr = o.optJSONArray("trc20TransferInfo");
            if (arr == null || arr.length() == 0) {
                return Result.fail("查不到這筆交易的 TRC20 轉帳紀錄。");
            }

            boolean foundUsdt = false;
            long received = 0;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject t = arr.optJSONObject(i);
                if (t == null) continue;
                if (!"Transfer".equals(t.optString("type"))) continue;
                if (!USDT_CONTRACT.equals(t.optString("contract_address"))) continue;
                if (!RECEIVE_ADDRESS.equals(t.optString("to_address"))) continue;
                foundUsdt = true;
                long amt;
                try {
                    amt = Long.parseLong(t.optString("amount_str", "0"));
                } catch (Throwable e) {
                    amt = 0;
                }
                if (amt > received) received = amt;
            }
            if (!foundUsdt) {
                return Result.fail("這筆交易不是轉 USDT 到收款地址（只接受 TRC20 USDT）。");
            }
            if (received < minMicro) {
                String got = String.valueOf(received / 1000000.0);
                return Result.fail("金額不足：收到 " + got + " USDT。");
            }
            return Result.success(received);
        } catch (IOException e) {
            return Result.fail("無法連線驗證（" + e.getMessage() + "），請檢查網路後再試。");
        } catch (Throwable e) {
            return Result.fail("驗證失敗：" + e.getMessage());
        }
    }

    private static String httpGet(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", "AdBlock/1.4");
        c.setRequestProperty("Accept", "application/json");
        int code = c.getResponseCode();
        InputStream in = (code >= 200 && code < 300) ? c.getInputStream() : c.getErrorStream();
        if (in == null) throw new IOException("HTTP " + code);
        BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        c.disconnect();
        if (code != 200) throw new IOException("HTTP " + code);
        return sb.toString();
    }
}
