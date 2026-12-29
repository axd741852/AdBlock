package com.dsh.adblock;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** 廣告封鎖：切換本機 VPN 式 DNS 過濾、查看攔截紀錄、自訂封鎖/允許網域。 */
public class MainActivity extends Activity {

    private static final int REQ_VPN = 1001;
    private static final String[] DNS_NAMES = {
            "1.1.1.1（Cloudflare）", "8.8.8.8（Google）",
            "223.5.5.5（阿里）", "119.29.29.29（騰訊）"
    };
    private static final String[] DNS_IPS = {"1.1.1.1", "8.8.8.8", "223.5.5.5", "119.29.29.29"};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private Button toggleBtn;
    private TextView stateText, blockedText, totalText, dnsText, emptyText, planText;
    private ListView list;
    private final List<String> recent = new ArrayList<>();
    private RecentAdapter adapter;
    private boolean polling = false;

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            refresh();
            if (polling) ui.postDelayed(this, 800);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Blocklist.init(this);
        Entitlements.init(this);
        buildUi();
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        polling = true;
        ui.post(poll);
    }

    @Override
    protected void onPause() {
        polling = false;
        ui.removeCallbacks(poll);
        super.onPause();
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable roundBg(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private GradientDrawable cardBg() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFFFFFFFF);
        g.setCornerRadius(dp(12));
        g.setStroke(dp(1), 0xFFE2E8F0);
        return g;
    }

    private Button makeButton(String text, boolean secondary) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setTextColor(Color.WHITE);
        b.setBackground(roundBg(secondary ? 0xFF587A9E : 0xFF2B5C8A, 10));
        b.setPadding(dp(8), dp(10), dp(8), dp(10));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setElevation(0);
        b.setStateListAnimator(null);
        return b;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFFF2F5F9);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackgroundColor(0xFF143A5A);
        header.setPadding(dp(18), dp(20), dp(18), dp(18));

        TextView title = new TextView(this);
        title.setText("廣告封鎖");
        title.setTextSize(22);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(Color.WHITE);
        header.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("本機 DNS 過濾 · 免 Root · 只擋廣告網域");
        subtitle.setTextSize(12);
        subtitle.setTextColor(0xFFC9D6E8);
        subtitle.setPadding(0, dp(6), 0, 0);
        header.addView(subtitle);
        root.addView(header);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(cardBg());
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.setMargins(dp(14), dp(14), dp(14), 0);
        root.addView(card, cLp);

        stateText = new TextView(this);
        stateText.setText("防護未啟動");
        stateText.setTextSize(18);
        stateText.setTypeface(null, Typeface.BOLD);
        stateText.setTextColor(0xFF4A5568);
        card.addView(stateText);

        blockedText = new TextView(this);
        blockedText.setText("已攔截 0 次廣告查詢");
        blockedText.setTextSize(13);
        blockedText.setTextColor(0xFF2D3748);
        blockedText.setPadding(0, dp(8), 0, 0);
        card.addView(blockedText);

        totalText = new TextView(this);
        totalText.setText("總查詢 0 次");
        totalText.setTextSize(12);
        totalText.setTextColor(0xFF718096);
        totalText.setPadding(0, dp(2), 0, 0);
        card.addView(totalText);

        toggleBtn = new Button(this);
        toggleBtn.setText("啟動防護");
        toggleBtn.setAllCaps(false);
        toggleBtn.setTextSize(16);
        toggleBtn.setTextColor(Color.WHITE);
        toggleBtn.setBackground(roundBg(0xFF2F855A, 12));
        toggleBtn.setPadding(dp(10), dp(14), dp(10), dp(14));
        toggleBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (AdBlockService.running) stopProtection();
                else startProtection();
            }
        });
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.setMargins(dp(14), dp(10), dp(14), 0);
        root.addView(toggleBtn, tLp);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setPadding(dp(14), dp(10), dp(14), 0);

        Button addBlock = makeButton("新增封鎖", true);
        addBlock.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                askDomain(true);
            }
        });
        btns.addView(addBlock, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button addAllow = makeButton("新增允許", true);
        addAllow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                askDomain(false);
            }
        });
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp2.setMargins(dp(8), 0, 0, 0);
        btns.addView(addAllow, lp2);

        Button setDns = makeButton("設定 DNS", true);
        setDns.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                chooseDns();
            }
        });
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp3.setMargins(dp(8), 0, 0, 0);
        btns.addView(setDns, lp3);
        root.addView(btns);

        LinearLayout planCard = new LinearLayout(this);
        planCard.setOrientation(LinearLayout.VERTICAL);
        planCard.setBackground(cardBg());
        planCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams pcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pcLp.setMargins(dp(14), dp(12), dp(14), 0);
        root.addView(planCard, pcLp);

        TextView planTitle = new TextView(this);
        planTitle.setText("方案與解鎖");
        planTitle.setTextSize(14);
        planTitle.setTypeface(null, Typeface.BOLD);
        planTitle.setTextColor(0xFF1A202C);
        planCard.addView(planTitle);

        planText = new TextView(this);
        planText.setTextSize(12);
        planText.setTextColor(0xFF4A5568);
        planText.setPadding(0, dp(6), 0, 0);
        planText.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                Entitlements.resetTrial(MainActivity.this);
                refresh();
                toast("已重設 20 天試用期（測試功能）");
                return true;
            }
        });
        planCard.addView(planText);

        Button unlockBtn = makeButton("解鎖方案（YouTube 2.5 USDT／網站 1.5 USDT）", true);
        unlockBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Paywall.show(MainActivity.this, new Runnable() {
                    @Override public void run() {
                        refresh();
                    }
                });
            }
        });
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        uLp.setMargins(0, dp(8), 0, 0);
        planCard.addView(unlockBtn, uLp);
        if (BuildConfig.FULL_UNLOCKED) unlockBtn.setVisibility(View.GONE);

        Button browserBtn = makeButton("開啟內建瀏覽器（擋 YouTube 網頁廣告）", false);
        browserBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, BrowserActivity.class));
            }
        });
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.setMargins(dp(14), dp(10), dp(14), 0);
        root.addView(browserBtn, bLp);

        dnsText = new TextView(this);
        dnsText.setText("上游 DNS：1.1.1.1");
        dnsText.setTextSize(11);
        dnsText.setTextColor(0xFF718096);
        dnsText.setPadding(dp(18), dp(8), dp(14), 0);
        root.addView(dnsText);

        TextView note = new TextView(this);
        note.setText("只攔截 DNS 查詢：擋得到橫幅、插屏、影片廣告；同網域廣告（如 YouTube App）擋不到，看廣告拿獎勵可能失敗。記得關掉系統「私人 DNS」。");
        note.setTextSize(11);
        note.setTextColor(0xFF8A94A6);
        note.setPadding(dp(18), dp(6), dp(14), dp(6));
        root.addView(note);

        emptyText = new TextView(this);
        emptyText.setText("最近攔截的網域會顯示在這裡（點擊可設為允許）。");
        emptyText.setTextSize(12);
        emptyText.setTextColor(0xFF718096);
        emptyText.setPadding(dp(18), dp(4), dp(14), dp(4));
        root.addView(emptyText);

        list = new ListView(this);
        list.setId(R.id.list);
        list.setPadding(dp(14), dp(2), dp(14), dp(16));
        list.setClipToPadding(false);
        list.setDivider(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(dp(8));
        list.setSelector(android.R.color.transparent);
        list.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        adapter = new RecentAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < recent.size()) allowDialog(recent.get(position));
            }
        });
        root.addView(list);

        setContentView(root);
    }

    private void startProtection() {
        Intent prep;
        try {
            prep = VpnService.prepare(this);
        } catch (Throwable t) {
            prep = null;
        }
        if (prep != null) {
            try {
                startActivityForResult(prep, REQ_VPN);
            } catch (Throwable t) {
                toast("無法啟動 VPN 功能");
            }
        } else {
            launchService();
        }
    }

    private void launchService() {
        try {
            Intent i = new Intent(this, AdBlockService.class).setAction(AdBlockService.ACTION_START);
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
        } catch (Throwable t) {
            toast("無法啟動防護服務");
        }
    }

    private void stopProtection() {
        try {
            startService(new Intent(this, AdBlockService.class).setAction(AdBlockService.ACTION_STOP));
        } catch (Throwable t) {
            toast("無法停止防護服務");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VPN && resultCode == RESULT_OK) {
            launchService();
        }
    }

    private void refresh() {
        boolean running = AdBlockService.running;
        stateText.setText(running ? "防護中 · 已開啟本機 VPN" : "防護未啟動");
        stateText.setTextColor(running ? 0xFF2F855A : 0xFF4A5568);
        blockedText.setText("已攔截 " + AdBlockService.blockedCount + " 次廣告查詢");
        totalText.setText("總查詢 " + AdBlockService.totalQueries + " 次");
        toggleBtn.setText(running ? "停止防護" : "啟動防護");
        toggleBtn.setBackground(roundBg(running ? 0xFFC53030 : 0xFF2F855A, 12));

        String up = getSharedPreferences("adblock_prefs", MODE_PRIVATE).getString("upstream", "1.1.1.1");
        dnsText.setText("上游 DNS：" + up);

        if (planText != null) {
            if (BuildConfig.FULL_UNLOCKED) {
                planText.setText("全解鎖版本：網站廣告封鎖與 YouTube 廣告封鎖已全部開啟。");
            } else {
                planText.setText("網站廣告封鎖：" + Paywall.webStatus(this)
                        + "\nYouTube 廣告封鎖：" + Paywall.youtubeStatus(this)
                        + "\n（長按可重設試用期，測試用）");
            }
        }

        List<String> now = AdBlockService.getRecent();
        if (now.size() != recent.size() || (recent.isEmpty() != now.isEmpty())) {
            recent.clear();
            recent.addAll(now);
            adapter.notifyDataSetChanged();
        }
        emptyText.setVisibility(recent.isEmpty() ? View.VISIBLE : View.GONE);
        list.setVisibility(recent.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void askDomain(final boolean block) {
        final EditText input = new EditText(this);
        input.setHint("例如 doubleclick.net");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setSingleLine(true);
        int pad = dp(16);
        input.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(this)
                .setTitle(block ? "新增封鎖網域" : "新增允許網域")
                .setMessage(block ? "這個網域及其子網域會被封鎖。" : "這個網域及其子網域會被放行（優先於封鎖清單）。")
                .setView(input)
                .setPositiveButton("加入", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        String host = input.getText() == null ? "" : input.getText().toString();
                        if (host.trim().isEmpty()) return;
                        if (block) Blocklist.addBlocked(MainActivity.this, host);
                        else Blocklist.addAllowed(MainActivity.this, host);
                        toast("已加入 " + Blocklist.normalize(host));
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void allowDialog(final String domain) {
        new AlertDialog.Builder(this)
                .setTitle(domain)
                .setMessage("這個網域目前被封鎖。要把它設為允許（例如某個 App 因此無法使用）嗎？")
                .setPositiveButton("設為允許", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        Blocklist.addAllowed(MainActivity.this, domain);
                        toast("已允許 " + domain);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void chooseDns() {
        final SharedPreferences prefs = getSharedPreferences("adblock_prefs", MODE_PRIVATE);
        String cur = prefs.getString("upstream", "1.1.1.1");
        int checked = 0;
        for (int i = 0; i < DNS_IPS.length; i++) {
            if (DNS_IPS[i].equals(cur)) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("上游 DNS 伺服器")
                .setSingleChoiceItems(DNS_NAMES, checked, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which) {
                        prefs.edit().putString("upstream", DNS_IPS[which]).apply();
                        d.dismiss();
                        if (AdBlockService.running) {
                            stopProtection();
                            ui.postDelayed(new Runnable() {
                                @Override public void run() {
                                    launchService();
                                }
                            }, 800);
                        }
                        toast("已設定 " + DNS_IPS[which]);
                    }
                })
                .show();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private class RecentAdapter extends BaseAdapter {
        @Override public int getCount() { return recent.size(); }
        @Override public Object getItem(int position) { return recent.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout card = new LinearLayout(MainActivity.this);
            card.setBackground(cardBg());
            card.setPadding(dp(14), dp(10), dp(14), dp(10));
            TextView tv = new TextView(MainActivity.this);
            tv.setText(recent.get(position));
            tv.setTextSize(13);
            tv.setTextColor(0xFF2D3748);
            card.addView(tv);
            return card;
        }
    }
}
