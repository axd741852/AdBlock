package com.dsh.adblock;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.HashMap;

/**
 * 內建瀏覽器：在網頁層級注入阻擋腳本，專門處理 YouTube 網頁版廣告
 * （DNS 封鎖擋不到的廣告，靠請求攔截 + JS 注入 + 播放器跳過處理）。
 */
public class BrowserActivity extends Activity {

    private static final String MOBILE_URL = "https://m.youtube.com/";
    private static final String DESKTOP_URL = "https://www.youtube.com/";
    private static final String ZOOM_JS =
            "(function(){if(window.__dshZoomFix)return;window.__dshZoomFix=true;"
            + "function fix(){try{var m=document.querySelector('meta[name=\"viewport\"]');"
            + "if(m){var c=m.getAttribute('content')||'';"
            + "if(c.indexOf('user-scalable=yes')<0){m.setAttribute('content','width=device-width, initial-scale=1, maximum-scale=5, user-scalable=yes');}}}catch(e){}}"
            + "fix();var n=0;var t=setInterval(function(){fix();if(++n>30)clearInterval(t);},300);})();";

    private static final String DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private WebView web;
    private TextView urlView;
    private TextView modeView;
    private TextView planView;
    private String genericJs = "";
    private String youtubeJs = "";
    private boolean desktop = false;

