package com.leyou.weather;

import static com.leyou.weather.Meteo.*;
import static java.lang.Math.*;

import android.content.Context;
import android.graphics.*;

/**
 * Editorial painterly human traveller with per-season matched 4-frame walk-in sprite cycles
 * (smoothly inter-frame blended for fluid motion), real hand-held umbrella portraits on rainy
 * days, and strict 1:1 outfit consistency between walking and standing states.
 */
final class Walker {
  private static final int[][] SPRITES = {
    {R.drawable.char_m_0, R.drawable.char_m_1, R.drawable.char_m_2, R.drawable.char_m_3},
    {R.drawable.char_f_0, R.drawable.char_f_1, R.drawable.char_f_2, R.drawable.char_f_3}
  };
  private static final int[] RAIN_SPRITES = {R.drawable.char_m_rain, R.drawable.char_f_rain};
  // Exact per-season matched walk cycles (null falls back to clean depth-fade so outfits never clash)
  private static final int[][][] WALK_FRAMES = {
    {
      null,
      null,
      {R.drawable.walk_m_0, R.drawable.walk_m_1, R.drawable.walk_m_2, R.drawable.walk_m_3},
      {R.drawable.walk_m3_0, R.drawable.walk_m3_1, R.drawable.walk_m3_2, R.drawable.walk_m3_3}
    },
    {
      {R.drawable.walk_f0_0, R.drawable.walk_f0_1, R.drawable.walk_f0_2, R.drawable.walk_f0_3},
      null,
      {R.drawable.walk_f_0, R.drawable.walk_f_1, R.drawable.walk_f_2, R.drawable.walk_f_3},
      {R.drawable.walk_f3_0, R.drawable.walk_f3_1, R.drawable.walk_f3_2, R.drawable.walk_f3_3}
    }
  };
  private static final String[][] PORTRAIT_OUTFITS = {
    {
      "休闲衬衫外套、圆领短袖、直筒休闲裤和运动鞋",
      "透气短袖、休闲短裤和运动鞋",
      "羊毛长大衣、高领针织衫、直筒长裤和切尔西靴",
      "保暖羽绒服、羊绒围巾、羊毛长裤和冬靴"
    },
    {
      "针织开衫、内搭打底衫、百褶中长裙和运动鞋",
      "轻薄连衣裙、遮阳草帽和凉鞋",
      "系带长风衣、高领针织衫、修身长裤和短靴",
      "保暖羽绒服、羊绒围巾、修身长裤和冬靴"
    }
  };
  private static final String[] RAIN_OUTFITS = {
    "羊毛长大衣、高领针织衫、直筒长裤和切尔西靴，手持长柄雨伞",
    "系带长风衣、高领针织衫、修身长裤和短靴，手持长柄雨伞"
  };

  private static int cachedIdleRes;
  private static Bitmap cachedIdle;
  private static int cachedWalkKey = -1;
  private static Bitmap[] cachedWalk;

  final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  final boolean female, umbrella, windy;
  final int season, style;
  final String outfit;
  final double feels;
  final long born = android.os.SystemClock.uptimeMillis();
  private final Bitmap idleSprite;
  private final Bitmap[] walkSprites;
  private final Shader shadow =
      new RadialGradient(0, 0, 1, 0x6e041220, 0x00041220, Shader.TileMode.CLAMP);

  private static final int COLS = 4, ROWS = 8;
  private final float[] verts = new float[(COLS + 1) * (ROWS + 1) * 2];

  private static Bitmap decode(Context ctx, int resId) {
    BitmapFactory.Options o = new BitmapFactory.Options();
    o.inScaled = false;
    return BitmapFactory.decodeResource(ctx.getResources(), resId, o);
  }

  private static synchronized Bitmap loadIdle(Context ctx, int resId) {
    if (cachedIdleRes == resId && cachedIdle != null && !cachedIdle.isRecycled()) return cachedIdle;
    Bitmap bmp = decode(ctx, resId);
    if (bmp != null) {
      cachedIdleRes = resId;
      cachedIdle = bmp;
    }
    return bmp;
  }

