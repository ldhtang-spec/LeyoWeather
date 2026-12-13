package com.leyou.weather;

import android.content.SharedPreferences;
import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

/**
 * Fetches active official meteorological warnings from China NMC (www.nmc.cn) over HTTPS without an
 * API key, cached for 15 minutes and matched locally to the active Chinese city/district.
 */
final class Alerts {
  record Warning(String title, String time, String url, String level, int color) {}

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
    return match(cachedFeed(p), title);
  }

  static void refreshIfNeeded(SharedPreferences p) {
    long last = p.getLong("nmc_stamp", 0);
    if (System.currentTimeMillis() - last < CACHE_MS && !p.getString("nmc_feed", "").isEmpty())
      return;
    HttpURLConnection c = null;
    try {
      c =
          (HttpURLConnection)
              new URL("https://www.nmc.cn/rest/findAlarm?pageNo=1&pageSize=200").openConnection();
      c.setConnectTimeout(5000);
      c.setReadTimeout(6500);
      c.setInstanceFollowRedirects(false);
      if (c.getResponseCode() != 200) return;
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      try (InputStream in = c.getInputStream()) {
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) != -1) {
          out.write(b, 0, n);
          if (out.size() > 600000) return;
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

  static List<Warning> match(JSONArray list, String cityTitle) {
    if (list == null || list.length() == 0 || cityTitle == null || cityTitle.isEmpty())
      return Collections.emptyList();
    List<String> tokens = new ArrayList<>();
    for (String part : cityTitle.split("[\\s　·]+")) {
      String clean = part.replaceAll("附近$", "").replaceAll("(省|市|区|县|旗|自治州|地区|盟)$", "");
      if (clean.length() >= 2) tokens.add(clean);
    }
    if (tokens.isEmpty()) return Collections.emptyList();
    // Prefer more specific (district/county) token at the end, then city token
    Collections.reverse(tokens);
    List<Warning> exact = new ArrayList<>(), broader = new ArrayList<>();
    for (int i = 0; i < list.length(); i++) {
      JSONObject item = list.optJSONObject(i);
      if (item == null) continue;
      String t = item.optString("title");
      if (t.isEmpty()) continue;
      int hit = -1;
      for (int k = 0; k < tokens.size(); k++) {
        if (t.contains(tokens.get(k))) {
          hit = k;
          break;
        }
      }
      if (hit < 0) continue;
      String level =
          t.contains("红色")
              ? "红"
              : t.contains("橙色") ? "橙" : t.contains("黄色") ? "黄" : t.contains("蓝色") ? "蓝" : "警";
      int color =
          switch (level) {
            case "红" -> 0xffe53935;
            case "橙" -> 0xfffb8c00;
            case "黄" -> 0xfffbc02d;
            case "蓝" -> 0xff1e88e5;
            default -> 0xff546e7a;
          };
      String path = item.optString("url");
      String url =
          path.startsWith("http")
              ? path
              : path.isEmpty() ? "https://www.nmc.cn/publish/alarm.html" : "https://www.nmc.cn" + path;
      Warning w = new Warning(t, item.optString("issuetime"), url, level, color);
      if (hit == 0) exact.add(w);
      else broader.add(w);
    }
    List<Warning> out = !exact.isEmpty() ? exact : broader;
    return out.size() > 3 ? out.subList(0, 3) : out;
  }
}
