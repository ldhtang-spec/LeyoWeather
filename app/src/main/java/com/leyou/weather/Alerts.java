package com.leyou.weather;

import android.content.SharedPreferences;
import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

/**
 * Fetches active official meteorological warnings from the China Meteorological Administration /
 * NMC network (www.nmc.cn, HTTPS, no API key, 15-minute cache). Cascades locally across
 * district/county -> municipal -> provincial -> national warnings so disasters are never missed.
 */
final class Alerts {
  record Warning(String title, String time, String url, String level, int color, String scope) {}

  private static final long CACHE_MS = 15 * 60 * 1000L;

  static List<Warning> forCity(SharedPreferences p, JSONObject city, String zoneId) {
    if (city == null) return Collections.emptyList();
    String country = city.optString("country");
    boolean inChina =
        "CN".equals(country)
            || (country.isEmpty()
                && ("Asia/Shanghai".equals(zoneId)
                    || "Asia/Urumqi".equals(zoneId)
                    || "Asia/Chongqing".equals(zoneId)));
    if (!inChina) return Collections.emptyList();
    String title = city.optString("title");
    if (title.isEmpty() || title.equals("当前位置")) return Collections.emptyList();
    return match(cachedFeed(p), title, city.optString("province"));
  }

  static void refreshIfNeeded(SharedPreferences p) {
    long last = p.getLong("nmc_stamp", 0);
    if (System.currentTimeMillis() - last < CACHE_MS && !p.getString("nmc_feed", "").isEmpty())
      return;
    HttpURLConnection c = null;
    try {
      c =
          (HttpURLConnection)
              new URL("https://www.nmc.cn/rest/findAlarm?pageNo=1&pageSize=600").openConnection();
      c.setConnectTimeout(5000);
      c.setReadTimeout(7500);
      c.setInstanceFollowRedirects(false);
      if (c.getResponseCode() != 200) return;
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      try (InputStream in = c.getInputStream()) {
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) != -1) {
          out.write(b, 0, n);
          if (out.size() > 900000) return;
        }
      }
      JSONObject root = new JSONObject(out.toString("UTF-8"));
      JSONObject data = root.optJSONObject("data");
      JSONObject page = data == null ? null : data.optJSONObject("page");
      JSONArray list = page == null ? null : page.optJSONArray("list");
      if (list != null)
        p.edit()
            .putString("nmc_feed", list.toString())
            .putLong("nmc_stamp", System.currentTimeMillis())
            .apply();
    } catch (Exception ignored) {
    } finally {
      if (c != null) c.disconnect();
    }
  }

  static JSONArray cachedFeed(SharedPreferences p) {
    try {
      String raw = p.getString("nmc_feed", "[]");
      return new JSONArray(raw);
    } catch (Exception ignored) {
      return new JSONArray();
    }
  }

  private static String stripAdmin(String raw) {
    if (raw == null) return "";
    return raw.trim()
        .replaceAll("附近$", "")
        .replaceAll("(省|市|区|县|旗|自治州|地区|盟|壮族自治区|回族自治区|维吾尔自治区|自治区|特别行政区)$", "");
  }

  private static Warning parse(String title, String time, String path, String scope) {
    String level =
        title.contains("红色")
            ? "红"
            : title.contains("橙色")
                ? "橙"
                : title.contains("黄色") ? "黄" : title.contains("蓝色") ? "蓝" : "警";
    int color =
        switch (level) {
          case "红" -> 0xffe53935;
          case "橙" -> 0xfffb8c00;
          case "黄" -> 0xfffbc02d;
          case "蓝" -> 0xff1e88e5;
          default -> 0xff546e7a;
        };
    String url =
        path.startsWith("http")
            ? path
            : path.isEmpty() ? "https://www.nmc.cn/publish/alarm.html" : "https://www.nmc.cn" + path;
    return new Warning(title, time, url, level, color, scope);
  }

  /** 4-tier cascade: District/County -> Municipal -> Provincial -> National (中央气象台). */
  static List<Warning> match(JSONArray list, String cityTitle, String province) {
    if (list == null || list.length() == 0) return Collections.emptyList();
    List<String[]> entries = new ArrayList<>(list.length());
    for (int i = 0; i < list.length(); i++) {
      JSONObject item = list.optJSONObject(i);
      if (item == null) continue;
      String t = item.optString("title");
      if (!t.isEmpty())
        entries.add(new String[] {t, item.optString("issuetime"), item.optString("url")});
    }
    return matchEntries(entries, cityTitle, province);
  }

  static List<Warning> matchEntries(List<String[]> entries, String cityTitle, String province) {
    if (entries == null || entries.isEmpty() || cityTitle == null || cityTitle.isEmpty())
      return Collections.emptyList();
    List<String> parts = new ArrayList<>();
    for (String part : cityTitle.split("[\\s　·]+")) {
      String clean = stripAdmin(part);
      if (clean.length() >= 2) parts.add(clean);
    }
    String district = parts.size() >= 2 ? parts.get(parts.size() - 1) : "";
    String city = !parts.isEmpty() ? parts.get(0) : "";
    String prov = stripAdmin(province);

    List<Warning> districtHits = new ArrayList<>();
    List<Warning> cityHits = new ArrayList<>();
    List<Warning> provHits = new ArrayList<>();
    List<Warning> nationalHits = new ArrayList<>();

    for (String[] item : entries) {
      String t = item[0];
      if (!district.isEmpty() && t.contains(district)) {
        districtHits.add(parse(t, item[1], item[2], "区县级预警"));
      } else if (!city.isEmpty() && t.contains(city)) {
        cityHits.add(parse(t, item[1], item[2], "市级预警"));
      } else if (!prov.isEmpty()
          && (t.startsWith(prov) || t.contains(prov + "省气象台") || t.contains(prov + "气象台"))
          && (t.contains("省气象台") || t.contains("自治区气象台") || t.contains("市气象台"))) {
        provHits.add(parse(t, item[1], item[2], "省级预警"));
      } else if (t.contains("中央气象台")) {
        nationalHits.add(parse(t, item[1], item[2], "中央气象台"));
      }
    }

    List<Warning> out =
        !districtHits.isEmpty()
            ? districtHits
            : !cityHits.isEmpty()
                ? cityHits
                : !provHits.isEmpty() ? provHits : nationalHits;
    return out.size() > 3 ? out.subList(0, 3) : out;
  }
}
