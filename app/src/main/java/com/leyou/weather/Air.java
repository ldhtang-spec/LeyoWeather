package com.leyou.weather;

import java.time.LocalDateTime;
import java.util.Arrays;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Regional reference indices. CAMS gives instantaneous model values, not monitoring-station
 * measurements.
 */
final class Air {
  static final String FIELDS = "pm2_5,pm10,ozone,nitrogen_dioxide,sulphur_dioxide,carbon_monoxide";
  static final String[] KEYS = FIELDS.split(",");
  static final int[] POINTS = {0, 50, 100, 150, 200, 300, 400, 500};
  // HJ 633—2026 table 3, hourly. CO is in tenths of mg/m³, the others are in µg/m³.
  static final int[][] LIMITS = {
    {0, 35, 60, 115, 150, 250, 350, 500},
    {0, 50, 120, 250, 350, 420, 500, 600},
    {0, 160, 200, 300, 400, 800, 1000, 1200},
    {0, 100, 200, 700, 1200, 2340, 3090, 3840},
    {0, 150, 500, 650, 800},
    {0, 50, 100, 350, 600, 900, 1200, 1500}
  };

  enum Standard {
    CN,
    EU,
    US,
    REFERENCE
  }

  static Standard regional(String country, String zone) {
    if ("CN".equals(country)) return Standard.CN;
    if ("US".equals(country)) return Standard.US;
    if (!country.isEmpty()
        && Arrays.asList(
                "AT BE BG HR CY CZ DK EE FI FR DE GR HU IE IT LV LT LU MT NL PL PT RO SK SI ES SE NO IS LI CH"
                    .split(" "))
            .contains(country)) return Standard.EU;
    if (country.isEmpty()) {
      if (zone.equals("Asia/Shanghai")
          || zone.equals("Asia/Urumqi")
          || zone.equals("Asia/Chongqing")) return Standard.CN;
      if (Arrays.asList(
              "Europe/Paris Europe/Rome Europe/Berlin Europe/Lisbon Europe/Amsterdam Europe/Brussels Europe/Vienna Europe/Zurich Europe/Stockholm Europe/Madrid Europe/Prague Europe/Oslo Europe/Dublin Europe/Helsinki Europe/Athens Europe/Warsaw Europe/Copenhagen Europe/Budapest"
                  .split(" "))
          .contains(zone)) return Standard.EU;
      if (Arrays.asList(
              "America/New_York America/Chicago America/Denver America/Phoenix America/Los_Angeles America/Detroit America/Anchorage Pacific/Honolulu"
                  .split(" "))
          .contains(zone)) return Standard.US;
    }
    return Standard.REFERENCE;
  }

  static int subIndex(int pollutant, double micrograms) {
    if (!Double.isFinite(micrograms) || micrograms < 0) return -1;
    int concentration = (int) Math.rint(pollutant == 5 ? micrograms / 100.0 : micrograms);
    int[] b = LIMITS[pollutant];
    for (int i = 1; i < b.length; i++)
      if (concentration <= b[i]) {
        int span = b[i] - b[i - 1];
        int delta = (concentration - b[i - 1]) * (POINTS[i] - POINTS[i - 1]);
        return POINTS[i - 1] + (delta + span - 1) / span;
      }
    return POINTS[b.length - 1];
  }

  static int chinese(double[] values) {
    int highest = 0;
    boolean missing = false;
    for (int i = 0; i < KEYS.length; i++) {
      int v = subIndex(i, values[i]);
      if (v < 0) missing = true;
      highest = Math.max(highest, v);
    }
    return missing && highest <= 100 ? -1 : highest;
  }

  // Trapezoidal approximation of the last hour from two adjacent model samples.
  static JSONObject decode(JSONObject data) throws Exception {
    JSONObject now = data.getJSONObject("current");
    JSONObject hours = data.optJSONObject("hourly");
    now.put("schema", 2);
    if (hours == null) return now;
    JSONArray times = hours.optJSONArray("time");
    if (times == null || times.length() != 2 || !times.optString(1).equals(now.optString("time")))
      return now;
    if (!LocalDateTime.parse(times.getString(0))
        .plusHours(1)
        .equals(LocalDateTime.parse(times.getString(1)))) return now;
    double[] values = new double[KEYS.length];
    JSONObject means = new JSONObject();
    for (int i = 0; i < KEYS.length; i++) {
      double a = Forecast.val(hours, KEYS[i], 0), b = Forecast.val(hours, KEYS[i], 1);
      values[i] = a >= 0 && b >= 0 ? (a + b) / 2 : Double.NaN;
      if (Double.isFinite(values[i])) means.put(KEYS[i], Math.rint(values[i]));
    }
    return now.put("means", means).put("cn_index", chinese(values));
  }

  final Standard standard;
  final int index;
  final String label, grade;
  final JSONObject levels;

  Air(Forecast f, JSONObject city) {
    standard = regional(city.optString("country"), f.zone.getId());
    JSONObject source = f.raw.optJSONObject("air");
    label =
        switch (standard) {
          case CN -> "中国标准参考值";
          case EU -> "欧洲空气指数";
          case US -> "美国标准";
          case REFERENCE -> "美国标准（备用）";
        };
    String key =
        standard == Standard.CN ? "cn_index" : standard == Standard.EU ? "european_aqi" : "us_aqi";
    index = source == null ? -1 : source.optInt(key, -1);
    grade = grade(standard, index);
    levels =
        source == null ? null : standard == Standard.CN ? source.optJSONObject("means") : source;
  }

  static String grade(Standard s, int n) {
    if (n < 0) return "暂无数据";
    if (s == Standard.CN)
      return n <= 50
          ? "优"
          : n <= 100 ? "良" : n <= 150 ? "轻度污染" : n <= 200 ? "中度污染" : n <= 300 ? "重度污染" : "严重污染";
    if (s == Standard.EU)
      return n <= 20
          ? "好"
          : n <= 40 ? "尚可" : n <= 60 ? "一般" : n <= 80 ? "差" : n <= 100 ? "很差" : "极差";
    return Meteo.airGrade(n);
  }

  boolean poor() {
    return index > (standard == Standard.EU ? 60 : 100);
  }
}
