package com.leyou.weather;

import static java.lang.Math.*;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import java.util.function.IntConsumer;

/**
 * Lightweight, zero-bitmap vector controls and Bento dashboard gauges. Pure Canvas primitives keep
 * memory overhead negligible on low-end devices.
 */
final class Controls {
  static final int WHITE = Color.WHITE, SOFT = 0xffd5eaff, ACCENT = 0xffaeecff;

  static void styleInput(EditText input, float dp) {
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(0x28061a2e);
    bg.setCornerRadius(16 * dp);
    bg.setStroke(max(1, Math.round(dp)), 0x66dff4ff);
    input.setBackground(bg);
    input.setTextColor(WHITE);
    input.setHintTextColor(0x99d5eaff);
    int h = Math.round(14 * dp), v = Math.round(12 * dp);
    input.setPadding(h, v, h, v);
    input.setMinHeight(Math.round(48 * dp));
  }

  /** Tactile spring press feedback (0.97x compress on touch, soft spring bounce on release). */
  static void pressSpring(View v) {
    v.setOnTouchListener(
        (view, e) -> {
          if (!ValueAnimator.areAnimatorsEnabled()) return false;
          int a = e.getActionMasked();
          if (a == MotionEvent.ACTION_DOWN) {
            view.animate()
                .scaleX(.972f)
                .scaleY(.972f)
                .setDuration(90)
                .setInterpolator(new DecelerateInterpolator())
                .start();
          } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            view.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(260)
                .setInterpolator(new OvershootInterpolator(2.1f))
                .start();
          }
          return false;
        });
  }

  /** Pill-shaped liquid-glass switch with smooth animated thumb. */
  static final class GlassSwitch extends View {
    final float dp;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rect = new RectF();
    boolean checked;
    float pos;
    ValueAnimator anim;
    Runnable onChange;

    GlassSwitch(Context c, boolean initial, Runnable onChange) {
      super(c);
      dp = getResources().getDisplayMetrics().density;
      checked = initial;
      pos = initial ? 1f : 0f;
      this.onChange = onChange;
      setClickable(true);
      setFocusable(true);
      setOnClickListener(
          v -> {
            checked = !checked;
            animateTo(checked ? 1f : 0f);
            if (this.onChange != null) this.onChange.run();
          });
    }

    void animateTo(float target) {
      if (anim != null) anim.cancel();
      if (!ValueAnimator.areAnimatorsEnabled()) {
        pos = target;
        invalidate();
        return;
      }
      anim = ValueAnimator.ofFloat(pos, target);
      anim.setDuration(200);
      anim.addUpdateListener(
          a -> {
            pos = (float) a.getAnimatedValue();
            invalidate();
          });
      anim.start();
    }

    @Override
    protected void onMeasure(int w, int h) {
      setMeasuredDimension(Math.round(52 * dp), Math.round(32 * dp));
    }

    @Override
    protected void onDraw(Canvas c) {
      float w = getWidth(), h = getHeight();
      float pad = 2 * dp, r = (h - 2 * pad) / 2f;
      rect.set(pad, pad, w - pad, h - pad);
      int offColor = 0x38ffffff, onColor = 0xd94ecbff;
      p.setStyle(Paint.Style.FILL);
      p.setColor(blendArgb(offColor, onColor, pos));
      c.drawRoundRect(rect, r, r, p);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(dp);
      p.setColor(blendArgb(0x66ffffff, 0xb8e6fbff, pos));
      c.drawRoundRect(rect, r, r, p);
      float thumbR = r - 3 * dp;
      float cx = pad + r + pos * (w - 2 * pad - 2 * r);
      float cy = h / 2f;
      p.setStyle(Paint.Style.FILL);
      p.setColor(0x30001830);
      c.drawCircle(cx, cy + dp, thumbR, p);
      p.setColor(WHITE);
      c.drawCircle(cx, cy, thumbR, p);
    }
  }

  /** Thick rounded liquid-glass slider with tactile drag. */
  static final class GlassSlider extends View {
    final float dp;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rect = new RectF();
    final int max;
    int value;
    final IntConsumer onChanged;

    GlassSlider(Context c, int max, int initial, IntConsumer onChanged) {
      super(c);
      dp = getResources().getDisplayMetrics().density;
      this.max = max(1, max);
      this.value = max(0, min(this.max, initial));
      this.onChanged = onChanged;
      setClickable(true);
    }

    @Override
    protected void onMeasure(int w, int h) {
      setMeasuredDimension(MeasureSpec.getSize(w), Math.round(44 * dp));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
      int action = e.getActionMasked();
      if (action == MotionEvent.ACTION_DOWN
          || action == MotionEvent.ACTION_MOVE
          || action == MotionEvent.ACTION_UP) {
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        float pad = 12 * dp;
        float span = max(1f, getWidth() - 2 * pad);
        float ratio = max(0f, min(1f, (e.getX() - pad) / span));
        int next = Math.round(ratio * max);
        if (next != value) {
          value = next;
          invalidate();
          if (onChanged != null) onChanged.accept(value);
        }
        return true;
      }
      return super.onTouchEvent(e);
    }

    @Override
    protected void onDraw(Canvas c) {
      float w = getWidth(), h = getHeight();
      float pad = 12 * dp, cy = h / 2f, trackH = 8 * dp, r = trackH / 2f;
      float fraction = value / (float) max;
      float thumbX = pad + fraction * (w - 2 * pad);

      // Background track
      rect.set(pad, cy - r, w - pad, cy + r);
      p.setShader(null);
      p.setStyle(Paint.Style.FILL);
      p.setColor(0x36ffffff);
      c.drawRoundRect(rect, r, r, p);

      // Active fill
      if (thumbX > pad + r) {
        rect.set(pad, cy - r, thumbX, cy + r);
        p.setShader(
            new LinearGradient(
                pad, cy, thumbX, cy, 0xcc6dd5ff, 0xffe4faff, Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, r, r, p);
        p.setShader(null);
      }

      // Track border
      rect.set(pad, cy - r, w - pad, cy + r);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(.8f * dp);
      p.setColor(0x55ffffff);
      c.drawRoundRect(rect, r, r, p);

      // Thumb
      float tr = 10.5f * dp;
      p.setStyle(Paint.Style.FILL);
      p.setColor(0x38001933);
      c.drawCircle(thumbX, cy + 1.2f * dp, tr, p);
      p.setColor(WHITE);
      c.drawCircle(thumbX, cy, tr, p);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(dp);
      p.setColor(0x88baefff);
      c.drawCircle(thumbX, cy, tr, p);
    }
  }

  /**
   * Compact vector gauge for Bento atmospheric cards.
   *
   * <ul>
   *   <li>kind 0: Wind compass (v1 = direction degrees)
   *   <li>kind 1: UV rainbow scale (v1 = uv index 0..11+)
   *   <li>kind 2: Linear progress bar (v1 = ratio 0..1, v2 = accent argb)
   *   <li>kind 3: Semicircular pressure dial (v1 = pressure hPa)
   * </ul>
   */
  static final class Gauge extends View {
    final float dp;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rect = new RectF();
    final Path head = new Path();
    final int kind;
    final float v1;
    final int tint;
    private Shader uvShader;
    private float uvShaderW;
    private float progress = 1f;
    private boolean animated;
    private ValueAnimator anim;

    Gauge(Context c, int kind, float v1, int tint) {
      super(c);
      dp = getResources().getDisplayMetrics().density;
      this.kind = kind;
      this.v1 = v1;
      this.tint = tint;
      if (ValueAnimator.areAnimatorsEnabled()) progress = 0f;
    }

    /** Ola-style continuous spring interpolation triggered when card scrolls into view. */
    void animateIn(boolean allowMotion) {
      if (animated) return;
      animated = true;
      if (!allowMotion || !ValueAnimator.areAnimatorsEnabled()) {
        progress = 1f;
        invalidate();
        return;
      }
      if (anim != null) anim.cancel();
      anim = ValueAnimator.ofFloat(0f, 1f);
      anim.setDuration(640);
      anim.setInterpolator(t -> 1f - Meteo.springOffset(t));
      anim.addUpdateListener(
          a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
          });
      anim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
      super.onDetachedFromWindow();
      if (anim != null) anim.cancel();
    }

    @Override
    protected void onDraw(Canvas c) {
      float w = getWidth(), h = getHeight();
      if (w < 4 || h < 4) return;
      p.setShader(null);
      float k = progress;
      if (kind == 0) {
        // Wind compass
        float cx = w / 2f, cy = h / 2f, r = min(w, h) * .42f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f * dp);
        p.setColor(0x45ffffff);
        c.drawCircle(cx, cy, r, p);
        for (int i = 0; i < 12; i++) {
          double a = toRadians(i * 30);
          float inner = i % 3 == 0 ? r - 5 * dp : r - 2.5f * dp;
          p.setColor(i == 0 ? ACCENT : 0x55ffffff);
          c.drawLine(
              cx + (float) sin(a) * inner,
              cy - (float) cos(a) * inner,
              cx + (float) sin(a) * r,
              cy - (float) cos(a) * r,
              p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(9 * dp);
        p.setColor(SOFT);
        c.drawText("北", cx, cy - r + 13 * dp, p);
        if (Float.isFinite(v1)) {
          c.save();
          c.rotate(v1 - (1f - k) * 115f, cx, cy);
          p.setStrokeWidth(2.4f * dp);
          p.setStrokeCap(Paint.Cap.ROUND);
          p.setColor(ACCENT);
          c.drawLine(cx, cy + r * .45f, cx, cy - r * .62f, p);
          p.setStyle(Paint.Style.FILL);
          head.rewind();
          head.moveTo(cx, cy - r * .76f);
          head.lineTo(cx - 4 * dp, cy - r * .48f);
          head.lineTo(cx + 4 * dp, cy - r * .48f);
          head.close();
          c.drawPath(head, p);
          c.restore();
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(WHITE);
        c.drawCircle(cx, cy, 2.8f * dp, p);
      } else if (kind == 1) {
        // UV rainbow bar
        float barH = 6 * dp, cy = h / 2f, r = barH / 2f, pad = 4 * dp;
        rect.set(pad, cy - r, w - pad, cy + r);
        p.setStyle(Paint.Style.FILL);
        if (uvShader == null || uvShaderW != w) {
          uvShader =
              new LinearGradient(
                  pad,
                  cy,
                  w - pad,
                  cy,
                  new int[] {0xff5ee38f, 0xffffe056, 0xffff9243, 0xffff4d6d, 0xffb36bff},
                  null,
                  Shader.TileMode.CLAMP);
          uvShaderW = w;
        }
        p.setShader(uvShader);
        c.drawRoundRect(rect, r, r, p);
        p.setShader(null);
        float t = (Float.isFinite(v1) ? max(0f, min(1f, v1 / 11f)) : 0f) * max(0f, min(1.06f, k));
        float mx = pad + min(1f, t) * (w - 2 * pad);
        p.setColor(0x5500162b);
        c.drawCircle(mx, cy, 6.2f * dp, p);
        p.setColor(WHITE);
        c.drawCircle(mx, cy, 4.6f * dp, p);
      } else if (kind == 2) {
        // Clean linear progress bar
        float barH = 6 * dp, cy = h / 2f, r = barH / 2f;
        rect.set(0, cy - r, w, cy + r);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x32ffffff);
        c.drawRoundRect(rect, r, r, p);
        float t =
            (Float.isFinite(v1) ? max(0f, min(1f, v1)) : 0f) * max(0f, min(1.04f, k));
        if (t > .02f) {
          rect.set(0, cy - r, max(barH, min(w, w * t)), cy + r);
          p.setColor(tint);
          c.drawRoundRect(rect, r, r, p);
        }
      } else if (kind == 3) {
        // Pressure semicircular arc (960..1050 hPa)
        float cx = w / 2f, r = min(w * .42f, h * .76f), cy = h * .82f;
        rect.set(cx - r, cy - r, cx + r, cy + r);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(5 * dp);
        p.setColor(0x36ffffff);
        c.drawArc(rect, 190, 160, false, p);
        float t =
            (Float.isFinite(v1) ? max(0f, min(1f, (v1 - 960f) / 90f)) : .5f)
                * max(0f, min(1.05f, k));
        float sweep = min(160f, 160 * t);
        p.setColor(ACCENT);
        c.drawArc(rect, 190, sweep, false, p);
        double ang = toRadians(190 + sweep);
        float px = cx + (float) cos(ang) * r, py = cy + (float) sin(ang) * r;
        p.setStyle(Paint.Style.FILL);
        p.setColor(WHITE);
        c.drawCircle(px, py, 4 * dp, p);
      }
    }
  }

  /**
   * Bottom city pager indicator: teardrop GPS location pin for auto-located city, circular dots for
   * saved cities. Active city is solid white; inactive cities are soft translucent white.
   */
  static final class CityDots extends View {
    final float dp;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path pin = new Path();
    final Path hole = new Path();
    final boolean[] isGps;
    final int activeIndex;
    final IntConsumer onSelect;
    final float step, padH;

    CityDots(Context c, boolean[] isGps, int activeIndex, IntConsumer onSelect) {
      super(c);
      dp = getResources().getDisplayMetrics().density;
      this.isGps = isGps;
      this.activeIndex = activeIndex;
      this.onSelect = onSelect;
      step = 18 * dp;
      padH = 14 * dp;
      setClickable(true);
      setOnTouchListener(
          (v, e) -> {
            if (!isEnabled()) return false;
            if (e.getActionMasked() == MotionEvent.ACTION_UP && isGps.length > 0) {
              float startX = padH + step * .5f;
              int idx = Math.round((e.getX() - startX) / step);
              idx = max(0, min(isGps.length - 1, idx));
              if (idx != activeIndex && this.onSelect != null) this.onSelect.accept(idx);
              return true;
            }
            return e.getActionMasked() == MotionEvent.ACTION_DOWN;
          });
    }

    @Override
    protected void onMeasure(int w, int h) {
      int width = Math.round(padH * 2 + max(1, isGps.length) * step);
      int height = Math.round(32 * dp);
      setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas c) {
      if (isGps.length == 0) return;
      float cy = getHeight() * .5f;
      float startX = padH + step * .5f;
      p.setStyle(Paint.Style.FILL);
      for (int i = 0; i < isGps.length; i++) {
        float cx = startX + i * step;
        boolean active = i == activeIndex;
        int color = active ? Color.WHITE : 0x78ffffff;
        if (isGps[i]) {
          float r = 4.6f * dp;
          float topY = cy - 1.5f * dp;
          float tipY = cy + 6.0f * dp;
          pin.rewind();
          pin.addCircle(cx, topY, r, Path.Direction.CW);
          pin.moveTo(cx - r * .88f, topY + r * .46f);
          pin.lineTo(cx, tipY);
          pin.lineTo(cx + r * .88f, topY + r * .46f);
          pin.close();
          hole.rewind();
          hole.addCircle(cx, topY, r * .39f, Path.Direction.CW);
          pin.op(hole, Path.Op.DIFFERENCE);

          // Soft shadow for legibility over bright skies/snow
          p.setColor(0x38001528);
          c.save();
          c.translate(0, dp * .8f);
          c.drawPath(pin, p);
          c.restore();

          p.setColor(color);
          c.drawPath(pin, p);
        } else {
          float r = (active ? 3.8f : 3.4f) * dp;
          p.setColor(0x38001528);
          c.drawCircle(cx, cy + dp * .8f, r, p);
          p.setColor(color);
          c.drawCircle(cx, cy, r, p);
        }
      }
    }
  }

  /** Crisp vector filled rounded-triangle warning icon with exclamation mark cutout. */
  static final class WarnIcon extends View {
    final float dp;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path tri = new Path();
    final Path cut = new Path();

    WarnIcon(Context c) {
      super(c);
      dp = getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onMeasure(int w, int h) {
      int sz = Math.round(18 * dp);
      setMeasuredDimension(sz, sz);
    }

    @Override
    protected void onDraw(Canvas c) {
      float w = getWidth(), h = getHeight();
      tri.rewind();
      tri.moveTo(w * .5f, h * .10f);
      tri.lineTo(w * .93f, h * .87f);
      tri.lineTo(w * .07f, h * .87f);
      tri.close();
      p.setStyle(Paint.Style.FILL);
      p.setPathEffect(new CornerPathEffect(2.4f * dp));
      p.setColor(WHITE);
      c.saveLayer(0, 0, w, h, null);
      c.drawPath(tri, p);
      p.setPathEffect(null);
      p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
      p.setStrokeCap(Paint.Cap.ROUND);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(1.9f * dp);
      c.drawLine(w * .5f, h * .38f, w * .5f, h * .59f, p);
      p.setStyle(Paint.Style.FILL);
      c.drawCircle(w * .5f, h * .73f, 1.15f * dp, p);
      p.setXfermode(null);
      c.restore();
    }
  }

  private static int blendArgb(int a, int b, float t) {
    return Color.argb(
        (int) (Color.alpha(a) * (1 - t) + Color.alpha(b) * t),
        (int) (Color.red(a) * (1 - t) + Color.red(b) * t),
        (int) (Color.green(a) * (1 - t) + Color.green(b) * t),
        (int) (Color.blue(a) * (1 - t) + Color.blue(b) * t));
  }
}
