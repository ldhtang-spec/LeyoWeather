package com.leyou.weather;

import static java.lang.Math.*;

import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import java.util.Random;

/** Foreground precipitation, in dp. Each particle travels from depth to the glass plane. */
final class WindowWeather extends View {
  final Scene scene;
  final Random random = new Random();
  final Paint paint = new Paint(3);
  final Path outline = new Path();
  final RectF rect = new RectF();
  final Bitmap crystal, drop, soft;
  final float density, wind;
  final Particle[] particles;
  long last;
  float time;
  final boolean snow;

  class Particle {
    float x, y, z, dx, dy, dz, angle, spin, radius, rest, age, v, travel, phase, origin, wait;
    boolean landed;

    void spawn(float w, float h, boolean first) {
      phase = random.nextFloat() * 6.28f;
      radius =
          snow
              ? 2.7f + random.nextFloat() * 7.6f
              : 1.45f + 9.2f * (float) pow(random.nextFloat(), 2.3);
      dx =
          wind * (.55f + random.nextFloat() * .75f) + (random.nextFloat() - .5f) * (snow ? 38 : 95);
      dy = snow ? 28 + random.nextFloat() * 60 : 340 + random.nextFloat() * 405;
      dz = snow ? .26f + random.nextFloat() * .58f : 1.7f + random.nextFloat() * 2.8f;
      x = random.nextFloat() * w;
      y = h * (.048f + random.nextFloat() * .935f);
      if (x < w * .62f && y < h * .48f && random.nextFloat() < .73f)
        x = w * (.62f + random.nextFloat() * .37f);
      origin = x;
      z = 1;
      age = travel = v = 0;
      landed = false;
      angle = random.nextFloat() * 360;
      spin = (random.nextFloat() - .5f) * 145;
      rest = snow ? 1.7f + random.nextFloat() * 3 : 2 + random.nextFloat() * 7;
      wait = random.nextFloat() * (snow ? 1.4f : .7f);
      if (first) {
        wait = 0;
        if (random.nextFloat() < .64f) {
          landed = true;
          z = 0;
          age = rest * random.nextFloat() * .76f;
        } else z = random.nextFloat();
      }
    }
  }

  WindowWeather(Scene scene, Forecast f) {
    super(scene.getContext());
    this.scene = scene;
    density = getResources().getDisplayMetrics().density;
    snow = scene.snowing;
    float direction = (float) toRadians(f.n("wind_direction_10m"));
    wind = (float) (-sin(direction) * min(1.8, scene.breeze) * (snow ? 21 : 86));
    int count = (snow ? 27 : 47) + (int) min(30, scene.amount * 7);
    if (scene.code == 75 || scene.code == 86 || scene.storm) count += 20;
    if (scene.quality >= 2) count /= 2;
    particles = new Particle[count];
    for (int i = 0; i < count; i++) particles[i] = new Particle();
    drop = makeDrop();
    crystal = makeIce();
    soft = makeBlur();
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  }

  Bitmap makeIce() {
    Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    c.translate(48, 48);
    Paint a = new Paint(3);
    a.setColor(0xeaf2fbff);
    a.setStrokeCap(Paint.Cap.ROUND);
    a.setStrokeWidth(4);
    for (int i = 0; i < 6; i++) {
      c.drawLine(0, 0, 0, -41, a);
      for (int j = 0; j < 3; j++) {
        float y = -11 - j * 9;
        c.drawLine(0, y, 10 - j * 2, y - 9, a);
        c.drawLine(0, y, -10 + j * 2, y - 9, a);
      }
      c.drawCircle(0, -41, 3, a);
      c.rotate(60);
    }
    return b;
  }

  Bitmap makeBlur() {
    Bitmap b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
    Paint a = new Paint(3);
    a.setShader(
        new RadialGradient(
            32,
            32,
            32,
            new int[] {0xcfffffff, 0x77def1ff, 0},
            new float[] {0, .45f, 1},
            Shader.TileMode.CLAMP));
    new Canvas(b).drawCircle(32, 32, 32, a);
    return b;
  }

