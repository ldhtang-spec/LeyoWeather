package com.leyou.weather;

import android.graphics.*;
import android.os.Build;
import android.view.*;
import android.widget.*;

class Glass extends LinearLayout {
  final Scene scene;
  final Paint p = new Paint(3);
  final float dp;
  final int[] pos = new int[2];
  float x, y;
  boolean down;
  Bitmap sample;
  BitmapShader texture;
  Shader lens;
  View backdrop;
  final int[] origin = new int[2];

  Glass(Scene s) {
    super(s.getContext());
    scene = s;
    dp = getResources().getDisplayMetrics().density;
    setWillNotDraw(false);
    setOrientation(VERTICAL);
    setPadding(px(17), px(15), px(17), px(16));
    setClipChildren(true);
  }

  int px(int i) {
    return Math.round(i * dp);
  }

  public boolean dispatchTouchEvent(MotionEvent e) {
    x = e.getX();
    y = e.getY();
    if (e.getActionMasked() == 0 || e.getActionMasked() == 1 || e.getActionMasked() == 3) {
      down = e.getActionMasked() == 0;
      if (scene.quality != 3)
        animate()
            .scaleX(down ? .985f : 1)
            .scaleY(down ? .985f : 1)
            .setDuration(180)
            .setInterpolator(new android.view.animation.OvershootInterpolator())
            .start();
      invalidate();
    }
    return super.dispatchTouchEvent(e);
  }

  protected void onDraw(Canvas c) {
    float w = getWidth(), h = getHeight(), r = px(28);
    if (w < 2 || h < 2) return;
    int blur = scene.prefs.getInt("blur", 12);
    if (backdrop != null && blur > 0) blur = Math.max(blur, px(14));
    if (blur > 0 && scene.quality < 2 && scene.getWidth() > 0) {
      if (sample == null || sample.getHeight() != Math.max(2, (int) h / blur)) {
        sample =
            Bitmap.createBitmap(
                Math.max(2, (int) w / blur), Math.max(2, (int) h / blur), Bitmap.Config.ARGB_8888);
        texture = new BitmapShader(sample, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        m.setScale(w / sample.getWidth(), h / sample.getHeight());
        texture.setLocalMatrix(m);
        lens = texture;
        if (Build.VERSION.SDK_INT >= 33)
          try {
            lens = optics(texture, w, h, r);
          } catch (RuntimeException ignored) {
          }
      }
      getLocationOnScreen(pos);
      View source = backdrop == null ? scene : backdrop;
      source.getLocationOnScreen(origin);
      Canvas back = new Canvas(sample);
      back.scale(sample.getWidth() / w, sample.getHeight() / h);
      back.translate(origin[0] - pos[0], origin[1] - pos[1]);
      if (backdrop == null) scene.frame(back, scene.clock());
      else backdrop.draw(back);
      p.setShader(lens);
      p.setAlpha(backdrop == null ? 184 : 222);
      c.drawRoundRect(0, 0, w, h, r, r, p);
      p.setShader(null);
    }
    int theme = scene.theme;
    p.setColor(new int[] {0xff072441, 0xff276799, 0xff040817, 0xff362456}[theme]);
    int opacity = scene.prefs.getInt("opacity", 48);
    if (backdrop != null) opacity = Math.max(45, Math.min(75, opacity + 5));
    p.setAlpha(opacity * 255 / 100);
    c.drawRoundRect(0, 0, w, h, r, r, p);
    p.setAlpha(255);
    p.setShader(
        new LinearGradient(
            0,
            0,
            w,
            h,
            new int[] {0x42ffffff, 0x0bdaffff, 0x00ffffff, 0x1c94dfff},
            null,
            Shader.TileMode.CLAMP));
    c.drawRoundRect(0, 0, w, h, r, r, p);
    if (down) {
      p.setShader(new RadialGradient(x, y, px(110), 0x42ffffff, 0, Shader.TileMode.CLAMP));
      c.drawRoundRect(0, 0, w, h, r, r, p);
    }
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(dp);
    p.setShader(
        new LinearGradient(
            0,
            0,
            w,
            h,
            new int[] {0xc6ffffff, 0x33dffaff, 0x1556baff, 0x77eeffff},
            null,
            Shader.TileMode.CLAMP));
    c.drawRoundRect(dp, dp, w - dp, h - dp, r, r, p);
    p.setStyle(Paint.Style.FILL);
    p.setShader(null);
  }

  @android.annotation.TargetApi(33)
  static Shader optics(Shader input, float w, float h, float r) {
    RuntimeShader s =
        new RuntimeShader(
            "uniform shader src; uniform float2 size; uniform float radius; half4 main(float2 p){"
                + " float2 d=p-size*.5; float2 q=abs(d)-size*.5+radius; float"
                + " dist=length(max(q,0.))+min(max(q.x,q.y),0.)-radius; float2"
                + " offset=d/size*exp(min(dist,0.)*.12)*18.; half4 a=src.eval(p-offset);return"
                + " half4(src.eval(p-offset*1.13).r,a.g,src.eval(p-offset*.87).b,a.a);}");
    s.setInputShader("src", input);
    s.setFloatUniform("size", w, h);
    s.setFloatUniform("radius", r);
    return s;
  }
}
