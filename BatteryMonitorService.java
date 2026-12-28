package com.example.batteryalarm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.IBinder;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

public class BatteryMonitorService extends Service {
    public static final String PREFS = "battery_alarm_prefs";
    public static final String KEY_THRESHOLD = "threshold";
    public static final String KEY_ACTIVE = "active";
    private static final String CHANNEL_MONITOR = "battery_monitor";
    private static final String CHANNEL_ALARM = "battery_alarm";
    private static final int NOTIFICATION_ID = 701;
    private SharedPreferences prefs;
    private MediaPlayer player;
    private Vibrator vibrator;
    private boolean receiverRegistered = false;
    private boolean alertedThisSession = false;
    private boolean wasCharging = false;
    private Intent latestBatteryIntent;

    public static final String ACTION_START = "com.example.batteryalarm.START";
    public static final String ACTION_STOP_ALARM = "com.example.batteryalarm.STOP_ALARM";

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { if (intent != null) { latestBatteryIntent = intent; evaluate(intent); } }
    };

    @Override public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        createChannels();
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent sticky = registerReceiver(batteryReceiver, filter);
        receiverRegistered = true;
        if (sticky != null) { latestBatteryIntent = sticky; evaluate(sticky); }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP_ALARM.equals(intent.getAction())) {
            stopAlarm();
            return START_STICKY;
        }
        prefs.edit().putBoolean(KEY_ACTIVE, true).apply();
        startForeground(NOTIFICATION_ID, monitorNotification("正在监测电量，达到 " + prefs.getInt(KEY_THRESHOLD, 80) + "% 时提醒"));
        if (latestBatteryIntent != null) evaluate(latestBatteryIntent);
        return START_STICKY;
    }

    private void evaluate(Intent intent) {
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int pct = scale > 0 ? Math.round(level * 100f / scale) : level;
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL;
        if (!charging) {
            if (wasCharging || alertedThisSession) stopAlarm();
            alertedThisSession = false;
        } else if (!wasCharging) {
            alertedThisSession = false;
        }
        wasCharging = charging;
        if (charging && pct >= prefs.getInt(KEY_THRESHOLD, 80) && !alertedThisSession && prefs.getBoolean(KEY_ACTIVE, false)) {
            alertedThisSession = true;
            startAlarm(pct);
        }
    }

    private void startAlarm(int pct) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.notify(NOTIFICATION_ID + 1, alarmNotification(pct));
        try {
            android.net.Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            player.setDataSource(this, uri);
            player.setLooping(true);
            player.prepare();
            player.start();
        } catch (Exception ignored) { stopPlayer(); }
        try {
            if (Build.VERSION.SDK_INT >= 31) vibrator = ((VibratorManager) getSystemService(VIBRATOR_MANAGER_SERVICE)).getDefaultVibrator();
            else vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator != null && vibrator.hasVibrator()) {
                long[] pattern = {0, 700, 350, 700, 350};
                if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0)); else vibrator.vibrate(pattern, 0);
            }
        } catch (Exception ignored) {}
        nm.notify(NOTIFICATION_ID, monitorNotification("已达到 " + pct + "% · 正在响铃，点击通知停止"));
    }

    private void stopAlarm() {
        stopPlayer();
        if (vibrator != null) vibrator.cancel();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.cancel(NOTIFICATION_ID + 1);
        if (prefs != null && prefs.getBoolean(KEY_ACTIVE, false)) nm.notify(NOTIFICATION_ID, monitorNotification("监测中 · 本轮提醒已触发"));
    }
    private void stopPlayer() { try { if (player != null) { if (player.isPlaying()) player.stop(); player.release(); } } catch (Exception ignored) {} player = null; }

    private Notification monitorNotification(String message) {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 1, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL_MONITOR)
                .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
                .setContentTitle("充电管家正在运行")
                .setContentText(message)
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }

    private Notification alarmNotification(int pct) {
        Intent stop = new Intent(this, BatteryMonitorService.class).setAction(ACTION_STOP_ALARM);
        PendingIntent stopPi = PendingIntent.getService(this, 2, stop, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(this, 3, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL_ALARM)
                .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
                .setContentTitle("电量已达到 " + pct + "%")
                .setContentText("请拔掉充电器 · 闹钟正在响")
                .setContentIntent(openPi)
                .setCategory(Notification.CATEGORY_ALARM)
                .setPriority(Notification.PRIORITY_MAX)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "停止闹钟", stopPi).build())
                .build();
    }

    private void createChannels() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel monitor = new NotificationChannel(CHANNEL_MONITOR, "电量监测", NotificationManager.IMPORTANCE_LOW);
            monitor.setDescription("保持充电电量监测服务运行"); nm.createNotificationChannel(monitor);
            NotificationChannel alarm = new NotificationChannel(CHANNEL_ALARM, "80% 充电闹钟", NotificationManager.IMPORTANCE_HIGH);
            alarm.setDescription("达到设定电量时发出提醒"); alarm.enableVibration(true); alarm.setVibrationPattern(new long[]{0,700,350,700,350}); nm.createNotificationChannel(alarm);
        }
    }

    @Override public void onDestroy() {
        prefs.edit().putBoolean(KEY_ACTIVE, false).apply();
        stopAlarm();
        if (receiverRegistered) { unregisterReceiver(batteryReceiver); receiverRegistered = false; }
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
