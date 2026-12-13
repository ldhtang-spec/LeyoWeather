package com.leyou.weather;

import static com.leyou.weather.Meteo.*;
import static java.lang.Math.*;

import android.content.*;
import android.graphics.*;
import android.view.*;
import java.time.*;
import java.util.Random;

class Scene extends View {
  final Walker walker;
  boolean showWalker;
  final Paint p = new Paint(3);
  final Random random = new Random(73);
  final SharedPreferences prefs;
  final Bitmap hills, cloud;
  final boolean night, snowing, rain, storm, fog, ice, twilight;
  final int code, quality, theme;
  final float breeze, sunX, sunY, amount;
  float shift, tilt;
  boolean running;
  final float[] seeds = new float[1200];
  final int top, horizon, water;

  static int blend(int a, int b, float f) {
    return Color.rgb(
        (int) (Color.red(a) * (1 - f) + Color.red(b) * f),
        (int) (Color.green(a) * (1 - f) + Color.green(b) * f),
        (int) (Color.blue(a) * (1 - f) + Color.blue(b) * f));
  }

  Scene(Context context, Forecast f) {
    super(context);
    prefs = Store.get(context).p;
    walker = f == null ? null : new Walker(f, prefs.getInt("person", 0), prefs.getInt("look", 0));
    quality = prefs.getInt("quality", 1);
    for (int i = 0; i < seeds.length; i++) seeds[i] = random.nextFloat();
    code = f == null ? 1 : f.code;
    storm = code >= 95;
    snowing = snow(code);
    rain = code >= 51 && !snowing;
    fog = code == 45 || code == 48;
    ice = f != null && f.n("temperature_2m") < -15;
    breeze = f == null ? 1 : 1 + (float) f.n("wind_speed_10m") / 15;
    amount = f == null ? 0 : (float) f.n("precipitation");
    LocalDateTime now = f == null ? LocalDateTime.now() : LocalDateTime.now(f.zone);
    float progress = .44f;
    if (f != null && !f.sun("sunrise", 0).equals("—") && !f.sun("sunset", 0).equals("—")) {
      int a = LocalTime.parse(f.sun("sunrise", 0)).toSecondOfDay(),
          b = LocalTime.parse(f.sun("sunset", 0)).toSecondOfDay();
      if (b > a) progress = (now.toLocalTime().toSecondOfDay() - a) / (float) (b - a);
    }
    twilight = abs(progress - .5) < .58 && abs(progress - .5) > .41;
    int selection = prefs.getInt("theme", 0);
    int mode = selection == 4 ? 1 : prefs.getInt("light", 0);
    night =
        mode == 1
            ? (getResources().getConfiguration().uiMode & 48) == 32
            : mode == 2 || mode == 0 && f != null && f.n("is_day") == 0 && !twilight;
    sunX = .83f - .18f * progress;
    sunY = .414f - .225f * (float) sin(PI * progress);
    theme = selection == 4 ? (night ? 2 : 1) : selection;
    top =
        night
            ? 0xff050e27
            : theme == 2
                ? 0xff101732
                : theme == 3
                    ? 0xff493e93
                    : storm
                        ? 0xff192639
                        : code >= 3 ? 0xff344e70 : theme == 1 ? 0xff1479bb : 0xff0a4d96;
    horizon =
        night
            ? 0xff34467a
            : twilight ? 0xffffad6d : theme == 3 ? 0xff83dbcf : code >= 3 ? 0xffb3c4d4 : 0xffb8e6ff;
    water = night ? 0xff08152b : theme == 3 ? 0xff202045 : 0xff062947;
    hills = Bitmap.createBitmap(720, 820, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(hills);
    p.setShader(
        new LinearGradient(
            0, 206, 0, 780, blend(horizon, 0xff15628a, .54f), water, Shader.TileMode.CLAMP));
    c.drawRect(0, 206, 720, 820, p);
    p.setShader(null);
    boolean autumn = now.getMonthValue() >= 9 && now.getMonthValue() <= 10;
    for (int layer = 0; layer < 5; layer++) {
      int base = blend(horizon, water, .32f + layer * .155f);
      float[] ridge = new float[721];
      for (int x = 0; x <= 720; x++) {
        double edge = pow(abs(x - 360) / 360., 1.5);
        ridge[x] =
            (float)
                (98
                    + layer * 32
                    - edge * (50 + layer * 11)
                    + sin(x * .017 + layer * 4) * 23
                    + sin(x * .044 + layer * 5) * 10
                    + sin(x * .13) * 3
                    + sin(x * .61) * 1.3
                    + random.nextFloat() * 3);
      }
      for (int x = 0; x < 720; x++) {
        float y = ridge[x], b = 206 + layer * 9;
        int shade = blend(base, water, min(.29f, max(0, (ridge[min(720, x + 7)] - y) / 30)));
        p.setColor(base);
        c.drawRect(x, y, x + 1, b, p);
        if (layer < 3) {
          p.setColor(shade);
          p.setAlpha(102);
          c.drawLine(x, y, x + 17, y + (b - y) * .5f, p);
        }
        if (layer < 2) {
          float cap =
              max(0, (ice || snowing || now.getMonthValue() == 12 ? 142 : 86) - y)
                  * (.25f + random.nextFloat() * .65f);
          p.setColor(blend(horizon, 0xffffffff, night ? .06f : .48f));
          c.drawLine(x, y, x + cap * .5f, y + cap, p);
        }
        if (layer >= 3 && x % 3 == 0 && abs(x - 360) > 140) {
          float ht = random.nextFloat() * (layer == 4 ? 57 : 22);
          p.setColor(autumn && x % 9 == 0 ? 0xff9c673a : shade);
          for (float z = 0; z < ht; z += 1.5f) {
            float w = z * random.nextFloat() * .24f;
            c.drawLine(x - w, y - ht + z, x + w, y - ht + z, p);
          }
          if (ice || snowing) {
            p.setColor(horizon);
            c.drawLine(x - 2, y - ht + 7, x, y - ht, p);
          }
        }
        p.setColor(shade);
        p.setAlpha(72);
        c.drawRect(x, b, x + 1, b + (b - y) * .45f + random.nextFloat() * 4, p);
      }
    }
    for (int i = 0; i < 4700; i++) {
      float x = random.nextFloat() * 720, y = 243 + random.nextFloat() * 577;
      p.setColor(horizon);
      p.setAlpha((int) (random.nextFloat() * 42 * max(0, 1 - (y - 243) / 577)));
      c.drawLine(x, y, x + random.nextFloat() * 32, y, p);
    }
    cloud = Bitmap.createBitmap(480, 240, Bitmap.Config.ARGB_8888);
    c = new Canvas(cloud);
    for (int i = 0; i < 145; i++) {
      float x = random.nextFloat() * 480,
          y = 130 + 40 * (float) sin(x * .019) + random.nextFloat() * 35,
          r = 10 + random.nextFloat() * 52;
      p.setShader(
          new RadialGradient(
              x,
              y,
              r,
              new int[] {0xaaffffff, 0x66ffffff, 0},
              new float[] {0, .54f, 1},
              Shader.TileMode.CLAMP));
      p.setAlpha(255);
      c.drawCircle(x, y, r, p);
    }
    p.setShader(null);
    // Feather the boundary of each layer to keep repeating cloud textures seamless.
    int[] pixels = new int[480 * 240];
    cloud.getPixels(pixels, 0, 480, 0, 0, 480, 240);
    for (int y = 0; y < 240; y++)
      for (int x = 0; x < 480; x++) {
        int i = y * 480 + x;
        float edge = min(1f, min(min(x, 479 - x) / 50f, min(y, 239 - y) / 36f));
        float grain =
            (float) (.85 + .08 * sin(x * .1 + sin(y * .1) * 2) + .06 * sin(y * .23 + x * .04));
        pixels[i] = (pixels[i] & 0xffffff) | ((int) (Color.alpha(pixels[i]) * edge * grain) << 24);
      }
    cloud.setPixels(pixels, 0, 480, 0, 0, 480, 240);
  }

  final RectF rect = new RectF();

  void frame(Canvas c, float t) {
    float w = getWidth(), h = getHeight();
    if (w <= 0 || h <= 0) return;
    c.save();
    c.translate(0, -shift);
    p.setAlpha(255);
    p.setShader(new LinearGradient(0, 0, 0, h * .49f, top, horizon, Shader.TileMode.CLAMP));
    c.drawRect(0, 0, w, h, p);
    p.setShader(null);
    if (night && code < 3) {
      for (int i = 0; i < 360; i += 3) {
        p.setColor(0xaaffffff);
        c.drawCircle(w * seeds[i], h * .45f * seeds[i + 1], seeds[i + 2] * 2, p);
      }
      float r = w * .047f;
      double phase = age(Instant.now()) * 2 * PI / 29.53059;
      p.setColor(0xfffff2d6);
      for (int y = -(int) r; y <= r; y++) {
        float dx = (float) sqrt(r * r - y * y);
        float sign = phase < PI ? 1 : -1;
        c.drawLine(
            w * .76f + sign * dx,
            h * .215f + y,
            w * .76f + sign * dx * (float) cos(phase),
            h * .215f + y,
            p);
      }
    } else if (!night && code < 3) {
      float x = w * sunX, y = h * sunY;
      p.setShader(
          new RadialGradient(
              x,
              y,
              w * .37f,
              new int[] {0xffffffff, 0x99ffedb1, 0x33fff5cb, 0x00fff7cf},
              new float[] {0, .14f, .47f, 1},
              Shader.TileMode.CLAMP));
      c.drawCircle(x, y, w * .37f, p);
      p.setShader(null);
      p.setColor(0xfffff8d9);
      c.drawCircle(x, y, w * .047f, p);
    }
    for (int j = 0; j < 3; j++) {
      float x = (t * breeze * (3 + j * 2) + j * w * .42f) % w, y = h * (.11f + j * .087f);
      p.setAlpha(night ? 20 : code == 0 ? 32 : code < 3 ? 100 : storm ? 40 : 155);
      for (int k = -1; k < 1; k++) {
        rect.set(x + k * w, y, x + (k + 1) * w, y + h * (fog ? .16f : .21f));
        c.drawBitmap(cloud, null, rect, p);
      }
    }
    p.setAlpha(255);
    rect.set(-w * .045f + tilt, h * .366f, w * 1.045f + tilt, h * 1.12f);
    c.drawBitmap(hills, null, rect, p);
    if (fog || snowing || rain) c.drawColor(fog ? 0x77879cb2 : snowing ? 0x4496b4cb : 0x440a192d);
    if (fog || snowing || twilight) {
      for (int n = 0; n < 2; n++) {
        float x = (t * breeze * (4 + n * 2) + n * w * .55f) % w;
        p.setAlpha(fog ? 145 : snowing ? 62 : 52);
        for (int k = -1; k <= 0; k++) {
          rect.set(x + k * w, h * (.36f + n * .065f), x + (k + 1) * w, h * (.5f + n * .065f));
          c.drawBitmap(cloud, null, rect, p);
        }
      }
      p.setAlpha(255);
    }
    if (showWalker && walker != null)
      walker.draw(c, w, h, prefs.getInt("motion", 70) / 70f, quality == 3);
    if (storm && t % 23 > 22.65) {
      p.setColor(0xbbe0edff);
      float x = w * .77f;
      for (int i = 0; i < 16; i++) {
        float a = x + (seeds[i] - .5f) * 32;
        c.drawLine(x, h * (.22f + i * .013f), a, h * (.233f + i * .013f), p);
        x = a;
      }
      c.drawColor(0x22ffffff);
    }
    if (rain || snowing) {
      int count =
          (code == 75 || code == 86 || code == 65 || code == 82 || storm || amount > 3) ? 380 : 132;
      for (int i = 0; i < count * 3; i += 3) {
        float z = .25f + seeds[i + 2],
            y = (seeds[i + 1] * h + t * z * (snowing ? 43 : 530)) % h,
            x =
                (seeds[i] * w + y * .063f * breeze + w + (snowing ? 18 * (float) sin(t + i) : 0))
                    % w;
        p.setColor(snowing ? 0xbbeaf7ff : 0x66e1efff);
        if (snowing) {
          if (z > 1.01f && i % 4 == 0) {
            c.save();
            c.translate(x, y);
            c.rotate((i * 31 + t * 18) % 360);
            p.setStrokeWidth(1.4f);
            for (int arm = 0; arm < 6; arm++) {
              c.drawLine(0, 0, 0, -5 * z, p);
              c.drawLine(0, -2.6f * z, 1.6f * z, -4 * z, p);
              c.rotate(60);
            }
            p.setStrokeWidth(0);
            c.restore();
          } else c.drawCircle(x, y, z * 2.15f, p);
        } else if (i % 21 == 0) {
          p.setStyle(Paint.Style.STROKE);
          p.setStrokeWidth(1);
          float r = (t + i * .23f) % 2 * 9;
          c.drawOval(x - r, h * .59f + z * 48 - r * .23f, x + r, h * .59f + z * 48 + r * .23f, p);
          p.setStyle(Paint.Style.FILL);
          p.setStrokeWidth(0);
        } else c.drawLine(x, y, x + z * 2 * breeze, y + z * 29, p);
      }
    }
    p.setAlpha(255);
    p.setShader(
        new LinearGradient(
            0, h * .34f, w * .78f, h * .26f, 0x66052248, 0x00052248, Shader.TileMode.CLAMP));
    c.drawRect(0, 0, w, h * 1.1f, p);
    p.setShader(null);
    c.restore();
  }

  WindowWeather foregroundWeather;

  private Bitmap frost;
  private int frostWidth, frostHeight, frostBlur;

  // Shared low-resolution landscape for the frosted surfaces. Only software
  // resources created by this scene are sampled, never Views or hardware bitmaps.
  Bitmap frostLayer() {
    int w = getWidth(), h = getHeight(), blur = prefs.getInt("blur", 12);
    if (quality >= 2 || blur <= 0 || w <= 0 || h <= 0) return null;
    if (frost != null && w == frostWidth && h == frostHeight && blur == frostBlur) return frost;
    float step =
        Math.max(
            Math.max(w, h) / 320f,
            getResources().getDisplayMetrics().density * Math.max(2, blur * .65f));
    int x = Math.max(2, Math.round(w / step)), y = Math.max(2, Math.round(h / step));
    Bitmap layer = Bitmap.createBitmap(x, y, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(layer);
    Paint tint = new Paint(Paint.FILTER_BITMAP_FLAG);
    tint.setShader(new LinearGradient(0, 0, 0, y * .49f, top, horizon, Shader.TileMode.CLAMP));
    c.drawRect(0, 0, x, y, tint);
    tint.setShader(null);
    c.drawBitmap(hills, null, new RectF(-x * .045f, y * .366f, x * 1.045f, y * 1.12f), tint);
    if (fog || snowing || rain) c.drawColor(fog ? 0x77879cb2 : snowing ? 0x4496b4cb : 0x440a192d);
    frostWidth = w;
    frostHeight = h;
    frostBlur = blur;
    frost = layer;
    return layer;
  }

  float clock() {
    return quality == 3
        ? 0
        : android.os.SystemClock.uptimeMillis() % 3600000 / 1000f * prefs.getInt("motion", 70) / 70;
  }

  protected void onDraw(Canvas c) {
    frame(c, clock());
    if (foregroundWeather != null) foregroundWeather.invalidate();
    if (running && quality != 3 && prefs.getInt("motion", 70) > 0 && isShown())
      postInvalidateDelayed(new int[] {16, 34, 90, 0}[quality]);
  }
}
