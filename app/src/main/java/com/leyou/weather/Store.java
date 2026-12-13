package com.leyou.weather;

import static com.leyou.weather.Meteo.*;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import java.io.*;
import java.net.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

interface WeatherProvider {
  JSONObject fetch(String type, String query) throws Exception;
}

class OpenMeteoProvider implements WeatherProvider {
  final SharedPreferences p;

  OpenMeteoProvider(SharedPreferences p) {
    this.p = p;
  }

  public JSONObject fetch(String type, String query) throws Exception {
    String host =
        type.equals("forecast")
            ? "api"
            : type.equals("search") ? "geocoding-api" : "air-quality-api";
    String backup = p.getString("backup", "");
    Exception last = null;
    String log = "";
    for (int i = 0; i < (backup.isEmpty() ? 3 : 4); i++) {
      if (i > 0) Thread.sleep(400L << (i - 1));
      String base = i < 3 ? "https://" + host + ".open-meteo.com/v1" : backup + "/v1";
      long t = android.os.SystemClock.elapsedRealtime();
      HttpURLConnection c = null;
      try {
        c = (HttpURLConnection) new URL(base + "/" + type + "?" + query).openConnection();
        c.setConnectTimeout(5500);
        c.setReadTimeout(7000);
        c.setInstanceFollowRedirects(false);
        if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = c.getInputStream()) {
          byte[] b = new byte[8192];
          int n;
          while ((n = in.read(b)) != -1) {
            out.write(b, 0, n);
            if (out.size() > 2000000) throw new IOException("响应过大");
          }
        }
        JSONObject o = new JSONObject(out.toString("UTF-8"));
        if (type.equals("forecast") && new Forecast(o).stale()) throw new IOException("数据时间异常");
        if (type.equals("air-quality")) o.getJSONObject("current").getString("time");
        p.edit()
            .putString(
                type,
                log
                    + (i < 3 ? "直连" : "备用")
                    + "  "
                    + (android.os.SystemClock.elapsedRealtime() - t)
                    + " ms")
            .apply();
        return o;
      } catch (Exception e) {
        last = e;
        log += (i < 3 ? "直连 " : "备用 ") + e.getClass().getSimpleName() + " " + e.getMessage() + "\n";
        p.edit().putString(type, log).apply();
      } finally {
        if (c != null) c.disconnect();
      }
    }
    throw last;
  }
}

class Forecast {
  final JSONObject raw, c, h, d;
  final ZoneId zone;
  final LocalDateTime time;
  final int start;
  final int code;

  Forecast(JSONObject o) throws Exception {
    raw = o;
    c = o.getJSONObject("current");
    h = o.getJSONObject("hourly");
    d = o.getJSONObject("daily");
    zone = ZoneId.of(o.getString("timezone"));
    time = LocalDateTime.parse(c.getString("time"));
    code = c.getInt("weather_code");
    double temp = c.getDouble("temperature_2m");
    if (temp < -100
        || temp > 70
        || sky(code).equals("未知")
        || !time.toLocalDate().toString().equals(at(d, "time", 0))) throw new IOException("气象数据无效");
    int j = 0;
    while (j < h.getJSONArray("time").length()
        && LocalDateTime.parse(at(h, "time", j)).isBefore(time)) j++;
    start = j;
    for (int i = 0; i < 15; i++) {
      d.getJSONArray("temperature_2m_max").getDouble(i);
      d.getJSONArray("temperature_2m_min").getDouble(i);
      LocalDate.parse(at(d, "time", i));
    }
    for (int i = 0; i < start + 48; i++) {
      h.getJSONArray("temperature_2m").getDouble(i);
      h.getJSONArray("weather_code").getInt(i);
      LocalDateTime.parse(at(h, "time", i));
    }
  }

  static String at(JSONObject o, String k, int i) {
    JSONArray a = o.optJSONArray(k);
    return a == null || a.isNull(i) ? "—" : a.optString(i);
  }

  static double val(JSONObject o, String k, int i) {
    JSONArray a = o.optJSONArray(k);
    return a == null ? Double.NaN : a.optDouble(i);
  }

  double n(String k) {
    return c.optDouble(k);
  }

  double hour(String k, int i) {
    return val(h, k, i);
  }

  double day(String k, int i) {
    return val(d, k, i);
  }

  String sun(String key, int i) {
    String s = at(d, key, i);
    return s.contains("T") ? s.substring(11) : "—";
  }

  boolean stale() {
    return Math.abs(Duration.between(time, LocalDateTime.now(zone)).toMinutes()) >= 90;
  }
}

class Store extends SQLiteOpenHelper {
  static final ExecutorService pool = createPool();

