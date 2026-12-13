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
  private Shader sheen, edge;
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
    if (layer != null) {
      if (sample != layer) {
        sample = layer;
        texture = new BitmapShader(layer, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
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
      p.setShader(null);
    }
    p.setColor(
        switch (scene.theme) {
          case 1 -> 0xff276799;
          case 2 -> 0xff040817;
          case 3 -> 0xff362456;
          default -> 0xff072441;
        });
    int opacity = scene.prefs.getInt("opacity", 48);
    if (modal) opacity = Math.max(layer == null ? 78 : 56, Math.min(85, opacity + 10));
    p.setAlpha(opacity * 255 / 100);
    c.drawRoundRect(0, 0, w, h, r, r, p);
    p.setAlpha(255);
    p.setShader(sheen);
    c.drawRoundRect(0, 0, w, h, r, r, p);
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(dp);
    p.setShader(edge);
    c.drawRoundRect(dp, dp, w - dp, h - dp, r, r, p);
    p.setStyle(Paint.Style.FILL);
    p.setShader(null);
  }
}
