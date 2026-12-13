package com.leyou.weather;

import static com.leyou.weather.Meteo.*;
import static java.lang.Math.*;

import android.content.Context;
import android.graphics.*;

/**
 * Editorial painterly human traveller with smooth depth-fade editorial reveal, subtle breathing
 * & breeze shimmer (zero rubber leg distortion), and 1:1 portrait-matched outfit advice.
 */
final class Walker {
  private static final int[][] SPRITES = {
    {R.drawable.char_m_0, R.drawable.char_m_1, R.drawable.char_m_2, R.drawable.char_m_3},
    {R.drawable.char_f_0, R.drawable.char_f_1, R.drawable.char_f_2, R.drawable.char_f_3}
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
  private static int cachedRes;
  private static Bitmap cachedBitmap;

  final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  final boolean female, umbrella, windy;
  final int season, style;
  final String outfit;
  final double feels;
  final long born = android.os.SystemClock.uptimeMillis();
  private final Bitmap sprite;
  private final Shader shadow =
      new RadialGradient(0, 0, 1, 0x6e041220, 0x00041220, Shader.TileMode.CLAMP);

  // Subtle 4x8 mesh for gentle upper-hair & lower-coat breeze shimmer only (feet & legs stay rock-solid)
  private static final int COLS = 4, ROWS = 8;
  private final float[] verts = new float[(COLS + 1) * (ROWS + 1) * 2];

  private static synchronized Bitmap load(Context ctx, int resId) {
    if (cachedRes == resId && cachedBitmap != null && !cachedBitmap.isRecycled())
      return cachedBitmap;
    BitmapFactory.Options o = new BitmapFactory.Options();
    o.inScaled = false;
    Bitmap bmp = BitmapFactory.decodeResource(ctx.getResources(), resId, o);
    if (bmp != null) {
      cachedRes = resId;
      cachedBitmap = bmp;
    }
    return bmp;
  }

  Walker(Context ctx, Forecast f, int gender, int look) {
    female = gender == 1;
    double t = f.n("apparent_temperature");
    double wind = f.n("wind_speed_10m");
    feels = Double.isFinite(t) ? t : f.n("temperature_2m");
    int recommended = clothing(feels, snow(f.code), wind, female);
    style = look >= 1 && look <= 8 ? look - 1 : recommended;
    season = max(0, min(3, style / 2));
    windy = wind >= 25;
    umbrella = (f.code >= 51 || f.n("precipitation") > 0) && !snow(f.code) && f.code < 95;
    sprite = load(ctx, SPRITES[female ? 1 : 0][season]);

    // Match outfit text 1:1 with the displayed seasonal portrait
    String advice = PORTRAIT_OUTFITS[female ? 1 : 0][season];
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
    else if (umbrella) advice += "，出门记得带伞";
    else if (f.code >= 51 || rainSoon) advice += "，备好雨具或防水外层";
    if (windy) advice += "，外层注意防风";
    if (feels - low >= 5 && low < 21)
      advice += "。未来4小时体感下降明显，" + (low < 5 ? "备好保暖层" : "带件可穿脱的外套");
    outfit = advice;
  }

  void draw(Canvas c, float w, float h, float speed, boolean still, int skyColor, int groundColor) {
    if (sprite == null || sprite.isRecycled()) return;
    float age =
        still || speed == 0 ? 10f : (android.os.SystemClock.uptimeMillis() - born) * .001f * speed;
    // Smooth, poised editorial fade & gentle rise-in (zero rubber leg distortion)
    float u = min(1f, age / .90f);
    float ease = 1f - (1f - u) * (1f - u) * (1f - u);

    float targetH = min(w * .52f, h * .245f) * (.96f + .04f * ease);
    float targetW = targetH * sprite.getWidth() / (float) sprite.getHeight();
    float cx = w * .79f;
    float footY = h * .562f + (1f - ease) * targetH * .045f;

    // Soft ground contact shadow anchored directly beneath the boots
    c.save();
    c.translate(cx, footY);
    c.scale(targetW * .38f, targetH * .028f);
    p.setColorFilter(null);
    p.setShader(shadow);
    p.setAlpha(Math.round(255 * ease));
    c.drawCircle(0, 0, 1f, p);
    p.setShader(null);
    c.restore();

    // Subtle atmospheric lighting integration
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
    p.setColorFilter(new LightingColorFilter(Color.rgb(mr, mg, mb), tintAdd));
    p.setAlpha(Math.round(255 * ease));

    // Gentle breathing + ultra-subtle breeze shimmer on hair/coat edges (legs stay 100% solid)
    float left = cx - targetW * .5f;
    float top = footY - targetH;
    float breeze = still ? 0f : (windy ? 1.35f : .75f);
    float breath = still ? 0f : (float) sin(age * 1.9) * targetH * .0035f;

    int idx = 0;
    for (int r = 0; r <= ROWS; r++) {
      float v = r / (float) ROWS;
      // Only gently ripple coat hem (v=0.45..0.78) and hair tips (v=0.10..0.30); lock head & legs
      float hemBand = v > .42f && v < .82f ? (float) sin(PI * (v - .42f) / .40f) : 0f;
      float hairBand = female && v > .08f && v < .34f ? (float) sin(PI * (v - .08f) / .26f) : 0f;
      float wave =
          (float) sin(age * 2.3 - v * 3.8) * targetW * .014f * breeze * (hemBand + hairBand * .8f);
      for (int col = 0; col <= COLS; col++) {
        float hu = col / (float) COLS;
        float edgeOnly = hu > .55f ? (hu - .55f) / .45f : 0f;
        float dx = wave * edgeOnly;
        float dy = -breath * (1f - v);
        verts[idx++] = left + hu * targetW + dx;
        verts[idx++] = top + v * targetH + dy;
      }
    }

    c.drawBitmapMesh(sprite, COLS, ROWS, verts, 0, null, 0, p);
    p.setColorFilter(null);
    p.setAlpha(255);
  }
}
