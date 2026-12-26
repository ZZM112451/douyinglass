package com.cry.earbudtracker;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Eario-inspired dark UI: aurora glow background, dotted daily ring,
 * huge light numerals, glass cards, segmented 周/月/年/总计 trend chart.
 */
public class MainActivity extends Activity {
    private static final int MUTED = Color.argb(170, 220, 224, 240);
    private static final int FAINT = Color.argb(115, 220, 224, 240);
    private static final int PURPLE = Color.rgb(168, 130, 255);
    private static final int CYAN = Color.rgb(64, 224, 208);

    private RingView ring;
    private TextView heroDuration;
    private TextView heroStatus;
    private TextView todayCount;
    private TextView todayLongest;
    private TextView trendTotal;
    private ChartView chart;
    private TextView statDuration, statCount, statAvg, statLongest;
    private LinearLayout deviceContainer;
    private LinearLayout recentContainer;
    private TextView hideRowLabel;
    private TextView pauseRowLabel;
    private TextView restRowLabel;
    private AuroraView aurora;
    private TextView streakPill;
    private TextView goalPill;
    private HourChartView hourChart;
    private TextView insightMain;
    private TextView insightSub;
    private LinearLayout badgeContainer;
    private List<ScrollView> pageViews = new ArrayList<>();
    private int currentPage = 0;
    private EqualizerView equalizer;
    private TextView healthScore;
    private TextView healthAdvice;
    private View[] healthBar;
    private TextView weekGoalText;
    private View[] weekBar;
    private LinearLayout recentFilterContainer;
    private String recentFilter = null;
    private String filterSignature = "";
    private TextView activeText;
    private TextView activeSub;
    private View[] activeBar;
    private TextView restThresholdLabel;
    private TextView lateNightLabel;
    private TextView highVolLabel;
    private TextView autoReportLabel;
    private LinearLayout timeFilterContainer;
    private int timeFilter = 0; // 0全部 1本周 2本月
    private String timeFilterSignature = "";
    private TextView peakLabel;
    private HeatmapView heatmap;
    private final List<Button> segmentButtons = new ArrayList<>();
    private final List<Button> tabButtons = new ArrayList<>();
    private ScrollView scrollView;
    private View trendAnchor;
    private View deviceAnchor;
    private View actionsAnchor;
    private int period = 0; // 0周 1月 2年 3总计

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresher = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 2000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Edge-to-edge: aurora background flows behind the status/navigation
        // bars so the page and system bars look like one surface.
        getWindow().addFlags(android.view.WindowManager.LayoutParams
                .FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        getWindow().clearFlags(android.view.WindowManager.LayoutParams
                .FLAG_TRANSLUCENT_STATUS);
        getWindow().clearFlags(android.view.WindowManager.LayoutParams
                .FLAG_TRANSLUCENT_NAVIGATION);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        buildUi();
        applyExcludeFromRecents(isHideRecents());
        requestNeededPermissions();
        if (!Store.isUserPaused(this)) startMonitoring();
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!Store.isUserPaused(this)) startMonitoring();
        handler.post(refresher);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresher);
    }

    private void startMonitoring() {
        Store.setMonitoring(this, true);
        try {
            Intent i = new Intent(this, MonitorService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
        } catch (Exception ignored) {
        }
    }

    // ---------- formatting ----------

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** Eario-style: 546h 10min / 19min / 45s */
    private String pollStatusNote() {
        try {
            long last = getSharedPreferences("earbud_data", MODE_PRIVATE)
                    .getLong("last_poll_at", 0);
            if (last == 0) return "\n采样服务尚未运行，打开本页后开始采样。";
            long agoMin = (System.currentTimeMillis() - last) / 60000;
            if (agoMin >= 2) {
                return "\n⚠ 采样已中断约 " + agoMin + " 分钟（多半被系统杀后台），"
                        + "这段时间出声不会计入。请把 Echotime 电池设为「不限制」"
                        + "并允许自启动/后台活动。";
            }
            String route = getSharedPreferences("earbud_data", MODE_PRIVATE)
                    .getString("last_playback_route", "");
            boolean playing = getSharedPreferences("earbud_data", MODE_PRIVATE)
                    .getBoolean("last_music_active", false);
            if (playing && route.length() > 0) {
                return "\n采样运行中 · 当前声音输出到：" + route
                        + (route.startsWith("手机扬声器")
                            ? "（声音没进耳机！检查蓝牙设备里的「媒体音频」是否打开）" : "");
            }
            if (playing) return "\n采样运行中 · 检测到正在播放。";
            return "\n采样运行中 · 当前未检测到播放。";
        } catch (Exception e) {
            return "";
        }
    }

    private String fmtHM(long ms) {
        long totalMin = ms / 60000;
        if (totalMin >= 60) return (totalMin / 60) + "h " + (totalMin % 60) + "min";
        if (totalMin >= 1) return totalMin + "min";
        return (ms / 1000) + "s";
    }

    private CharSequence bigDuration(long ms) {
        String s = fmtHM(ms);
        SpannableString sp = new SpannableString(s);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == 'h' || ch == 'm' || ch == 'i' || ch == 'n' || ch == 's') {
                sp.setSpan(new RelativeSizeSpan(0.42f), i, i + 1,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return sp;
    }

    // ---------- UI building ----------

    private GlassDrawable glass(int radiusDp) {
        return new GlassDrawable(this, radiusDp, 50);
    }

    private TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private TextView pill(String label) {
        TextView t = text(label, 12, Color.WHITE, false);
        t.setGravity(Gravity.CENTER);
        t.setBackground(new GlassDrawable(this, 999, 65));
        t.setPadding(dp(13), dp(7), dp(13), dp(7));
        return t;
    }

    private LinearLayout sectionTitle(String eyebrow, String title) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(2), dp(28), 0, dp(2));
        TextView eye = text(eyebrow, 11, Color.argb(165, 196, 182, 255), true);
        eye.setLetterSpacing(0.32f);
        wrap.addView(eye);
        TextView t = text(title, 20, Color.WHITE, true);
        t.setPadding(0, dp(3), 0, 0);
        wrap.addView(t);
        return wrap;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(glass(24));
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        c.setLayoutParams(lp);
        return c;
    }

    private LinearLayout pageRoot(FrameLayout frame, List<ScrollView> pages) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int statusBarH = 0;
        int resId = getResources().getIdentifier(
                "status_bar_height", "dimen", "android");
        if (resId > 0) statusBarH = getResources().getDimensionPixelSize(resId);
        root.setPadding(dp(20), statusBarH + dp(14), dp(20), dp(124));
        scroll.addView(root);
        frame.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        pages.add(scroll);
        return root;
    }

    private void pageHeader(LinearLayout root, String eyebrow, String title, String sub) {
        TextView eye = text(eyebrow, 11, Color.argb(165, 196, 182, 255), true);
        eye.setLetterSpacing(0.32f);
        root.addView(eye);
        TextView t = text(title, 30, Color.WHITE, true);
        t.setPadding(0, dp(4), 0, 0);
        root.addView(t);
        if (sub != null) {
            TextView s = text(sub, 13, MUTED, false);
            s.setPadding(0, dp(5), 0, dp(6));
            root.addView(s);
        }
    }

    private View[] progressBar(LinearLayout parent, int colorA, int colorB) {
        LinearLayout bg = new LinearLayout(this);
        bg.setOrientation(LinearLayout.HORIZONTAL);
        bg.setBackground(new GlassDrawable(this, 999, 35));
        bg.setPadding(dp(3), dp(3), dp(3), dp(3));
        View fill = new View(this);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{colorA, colorB});
        g.setCornerRadius(dp(999));
        fill.setBackground(g);
        View spacer = new View(this);
        bg.addView(fill, new LinearLayout.LayoutParams(0, dp(9), 0.01f));
        bg.addView(spacer, new LinearLayout.LayoutParams(0, dp(9), 0.99f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        parent.addView(bg, lp);
        return new View[]{fill, spacer};
    }

    private void setBar(View[] bar, float frac) {
        float f = Math.max(0.01f, Math.min(1f, frac));
        bar[0].setLayoutParams(new LinearLayout.LayoutParams(0, dp(9), f));
        bar[1].setLayoutParams(new LinearLayout.LayoutParams(0, dp(9), 1f - f));
    }

    private void buildUi() {
        FrameLayout frame = new FrameLayout(this);
        aurora = new AuroraView(this);
        aurora.setPalette(getSharedPreferences("earbud_data", MODE_PRIVATE)
                .getInt("theme_palette", 0));
        frame.addView(aurora, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        List<ScrollView> pages = new ArrayList<>();
        pageViews = pages;
        LinearLayout today = pageRoot(frame, pages);
        LinearLayout trend = pageRoot(frame, pages);
        LinearLayout devices = pageRoot(frame, pages);
        LinearLayout more = pageRoot(frame, pages);

        // ===== Page: 今日 =====
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = text("◉ Echotime", 17, Color.WHITE, true);
        logo.setLetterSpacing(0.08f);
        header.addView(logo, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        String date = new SimpleDateFormat("M月d日 EEEE", Locale.CHINA)
                .format(new java.util.Date());
        TextView datePill = text(date, 12, Color.WHITE, false);
        datePill.setBackground(new GlassDrawable(this, 999, 60));
        datePill.setPadding(dp(14), dp(8), dp(14), dp(8));
        header.addView(datePill);
        TextView themeBtn = new TextView(this);
        themeBtn.setText("◐");
        themeBtn.setTextSize(16);
        themeBtn.setTextColor(Color.WHITE);
        themeBtn.setGravity(Gravity.CENTER);
        themeBtn.setBackground(new GlassDrawable(this, 999, 70));
        LinearLayout.LayoutParams themeLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        themeLp.leftMargin = dp(8);
        themeBtn.setLayoutParams(themeLp);
        themeBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { cycleTheme(); }
        });
        header.addView(themeBtn);
        today.addView(header);

        FrameLayout hero = new FrameLayout(this);
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(308));
        heroLp.topMargin = dp(10);
        hero.setLayoutParams(heroLp);
        ring = new RingView(this);
        FrameLayout.LayoutParams ringLp = new FrameLayout.LayoutParams(dp(292), dp(292));
        ringLp.gravity = Gravity.CENTER;
        hero.addView(ring, ringLp);

        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout.LayoutParams centerLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        centerLp.gravity = Gravity.CENTER;
        center.setLayoutParams(centerLp);
        TextView heroLabel = text("今日聆听", 14, MUTED, false);
        heroLabel.setGravity(Gravity.CENTER);
        heroLabel.setLetterSpacing(0.3f);
        center.addView(heroLabel);
        heroDuration = new TextView(this);
        heroDuration.setTextSize(54);
        heroDuration.setTextColor(Color.WHITE);
        heroDuration.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        heroDuration.setGravity(Gravity.CENTER);
        center.addView(heroDuration);
        heroStatus = text("等待耳机连接…", 13, CYAN, false);
        heroStatus.setGravity(Gravity.CENTER);
        heroStatus.setBackground(new GlassDrawable(this, 999, 70));
        heroStatus.setPadding(dp(16), dp(8), dp(16), dp(8));
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = dp(6);
        statusLp.gravity = Gravity.CENTER_HORIZONTAL;
        heroStatus.setLayoutParams(statusLp);
        center.addView(heroStatus);
        LinearLayout pillRow = new LinearLayout(this);
        pillRow.setOrientation(LinearLayout.HORIZONTAL);
        pillRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams pillRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pillRowLp.topMargin = dp(10);
        pillRow.setLayoutParams(pillRowLp);
        streakPill = pill("连续 0 天");
        pillRow.addView(streakPill);
        goalPill = pill("目标 4h");
        LinearLayout.LayoutParams goalLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        goalLp.leftMargin = dp(8);
        goalPill.setLayoutParams(goalLp);
        goalPill.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { cycleGoal(); }
        });
        pillRow.addView(goalPill);
        center.addView(pillRow);
        hero.addView(center);
        today.addView(hero);

        equalizer = new EqualizerView(this);
        LinearLayout.LayoutParams eqLp = new LinearLayout.LayoutParams(dp(190), dp(34));
        eqLp.gravity = Gravity.CENTER_HORIZONTAL;
        equalizer.setLayoutParams(eqLp);
        today.addView(equalizer);

        LinearLayout miniRow = new LinearLayout(this);
        miniRow.setOrientation(LinearLayout.HORIZONTAL);
        todayCount = miniStat(miniRow, "使用次数", true);
        todayLongest = miniStat(miniRow, "最长一次", false);
        today.addView(miniRow);

        LinearLayout insightCard = card();
        TextView insightEye = text("INSIGHT · 今日洞察", 11, Color.argb(165, 196, 182, 255), true);
        insightEye.setLetterSpacing(0.28f);
        insightCard.addView(insightEye);
        insightMain = text("", 17, Color.WHITE, true);
        insightMain.setPadding(0, dp(8), 0, 0);
        insightMain.setLineSpacing(0, 1.3f);
        insightCard.addView(insightMain);
        insightSub = text("", 13, MUTED, false);
        insightSub.setPadding(0, dp(5), 0, 0);
        insightSub.setLineSpacing(0, 1.35f);
        insightCard.addView(insightSub);
        today.addView(insightCard);

        LinearLayout healthCard = card();
        LinearLayout healthHead = new LinearLayout(this);
        healthHead.setOrientation(LinearLayout.HORIZONTAL);
        healthHead.setGravity(Gravity.BOTTOM);
        TextView healthTitle = text("听力健康分", 15, MUTED, false);
        healthHead.addView(healthTitle, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        healthScore = new TextView(this);
        healthScore.setTextSize(34);
        healthScore.setTextColor(Color.WHITE);
        healthScore.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        healthHead.addView(healthScore);
        healthCard.addView(healthHead);
        healthBar = progressBar(healthCard, Color.rgb(64, 224, 160), Color.rgb(64, 200, 220));
        healthAdvice = text("", 13, MUTED, false);
        healthAdvice.setPadding(0, dp(10), 0, 0);
        healthAdvice.setLineSpacing(0, 1.35f);
        healthCard.addView(healthAdvice);
        today.addView(healthCard);

        LinearLayout activeCard = card();
        LinearLayout activeHead = new LinearLayout(this);
        activeHead.setOrientation(LinearLayout.HORIZONTAL);
        activeHead.setGravity(Gravity.BOTTOM);
        activeHead.addView(text("实际聆听（音频活动）", 15, MUTED, false),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        activeText = new TextView(this);
        activeText.setTextSize(26);
        activeText.setTextColor(Color.WHITE);
        activeText.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        activeHead.addView(activeText);
        activeCard.addView(activeHead);
        activeBar = progressBar(activeCard, Color.rgb(255, 176, 102), Color.rgb(255, 120, 150));
        activeSub = text("", 13, MUTED, false);
        activeSub.setPadding(0, dp(10), 0, 0);
        activeSub.setLineSpacing(0, 1.35f);
        activeCard.addView(activeSub);
        today.addView(activeCard);

        // ===== Page: 趋势 =====
        pageHeader(trend, "TRENDS", "聆听趋势", "周、月、年与全部时间的聆听节奏");

        LinearLayout segment = new LinearLayout(this);
        segment.setOrientation(LinearLayout.HORIZONTAL);
        segment.setBackground(new GlassDrawable(this, 999, 45));
        segment.setPadding(dp(4), dp(4), dp(4), dp(4));
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        segLp.topMargin = dp(14);
        segment.setLayoutParams(segLp);
        String[] segLabels = {"周", "月", "年", "总计"};
        for (int i = 0; i < segLabels.length; i++) {
            final int idx = i;
            Button b = new Button(this);
            b.setText(segLabels[i]);
            b.setTextSize(14);
            b.setAllCaps(false);
            b.setMinHeight(0);
            b.setMinimumHeight(0);
            b.setPadding(0, dp(7), 0, dp(7));
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                    period = idx;
                    updateSegments();
                    refresh();
                }
            });
            segmentButtons.add(b);
            segment.addView(b, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        trend.addView(segment);
        updateSegments();

        LinearLayout trendCard = card();
        LinearLayout trendHead = new LinearLayout(this);
        trendHead.setOrientation(LinearLayout.HORIZONTAL);
        trendHead.setGravity(Gravity.BOTTOM);
        trendHead.addView(text("使用时长", 15, MUTED, false),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        trendTotal = new TextView(this);
        trendTotal.setTextSize(26);
        trendTotal.setTextColor(Color.WHITE);
        trendTotal.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        trendHead.addView(trendTotal);
        trendCard.addView(trendHead);
        chart = new ChartView(this);
        LinearLayout.LayoutParams chartLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(176));
        chartLp.topMargin = dp(8);
        trendCard.addView(chart, chartLp);
        trend.addView(trendCard);

        LinearLayout gridRow1 = new LinearLayout(this);
        gridRow1.setOrientation(LinearLayout.HORIZONTAL);
        statDuration = miniStat(gridRow1, "使用时长", true);
        statCount = miniStat(gridRow1, "使用次数", false);
        trend.addView(gridRow1);
        LinearLayout gridRow2 = new LinearLayout(this);
        gridRow2.setOrientation(LinearLayout.HORIZONTAL);
        statAvg = miniStat(gridRow2, "平均时长", true);
        statLongest = miniStat(gridRow2, "最长一次", false);
        trend.addView(gridRow2);

        LinearLayout weekCard = card();
        LinearLayout weekHead = new LinearLayout(this);
        weekHead.setOrientation(LinearLayout.HORIZONTAL);
        weekHead.addView(text("本周目标", 15, MUTED, false),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        weekGoalText = text("", 15, Color.WHITE, true);
        weekHead.addView(weekGoalText);
        weekCard.addView(weekHead);
        weekBar = progressBar(weekCard, Color.rgb(168, 130, 255), Color.rgb(64, 224, 208));
        trend.addView(weekCard);

        trend.addView(sectionTitle("RHYTHM", "聆听时段"));
        LinearLayout hourCard = card();
        LinearLayout hourHead = new LinearLayout(this);
        hourHead.setOrientation(LinearLayout.HORIZONTAL);
        hourHead.addView(text("一天里什么时候最爱听", 14, MUTED, false),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        peakLabel = text("", 14, Color.rgb(255, 176, 102), true);
        hourHead.addView(peakLabel);
        hourCard.addView(hourHead);
        hourChart = new HourChartView(this);
        LinearLayout.LayoutParams hourLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(132));
        hourLp.topMargin = dp(10);
        hourCard.addView(hourChart, hourLp);
        trend.addView(hourCard);

        trend.addView(sectionTitle("CALENDAR", "聆听日历"));
        LinearLayout heatCard = card();
        heatCard.addView(text("最近 15 周 · 越亮听得越久", 14, MUTED, false));
        heatmap = new HeatmapView(this);
        LinearLayout.LayoutParams heatLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(118));
        heatLp.topMargin = dp(12);
        heatCard.addView(heatmap, heatLp);
        trend.addView(heatCard);

        // ===== Page: 设备 =====
        pageHeader(devices, "DEVICES", "你的设备", "点卡片看详情 · 长按给耳机改个名字");
        deviceContainer = new LinearLayout(this);
        deviceContainer.setOrientation(LinearLayout.VERTICAL);
        devices.addView(deviceContainer);

        devices.addView(sectionTitle("ACHIEVEMENTS", "成就徽章"));
        LinearLayout badgeCard = card();
        android.widget.HorizontalScrollView badgeScroll =
                new android.widget.HorizontalScrollView(this);
        badgeScroll.setHorizontalScrollBarEnabled(false);
        badgeContainer = new LinearLayout(this);
        badgeContainer.setOrientation(LinearLayout.HORIZONTAL);
        badgeScroll.addView(badgeContainer);
        badgeCard.addView(badgeScroll);
        devices.addView(badgeCard);

        devices.addView(sectionTitle("HISTORY", "最近记录"));
        timeFilterContainer = new LinearLayout(this);
        timeFilterContainer.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams timeLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        timeLp.topMargin = dp(10);
        timeFilterContainer.setLayoutParams(timeLp);
        devices.addView(timeFilterContainer);
        recentFilterContainer = new LinearLayout(this);
        recentFilterContainer.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams filterLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        filterLp.topMargin = dp(10);
        recentFilterContainer.setLayoutParams(filterLp);
        devices.addView(recentFilterContainer);
        LinearLayout recentCard = card();
        recentContainer = new LinearLayout(this);
        recentContainer.setOrientation(LinearLayout.VERTICAL);
        recentCard.addView(recentContainer);
        devices.addView(recentCard);

        // ===== Page: 更多 =====
        pageHeader(more, "SETTINGS", "更多", "报告、数据与偏好都在这里");

        more.addView(sectionTitle("CREATE", "生成与分享"));
        LinearLayout createCard = card();
        createCard.setPadding(dp(18), dp(6), dp(18), dp(6));
        addActionRow(createCard, "生成报告图（月 / 年）", "▦", Color.rgb(220, 80, 160),
                new View.OnClickListener() {
                    public void onClick(View v) { chooseReport(); }
                }, null);
        addActionRow(createCard, "生成本周小结", "✦", Color.rgb(124, 92, 255),
                new View.OnClickListener() {
                    public void onClick(View v) { shareWeeklySummary(); }
                }, null);
        addActionRow(createCard, "手动补记一次", "＋", Color.rgb(64, 190, 140),
                new View.OnClickListener() {
                    public void onClick(View v) { manualAddDialog(); }
                }, null);
        more.addView(createCard);

        more.addView(sectionTitle("DATA", "数据"));
        LinearLayout dataCard = card();
        dataCard.setPadding(dp(18), dp(6), dp(18), dp(6));
        addActionRow(dataCard, "导出记录给榴莲汇总", "↑", Color.rgb(30, 140, 220),
                new View.OnClickListener() {
                    public void onClick(View v) { exportCsv(); }
                }, null);
        addActionRow(dataCard, "备份数据（JSON）", "⧉", Color.rgb(20, 160, 150),
                new View.OnClickListener() {
                    public void onClick(View v) { backupJson(); }
                }, null);
        addActionRow(dataCard, "导入备份（粘贴 JSON）", "↓", Color.rgb(90, 140, 200),
                new View.OnClickListener() {
                    public void onClick(View v) { importDialog(); }
                }, null);
        more.addView(dataCard);

        more.addView(sectionTitle("PREFERENCES", "偏好"));
        LinearLayout prefCard = card();
        prefCard.setPadding(dp(18), dp(6), dp(18), dp(6));
        restRowLabel = addActionRow(prefCard, "休息提醒", "◔", Color.rgb(255, 150, 80),
                new View.OnClickListener() {
                    public void onClick(View v) { toggleRestReminder(); }
                }, null);
        addActionRow(prefCard, "切换极光主题", "◐", Color.rgb(150, 90, 220),
                new View.OnClickListener() {
                    public void onClick(View v) { cycleTheme(); }
                }, null);
        hideRowLabel = addActionRow(prefCard, "隐藏后台", "◐", Color.rgb(90, 100, 220),
                new View.OnClickListener() {
                    public void onClick(View v) { toggleHideRecents(); }
                }, null);
        pauseRowLabel = addActionRow(prefCard, "暂停自动记录", "❚❚", Color.rgb(120, 130, 160),
                new View.OnClickListener() {
                    public void onClick(View v) { togglePause(); }
                }, null);
        more.addView(prefCard);

        more.addView(sectionTitle("PROTECT", "监测与保护"));
        LinearLayout protectCard = card();
        protectCard.setPadding(dp(18), dp(6), dp(18), dp(6));
        restThresholdLabel = addActionRow(protectCard, "连续使用提醒", "◔",
                Color.rgb(255, 150, 80), new View.OnClickListener() {
                    public void onClick(View v) { cycleRestThreshold(); }
                }, null);
        highVolLabel = addActionRow(protectCard, "高音量提醒", "♪",
                Color.rgb(255, 120, 120), new View.OnClickListener() {
                    public void onClick(View v) {
                        togglePref("high_volume_reminder", true, "高音量提醒");
                    }
                }, null);
        lateNightLabel = addActionRow(protectCard, "深夜使用提醒", "☾",
                Color.rgb(150, 140, 255), new View.OnClickListener() {
                    public void onClick(View v) {
                        togglePref("late_night_reminder", true, "深夜使用提醒");
                    }
                }, null);
        autoReportLabel = addActionRow(protectCard, "自动日报 / 周报", "✉",
                Color.rgb(90, 200, 180), new View.OnClickListener() {
                    public void onClick(View v) {
                        togglePref("auto_reports", false, "自动日报 / 周报");
                    }
                }, null);
        more.addView(protectCard);

        more.addView(sectionTitle("TOOLS", "诊断与工具"));
        LinearLayout toolsCard = card();
        toolsCard.setPadding(dp(18), dp(6), dp(18), dp(6));
        addActionRow(toolsCard, "智能监测诊断", "◎", Color.rgb(80, 200, 160),
                new View.OnClickListener() {
                    public void onClick(View v) { diagnosisDialog(); }
                }, null);
        addActionRow(toolsCard, "监测事件日志", "≡", Color.rgb(140, 160, 220),
                new View.OnClickListener() {
                    public void onClick(View v) { logDialog(); }
                }, null);
        addActionRow(toolsCard, "数据修复（去重 / 重叠）", "✚", Color.rgb(120, 200, 120),
                new View.OnClickListener() {
                    public void onClick(View v) { repairAction(); }
                }, null);
        addActionRow(toolsCard, "Root 增强模块（预留）", "⚿", Color.rgb(160, 160, 170),
                new View.OnClickListener() {
                    public void onClick(View v) { rootDialog(); }
                }, null);
        more.addView(toolsCard);

        more.addView(sectionTitle("ABOUT", "关于"));
        LinearLayout aboutCard = card();
        aboutCard.addView(text("Echotime v6.2", 16, Color.WHITE, true));
        TextView about = text("自动识别耳机连接并记录聆听时长，数据只存在你的手机里，不上传、不联网。"
                + "\n\n为防华为系统杀后台，请把本应用电池设为「不限制」，并允许自启动与后台活动。"
                + "\n\n长按桌面空白处可添加「Echotime · 今日」小部件。",
                13, MUTED, false);
        about.setPadding(0, dp(8), 0, 0);
        about.setLineSpacing(0, 1.4f);
        aboutCard.addView(about);
        more.addView(aboutCard);

        LinearLayout dangerCard = card();
        dangerCard.setPadding(dp(18), dp(6), dp(18), dp(6));
        addActionRow(dangerCard, "清空历史记录", "✕", Color.rgb(230, 80, 90),
                new View.OnClickListener() {
                    public void onClick(View v) { confirmClear(); }
                }, Color.rgb(255, 120, 120));
        more.addView(dangerCard);

        // Floating liquid-glass tab bar
        LinearLayout tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setGravity(Gravity.CENTER_VERTICAL);
        tabBar.setBackground(new GlassDrawable(this, 999, 85));
        tabBar.setPadding(dp(8), dp(8), dp(8), dp(8));
        FrameLayout.LayoutParams tabLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tabLp.gravity = Gravity.BOTTOM;
        tabLp.leftMargin = dp(28);
        tabLp.rightMargin = dp(28);
        tabLp.bottomMargin = dp(22);
        tabBar.setLayoutParams(tabLp);
        String[] tabs = {"今日", "趋势", "设备", "更多"};
        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            Button b = new Button(this);
            b.setText(tabs[i]);
            b.setTextSize(13);
            b.setAllCaps(false);
            b.setMinHeight(0);
            b.setMinimumHeight(0);
            b.setPadding(0, dp(9), 0, dp(9));
            b.setStateListAnimator(null);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                    onTab(idx);
                }
            });
            tabButtons.add(b);
            tabBar.addView(b, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        frame.addView(tabBar);
        showPage(0, false);
        updateTabs(0);

        setContentView(frame);
    }

    private void showPage(int idx, boolean animate) {
        currentPage = idx;
        for (int i = 0; i < pageViews.size(); i++) {
            View page = pageViews.get(i);
            if (i == idx) {
                page.setVisibility(View.VISIBLE);
                if (animate) {
                    page.setAlpha(0f);
                    page.setTranslationY(dp(26));
                    page.animate().alpha(1f).translationY(0)
                            .setDuration(320)
                            .setInterpolator(new android.view.animation.DecelerateInterpolator())
                            .start();
                } else {
                    page.setAlpha(1f);
                    page.setTranslationY(0);
                }
            } else {
                page.setVisibility(View.GONE);
            }
        }
    }

    private void updateTabs(int selected) {
        for (int i = 0; i < tabButtons.size(); i++) {
            Button b = tabButtons.get(i);
            if (i == selected) {
                GradientDrawable pill = new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{Color.argb(238, 255, 255, 255),
                                Color.argb(220, 224, 231, 248)});
                pill.setCornerRadius(dp(999));
                pill.setStroke(dp(1), Color.argb(220, 255, 255, 255));
                b.setBackground(pill);
                b.setTextColor(Color.rgb(10, 10, 18));
                b.setElevation(dp(6));
            } else {
                b.setBackgroundColor(Color.TRANSPARENT);
                b.setTextColor(Color.WHITE);
                b.setElevation(0);
            }
        }
    }

    private void onTab(int idx) {
        if (idx == currentPage) {
            pageViews.get(idx).smoothScrollTo(0, 0);
            return;
        }
        updateTabs(idx);
        showPage(idx, true);
    }

    private TextView miniStat(LinearLayout row, String label, boolean left) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(glass(20));
        c.setPadding(dp(16), dp(13), dp(16), dp(13));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.topMargin = dp(12);
        if (left) lp.rightMargin = dp(6); else lp.leftMargin = dp(6);
        c.setLayoutParams(lp);
        TextView value = new TextView(this);
        value.setTextSize(21);
        value.setTextColor(Color.WHITE);
        value.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        c.addView(value);
        TextView lab = text(label, 12, MUTED, false);
        lab.setPadding(0, dp(3), 0, 0);
        c.addView(lab);
        row.addView(c);
        return value;
    }

    private TextView addActionRow(LinearLayout parent, String label, String glyph,
                                  int chipColor, View.OnClickListener listener,
                                  Integer color) {
        if (parent.getChildCount() > 0) {
            View divider = new View(this);
            divider.setBackgroundColor(Color.argb(24, 255, 255, 255));
            parent.addView(divider, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(15), 0, dp(15));
        row.setClickable(true);
        row.setOnClickListener(listener);
        TextView chip = new TextView(this);
        chip.setText(glyph);
        chip.setTextSize(15);
        chip.setTextColor(color == null
                ? Color.argb(190, 205, 212, 240) : color);
        chip.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(dp(30), dp(30));
        chipLp.rightMargin = dp(10);
        row.addView(chip, chipLp);
        TextView lab = text(label, 15, color == null ? Color.WHITE : color, false);
        row.addView(lab, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(text("›", 18, FAINT, false));
        parent.addView(row);
        return lab;
    }

    private void updateSegments() {
        for (int i = 0; i < segmentButtons.size(); i++) {
            Button b = segmentButtons.get(i);
            b.setStateListAnimator(null);
            if (i == period) {
                GradientDrawable pill = new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{Color.argb(238, 255, 255, 255), Color.argb(224, 226, 232, 248)});
                pill.setCornerRadius(dp(999));
                pill.setStroke(dp(1), Color.argb(200, 255, 255, 255));
                b.setBackground(pill);
                b.setTextColor(Color.rgb(10, 10, 18));
                b.setElevation(dp(6));
            } else {
                b.setElevation(0);
                b.setBackgroundColor(Color.TRANSPARENT);
                b.setTextColor(MUTED);
            }
        }
    }

    // ---------- data ----------

    private long clipped(Store.Session s, long from, long to) {
        long now = System.currentTimeMillis();
        long e = s.end == 0 ? now : s.end;
        long a = Math.max(s.start, from);
        long b = Math.min(e, to);
        return Math.max(0, b - a);
    }

    private void refresh() {
        List<Store.Session> sessions = Store.sessions(this);
        long now = System.currentTimeMillis();
        long todayStart = Store.startOfToday();

        // Hero
        long todayMs = 0;
        int todayCnt = 0;
        long todayLong = 0;
        for (Store.Session s : sessions) {
            long c = clipped(s, todayStart, now);
            if (c > 0) {
                todayMs += c;
                todayCnt++;
                todayLong = Math.max(todayLong, c);
            }
        }
        heroDuration.setText(bigDuration(todayMs));
        heroDuration.getPaint().setShader(new android.graphics.LinearGradient(
                0, 0, dp(300), 0,
                new int[]{Color.WHITE, Color.rgb(214, 196, 255), Color.rgb(168, 240, 232)},
                new float[]{0f, 0.55f, 1f},
                android.graphics.Shader.TileMode.CLAMP));
        int goalH = goalHours();
        ring.setProgress(todayMs / (goalH * 3600f * 1000f));
        int goalPct = (int) Math.min(999, Math.round(100.0 * todayMs / (goalH * 3600000L)));
        goalPill.setText("目标 " + goalH + "h · " + goalPct + "%");
        streakPill.setText("连续聆听 " + streakDays(sessions) + " 天");
        String cur = Store.currentDevice(this);
        if (Store.isUserPaused(this)) {
            heroStatus.setText("已暂停 · 在下方恢复自动记录");
            heroStatus.setTextColor(Color.rgb(255, 176, 102));
        } else if (cur != null) {
            long elapsed = now - Store.currentStart(this);
            heroStatus.setText("● 正在使用 " + displayName(cur) + " · 本次 " + fmtHM(Math.max(0, elapsed)));
            heroStatus.setTextColor(CYAN);
        } else {
            heroStatus.setText("自动记录中 · 等待耳机连接");
            heroStatus.setTextColor(PURPLE);
        }
        todayCount.setText(todayCnt + " 次");
        todayLongest.setText(fmtHM(todayLong));

        // 24h arcs inside ring + equalizer state
        List<float[]> arcs = new ArrayList<>();
        for (Store.Session sess : sessions) {
            long a = Math.max(sess.start, todayStart);
            long b = Math.min(sess.end == 0 ? now : sess.end, now);
            if (b > a) {
                arcs.add(new float[]{(a - todayStart) / 86400000f,
                        (b - todayStart) / 86400000f});
            }
        }
        ring.setArcs(arcs);
        equalizer.setActive(cur != null && !Store.isUserPaused(this));

        // Hearing health score
        long nightToday = 0;
        Calendar ncal = Calendar.getInstance();
        for (Store.Session sess : sessions) {
            long from = Math.max(sess.start, todayStart);
            long to = Math.min(sess.end == 0 ? now : sess.end, now);
            while (from < to) {
                ncal.setTimeInMillis(from);
                int hour = ncal.get(Calendar.HOUR_OF_DAY);
                ncal.set(Calendar.MINUTE, 0);
                ncal.set(Calendar.SECOND, 0);
                ncal.set(Calendar.MILLISECOND, 0);
                long segEnd = Math.min(to, ncal.getTimeInMillis() + 3600000L);
                if (hour < 5) nightToday += segEnd - from;
                from = segEnd;
            }
        }
        int score = 100;
        String advice = "节奏很好，继续保持，记得每听一小时远眺放松一下。";
        if (todayMs > 6 * 3600000L) { score -= 22; advice = "今天听得有点久了，摘下耳机让耳朵透透气吧。"; }
        else if (todayMs > 4 * 3600000L) { score -= 12; advice = "今日时长偏高，适当降低音量、增加休息间隔。"; }
        if (todayLong > 2 * 3600000L) { score -= 16; advice = "有一次连续听了超过 2 小时，建议每 60 分钟休息 5 分钟。"; }
        else if (todayLong > 90 * 60000L) { score -= 8; }
        if (nightToday > 3600000L) { score -= 10; advice = "凌晨听得不少，早点休息对耳朵和睡眠都好。"; }
        if (todayMs == 0) { score = 100; advice = "今天还没戴耳机，耳朵很清净。"; }
        score = Math.max(35, Math.min(100, score));
        healthScore.setText(score + " 分");
        healthAdvice.setText(advice);
        setBar(healthBar, score / 100f);

        // Weekly goal (Mon-Sun, goal = daily goal x 5)
        Calendar wcal = Calendar.getInstance();
        wcal.setTimeInMillis(todayStart);
        int dow = wcal.get(Calendar.DAY_OF_WEEK);
        int sinceMonday = (dow + 5) % 7;
        long monday = todayStart - sinceMonday * 86400000L;
        long weekMs = 0;
        for (Store.Session sess : sessions) weekMs += clipped(sess, monday, now);
        long weekGoalMs = goalHours() * 5L * 3600000L;
        weekGoalText.setText(fmtHM(weekMs) + " / " + (goalHours() * 5) + "h");
        setBar(weekBar, (float) weekMs / (float) weekGoalMs);

        // Period buckets
        List<Long> bucketStarts = new ArrayList<>();
        List<String> bucketLabels = new ArrayList<>();
        long periodStart;
        Calendar cal = Calendar.getInstance();
        if (period == 0) { // week: 7 days
            periodStart = todayStart - 6L * 86400000L;
            SimpleDateFormat f = new SimpleDateFormat("E", Locale.CHINA);
            for (int i = 0; i < 7; i++) {
                long day = periodStart + i * 86400000L;
                bucketStarts.add(day);
                bucketLabels.add(f.format(new java.util.Date(day)).replace("星期", "周"));
            }
        } else if (period == 1) { // month: 30 days
            periodStart = todayStart - 29L * 86400000L;
            SimpleDateFormat f = new SimpleDateFormat("M/d", Locale.CHINA);
            for (int i = 0; i < 30; i++) {
                long day = periodStart + i * 86400000L;
                bucketStarts.add(day);
                bucketLabels.add(f.format(new java.util.Date(day)));
            }
        } else if (period == 2) { // year: 12 months
            cal.set(Calendar.DAY_OF_MONTH, 1);
            cal.set(Calendar.HOUR_OF_DAY, 0);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            cal.add(Calendar.MONTH, -11);
            periodStart = cal.getTimeInMillis();
            for (int i = 0; i < 12; i++) {
                bucketStarts.add(cal.getTimeInMillis());
                bucketLabels.add((cal.get(Calendar.MONTH) + 1) + "月");
                cal.add(Calendar.MONTH, 1);
            }
        } else { // all: months since first session
            long first = sessions.isEmpty() ? now : sessions.get(0).start;
            cal.setTimeInMillis(first);
            cal.set(Calendar.DAY_OF_MONTH, 1);
            cal.set(Calendar.HOUR_OF_DAY, 0);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            periodStart = cal.getTimeInMillis();
            Calendar end = Calendar.getInstance();
            while (cal.getTimeInMillis() <= end.getTimeInMillis()
                    && bucketStarts.size() < 36) {
                bucketStarts.add(cal.getTimeInMillis());
                bucketLabels.add((cal.get(Calendar.YEAR) % 100) + "/"
                        + (cal.get(Calendar.MONTH) + 1));
                cal.add(Calendar.MONTH, 1);
            }
            if (bucketStarts.isEmpty()) {
                bucketStarts.add(periodStart);
                bucketLabels.add("现在");
            }
        }

        float[] values = new float[bucketStarts.size()];
        for (int i = 0; i < bucketStarts.size(); i++) {
            long from = bucketStarts.get(i);
            long to = i + 1 < bucketStarts.size() ? bucketStarts.get(i + 1) : now;
            long sum = 0;
            for (Store.Session s : sessions) sum += clipped(s, from, to);
            values[i] = sum / 60000f;
        }
        chart.setData(values, bucketLabels.toArray(new String[0]));

        long periodMs = 0;
        int periodCnt = 0;
        long periodLong = 0;
        for (Store.Session s : sessions) {
            long c = clipped(s, periodStart, now);
            if (c > 0) {
                periodMs += c;
                periodCnt++;
                periodLong = Math.max(periodLong, c);
            }
        }
        trendTotal.setText(bigDuration(periodMs));
        statDuration.setText(fmtHM(periodMs));
        statCount.setText(periodCnt + " 次");
        statAvg.setText(periodCnt == 0 ? "0min" : fmtHM(periodMs / periodCnt));
        statLongest.setText(fmtHM(periodLong));

        // Devices
        deviceContainer.removeAllViews();
        Map<String, Long> totals = Store.totalsByDevice(this);
        Map<String, Long> lastUsed = new LinkedHashMap<>();
        Map<String, Long> firstUsed = new LinkedHashMap<>();
        for (Store.Session s : sessions) {
            long t = s.end == 0 ? now : s.end;
            Long prev = lastUsed.get(s.device);
            if (prev == null || t > prev) lastUsed.put(s.device, t);
            Long pf = firstUsed.get(s.device);
            if (pf == null || s.start < pf) firstUsed.put(s.device, s.start);
        }
        long allMs = 0;
        for (Long v : totals.values()) allMs += v;
        if (totals.isEmpty()) {
            LinearLayout c = card();
            c.addView(text("还没有设备记录\n戴上耳机，它就会出现在这里", 15, MUTED, false));
            deviceContainer.addView(c);
        } else {
            List<Map.Entry<String, Long>> ranked =
                    new ArrayList<>(totals.entrySet());
            java.util.Collections.sort(ranked,
                    new java.util.Comparator<Map.Entry<String, Long>>() {
                        public int compare(Map.Entry<String, Long> a,
                                           Map.Entry<String, Long> b) {
                            return Long.compare(b.getValue(), a.getValue());
                        }
                    });
            int rank = 0;
            for (Map.Entry<String, Long> e : ranked) {
                rank++;
                final int rankNo = rank;
                final String deviceName = e.getKey();
                LinearLayout c = card();
                c.setClickable(true);
                c.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { showDeviceDetail(deviceName); }
                });
                c.setOnLongClickListener(new View.OnLongClickListener() {
                    public boolean onLongClick(View v) {
                        renameDialog(deviceName);
                        return true;
                    }
                });
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);

                HeadphoneIconView icon = new HeadphoneIconView(this);
                row.addView(icon, new LinearLayout.LayoutParams(dp(54), dp(54)));

                LinearLayout mid = new LinearLayout(this);
                mid.setOrientation(LinearLayout.VERTICAL);
                mid.setPadding(dp(14), 0, dp(8), 0);
                mid.addView(text(rankNo + " · " + displayName(e.getKey()), 16, Color.WHITE, true));
                Long last = lastUsed.get(e.getKey());
                Long first = firstUsed.get(e.getKey());
                long companionDays = first == null ? 1
                        : (Store.startOfToday() - startOfDay(first)) / 86400000L + 1;
                String sub = "陪你第 " + companionDays + " 天"
                        + (last == null ? "" : " · 最近 " + Store.fmtTime(last));
                if (e.getKey().equals(cur)) {
                    sub = "● 正在使用 · 陪你第 " + companionDays + " 天";
                }
                TextView subView = text(sub, 12, e.getKey().equals(cur) ? CYAN : MUTED, false);
                subView.setPadding(0, dp(3), 0, 0);
                mid.addView(subView);
                row.addView(mid, new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                LinearLayout right = new LinearLayout(this);
                right.setOrientation(LinearLayout.VERTICAL);
                right.setGravity(Gravity.END);
                TextView total = new TextView(this);
                total.setText(bigDuration(e.getValue()));
                total.setTextSize(22);
                total.setTextColor(Color.WHITE);
                total.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
                total.setGravity(Gravity.END);
                right.addView(total);
                int share = allMs == 0 ? 0 : (int) Math.round(100.0 * e.getValue() / allMs);
                TextView shareView = text("占 " + share + "%", 12, PURPLE, false);
                shareView.setGravity(Gravity.END);
                right.addView(shareView);
                row.addView(right);

                c.addView(row);
                deviceContainer.addView(c);
            }
        }

        // Recent (with device filter chips)
        updateRecentFilterChips(totals);
        updateTimeFilterChips();
        long timeFrom = timeFilter == 1 ? Store.startOfToday() - 6L * 86400000L
                : timeFilter == 2 ? Store.startOfToday() - 29L * 86400000L : 0;
        List<Store.Session> recentSessions = new ArrayList<>();
        for (Store.Session sess : sessions) {
            if ((recentFilter == null || recentFilter.equals(sess.device))
                    && sess.start >= timeFrom) {
                recentSessions.add(sess);
            }
        }
        recentContainer.removeAllViews();
        if (recentSessions.isEmpty()) {
            recentContainer.addView(text("暂无记录", 14, MUTED, false));
        } else {
            int from = Math.max(0, recentSessions.size() - 10);
            for (int i = recentSessions.size() - 1; i >= from; i--) {
                if (i < recentSessions.size() - 1) {
                    View divider = new View(this);
                    divider.setBackgroundColor(Color.argb(20, 255, 255, 255));
                    LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
                    dlp.topMargin = dp(9);
                    dlp.bottomMargin = dp(9);
                    recentContainer.addView(divider, dlp);
                }
                Store.Session s = recentSessions.get(i);
                long e = s.end == 0 ? now : s.end;
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout left = new LinearLayout(this);
                left.setOrientation(LinearLayout.VERTICAL);
                left.addView(text(displayName(s.device), 14, Color.WHITE, false));
                TextView when = text(Store.fmtTime(s.start)
                        + (s.end == 0 ? " · 进行中" : " – " + Store.fmtTime(s.end)),
                        12, MUTED, false);
                when.setPadding(0, dp(2), 0, 0);
                left.addView(when);
                row.addView(left, new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                TextView dur = text(fmtHM(Math.max(0, e - s.start)), 15,
                        s.end == 0 ? CYAN : Color.WHITE, true);
                row.addView(dur);
                recentContainer.addView(row);
            }
        }

        // Hour-of-day distribution over the selected period
        float[] hours = new float[24];
        Calendar hcal = Calendar.getInstance();
        for (Store.Session sess : sessions) {
            long from = Math.max(sess.start, periodStart);
            long to = Math.min(sess.end == 0 ? now : sess.end, now);
            while (from < to) {
                hcal.setTimeInMillis(from);
                int hour = hcal.get(Calendar.HOUR_OF_DAY);
                hcal.set(Calendar.MINUTE, 0);
                hcal.set(Calendar.SECOND, 0);
                hcal.set(Calendar.MILLISECOND, 0);
                long nextHour = hcal.getTimeInMillis() + 3600000L;
                long segEnd = Math.min(to, nextHour);
                hours[hour] += (segEnd - from) / 60000f;
                from = segEnd;
            }
        }
        hourChart.setData(hours);
        int peak = -1;
        float peakVal = 0;
        for (int i = 0; i < 24; i++) {
            if (hours[i] > peakVal) { peakVal = hours[i]; peak = i; }
        }
        peakLabel.setText(peak < 0 ? "" : "最爱 " + peak + ":00–" + ((peak + 1) % 24) + ":00");

        // Heatmap: last 15 weeks ending today, columns of 7 days
        float[] heat = new float[15 * 7];
        long heatStart = todayStart - (15L * 7 - 1) * 86400000L;
        for (int i = 0; i < heat.length; i++) {
            long dayFrom = heatStart + i * 86400000L;
            long sum = 0;
            for (Store.Session sess : sessions) {
                sum += clipped(sess, dayFrom, dayFrom + 86400000L);
            }
            heat[i] = sum / 60000f;
        }
        heatmap.setData(heat);

        updateInsight(sessions, now, todayMs);
        updateBadges(sessions, now, todayMs);

        // Actual audio activity vs connection time (today)
        org.json.JSONObject active = Store.activeStats(this);
        long todayMedia = active.optLong("todayMedia");
        long todayCall = active.optLong("todayCall");
        long todayActive = todayMedia + todayCall;
        activeText.setText(fmtHM(todayActive));
        setBar(activeBar, todayMs == 0 ? 0f : (float) todayActive / (float) todayMs);
        double exposure = active.optDouble("todayExposure");
        activeSub.setText("今日连接 " + fmtHM(todayMs) + "，其中真正在出声约 "
                + fmtHM(todayActive) + "（媒体 " + fmtHM(todayMedia)
                + " · 通话 " + fmtHM(todayCall) + "）。\n"
                + "音量暴露估算 " + String.format(Locale.CHINA, "%.0f", exposure)
                + " 单位（按音量百分比加权，非分贝，仅供参考）。\n"
                + "每 5 秒采样一次估算，无法确认的时段不计入。"
                + pollStatusNote());

        android.content.SharedPreferences rulePrefs =
                getSharedPreferences("earbud_data", MODE_PRIVATE);
        restThresholdLabel.setText("连续使用提醒 · "
                + rulePrefs.getInt("rest_threshold_min", 120) + " 分钟");
        highVolLabel.setText("高音量提醒 · "
                + (rulePrefs.getBoolean("high_volume_reminder", true) ? "已开（≥85%）" : "已关"));
        lateNightLabel.setText("深夜使用提醒 · "
                + (rulePrefs.getBoolean("late_night_reminder", true) ? "已开（23:30）" : "已关"));
        autoReportLabel.setText("自动日报 / 周报 · "
                + (rulePrefs.getBoolean("auto_reports", false) ? "已开" : "已关"));

        boolean restOn = getSharedPreferences("earbud_data", MODE_PRIVATE)
                .getBoolean("rest_reminder", true);
        restRowLabel.setText(restOn ? "休息提醒 · 已开（连续 2 小时）" : "休息提醒 · 已关");
        hideRowLabel.setText(isHideRecents() ? "已隐藏后台 · 点此取消" : "隐藏后台（仍在运行）");
        pauseRowLabel.setText(Store.isUserPaused(this) ? "恢复自动记录" : "暂停自动记录");
    }

    // ---------- actions ----------

    private boolean isHideRecents() {
        return getSharedPreferences("earbud_data", MODE_PRIVATE)
                .getBoolean("hide_recents", false);
    }

    private void applyExcludeFromRecents(boolean hide) {
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            if (am == null) return;
            for (ActivityManager.AppTask task : am.getAppTasks()) {
                if (task.getTaskInfo().id == getTaskId()) {
                    task.setExcludeFromRecents(hide);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private long startOfDay(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private void updateInsight(List<Store.Session> sessions, long now, long todayMs) {
        long todayStart = Store.startOfToday();
        long thisWeek = 0, lastWeek = 0;
        long[] buckets = new long[4]; // 深夜 清晨/上午 午后 夜晚
        Calendar cal = Calendar.getInstance();
        for (Store.Session sess : sessions) {
            thisWeek += clipped(sess, todayStart - 6L * 86400000L, now);
            lastWeek += clipped(sess, todayStart - 13L * 86400000L,
                    todayStart - 6L * 86400000L);
            long from = Math.max(sess.start, todayStart - 29L * 86400000L);
            long to = Math.min(sess.end == 0 ? now : sess.end, now);
            while (from < to) {
                cal.setTimeInMillis(from);
                int hour = cal.get(Calendar.HOUR_OF_DAY);
                cal.set(Calendar.MINUTE, 0);
                cal.set(Calendar.SECOND, 0);
                cal.set(Calendar.MILLISECOND, 0);
                long segEnd = Math.min(to, cal.getTimeInMillis() + 3600000L);
                int b = hour < 5 ? 0 : hour < 11 ? 1 : hour < 17 ? 2 : 3;
                buckets[b] += segEnd - from;
                from = segEnd;
            }
        }
        String[] typeNames = {"深夜型听众", "清晨型听众", "午后型听众", "夜晚型听众"};
        int best = 0;
        long bucketTotal = 0;
        for (int i = 0; i < 4; i++) {
            bucketTotal += buckets[i];
            if (buckets[i] > buckets[best]) best = i;
        }
        if (bucketTotal == 0) {
            insightMain.setText("戴上耳机，我来慢慢认识你的聆听习惯");
            insightSub.setText("记录几天后，这里会生成专属于你的洞察。");
            return;
        }
        int share = (int) Math.round(100.0 * buckets[best] / bucketTotal);
        String main;
        if (lastWeek > 0 && thisWeek > 0) {
            long pct = Math.round(100.0 * (thisWeek - lastWeek) / lastWeek);
            if (pct >= 10) main = "这周比上周多听了 " + pct + "%，耳机快成你身体的一部分了";
            else if (pct <= -10) main = "这周比上周少听了 " + (-pct) + "%，耳朵也需要放个假";
            else main = "你是个" + typeNames[best] + "，节奏很稳定";
        } else {
            main = "你是个" + typeNames[best];
        }
        insightMain.setText(main);
        String sub = "最近 30 天里 " + share + "% 的聆听发生在"
                + new String[]{"凌晨 0–5 点", "上午 5–11 点", "下午 11–17 点", "晚上 17–24 点"}[best]
                + "。本周已听 " + fmtHM(thisWeek) + "，今日 " + fmtHM(todayMs) + "。";
        insightSub.setText(sub);
    }

    private void updateBadges(List<Store.Session> sessions, long now, long todayMs) {
        long total = 0, longest = 0, nightMs = 0, morningMs = 0;
        Map<Long, Long> perDay = new LinkedHashMap<>();
        java.util.Set<String> devices = new java.util.HashSet<>();
        Calendar cal = Calendar.getInstance();
        for (Store.Session sess : sessions) {
            long e = sess.end == 0 ? now : sess.end;
            long dur = Math.max(0, e - sess.start);
            total += dur;
            longest = Math.max(longest, dur);
            devices.add(sess.device);
            long day = startOfDay(sess.start);
            Long v = perDay.get(day);
            perDay.put(day, (v == null ? 0 : v) + dur);
            long from = sess.start;
            while (from < e) {
                cal.setTimeInMillis(from);
                int hour = cal.get(Calendar.HOUR_OF_DAY);
                cal.set(Calendar.MINUTE, 0);
                cal.set(Calendar.SECOND, 0);
                cal.set(Calendar.MILLISECOND, 0);
                long segEnd = Math.min(e, cal.getTimeInMillis() + 3600000L);
                if (hour < 5) nightMs += segEnd - from;
                if (hour >= 5 && hour < 8) morningMs += segEnd - from;
                from = segEnd;
            }
        }
        long bestDay = 0;
        for (Long v : perDay.values()) bestDay = Math.max(bestDay, v);
        int streak = streakDays(sessions);
        long hourMs = 3600000L;
        Object[][] badges = {
                {"◉", "初次聆听", sessions.size() >= 1, "完成第一次记录"},
                {"✦", "连续3天", streak >= 3, "连续聆听 3 天"},
                {"★", "连续7天", streak >= 7, "连续聆听 7 天"},
                {"♛", "连续30天", streak >= 30, "连续聆听 30 天"},
                {"◔", "累计10h", total >= 10 * hourMs, "累计聆听 10 小时"},
                {"⬢", "累计100h", total >= 100 * hourMs, "累计聆听 100 小时"},
                {"◆", "累计500h", total >= 500 * hourMs, "累计聆听 500 小时"},
                {"↗", "单日3h", bestDay >= 3 * hourMs, "一天听满 3 小时"},
                {"∞", "单次2h", longest >= 2 * hourMs, "一次连续听满 2 小时"},
                {"☾", "夜猫子", nightMs >= hourMs, "凌晨累计听满 1 小时"},
                {"☀", "早起鸟", morningMs >= hourMs, "清晨 5–8 点累计听满 1 小时"},
                {"♫", "多设备", devices.size() >= 2, "记录过 2 副以上耳机"},
                {"◎", "目标达成", todayMs >= goalHours() * hourMs, "今日达到聆听目标"},
        };
        // celebrate newly unlocked badges (not on first ever run)
        android.content.SharedPreferences bprefs =
                getSharedPreferences("earbud_data", MODE_PRIVATE);
        String seen = bprefs.getString("badges_seen", null);
        java.util.Set<String> seenSet = new java.util.HashSet<>();
        if (seen != null && !seen.isEmpty()) {
            for (String x : seen.split(",")) seenSet.add(x);
        }
        StringBuilder seenBuilder = new StringBuilder();
        for (Object[] b : badges) {
            if ((Boolean) b[2]) {
                if (seen != null && !seenSet.contains((String) b[1])) {
                    Toast.makeText(this, "✦ 解锁新徽章：" + b[1], Toast.LENGTH_LONG).show();
                }
                if (seenBuilder.length() > 0) seenBuilder.append(",");
                seenBuilder.append((String) b[1]);
            }
        }
        bprefs.edit().putString("badges_seen", seenBuilder.toString()).apply();

        badgeContainer.removeAllViews();
        for (Object[] b : badges) {
            final String name = (String) b[1];
            final String desc = (String) b[3];
            final boolean unlocked = (Boolean) b[2];
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setAlpha(unlocked ? 1f : 0.42f);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(76),
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            item.setLayoutParams(ilp);
            TextView circle = new TextView(this);
            circle.setText((String) b[0]);
            circle.setTextSize(20);
            circle.setTextColor(Color.WHITE);
            circle.setGravity(Gravity.CENTER);
            if (unlocked) {
                GradientDrawable g = new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{Color.argb(92, 255, 255, 255),
                                Color.argb(52, 230, 220, 255)});
                g.setShape(GradientDrawable.OVAL);
                g.setStroke(dp(1), Color.argb(190, 255, 205, 140));
                circle.setBackground(g);
                circle.setTextColor(Color.rgb(255, 222, 170));
            } else {
                circle.setBackground(new GlassDrawable(this, 999, 40));
            }
            item.addView(circle, new LinearLayout.LayoutParams(dp(56), dp(56)));
            TextView lab = text(name, 11, unlocked ? Color.WHITE : MUTED, unlocked);
            lab.setGravity(Gravity.CENTER);
            lab.setPadding(0, dp(7), 0, 0);
            item.addView(lab);
            item.setClickable(true);
            item.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Toast.makeText(MainActivity.this,
                            (unlocked ? "已解锁 · " : "未解锁 · ") + name + "：" + desc,
                            Toast.LENGTH_SHORT).show();
                }
            });
            badgeContainer.addView(item);
        }
    }

    private String displayName(String raw) {
        if (raw == null) return "";
        String alias = getSharedPreferences("earbud_data", MODE_PRIVATE)
                .getString("alias:" + raw, null);
        return alias == null || alias.trim().isEmpty() ? raw : alias;
    }

    private void renameDialog(final String raw) {
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setText(displayName(raw));
        input.setSelection(input.getText().length());
        input.setHint("给这副耳机起个名字");
        new AlertDialog.Builder(this)
                .setTitle("耳机改名")
                .setMessage("原名：" + raw)
                .setView(input)
                .setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        String name = input.getText().toString().trim();
                        android.content.SharedPreferences.Editor ed =
                                getSharedPreferences("earbud_data", MODE_PRIVATE).edit();
                        if (name.isEmpty() || name.equals(raw)) ed.remove("alias:" + raw);
                        else ed.putString("alias:" + raw, name);
                        ed.apply();
                        filterSignature = "";
                        refresh();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void updateRecentFilterChips(Map<String, Long> totals) {
        StringBuilder sig = new StringBuilder();
        sig.append(recentFilter == null ? "*" : recentFilter);
        for (String k : totals.keySet()) sig.append("|").append(k)
                .append("=").append(displayName(k));
        if (sig.toString().equals(filterSignature)) return;
        filterSignature = sig.toString();
        recentFilterContainer.removeAllViews();
        if (totals.size() < 2) {
            recentFilterContainer.setVisibility(View.GONE);
            return;
        }
        recentFilterContainer.setVisibility(View.VISIBLE);
        List<String> options = new ArrayList<>();
        options.add(null);
        options.addAll(totals.keySet());
        for (final String opt : options) {
            TextView chip = text(opt == null ? "全部" : displayName(opt), 13,
                    (opt == null ? recentFilter == null : opt.equals(recentFilter))
                            ? Color.rgb(10, 10, 18) : Color.WHITE, false);
            chip.setGravity(Gravity.CENTER);
            if (opt == null ? recentFilter == null : opt.equals(recentFilter)) {
                GradientDrawable pill = new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{Color.argb(238, 255, 255, 255), Color.argb(224, 226, 232, 248)});
                pill.setCornerRadius(dp(999));
                chip.setBackground(pill);
            } else {
                chip.setBackground(new GlassDrawable(this, 999, 55));
            }
            chip.setPadding(dp(15), dp(8), dp(15), dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8);
            chip.setLayoutParams(lp);
            chip.setClickable(true);
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    recentFilter = opt;
                    refresh();
                }
            });
            recentFilterContainer.addView(chip);
        }
    }

    private void chooseReport() {
        new AlertDialog.Builder(this)
                .setTitle("生成报告图")
                .setItems(new String[]{"本月报告", "今年报告"},
                        new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int which) {
                                shareReport(which == 1);
                            }
                        })
                .show();
    }

    private void manualAddDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(22), dp(8), dp(22), 0);
        final android.widget.EditText deviceInput = new android.widget.EditText(this);
        String last = Store.currentDevice(this);
        deviceInput.setText(last == null ? "" : displayName(last));
        deviceInput.setHint("耳机名（例如 FreeBuds Pro 5）");
        form.addView(deviceInput);
        final android.widget.EditText minutesInput = new android.widget.EditText(this);
        minutesInput.setHint("时长（分钟）");
        minutesInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        form.addView(minutesInput);
        TextView note = text("将按「刚刚结束」补记这一段，适合漏记时补上。", 12, MUTED, false);
        note.setPadding(0, dp(8), 0, 0);
        form.addView(note);
        new AlertDialog.Builder(this)
                .setTitle("手动补记")
                .setView(form)
                .setPositiveButton("补记", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        String device = deviceInput.getText().toString().trim();
                        int minutes;
                        try {
                            minutes = Integer.parseInt(minutesInput.getText().toString().trim());
                        } catch (Exception e) {
                            minutes = 0;
                        }
                        if (device.isEmpty() || minutes <= 0 || minutes > 1440) {
                            Toast.makeText(MainActivity.this,
                                    "填一下耳机名和 1–1440 之间的分钟数", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        long now = System.currentTimeMillis();
                        Store.addManualSession(MainActivity.this, device,
                                now - minutes * 60000L, now);
                        filterSignature = "";
                        refresh();
                        Toast.makeText(MainActivity.this,
                                "已补记 " + device + " " + minutes + " 分钟",
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void importDialog() {
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setHint("把之前备份的 JSON 粘贴到这里");
        input.setMinLines(5);
        input.setGravity(Gravity.TOP);
        new AlertDialog.Builder(this)
                .setTitle("导入备份")
                .setMessage("导入会替换当前全部历史记录，建议先备份一份。")
                .setView(input)
                .setPositiveButton("导入", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        int n = Store.replaceSessionsJson(MainActivity.this,
                                input.getText().toString());
                        if (n < 0) {
                            Toast.makeText(MainActivity.this,
                                    "这段内容不是有效的备份 JSON", Toast.LENGTH_LONG).show();
                        } else {
                            filterSignature = "";
                            refresh();
                            Toast.makeText(MainActivity.this,
                                    "已导入 " + n + " 条记录", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void shareReport(final boolean yearly) {
        try {
            List<Store.Session> sessions = Store.sessions(this);
            long now = System.currentTimeMillis();
            Calendar cal = Calendar.getInstance();
            if (yearly) cal.set(Calendar.MONTH, Calendar.JANUARY);
            cal.set(Calendar.DAY_OF_MONTH, 1);
            cal.set(Calendar.HOUR_OF_DAY, 0);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            long monthStart = cal.getTimeInMillis();
            int daysInMonth = yearly ? 12 : cal.getActualMaximum(Calendar.DAY_OF_MONTH);

            ReportImage.Data d = new ReportImage.Data();
            d.monthLabel = new SimpleDateFormat(yearly ? "yyyy 年" : "yyyy 年 M 月",
                    Locale.CHINA).format(new java.util.Date());
            d.title = yearly ? "我的年度聆听报告" : "我的聆听报告";
            d.totalLabel = yearly ? "今年总聆听" : "本月总聆听";
            d.barsLabel = yearly ? "每月聆听" : "每日聆听";
            d.dailyMinutes = new float[daysInMonth];
            Map<String, Long> byDevice = new LinkedHashMap<>();
            long[] hours = new long[24];
            Calendar hc = Calendar.getInstance();
            for (Store.Session sess : sessions) {
                long c = clipped(sess, monthStart, now);
                if (c <= 0) continue;
                d.totalMs += c;
                d.count++;
                d.longestMs = Math.max(d.longestMs, c);
                Long v = byDevice.get(sess.device);
                byDevice.put(sess.device, (v == null ? 0 : v) + c);
                long from = Math.max(sess.start, monthStart);
                long to = Math.min(sess.end == 0 ? now : sess.end, now);
                while (from < to) {
                    hc.setTimeInMillis(from);
                    int hour = hc.get(Calendar.HOUR_OF_DAY);
                    int dayIdx = yearly ? hc.get(Calendar.MONTH) : hc.get(Calendar.DAY_OF_MONTH) - 1;
                    hc.set(Calendar.MINUTE, 0);
                    hc.set(Calendar.SECOND, 0);
                    hc.set(Calendar.MILLISECOND, 0);
                    long segEnd = Math.min(to, hc.getTimeInMillis() + 3600000L);
                    hours[hour] += segEnd - from;
                    if (dayIdx >= 0 && dayIdx < daysInMonth) {
                        d.dailyMinutes[dayIdx] += (segEnd - from) / 60000f;
                    }
                    from = segEnd;
                }
            }
            d.streak = streakDays(sessions);
            d.peakHour = -1;
            long peakVal = 0;
            for (int i = 0; i < 24; i++) {
                if (hours[i] > peakVal) { peakVal = hours[i]; d.peakHour = i; }
            }
            for (Map.Entry<String, Long> e : byDevice.entrySet()) {
                if (d.topDevice == null || e.getValue() > d.topDeviceMs) {
                    d.topDevice = displayName(e.getKey());
                    d.topDeviceMs = e.getValue();
                }
            }
            android.graphics.Bitmap bmp = ReportImage.create(d);
            android.net.Uri uri = saveBitmapToGallery(bmp);
            if (uri == null) {
                Toast.makeText(this, "报告图生成失败，再试一次", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("image/png");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send, "分享月度聆听报告"));
        } catch (Exception e) {
            Toast.makeText(this, "报告图生成失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private android.net.Uri saveBitmapToGallery(android.graphics.Bitmap bmp) throws Exception {
        String name = "earbud-report-" + System.currentTimeMillis() + ".png";
        if (Build.VERSION.SDK_INT >= 29) {
            android.content.ContentValues values = new android.content.ContentValues();
            values.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name);
            values.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png");
            values.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,
                    "Pictures/Echotime");
            values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 1);
            android.net.Uri uri = getContentResolver().insert(
                    android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) return null;
            java.io.OutputStream out = getContentResolver().openOutputStream(uri);
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
            if (out != null) out.close();
            values.clear();
            values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0);
            getContentResolver().update(uri, values, null, null);
            return uri;
        }
        java.io.File dir = getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES);
        java.io.File file = new java.io.File(dir, name);
        java.io.FileOutputStream out = new java.io.FileOutputStream(file);
        bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
        out.close();
        return android.net.Uri.fromFile(file);
    }

    private int goalHours() {
        return getSharedPreferences("earbud_data", MODE_PRIVATE).getInt("goal_hours", 4);
    }

    private void cycleGoal() {
        int[] options = {2, 4, 6, 8};
        int cur = goalHours();
        int next = options[0];
        for (int i = 0; i < options.length; i++) {
            if (options[i] == cur) next = options[(i + 1) % options.length];
        }
        getSharedPreferences("earbud_data", MODE_PRIVATE)
                .edit().putInt("goal_hours", next).apply();
        Toast.makeText(this, "每日目标设为 " + next + " 小时，圆环按这个进度亮", Toast.LENGTH_SHORT).show();
        refresh();
    }

    private int streakDays(List<Store.Session> sessions) {
        java.util.Set<Long> days = new java.util.HashSet<>();
        for (Store.Session sess : sessions) {
            long t = sess.start;
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(t);
            c.set(Calendar.HOUR_OF_DAY, 0);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            days.add(c.getTimeInMillis());
        }
        long day = Store.startOfToday();
        if (!days.contains(day)) day -= 86400000L;
        int streak = 0;
        while (days.contains(day)) {
            streak++;
            day -= 86400000L;
        }
        return streak;
    }

    private void cycleTheme() {
        int cur = getSharedPreferences("earbud_data", MODE_PRIVATE)
                .getInt("theme_palette", 0);
        int next = (cur + 1) % 7;
        getSharedPreferences("earbud_data", MODE_PRIVATE)
                .edit().putInt("theme_palette", next).apply();
        aurora.setPalette(next);
        String[] names = {"紫夜", "青冥", "落日", "墨绿", "圣诞夜", "雪夜", "跨年夜"};
        Toast.makeText(this, "主题：" + names[next], Toast.LENGTH_SHORT).show();
    }

    private void toggleRestReminder() {
        boolean on = getSharedPreferences("earbud_data", MODE_PRIVATE)
                .getBoolean("rest_reminder", true);
        getSharedPreferences("earbud_data", MODE_PRIVATE)
                .edit().putBoolean("rest_reminder", !on).apply();
        Toast.makeText(this, !on ? "休息提醒已开：连续听满 2 小时会提醒你"
                : "休息提醒已关", Toast.LENGTH_SHORT).show();
        refresh();
    }

    private void shareWeeklySummary() {
        List<Store.Session> sessions = Store.sessions(this);
        long now = System.currentTimeMillis();
        long weekStart = Store.startOfToday() - 6L * 86400000L;
        long total = 0;
        int count = 0;
        long longest = 0;
        Map<String, Long> byDevice = new LinkedHashMap<>();
        for (Store.Session sess : sessions) {
            long c = clipped(sess, weekStart, now);
            if (c > 0) {
                total += c;
                count++;
                longest = Math.max(longest, c);
                Long v = byDevice.get(sess.device);
                byDevice.put(sess.device, (v == null ? 0 : v) + c);
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("🎧 我的本周耳机小结\n");
        sb.append("总聆听：").append(fmtHM(total)).append(" · ").append(count).append(" 次\n");
        sb.append("最长一次：").append(fmtHM(longest)).append("\n");
        sb.append("连续聆听：").append(streakDays(sessions)).append(" 天\n");
        for (Map.Entry<String, Long> e : byDevice.entrySet()) {
            sb.append("· ").append(e.getKey()).append("：").append(fmtHM(e.getValue())).append("\n");
        }
        sb.append("— 来自「Echotime」");
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, sb.toString());
        startActivity(Intent.createChooser(send, "分享本周小结"));
    }

    private void backupJson() {
        String json = getSharedPreferences("earbud_data", MODE_PRIVATE)
                .getString("sessions", "[]");
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "Echotime数据备份");
        send.putExtra(Intent.EXTRA_TEXT, json);
        startActivity(Intent.createChooser(send, "备份耳机数据"));
    }

    private void showDeviceDetail(String device) {
        List<Store.Session> sessions = Store.sessions(this);
        long now = System.currentTimeMillis();
        long total = 0;
        int count = 0;
        long longest = 0;
        long first = Long.MAX_VALUE;
        long last = 0;
        for (Store.Session sess : sessions) {
            if (!device.equals(sess.device)) continue;
            long e = sess.end == 0 ? now : sess.end;
            total += Math.max(0, e - sess.start);
            count++;
            longest = Math.max(longest, e - sess.start);
            first = Math.min(first, sess.start);
            last = Math.max(last, e);
        }
        org.json.JSONObject devActive = Store.activeStats(this)
                .optJSONObject("devices") == null ? null
                : Store.activeStats(this).optJSONObject("devices").optJSONObject(device);
        long activeMedia = devActive == null ? 0 : devActive.optLong("media");
        long activeCall = devActive == null ? 0 : devActive.optLong("call");
        long companion = first == Long.MAX_VALUE ? 1
                : (Store.startOfToday() - startOfDay(first)) / 86400000L + 1;
        String msg = "累计连接：" + fmtHM(total) + "\n"
                + "实际出声：媒体 " + fmtHM(activeMedia) + " · 通话 " + fmtHM(activeCall)
                + "（采样估算）\n"
                + "陪伴 " + companion + " 天 · 日均连接 "
                + fmtHM(total / Math.max(1, companion)) + "\n"
                + "使用次数：" + count + " 次\n"
                + "平均每次：" + (count == 0 ? "0min" : fmtHM(total / count)) + "\n"
                + "最长一次：" + fmtHM(longest) + "\n"
                + "第一次：" + (first == Long.MAX_VALUE ? "—" : Store.fmtTime(first)) + "\n"
                + "最近一次：" + (last == 0 ? "—" : Store.fmtTime(last));
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(displayName(device))
                .setMessage(msg)
                .setPositiveButton("好", null);
        final java.util.Set<String> others = new java.util.LinkedHashSet<>();
        for (Store.Session sess : sessions) {
            if (!device.equals(sess.device)) others.add(sess.device);
        }
        if (!others.isEmpty()) {
            builder.setNeutralButton("合并到其他设备…",
                    new android.content.DialogInterface.OnClickListener() {
                        public void onClick(android.content.DialogInterface d, int w) {
                            mergeDialog(device, new ArrayList<>(others));
                        }
                    });
        }
        builder.show();
    }

    private void updateTimeFilterChips() {
        String sig = String.valueOf(timeFilter);
        if (sig.equals(timeFilterSignature)) return;
        timeFilterSignature = sig;
        timeFilterContainer.removeAllViews();
        String[] labels = {"全部时间", "本周", "本月"};
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView chip = text(labels[i], 13,
                    timeFilter == idx ? Color.rgb(10, 10, 18) : Color.WHITE, false);
            chip.setGravity(Gravity.CENTER);
            if (timeFilter == idx) {
                GradientDrawable pill = new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{Color.argb(238, 255, 255, 255),
                                Color.argb(224, 226, 232, 248)});
                pill.setCornerRadius(dp(999));
                chip.setBackground(pill);
            } else {
                chip.setBackground(new GlassDrawable(this, 999, 55));
            }
            chip.setPadding(dp(15), dp(8), dp(15), dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8);
            chip.setLayoutParams(lp);
            chip.setClickable(true);
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    timeFilter = idx;
                    refresh();
                }
            });
            timeFilterContainer.addView(chip);
        }
    }

    private void cycleRestThreshold() {
        int[] options = {60, 90, 120, 180};
        int cur = getSharedPreferences("earbud_data", MODE_PRIVATE)
                .getInt("rest_threshold_min", 120);
        int next = options[0];
        for (int i = 0; i < options.length; i++) {
            if (options[i] == cur) next = options[(i + 1) % options.length];
        }
        getSharedPreferences("earbud_data", MODE_PRIVATE)
                .edit().putInt("rest_threshold_min", next).apply();
        // rest reminder master switch follows the threshold choice
        getSharedPreferences("earbud_data", MODE_PRIVATE)
                .edit().putBoolean("rest_reminder", true).apply();
        Toast.makeText(this, "连续听满 " + next + " 分钟会提醒你休息",
                Toast.LENGTH_SHORT).show();
        refresh();
    }

    private void togglePref(String key, boolean def, String label) {
        boolean cur = getSharedPreferences("earbud_data", MODE_PRIVATE)
                .getBoolean(key, def);
        getSharedPreferences("earbud_data", MODE_PRIVATE)
                .edit().putBoolean(key, !cur).apply();
        Toast.makeText(this, label + (!cur ? "已开" : "已关"), Toast.LENGTH_SHORT).show();
        refresh();
    }

    private void mergeDialog(final String from, final List<String> targets) {
        String[] names = new String[targets.size()];
        for (int i = 0; i < targets.size(); i++) names[i] = displayName(targets.get(i));
        new AlertDialog.Builder(this)
                .setTitle("把「" + displayName(from) + "」合并到")
                .setMessage("合并后两台设备的历史记录会算在一起，此操作不可撤销。")
                .setItems(names, new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        int n = Store.mergeDevices(MainActivity.this,
                                from, targets.get(which));
                        filterSignature = "";
                        refresh();
                        Toast.makeText(MainActivity.this,
                                "已合并 " + n + " 条记录到 " + displayName(targets.get(which)),
                                Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void diagnosisDialog() {
        StringBuilder sb = new StringBuilder();
        boolean monitoring = Store.isMonitoring(this) && !Store.isUserPaused(this);
        sb.append(monitoring && MonitorService.running
                ? "✓ 后台监测运行中\n" : "⚠ 后台监测未运行（打开应用会自动恢复）\n");
        if (Build.VERSION.SDK_INT >= 31) {
            boolean bt = checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                    == PackageManager.PERMISSION_GRANTED;
            sb.append(bt ? "✓ 蓝牙权限已授予（可识别耳机名）\n"
                    : "⚠ 蓝牙权限未授予，耳机名可能显示为通用名\n");
        }
        if (Build.VERSION.SDK_INT >= 33) {
            boolean notif = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
            sb.append(notif ? "✓ 通知权限已授予\n"
                    : "⚠ 通知权限未授予，提醒可能看不到\n");
        }
        try {
            android.os.PowerManager pm = (android.os.PowerManager)
                    getSystemService(POWER_SERVICE);
            boolean exempt = pm != null
                    && pm.isIgnoringBatteryOptimizations(getPackageName());
            sb.append(exempt ? "✓ 电池优化已豁免，后台不易被杀\n"
                    : "⚠ 未豁免电池优化：建议在系统设置把本应用电池设为「不限制」并允许自启动\n");
        } catch (Exception ignored) {
        }
        int[] counts = Store.integrityCounts(this);
        sb.append("数据完整性：共 ").append(counts[0]).append(" 条记录");
        if (counts[1] == 0 && counts[2] == 0) sb.append("，无重叠、无无效 ✓\n");
        else sb.append("，重叠 ").append(counts[1]).append(" 处、无效 ")
                .append(counts[2]).append(" 条（可用数据修复）\n");
        List<String> log = Store.eventLogLines(this);
        sb.append("最近事件：").append(log.isEmpty() ? "暂无" : log.get(0)).append("\n");
        sb.append("系统：Android ").append(Build.VERSION.RELEASE)
                .append(" · ").append(Build.BRAND).append(" ").append(Build.MODEL).append("\n");
        sb.append("\n说明：连接时长由系统音频设备事件记录；实际出声时长每 5 秒采样估算，"
                + "媒体/通话按音频模式区分；音量为百分比而非分贝。无法确认的状态不会计入统计。");
        new AlertDialog.Builder(this)
                .setTitle("智能监测诊断")
                .setMessage(sb.toString())
                .setPositiveButton("知道了", null)
                .setNeutralButton("修复数据", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        repairAction();
                    }
                })
                .show();
    }

    private void logDialog() {
        List<String> lines = Store.eventLogLines(this);
        String text = lines.isEmpty() ? "暂无事件。连接/断开耳机、提醒、修复等都会记录在这里。"
                : android.text.TextUtils.join("\n", lines);
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(13);
        tv.setPadding(dp(22), dp(14), dp(22), dp(14));
        tv.setLineSpacing(0, 1.4f);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(tv);
        new AlertDialog.Builder(this)
                .setTitle("监测事件日志")
                .setView(scroll)
                .setPositiveButton("关闭", null)
                .show();
    }

    private void repairAction() {
        String report = Store.repairData(this);
        filterSignature = "";
        refresh();
        new AlertDialog.Builder(this)
                .setTitle("数据修复")
                .setMessage(report)
                .setPositiveButton("好", null)
                .show();
    }

    private void rootDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Root 增强模块（预留）")
                .setMessage("当前状态：未启用，也不需要启用。\n\n"
                        + "Echotime的全部核心功能——连接监测、实际出声采样、统计、提醒、"
                        + "诊断与备份——都无需 Root、无需联网、数据只存本机。\n\n"
                        + "这里预留给未来的可选增强（例如更细的音频路由信息）。"
                        + "即使将来提供，也会是可选项，不影响无 Root 使用。")
                .setPositiveButton("知道了", null)
                .show();
    }

    private void toggleHideRecents() {
        boolean hide = !isHideRecents();
        getSharedPreferences("earbud_data", MODE_PRIVATE)
                .edit().putBoolean("hide_recents", hide).apply();
        applyExcludeFromRecents(hide);
        refresh();
        if (hide) {
            Toast.makeText(this, "已从后台列表隐藏，记录还在运行；点桌面图标可回来",
                    Toast.LENGTH_LONG).show();
            moveTaskToBack(true);
        } else {
            Toast.makeText(this, "已取消隐藏", Toast.LENGTH_SHORT).show();
        }
    }

    private void togglePause() {
        if (Store.isUserPaused(this)) {
            Store.setUserPaused(this, false);
            requestNeededPermissions();
            startMonitoring();
            Toast.makeText(this, "已恢复全自动记录", Toast.LENGTH_SHORT).show();
        } else {
            Store.setUserPaused(this, true);
            Store.setMonitoring(this, false);
            stopService(new Intent(this, MonitorService.class));
            Store.closeCurrent(this, System.currentTimeMillis());
            Toast.makeText(this, "已暂停，恢复前不会记录", Toast.LENGTH_SHORT).show();
        }
        refresh();
    }

    private void requestNeededPermissions() {
        if (Build.VERSION.SDK_INT < 23) return;
        List<String> need = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 1);
    }

    private void exportCsv() {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "Echotime · 使用时长记录");
        send.putExtra(Intent.EXTRA_TEXT, Store.exportCsv(this));
        startActivity(Intent.createChooser(send, "导出耳机记录"));
    }

    private void confirmClear() {
        new AlertDialog.Builder(this)
                .setTitle("清空历史记录？")
                .setMessage("已累计的时长和明细都会被删掉，正在进行的这次不受影响。")
                .setPositiveButton("清空", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        Store.clearAll(MainActivity.this);
                        refresh();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }
}
