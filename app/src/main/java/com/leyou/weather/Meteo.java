package com.leyou.weather;

import java.time.*;
import java.util.*;

class Meteo {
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
