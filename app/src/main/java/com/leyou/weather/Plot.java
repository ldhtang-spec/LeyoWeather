package com.leyou.weather;

import static com.leyou.weather.Forecast.*;
import static com.leyou.weather.Meteo.*;
import static java.lang.Math.*;

import android.graphics.*;
import android.view.*;
import java.time.*;
import java.util.*;

class Plot extends View {
  final MainActivity a;
  final Forecast f;
  final int type;
  final float dp;
  final Paint p = new Paint(3);
  int selected = -1;

  Plot(MainActivity a, int type) {
    super(a);
    this.a = a;
    f = a.f;
    this.type = type;
    dp = a.dp;
    if (type == 0 || type == 1)
      setOnTouchListener(
          (v, e) -> {
            selected = min(47, max(0, (int) (e.getX() / a.px(66))));
            invalidate();
            if (e.getAction() == 1) a.hourInfo(selected);
            return true;
          });
  }

  protected void onMeasure(int w, int h) {
    if (type == 0 || type == 1) setMeasuredDimension(a.px(66 * 48), a.px(166));
    else super.onMeasure(w, h);
  }

  static void icon(Canvas c, Paint p, float x, float y, float r, int code, boolean day) {
    c.save();
    c.translate(x, y);
    c.scale(r / 24, r / 24);
    p.setShader(null);
    p.setStyle(Paint.Style.FILL);
    if (code <= 2) {
      c.save();
      if (code != 0) c.translate(7, -6);
      if (day) {
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(2.6f);
        p.setColor(0xffffdf81);
        for (int j = 0; j < 8; j++) {
          c.drawLine(0, -16, 0, -20, p);
          c.rotate(45);
        }
        p.setShader(
            new LinearGradient(-6, -10, 7, 9, 0xfffff8b2, 0xffffa521, Shader.TileMode.CLAMP));
        c.drawCircle(0, 0, 12, p);
        p.setShader(null);
      } else {
        p.setColor(0xffffefbf);
        Path m = new Path();
        m.addCircle(0, 0, 16, Path.Direction.CW);
        Path cut = new Path();
        cut.addCircle(7, -6, 14, Path.Direction.CW);
        m.op(cut, Path.Op.DIFFERENCE);
        c.drawPath(m, p);
      }
      c.restore();
    }
    if (code > 0) {
      c.translate(-2, code < 3 ? 4 : -3);
      p.setShader(
          new LinearGradient(
              0,
              -12,
              0,
              11,
              0xffffffff,
              code >= 95 ? 0xff809dca : 0xffb9dcfc,
              Shader.TileMode.CLAMP));
      Path b = new Path();
      b.moveTo(-13, 10);
      b.cubicTo(-26, 9, -24, -6, -13, -6);
      b.cubicTo(-9, -19, 10, -16, 11, -5);
      b.cubicTo(24, -6, 25, 10, 12, 10);
      b.close();
      c.drawPath(b, p);
      p.setShader(null);
      p.setStrokeWidth(3);
      p.setColor(0xff84e6ff);
      if (code >= 95) {
        p.setColor(0xffffda64);
        c.drawLine(3, 6, -3, 14, p);
        c.drawLine(-3, 14, 4, 14, p);
        c.drawLine(4, 14, -1, 23, p);
      } else if (code >= 51)
        for (int i = -1; i <= 1; i++) {
          if (snow(code)) {
            p.setColor(Color.WHITE);
            c.drawCircle(i * 10, 18, 2.6f, p);
          } else c.drawLine(i * 10, 15, i * 10 - 3, 21, p);
        }
      else if (code >= 45) {
        c.drawLine(-15, 15, 13, 15, p);
        c.drawLine(-8, 21, 18, 21, p);
      }
    }
    c.restore();
  }

  void label(Canvas c, String s, float x, float y, int sz, int color) {
    p.setShader(null);
    p.setColor(color);
    p.setTextSize(sz);
    p.setTextAlign(Paint.Align.CENTER);
    p.setStyle(Paint.Style.FILL);
    c.drawText(s, x, y, p);
  }

