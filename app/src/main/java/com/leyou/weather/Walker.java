package com.leyou.weather;

import static com.leyou.weather.Meteo.*;
import static java.lang.Math.*;

import android.graphics.*;

/** Articulated traveller. Local origin is the centre of the footprint. */
final class Walker {
  final Paint p = new Paint(3);
  final Path shape = new Path();
  final int coat, pants, shoes, skin = 0xffffc097, hair = 0xff372831, trim = 0xfffff4d0;
  final boolean umbrella, cold, frost, hot, windy;
  final String outfit;
  final long born = android.os.SystemClock.uptimeMillis();

  static final String[][] styles = {
    {"薄荷夹克", "牛仔衬衫", "海魂短袖", "运动背心", "琥珀风衣", "格纹毛衣", "橙色羽绒服", "深蓝派克服"},
    {"樱花开衫", "浅绿风衣", "雏菊连衣裙", "条纹短袖", "焦糖大衣", "莓果针织衫", "紫色羽绒服", "雪白长大衣"}
  };
  static final int[][] palette = {
    {
      0xff29bba4, 0xff3876be, 0xfffff6df, 0xff1cabb5, 0xffe99c22, 0xffb95039, 0xffed632e, 0xff245584
    },
    {0xfff58dab, 0xff6fc7ae, 0xffffce55, 0xff83d6f4, 0xffc87743, 0xffad4964, 0xff9870d9, 0xffe6effc}
  };
  final boolean female, alternate, skirt, longCoat;
  final int season, style;
  final String styleName;

  Walker(Forecast f, int gender, int look) {
    female = gender == 1;
    double t = f == null ? 19 : f.n("apparent_temperature");
    double wind = f == null ? 0 : f.n("wind_speed_10m");
    int auto =
        f == null
            ? 0
            : wardrobe(
                f.time.getMonthValue(), f.raw.optDouble("latitude") < 0, t, snow(f.code), wind);
    style = look == 0 ? auto * 2 + (f == null ? 0 : f.time.getDayOfYear() % 2) : look - 1;
    season = style / 2;
    alternate = style % 2 == 1;
    styleName = styles[gender][style];
    frost = season == 3;
    cold = season >= 2;
    hot = season == 1;
    skirt = female && (style == 0 || style == 2 || style == 5);
    longCoat = style == 4 || female && (style == 1 || style == 7);
    windy = wind >= 25;
    umbrella = f != null && f.code >= 51 && !snow(f.code) && f.code < 95 && !windy;
    coat = palette[gender][style];
    pants = hot ? 0xff207f91 : style == 1 || style == 5 ? 0xff523a4f : 0xff223453;
    shoes = cold ? 0xff673933 : 0xfffdf3da;
    outfit =
        (t < 0
                ? "厚羽绒服、针织帽、围巾和防滑冬靴"
                : t < 10 ? "保暖夹克、长裤和短靴" : t >= 26 ? "透气短袖、短裤和遮阳帽" : t < 18 ? "长袖外套和长裤" : "轻薄长袖和长裤")
            + (f == null ? "" : umbrella
                ? "，出门带伞"
                : windy ? "，注意防风" : snow(f.code) ? "，雪天注意防滑" : f.code >= 95 ? "，雷雨时尽量留在室内" : "");
    p.setStrokeCap(Paint.Cap.ROUND);
    p.setStrokeJoin(Paint.Join.ROUND);
  }

  void line(Canvas c, int color, float size, float x, float y, float a, float b) {
    p.setColor(color);
    p.setStrokeWidth(size);
    p.setStyle(Paint.Style.STROKE);
    c.drawLine(x, y, a, b, p);
  }

  void dot(Canvas c, int color, float x, float y, float r) {
    p.setStyle(Paint.Style.FILL);
    p.setColor(color);
    c.drawCircle(x, y, r, p);
  }

  void box(Canvas c, int color, float x, float y, float a, float b, float r) {
    p.setStyle(Paint.Style.FILL);
    p.setColor(color);
    c.drawRoundRect(x, y, a, b, r, r, p);
  }