  private static ExecutorService createPool() {
    ThreadPoolExecutor ex =
        new ThreadPoolExecutor(1, 3, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>());
    ex.allowCoreThreadTimeOut(true);
    return ex;
  }
  final SharedPreferences p;
  final WeatherProvider provider;
  static volatile Store instance;

  static synchronized Store get(Context c) {
    if (instance == null) instance = new Store(c.getApplicationContext());
    return instance;
  }

  Store(Context c) {
    super(c, "sky.db", null, 1);
    p = c.getSharedPreferences("leyo", 0);
    provider = new OpenMeteoProvider(p);
  }

  public void onCreate(SQLiteDatabase db) {
    db.execSQL("CREATE TABLE forecast(id TEXT PRIMARY KEY,body TEXT)");
  }

  public void onUpgrade(SQLiteDatabase db, int a, int b) {}

  JSONArray cities() {
    try {
      return new JSONArray(p.getString("cities", "[]"));
    } catch (Exception e) {
      return new JSONArray();
    }
  }

  String active() {
    return p.getString("active", "");
  }

  JSONObject city(String id) {
    JSONArray a = cities();
    for (int i = 0; i < a.length(); i++)
      if (a.optJSONObject(i).optString("id").equals(id)) return a.optJSONObject(i);
    return new JSONObject();
  }

  static JSONObject place(String title, double lat, double lon, boolean gps) throws Exception {
    String pair = String.format(Locale.US, "%.3f,%.3f", lat, lon);
    return new JSONObject()
        .put("id", gps ? "gps" : pair)
        .put("pair", pair)
        .put("title", title.isEmpty() ? pair : title)
        .put("stamp", System.currentTimeMillis());
  }

  void select(JSONObject x) throws Exception {
    JSONArray a = cities();
    String id = x.getString("id");
    int j = 0;
    while (j < a.length() && !a.getJSONObject(j).getString("id").equals(id)) j++;
    a.put(j, x);
    p.edit().putString("cities", a.toString()).putString("active", id).apply();
  }

  Forecast cached(String id) {
    String pair = city(id).optString("pair");
    try (Cursor cur =
        getReadableDatabase()
            .rawQuery("SELECT body FROM forecast WHERE id=?", new String[] {pair})) {
      if (cur.moveToFirst()) return new Forecast(new JSONObject(cur.getString(0)));
    } catch (Exception ignored) {
    }
    return null;
  }

  static final String CURRENT =
      "temperature_2m,apparent_temperature,weather_code,is_day,relative_humidity_2m,precipitation,snowfall,cloud_cover,surface_pressure,wind_speed_10m,wind_direction_10m,wind_gusts_10m";
  static final String HOURLY =
      "temperature_2m,apparent_temperature,weather_code,is_day,wind_speed_10m,precipitation_probability,precipitation,visibility,uv_index,snow_depth,dew_point_2m";
  static final String DAILY =
      "temperature_2m_max,temperature_2m_min,weather_code,precipitation_probability_max,wind_speed_10m_max,wind_direction_10m_dominant,sunrise,sunset,daylight_duration";

  synchronized Forecast refresh(String id, boolean force) throws Exception {
    Forecast old = cached(id);
    long now = System.currentTimeMillis();
    if (old != null
        && !force
        && old.raw.optInt("airSchema") == 2
        && now - old.raw.optLong("saved") < p.getInt("interval", 30) * 60000L
        && !old.stale()) return old;
    String pair = city(id).getString("pair");
    String q = "latitude=" + pair.replace(",", "&longitude=") + "&timezone=auto";
    JSONObject o =
        provider.fetch(
            "forecast",
            q + "&forecast_days=15&current=" + CURRENT + "&hourly=" + HOURLY + "&daily=" + DAILY);
    Forecast f = new Forecast(o);
    if (f.stale() || old != null && f.time.isBefore(old.time))
      throw new IOException("返回数据过期，请检查设备时间");
    o.put("saved", now).put("airSchema", 2);
    try {
      o.put(
          "air",
          Air.decode(
              provider.fetch(
                  "air-quality",
                  q
                      + "&current=us_aqi,european_aqi,"
                      + Air.FIELDS
                      + "&hourly="
                      + Air.FIELDS
                      + "&past_hours=1&forecast_hours=1")));
    } catch (Exception ignored) {
    }
    if (!city(id).optString("pair").equals(pair)) throw new IOException("城市已更改");
    getWritableDatabase()
        .execSQL("INSERT OR REPLACE INTO forecast VALUES (?,?)", new Object[] {pair, o.toString()});
    Alerts.refreshIfNeeded(p);
    return f;
  }
}