  protected void onDraw(Canvas c) {
    c.scale(dp, dp);
    float w = getWidth() / dp;
    if (type >= 100) {
      int i = type - 100;
      icon(c, p, w / 2, 17, 14, (int) f.day("weather_code", i), true);
      return;
    }
    if (type == 2) {
      LocalDateTime now = LocalDateTime.now(f.zone);
      if (f.sun("sunrise", 0).equals("—") || f.sun("sunset", 0).equals("—")) return;
      int from = LocalTime.parse(f.sun("sunrise", 0)).toSecondOfDay(),
          to = LocalTime.parse(f.sun("sunset", 0)).toSecondOfDay();
      float t = (now.toLocalTime().toSecondOfDay() - from) / (float) max(1, to - from);
      p.setColor(0x77ffffff);
      p.setStrokeWidth(1);
      c.drawLine(12, 78, w - 12, 78, p);
      Path path = new Path();
      path.moveTo(12, 78);
      path.quadTo(w / 2, -53, w - 12, 78);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(2);
      p.setColor(0xffffd990);
      c.drawPath(path, p);
      if (t >= 0 && t <= 1) icon(c, p, 12 + t * (w - 24), 78 - 262 * t * (1 - t), 14, 0, true);
      postInvalidateDelayed(60000);
      return;
    }
    if (type >= 10) {
      int i = type - 10;
      float lo = 99, hi = -99;
      for (int j = 0; j < a.days(); j++) {
        lo = min(lo, (float) f.day("temperature_2m_min", j));
        hi = max(hi, (float) f.day("temperature_2m_max", j));
      }
      p.setStrokeCap(Paint.Cap.ROUND);
      p.setStrokeWidth(5);
      p.setColor(0x30ffffff);
      c.drawLine(4, 17, w - 4, 17, p);
      p.setAlpha(255);
      p.setShader(new LinearGradient(0, 0, w, 0, 0xff6fdbff, 0xffffdb89, Shader.TileMode.CLAMP));
      c.drawLine(
          4 + ((float) f.day("temperature_2m_min", i) - lo) * (w - 8) / max(1, hi - lo),
          17,
          4 + ((float) f.day("temperature_2m_max", i) - lo) * (w - 8) / max(1, hi - lo),
          17,
          p);
      p.setShader(null);
      return;
    }
    float lo = 100, hi = -100;
    for (int i = f.start; i < f.start + 48; i++) {
      float n = (float) f.hour("temperature_2m", i);
      hi = max(hi, n);
      lo = min(lo, n);
    }
    Path curve = new Path();
    float last = 0;
    for (int j = 0; j < 48; j++) {
      int i = f.start + j;
      float x = 33 + 66 * j;
      if (j == selected) {
        p.setColor(0x23ffffff);
        c.drawRoundRect(x - 30, 0, x + 30, 166, 16, 16, p);
      }
      LocalDateTime time = LocalDateTime.parse(at(f.h, "time", i));
      label(c, a.clock(time.toLocalTime()), x, 17, 12, 0xffdaedff);
      double prob = f.hour("precipitation_probability", i);
      if (type == 1) {
        p.setColor(0xff8bdfff);
        if (Double.isFinite(prob))
          c.drawRoundRect(x - 10, 132 - (float) prob * .79f, x + 10, 134, 6, 6, p);
        label(c, at(f.h, "precipitation", i) + "mm", x, 45, 11, Color.WHITE);
      } else {
        icon(c, p, x, 43, 15, (int) f.hour("weather_code", i), f.hour("is_day", i) == 1);
        float temp = (float) f.hour("temperature_2m", i),
            y = 124 - (temp - lo) * 31 / max(1, hi - lo);
        label(c, a.temp(temp), x, y - 12, 16, Color.WHITE);
        if (j == 0) curve.moveTo(x, y);
        else curve.cubicTo(x - 33, last, x - 33, y, x, y);
        last = y;
        p.setColor(0xffffffff);
        c.drawCircle(x, y, 2.6f, p);
      }
      label(c, num(prob) + "%", x, 155, 12, 0xffa6eaff);
    }
    if (type == 0) {
      p.setStrokeWidth(1.6f);
      p.setStyle(Paint.Style.STROKE);
      p.setColor(0xffaeeeff);
      c.drawPath(curve, p);
    }
  }
}
