package com.leyou.weather;

import static com.leyou.weather.Meteo.*;
import static java.lang.Math.*;

import android.content.*;
import android.graphics.*;
import android.view.*;
import java.time.*;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

class Scene extends View {
  private static final Map<String, Bitmap> HILLS_CACHE =
      new LinkedHashMap<String, Bitmap>(4, .75f, true) {
        protected boolean removeEldestEntry(Map.Entry<String, Bitmap> eldest) {
          return size() > 3;
        }
      };
  private static Bitmap CLOUD_CACHE;

  final Walker walker;
  boolean showWalker;
  final Paint p = new Paint(3);
  final Random random = new Random(73);
  final SharedPreferences prefs;
  final Bitmap hills, cloud;
  final boolean snowing, rain, storm, fog, ice, clear;
  final Forecast forecast;
  boolean night, twilight;
  final int code, quality, theme;
  final float breeze, amount;
  float sunX, sunY, warmth;
  float shift, tilt;
  boolean running;
  final float[] seeds = new float[1200];
  int top, horizon;
  final int water, dayTop, dayEdge;

  record Palette(
      int zenith,
      int haze,
      int nightSky,
      int nightHaze,
      int lake,
      int depth,
      int glass,
      int dawn,
      int sunset) {}

  static final Palette[] PALETTES = {
    new Palette(
        0xff4ea3f5,
        0xffd2eeff,
        0xff0d2240,
        0xff2f5b8a,
        0xff44addb,
        0xff2272a0,
        0xff1f5c7e,
        0xffffd6ad,
        0xffff9a6c),
    new Palette(
        0xff3a97e8,
        0xffe4f7ff,
        0xff0a1e38,
        0xff3b78a6,
        0xff52bce0,
        0xff2178a4,
        0xff1d6188,
        0xffffdfd4,
        0xffffb594),
    new Palette(
        0xff262a3a,
        0xff7a86a0,
        0xff08080e,
        0xff372d47,
        0xff4a445c,
        0xff11101a,
        0xff14121f,
        0xffb17e91,
        0xffa35f75),
    new Palette(
        0xff6e6ae0,
        0xffffd2e6,
        0xff230f39,
        0xff964c92,
        0xff4cc4c4,
        0xff355888,
        0xff42346e,
        0xffffc2be,
        0xffff86a4)
  };
  final Palette palette;
  int skyMiddle;

  private Shader skyShader, sunShader, knollShader, vignetteShader;
  private float skyShaderH, sunShaderW, sunShaderH, knollW, knollH, vignetteW, vignetteH;

  Shader skyGradient(float h) {
    return new LinearGradient(
        0,
        0,
        0,
        h * .49f,
        new int[] {top, skyMiddle, horizon},
        new float[] {0, .58f, 1},
        Shader.TileMode.CLAMP);
  }

  private Shader cachedSky(float h) {
    if (skyShader == null || skyShaderH != h) {
      skyShader = skyGradient(h);
      skyShaderH = h;
    }
    return skyShader;
  }

  private Shader cachedSun(float w, float h) {
    if (sunShader == null || sunShaderW != w || sunShaderH != h) {
      sunShader =
          new RadialGradient(
              w * sunX,
              h * sunY,
              w * .44f,
              new int[] {0xffffffff, 0xd8fff8df, 0x52fff7d6, 0x00ffffff},
              new float[] {0, .18f, .46f, 1},
              Shader.TileMode.CLAMP);
      sunShaderW = w;
      sunShaderH = h;
    }
    return sunShader;
  }

  private Shader cachedKnoll(float w, float h) {
    if (knollShader == null || knollW != w || knollH != h) {
      float kx = w * .79f, ky = h * .562f;
      knollShader =
          new RadialGradient(
              kx,
              ky + h * .025f,
              w * .36f,
              new int[] {
                blend(water, horizon, snowing ? .35f : .14f),
                blend(water, 0xff051018, .35f) & 0x00ffffff | 0xc8000000,
                0x00000000
              },
              new float[] {0f, .52f, 1f},
              Shader.TileMode.CLAMP);
      knollW = w;
      knollH = h;
    }
    return knollShader;
  }

