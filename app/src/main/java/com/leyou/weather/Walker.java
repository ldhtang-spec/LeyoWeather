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
  final double feels;
  final long born = android.os.SystemClock.uptimeMillis();

  static final int[][] palette = {
    {
      0xff29bba4, 0xff3876be, 0xfffff6df, 0xff1cabb5, 0xffe99c22, 0xffb95039, 0xffed632e, 0xff245584
    },
    {0xfff58dab, 0xff6fc7ae, 0xffffce55, 0xff83d6f4, 0xffc87743, 0xffad4964, 0xff9870d9, 0xffe6effc}
  };
  final boolean female, alternate, skirt, longCoat;
  final int season, style;

  Walker(Forecast f, int gender, int look) {
    female = gender == 1;
    double t = f.n("apparent_temperature");
    double wind = f.n("wind_speed_10m");
    feels = Double.isFinite(t) ? t : f.n("temperature_2m");
    int recommended = clothing(feels, snow(f.code), wind, female);
    style = look >= 1 && look <= 8 ? look - 1 : recommended;
    season = style / 2;
    alternate = style % 2 == 1;

    frost = season == 3;
    cold = season >= 2;
    hot = season == 1;
    skirt = female && (style == 0 || style == 2 || style == 5);
    longCoat = style == 4 || female && (style == 1 || style == 7);
    windy = wind >= 25;
    umbrella = f != null && f.code >= 51 && !snow(f.code) && f.code < 95 && !windy;
    coat = palette[gender][style];
    highlight = Scene.blend(coat, 0xffffffff, .29f);
    shade = Scene.blend(coat, 0xff282544, .34f);
    cloth = satin(-14, 14, highlight, coat, shade);
    quilt =
        new LinearGradient(
            0,
            0,
            0,
            7.5f,
            new int[] {
              Scene.blend(coat, 0xff291831, .38f),
              highlight,
              coat,
              shade,
              Scene.blend(shade, 0xff231631, .42f)
            },
            new float[] {0, .22f, .5f, .86f, 1},
            Shader.TileMode.CLAMP);
    pants = hot ? 0xff207f91 : style == 1 || style == 5 ? 0xff523a4f : 0xff223453;
    shoes = cold ? 0xff673933 : 0xfffdf3da;
    String advice = clothes(female, recommended);
    if (f != null) {
      double low = feels;
      boolean rainSoon = false;
      for (int i = f.start; i < f.start + 4; i++) {
        double next = f.hour("apparent_temperature", i);
        if (Double.isFinite(next)) low = Math.min(low, next);
        rainSoon |= f.hour("precipitation_probability", i) >= 60;
      }
      if (feels < -10) advice += "，内加抓绒层和保暖裤";
      if (snow(f.code)) advice += "，雪天穿防滑鞋";
      else if (f.code >= 95) advice += "，雷雨时尽量留在室内";
      else if (umbrella) advice += "，出门带伞";
      else if (f.code >= 51 || rainSoon) advice += "，备好防水外层";
      if (windy) advice += "，外层注意防风";
      if (feels - low >= 5 && low < 21)
        advice += "。未来4小时体感下降明显，" + (low < 5 ? "备好保暖层" : "带件可穿脱的外套");
    }
    outfit = advice;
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

  // The pivot is the centre of the pelvis. Both portraits use the same vertical
  // axis through the ankle midpoint, pelvis, collar and crown.
  private static final java.util.Map<String, Path> patterns = new java.util.HashMap<>();

  private static Path path(String data) {
    Path result = patterns.get(data);
    if (result != null) return result;
    Path b = new Path();
    String[] tokens = data.split(" ");
    int i = 0;
    while (i < tokens.length) {
      switch (tokens[i++]) {
        case "M" -> b.moveTo(Float.parseFloat(tokens[i++]), Float.parseFloat(tokens[i++]));
        case "L" -> b.lineTo(Float.parseFloat(tokens[i++]), Float.parseFloat(tokens[i++]));
        case "Q" ->
            b.quadTo(
                Float.parseFloat(tokens[i++]),
                Float.parseFloat(tokens[i++]),
                Float.parseFloat(tokens[i++]),
                Float.parseFloat(tokens[i++]));
        case "C" ->
            b.cubicTo(
                Float.parseFloat(tokens[i++]),
                Float.parseFloat(tokens[i++]),
                Float.parseFloat(tokens[i++]),
                Float.parseFloat(tokens[i++]),
                Float.parseFloat(tokens[i++]),
                Float.parseFloat(tokens[i++]));
        case "Z" -> b.close();
        default -> throw new IllegalArgumentException(data);
      }
    }
    patterns.put(data, b);
    return b;
  }

  private void fill(Canvas c, int color, String d) {
    p.setStyle(Paint.Style.FILL);
    p.setColor(color);
    c.drawPath(path(d), p);
  }

  private void wash(Canvas c, Shader shader, String d) {
    p.setStyle(Paint.Style.FILL);
    p.setColor(Color.WHITE);
    p.setShader(shader);
    c.drawPath(path(d), p);
    p.setShader(null);
  }

  private void stroke(Canvas c, int color, float width, String d) {
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(width);
    p.setColor(color);
    c.drawPath(path(d), p);
  }

  private static Shader satin(float left, float right, int light, int middle, int dark) {
    return new LinearGradient(
        left,
        0,
        right,
        0,
        new int[] {light, middle, dark},
        new float[] {0, .44f, 1},
        Shader.TileMode.CLAMP);
  }

  private final Shader face =
      new RadialGradient(
          -6,
          -82,
          19,
          new int[] {0xffffe8ce, 0xffffd1ab, 0xffd98970},
          new float[] {0, .66f, 1},
          Shader.TileMode.CLAMP);
  private final Shader locks = satin(-17, 17, 0xff815248, 0xff472e36, 0xff241e31);
  private final Shader denim = satin(-15, 16, 0xff56708b, 0xff2d4160, 0xff1c2742);
  private final Shader scarf = satin(-14, 16, 0xffffefa1, 0xffffb039, 0xffd25b28);
  private final Shader parasol = satin(-54, 32, 0xffffea8a, 0xffffb42f, 0xffe46c25);
  private final Shader blush =
      new RadialGradient(0, 0, 3.6f, 0x99ff796f, 0x00ff7456, Shader.TileMode.CLAMP);
  private final Shader shadow =
      new RadialGradient(0, 0, 26, 0x80041a34, 0x00031b33, Shader.TileMode.CLAMP);
  private final Shader cloth, quilt;
  private final int highlight, shade;

  void draw(Canvas c, float w, float h, float speed, boolean still) {
    float age =
        still || speed == 0 ? 12 : (android.os.SystemClock.uptimeMillis() - born) * .001f * speed;
    float u = min(1, age / 2.65f);
    float walk = min(1, (1 - u) * 6);
    float stride = (float) sin(age * 9.48) * walk;
    float scale = min(w * .0042f, h * (umbrella ? .00158f : .00172f));
    figure(c, w * (1.13f - .34f * u), h * .56f, scale, age, stride, walk);
  }

  void figure(Canvas c, float x, float y, float scale, float age, float stride, float walk) {
    c.save();
    c.translate(x, y);
    c.scale(scale * .665f, scale * .665f);
    c.save();
    c.scale(1, .16f);
    p.setShader(shadow);
    p.setStyle(Paint.Style.FILL);
    p.setAlpha(255);
    c.drawCircle(0, 0, 26, p);
    p.setShader(null);
    c.restore();
    float bounce = walk * 2.2f * (float) pow(cos(age * 9.48), 2);
    float breath = .45f * (float) sin(age * 2.3);
    float step = (float) cos(age * 9.48) * walk;
    leg(c, -stride, true, max(0, step) * 5, bounce, walk);
    leg(c, stride, false, max(0, -step) * 5, bounce, walk);
    if (!skirt && !longCoat) box(c, pants, -12, -85 - bounce, 12, -73 - bounce, 5);
    c.translate(0, breath - bounce);
    if (umbrella) canopy(c);
    if (female) {
      c.save();
      c.translate(0, -132);
      c.scale(.69f, .69f);
      c.translate(0, 68);
      backHair(c, age, walk);
      c.restore();
    }
    if (cold) ribbon(c, age);
    arm(c, true, stride, age, walk);
    box(c, 0xffd18b69, -4, -137, 4, -118, 2);
    box(c, skin, -4, -134, 3, -121, 2);
    c.save();
    c.translate(0, -125);
    c.scale(female ? 1.13f : 1.22f, 1.73f);
    c.translate(0, 64);
    torso(c, age);
    c.restore();
    arm(c, false, stride, age, walk);
    if (cold) wash(c, scarf, "M -10 -128 Q 0 -125 10 -129 L 12 -122 Q 4 -116 -12 -122 Z");
    c.save();
    c.translate(0, -132);
    c.scale(.69f, .69f);
    c.translate(0, 68);
    c.rotate((float) sin(age * 1.35) * 1.25f, 0, -68);
    portrait(c, age);
    c.restore();
    c.restore();
  }

  void leg(Canvas c, float stride, boolean rear, float lift, float bounce, float walk) {
    float hip = rear ? 7 : -7;
    float heel = (rear ? 6 : female ? -12 : -15) * (1 - .78f * walk) + stride * 21;
    float knee = (hip + heel) * .5f - lift * 1.7f + (rear ? 0 : 2.4f) * (1 - walk);
    float foot = -5 - lift * 1.8f, mid = -43 - lift;
    int ink = rear ? Scene.blend(pants, 0xff11233e, .33f) : Scene.blend(pants, 0xff7e9abb, .22f);
    int shin = hot ? (rear ? 0xffdb9574 : skin) : ink;
    p.setColor(shin);
    p.setStyle(Paint.Style.FILL);
    shape.rewind();
    shape.moveTo(knee - 5, mid - 2);
    shape.quadTo(knee - 5, mid + 14, heel - 3.5f, foot);
    shape.lineTo(heel + 3.5f, foot);
    shape.quadTo(knee + 7, mid + 13, knee + 5, mid - 2);
    shape.close();
    c.drawPath(shape, p);
    float top = -82 - bounce;
    p.setColor(ink);
    shape.rewind();
    shape.moveTo(hip - 6.8f, top);
    shape.lineTo(hip + 6.8f, top);
    shape.lineTo(knee + 5.2f, mid + 1);
    shape.quadTo(knee, mid + 3, knee - 5.2f, mid + 1);
    shape.close();
    c.drawPath(shape, p);
    if (!hot) line(c, 0x5089abc9, 1, hip - 3, top + 5, knee - 3, mid);
    if (!cold) line(c, 0xffeff2ec, 6.8f, heel, foot - 4, heel, foot);
    c.save();
    c.translate(heel, foot);
    c.rotate(lift * 2.4f + (rear ? 2 : 0));
    if (rear && walk < .3f) c.scale(-.86f, 1.17f);
    else c.scale(1.22f, 1.2f);
    if (cold) {
      box(c, shoes, -4, -8, 4, 2, 2);
      line(c, 0xffc69872, 1.6f, -3, -7, 3, -7);
    }
    fill(c, cold ? 0xff805143 : 0xfff8f2df, "M -4 -2 Q 0 0 3 -2 L 4 3 L -8 3 Q -10 0 -6 -1 Z");
    line(c, cold ? 0xff312537 : 0xffc6d9e9, 1.7f, -8, 3, 3, 3);
    line(c, cold ? 0xfff1c398 : coat, 1.4f, -4, 0, -2, 1);
    c.restore();
  }

  // Curved baffles overlap at the stitched edges. Their centres catch the light.
  void puffer(Canvas c) {
    box(c, shade, -14, -39, 14, -34, 2);
    for (int i = 0; i < 5; i++) {
      c.save();
      c.translate(0, -65 + i * 6);
      float width = i == 0 ? .91f : i == 1 ? 1.03f : female && i == 3 ? .91f : 1;
      c.scale(width, 1);
      wash(
          c,
          quilt,
          "M -14 0 Q 0 1.5 14 0 C 17 0 17 6 14 6.4 Q 1 8.4 -14 6.4 C -17 6 -17 0 -14 0 Z");
      fill(c, 0x330e1738, "M 10 0 Q 15 3 10 7 L 14 6.4 C 17 6 17 0 14 0 Z");
      stroke(c, 0x6bffffff, .65f, "M -13 1.5 Q -10 1 -6 1.8");
      c.restore();
    }
    line(c, 0xff3b2e40, 1.65f, -2, -63, -2, -35);
    line(c, 0xffe0dbcd, .56f, -2.2f, -62, -2.2f, -35);
    box(c, 0xffffe3a6, -3.1f, -58, -1, -54, .6f);
    stroke(c, shade, 1.8f, "M -12 -45 L -8 -41 M 7 -41 L 11 -45");
    stroke(c, highlight, .65f, "M -12 -44 L -8 -40 M 7 -40 L 11 -44");
    wash(c, cloth, "M -14 -62 Q -17 -71 -9 -70 Q 0 -67 9 -70 Q 17 -71 14 -62 Q 0 -56 -14 -62 Z");
    stroke(c, highlight, 1.25f, "M -12 -68 Q -2 -64 12 -68");
  }

  void puffSleeve(Canvas c, float x, float y, float endX, float endY, boolean lower, boolean rear) {
    float length = (float) hypot(endX - x, endY - y);
    c.save();
    c.translate(x, y);
    c.rotate((float) toDegrees(atan2(endY - y, endX - x)) - 90);
    for (int i = 0; i < 3; i++) {
      float r = (lower ? 6.8f : 7.8f) - i * .45f;
      c.save();
      c.translate(0, i * length / 3 - (lower ? 2 : 3));
      c.scale(r / 7, (length / 3 + 4) / 7.5f);
      wash(c, quilt, "M -5 0 Q 0 -1 5 0 C 8 1 8 6 5 7 Q 0 8 -5 7 C -8 6 -8 1 -5 0 Z");
      if (rear) box(c, 0x28152549, -6, 0, 6, 7, 3);
      else line(c, 0x66ffffff, 1, -4, 1, -2, 1.3f);
      c.restore();
    }
    if (lower) box(c, shade, -5, length - 2, 5, length + 2, 1);
    c.restore();
  }

  void torso(Canvas c, float age) {
    if (style == 6) {
      puffer(c);
      return;
    }
    // Shoulder seams slope away from a visible neck; the waist stays over the hips.
    if (skirt || longCoat) {
      c.save();
      c.rotate((float) sin(age * 2.8) * 1.5f, 0, -45);
      wash(
          c,
          skirt && !hot ? denim : cloth,
          "M -10 -46 L 10 -46 Q 12 -33 18 -23 Q 3 -18 -18 -23 Q -12 -35 -10 -46 Z");
      if (skirt) for (int k = -2; k <= 2; k++) line(c, 0x46ffffff, 1, k * 3, -40, k * 5.8f, -23);
      if (style == 2)
        for (int k = -1; k <= 1; k++) {
          dot(c, 0xfffffff0, k * 8, -29 - k * 2, 2.3f);
          dot(c, 0xffea7c30, k * 8, -29 - k * 2, 1);
        }
      if (longCoat) stroke(c, shade, 1.1f, "M -3 -42 L -5 -22 M 5 -35 L 10 -37");
      c.restore();
    }
    String body =
        female
            ? "M -5 -65 Q -13 -64 -13 -59 L -10 -46 L -12 -38 Q 0 -36 12 -38 L 10 -46 L 13 -58 Q 12"
                + " -64 5 -65 Q 0 -62 -5 -65 Z"
            : "M -6 -65 Q -15 -64 -15 -59 L -12 -38 Q -1 -35 12 -38 L 15 -59 Q 15 -64 6 -65 Q 0 -62"
                + " -6 -65 Z";
    wash(c, cloth, body);
    c.save();
    c.clipPath(path(body));
    if (hot && !skirt && (!alternate || female)) {
      for (int j = 0; j < 4; j++) line(c, 0xff285381, 2.4f, -14, -56 + j * 5, 14, -56 + j * 5);
    } else if (style == 5) {
      for (int j = -2; j <= 2; j++) {
        line(c, 0x6fffe5ac, 1.25f, j * 5, -61, j * 5, -36);
        line(c, 0x6fffe5ac, 1.25f, -15, -50 + j * 5, 15, -50 + j * 5);
      }
    } else if (!hot) {
      fill(c, 0xfffdf1da, "M -8 -65 L 5 -65 L -2 -53 Z");
      fill(c, highlight, "M -8 -65 L -2 -54 L -9 -59 Z M 5 -65 L -2 -54 L 7 -59 Z");
      line(c, shade, 1, -2, -54, -2, -38);
      for (int k = 0; k < 3; k++) dot(c, trim, -.5f, -51 + 5 * k, 1.05f);
      if (!female && style == 1) box(c, shade, 3, -54, 9, -48, 1.5f);
    }
    c.restore();
    if (skirt || longCoat) {
      box(c, shade, -11, -43, 11, -40, 1);
      box(c, trim, -3, -43, 1, -40, 1);
    } else line(c, shade, 1.8f, -10, -38, 10, -38);
    if (female && style != 2) {
      line(c, 0xff663943, 1.55f, -9, -61, 9, -42);
      box(c, 0xff833e38, 3, -45, 15, -35, 3);
      box(c, 0xffc16b51, 3, -45, 15, -40, 2);
      dot(c, 0xffffdf8a, 9, -40, 1.15f);
    }
  }

  void arm(Canvas c, boolean rear, float stride, float age, float walk) {
    float side = rear ? -1 : 1;
    float shoulder = side * (female ? 12.5f : 15);
    float elbow = side * (female ? 16.5f : 19) + side * stride * 7;
    float hand = side * (female ? 16.5f : 19) + side * stride * 17 + (float) sin(age * 2) * .55f;
    float wrist = -76 + abs(stride) * 4;
    float rest = 1 - walk;
    if (!rear) {
      elbow += rest * (female ? 3.5f : 5);
      hand += rest * ((female ? 10 : 12) - hand);
      wrist += rest * ((female ? -100 : -85) - wrist);
    } else {
      hand -= rest * 1.3f;
      wrist -= rest * 1.4f;
    }
    if (umbrella && rear) {
      hand = -27;
      elbow = -19;
      wrist = -108;
    }
    int sleeve = rear ? shade : coat;
    float width = frost ? 11.5f : female ? 8.4f : 9.8f;
    line(c, hot && alternate && !female ? skin : sleeve, width, shoulder, -118, elbow, -97);
    line(c, hot ? skin : sleeve, width - .9f, elbow, -97, hand, wrist);
    if (!rear && !hot) line(c, 0x51ffffff, 1.3f, shoulder + 1, -119, elbow + 2, -98);
    if (hot && (!alternate || female))
      line(c, coat, 8, shoulder, -118, (shoulder + elbow) * .5f, -108);
    if (style == 6) {
      puffSleeve(c, shoulder, -118, elbow, -97, false, rear);
      puffSleeve(c, elbow, -97, hand, wrist, true, rear);
    } else if (!hot) line(c, shade, 1.9f, hand - 2.7f, wrist + 1, hand + 2.7f, wrist + 1);
    dot(c, frost ? 0xff26354f : skin, hand, wrist + 4, 3.95f);
    dot(c, frost ? 0xff415572 : 0xffffd9b6, hand - 1.7f, wrist + 2.5f, 1.5f);
    if (!female && !rear && rest > .8f) {
      line(c, pants, 5, 9, -78, 14, -81);
      line(c, 0xff718399, 1, 7, -79, 15, -83);
    }
  }

  void ribbon(Canvas c, float age) {
    c.save();
    c.translate(8, -124);
    c.rotate(7 * (float) sin(age * 3));
    wash(c, scarf, "M -2 -3 Q 11 -2 21 6 Q 28 10 36 7 L 34 14 Q 24 17 16 11 Q 8 5 0 4 Z");
    stroke(c, trim, 1.2f, "M 30 9 L 29 14 M 33 8 L 32 14");
    c.restore();
  }

  void canopy(Canvas c) {
    line(c, 0xff23445d, 2, -27, -103, -27, -184);
    line(c, 0xffffe9cb, 1, -27, -103, -27, -184);
    stroke(c, 0xff783f36, 3, "M -27 -106 L -27 -100 Q -32 -94 -35 -101");
    wash(
        c,
        parasol,
        "M -74 -158 Q -63 -182 -27 -182 Q 9 -182 20 -158 Q 9 -162 -3 -158 Q -16 -162 -27 -158 Q -39"
            + " -162 -51 -158 Q -62 -162 -74 -158 Z");
    fill(c, 0x60fff6c6, "M -51 -158 Q -49 -175 -27 -182 Q -33 -174 -27 -158 Q -39 -162 -51 -158 Z");
    stroke(c, 0x99ffeebb, 1, "M -27 -182 Q -7 -176 -3 -158");
    dot(c, 0xff633e3f, -27, -183, 2.4f);
  }

  void backHair(Canvas c, float age, float walk) {
    c.save();
    c.rotate((float) sin(age * 3.2) * (4 + 4 * walk), 8, -86);
    wash(
        c,
        locks,
        "M 5 -88 C 18 -100 25 -88 24 -77 C 23 -62 35 -54 36 -52 Q 23 -52 20 -63 Q 21 -56 27 -50 C 5"
            + " -56 20 -81 7 -81 Z");
    stroke(c, 0x77dc8870, 1.6f, "M 16 -87 C 25 -86 17 -69 27 -61");
    dot(c, 0xffff8c7e, 13, -87, 3.6f);
    c.restore();
  }

  void eye(Canvas c, float x, float y, boolean shut, float width) {
    c.save();
    c.translate(x, y);
    c.scale(width, 1);
    stroke(c, 0xff774138, 1.3f, "M -3 -4 Q 0 -5.6 3 -4");
    if (shut) stroke(c, hair, 1.45f, "M -2 0 Q 0 1.3 2 0");
    else {
      p.setColor(0xff322431);
      p.setStyle(Paint.Style.FILL);
      c.drawOval(-1.85f, -2.3f, 1.85f, 2.5f, p);
      dot(c, 0xff925441, 0, 1.2f, .95f);
      dot(c, Color.WHITE, -.48f, -1, .78f);
      if (female) stroke(c, hair, 1.15f, "M -2 -1 Q 0 -2.8 2 -1.4 L 3 -2.6");
    }
    c.restore();
  }

  void portrait(Canvas c, float age) {
    wash(c, locks, "M -15 -78 C -22 -97 -9 -103 2 -102 C 17 -102 21 -87 14 -75 L 8 -70 L -9 -71 Z");
    dot(c, 0xffe39879, 12, -79, 4);
    wash(
        c,
        face,
        "M -14 -87 Q -11 -96 2 -94 Q 12 -92 12 -82 C 12 -72 4 -68 -3 -68 C -12 -68 -16 -74 -14 -87"
            + " Z");
    for (int i = 0; i < 2; i++) {
      c.save();
      c.translate(i == 0 ? -11 : 5, -76.5f);
      c.scale(1.15f, .7f);
      p.setShader(blush);
      p.setStyle(Paint.Style.FILL);
      p.setAlpha(255);
      c.drawCircle(0, 0, 4, p);
      p.setShader(null);
      c.restore();
    }
    boolean closed = age % 4.8f < .14f;
    eye(c, -9, -81, closed, .9f);
    eye(c, 2, -81, closed, 1.08f);
    stroke(c, 0xffc66a58, .92f, "M -5 -78 Q -6 -76.7 -4 -76.7");
    stroke(c, 0xff9b4341, 1.35f, "M -6 -74 Q -3 -71.2 0 -74.5");
    if (female) {
      wash(
          c,
          locks,
          "M -16 -83 Q -21 -99 -3 -101 Q 19 -104 15 -82 L 11 -78 Q 10 -89 1 -92 Q -7 -85 -15 -86 Q"
              + " -8 -89 -6 -94 Q -14 -89 -16 -83 Z");
      stroke(c, 0x77f6ab7d, 1.6f, "M -13 -92 Q -8 -98 -1 -98 M 4 -96 Q 11 -93 12 -87");
      dot(c, 0xffffe5a6, 12, -75, 1.5f);
    } else {
      wash(
          c,
          locks,
          "M -15 -83 Q -19 -86 -17 -93 L -21 -97 Q -12 -96 -4 -102 Q 2 -106 8 -102 L 6 -105 Q 20"
              + " -98 16 -83 L 11 -79 L 8 -89 L 3 -87 L 5 -92 Q -3 -85 -13 -87 L -9 -91 Z");
      stroke(c, 0x88ef9c70, 1.7f, "M -13 -94 Q -6 -95 1 -100 M -3 -93 Q 1 -94 4 -97");
    }
    if (frost) {
      int hat = female ? 0xffbc4269 : 0xff145684;
      fill(c, hat, "M -17 -89 Q -17 -108 0 -108 Q 16 -108 17 -89 Z");
      for (int j = -3; j <= 3; j++) line(c, 0x55ffffff, 1.2f, j * 3, -104, j * 4, -93);
      box(c, female ? 0xfffa8fa0 : 0xff4189af, -18, -95, 18, -88, 3);
      dot(c, trim, 1, -109, 4.5f);
    } else if (hot) {
      box(c, female ? 0xffe8ac56 : 0xffe66d42, -16, -103, 16, -92, 7);
      line(c, 0xffffe0a0, 4, -24, -92, female ? 20 : 6, -92);
      if (female) line(c, 0xffb74742, 3, -15, -96, 15, -96);
    } else if (cold) {
      fill(c, 0xffac4041, "M -18 -94 Q -20 -103 1 -105 Q 22 -102 17 -94 Q 0 -91 -18 -94 Z");
      line(c, 0xff78363f, 3, -15, -94, 15, -94);
    }
  }
}
