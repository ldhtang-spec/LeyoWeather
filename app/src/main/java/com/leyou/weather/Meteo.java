package com.leyou.weather;

import java.time.*;
import java.util.*;

class Meteo {
  static final int WIDGET_APP = 0, WIDGET_SYSTEM = 1, WIDGET_CUSTOM = 2;

  static int inheritedTheme(int instance, int type, boolean legacyFollowApp) {
    if (instance >= 0) return instance;
    if (type >= 0) return type;
    return legacyFollowApp ? WIDGET_APP : WIDGET_CUSTOM;
  }

  static int widgetTheme(int mode, int applicationTheme) {
    return switch (mode) {
      case WIDGET_SYSTEM -> 4;
      case WIDGET_CUSTOM -> -1;
      default -> applicationTheme;
    };
  }

  static int activeTheme(int selection, boolean systemDark) {
    return selection == 4 ? (systemDark ? 2 : 1) : selection;
  }

  record SkyTime(boolean night, float x, float y, float light, float warmth) {}

  static boolean clearSky(int code, double cloud, double precipitation, double snow) {
    return code >= 0 && code <= 2 && !(cloud >= 85) && !(precipitation > 0) && !(snow > 0);
  }

  static SkyTime skyTime(int now, int rise, int set, boolean isDay) {
    if (rise < 0 || set <= rise || set > 86400) {
      // Polar day/night or unavailable ephemeris. Never invent a local sunrise.
      return new SkyTime(!isDay, .5f, .21f, isDay ? 1 : 0, 0);
    }
    boolean dark = now < rise || now >= set;
    int noon = rise < 43200 && set > 43200 ? 43200 : (rise + set) / 2;
    float u =
        dark
            ? (now < rise ? now + 86400 - set : now - set) / (float) (86400 - set + rise)
            : now < noon
                ? .5f * (now - rise) / (noon - rise)
                : .5f + .5f * (now - noon) / (set - noon);
    int edge = Math.min(now - rise, set - now);
    float light = edgeAlpha(edge + 2100, 4200);
    float warmth = 1 - edgeAlpha(Math.abs(edge), 3600);
    return new SkyTime(
        dark, .115f + .77f * u, .403f - .25f * (float) Math.sin(Math.PI * u), light, warmth);
  }

  // One overshoot and a small settling motion, with zero residual offset at rest.
  static float springOffset(float fraction) {
    float t = Math.max(0, Math.min(1, fraction));
    return (float) ((1 - t) * (1 - t) * (1 - t) * (Math.cos(9 * t) + Math.sin(9 * t) / 3));
  }

  static float edgeAlpha(int visible, int distance) {
    float v = Math.max(0f, Math.min(1f, visible / (float) distance));
    return v * v * (3 - 2 * v);
  }

  static String lunarDate(int month, int day, boolean leap) {
    String[] months = {"正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊"};
    String digits = "〇一二三四五六七八九十";
    String prefix = (leap ? "闰" : "") + months[month - 1] + "月";
    if (day <= 10) return prefix + "初" + digits.charAt(day);
    String tens = day >= 30 ? "三十" : day >= 20 ? "二十" : "十";
    return prefix + tens + (day % 10 == 0 ? "" : digits.substring(day % 10, day % 10 + 1)) + "日";
  }

  static String accessories(boolean female, int style) {
    return switch (style) {
      case 0 -> female ? "、百褶裙和打底裤" : "、长裤和运动鞋";
      case 1 -> "、长裤和运动鞋";
      case 2 -> female ? "和遮阳帽" : "、短裤和遮阳帽";
      case 3 -> "、短裤和遮阳帽";
      case 4, 5 -> female && style == 5 ? "、厚打底裤、围巾和短靴" : "、长裤、围巾和短靴";
      default -> "、针织帽、围巾和冬靴";
    };
  }

  // Apparent temperature already includes wind chill. Avoid subtracting it twice.
  static int clothing(double t, boolean snow, double wind, boolean female) {
    if (t < -5) return 6;
    if (snow || t < 5) return 7;
    if (t < 10) return 4;
    if (t < 15) return wind >= 25 ? 4 : 5;
    if (t < 20 || wind >= 30 && t < 24) return female ? 1 : 0;
    if (t < 24) return female ? 0 : 1;
    if (t < 30) return female ? 3 : 2;
    return female ? 2 : 3;
  }

  static String clothes(boolean female, int style) {
    String garment =
        switch (style) {
          case 0 -> female ? "薄开衫" : "轻便夹克";
          case 1 -> female ? "薄风衣" : "长袖衬衫";
          case 2 -> female ? "轻薄连衣裙" : "透气短袖";
          case 3 -> female ? "透气短袖" : "轻薄背心";
          case 4 -> female ? "毛衣外搭厚大衣" : "毛衣外搭防风外套";
          case 5 -> "保暖针织衫";
          case 6 -> "保暖内衣、厚羽绒服";
          default -> female ? "厚毛衣、保暖长大衣" : "厚毛衣、加厚派克服";
        };
    return garment + accessories(female, style);
  }

  static String airGrade(int index) {
    if (index < 0) return "暂无数据";
    if (index <= 50) return "良好";
    if (index <= 100) return "一般";
    if (index <= 150) return "敏感人群需注意";
    if (index <= 200) return "不健康";
    if (index <= 300) return "非常不健康";
    return "危险";
  }

  static String sky(int c) {
    return switch (c) {
      case 0 -> "晴";
      case 1 -> "晴间多云";
      case 2 -> "多云";
      case 3 -> "阴";
      case 45, 48 -> "雾";
      case 51, 53, 55 -> "毛毛雨";
      case 56, 57, 66, 67 -> "冻雨";
      case 61 -> "小雨";
      case 63 -> "中雨";
      case 65 -> "大雨";
      case 71, 77 -> "小雪";
      case 73 -> "中雪";
      case 75, 86 -> "大雪";
      case 80, 81 -> "阵雨";
      case 82 -> "强阵雨";
      case 85 -> "阵雪";
      case 95 -> "雷雨";
      case 96, 99 -> "雷雨伴冰雹";
      default -> "未知";
    };
  }

  static boolean snow(int c) {
    return c >= 71 && c <= 77 || c == 85 || c == 86;
  }

  static String dir(double v) {
    return Double.isFinite(v)
        ? new String[] {"北", "东北", "东", "东南", "南", "西南", "西", "西北"}[(int) ((v + 22.5) / 45) % 8]
        : "—";
  }

  static double age(Instant t) {
    return ((t.getEpochSecond() - 947182440) / 86400.0 % 29.53059 + 29.53059) % 29.53059;
  }

  static String moon(double age) {
    return new String[] {"新月", "蛾眉月", "上弦月", "盈凸月", "满月", "亏凸月", "下弦月", "残月"}
        [(int) Math.round(age * 8 / 29.53059) % 8];
  }

  static String num(double x) {
    return Double.isFinite(x) ? String.valueOf(Math.round(x)) : "—";
  }

  static String temp(double x, boolean f) {
    return num(f ? x * 1.8 + 32 : x) + "°";
  }

  static double[] coords(String s) {
    try {
      String[] a = s.trim().split("[,，\\s]+");
      if (a.length == 2) {
        double x = Double.parseDouble(a[0]), y = Double.parseDouble(a[1]);
        if (Math.abs(x) <= 90 && Math.abs(y) <= 180) return new double[] {x, y};
      }
    } catch (Exception ignored) {
    }
    return null;
  }
}
