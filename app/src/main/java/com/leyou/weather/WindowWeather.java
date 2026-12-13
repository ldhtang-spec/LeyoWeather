package com.leyou.weather;

import static java.lang.Math.*;

import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import java.util.Random;

/**
 * Foreground glass precipitation in dp. Raindrops use stick-slip surface tension, organic path
 * meandering, teardrop elongation, drop coalescence, and evaporating micro-bead trails.
 */
final class WindowWeather extends View {
  private static final int TRAIL = 14;
  private static Bitmap cachedCrystal, cachedSoft, cachedDrop, cachedBead;
  private static int cachedSkyTint = Integer.MIN_VALUE;
  final Scene scene;
  final Random random = new Random();
  final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  final Path outline = new Path();
  final RectF rect = new RectF();
  final Bitmap crystal, drop, bead, soft;
  final float density, wind;
  final Particle[] particles;
  long last;
  float time;
  final boolean snow;

  class Particle {
    float x, y, z, dx, dy, dz, angle, spin, radius, rest, age, v, vx, travel, phase, wait;
    float sinceBead, slipTimer;
    boolean landed, slipping;
    final float[] tx = new float[TRAIL];
    final float[] ty = new float[TRAIL];
    final float[] tr = new float[TRAIL];
    final float[] ta = new float[TRAIL];
    int trailHead, trailCount;

    void spawn(float w, float h, boolean first) {
      phase = random.nextFloat() * 6.283f;
      // More realistic raindrop size distribution: lots of fine mist beads, fewer heavy sliders
      radius =
          snow
              ? 2.4f + random.nextFloat() * 6.8f
              : 1.05f + 6.4f * (float) pow(random.nextFloat(), 2.8);
      dx =
          wind * (.5f + random.nextFloat() * .7f) + (random.nextFloat() - .5f) * (snow ? 34 : 78);
      dy = snow ? 26 + random.nextFloat() * 54 : 360 + random.nextFloat() * 420;
      dz = snow ? .25f + random.nextFloat() * .55f : 1.8f + random.nextFloat() * 2.8f;
      x = random.nextFloat() * w;
      y = h * (.04f + random.nextFloat() * .92f);
      if (x < w * .60f && y < h * .46f && random.nextFloat() < .72f)
        x = w * (.60f + random.nextFloat() * .38f);
      z = 1;
      age = travel = v = vx = sinceBead = 0;
      slipTimer = .25f + random.nextFloat() * 1.1f;
      landed = slipping = false;
      trailHead = trailCount = 0;
      angle = random.nextFloat() * 360;
      spin = (random.nextFloat() - .5f) * 140;
      rest = snow ? 1.8f + random.nextFloat() * 3.0f : 3.2f + random.nextFloat() * 7.5f;
      wait = random.nextFloat() * (snow ? 1.4f : .65f);
      if (first) {
        wait = 0;
        if (random.nextFloat() < .68f) {
          landed = true;
          z = 0;
          age = rest * random.nextFloat() * .65f;
        } else z = random.nextFloat();
      }
    }

    void depositBead(float bx, float by, float br) {
      tx[trailHead] = bx;
      ty[trailHead] = by;
      tr[trailHead] = br;
      ta[trailHead] = 1f;
      trailHead = (trailHead + 1) % TRAIL;
      if (trailCount < TRAIL) trailCount++;
    }
  }