  void leg(Canvas c, float stride, boolean rear, float lift) {
    int ink = rear ? 0xff112645 : pants;
    float heel = stride * 13 + (rear ? 4 : -4), knee = heel * .52f - 3, foot = -5 - lift;
    line(c, hot ? skin : ink, 7, knee, -18, heel, foot);
    line(c, ink, 10, rear ? 3 : -3, -33, knee, -18);
    line(c, shoes, 7, heel, foot, heel - 6, foot + 1);
    if (cold) line(c, shoes, 8, heel, foot, heel, foot - 5);
    line(c, 0xff17263c, 2, heel + 3, foot + 4, heel - 9, foot + 4);
  }

  void draw(Canvas c, float w, float h, float speed, boolean still) {
    float age =
        still || speed == 0 ? 12 : (android.os.SystemClock.uptimeMillis() - born) * .001f * speed;
    float u = min(1, age / 2.65f),
        walk = min(1, (1 - u) * 7),
        stride = (float) sin(age * 9.48) * walk;
    float scale = min(w * .0031f, h * .00136f);
    float x = w * (1.13f - .34f * u), y = h * .565f;
    figure(c, x, y, scale, age, stride, walk);
  }

  void figure(Canvas c, float x, float y, float scale, float age, float stride, float walk) {
    c.save();
    c.translate(x, y);
    c.scale(scale, scale);
    p.setColor(0x55041733);
    p.setStyle(Paint.Style.FILL);
    c.drawOval(-25, -3, 24, 3, p);
    leg(c, -stride, true, max(0, (float) sin(age * 9.48 + 1.57) * walk * 5));
    leg(c, stride, false, max(0, -(float) sin(age * 9.48 + 1.57) * walk * 5));
    c.translate(0, -abs(stride) * 2 + (float) sin(age * 2) * .75f);
    if (umbrella) {
      line(c, 0xffd1deec, 2, -21, -45, -21, -108);
      p.setStyle(Paint.Style.FILL);
      p.setColor(0xffffbd32);
      shape.reset();
      shape.moveTo(-63, -88);
      shape.cubicTo(-50, -116, 9, -116, 21, -88);
      for (int j = 0; j < 4; j++) shape.rQuadTo(-10, -6, -21, 0);
      c.drawPath(shape, p);
      p.setColor(0xffffdf74);
      shape.reset();
      shape.moveTo(-42, -91);
      shape.quadTo(-22, -130, 0, -91);
      shape.close();
      c.drawPath(shape, p);
    }
    line(c, coat, 9, -8, -55, umbrella ? -20 : -13 + stride * 11, umbrella ? -48 : -35);
    if (umbrella) dot(c, skin, -21, -48, 4);
    if (!female || alternate) {
      box(c, 0xff153658, 5, -56, 21, -32, 6);
      box(c, 0xff417992, 11, -53, 21, -38, 4);
      line(c, 0xff8cc5cb, 2, 14, -46, 20, -46);
    }
    int shade = Scene.blend(coat, 0xff572440, .25f);
    box(c, shade, -15, -60, 13, -26, 9);
    box(c, coat, -15, -60, 9, -29, 9);
    if (skirt || longCoat) {
      int fabric = longCoat || hot ? coat : style == 5 ? 0xff653956 : 0xff414778;
      float hem = -14 + (float) sin(age * 4) * 1.2f;
      shape.reset();
      shape.moveTo(-13, -39);
      shape.lineTo(10, -39);
      shape.lineTo(18, hem);
      shape.quadTo(0, hem + 4, -19, hem);
      shape.close();
      p.setColor(fabric);
      c.drawPath(shape, p);
      if (skirt) for (int i = -2; i <= 2; i++) line(c, 0x55ffffff, 1, i * 4, -36, i * 6, hem - 1);
      if (style == 2)
        for (int i = -1; i <= 1; i++) {
          dot(c, trim, i * 10, -25 + i * 3, 2.4f);
          dot(c, 0xffea8028, i * 10, -25 + i * 3, 1);
        }
      if (longCoat) {
        box(c, shade, -15, -39, 12, -36, 1);
        dot(c, trim, -8, -37, 1.8f);
      }
    }
    if (frost && !alternate)
      for (int i = 0; i < 3; i++) line(c, shade, 1, -14, -34 - i * 7, 8, -34 - i * 7);
    if (hot && !skirt && (!alternate || female)) {
      for (int i = 0; i < 4; i++) line(c, 0xff2d6291, 2, -13, -34 - i * 5, 8, -34 - i * 5);
    } else if (style == 5) {
      for (int i = 0; i < 3; i++) {
        line(c, 0x88ffebaf, 1, -14, -40 - i * 6, 8, -40 - i * 6);
        line(c, 0x88ffebaf, 1, -10 + i * 6, -55, -10 + i * 6, -38);
      }
    } else if (!hot) {
      line(c, trim, 1.2f, -10, -55, -10, -30);
      for (int i = 0; i < 3; i++) dot(c, trim, -7, -51 + i * 6, 1.15f);
    }
    if (!female || alternate) line(c, 0xff20425c, 3, 5, -57, 10, -39);
    else {
      line(c, 0xff733844, 1.8f, 6, -55, 1, -35);
      box(c, 0xffb74453, -4, -37, 11, -27, 3);
    }
    float hand = 6 - stride * 15;
    line(c, hot ? skin : shade, 8, 6, -46, hand, -34);
    line(c, hot && alternate && !female ? skin : coat, 10, 4, -53, 6, hot ? -47 : -43);
    dot(c, cold ? 0xff233955 : skin, hand, -33, 4);
    if (female) {
      float swing = (float) sin(age * 3) * 2;
      line(c, hair, 9, 9, -75, 17, -68);
      line(c, hair, 8, 17, -68, 19 + swing, -56);
      dot(c, 0xfffb7092, 12, -74, 3);
    }
    dot(c, hair, -3, -71, 16);
    dot(c, skin, -8, -69, 13);
    dot(c, skin, -20, -68, 2.7f);
    box(c, hair, -1, -81, 10, -64, 4);
    dot(c, skin, 0, -68, 3);
    if (age % 4.3f > .17f) dot(c, hair, -15, -71, 1.9f);
    else line(c, hair, 1, -17, -71, -14, -71);
    dot(c, 0xfff29175, -10, -66, 2.5f);
    line(c, 0xff953e3c, 1, -17, -63, -15, -64);
    if (frost) {
      float flap = (float) sin(age * 4) * 3;
      line(c, 0xffffbd39, 6, 3, -58, 25, -52 + flap);
      line(c, 0xffffbd39, 5, 23, -52 + flap, 32, -55 + flap);
      box(c, 0xffffc640, -17, -62, 12, -55, 4);
      c.save();
      c.clipRect(-25, -100, 16, -78);
      dot(c, female ? 0xff993a69 : 0xff155076, -4, -81, 15);
      c.restore();
      box(c, female ? 0xffed84a5 : 0xff21648a, -21, -84, 13, -76, 4);
      for (int j = 0; j < 8; j++) line(c, 0xff5b91ac, 1, -18 + j * 4, -82, -18 + j * 4, -78);
      dot(c, trim, -2, -96, 5);
    } else {
      box(c, hair, -20, -85, 7, -76, 5);
      if (cold) {
        box(c, 0xfff9c97b, -17, -63, 11, -55, 4);
        line(c, 0xfff9c97b, 5, 7, -58, 23, -49 + (float) sin(age * 3) * 3);
        dot(c, 0xff6d363a, -4, -85, 8);
        box(c, 0xffa23f40, -21, -88, 11, -79, 5);
      }
      if (hot) {
        box(c, female ? 0xfff5cd8a : 0xfff29c27, -20, -88, 10, -77, 6);
        line(c, 0xfffbd368, 4, -28, -77, female ? 18 : -1, -77);
        if (female) line(c, 0xffb74742, 3, -19, -81, 9, -81);
      }
      if (female) dot(c, trim, 0, -65, 1.7f);
    }
    c.restore();
  }
}