    private FrameLayout fullscreenContainer;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private int savedSystemUi = 0;
    private boolean fullscreen = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Blocklist.init(this);
        Entitlements.init(this);
        genericJs = loadScript("generic_adblock.js");
        youtubeJs = loadScript("youtube_adblock.js");
        new Thread(new Runnable() {
            @Override public void run() {
                AdHosts.load(getApplicationContext());
            }
        }, "adhosts-load").start();
        buildUi();
        configureWebView();
        web.loadUrl(MOBILE_URL);
    }

    private String loadScript(String name) {
        InputStream in = null;
        try {
            in = getAssets().open(name);
            byte[] buf = new byte[64 * 1024];
            StringBuilder sb = new StringBuilder();
            int n;
            while ((n = in.read(buf)) > 0) sb.append(new String(buf, 0, n, "UTF-8"));
            return sb.toString();
        } catch (Throwable t) {
            return "";
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFF143A5A);
        bar.setPadding(dp(8), dp(8), dp(8), dp(8));

        TextView back = barButton("◀");
        back.setContentDescription("返回");
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (web != null && web.canGoBack()) web.goBack();
                else finish();
            }
        });
        bar.addView(back);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setPadding(dp(8), 0, dp(8), 0);
        bar.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText("廣告瀏覽器");
        title.setTextColor(Color.WHITE);
        title.setTextSize(14);
        title.setTypeface(null, Typeface.BOLD);
        titleCol.addView(title);

        urlView = new TextView(this);
        urlView.setText("m.youtube.com");
        urlView.setTextColor(0xFFC9D6E8);
        urlView.setTextSize(10);
        urlView.setSingleLine(true);
        urlView.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        titleCol.addView(urlView);

        modeView = barButton("桌面版");
        modeView.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                desktop = !desktop;
                modeView.setText(desktop ? "手機版" : "桌面版");
                if (desktop) web.getSettings().setUserAgentString(DESKTOP_UA);
                else web.getSettings().setUserAgentString(null);
                web.loadUrl(desktop ? DESKTOP_URL : MOBILE_URL);
            }
        });
        bar.addView(modeView);

        TextView reload = barButton("⟳");
        reload.setContentDescription("重新整理");
        reload.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (web != null) web.reload();
            }
        });
        bar.addView(reload);

        root.addView(bar);

        planView = new TextView(this);
        planView.setTextSize(11);
        planView.setTextColor(0xFF4A5568);
        planView.setBackgroundColor(0xFFEEF2F7);
        planView.setPadding(dp(12), dp(6), dp(12), dp(6));
        planView.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (BuildConfig.FULL_UNLOCKED) return;
                Paywall.show(BrowserActivity.this, new Runnable() {
                    @Override public void run() {
                        refreshPlan();
                        if (web != null) web.reload();
                    }
                });
            }
        });
        root.addView(planView);
        refreshPlan();

        web = new WebView(this);
        web.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(web);

        FrameLayout wrapper = new FrameLayout(this);
        wrapper.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        wrapper.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        fullscreenContainer = new FrameLayout(this);
        fullscreenContainer.setBackgroundColor(Color.BLACK);
        fullscreenContainer.setVisibility(View.GONE);
        wrapper.addView(fullscreenContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(wrapper);
    }

    private TextView barButton(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(13);
        tv.setPadding(dp(10), dp(6), dp(10), dp(6));
        tv.setGravity(Gravity.CENTER);
        return tv;
    }

    private WebResourceResponse blockedResponse() {
        return new WebResourceResponse("text/plain", "utf-8", 204, "No Content",
                new HashMap<String, String>(),
                new ByteArrayInputStream(new byte[0]));
    }

    private void configureWebView() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                try {
                    boolean webActive = Entitlements.isWebActive(BrowserActivity.this);
                    boolean youtubeActive = Entitlements.isYoutubeUnlocked(BrowserActivity.this);
                    if (AdRules.shouldBlock(request.getUrl().toString(), webActive, youtubeActive)) {
                        return blockedResponse();
                    }
                } catch (Throwable ignored) {
                }
                return null;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                updateUrl(url);
                runScript(view);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                updateUrl(url);
                runScript(view);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                return !(url.startsWith("http://") || url.startsWith("https://"));
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onReceivedTitle(WebView view, String title) {
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (fullscreenContainer == null) {
                    try { callback.onCustomViewHidden(); } catch (Throwable ignored) {}
                    return;
                }
                if (customView != null) {
                    try { callback.onCustomViewHidden(); } catch (Throwable ignored) {}
                    return;
                }
                customView = view;
                customViewCallback = callback;
                try {
                    savedSystemUi = getWindow().getDecorView().getSystemUiVisibility();
                } catch (Throwable ignored) {
                }
                fullscreenContainer.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                fullscreenContainer.setVisibility(View.VISIBLE);
                enterFullscreenUi();
                fullscreen = true;
            }

            @Override
            public void onHideCustomView() {
                exitFullscreen();
            }
        });

        web.setDownloadListener(new android.webkit.DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                        String mimetype, long contentLength) {
                Toast.makeText(BrowserActivity.this, "瀏覽器不支援下載", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void runScript(WebView view) {
        StringBuilder sb = new StringBuilder();
        sb.append(ZOOM_JS);
        if (Entitlements.isWebActive(this)) sb.append(genericJs);
        if (Entitlements.isYoutubeUnlocked(this)) sb.append("\n").append(youtubeJs);
        if (sb.length() == 0) return;
        try {
            view.evaluateJavascript(sb.toString(), null);
        } catch (Throwable ignored) {
        }
    }

    private void refreshPlan() {
        if (planView == null) return;
        if (BuildConfig.FULL_UNLOCKED) {
            planView.setText("全解鎖版本：網站封鎖與 YouTube 已全部開啟");
            planView.setTextColor(0xFF2F855A);
            return;
        }
        String web = Entitlements.isWebUnlocked(this) ? "網站封鎖：已解鎖"
                : (Entitlements.isTrialActive(this)
                ? "網站封鎖：試用剩 " + Entitlements.trialDaysLeft(this) + " 天"
                : "網站封鎖：試用已結束");
        String yt = Entitlements.isYoutubeUnlocked(this) ? "YouTube：已解鎖" : "YouTube：未解鎖";
        planView.setText(web + "　｜　" + yt + "　（點此解鎖）");
        boolean allGood = Entitlements.isWebUnlocked(this) && Entitlements.isYoutubeUnlocked(this);
        planView.setTextColor(allGood ? 0xFF2F855A : 0xFF8A5A00);
    }

    private void updateUrl(String url) {
        try {
            String show = url;
            if (show != null && show.length() > 60) show = show.substring(0, 60) + "…";
            urlView.setText(show);
        } catch (Throwable ignored) {
        }
    }

    private void enterFullscreenUi() {
        try {
            int flags = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            getWindow().getDecorView().setSystemUiVisibility(flags);
        } catch (Throwable ignored) {
        }
        try {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR);
        } catch (Throwable ignored) {
        }
    }

    private void exitFullscreen() {
        if (customView == null) return;
        try {
            fullscreenContainer.removeView(customView);
        } catch (Throwable ignored) {
        }
        customView = null;
        try {
            fullscreenContainer.setVisibility(View.GONE);
        } catch (Throwable ignored) {
        }
        try {
            getWindow().getDecorView().setSystemUiVisibility(savedSystemUi);
        } catch (Throwable ignored) {
        }
        try {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        } catch (Throwable ignored) {
        }
        WebChromeClient.CustomViewCallback cb = customViewCallback;
        customViewCallback = null;
        if (cb != null) {
            try { cb.onCustomViewHidden(); } catch (Throwable ignored) {}
        }
        fullscreen = false;
    }

    @Override
    public void onBackPressed() {
        if (fullscreen) {
            exitFullscreen();
            return;
        }
        if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        try {
            if (fullscreen) exitFullscreen();
        } catch (Throwable ignored) {
        }
        try {
            if (web != null) {
                web.loadUrl("about:blank");
                web.destroy();
                web = null;
            }
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }
}