  private Shader cachedVignette(float w, float h) {
    if (vignetteShader == null || vignetteW != w || vignetteH != h) {
      int scrimAlpha = night ? 0x54000000 : 0x1c000000;
      vignetteShader =
          new LinearGradient(
              0,
              h * .34f,
              w * .78f,
              h * .26f,
              (water & 0xffffff) | scrimAlpha,
              water & 0xffffff,
              Shader.TileMode.CLAMP);
      vignetteW = w;
      vignetteH = h;
    }
    return vignetteShader;
  }

  void setRunning(boolean on) {
    if (running == on) return;
    running = on;
    if (walker != null) walker.setRunning(on);
    if (on) invalidate();
  }

  protected void onDetachedFromWindow() {
    super.onDetachedFromWindow();
    setRunning(false);
  }

  private ColorFilter mountainTint;
  private long litMinute = Long.MIN_VALUE;

  boolean darkGlass() {
    int mode = prefs.getInt("theme", 0) == 4 ? 1 : prefs.getInt("light", 0);
    return mode == 0
        ? night
        : mode == 1 ? (getResources().getConfiguration().uiMode & 48) == 32 : mode == 2;
  }

  void updateLight() {
    long minute = System.currentTimeMillis() / 60000;
    if (litMinute == minute) return;
    litMinute = minute;
    Forecast f = forecast;
    LocalDateTime now = f == null ? LocalDateTime.now() : LocalDateTime.now(f.zone);
    int rise = -1, set = -1;
    if (f != null) {
      int index = (int) (now.toLocalDate().toEpochDay() - f.time.toLocalDate().toEpochDay());
      if (index < 0 || index >= 15) index = 0;
      try {
        rise = LocalTime.parse(f.sun("sunrise", index)).toSecondOfDay();
        set = LocalTime.parse(f.sun("sunset", index)).toSecondOfDay();
      } catch (java.time.format.DateTimeParseException ignored) {
      }
    } else {
      rise = 21600;
      set = 64800;
    }
    SkyTime sky =
        skyTime(now.toLocalTime().toSecondOfDay(), rise, set, f == null || f.n("is_day") == 1);
    night = sky.night();
    sunX = sky.x();
    sunY = sky.y();
    warmth = clear ? sky.warmth() : 0;
    twilight = warmth > .2f;
    float light = sky.light();
    top = blend(palette.nightSky(), dayTop, light);
    horizon =
        blend(
            clear ? palette.nightHaze() : blend(palette.nightHaze(), 0xff273143, .45f),
            dayEdge,
            light);
    horizon =
        blend(
            horizon,
            sunX < .5f && !night || sunX > .5f && night ? palette.dawn() : palette.sunset(),
            warmth * .93f);
    skyMiddle = blend(top, horizon, .49f);
    if (theme == 3 && clear)
      skyMiddle = blend(skyMiddle, night ? 0xff36b9a7 : 0xffdb5c9a, night ? .44f : .52f);
    mountainTint =
        light < 1
            ? new PorterDuffColorFilter(
                Color.argb(
                    (int) (176 * (1 - light)),
                    Color.red(palette.nightSky()),
                    Color.green(palette.nightSky()),
                    Color.blue(palette.nightSky())),
                PorterDuff.Mode.SRC_ATOP)
            : null;
    skyShader = null;
    sunShader = null;
    knollShader = null;
    vignetteShader = null;
    frost = null;
    invalidate();
  }

  static int blend(int a, int b, float f) {
    return Color.rgb(
        (int) (Color.red(a) * (1 - f) + Color.red(b) * f),
        (int) (Color.green(a) * (1 - f) + Color.green(b) * f),
        (int) (Color.blue(a) * (1 - f) + Color.blue(b) * f));
  }