  private static synchronized Bitmap[] loadWalk(Context ctx, int g, int walkSeason) {
    int[] res = WALK_FRAMES[g][walkSeason];
    if (res == null) return null;
    int key = g * 10 + walkSeason;
    if (cachedWalkKey == key && cachedWalk != null) return cachedWalk;
    Bitmap[] frames = new Bitmap[4];
    for (int i = 0; i < 4; i++) frames[i] = decode(ctx, res[i]);
    cachedWalkKey = key;
    cachedWalk = frames;
    return frames;
  }

  Walker(Context ctx, Forecast f, int gender, int look) {
    female = gender == 1;
    int g = female ? 1 : 0;
    double t = f.n("apparent_temperature");
    double wind = f.n("wind_speed_10m");
    feels = Double.isFinite(t) ? t : f.n("temperature_2m");
    int recommended = clothing(feels, snow(f.code), wind, female);
    style = look >= 1 && look <= 8 ? look - 1 : recommended;
    season = max(0, min(3, style / 2));
    windy = wind >= 25;
    umbrella = (f.code >= 51 || f.n("precipitation") > 0) && !snow(f.code) && f.code < 95;

    // Rain portraits wear the autumn coat, so match walk-in to autumn coat when raining
    int walkSeason = umbrella ? 2 : season;
    int idleRes = umbrella ? RAIN_SPRITES[g] : SPRITES[g][season];
    idleSprite = loadIdle(ctx, idleRes);
    walkSprites = loadWalk(ctx, g, walkSeason);

    String advice = umbrella ? RAIN_OUTFITS[g] : PORTRAIT_OUTFITS[g][season];
    double low = feels;
    boolean rainSoon = false;
    for (int i = f.start; i < f.start + 4; i++) {
      double next = f.hour("apparent_temperature", i);
      if (Double.isFinite(next)) low = Math.min(low, next);
      rainSoon |= f.hour("precipitation_probability", i) >= 60;
    }
    if (feels < -10) advice += "，内加抓绒层和保暖裤";
    if (snow(f.code)) advice += "，雪天注意防滑";
    else if (f.code >= 95) advice += "，雷雨时尽量留在室内";
    else if (!umbrella && (f.code >= 51 || rainSoon)) advice += "，备好雨具或防水外层";
    if (windy) advice += "，外层注意防风";
    if (feels - low >= 5 && low < 21)
      advice += "。未来4小时体感下降明显，" + (low < 5 ? "备好保暖层" : "带件可穿脱的外套");
    outfit = advice;
  }

