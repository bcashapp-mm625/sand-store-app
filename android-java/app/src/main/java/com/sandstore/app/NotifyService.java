package com.sandstore.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

public class NotifyService extends Service {
    static final String CH = "sand_alerts";
    static final String FEED = "https://sand-api-bcashapp-mm625.vercel.app/api/app/notifications";
    private Handler h = new Handler(Looper.getMainLooper());
    private boolean running = false;
    static volatile boolean active = false;
    static volatile long lastActive = 0;

    private final Runnable tick = new Runnable() {
        public void run() {
            new Thread(new Runnable() { public void run() { poll(); } }).start();
            h.postDelayed(this, interval());
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        channel();
        startForeground(1, serviceNote());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!running) { running = true; h.post(tick); }
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent i) { return null; }

    // fast while he is using the app, slower once it has been idle a while
    private long interval() {
        long now = System.currentTimeMillis();
        if (active || (lastActive > 0 && now - lastActive < 300000)) return 60000;
        return 300000;
    }

    @Override
    public void onDestroy() {
        running = false;
        h.removeCallbacks(tick);
        super.onDestroy();
    }

    private void channel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel c = new NotificationChannel(CH, "إشعارات سند", NotificationManager.IMPORTANCE_HIGH);
        c.setDescription("إشعارات المتجر والعروض والطلبات");
        c.enableVibration(true);
        c.setShowBadge(true);
        nm.createNotificationChannel(c);
    }

    private static String sev(String s) {
        if ("danger".equals(s) || "alarm".equals(s) || "calm".equals(s)) return s;
        return "calm";
    }

    private static String snd(String s) {
        if ("chime".equals(s) || "bell".equals(s) || "alarm".equals(s)) return s;
        return "default";
    }

    private static int sevColor(String s) {
        if ("danger".equals(s)) return Color.parseColor("#DC2626");
        if ("alarm".equals(s)) return Color.parseColor("#F59E0B");
        return Color.parseColor("#16A34A");
    }

    private static long[] sevVibe(String s) {
        if ("danger".equals(s)) return new long[]{0, 1400, 250, 1400, 250, 2200, 250, 1400};
        if ("alarm".equals(s)) return new long[]{0, 900, 220, 900, 220, 900};
        return new long[]{0, 350};
    }

    private static String sevLabel(String s) {
        if ("danger".equals(s)) return "إشعارات خطر";
        if ("alarm".equals(s)) return "إشعارات إنذار";
        return "إشعارات هادئة";
    }

    private static String sndLabel(String s) {
        if ("chime".equals(s)) return "رنة لطيفة";
        if ("bell".equals(s)) return "جرس";
        if ("alarm".equals(s)) return "إنذار قوي";
        return "صوت النظام";
    }

    private String chanId(String severity, String sound) {
        return "sand_" + severity + "_" + sound;
    }

    private Uri soundUri(String sound) {
        if ("default".equals(sound)) return Settings.System.DEFAULT_NOTIFICATION_URI;
        int id = "chime".equals(sound) ? R.raw.chime : "bell".equals(sound) ? R.raw.bell : R.raw.alarm;
        return Uri.parse("android.resource://" + getPackageName() + "/" + id);
    }

    // One channel per severity + sound, so the owner can pick both from the dashboard.
    private String ensureChannel(String severity, String sound) {
        String id = chanId(severity, sound);
        if (Build.VERSION.SDK_INT < 26) return id;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(id) != null) return id;
        NotificationChannel c = new NotificationChannel(id, sevLabel(severity) + " — " + sndLabel(sound), NotificationManager.IMPORTANCE_HIGH);
        c.setDescription("إشعارات " + sevLabel(severity) + " بصوت " + sndLabel(sound));
        c.enableVibration(true);
        c.setVibrationPattern(sevVibe(severity));
        c.enableLights(true);
        c.setLightColor(sevColor(severity));
        c.setShowBadge(true);
        AudioAttributes aa = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build();
        c.setSound(soundUri(sound), aa);
        nm.createNotificationChannel(c);
        return id;
    }

    private Notification serviceNote() {
        Intent i = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        b.setContentTitle("سند").setContentText("بيستقبل إشعارات المتجر").setSmallIcon(R.mipmap.ic_launcher)
         .setContentIntent(pi).setOngoing(true);
        return b.build();
    }

    private void poll() {
        HttpURLConnection c = null;
        try {
            SharedPreferences sp = getSharedPreferences("sand", MODE_PRIVATE);
            String since = sp.getString("since", "");
            String url = FEED + (since.isEmpty() ? "" : "?since=" + URLEncoder.encode(since, "UTF-8"));
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(10000);
            c.setRequestProperty("Cache-Control", "no-cache");
            if (c.getResponseCode() != 200) return;
            BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
            r.close();
            JSONObject o = new JSONObject(sb.toString());
            JSONArray items = o.optJSONArray("items");
            if (items == null || items.length() == 0) return;
            boolean first = since.isEmpty();
            String newest = since;
            for (int i = items.length() - 1; i >= 0; i--) {
                JSONObject it = items.getJSONObject(i);
                String at = it.optString("created_at", "");
                if (at.compareTo(newest) > 0) newest = at;
                if (!first) show(it.optString("title", "سند"), it.optString("body", ""), it.optInt("id", 0),
                                 sev(it.optString("severity", "calm")), snd(it.optString("sound", "default")));
            }
            sp.edit().putString("since", newest).apply();
        } catch (Exception e) {
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private void show(String title, String body, int id, String severity, String sound) {
        Intent i = new Intent(this, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, id, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String ch = ensureChannel(severity, sound);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, ch) : new Notification.Builder(this);
        b.setContentTitle(title).setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body))
         .setSmallIcon(R.mipmap.ic_launcher).setAutoCancel(true).setContentIntent(pi)
         .setColor(sevColor(severity)).setColorized("danger".equals(severity))
         .setPriority(Notification.PRIORITY_MAX).setCategory("danger".equals(severity) ? Notification.CATEGORY_ALARM : Notification.CATEGORY_MESSAGE);
        if (Build.VERSION.SDK_INT < 26) {
            b.setDefaults(Notification.DEFAULT_ALL).setVibrate(sevVibe(severity)).setSound(soundUri(sound)).setLights(sevColor(severity), 800, 800);
        }
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.notify(1000 + id, b.build());
    }
}
