package com.houhou.dark;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class M3u extends Activity {
  static class Item { String name = "", logo = "", group = "-", url = ""; int type; }
  final List<Item> items = new ArrayList<>();
  final ExecutorService pool = Executors.newFixedThreadPool(3);
  final LruCache<String,Bitmap> cache = new LruCache<>(80);
  SharedPreferences p; int level, type; String group; VideoView video; GridView grid;

  String tr(String a, String e, String f) { return Main.L(this, a, e, f); }

  @Override public void onCreate(Bundle b) {
    super.onCreate(b);
    p = getSharedPreferences("s", 0);
    if (p.getString("m3u", "").isEmpty()) ask(); else load();
    types();
  }

  void ask() {
    EditText e = new EditText(this); e.setSingleLine(); e.setText(p.getString("m3u", ""));
    new AlertDialog.Builder(this).setTitle("M3U URL").setView(e)
      .setPositiveButton("OK", (d, w) -> { p.edit().putString("m3u", e.getText().toString().trim()).apply(); load(); }).show();
  }

  static String attr(String line, String key) {
    int i = line.indexOf(key + "=\""); if (i < 0) return "";
    i += key.length() + 2; int k = line.indexOf('"', i); return k < 0 ? "" : line.substring(i, k);
  }

  void load() {
    String url = p.getString("m3u", "");
    Toast.makeText(this, tr("جار التحميل", "Loading", "Chargement"), Toast.LENGTH_LONG).show();
    new Thread(() -> {
      List<Item> found = new ArrayList<>();
      try (BufferedReader r = new BufferedReader(new InputStreamReader(new URL(url).openStream(), "UTF-8"))) {
        Item it = null; String line;
        while ((line = r.readLine()) != null && found.size() < 30000) {
          line = line.trim();
          if (line.startsWith("#EXTINF")) {
            it = new Item(); it.name = line.substring(line.lastIndexOf(',') + 1).trim(); it.logo = attr(line, "tvg-logo");
            String g = attr(line, "group-title"); if (!g.isEmpty()) it.group = g;
          } else if (it != null && !line.isEmpty() && !line.startsWith("#")) {
            it.url = line;
            String g = it.group.toLowerCase();
            it.type = line.contains("/series/") || g.contains("series") || g.contains("مسلسل") ? 2 : line.contains("/movie/") || g.contains("movie") || g.contains("vod") || g.contains("film") || g.contains("أفلام") || g.contains("افلام") ? 1 : 0;
            found.add(it); it = null;
          }
        }
      } catch (Exception e) { found.clear(); }
      runOnUiThread(() -> {
        items.clear(); items.addAll(found); types();
        if (found.isEmpty()) Toast.makeText(this, tr("تعذر قراءة الرابط", "Could not read the link", "Lien illisible"), Toast.LENGTH_LONG).show();
      });
    }).start();
  }

  void list(List<String> names, AdapterView.OnItemClickListener c) {
    ListView l = new ListView(this); l.setBackgroundColor(Main.BASE); l.setPadding(60, 30, 60, 30);
    l.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, names));
    l.setOnItemClickListener(c); setContentView(l); l.requestFocus();
  }

  void types() {
    level = 0;
    list(Arrays.asList(tr("القنوات المباشرة", "Live channels", "Chaînes en direct"), tr("الأفلام", "Movies", "Films"), tr("المسلسلات", "Series", "Séries"), tr("تغيير الرابط", "Change link", "Changer le lien")),
      (a, v, w, id) -> { if (w == 3) ask(); else { type = w; groups(); } });
  }

  void groups() {
    level = 1;
    Set<String> set = new TreeSet<>(); for (Item it : items) if (it.type == type) set.add(it.group);
    List<String> g = new ArrayList<>(set);
    list(g, (a, v, w, id) -> { group = g.get(w); posters(0); });
  }

  void posters(int at) {
    level = 2;
    List<Item> shown = new ArrayList<>(); for (Item it : items) if (it.type == type && it.group.equals(group)) shown.add(it);
    grid = new GridView(this); grid.setNumColumns(6); grid.setBackgroundColor(Main.BASE); grid.setPadding(30, 30, 30, 30); grid.setVerticalSpacing(20);
    int h = (int)(190 * getResources().getDisplayMetrics().density);
    grid.setAdapter(new BaseAdapter() {
      public int getCount() { return shown.size(); }
      public Object getItem(int i) { return shown.get(i); }
      public long getItemId(int i) { return i; }
      public View getView(int i, View old, ViewGroup parent) {
        LinearLayout cell = new LinearLayout(M3u.this); cell.setOrientation(LinearLayout.VERTICAL);
        ImageView img = new ImageView(M3u.this); cell.addView(img, -1, h * 3 / 4);
        TextView t = new TextView(M3u.this); t.setText(shown.get(i).name); t.setMaxLines(2); t.setTextColor(Color.WHITE); t.setGravity(Gravity.CENTER); cell.addView(t, -1, h / 4);
        poster(img, shown.get(i).logo); return cell;
      }
    });
    grid.setOnItemClickListener((a, v, i, id) -> play(shown.get(i).url, i));
    setContentView(grid); grid.requestFocus(); grid.setSelection(at);
  }

  void poster(ImageView view, String url) {
    if (url.isEmpty()) return;
    Bitmap b = cache.get(url); if (b != null) { view.setImageBitmap(b); return; }
    pool.execute(() -> {
      try (InputStream in = new URL(url).openStream()) {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 2;
        Bitmap got = BitmapFactory.decodeStream(in, null, o);
        if (got != null) { cache.put(url, got); runOnUiThread(() -> view.setImageBitmap(got)); }
      } catch (Exception ignored) {}
    });
  }

  int last;
  void play(String url, int at) {
    level = 3; last = at;
    FrameLayout f = new FrameLayout(this); f.setBackgroundColor(Color.BLACK);
    video = new VideoView(this); f.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER)); setContentView(f);
    video.setMediaController(new MediaController(this)); video.setKeepScreenOn(true);
    video.setOnErrorListener((m, a, c) -> {
      try { startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(url), "video/*")); } catch (Exception ignored) {}
      posters(last); return true;
    });
    video.setVideoURI(Uri.parse(url)); video.requestFocus(); video.start();
  }

  @Override public void onBackPressed() {
    if (level == 3) { video.stopPlayback(); posters(last); } else if (level == 2) groups(); else if (level == 1) types(); else finish();
  }
}
