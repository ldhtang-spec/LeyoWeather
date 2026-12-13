package com.leyou.weather;

import static com.leyou.weather.Meteo.*;
import static java.lang.Math.*;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import org.json.*;

public class Widgets extends AppWidgetProvider {
  public static class W0 extends Widgets {}

  public static class W1 extends Widgets {}

  public static class W2 extends Widgets {}

  public static class W3 extends Widgets {}

  public static class W4 extends Widgets {}

  public static class W5 extends Widgets {}

  public static class W6 extends Widgets {}

  static final Class<?>[] types = {
    W0.class, W1.class, W2.class, W3.class, W4.class, W5.class, W6.class
  };
  static String[] names = {"天气时钟", "综合天气", "多日天气", "极简天气", "水晶指针天气", "数字时钟天气", "空气质量"};
  static int[] colors = {0xff12365c, 0xff0a1220, 0xff485280, 0xff236464, 0xfff2f8ff};
  static int[] inks = {Color.WHITE, 0xffc8eeff, 0xffffdfaa, 0xff101c2a};

  static int[] ids(Context c, int k) {
    return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, types[k]));
  }

  public void onDeleted(Context c, int[] ids) {
    for (int id : ids) Frost.file(c, id).delete();
  }

  public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
    for (int id : ids) update(c, Arrays.asList(types).indexOf(getClass()), id);
  }

  public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle b) {
    onUpdate(c, m, new int[] {id});
  }

  static void all(Context c) {
    for (int k = 0; k < 7; k++) for (int id : ids(c, k)) update(c, k, id);
  }

  static String lunar() {
    android.icu.util.ChineseCalendar cal = new android.icu.util.ChineseCalendar();
    return "农历 "
        + lunarDate(
            cal.get(android.icu.util.Calendar.MONTH) + 1,
            cal.get(android.icu.util.Calendar.DAY_OF_MONTH),
            cal.get(android.icu.util.Calendar.IS_LEAP_MONTH) == 1);
  }

  static void label(Canvas c, Paint p, String t, float x, float y, float size, float width) {
    p.setShader(null);
    p.setStyle(Paint.Style.FILL);
    p.setTextAlign(Paint.Align.CENTER);
    p.setTextSize(size);
    if (p.measureText(t) > width) p.setTextSize(size * width / p.measureText(t));
    c.drawText(t, x, y - (p.ascent() + p.descent()) / 2, p);
  }

  static String city(Store s, int id) {
    String chosen = s.p.getString("w" + id + "city", "");
    return s.city(chosen).length() > 0 ? chosen : s.active();
  }

  static boolean follow(SharedPreferences p, String key) {
    return p.getBoolean(key + "auto", !p.contains(key + "ink") && !p.contains(key + "color"));
  }

  static Bitmap render(Context ctx, int k, int id, int width, int height, boolean night) {
    Store s = Store.get(ctx);
    SharedPreferences p = s.p;
    String key = "w" + id;
    float w = max(48, width), h = max(40, height);
    Bitmap b = Bitmap.createBitmap((int) w * 2, (int) h * 2, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    c.scale(2, 2);
    Paint a = new Paint(3);
    float radius = p.getInt(key + "radius", k == 4 ? 100 : 28),
        opacity = p.getInt(key + "alpha", 65) / 100f;
    int bg = colors[p.getInt(key + "color", 0)], ink = inks[p.getInt(key + "ink", 0)];
    if (follow(p, key)) {
      bg = night ? colors[1] : k == 4 ? 0xff39678c : colors[4];
      ink = night || k == 4 ? Color.WHITE : inks[3];
    }
    int shine = p.getInt(key + "shine", 35);
    a.setShader(
        new LinearGradient(
            0,
            0,
            w,
            h,
            new int[] {
              Scene.blend(bg, Color.WHITE, shine / 100f), bg, Scene.blend(bg, Color.WHITE, .08f)
            },
            null,
            Shader.TileMode.CLAMP));
    Frost.draw(ctx, id, c, w, h, radius, opacity);
    a.setAlpha((int) (opacity * (Frost.file(ctx, id).exists() ? 102 : 255)));
    c.drawRoundRect(1, 1, w - 1, h - 1, radius, radius, a);
    a.setShader(null);
    int edge = p.getInt(key + "edge", 1);
    if (edge > 0 && opacity > 0) {
      a.setStyle(Paint.Style.STROKE);
      a.setStrokeWidth(edge * .65f);
      a.setColor(0x88ffffff);
      c.drawRoundRect(1, 1, w - 1, h - 1, radius, radius, a);
    }
    a.setColor(ink);
    a.setStyle(Paint.Style.FILL);
    String cid = city(s, id);
    Forecast f = s.cached(cid);
    JSONObject o = s.city(cid);
    float font = (p.getInt(key + "font", 10) + 10) / 20f;
    boolean compact = p.getBoolean(key + "compact", false);
    String date = LocalDate.now().format(DateTimeFormatter.ofPattern("M月d日 E", Locale.CHINA));
    if (k == 4) return b;
    if (k == 0 || k == 5 && h >= 68)
      label(
          c,
          a,
          k == 5 && p.getBoolean("lunar", false) ? date + " " + lunar() : date,
          k == 0 ? w * .75f : w / 2,
          h * (k == 5 ? .54f : .78f),
          min(12 * font, h * .16f),
          k == 0 ? w * .43f : w * .94f);
    if (k == 5) return b;
    if (f == null) {
      label(
          c,
          a,
          cid.isEmpty() ? "点击选择城市" : "点击更新天气",
          k == 0 ? w * .27f : w / 2,
          h / 2,
          14,
          k == 0 ? w * .46f : w * .9f);
      return b;
    }
    boolean fahr = p.getBoolean("F", false);
    String title = o.optString("title"), t = temp(f.n("temperature_2m"), fahr);
    String stamp = (f.stale() ? "过期 " : "") + f.time.toString().substring(11, 16);
    if (cid.equals("gps"))
      stamp +=
          " · 定位 "
              + new java.text.SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
                  .format(new Date(o.optLong("stamp")));
    if (k == 6) {
      Air air = new Air(f, o);
      float r = min(w, h) * .31f;
      a.setStyle(Paint.Style.STROKE);
      a.setStrokeWidth(5);
      a.setColor(0x44ffffff);
      c.drawCircle(w / 2, h * .46f, r, a);
      if (air.index >= 0) {
        a.setColor(air.poor() ? 0xffffb875 : 0xff87e3bc);
        c.drawArc(
            w / 2 - r,
            h * .46f - r,
            w / 2 + r,
            h * .46f + r,
            135,
            min(1, air.index / (air.standard == Air.Standard.EU ? 120f : 300f)) * 285,
            false,
            a);
      }
      a.setColor(ink);
      label(
          c,
          a,
          air.index < 0 ? "—" : String.valueOf(air.index),
          w / 2,
          h * .41f,
          22 * font,
          w * .5f);
      label(c, a, air.grade, w / 2, h * .58f, 11, w * .5f);
      label(c, a, air.label, w / 2, h * .74f, 10, w * .8f);
      label(c, a, title + " " + stamp, w / 2, h * .9f, 10, w * .9f);
      return b;
    }
    if (k == 0 || k == 3) {
      float span = k == 0 ? w * .49f : w;
      Plot.icon(
          c, a, span * .19f, h * .46f, min(span * .14f, h * .28f), f.code, f.n("is_day") == 1);
      a.setColor(ink);
      label(c, a, t, span * .63f, h * .31f, min(h * .4f, 27) * font, span * .52f);
      label(
          c,
          a,
          Places.homeTitle(title) + " " + sky(f.code),
          span * .63f,
          h * .64f,
          min(h * .24f, 13) * font,
          span * .68f);
      if (!compact) label(c, a, stamp, span * .5f, h * .87f, min(h * .16f, 10), span * .88f);
      return b;
    }
    label(
        c,
        a,
        title + "   " + t + "  " + sky(f.code) + "     " + stamp,
        w / 2,
        h * .14f,
        16 * font,
        w * .91f);
    if (k == 1)
      label(
          c,
          a,
          "体感 "
              + temp(f.n("apparent_temperature"), fahr)
              + "    "
              + temp(f.day("temperature_2m_min", 0), fahr)
              + " / "
              + temp(f.day("temperature_2m_max", 0), fahr),
          w / 2,
          h * .32f,
          13 * font,
          w * .94f);
    int count = compact ? 4 : 6;
    float last = 0;
    for (int j = 0; j < count; j++) {
      int i = f.start + j;
      float x = w * (j + .5f) / count;
      if (k == 1) {
        label(c, a, Forecast.at(f.h, "time", i).substring(11), x, h * .52f, 11, w / count);
        Plot.icon(
            c,
            a,
            x,
            h * .69f,
            min(h * .1f, 13),
            (int) f.hour("weather_code", i),
            f.hour("is_day", i) == 1);
        a.setColor(ink);
        label(c, a, temp(f.hour("temperature_2m", i), fahr), x, h * .87f, 13 * font, w / count);
      } else {
        double hi = f.day("temperature_2m_max", j);
        float y = h * (.56f - .13f * (float) tanh((hi - f.day("temperature_2m_max", 0)) / 6));
        label(c, a, Forecast.at(f.d, "time", j).substring(5), x, h * .32f, 11, w / count);
        a.setStrokeWidth(2);
        if (j > 0) c.drawLine(x - w / count, last, x, y, a);
        c.drawCircle(x, y, 2.6f, a);
        last = y;
        label(c, a, temp(hi, fahr), x, h * .81f, 13 * font, w / count);
      }
    }
    return b;
  }

  static RemoteViews views(Context c, int k, int id, int w, int h) {
    RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
    Store s = Store.get(c);
    SharedPreferences p = s.p;
    String key = "w" + id;
    boolean night = (c.getResources().getConfiguration().uiMode & 48) == 32;
    boolean auto = follow(p, key);
    int dayInk = k == 4 ? Color.WHITE : inks[3];
    if (auto && Build.VERSION.SDK_INT >= 31) {
      v.setIcon(
          R.id.art,
          "setImageIcon",
          android.graphics.drawable.Icon.createWithBitmap(render(c, k, id, w, h, false)),
          android.graphics.drawable.Icon.createWithBitmap(render(c, k, id, w, h, true)));
      for (int view : new int[] {R.id.clock, R.id.conditions})
        v.setColorInt(view, "setTextColor", dayInk, Color.WHITE);
    } else {
      v.setImageViewBitmap(R.id.art, render(c, k, id, w, h, night));
      for (int view : new int[] {R.id.clock, R.id.conditions})
        v.setTextColor(
            view, auto ? (night ? Color.WHITE : dayInk) : inks[p.getInt(key + "ink", 0)]);
    }
    v.setViewVisibility(R.id.dial, k == 4 ? 0 : 8);
    v.setViewVisibility(R.id.clock, k == 0 || k == 5 ? 0 : 8);
    v.setViewVisibility(R.id.conditions, k == 4 || k == 5 ? 0 : 8);
    v.setTextViewTextSize(
        R.id.clock, 1, min(h * (k == 5 && h >= 68 ? .31f : .39f), w * (k == 0 ? .096f : .19f)));
    float d = c.getResources().getDisplayMetrics().density;
    v.setViewPadding(
        R.id.clock,
        k == 0 ? (int) (w * .5f * d) : 0,
        0,
        0,
        (int) (h * (k == 0 ? .23f : h >= 68 ? .50f : .35f) * d));
    if (k == 4 || k == 5) {
      String cid = city(s, id);
      Forecast f = s.cached(cid);
      String info =
          f == null
              ? (cid.isEmpty() ? "点击选择城市" : "点击更新天气")
              : (f.stale() ? "过期 " : "")
                  + Places.homeTitle(s.city(cid).optString("title"))
                  + " "
                  + sky(f.code)
                  + " "
                  + temp(f.n("temperature_2m"), p.getBoolean("F", false));
      v.setTextViewText(R.id.conditions, info);
      v.setTextViewTextSize(
          R.id.conditions, 1, min(14, min(h * .23f, w * .90f / max(7, info.length() - 1))));
      v.setViewPadding(R.id.conditions, 0, 0, 0, (int) (h * (k == 4 ? .105f : .07f) * d));
    }
    v.setOnClickPendingIntent(
        R.id.root,
        PendingIntent.getActivity(
            c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
    return v;
  }

  static void update(Context c, int k, int id) {
    AppWidgetManager m = AppWidgetManager.getInstance(c);
    Bundle b = m.getAppWidgetOptions(id);
    int w = max(80, min(440, b.getInt("appWidgetMinWidth", 250))),
        h = max(40, min(290, b.getInt("appWidgetMaxHeight", 100)));
    m.updateAppWidget(id, views(c, k, id, w, h));
  }
}
