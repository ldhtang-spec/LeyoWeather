package com.leyou.weather;

import android.graphics.*;
import android.view.*;
import android.widget.*;

class Glass extends LinearLayout {
  final Scene scene;
  final Paint p = new Paint(3);
  final float dp;
  final int[] pos = new int[2];
  private final Matrix transform = new Matrix();
  private final int[] origin = new int[2];
  private Bitmap sample;
  private BitmapShader texture;
  private Shader sheen, edge, bevel;
  private final Matrix lensMatrix = new Matrix();
  private final BitmapShader[] rings = new BitmapShader[6];
  boolean modal;

  Glass(Scene s) {
    super(s.getContext());
    scene = s;
    dp = getResources().getDisplayMetrics().density;
    setWillNotDraw(false);
    setOrientation(VERTICAL);
    setPadding(px(17), px(15), px(17), px(16));
  }

  int px(int i) {
    return Math.round(i * dp);
  }

  @Override
  protected void onSizeChanged(int w, int h, int oldW, int oldH) {
    if (w < 1 || h < 1) return;
    bevel =
        new LinearGradient(
            0,
            0,
            w * .34f,
            Math.min(h, w) * .83f,
            new int[] {0x96ffffff, 0x24c7efff, 0x19184d80, 0x5006274b, 0x6dd0faff},
            new float[] {0, .22f, .51f, .86f, 1},
            Shader.TileMode.CLAMP);
    sheen =
        new LinearGradient(
            0,
            0,
            w,
            h,
            new int[] {0x42ffffff, 0x0bdaffff, 0x00ffffff, 0x1c94dfff},
            null,
            Shader.TileMode.CLAMP);
    edge =
        new LinearGradient(
            0,
            0,
            w,
            h,
            new int[] {0xc6ffffff, 0x33dffaff, 0x1556baff, 0x77eeffff},
            null,
            Shader.TileMode.CLAMP);
  }

  @Override
  protected void onDraw(Canvas c) {
    float w = getWidth(), h = getHeight(), r = px(28);
    if (w < 2 || h < 2) return;
    // Each panel only moves a texture matrix. Never capture a View or draw the GPU
    // hierarchy from a dialog, and never mutate a bitmap already submitted to RenderThread.
    Bitmap layer = scene.frostLayer();
    float strength = scene.prefs.getInt("lens", 75) * .01f;
    if (layer != null) {
      if (sample != layer) {
        sample = layer;
        texture = new BitmapShader(layer, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        for (int i = 0; i < rings.length; i++)
          rings[i] = new BitmapShader(layer, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
      }
      getLocationOnScreen(pos);
      scene.getLocationOnScreen(origin);
      transform.setScale(
          (float) scene.getWidth() / layer.getWidth(),
          (float) scene.getHeight() / layer.getHeight());
      transform.postTranslate(origin[0] - pos[0], origin[1] - pos[1] - scene.shift);
      texture.setLocalMatrix(transform);
      p.setShader(texture);
      p.setAlpha(modal ? 226 : 175);
      c.drawRoundRect(0, 0, w, h, r, r, p);
      // A convex rim samples progressively farther inside the scene near the edge.
      // Each ring owns its matrix so recorded display lists never share a mutable shader.
      if (strength > 0) {
        p.setStyle(Paint.Style.STROKE);
        float band = Math.min(Math.min(w, h) / 20, dp * (1.1f + strength));
        p.setStrokeWidth(band + .8f);
        for (int i = rings.length - 1; i >= 0; i--) {
          float t = 1 - i / (float) rings.length;
          float inset = band * (i + .5f);
          float bend = Math.min(Math.min(w, h) * .18f, dp * 32 * strength * t * t);
          lensMatrix.set(transform);
          lensMatrix.postScale(1 + 2 * bend / w, 1 + 2 * bend / h, w / 2, h / 2);
          rings[i].setLocalMatrix(lensMatrix);
          p.setShader(rings[i]);
          p.setAlpha((int) (245 * t * strength));
          c.drawRoundRect(inset, inset, w - inset, h - inset, r - inset, r - inset, p);
        }
        p.setStyle(Paint.Style.FILL);
      }
      p.setShader(null);
    }
    p.setColor(scene.palette.glass());
    int opacity = scene.prefs.getInt("opacity", 48);
    if (scene.darkGlass() && scene.theme != 2) {
      p.setColor(scene.palette.nightSky());
      opacity += Math.round((100 - opacity) * .16f);
    }
    if (modal) opacity = Math.max(layer == null ? 78 : 56, Math.min(85, opacity + 10));
    p.setAlpha(opacity * 255 / 100);
    c.drawRoundRect(0, 0, w, h, r, r, p);
    p.setAlpha(255);
    p.setShader(sheen);
    c.drawRoundRect(0, 0, w, h, r, r, p);
    p.setStyle(Paint.Style.STROKE);
    if (strength > 0) {
      p.setShader(bevel);
      for (int i = 3; i >= 1; i--) {
        float d = dp * (1.3f + i * 1.6f);
        p.setStrokeWidth(2 * d);
        p.setAlpha((int) (strength * 116 / i));
        c.drawRoundRect(d, d, w - d, h - d, r - d, r - d, p);
      }
      p.setAlpha(255);
    }
    p.setStrokeWidth(dp * (1 + strength * .85f));
    p.setShader(edge);
    c.drawRoundRect(dp, dp, w - dp, h - dp, r, r, p);
    p.setStyle(Paint.Style.FILL);
    p.setShader(null);
  }
}
