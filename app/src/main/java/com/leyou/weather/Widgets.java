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
import java.util.*;
import org.json.*;

public class Widgets extends AppWidgetProvider {
  public static class W0 extends Widgets {}

  public static class W1 extends Widgets {}

  public static class W2 extends Widgets {}

  public static class W3 extends Widgets {}

  public static class W6 extends Widgets {}

  static final Class<?>[] types = {W0.class, W1.class, W2.class, W3.class, W6.class};
  static String[] names = {"天气概览", "综合天气", "多日天气", "极简天气", "空气质量"};
  // Retain the original preference slots for backwards compatibility.
  static final int[] defaults = {-1, -2, -3, -4, -7};
  static int[] colors = {0xff12365c, 0xff0a1220, 0xff485280, 0xff236464, 0xfff2f8ff};
  static int[] inks = {Color.WHITE, 0xffc8eeff, 0xffffdfaa, 0xff101c2a};

  static int[] ids(Context c, int k) {
    return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, types[k]));
  }

  public void onDeleted(Context c, int[] ids) {
    SharedPreferences prefs = Store.get(c).p;
    SharedPreferences.Editor editor = prefs.edit();
    for (int id : ids) {
      for (String key : prefs.getAll().keySet())
        if (key.matches("w" + id + "[a-z]+")) editor.remove(key);
    }
    editor.apply();
  }

  public static class AfterUpgrade extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
      if (!Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) return;
      PendingResult pending = goAsync();
      Store.pool.execute(
          () -> {
            try {
              all(context.getApplicationContext());
            } finally {
              pending.finish();
            }
          });
    }
  }

  public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
    for (int id : ids) update(c, Arrays.asList(types).indexOf(getClass()), id);
  }

  public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle b) {
    onUpdate(c, m, new int[] {id});
  }

  static synchronized void all(Context c) {
    for (int k = 0; k < types.length; k++) for (int id : ids(c, k)) update(c, k, id);
  }

  static String dateLunar() {
    java.time.LocalDate today = java.time.LocalDate.now();
    android.icu.util.ChineseCalendar cal = new android.icu.util.ChineseCalendar();
    return today.getMonthValue()
        + "月"
        + today.getDayOfMonth()
        + "日  "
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

  static int themeMode(SharedPreferences p, int k, int id) {
    String local = "w" + id, shared = "w" + defaults[k];
    return inheritedTheme(
        p.getInt(local + "thememode", -1),
        p.getInt(shared + "thememode", -1),
        p.getBoolean(local + "apptheme", true));
  }

  static int colorChoice(SharedPreferences p, int k, int id, String property) {
    return p.getInt("w" + id + property, p.getInt("w" + defaults[k] + property, 0));
  }

  static int style(SharedPreferences p, int k, int id, String field, int fallback) {
    return p.getInt("w" + id + field, p.getInt("w" + defaults[k] + field, fallback));
  }

  static boolean compact(SharedPreferences p, int k, int id) {
    return p.getBoolean("w" + id + "compact", p.getBoolean("w" + defaults[k] + "compact", false));
  }

  static void clearOverride(
      SharedPreferences p, SharedPreferences.Editor edit, int id, String field) {
    String key = "w" + id;
    if (field.equals("reset")) {
      for (String s : p.getAll().keySet()) if (s.matches(key + "[a-z]+")) edit.remove(s);
    } else {
      edit.remove(key + field);
      if (field.equals("thememode")) edit.remove(key + "apptheme");
    }
  }

  private static final Handler refreshHandler = new Handler(Looper.getMainLooper());
  private static Runnable pendingRefresh;

  // Called on the UI thread after saving a control. Coalesce slider events across pages.
  static void changed(Context context, int k, int id, String field) {
    Context c = context.getApplicationContext();
    SharedPreferences p = Store.get(c).p;
    int[] installed = ids(c, k);
    int shared = defaults[k];
    boolean single = installed.length == 1 && installed[0] == id;
    boolean reset = field.equals("reset");
    SharedPreferences.Editor edit = p.edit();
    if (single && !reset) {
      String target = "w" + shared + field;
      if (field.equals("compact")) edit.putBoolean(target, compact(p, k, id));
      else edit.putInt(target, style(p, k, id, field, 0));
    }
    if (reset && (single || id < 0)) clearOverride(p, edit, shared, field);
    if (id < 0 || single || reset) {
      for (int actual : id < 0 ? installed : new int[] {id})
        clearOverride(p, edit, actual, field);
    }
    edit.apply();
    if (pendingRefresh != null) refreshHandler.removeCallbacks(pendingRefresh);
    pendingRefresh = () -> Store.pool.execute(() -> all(c));
    refreshHandler.postDelayed(pendingRefresh, 100);
  }

  // Render every layer at full native screen DPI and transport as lossless PNG Icon data (~10-50 KB
  // total instead of 2-3 MB raw ARGB_8888), eliminating all border/corner/icon pixelation while
  // staying well below Android's 1 MB Binder limit.
  private static android.graphics.drawable.Icon toIcon(Bitmap bmp) {
    if (bmp == null) return null;
    try {
      java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(16384);
      bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
      byte[] data = out.toByteArray();
      return android.graphics.drawable.Icon.createWithData(data, 0, data.length);
    } finally {
      bmp.recycle();
    }
  }

  // Keep system colors as resource references for the launcher. A flattened bitmap
  // cannot pick up a new wallpaper palette when the host reapplies RemoteViews.
  static Canvas layer(Map<Integer, Bitmap> layers, int view, int w, int h, float scale) {
    Bitmap bitmap =
        Bitmap.createBitmap(
            max(1, Math.round(w * scale)), max(1, Math.round(h * scale)), Bitmap.Config.ARGB_8888);
    layers.put(view, bitmap);
    Canvas canvas = new Canvas(bitmap);
    canvas.scale((float) bitmap.getWidth() / w, (float) bitmap.getHeight() / h);
    return canvas;
  }

  static Bitmap render(
      Context ctx,
      int k,
      int id,
      int width,
      int height,
      boolean night,
      Map<Integer, Bitmap> dynamic) {
    Store s = Store.get(ctx);
    SharedPreferences p = s.p;
    float w = max(48, width), h = max(40, height);
    float density = ctx.getResources().getDisplayMetrics().density;
    float hdScale = max(2.5f, min(4.0f, density));
    boolean hasIcons = k == 0 || k == 1 || k == 3;

    Bitmap b =
        Bitmap.createBitmap(
            max(1, Math.round(w * hdScale)),
            max(1, Math.round(h * hdScale)),
            Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    c.scale(b.getWidth() / w, b.getHeight() / h);
    Canvas chart =
        dynamic == null ? c : layer(dynamic, R.id.widget_marks, (int) w, (int) h, hdScale);
    Canvas icons =
        dynamic == null
            ? c
            : hasIcons ? layer(dynamic, R.id.widget_icons, (int) w, (int) h, hdScale) : null;
    if (dynamic != null && !hasIcons) dynamic.put(R.id.widget_icons, null);
    Paint a =
        new Paint(
            Paint.ANTI_ALIAS_FLAG
                | Paint.FILTER_BITMAP_FLAG
                | Paint.SUBPIXEL_TEXT_FLAG
                | Paint.LINEAR_TEXT_FLAG);
    int edge = style(p, k, id, "edge", 1);
    float stroke = edge > 0 ? edge * .65f : 0f;
    float inset = max(1f, stroke * .5f + .5f);
    float radius =
        max(0f, min(style(p, k, id, "radius", 28), min(w, h) * .5f - inset));
    float opacity = style(p, k, id, "alpha", 65) / 100f;
    int bg = colors[colorChoice(p, k, id, "color")], ink = inks[colorChoice(p, k, id, "ink")];
    int shine = style(p, k, id, "shine", 35);
    if (dynamic != null) {
      Canvas base = layer(dynamic, R.id.widget_base, (int) w, (int) h, hdScale);
      Canvas wash = layer(dynamic, R.id.widget_wash, (int) w, (int) h, hdScale);
      a.setColor(Color.WHITE);
      a.setAlpha(Math.round(opacity * 255));
      base.drawRoundRect(inset, inset, w - inset, h - inset, radius, radius, a);
      a.setShader(new LinearGradient(0, 0, w, h, 0x12ffffff, 0xeaffffff, Shader.TileMode.CLAMP));
      a.setAlpha(Math.round(opacity * (170 + shine * .85f)));
      wash.drawRoundRect(inset, inset, w - inset, h - inset, radius, radius, a);
      a.setShader(null);
      ink = Color.WHITE;
    } else {
      int[] stops;
      int selection = widgetTheme(themeMode(p, k, id), p.getInt("theme", 0));
      if (selection >= 0) {
        int theme = activeTheme(selection, night);
        Scene.Palette palette = Scene.PALETTES[theme];
        int base = palette.glass();
        stops =
            new int[] {
              Scene.blend(palette.zenith(), palette.haze(), shine / 225f),
              Scene.blend(base, palette.haze(), theme == 2 ? .18f : .34f),
              Scene.blend(base, palette.lake(), .58f)
            };
        ink = Color.WHITE;
      } else {
        stops =
            new int[] {
              Scene.blend(bg, Color.WHITE, shine / 100f), bg, Scene.blend(bg, Color.WHITE, .08f)
            };
      }
      a.setShader(new LinearGradient(0, 0, w, h, stops, null, Shader.TileMode.CLAMP));
      a.setAlpha((int) (opacity * 255));
      c.drawRoundRect(inset, inset, w - inset, h - inset, radius, radius, a);
      a.setShader(null);
    }
    if (edge > 0 && opacity > 0) {
      a.setStyle(Paint.Style.STROKE);
      a.setStrokeWidth(stroke);
      a.setColor(0x88ffffff);
      chart.drawRoundRect(inset, inset, w - inset, h - inset, radius, radius, a);
    }
    a.setColor(ink);
    a.setStyle(Paint.Style.FILL);
    String cid = s.active();
    Forecast f = s.cached(cid);
    JSONObject o = s.city(cid);
    float font = (style(p, k, id, "font", 10) + 10) / 20f;
    boolean compact = compact(p, k, id);
    if (f == null) {
      label(c, a, cid.isEmpty() ? "点击选择城市" : "点击更新天气", w / 2, h / 2, min(14, h * .32f), w * .84f);
      return b;
    }
    boolean fahr = p.getBoolean("F", false);
    String condition = sky(f.code) + (f.stale() ? " · 过期" : "");
    String t = temp(f.n("temperature_2m"), fahr);
    String range =
        temp(f.day("temperature_2m_min", 0), fahr)
            + " / "
            + temp(f.day("temperature_2m_max", 0), fahr);
    String feels = "体感 " + temp(f.n("apparent_temperature"), fahr);
    boolean day = f.n("is_day") == 1;
    if (k == 4) {
      Air air = new Air(f, o);
      float r = min(w, h) * .31f;
      a.setStyle(Paint.Style.STROKE);
      a.setStrokeWidth(5);
      a.setColor(0x44ffffff);
      chart.drawCircle(w / 2, h * .46f, r, a);
      if (air.index >= 0) {
        a.setColor(air.poor() ? 0xffffb875 : 0xff87e3bc);
        chart.drawArc(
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
      if (!air.label.isEmpty()) label(c, a, air.label, w / 2, h * .74f, 10, w * .8f);
      if (f.stale()) label(c, a, "数据已过期", w / 2, h * .9f, 10, w * .9f);
      return b;
    }
    String dateInfo = dateLunar();
    if (k == 0 || k == 3) {
      float span = k == 0 ? w * .52f : w;
      Plot.icon(icons, a, span * .22f, h * .5f, min(span * .14f, h * .27f), f.code, day);
      a.setColor(ink);
      label(c, a, t, span * .67f, h * .33f, min(h * .42f, 28) * font, span * .52f);
      label(c, a, condition, span * .67f, h * .73f, min(h * .22f, 13) * font, span * .58f);
      if (k == 0) {
        label(c, a, dateInfo, w * .75f, h * .23f, min(h * .20f, 11.5f) * font, w * .44f);
        label(c, a, feels, w * .75f, h * .51f, min(h * .22f, 13) * font, w * .44f);
        label(c, a, range, w * .75f, h * .79f, min(h * .21f, 12.5f) * font, w * .44f);
      }
      return b;
    }
    if (k == 1) {
      label(c, a, dateInfo, w / 2, h * .12f, 11 * font, w * .92f);
      label(
          c,
          a,
          t + " " + condition + "  ·  " + feels + "  ·  " + range,
          w / 2,
          h * .29f,
          13 * font,
          w * .94f);
    } else {
      label(c, a, t + "  " + condition + "   ·   " + dateInfo, w / 2, h * .14f, 14 * font, w * .92f);
    }
    int count = compact ? 4 : 6;
    float last = 0;
    for (int j = 0; j < count; j++) {
      int i = f.start + j;
      float x = w * (j + .5f) / count;
      if (k == 1) {
        label(c, a, num(f.hour("precipitation_probability", i)) + "%", x, h * .52f, 11, w / count);
        Plot.icon(
            icons,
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
        if (j > 0) chart.drawLine(x - w / count, last, x, y, a);
        chart.drawCircle(x, y, 2.6f, a);
        last = y;
        label(c, a, temp(hi, fahr), x, h * .81f, 13 * font, w / count);
      }
    }
    return b;
  }

  static RemoteViews views(Context c, int k, int id, int w, int h) {
    Store s = Store.get(c);
    SharedPreferences p = s.p;
    boolean night = (c.getResources().getConfiguration().uiMode & 48) == 32;
    int mode = themeMode(p, k, id);
    int selection = widgetTheme(mode, p.getInt("theme", 0));
    RemoteViews v =
        new RemoteViews(
            c.getPackageName(), mode == WIDGET_SYSTEM ? R.layout.widget_dynamic : R.layout.widget);
    if (mode == WIDGET_SYSTEM) {
      Map<Integer, Bitmap> layers = new HashMap<>();
      layers.put(R.id.art, render(c, k, id, w, h, night, layers));
      for (Map.Entry<Integer, Bitmap> layer : layers.entrySet())
        v.setImageViewIcon(layer.getKey(), toIcon(layer.getValue()));
    } else if (selection == 4 && Build.VERSION.SDK_INT >= 31) {
      v.setIcon(
          R.id.art,
          "setImageIcon",
          toIcon(render(c, k, id, w, h, false, null)),
          toIcon(render(c, k, id, w, h, true, null)));
    } else {
      v.setImageViewIcon(R.id.art, toIcon(render(c, k, id, w, h, night, null)));
    }
    v.setOnClickPendingIntent(
        R.id.root,
        PendingIntent.getActivity(
            c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
    return v;
  }

  static synchronized void update(Context c, int k, int id) {
    AppWidgetManager m = AppWidgetManager.getInstance(c);
    Bundle b = m.getAppWidgetOptions(id);
    int w = max(80, min(440, b.getInt("appWidgetMinWidth", 250))),
        h = max(40, min(290, b.getInt("appWidgetMaxHeight", 100)));
    m.updateAppWidget(id, views(c, k, id, w, h));
  }
}
