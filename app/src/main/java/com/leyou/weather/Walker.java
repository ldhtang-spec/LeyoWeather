package com.leyou.weather;

import static com.leyou.weather.Meteo.*;
import static java.lang.Math.*;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.view.View;

/**
 * Plays 10 native transparent Animated WebP entrance animations (Spring/Summer/Autumn/Winter/Rain x
 * Male/Female) via Android ImageDecoder / AnimatedImageDrawable (API 28+, ~405 KB single-frame
 * RAM). Plays once and rests cleanly on the final frame with zero per-frame allocations and full
 * pause/resume lifecycle support.
 */
final class Walker {
  private static final String[][] ANIM_ASSETS = {
    {"anim_m_0.webp", "anim_m_1.webp", "anim_m_2.webp", "anim_m_3.webp", "anim_m_rain.webp"},
    {"anim_f_0.webp", "anim_f_1.webp", "anim_f_2.webp", "anim_f_3.webp", "anim_f_rain.webp"}
  };
  private static final int[][] STATIC_SPRITES = {
    {
      R.drawable.char_m_0,
      R.drawable.char_m_1,
      R.drawable.char_m_2,
      R.drawable.char_m_3,
      R.drawable.char_m_rain
    },
    {
      R.drawable.char_f_0,
      R.drawable.char_f_1,
      R.drawable.char_f_2,
      R.drawable.char_f_3,
      R.drawable.char_f_rain
    }
  };
  private static final String[][] OUTFIT_COPY = {
    {
      "休闲衬衫外套、圆领短袖、直筒休闲裤和运动鞋",
      "透气短袖、休闲短裤和运动鞋",
      "羊毛长大衣、高领针织衫、直筒长裤和切尔西靴",
      "保暖羽绒服、羊绒围巾、羊毛长裤和冬靴",
      "羊毛长大衣、高领针织衫、直筒长裤和切尔西靴，手持长柄雨伞"
    },
    {
      "针织开衫、内搭打底衫、百褶中长裙和运动鞋",
      "轻薄连衣裙、遮阳草帽和凉鞋",
      "系带长风衣、高领针织衫、修身长裤和短靴",
      "保暖羽绒服、羊绒围巾、修身长裤和冬靴",
      "系带长风衣、高领针织衫、修身长裤和短靴，手持长柄雨伞"
    }
  };

  private static int cachedStaticRes;
  private static Bitmap cachedStatic;

  final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  final boolean female, umbrella, windy;
  final int season, style, slot;
  final String outfit;
  final double feels;
  private final Context appCtx;
  private final int staticRes;
  private final Drawable anim;
  private boolean started, finished;
  private int lastSkyColor = Integer.MIN_VALUE;
  private LightingColorFilter lightFilter;
  private final RectF fallbackRect = new RectF();
  private final Shader shadow =
      new RadialGradient(0, 0, 1, 0x62041220, 0x00041220, Shader.TileMode.CLAMP);

  private static synchronized Bitmap loadStatic(Context ctx, int resId) {
    if (cachedStaticRes == resId && cachedStatic != null && !cachedStatic.isRecycled())
      return cachedStatic;
    BitmapFactory.Options o = new BitmapFactory.Options();
    o.inScaled = false;
    Bitmap bmp = BitmapFactory.decodeResource(ctx.getResources(), resId, o);
    if (bmp != null) {
      cachedStaticRes = resId;
      cachedStatic = bmp;
    }
    return bmp;
  }

  Walker(View host, Forecast f, int gender, int look) {
    Context ctx = host.getContext();
    appCtx = ctx.getApplicationContext();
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
    slot = umbrella ? 4 : season;
    staticRes = STATIC_SPRITES[g][slot];

    Drawable decoded = null;
    if (Build.VERSION.SDK_INT >= 28) {
      try {
        ImageDecoder.Source src =
            ImageDecoder.createSource(ctx.getAssets(), "anim/" + ANIM_ASSETS[g][slot]);
        decoded = ImageDecoder.decodeDrawable(src);
        if (decoded instanceof AnimatedImageDrawable aid) {
          aid.setRepeatCount(0);
          aid.setCallback(host);
          aid.registerAnimationCallback(
              new Animatable2.AnimationCallback() {
                @Override
                public void onAnimationEnd(Drawable d) {
                  finished = true;
                }
              });
        }
      } catch (Exception ignored) {
      }
    }
    anim = decoded;

    String advice = OUTFIT_COPY[g][slot];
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

  void setRunning(boolean running) {
    if (Build.VERSION.SDK_INT >= 28 && anim instanceof AnimatedImageDrawable aid) {
      if (!running) {
        if (aid.isRunning()) aid.stop();
      } else if (started && !finished && !aid.isRunning()) {
        aid.start();
      }
    }
  }

  private LightingColorFilter filterFor(int skyColor) {
    if (skyColor != lastSkyColor || lightFilter == null) {
      lastSkyColor = skyColor;
      float skyLum =
          (.299f * Color.red(skyColor)
                  + .587f * Color.green(skyColor)
                  + .114f * Color.blue(skyColor))
              / 255f;
      float mul = .78f + .22f * max(0f, min(1f, skyLum * 1.4f));
      int mr = Math.round(255 * mul);
      int mg = Math.round(255 * mul);
      int mb = Math.round(255 * min(1f, mul + (1f - skyLum) * .05f));
      int tintAdd =
          Color.rgb(
              Color.red(skyColor) / 20, Color.green(skyColor) / 20, Color.blue(skyColor) / 18);
      lightFilter = new LightingColorFilter(Color.rgb(mr, mg, mb), tintAdd);
    }
    return lightFilter;
  }

  void draw(Canvas c, float w, float h, float speed, boolean still, int skyColor, int groundColor) {
    LightingColorFilter filter = filterFor(skyColor);
    float cx = w * .78f;
    float footY = h * .566f;

    if (anim != null && !still && speed > 0) {
      if (Build.VERSION.SDK_INT >= 28
          && anim instanceof AnimatedImageDrawable aid
          && !started
          && !finished) {
        started = true;
        aid.start();
      }
      int iw = max(1, anim.getIntrinsicWidth()), ih = max(1, anim.getIntrinsicHeight());
      float targetH = min(w * .66f, h * .285f);
      float targetW = targetH * iw / (float) ih;
      float left = cx - targetW * .5f;
      float top = footY - targetH * .96f;

      c.save();
      c.translate(cx, footY);
      c.scale(targetW * .26f, targetH * .022f);
      p.setColorFilter(null);
      p.setShader(shadow);
      p.setAlpha(185);
      c.drawCircle(0, 0, 1f, p);
      p.setShader(null);
      c.restore();

      c.save();
      c.translate(left, top);
      c.scale(targetW / iw, targetH / ih);
      anim.setBounds(0, 0, iw, ih);
      anim.setColorFilter(filter);
      anim.draw(c);
      anim.setColorFilter(null);
      c.restore();
      return;
    }

    Bitmap bmp = loadStatic(appCtx, staticRes);
    if (bmp == null || bmp.isRecycled()) return;
    float targetH = umbrella ? min(w * .52f, h * .245f) * 1.16f : min(w * .52f, h * .245f);
    float targetW = targetH * bmp.getWidth() / (float) bmp.getHeight();
    fallbackRect.set(cx - targetW * .5f, footY - targetH, cx + targetW * .5f, footY);
    p.setColorFilter(filter);
    p.setAlpha(255);
    c.drawBitmap(bmp, null, fallbackRect, p);
    p.setColorFilter(null);
  }
}
