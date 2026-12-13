package com.leyou.weather;

import static java.lang.Math.*;

import android.content.Context;
import android.location.*;
import java.io.*;
import java.util.*;

final class Places {
  record Label(String title, String detail, boolean approximate, String country, String province) {
    Label(String title, String detail, boolean approximate) {
      this(title, detail, approximate, "", "");
    }
  }

  static String clean(String v) {
    return v == null ? "" : v.trim();
  }

  static String homeTitle(String value) {
    String full = clean(value);
    if (full.isEmpty()) return "当前位置";
    String[] parts = full.split("[\\s　·]+");
    for (int i = parts.length - 1; i >= 0; i--) {
      String part = parts[i];
      if (!part.matches(".+[区县旗](附近)?")) continue;
      int city = part.lastIndexOf('市');
      if (city > 0 && city + 1 < part.length() - 1) return part.substring(city + 1);
      return part;
    }
    return full;
  }

  static Label resolve(Context c, Location fix, boolean fine) {
    double lat = fix.getLatitude(), lon = fix.getLongitude();
    if (Geocoder.isPresent())
      try {
        List<Address> results =
            new Geocoder(c, Locale.SIMPLIFIED_CHINESE).getFromLocation(lat, lon, 3);
        if (results != null)
          for (Address a : results) {
            String city = clean(a.getLocality()),
                district = clean(a.getSubLocality()),
                county = clean(a.getSubAdminArea());
            if (city.isEmpty()) city = county;
            if (city.isEmpty() && clean(a.getAdminArea()).endsWith("市"))
              city = clean(a.getAdminArea());
            if (district.isEmpty() && !county.equals(city)) district = county;
            String road =
                fine && fix.hasAccuracy() && fix.getAccuracy() <= 100
                    ? clean(a.getThoroughfare())
                    : "";
            if (city.isEmpty() || city.matches("[0-9., +\\-]+")) continue;
            if (district.equals(city)) district = "";
            if (road.equals(district) || road.equals(city)) road = "";
            return new Label(
                city + " " + district,
                road,
                false,
                clean(a.getCountryCode()),
                clean(a.getAdminArea()));
          }
      } catch (Exception ignored) {
      }
    try (InputStream in = c.getAssets().open("places.bin")) {
      Label local = nearest(in, lat, lon, fine && fix.hasAccuracy() && fix.getAccuracy() < 500);
      if (local != null) return local;
    } catch (IOException ignored) {
    }
    return new Label("当前位置", "暂未获取地名，可重新定位", true);
  }

  // Gazetteer points are not administrative boundaries. Never present a nearest point as an exact
  // address.
  static Label nearest(InputStream stream, double lat, double lon, boolean fine)
      throws IOException {
    DataInputStream in = new DataInputStream(new BufferedInputStream(stream, 32768));
    double scale = cos(toRadians(lat)), best = 35;
    String[] hit = null;
    while (true) {
      int a;
      try {
        a = in.readInt();
      } catch (EOFException end) {
        break;
      }
      double dy = a / 1e5 - lat;
      if (dy > .32) break;
      double dx = (in.readInt() / 1e5 - lon) * scale;
      int len = in.readUnsignedShort();
      double km = sqrt(dx * dx + dy * dy) * 111.2;
      if (km >= best) {
        in.skipBytes(len);
        continue;
      }
      byte[] b = new byte[len];
      in.readFully(b);
      hit = new String(b, java.nio.charset.StandardCharsets.UTF_8).split("\\|", -1);
      best = km;
    }
    if (hit == null) return null;
    String city = hit[0], area = best < 10 ? hit[1] : "", town = hit[2];
    boolean close = fine && !town.isEmpty() && best < (town.endsWith("街道") ? 1.6 : 4);
    String title = city + (area.isEmpty() ? "" : " " + area);
    return new Label(title + (close ? "" : "附近"), close ? town + "附近" : "离线地名 · 约略位置", true);
  }
}