  // Curved meniscus with a reflected sky, lower caustic and a pair of specular highlights.
  Bitmap makeDrop() {
    Bitmap b = Bitmap.createBitmap(96, 112, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    Paint a = new Paint(3);
    outline.moveTo(47, 6);
    outline.cubicTo(69, 4, 87, 28, 89, 61);
    outline.cubicTo(93, 91, 71, 105, 46, 105);
    outline.cubicTo(16, 105, 3, 85, 6, 60);
    outline.cubicTo(9, 26, 27, 8, 47, 6);
    outline.close();
    a.setShader(
        new RadialGradient(
            47,
            61,
            49,
            new int[] {0x07031c32, 0x190c2332, 0x66001833, 0xcc031932, 0x8ec8edff},
            new float[] {0, .5f, .78f, .92f, 1},
            Shader.TileMode.CLAMP));
    c.drawPath(outline, a);
    c.save();
    c.clipPath(outline);
    a.setShader(
        new RadialGradient(
            51, 92, 33, new int[] {0xdbf5feff, 0x66a6e2ff, 0}, null, Shader.TileMode.CLAMP));
    c.drawPath(outline, a);
    a.setShader(null);
    a.setColor(0xeaffffff);
    a.setStrokeWidth(5);
    a.setStrokeCap(Paint.Cap.ROUND);
    a.setStyle(Paint.Style.STROKE);
    c.drawArc(15, 15, 77, 85, 200, 44, false, a);
    a.setStyle(Paint.Style.FILL);
    c.drawCircle(49, 15, 3.1f, a);
    c.drawCircle(72, 85, 2, a);
    c.restore();
    return b;
  }

  protected void onSizeChanged(int w, int h, int oldW, int oldH) {
    for (Particle q : particles) q.spawn(w / density, h / density, true);
  }

  void stamp(Canvas c, Bitmap b, float x, float y, float rx, float ry, float opacity) {
    paint.setStyle(Paint.Style.FILL);
    paint.setAlpha((int) (255 * max(0, min(1, opacity))));
    rect.set(x - rx, y - ry, x + rx, y + ry);
    c.drawBitmap(b, null, rect, paint);
  }

  float visibility(float x, float y, float w, float h) {
    if (y < h * .115f || y > h * .597f) return .23f;
    if (x < w * .6f && y < h * .49f) return .36f;
    return .96f;
  }

  protected void onDraw(Canvas c) {
    long now = SystemClock.uptimeMillis();
    float dt =
        scene.quality == 3
            ? 0
            : min(.08f, (now - last) * .001f) * scene.prefs.getInt("motion", 70) / 70f;
    last = now;
    time += dt;
    float w = getWidth() / density, h = getHeight() / density;
    c.save();
    c.scale(density, density);
    for (int i = 0; i < particles.length; i++) {
      Particle q = particles[i];
      if (q.wait > 0) {
        q.wait -= dt;
        continue;
      }
      if (!q.landed) {
        q.z = max(0, q.z - dt * q.dz);
        q.angle += q.spin * dt;
        float z = q.z, inv = 1 / (1 + 1.65f * z);
        float x = w * .5f + (q.x - w * .5f - q.dx * z / q.dz) * inv;
        float y = h * .35f + (q.y - h * .35f - q.dy * z / q.dz) * inv;
        float r = q.radius * inv;
        if (snow) {
          x += z * 25 * (float) sin(q.phase + time * 2.3);
          c.save();
          c.translate(x, y);
          c.rotate(q.angle);
          float alpha = visibility(x, y, w, h);
          stamp(c, soft, 0, 0, r * 1.7f, r * 1.7f, alpha * .65f);
          stamp(c, crystal, 0, 0, r, r * (.3f + .7f * abs((float) cos(q.phase + time * 2))), alpha);
          c.restore();
        } else {
          float vx = (q.dx + (q.x - w * .5f) * q.dz * 1.65f) * inv * inv,
              vy = (q.dy + (q.y - h * .35f) * q.dz * 1.65f) * inv * inv;
          paint.setStrokeWidth(max(.45f, r * .27f));
          paint.setStrokeCap(Paint.Cap.ROUND);
          paint.setColor(0xffd9f1ff);
          paint.setAlpha((int) (visibility(x, y, w, h) * 145));
          c.drawLine(x, y, x - vx * .022f, y - vy * .022f, paint);
        }
        if (z == 0) q.landed = true;
        continue;
      }
      q.age += dt;
      if (q.age > q.rest || q.y > h + 25) {
        q.spawn(w, h, false);
        continue;
      }
      float fade = min(1, (q.rest - q.age) * 1.5f);
      float alpha = visibility(q.x, q.y, w, h) * fade;
      float r = q.radius;
      if (snow) {
        float melt = max(0, (q.age / q.rest - .48f) * 1.92f);
        c.save();
        c.translate(q.x, q.y);
        c.rotate(q.angle);
        stamp(c, soft, 0, 0, r * 1.37f, r * 1.3f, alpha * .54f);
        stamp(c, crystal, 0, 0, r, r * .95f, alpha * (1 - melt));
        stamp(c, drop, 0, 0, r * .54f, r * .62f, alpha * melt);
        c.restore();
        continue;
      }
      if (r > 5.4f && q.age > .55f) {
        float friction = (float) sin(q.phase + q.age * 3.5f);
        q.v = max(0, min(114, q.v + dt * (r * 15 - 79 + friction * 85 - q.v * 1.25f)));
        q.travel += q.v * dt;
        q.y += q.v * dt;
        q.x = q.origin + 2.5f * (float) sin(q.travel * .063f) + q.travel * .013f;
        for (int j = 0; j < particles.length; j++) {
          Particle b = particles[j];
          if (j == i || !b.landed || b.wait > 0 || b.radius > r) continue;
          float dx = b.x - q.x, dy = b.y - q.y;
          if (dx * dx + dy * dy < (r + b.radius) * (r + b.radius) * .72f) {
            q.radius = min(12f, (float) cbrt(r * r * r + b.radius * b.radius * b.radius));
            q.v += 12;
            b.spawn(w, h, false);
          }
        }
        if (q.travel > 2) {
          float length = min(q.travel, 72);
          paint.setStrokeWidth(1.3f);
          paint.setColor(0xffe0f4ff);
          paint.setAlpha((int) (alpha * 50));
          outline.rewind();
          outline.moveTo(q.x, q.y);
          outline.quadTo(q.x - 3, q.y - length * .5f, q.origin + 1, q.y - length);
          c.drawPath(outline, paintStroke());
          stamp(c, drop, q.origin + 1, q.y - length, r * .18f, r * .3f, alpha * .65f);
        }
      }
      float wobble = (float) (sin(q.age * 34) * exp(-q.age * 8) * .42);
      if (q.age < .22f) {
        paint.setColor(0xffe2f7ff);
        paint.setAlpha((int) (alpha * 115 * (1 - q.age / .22f)));
        paint.setStrokeWidth(.65f);
        c.drawCircle(q.x, q.y, r * (1 + q.age * 3), paintStroke());
        for (int j = 0; j < 4; j++) {
          double angle = q.phase + j * 1.571;
          float len = r * (1.3f + q.age * 5);
          stamp(
              c,
              drop,
              q.x + len * (float) cos(angle),
              q.y + len * (float) sin(angle),
              1,
              1.25f,
              alpha * (1 - q.age / .22f));
        }
      }
      stamp(c, drop, q.x, q.y, r * (1 + wobble), r * (1.09f + q.v / 230 - wobble), alpha);
    }
    c.restore();
  }

  Paint paintStroke() {
    paint.setStyle(Paint.Style.STROKE);
    return paint;
  }
}