  Scene(Context context, Forecast f) {
    super(context);
    forecast = f;
    prefs = Store.get(context).p;
    boolean auto = prefs.getBoolean("autoOutfit", true);
    int locked = auto ? 0 : prefs.getInt("heldOutfit", 0);
    walker = f == null ? null : new Walker(this, f, prefs.getInt("person", 0), locked);
    if (!auto && locked == 0 && walker != null)
      prefs.edit().putInt("heldOutfit", walker.style + 1).apply();
    quality = prefs.getInt("quality", 1);
    for (int i = 0; i < seeds.length; i++) seeds[i] = random.nextFloat();
    code = f == null ? 1 : f.code;
    storm = code >= 95;
    snowing = snow(code) || f != null && f.n("snowfall") > 0;
    rain = (code >= 51 || f != null && f.n("precipitation") > 0) && !snowing;
    clear = f == null || clearSky(code, f.n("cloud_cover"), f.n("precipitation"), f.n("snowfall"));
    fog = code == 45 || code == 48;
    ice = f != null && f.n("temperature_2m") < -15;
    breeze = f == null ? 1 : 1 + (float) f.n("wind_speed_10m") / 15;
    amount = f == null ? 0 : (float) f.n("precipitation");
    LocalDateTime now = f == null ? LocalDateTime.now() : LocalDateTime.now(f.zone);
    int selection = prefs.getInt("theme", 0);
    theme = activeTheme(selection, (getResources().getConfiguration().uiMode & 48) == 32);
    palette = PALETTES[theme];
    float cover = clear ? 0 : storm ? .62f : fog ? .45f : .34f;
    dayTop = blend(palette.zenith(), storm ? 0xff364354 : 0xff7a93ab, cover);
    dayEdge = blend(palette.haze(), storm ? 0xff8091a3 : 0xffd5e1eb, cover);
    horizon = dayEdge;
    water = palette.depth();
    boolean autumn = now.getMonthValue() >= 9 && now.getMonthValue() <= 10;
    boolean winterCap = ice || snowing || now.getMonthValue() == 12;
    boolean frostTrees = ice || snowing;
    String hillsKey =
        theme + ":" + dayEdge + ":" + water + ":" + winterCap + ":" + frostTrees + ":" + autumn;
    Bitmap cachedHills = HILLS_CACHE.get(hillsKey);
    if (cachedHills == null) {
      cachedHills = buildHills(palette, dayEdge, water, winterCap, frostTrees, autumn);
      HILLS_CACHE.put(hillsKey, cachedHills);
    }
    hills = cachedHills;
    if (CLOUD_CACHE == null) CLOUD_CACHE = buildCloud();
    cloud = CLOUD_CACHE;
    updateLight();
  }

