package com.leyou.weather;

import java.time.*;
import java.util.*;

class Meteo {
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

  static int wardrobe(int month, boolean south, double feels, boolean snow, double wind) {
    int local = (month - 1 + (south ? 6 : 0)) % 12 + 1;
    if (feels < 5 || snow) return 3;
    if (feels >= 26) return 1;
    if (feels < 14 || wind >= 30) return 2;
    if (local >= 6 && local <= 8 && feels >= 21) return 1;
    return local >= 9 && local <= 11 ? 2 : 0;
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
