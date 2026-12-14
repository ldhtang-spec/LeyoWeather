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
  private final Path clipPath = new Path();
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
    float r = Math.min(px(28), Math.min(w, h) * .5f);
    clipPath.rewind();
    clipPath.addRoundRect(0, 0, w, h, r, r, Path.Direction.CW);
    bevel =
        new LinearGradient(
            0,
            0,
            w * .42f,
            Math.min(h, w) * .85f,
            new int[] {0x55ffffff, 0x16c7efff, 0x00184d80, 0x2406274b, 0x42d0faff},
            new float[] {0, .24f, .52f, .84f, 1},
            Shader.TileMode.CLAMP);
    sheen =
        new LinearGradient(
            0,
            0,
            w,
            h,
            new int[] {0x38ffffff, 0x09daffff, 0x00ffffff, 0x1694dfff},
            null,
            Shader.TileMode.CLAMP);
    edge =
        new LinearGradient(
            0,
            0,
            w,
            h,
            new int[] {0x9effffff, 0x2cdffaff, 0x1456baff, 0x58eeffff},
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
      // Clip to the exact card outline and use smooth quadratic alpha falloff so corners stay seamless.
      if (strength > 0) {
        c.save();
        c.clipPath(clipPath);
        p.setStyle(Paint.Style.STROKE);
        float band = Math.min(Math.min(w, h) / 28f, dp * (.85f + strength * .65f));
        p.setStrokeWidth(band + dp * .6f);
        for (int i = rings.length - 1; i >= 0; i--) {
          float t = 1 - i / (float) rings.length;
          float inset = band * (i + .5f);
          float bend = Math.min(Math.min(w, h) * .14f, dp * 24 * strength * t * t);
          lensMatrix.set(transform);
          lensMatrix.postScale(1 + 2 * bend / w, 1 + 2 * bend / h, w / 2, h / 2);
          rings[i].setLocalMatrix(lensMatrix);
          p.setShader(rings[i]);
          p.setAlpha((int) (135 * t * t * strength));
          float cr = Math.max(0f, r - inset);
          c.drawRoundRect(inset, inset, w - inset, h - inset, cr, cr, p);
        }
        p.setStyle(Paint.Style.FILL);
        c.restore();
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
    c.save();
    c.clipPath(clipPath);
    p.setStyle(Paint.Style.STROKE);
    if (strength > 0) {
      // Soft, feathered inner rim highlight without stepped corner ridges
      p.setShader(bevel);
      float[] widths = {dp * 3.4f, dp * 2.0f, dp * 1.1f};
      int[] alphas = {28, 44, 66};
      for (int i = 0; i < widths.length; i++) {
        float inset = widths[i] * .5f;
        p.setStrokeWidth(widths[i]);
        p.setAlpha((int) (strength * alphas[i]));
        float cr = Math.max(0f, r - inset);
        c.drawRoundRect(inset, inset, w - inset, h - inset, cr, cr, p);
      }
      p.setAlpha(255);
    }
    float rim = dp * (.95f + strength * .35f);
    float rimInset = rim * .5f;
    float rimR = Math.max(0f, r - rimInset);
    p.setStrokeWidth(rim);
    p.setShader(edge);
    c.drawRoundRect(rimInset, rimInset, w - rimInset, h - rimInset, rimR, rimR, p);
    p.setStyle(Paint.Style.FILL);
    p.setShader(null);
    c.restore();
  }
}
