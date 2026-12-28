package com.example.batteryalarm;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private TextView batteryText, stateText, thresholdText, monitorText;
    private SeekBar seekBar;
    private boolean receiverRegistered = false;

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            int pct = scale > 0 ? Math.round(level * 100f / scale) : level;
            boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL;
            batteryText.setText(pct + "%");
            stateText.setText(charging ? "正在充电" : "未在充电");
            updateMonitorText();
        }
    };

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(BatteryMonitorService.PREFS, MODE_PRIVATE);
        buildUi();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 100);
        }
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(28), dp(24), dp(24));
        root.setBackgroundColor(0xFFF7F8FA);
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView title = text("充电管家", 28, 0xFF17211B, true);
        root.addView(title, matchWrap());
        TextView subtitle = text("Battery Alarm · 充到指定电量就提醒", 14, 0xFF68736B, false);
        LinearLayout.LayoutParams subLp = matchWrap(); subLp.topMargin = dp(8); root.addView(subtitle, subLp);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        panel.setPadding(dp(20), dp(26), dp(20), dp(26));
        panel.setBackground(roundBg(0xFFFFFFFF, dp(22)));
        LinearLayout.LayoutParams panelLp = matchWrap(); panelLp.topMargin = dp(32); root.addView(panel, panelLp);
        batteryText = text("--%", 54, 0xFF16A34A, true); batteryText.setGravity(Gravity.CENTER);
        panel.addView(batteryText, matchWrap());
        stateText = text("正在读取电池状态…", 15, 0xFF68736B, false); stateText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams stateLp = matchWrap(); stateLp.topMargin = dp(8); panel.addView(stateText, stateLp);

        TextView settingTitle = text("提醒阈值", 18, 0xFF17211B, true);
        LinearLayout.LayoutParams stLp = matchWrap(); stLp.topMargin = dp(30); root.addView(settingTitle, stLp);
        thresholdText = text("80%", 22, 0xFF16A34A, true);
        LinearLayout.LayoutParams thLp = matchWrap(); thLp.topMargin = dp(8); root.addView(thresholdText, thLp);
        seekBar = new SeekBar(this); seekBar.setMax(40); seekBar.setProgress(prefs.getInt(BatteryMonitorService.KEY_THRESHOLD, 80) - 60);
        LinearLayout.LayoutParams seekLp = matchWrap(); seekLp.topMargin = dp(8); root.addView(seekBar, seekLp);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int value = progress + 60; thresholdText.setText(value + "%");
                if (fromUser) prefs.edit().putInt(BatteryMonitorService.KEY_THRESHOLD, value).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        TextView range = text("60%                                      100%", 12, 0xFF89928B, false);
        root.addView(range, matchWrap());

        Button start = new Button(this); start.setText("开启 80% 充电提醒"); start.setTextSize(16); start.setAllCaps(false);
        start.setTextColor(0xFFFFFFFF); start.setBackground(roundBg(0xFF16A34A, dp(16)));
        LinearLayout.LayoutParams btnLp = matchWrap(); btnLp.topMargin = dp(30); root.addView(start, btnLp);
        start.setOnClickListener(v -> {
            prefs.edit().putBoolean(BatteryMonitorService.KEY_ACTIVE, true).apply();
            Intent service = new Intent(this, BatteryMonitorService.class).setAction(BatteryMonitorService.ACTION_START);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(service); else startService(service);
            updateMonitorText();
        });

        Button stop = new Button(this); stop.setText("关闭监测"); stop.setTextAllCaps(false);
        LinearLayout.LayoutParams stopLp = matchWrap(); stopLp.topMargin = dp(8); root.addView(stop, stopLp);
        stop.setOnClickListener(v -> { prefs.edit().putBoolean(BatteryMonitorService.KEY_ACTIVE, false).apply(); stopService(new Intent(this, BatteryMonitorService.class)); updateMonitorText(); });

        monitorText = text("", 13, 0xFF68736B, false); monitorText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams infoLp = matchWrap(); infoLp.topMargin = dp(18); root.addView(monitorText, infoLp);
        TextView note = text("使用提示：开启监测后，请保持应用通知权限开启。部分手机管家可能会限制后台运行，请将本应用加入允许后台运行/自启动名单。", 12, 0xFF7B847D, false);
        LinearLayout.LayoutParams noteLp = matchWrap(); noteLp.topMargin = dp(22); root.addView(note, noteLp);
        setContentView(root);
        updateMonitorText();
    }

    private void updateMonitorText() {
        if (monitorText == null || prefs == null) return;
        boolean active = prefs.getBoolean(BatteryMonitorService.KEY_ACTIVE, false);
        monitorText.setText(active ? "监测已开启 · 达到阈值后响铃并振动" : "监测尚未开启");
    }

    @Override protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent sticky = registerReceiver(batteryReceiver, f);
        receiverRegistered = true;
        if (sticky != null) batteryReceiver.onReceive(this, sticky);
        updateMonitorText();
    }
    @Override protected void onPause() { super.onPause(); if (receiverRegistered) { unregisterReceiver(batteryReceiver); receiverRegistered = false; } }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD); return t;
    }
    private LinearLayout.LayoutParams matchWrap() { return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT); }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private android.graphics.drawable.GradientDrawable roundBg(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable(); d.setColor(color); d.setCornerRadius(radius); return d;
    }
}