  WindowWeather(Scene scene, Forecast f) {
    super(scene.getContext());
    this.scene = scene;
    density = getResources().getDisplayMetrics().density;
    snow = scene.snowing;
    float direction = (float) toRadians(f.n("wind_direction_10m"));
    wind = (float) (-sin(direction) * min(1.8, scene.breeze) * (snow ? 20 : 80));
    int count = (snow ? 26 : 52) + (int) min(28, scene.amount * 6);
    if (scene.code == 75 || scene.code == 86 || scene.storm) count += 18;
    if (scene.quality >= 2) count /= 2;
    particles = new Particle[count];
    for (int i = 0; i < count; i++) particles[i] = new Particle();
    if (cachedSkyTint != scene.horizon || cachedDrop == null || cachedBead == null) {
      cachedSkyTint = scene.horizon;
      cachedDrop = makeDrop(scene.horizon);
      cachedBead = makeBead(scene.horizon);
    }
    if (cachedCrystal == null) cachedCrystal = makeIce();
    if (cachedSoft == null) cachedSoft = makeBlur();
    drop = cachedDrop;
    bead = cachedBead;
    crystal = cachedCrystal;
    soft = cachedSoft;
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

  /**
   * Photorealistic clear water meniscus on glass: soft bottom contact shadow, transparent core,
   * dark inverted upper-inner refraction, bright sky-tinted bottom caustic crescent, and crisp
   * specular pinpoint highlights.
   */
  Bitmap makeDrop(int skyTint) {
    Bitmap b = Bitmap.createBitmap(96, 112, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    Paint a = new Paint(Paint.ANTI_ALIAS_FLAG);
    int caustic = Scene.blend(skyTint, 0xffffffff, .72f) & 0x00ffffff;

    // Subtle contact shadow directly beneath the lower belly
    a.setShader(
        new RadialGradient(
            48,
            72,
            42,
            new int[] {0x48020c18, 0x1c020c18, 0x00020c18},
            new float[] {0f, .7f, 1f},
            Shader.TileMode.CLAMP));
    c.drawOval(10, 26, 86, 110, a);

    // Organic slightly plump teardrop contour
    outline.rewind();
    outline.moveTo(48, 8);
    outline.cubicTo(65, 10, 82, 36, 84, 64);
    outline.cubicTo(86, 89, 69, 103, 48, 103);
    outline.cubicTo(27, 103, 10, 89, 12, 64);
    outline.cubicTo(14, 36, 31, 10, 48, 8);
    outline.close();

    // Clear refractive body (nearly transparent center, delicate dark upper edge)
    a.setShader(
        new LinearGradient(
            0,
            10,
            0,
            103,
            new int[] {0x52071828, 0x160a1e30, 0x08ffffff, (caustic | 0x48000000)},
            new float[] {0f, .34f, .64f, 1f},
            Shader.TileMode.CLAMP));
    c.drawPath(outline, a);

    c.save();
    c.clipPath(outline);

    // Bright refracted sky caustic concentrated at the bottom meniscus
    a.setShader(
        new RadialGradient(
            48,
            95,
            34,
            new int[] {(caustic | 0xd8000000), (caustic | 0x55000000), 0x00ffffff},
            new float[] {0f, .52f, 1f},
            Shader.TileMode.CLAMP));
    c.drawPath(outline, a);

    // Subtle dark upper-inner refraction crescent
    a.setShader(
        new RadialGradient(
            48,
            24,
            32,
            new int[] {0x4403101e, 0x0003101e},
            new float[] {0f, 1f},
            Shader.TileMode.CLAMP));
    c.drawPath(outline, a);

    // Crisp rim meniscus stroke
    a.setShader(null);
    a.setStyle(Paint.Style.STROKE);
    a.setStrokeWidth(2.2f);
    a.setColor(caustic | 0x70000000);
    c.drawPath(outline, a);

    // Sharp upper-left specular glint + secondary pinpoint
    a.setStyle(Paint.Style.FILL);
    a.setColor(0xe6ffffff);
    c.save();
    c.rotate(-26, 33, 35);
    c.drawOval(28, 28, 37, 41, a);
    c.restore();
    a.setColor(0x99ffffff);
    c.drawCircle(63, 83, 2.6f, a);
    c.restore();
    return b;
  }

  /** Tiny clear micro-bead for residual wet trails left behind sliding drops. */
  Bitmap makeBead(int skyTint) {
    Bitmap b = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    Paint a = new Paint(Paint.ANTI_ALIAS_FLAG);
    int caustic = Scene.blend(skyTint, 0xffffffff, .75f) & 0x00ffffff;
    a.setShader(
        new RadialGradient(
            16,
            19,
            13,
            new int[] {(caustic | 0x99000000), 0x22081a2c, 0x00081a2c},
            new float[] {0f, .72f, 1f},
            Shader.TileMode.CLAMP));
    c.drawCircle(16, 16, 13, a);
    a.setShader(null);
    a.setColor(0xc8ffffff);
    c.drawCircle(12.5f, 11.5f, 2.2f, a);
    return b;
  }

  protected void onSizeChanged(int w, int h, int oldW, int oldH) {
    for (Particle q : particles) q.spawn(w / density, h / density, true);
  }

  void stamp(Canvas c, Bitmap b, float x, float y, float rx, float ry, float opacity) {
    if (opacity <= .01f) return;
    paint.setStyle(Paint.Style.FILL);
    paint.setAlpha((int) (255 * max(0f, min(1f, opacity))));
    rect.set(x - rx, y - ry, x + rx, y + ry);
    c.drawBitmap(b, null, rect, paint);
  }

  float visibility(float x, float y, float w, float h) {
    if (y < h * .115f || y > h * .60f) return .25f;
    if (x < w * .58f && y < h * .48f) return .36f;
    return .95f;
  }

  protected void onDraw(Canvas c) {
    long now = SystemClock.uptimeMillis();
    float dt =
        scene.quality == 3
            ? 0
            : min(.06f, (now - last) * .001f) * scene.prefs.getInt("motion", 70) / 70f;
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

      // Draw evaporating micro-bead trail even while drop is sliding
      if (!snow && q.trailCount > 0) {
        for (int k = 0; k < q.trailCount; k++) {
          q.ta[k] = max(0f, q.ta[k] - dt * .32f);
          if (q.ta[k] > .02f) {
            float bv = visibility(q.tx[k], q.ty[k], w, h) * q.ta[k] * .72f;
            stamp(c, bead, q.tx[k], q.ty[k], q.tr[k], q.tr[k] * 1.15f, bv);
          }
        }
      }

      if (!q.landed) {
        q.z = max(0, q.z - dt * q.dz);
        q.angle += q.spin * dt;
        float z = q.z, inv = 1 / (1 + 1.65f * z);
        float x = w * .5f + (q.x - w * .5f - q.dx * z / q.dz) * inv;
        float y = h * .35f + (q.y - h * .35f - q.dy * z / q.dz) * inv;
        float r = q.radius * inv;
        if (snow) {
          x += z * 24 * (float) sin(q.phase + time * 2.3);
          c.save();
          c.translate(x, y);
          c.rotate(q.angle);
          float alpha = visibility(x, y, w, h);
          stamp(c, soft, 0, 0, r * 1.65f, r * 1.65f, alpha * .62f);
          stamp(c, crystal, 0, 0, r, r * (.3f + .7f * abs((float) cos(q.phase + time * 2))), alpha);
          c.restore();
        } else {
          float vx = (q.dx + (q.x - w * .5f) * q.dz * 1.65f) * inv * inv,
              vy = (q.dy + (q.y - h * .35f) * q.dz * 1.65f) * inv * inv;
          paint.setStyle(Paint.Style.STROKE);
          paint.setStrokeWidth(max(.45f, r * .24f));
          paint.setStrokeCap(Paint.Cap.ROUND);
          paint.setColor(0xffd9f1ff);
          paint.setAlpha((int) (visibility(x, y, w, h) * 130));
          c.drawLine(x, y, x - vx * .020f, y - vy * .020f, paint);
        }
        if (z == 0) q.landed = true;
        continue;
      }

      q.age += dt;
      if (q.age > q.rest || q.y > h + 24) {
        q.spawn(w, h, false);
        continue;
      }
      float fade = min(1f, (q.rest - q.age) * 1.4f);
      float alpha = visibility(q.x, q.y, w, h) * fade;
      float r = q.radius;

      if (snow) {
        float melt = max(0f, (q.age / q.rest - .48f) * 1.92f);
        c.save();
        c.translate(q.x, q.y);
        c.rotate(q.angle);
        stamp(c, soft, 0, 0, r * 1.35f, r * 1.3f, alpha * .52f);
        stamp(c, crystal, 0, 0, r, r * .95f, alpha * (1 - melt));
        stamp(c, drop, 0, 0, r * .52f, r * .60f, alpha * melt);
        c.restore();
        continue;
      }

      // Stick-slip surface tension physics for heavy drops (r > 3.6dp)
      if (r > 3.6f && q.age > .25f) {
        q.slipTimer -= dt;
        if (q.slipTimer <= 0) {
          // Larger drops break free much more easily than borderline drops
          float breakProb = min(.92f, (r - 3.4f) * .32f);
          q.slipping = random.nextFloat() < breakProb;
          q.slipTimer = q.slipping ? (.35f + random.nextFloat() * .85f) : (.22f + random.nextFloat() * .65f);
          if (q.slipping) {
            q.v = max(q.v, 18f + (r - 3.6f) * 14f);
            q.vx += (random.nextFloat() - .5f) * 26f + wind * .08f;
          }
        }
        if (q.slipping) {
          // Gravity vs viscous glass drag + organic random-walk meander
          float accel = (r * r * 5.8f) - 52f - q.v * 1.35f;
          q.v = max(6f, min(185f, q.v + accel * dt));
          q.vx = q.vx * (1f - min(1f, dt * 3.5f)) + (random.nextFloat() - .5f) * 48f * dt;
          q.vx = max(-24f, min(24f, q.vx));
          float stepY = q.v * dt;
          float stepX = q.vx * dt;
          q.x += stepX;
          q.y += stepY;
          q.travel += stepY;
          q.sinceBead += stepY;

          // Deposit realistic micro-beads along exact winding path, slightly shedding volume
          if (q.sinceBead > 6.5f + random.nextFloat() * 5.5f) {
            q.sinceBead = 0;
            q.depositBead(q.x - stepX * .5f, q.y - r * .9f, .75f + random.nextFloat() * min(1.5f, r * .26f));
            q.radius = max(3.2f, q.radius - .035f);
            r = q.radius;
          }

          // Coalesce smaller drops in path -> volume conserved (cbrt), instant speed surge!
          for (int j = 0; j < particles.length; j++) {
            Particle b = particles[j];
            if (j == i || !b.landed || b.wait > 0 || b.radius > r) continue;
            float dx = b.x - q.x, dy = b.y - q.y;
            float hit = (r + b.radius) * .85f;
            if (dx * dx + dy * dy < hit * hit) {
              q.radius = min(8.2f, (float) cbrt(r * r * r + b.radius * b.radius * b.radius));
              r = q.radius;
              q.v = min(195f, q.v + 24f + b.radius * 5f);
              q.vx += (b.x - q.x) * 3.2f;
              q.slipping = true;
              q.slipTimer = max(q.slipTimer, .45f);
              q.rest = max(q.rest, q.age + 2.8f);
              b.spawn(w, h, false);
            }
          }
        } else {
          // Stick phase: quickly decelerates to rest due to contact-angle hysteresis
          q.v *= max(0f, 1f - dt * 11f);
          q.y += q.v * dt;
        }
      }

      // Subtle fast impact ripple (0.14s)
      if (q.age < .14f) {
        float t = q.age / .14f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0xffe8f7ff);
        paint.setAlpha((int) (alpha * 85 * (1 - t)));
        paint.setStrokeWidth(.6f);
        c.drawCircle(q.x, q.y, r * (1.05f + t * 1.45f), paint);
      }

      // Velocity-driven teardrop elongation + subtle landing wobble
      float wobble = q.age < .35f ? (float) (sin(q.age * 30) * exp(-q.age * 9) * .22) : 0f;
      float speedNorm = min(1f, q.v / 140f);
      float rx = r * (1f + wobble - speedNorm * .16f);
      float ry = r * (1.06f - wobble + speedNorm * .48f);
      if (q.v > 12f) {
        // Slightly tilt teardrop along instantaneous slide vector
        c.save();
        c.translate(q.x, q.y);
        c.rotate((float) toDegrees(atan2(-q.vx, max(15f, q.v))) * .55f);
        stamp(c, drop, 0, 0, rx, ry, alpha);
        c.restore();
      } else {
        stamp(c, drop, q.x, q.y, rx, ry, alpha);
      }
    }
    c.restore();
  }
}
