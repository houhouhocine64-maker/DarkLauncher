package com.houhou.dark;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.media.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.TextView;
import java.io.File;
import java.util.Calendar;

public class Adhan extends Service {
  Handler h = new Handler(Looper.getMainLooper());
  MediaPlayer player; View screen; AudioManager audio; boolean paused;
  final AudioManager.OnAudioFocusChangeListener focus = c -> {};

  static PendingIntent pending(Context c, int id, String name) {
    Intent i = new Intent(c, Adhan.class).putExtra("name", name);
    int f = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
    return Build.VERSION.SDK_INT >= 26 ? PendingIntent.getForegroundService(c, id, i, f) : PendingIntent.getService(c, id, i, f);
  }

  static void schedule(Context c, int id, Calendar day, String time, String name) {
    Calendar t = (Calendar)day.clone();
    t.set(Calendar.HOUR_OF_DAY, Integer.parseInt(time.substring(0, 2)));
    t.set(Calendar.MINUTE, Integer.parseInt(time.substring(3, 5)));
    t.set(Calendar.SECOND, 0);
    if (t.getTimeInMillis() <= System.currentTimeMillis()) return;
    PendingIntent p = pending(c, id, name);
    c.getSystemService(AlarmManager.class).setAlarmClock(new AlarmManager.AlarmClockInfo(t.getTimeInMillis(), p), p);
  }

  static void cancel(Context c) { for (int i = 0; i < 10; i++) c.getSystemService(AlarmManager.class).cancel(pending(c, i, "")); }

  @Override public IBinder onBind(Intent i) { return null; }

  @Override public int onStartCommand(Intent i, int flags, int id) {
    if (Build.VERSION.SDK_INT >= 26) {
      getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("adhan", "Adhan", NotificationManager.IMPORTANCE_LOW));
      startForeground(1, new Notification.Builder(this, "adhan").setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("Adhan").build());
    }
    if (player != null) return START_NOT_STICKY;
    audio = getSystemService(AudioManager.class);
    paused = audio.isMusicActive();
    if (paused) key(KeyEvent.KEYCODE_MEDIA_PAUSE);
    audio.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
    String key = i == null ? null : i.getStringExtra("name");
    File sd = Environment.getExternalStorageDirectory();
    File f = Main.find(new File(sd, "DarkLauncher/Music"), "mp3|m4a|ogg|wav|aac|flac");
    if (f == null) f = Main.find(new File(sd, "Music/DarkLauncher"), "mp3|m4a|ogg|wav|aac|flac");
    String text = Main.L(this, "الله أكبر", "Allahu Akbar", "Allahou Akbar") + "\n" + (key == null ? Main.L(this, "تجربة", "Test", "Essai") : Main.prayer(this, key));
    if (f == null) text += "\n" + Main.L(this, "لم أجد ملف الصوت", "Sound file not found", "Fichier audio introuvable");
    cover(text);
    try {
      player = new MediaPlayer();
      if (f != null) player.setDataSource(f.getPath()); else player.setDataSource(this, Settings.System.DEFAULT_NOTIFICATION_URI);
      player.prepare(); player.setOnCompletionListener(m -> stopSelf()); player.start();
      h.postDelayed(this::stopSelf, 60000);
    } catch (Exception e) { h.postDelayed(this::stopSelf, 8000); }
    return START_NOT_STICKY;
  }

  void key(int code) {
    audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
    audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
  }

  void cover(String s) {
    if (!Settings.canDrawOverlays(this)) return;
    TextView v = new TextView(this) {
      @Override public boolean dispatchKeyEvent(KeyEvent e) { if (e.getAction() == KeyEvent.ACTION_UP) stopSelf(); return true; }
    };
    v.setText(s); v.setTextSize(40); v.setTextColor(Color.WHITE); v.setGravity(Gravity.CENTER); v.setBackgroundColor(0xF007080A); v.setFocusable(true);
    getSystemService(WindowManager.class).addView(v, new WindowManager.LayoutParams(-1, -1, Build.VERSION.SDK_INT >= 26 ? 2038 : 2003, 0, PixelFormat.TRANSLUCENT));
    screen = v; v.requestFocus();
  }

  @Override public void onDestroy() {
    h.removeCallbacksAndMessages(null);
    if (player != null) player.release();
    if (screen != null) getSystemService(WindowManager.class).removeView(screen);
    if (audio != null) { audio.abandonAudioFocus(focus); if (paused) key(KeyEvent.KEYCODE_MEDIA_PLAY); }
  }
}
