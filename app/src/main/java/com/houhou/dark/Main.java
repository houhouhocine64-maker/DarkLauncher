package com.houhou.dark;

import android.animation.ValueAnimator;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class Main extends Activity {
  static final int BASE = 0xFF07080A;
  SharedPreferences p; PackageManager pm; Handler h = new Handler(Looper.getMainLooper());
  FrameLayout root; ImageView image; VideoView video; View dim;
  LinearLayout row; TextView clock, info, label;
  int color = BASE; String prayerText = "", weatherText = "";
  JSONObject timings;
  static final String[] PRAYERS = {"Fajr","Dhuhr","Asr","Maghrib","Isha"}, AR = {"الفجر","الظهر","العصر","المغرب","العشاء"};

  int dp(int v) { return (int)(v * getResources().getDisplayMetrics().density); }

  @Override public void onCreate(Bundle b) {
    super.onCreate(b);
    p = getSharedPreferences("s", 0); pm = getPackageManager();
    requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, 2);
    root = new FrameLayout(this);
    root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
    image = new ImageView(this); image.setScaleType(ImageView.ScaleType.CENTER_CROP);
    video = new VideoView(this); video.setFocusable(false);
    video.setOnPreparedListener(m -> { m.setLooping(true); m.setVolume(0, 0); });
    video.setOnErrorListener((m, a, c) -> { video.setVisibility(View.GONE); return true; });
    dim = new View(this);
    root.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
    root.addView(image, -1, -1); root.addView(dim, -1, -1);

    LinearLayout top = new LinearLayout(this); top.setOrientation(LinearLayout.VERTICAL);
    LinearLayout bar = new LinearLayout(this); bar.setGravity(Gravity.CENTER_VERTICAL);
    clock = text(24); bar.addView(clock);
    clock.setTextSize(p.getInt("clock", 24));
    button(bar, "⚙", v -> settings());
    button(bar, "🛠", v -> open(new Intent(Settings.ACTION_SETTINGS)));
    button(bar, "📶", v -> open(new Intent(Settings.ACTION_WIFI_SETTINGS)));
    button(bar, "🎤", v -> voice());
    info = text(15);
    top.addView(bar); top.addView(info);
    FrameLayout.LayoutParams t = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.LEFT);
    t.setMargins(dp(32), dp(24), 0, 0); root.addView(top, t);

    LinearLayout bottom = new LinearLayout(this); bottom.setOrientation(LinearLayout.VERTICAL);
    HorizontalScrollView sc = new HorizontalScrollView(this);
    sc.setHorizontalScrollBarEnabled(false); sc.setClipChildren(false); sc.setFillViewport(true);
    row = new LinearLayout(this); row.setGravity(Gravity.CENTER); row.setClipChildren(false);
    row.setPadding(dp(32), dp(16), dp(32), dp(16)); sc.addView(row);
    bottom.addView(sc);
    root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
    setContentView(root);
  }

  @Override protected void onResume() { super.onResume(); dir().mkdirs(); new File(dir(), "Music").mkdirs(); clock.setTextSize(p.getInt("clock", 24)); background(); apps(0); tick.run(); net(); }
  File dir() { return new File(Environment.getExternalStorageDirectory(), "DarkLauncher"); }
  @Override public void onRequestPermissionsResult(int q, String[] a, int[] g) { dir().mkdirs(); new File(dir(), "Music").mkdirs(); background(); }
  @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); video.stopPlayback(); }
  @Override public void onBackPressed() {}

  TextView text(int size) { TextView v = new TextView(this); v.setTextSize(size); v.setTextColor(Color.WHITE); v.setShadowLayer(6, 0, 2, Color.BLACK); return v; }

  GradientDrawable shape(int fill, boolean ring) {
    GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.RECTANGLE); g.setCornerRadius(dp(100));
    g.setColor(fill); if (ring) g.setStroke(dp(3), Color.WHITE); return g;
  }

  void button(ViewGroup parent, String s, View.OnClickListener c) {
    TextView v = text(16); v.setText(s); v.setFocusable(true); v.setOnClickListener(c);
    v.setPadding(dp(14), dp(8), dp(14), dp(8)); v.setBackground(shape(0x22FFFFFF, false));
    v.setOnFocusChangeListener((x, f) -> x.setBackground(shape(f ? 0x55FFFFFF : 0x22FFFFFF, f)));
    LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.leftMargin = dp(12); parent.addView(v, l);
  }

  void open(Intent i) { try { startActivity(i); } catch (Exception e) { toast("غير متوفر على هذا الجهاز"); } }
  void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

  List<String> list(String key) { List<String> l = new ArrayList<>(); for (String s : p.getString(key, "").split("\n")) if (!s.isEmpty()) l.add(s); return l; }
  void save(String key, List<String> l) { p.edit().putString(key, android.text.TextUtils.join("\n", l)).apply(); }

  Intent launch(String pkg) { Intent i = pm.getLeanbackLaunchIntentForPackage(pkg); return i != null ? i : pm.getLaunchIntentForPackage(pkg); }

  Map<String,String> installed() {
    Map<String,String> m = new LinkedHashMap<>();
    for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER})
      for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0))
        if (!r.activityInfo.packageName.equals(getPackageName())) m.put(r.activityInfo.packageName, r.loadLabel(pm).toString());
    return m;
  }

  void apps(int focus) {
    row.removeAllViews(); Map<String,String> all = installed(); List<String> hidden = list("hidden");
    for (String pkg : list("fav")) {
      if (!all.containsKey(pkg) || hidden.contains(pkg)) continue;
      try {
        Drawable d = pm.getApplicationIcon(pkg);
        Bitmap bm = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(bm);
        Path circle = new Path(); circle.addCircle(96, 96, 96, Path.Direction.CW); c.clipPath(circle);
        c.drawColor(0xFF202226);
        int in = Build.VERSION.SDK_INT >= 26 && d instanceof AdaptiveIconDrawable ? -8 : 14;
        d.setBounds(in, in, 192 - in, 192 - in); d.draw(c);
        ImageView v = tile(all.get(pkg), tint(bm)); v.setImageBitmap(bm); v.setTag(pkg);
        v.setOnClickListener(x -> open(launch(pkg)));
        v.setOnLongClickListener(x -> { menu(pkg, all.get(pkg)); return true; });
      } catch (Exception ignored) {}
    }
    TextView plus = text(30); plus.setText("+"); plus.setGravity(Gravity.CENTER);
    style(plus, "إضافة تطبيق", 0xFF8090A0); plus.setOnClickListener(x -> add());
    if (row.getChildCount() > 0) ((ViewGroup)row.getChildAt(Math.max(0, Math.min(focus, row.getChildCount() - 1)))).getChildAt(1).requestFocus();
  }

  ImageView tile(String name, int c) { ImageView v = new ImageView(this); style(v, name, c); return v; }

  void style(View v, String name, int c) {
    LinearLayout cell = new LinearLayout(this); cell.setOrientation(LinearLayout.VERTICAL); cell.setGravity(Gravity.CENTER_HORIZONTAL); cell.setClipChildren(false);
    TextView n = text(14); n.setText(name); n.setSingleLine(); n.setGravity(Gravity.CENTER); n.setVisibility(View.INVISIBLE);
    cell.addView(n, dp(104), -2);
    v.setFocusable(true); v.setBackground(shape(0x22FFFFFF, false)); v.setPadding(dp(3), dp(3), dp(3), dp(3));
    v.setOnFocusChangeListener((x, f) -> {
      float z = f ? p.getInt("focus", 120) / 100f : 1f;
      x.animate().scaleX(z).scaleY(z).setDuration(150); x.setBackground(shape(f ? 0x44FFFFFF : 0x22FFFFFF, f));
      n.setVisibility(f ? View.VISIBLE : View.INVISIBLE);
      if (f) fade(mix(BASE, c, 0.24f));
    });
    v.setOnKeyListener((x, k, e) -> {
      int i = row.indexOfChild(cell), last = row.getChildCount() - 1, to = -1;
      if (k == KeyEvent.KEYCODE_DPAD_RIGHT && i == last) to = 0;
      if (k == KeyEvent.KEYCODE_DPAD_LEFT && i == 0) to = last;
      if (to < 0) return false;
      if (e.getAction() == KeyEvent.ACTION_DOWN) ((ViewGroup)row.getChildAt(to)).getChildAt(1).requestFocus();
      return true;
    });
    LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(72), dp(72)); l.topMargin = dp(16); cell.addView(v, l);
    row.addView(cell);
  }

  int tint(Bitmap b) {
    long r = 0, g = 0, bl = 0, n = 0;
    for (int x = 0; x < 192; x += 6) for (int y = 0; y < 192; y += 6) {
      int c = b.getPixel(x, y); float[] hsv = new float[3]; Color.colorToHSV(c, hsv);
      if (Color.alpha(c) > 200 && hsv[1] > 0.3f && hsv[2] > 0.3f) { r += Color.red(c); g += Color.green(c); bl += Color.blue(c); n++; }
    }
    return n == 0 ? 0xFF8090A0 : Color.rgb((int)(r / n), (int)(g / n), (int)(bl / n));
  }

  int mix(int a, int b, float f) {
    return Color.rgb((int)(Color.red(a) + (Color.red(b) - Color.red(a)) * f), (int)(Color.green(a) + (Color.green(b) - Color.green(a)) * f), (int)(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f));
  }

  ValueAnimator anim;
  void fade(int to) {
    if (anim != null) anim.cancel();
    anim = ValueAnimator.ofArgb(color, to).setDuration(350);
    anim.addUpdateListener(a -> { color = (int)a.getAnimatedValue(); root.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{color, BASE})); });
    anim.start();
  }

  void background() {
    String mode = p.getString("bg", "dynamic"); File dir = dir();
    File img = new File(dir, "bg.jpg"), vid = new File(dir, "bg.mp4");
    image.setVisibility(View.GONE); video.setVisibility(View.GONE); video.stopPlayback();
    if (mode.equals("image") && img.exists()) {
      BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 2;
      image.setImageBitmap(BitmapFactory.decodeFile(img.getPath(), o)); image.setVisibility(View.VISIBLE);
    } else if (mode.equals("video") && vid.exists()) { video.setVisibility(View.VISIBLE); video.setVideoPath(vid.getPath()); video.start(); }
    if (Build.VERSION.SDK_INT >= 31) { int r = p.getInt("blur", 0); image.setRenderEffect(r == 0 ? null : RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP)); }
    dim.setBackgroundColor(Color.argb(p.getInt("dim", 20) * 255 / 100, 0, 0, 0));
  }

  void choose(String title, String[] items, DialogInterface.OnClickListener c) { new AlertDialog.Builder(this).setTitle(title).setItems(items, c).show(); }

  void menu(String pkg, String name) {
    choose(name, new String[]{"نقل لليسار", "نقل لليمين", "إخفاء", "إزالة من المفضلة", "إلغاء التثبيت", "مسح الكاش"}, (d, w) -> {
      List<String> f = list("fav"); int i = f.indexOf(pkg);
      if (w < 2) { int j = i + (w == 0 ? -1 : 1); if (j >= 0 && j < f.size()) { Collections.swap(f, i, j); save("fav", f); apps(j); } }
      else if (w == 2) { List<String> x = list("hidden"); x.add(pkg); save("hidden", x); apps(i); }
      else if (w == 3) { f.remove(pkg); save("fav", f); apps(i); }
      else if (w == 4) open(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg)));
      else { toast("اختر: مسح ذاكرة التخزين المؤقت"); open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))); }
    });
  }

  void add() {
    Map<String,String> all = installed(); all.keySet().removeAll(list("fav")); all.keySet().removeAll(list("hidden"));
    List<String> keys = new ArrayList<>(all.keySet());
    choose("إضافة إلى المفضلة", all.values().toArray(new String[0]), (d, w) -> { List<String> f = list("fav"); f.add(keys.get(w)); save("fav", f); apps(f.size() - 1); });
  }

  int next(String key, int def, int... values) {
    int cur = p.getInt(key, def), i = 0; while (i < values.length && values[i] <= cur) i++;
    int v = values[i % values.length]; p.edit().putInt(key, v).apply(); return v;
  }

  void settings() {
    choose("إعدادات اللانشر", new String[]{
      "تكبير الفوكيس: " + p.getInt("focus", 120) + "%", "تعتيم الخلفية: " + p.getInt("dim", 20) + "%",
      "بلور الصورة (أندرويد 12+): " + p.getInt("blur", 0), "الخلفية: " + p.getString("bg", "dynamic"),
      "المدينة: " + p.getString("city", "El Oued"), "إظهار التطبيقات المخفية", "تصدير الإعدادات", "استيراد الإعدادات",
      "حجم الساعة والتاريخ: " + p.getInt("clock", 24), "السماح بالوصول", "تجربة الأذان"}, (d, w) -> {
      if (w == 0) next("focus", 120, 100, 110, 120, 130, 140);
      if (w == 1) next("dim", 20, 0, 20, 40, 60, 80);
      if (w == 2) next("blur", 0, 0, 10, 25);
      if (w == 3) { String m = p.getString("bg", "dynamic"); p.edit().putString("bg", m.equals("dynamic") ? "image" : m.equals("image") ? "video" : "dynamic").apply(); }
      if (w == 4) city();
      if (w == 5) p.edit().remove("hidden").apply();
      if (w == 6) export();
      if (w == 7) restore();
      if (w == 8) { next("clock", 24, 18, 24, 30, 36, 44); clock.setTextSize(p.getInt("clock", 24)); }
      if (w == 9) access();
      if (w == 10) startService(new Intent(this, Adhan.class).putExtra("name", "تجربة"));
      background(); apps(0);
      if (w < 4 || w == 8) settings();
    });
  }

  void access() {
    boolean files = checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") == PackageManager.PERMISSION_GRANTED;
    boolean over = Settings.canDrawOverlays(this);
    choose("السماح بالوصول", new String[]{(files ? "✓ " : "✗ ") + "الملفات", (over ? "✓ " : "✗ ") + "الظهور فوق التطبيقات"}, (d, w) -> {
      if (w == 0) requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, 2);
      else open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
    });
  }

  void city() {
    EditText e = new EditText(this); e.setSingleLine(); e.setText(p.getString("city", "El Oued"));
    new AlertDialog.Builder(this).setTitle("المدينة (بالإنجليزية)").setView(e)
      .setPositiveButton("حفظ", (d, w) -> { p.edit().putString("city", e.getText().toString().trim()).apply(); Adhan.cancel(this); timings = null; weatherText = ""; net(); }).show();
  }

  void export() {
    try (FileWriter f = new FileWriter(new File(dir(), "settings.json"))) { f.write(new JSONObject(p.getAll()).toString()); toast("تم التصدير: settings.json"); }
    catch (Exception e) { toast("فشل التصدير"); }
  }

  void restore() {
    try (Scanner s = new Scanner(new File(dir(), "settings.json"), "UTF-8")) {
      JSONObject o = new JSONObject(s.useDelimiter("\\A").next()); SharedPreferences.Editor e = p.edit();
      for (Iterator<String> it = o.keys(); it.hasNext(); ) { String k = it.next(); Object v = o.get(k); if (v instanceof Integer) e.putInt(k, (Integer)v); else e.putString(k, v.toString()); }
      e.apply(); toast("تم الاستيراد"); net();
    } catch (Exception e) { toast("لم أجد ملف settings.json صالحا"); }
  }

  void voice() {
    try { startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM), 1); }
    catch (Exception e) { open(new Intent(Intent.ACTION_VOICE_COMMAND)); }
  }

  @Override protected void onActivityResult(int q, int r, Intent data) {
    if (q != 1 || data == null) return;
    ArrayList<String> said = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
    if (said == null || said.isEmpty()) return;
    String s = said.get(0).toLowerCase();
    for (Map.Entry<String,String> a : installed().entrySet()) if (s.contains(a.getValue().toLowerCase())) { open(launch(a.getKey())); return; }
    toast("لم أجد تطبيقا باسم: " + s);
  }

  final Runnable tick = new Runnable() { int n; public void run() {
    Date now = new Date();
    clock.setText(android.text.format.DateFormat.getTimeFormat(Main.this).format(now) + "   " + android.text.format.DateFormat.getMediumDateFormat(Main.this).format(now));
    show();
    if (++n % 180 == 0) net();
    h.removeCallbacks(this); h.postDelayed(this, 10000);
  }};

  void show() {
    if (timings == null) return;
    String hm = new SimpleDateFormat("HH:mm", Locale.US).format(new Date());
    int k = 0; while (k < 5 && timings.optString(PRAYERS[k]).compareTo(hm) <= 0) k++;
    k %= 5;
    info.setText(weatherText + "\nالصلاة القادمة: " + AR[k] + " " + timings.optString(PRAYERS[k]));
  }

  JSONObject get(String u) throws Exception {
    HttpURLConnection c = (HttpURLConnection)new URL(u).openConnection(); c.setConnectTimeout(8000); c.setReadTimeout(8000);
    try (Scanner s = new Scanner(c.getInputStream(), "UTF-8")) { return new JSONObject(s.useDelimiter("\\A").next()); }
  }

  void net() {
    String city = p.getString("city", "El Oued");
    new Thread(() -> {
      try {
        JSONObject g = get("https://geocoding-api.open-meteo.com/v1/search?count=1&name=" + URLEncoder.encode(city, "UTF-8")).getJSONArray("results").getJSONObject(0);
        String ll = "latitude=" + g.getDouble("latitude") + "&longitude=" + g.getDouble("longitude");
        JSONObject w = get("https://api.open-meteo.com/v1/forecast?current=temperature_2m,weather_code&" + ll).getJSONObject("current");
        int code = w.getInt("weather_code");
        String sky = code == 0 ? "☀ صحو" : code < 4 ? "⛅ غائم" : code < 50 ? "🌫 ضباب" : code >= 95 ? "⛈ عواصف رعدية" : code >= 71 && code <= 77 ? "❄ ثلج" : "🌧 مطر";
        String weather = city + "  " + Math.round(w.getDouble("temperature_2m")) + "°  " + sky;
        JSONObject today = null;
        for (int add = 0; add < 2; add++) {
          Calendar day = Calendar.getInstance(); day.add(Calendar.DATE, add);
          JSONObject t = get("https://api.aladhan.com/v1/timings/" + new SimpleDateFormat("dd-MM-yyyy", Locale.US).format(day.getTime()) + "?method=3&" + ll).getJSONObject("data").getJSONObject("timings");
          if (add == 0) today = t;
          for (int i = 0; i < 5; i++) Adhan.schedule(this, add * 5 + i, day, t.getString(PRAYERS[i]), AR[i]);
        }
        JSONObject now = today;
        h.post(() -> { timings = now; weatherText = weather; show(); });
      } catch (Exception e) { h.post(() -> { if (timings == null) info.setText("تعذر جلب الطقس والمواقيت"); }); }
    }).start();
  }
}