  void draw(Canvas c, float w, float h, float speed, boolean still, int skyColor, int groundColor) {
    if (idleSprite == null || idleSprite.isRecycled()) return;
    float age =
        still || speed == 0 ? 10f : (android.os.SystemClock.uptimeMillis() - born) * .001f * speed;
    boolean hasWalk = walkSprites != null && !still && speed > 0;
    float baseH = min(w * .52f, h * .245f);
    float cx, footY, settle, shadowAlpha;

    if (hasWalk) {
      float u = min(1f, age / 1.85f);
      float ease = 1f - (1f - u) * (1f - u) * (1f - u);
      settle = max(0f, min(1f, (age - 1.55f) / .45f));
      cx = w * (1.10f - .31f * ease);
      footY = h * .562f;
      shadowAlpha = min(1f, u * 2.4f);
    } else {
      float u = min(1f, age / .85f);
      float ease = 1f - (1f - u) * (1f - u) * (1f - u);
      settle = ease;
      cx = w * .79f;
      footY = h * .562f + (1f - ease) * baseH * .04f;
      shadowAlpha = ease;
    }

    // Ground contact shadow
    c.save();
    c.translate(cx, footY);
    c.scale(baseH * .16f, baseH * .028f);
    p.setColorFilter(null);
    p.setShader(shadow);
    p.setAlpha(Math.round(255 * shadowAlpha));
    c.drawCircle(0, 0, 1f, p);
    p.setShader(null);
    c.restore();

    // Atmospheric lighting integration
    float skyLum =
        (.299f * Color.red(skyColor) + .587f * Color.green(skyColor) + .114f * Color.blue(skyColor))
            / 255f;
    float mul = .76f + .24f * max(0f, min(1f, skyLum * 1.4f));
    int mr = Math.round(255 * mul);
    int mg = Math.round(255 * mul);
    int mb = Math.round(255 * min(1f, mul + (1f - skyLum) * .06f));
    int tintAdd =
        Color.rgb(
            Color.red(skyColor) / 18, Color.green(skyColor) / 18, Color.blue(skyColor) / 16);
    LightingColorFilter lightFilter = new LightingColorFilter(Color.rgb(mr, mg, mb), tintAdd);

    // Phase 1: Inter-frame blended 4-frame human walk cycle in the exact matching seasonal outfit
    if (hasWalk && settle < 1f) {
      float fPos = age * 6.0f;
      int f0 = ((int) fPos) & 3;
      int f1 = (f0 + 1) & 3;
      float blend = fPos - (int) fPos;
      float groupAlpha = min(1f, age * 2.2f) * (1f - settle);
      p.setColorFilter(lightFilter);
      Bitmap b0 = walkSprites[f0], b1 = walkSprites[f1];
      if (b0 != null && !b0.isRecycled()) {
        float ww = baseH * b0.getWidth() / (float) b0.getHeight();
        p.setAlpha(Math.round(255 * groupAlpha * (1f - blend * .55f)));
        c.drawBitmap(b0, null, new RectF(cx - ww * .5f, footY - baseH, cx + ww * .5f, footY), p);
      }
      if (b1 != null && !b1.isRecycled() && blend > .15f) {
        float ww = baseH * b1.getWidth() / (float) b1.getHeight();
        p.setAlpha(Math.round(255 * groupAlpha * blend * .75f));
        c.drawBitmap(b1, null, new RectF(cx - ww * .5f, footY - baseH, cx + ww * .5f, footY), p);
      }
    }

    // Phase 2: Standing seasonal / real hand-held umbrella portrait with subtle breeze shimmer
    if (settle > 0f) {
      float targetH = umbrella ? baseH * 1.16f : baseH;
      float targetW = targetH * idleSprite.getWidth() / (float) idleSprite.getHeight();
      float left = cx - targetW * .5f;
      float top = footY - targetH;
      float breeze = still ? 0f : (windy ? 1.3f : .7f);
      float breath = still ? 0f : (float) sin(age * 1.9) * targetH * .003f;

      int idx = 0;
      for (int r = 0; r <= ROWS; r++) {
        float v = r / (float) ROWS;
        float hemBand = v > .45f && v < .82f ? (float) sin(PI * (v - .45f) / .37f) : 0f;
        float hairBand =
            !umbrella && female && v > .08f && v < .34f ? (float) sin(PI * (v - .08f) / .26f) : 0f;
        float wave =
            (float) sin(age * 2.3 - v * 3.8) * targetW * .012f * breeze * (hemBand + hairBand * .8f);
        for (int col = 0; col <= COLS; col++) {
          float hu = col / (float) COLS;
          float edgeOnly = hu > .55f ? (hu - .55f) / .45f : 0f;
          verts[idx++] = left + hu * targetW + wave * edgeOnly;
          verts[idx++] = top + v * targetH - breath * (1f - v);
        }
      }
      p.setColorFilter(lightFilter);
      p.setAlpha(Math.round(255 * settle));
      c.drawBitmapMesh(idleSprite, COLS, ROWS, verts, 0, null, 0, p);
    }

    p.setColorFilter(null);
    p.setAlpha(255);
  }
}