  private static Bitmap buildHills(
      Palette palette,
      int horizon,
      int water,
      boolean winterCap,
      boolean frostTrees,
      boolean autumn) {
    Bitmap hills = Bitmap.createBitmap(720, 820, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(hills);
    Paint p = new Paint(3);
    Random random = new Random(73);
    p.setShader(
        new LinearGradient(
            0, 206, 0, 780, blend(horizon, palette.lake(), .78f), water, Shader.TileMode.CLAMP));
    c.drawRect(0, 206, 720, 820, p);
    p.setShader(null);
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
          float cap = max(0, (winterCap ? 142 : 86) - y) * (.25f + random.nextFloat() * .65f);
          p.setColor(blend(horizon, 0xffffffff, .48f));
          c.drawLine(x, y, x + cap * .5f, y + cap, p);
        }
        if (layer >= 3 && x % 3 == 0 && abs(x - 360) > 140) {
          float ht = random.nextFloat() * (layer == 4 ? 57 : 22);
          p.setColor(autumn && x % 9 == 0 ? 0xff9c673a : shade);
          for (float z = 0; z < ht; z += 1.5f) {
            float w = z * random.nextFloat() * .24f;
            c.drawLine(x - w, y - ht + z, x + w, y - ht + z, p);
          }
          if (frostTrees) {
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
    return hills;
  }

  private static Bitmap buildCloud() {
    Bitmap cloud = Bitmap.createBitmap(480, 240, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(cloud);
    Paint p = new Paint(3);
    Random random = new Random(137);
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
    return cloud;
  }

  final RectF rect = new RectF();

  void frame(Canvas c, float t) {
    float w = getWidth(), h = getHeight();
    if (w <= 0 || h <= 0) return;
    c.save();
    c.translate(0, -shift);
    p.setAlpha(255);
    p.setShader(cachedSky(h));
    c.drawRect(0, 0, w, h, p);
    p.setShader(null);
    if (night && clear) {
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
            w * sunX + sign * dx,
            h * sunY + y,
            w * sunX + sign * dx * (float) cos(phase),
            h * sunY + y,
            p);
      }
    } else if (!night && clear) {
      float x = w * sunX, y = h * sunY;
      p.setShader(cachedSun(w, h));
      c.drawCircle(x, y, w * .44f, p);
      p.setShader(null);
      // Soft radiant sunburst rays matching bright clear-sky sunlight
      c.save();
      c.translate(x, y);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeCap(Paint.Cap.ROUND);
      for (int ray = 0; ray < 8; ray++) {
        float rayLen = w * (ray % 2 == 0 ? .24f : .17f);
        p.setColor(0x34ffffff);
        p.setStrokeWidth(w * .009f);
        c.drawLine(0, -w * .06f, 0, -rayLen, p);
        c.rotate(45f);
      }
      c.restore();
      p.setStyle(Paint.Style.FILL);
      p.setColor(blend(0xffffffff, 0xffffcf86, warmth));
      c.drawCircle(x, y, w * .058f, p);
    }
    for (int j = 0; j < 3; j++) {
      float x = (t * breeze * (3 + j * 2) + j * w * .42f) % w, y = h * (.11f + j * .087f);
      p.setAlpha(night ? clear ? 20 : 57 : !clear ? storm ? 62 : 155 : code == 0 ? 32 : 100);
      for (int k = -1; k < 1; k++) {
        rect.set(x + k * w, y, x + (k + 1) * w, y + h * (fog ? .16f : .21f));
        c.drawBitmap(cloud, null, rect, p);
      }
    }
    p.setAlpha(255);
    rect.set(-w * .045f + tilt, h * .366f, w * 1.045f + tilt, h * 1.12f);
    p.setColorFilter(mountainTint);
    c.drawBitmap(hills, null, rect, p);
    p.setColorFilter(null);
    if (fog || snowing || rain) c.drawColor(fog ? 0x5c9eb2c4 : snowing ? 0x36a4c2d8 : 0x2a0f253c);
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
    if (showWalker && walker != null) {
      // Soft atmospheric foreground shoreline knoll grounding the traveller in the landscape
      float kx = w * .79f, ky = h * .562f;
      p.setStyle(Paint.Style.FILL);
      p.setShader(cachedKnoll(w, h));
      c.save();
      c.scale(1f, .24f, kx, ky);
      c.drawCircle(kx, ky, w * .36f, p);
      c.restore();
      p.setShader(null);
      walker.draw(c, w, h, prefs.getInt("motion", 70) / 70f, quality == 3, horizon, water);
    }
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
    p.setShader(cachedVignette(w, h));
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
    Bitmap layer = Bitmap.createBitmap(x, y, Bitmap.Config.RGB_565);
    Canvas c = new Canvas(layer);
    Paint tint = new Paint(Paint.FILTER_BITMAP_FLAG);
    tint.setShader(skyGradient(y));
    c.drawRect(0, 0, x, y, tint);
    tint.setShader(null);
    tint.setColorFilter(mountainTint);
    c.drawBitmap(hills, null, new RectF(-x * .045f, y * .366f, x * 1.045f, y * 1.12f), tint);
    if (fog || snowing || rain) c.drawColor(fog ? 0x5c9eb2c4 : snowing ? 0x36a4c2d8 : 0x2a0f253c);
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
