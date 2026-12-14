package com.leyou.weather;

import static com.leyou.weather.Forecast.*;
import static com.leyou.weather.Meteo.*;
import static java.lang.Math.*;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.*;
import android.location.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import org.json.*;

public class MainActivity extends Activity implements LocationListener, SensorEventListener {
  Store db;
  SharedPreferences p;
  Forecast f;
  Scene scene;
  float dp;
  LinearLayout body, bar, heroView;
  ScrollView scroll;
  FrameLayout root;
  String page = "home", message = "";
  TextView status, headline, barSummary, pullHint;
  Controls.CityDots cityDots;
  boolean dotsShown = true;
  boolean advancedVisual;
  int top, bottom, token;
  boolean busy, foreground, locating;
  android.net.ConnectivityManager.NetworkCallback reconnect;
  final Handler handler = new Handler(Looper.getMainLooper());
  final String[] modules = {"逐小时预报", "多日预报", "降水趋势", "空气质量", "风与大气", "日月轨迹", "今日生活指南"};
  static final int WHITE = Color.WHITE, SOFT = 0xffd5eaff, ACCENT = 0xffaeecff;
  static final int M = -1, W = -2;

  int px(int v) {
    return Math.round(dp * v);
  }

  String temp(double n) {
    return Meteo.temp(n, p.getBoolean("F", false));
  }

  String wind(double n) {
    return p.getBoolean("ms", false) ? num(n / 3.6) + " m/s" : num(n) + " km/h";
  }

  String clock(LocalTime t) {
    return t.format(
        DateTimeFormatter.ofPattern(p.getBoolean("12", false) ? "ah:mm" : "HH:mm", Locale.CHINA));
  }

  int days() {
    return p.getBoolean("long", false) ? 15 : 7;
  }

  TextView text(ViewGroup g, String s, int size, int color) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setIncludeFontPadding(false);
    t.setShadowLayer(6, 0, 2, 0x46001735);
    t.setGravity(Gravity.CENTER_VERTICAL);
    t.setPadding(0, px(4), 0, px(4));
    g.addView(
        t,
        new LinearLayout.LayoutParams(
            g instanceof LinearLayout l && l.getOrientation() == 0 ? W : M, W));
    return t;
  }

  void weight(View v) {
    v.setLayoutParams(new LinearLayout.LayoutParams(0, W, 1));
  }

  LinearLayout row(ViewGroup g) {
    LinearLayout l = new LinearLayout(this);
    l.setGravity(Gravity.CENTER_VERTICAL);
    g.addView(l, M, W);
    return l;
  }

  TextView action(ViewGroup g, String s, Runnable r) {
    TextView t = text(g, s, 16, WHITE);
    t.setMinHeight(px(48));
    t.setGravity(Gravity.CENTER);
    t.setPadding(px(9), px(6), px(9), px(6));
    if (g != bar) {
      float lens = p.getInt("lens", 75) / 100f;
      if (lens > 0) {
        GradientDrawable capsule =
            new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[] {0x52ffffff, 0x142e85b5, 0x2458c4fc, 0x4abcefff});
        capsule.setCornerRadius(px(19));
        capsule.setStroke(Math.max(1, px(1)), 0x85e1f7ff);
        capsule.setAlpha((int) (255 * lens));
        // Keep the full 48 dp touch target and inset only the visible capsule.
        int side =
            g instanceof LinearLayout row && row.getOrientation() == LinearLayout.HORIZONTAL
                ? px(4)
                : 0;
        t.setBackground(new InsetDrawable(capsule, side, px(5), side, px(5)));
        t.setPadding(px(10) + side, px(8), px(10) + side, px(8));
      }
    }
    Controls.pressSpring(t);
    t.setOnClickListener(v -> r.run());
    return t;
  }

  void link(ViewGroup g, String title, Runnable r) {
    LinearLayout l = row(g);
    TextView t = text(l, title, 16, WHITE);
    weight(t);
    t.setMinHeight(px(49));
    text(l, "›", 23, SOFT);
    l.setOnClickListener(v -> r.run());
  }

  Glass panel(String label) {
    Glass l = new Glass(scene);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(M, W);
    lp.bottomMargin = px(14);
    body.addView(l, lp);
    if (!label.isEmpty()) {
      TextView t = text(l, label, 13, SOFT);
      t.setLetterSpacing(.07f);
      t.setPadding(0, 0, 0, px(9));
    }
    return l;
  }

  void gap(ViewGroup g, int h) {
    g.addView(new Space(this), 1, px(h));
  }

  void note(String s) {
    message = s;
    if (status != null) {
      status.setVisibility(0);
      status.setText(s);
    }
  }

  void toast(String s) {
    Toast.makeText(this, s, Toast.LENGTH_LONG).show();
  }

  boolean granted() {
    return checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == 0;
  }

  protected void onCreate(Bundle b) {
    super.onCreate(b);
    LocalErrors.install(this);
    dp = getResources().getDisplayMetrics().density;
    db = Store.get(this);
    p = db.p;
    getWindow().getDecorView().setSystemUiVisibility(1792);
    root = new FrameLayout(this);
    setContentView(root);
    top = px(26);
    bottom = px(18);
    root.setOnApplyWindowInsetsListener(
        (v, i) -> {
          top = i.getSystemWindowInsetTop();
          bottom = i.getSystemWindowInsetBottom();
          insets();
          return i;
        });
    if (Build.VERSION.SDK_INT >= 33)
      getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::back);
    Updates.schedule(this);
    reconnect =
        new android.net.ConnectivityManager.NetworkCallback() {
          public void onAvailable(android.net.Network network) {
            handler.post(
                () -> {
                  if (foreground
                      && !busy
                      && page.equals("home")
                      && p.getInt("interval", 30) > 0
                      && (f == null || f.stale() || message.startsWith("更新失败"))) refresh(false);
                });
          }
        };
    getSystemService(android.net.ConnectivityManager.class)
        .registerDefaultNetworkCallback(reconnect);
    if (db.active().isEmpty()) {
      if (p.getBoolean("asked", false)) cities();
      else intro();
    } else {
      home();
      if (db.active().equals("gps")
          && granted()
          && (!db.city("gps").has("detail")
              || System.currentTimeMillis() - db.city("gps").optLong("stamp") > 1800000)) locate();
      else if (f == null || p.getInt("interval", 30) > 0) refresh(false);
    }
  }

  void insets() {
    if (bar == null) return;
    bar.setPadding(px(12), top + px(4), px(12), px(5));
    body.setPadding(px(16), top + px(71), px(16), bottom + px(28));
    if (cityDots != null && cityDots.getLayoutParams() instanceof FrameLayout.LayoutParams lp) {
      lp.bottomMargin = bottom + px(14);
      cityDots.setLayoutParams(lp);
    }
  }

  protected void onResume() {
    super.onResume();
    foreground = true;
    if (scene != null) {
      scene.updateLight();
      updatePanels(scroll.getScrollY());
    }
    if (page.equals("home") && !db.active().isEmpty() && !busy) {
      Forecast latest = db.cached(db.active());
      if (latest != null && (f == null || latest.raw.optLong("saved") > f.raw.optLong("saved"))) {
        int y = scroll.getScrollY();
        home();
        ScrollView target = scroll;
        target.post(() -> target.scrollTo(0, y));
      }
      if (p.getInt("interval", 30) > 0
          && (f == null
              || f.stale()
              || System.currentTimeMillis() - f.raw.optLong("saved")
                  >= p.getInt("interval", 30) * 60000L)) refresh(false);
    }
    motion();
    handler.postDelayed(tick, 60000);
  }

  final Runnable tick =
      new Runnable() {
        public void run() {
          if (foreground) {
            scene.updateLight();
            updatePanels(scroll.getScrollY());
            if (page.equals("home")
                && p.getInt("interval", 30) > 0
                && !busy
                && (f == null
                    || System.currentTimeMillis() - f.raw.optLong("saved")
                        >= p.getInt("interval", 30) * 60000L)) refresh(false);
            handler.postDelayed(this, 60000);
          }
        }
      };

  protected void onPause() {
    if (locating) stopLocation();
    foreground = false;
    motion();
    handler.removeCallbacks(tick);
    super.onPause();
  }

  protected void onDestroy() {
    if (reconnect != null)
      getSystemService(android.net.ConnectivityManager.class).unregisterNetworkCallback(reconnect);
    handler.removeCallbacksAndMessages(null);
    stopLocation();
    super.onDestroy();
  }

  void motion() {
    SensorManager sm = getSystemService(SensorManager.class);
    sm.unregisterListener(this);
    if (scene != null) {
      scene.setRunning(foreground);
      if (foreground && scene.quality < 3 && p.getBoolean("tilt", false)) {
        Sensor s = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
        if (s != null) sm.registerListener(this, s, SensorManager.SENSOR_DELAY_UI);
      }
    }
  }

  public void onAccuracyChanged(Sensor s, int i) {}

  public void onSensorChanged(SensorEvent e) {
    scene.tilt = .9f * scene.tilt + max(-1f, min(1f, e.values[1] * 5)) * dp;
  }

  public void onBackPressed() {
    back();
  }

  void back() {
    if (page.equals("home")
        || page.equals("intro")
        || page.equals("cities") && db.active().isEmpty()) finish();
    else if (page.equals("widgetDetail")) widgets();
    else if (page.equals("sub")) settings();
    else home();
  }

  String screenKey = "";

  boolean transitions() {
    return p.getInt("effects", 0) != 2 && android.animation.ValueAnimator.areAnimatorsEnabled();
  }

  // Interpolate entry over time as well as distance so a fast fling cannot skip it.
  final Map<View, Long> entering = new IdentityHashMap<>();
  final Runnable fadeFrame = () -> updatePanels(scroll.getScrollY());

  void updatePanels(int y) {
    int start = y + bar.getHeight(), end = y + scroll.getHeight() - bottom;
    boolean animate = transitions();
    boolean strong = p.getInt("effects", 0) == 0;
    long now = SystemClock.uptimeMillis();
    boolean pending = false;
    for (int i = 0; i < body.getChildCount(); i++) {
      View child = body.getChildAt(i);
      if (child instanceof Space) continue;
      int visible = Math.min(child.getBottom() - start, end - child.getTop());
      int distance =
          Math.max(
              1, Math.min(child.getHeight(), Math.min((end - start) / 3, px(strong ? 190 : 105))));
      float alpha = 1f, offset = 0;
      if (animate) {
        if (visible <= 0) {
          entering.put(child, 0L);
          alpha = 0;
        } else {
          alpha = .12f + .88f * Meteo.edgeAlpha(visible, distance);
          Long began = entering.get(child);
          if (began != null) {
            if (began == 0) {
              began = child.getBottom() - start < end - child.getTop() ? -now : now;
              entering.put(child, began);
            }
            int elapsed = (int) (now - Math.abs(began));
            float duration = strong ? 580f : 420f;
            float progress = Meteo.edgeAlpha(elapsed, strong ? 320 : 220);
            if (elapsed < duration) {
              offset =
                  (began < 0 ? -1 : 1)
                      * px(strong ? 26 : 12)
                      * Meteo.springOffset(elapsed / duration);
              alpha *= .18f + .82f * progress;
              pending = true;
            } else entering.remove(child);
          }
        }
      }
      if (child.getAlpha() != alpha) child.setAlpha(alpha);
      if (child.getTranslationY() != offset) child.setTranslationY(offset);
      if (visible > 0) {
        if (child instanceof Glass) {
          child.invalidate();
          animateGauges(child);
        } else if (child instanceof ViewGroup vg) {
          for (int k = 0; k < vg.getChildCount(); k++)
            if (vg.getChildAt(k) instanceof Glass g) {
              g.invalidate();
              animateGauges(g);
            }
        }
      }
    }
    scroll.removeCallbacks(fadeFrame);
    if (pending) scroll.postOnAnimation(fadeFrame);
  }

  void animateGauges(View v) {
    if (v instanceof Controls.Gauge g) {
      g.animateIn(transitions());
    } else if (v instanceof ViewGroup vg) {
      for (int i = 0; i < vg.getChildCount(); i++) animateGauges(vg.getChildAt(i));
    }
  }

  void morphDrawer(
      LinearLayout drawer, View chev, LinearLayout wrap, Drawable activeBg, boolean open) {
    wrap.setBackground(open ? activeBg : null);
    if (!transitions()) {
      drawer.setVisibility(open ? View.VISIBLE : View.GONE);
      drawer.getLayoutParams().height = open ? W : 0;
      drawer.setAlpha(open ? 1f : 0f);
      drawer.requestLayout();
      chev.setRotation(open ? 90f : 0f);
      return;
    }
    chev.animate()
        .rotation(open ? 90f : 0f)
        .setDuration(260)
        .setInterpolator(new android.view.animation.OvershootInterpolator(1.2f))
        .start();
    if (open) {
      drawer.setVisibility(View.VISIBLE);
      drawer.setAlpha(0f);
      int widthSpec =
          View.MeasureSpec.makeMeasureSpec(max(1, wrap.getWidth()), View.MeasureSpec.EXACTLY);
      int heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
      drawer.measure(widthSpec, heightSpec);
      int targetH = drawer.getMeasuredHeight();
      android.animation.ValueAnimator va = android.animation.ValueAnimator.ofInt(0, targetH);
      va.setDuration(300);
      va.setInterpolator(t -> 1f - Meteo.springOffset(t));
      va.addUpdateListener(
          a -> {
            drawer.getLayoutParams().height = (int) a.getAnimatedValue();
            drawer.setAlpha(min(1f, a.getAnimatedFraction() * 1.4f));
            drawer.requestLayout();
          });
      va.addListener(
          new android.animation.AnimatorListenerAdapter() {
            public void onAnimationEnd(android.animation.Animator animation) {
              drawer.getLayoutParams().height = W;
              drawer.setAlpha(1f);
              drawer.requestLayout();
            }
          });
      va.start();
    } else {
      int startH = drawer.getHeight();
      android.animation.ValueAnimator va = android.animation.ValueAnimator.ofInt(startH, 0);
      va.setDuration(220);
      va.setInterpolator(new android.view.animation.DecelerateInterpolator(2f));
      va.addUpdateListener(
          a -> {
            drawer.getLayoutParams().height = (int) a.getAnimatedValue();
            drawer.setAlpha(max(0f, 1f - a.getAnimatedFraction() * 1.3f));
            drawer.requestLayout();
          });
      va.addListener(
          new android.animation.AnimatorListenerAdapter() {
            public void onAnimationEnd(android.animation.Animator animation) {
              drawer.setVisibility(View.GONE);
              drawer.getLayoutParams().height = 0;
              drawer.requestLayout();
            }
          });
      va.start();
    }
  }

  double lastHeroTemp = Double.NaN;

  void base(String name, String title) {
    String next = name + "/" + (name.equals("home") ? db.active() : title);
    boolean switchPage = !next.equals(screenKey) && transitions();
    screenKey = next;
    entering.clear();
    if (scroll != null) scroll.removeCallbacks(fadeFrame);
    if (scroll != null) scroll.setOnScrollChangeListener(null);
    if (body != null) body.animate().cancel();
    page = name;
    status = null;
    heroView = null;
    barSummary = null;
    pullHint = null;
    cityDots = null;
    dotsShown = true;
    if (scene != null) scene.setRunning(false);
    root.removeAllViews();
    scene = new Scene(this, f);
    scene.showWalker = name.equals("home");
    root.addView(scene, M, M);
    motion();
    scroll = new ScrollView(this);
    scroll.setVerticalScrollBarEnabled(false);
    scroll.setVerticalFadingEdgeEnabled(transitions());
    scroll.setFadingEdgeLength(px(p.getInt("effects", 0) == 0 ? 56 : 30));
    body = new LinearLayout(this);
    body.setOrientation(1);
    scroll.addView(body, M, W);
    root.addView(scroll, M, M);
    bar = new LinearLayout(this);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    bar.setBaselineAligned(false);
    if (scene.showWalker
        && f != null
        && (scene.rain || scene.snowing)
        && !p.getBoolean("noWindow", false)) {
      scene.foregroundWeather = new WindowWeather(scene, f);
      root.addView(scene.foregroundWeather, M, M);
    }
    root.addView(bar, M, W);
    if (switchPage) {
      boolean strong = p.getInt("effects", 0) == 0;
      scroll.setAlpha(.08f);
      scroll.setTranslationY(px(strong ? 28 : 14));
      scroll.animate().alpha(1).setDuration(strong ? 320 : 220).start();
      android.animation.ObjectAnimator arrival =
          android.animation.ObjectAnimator.ofFloat(scroll, View.TRANSLATION_Y, 0f);
      arrival.setDuration(strong ? 590 : 430);
      arrival.setInterpolator(t -> 1 - Meteo.springOffset(t));
      arrival.start();
      bar.setAlpha(.25f);
      bar.animate().alpha(1).setDuration(260).start();
    }
    insets();
    boolean main = name.equals("home");
    if (name.equals("intro")) bar.setVisibility(View.GONE);
    else if (!main) {
      ImageButton backButton = new ImageButton(this);
      backButton.setImageResource(R.drawable.back);
      backButton.setScaleType(ImageView.ScaleType.CENTER);
      backButton.setPadding(0, 0, 0, 0);
      backButton.setBackground(null);
      backButton.setContentDescription("返回");
      backButton.setOnClickListener(v -> back());
      LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(px(48), px(48));
      params.setMarginStart(-px(8));
      bar.addView(backButton, params);
    } else {
      TextView menuBtn = action(bar, "☰", this::cities);
      menuBtn.setContentDescription("城市管理");
      menuBtn.setTextSize(20);
      menuBtn.setIncludeFontPadding(false);
      menuBtn.setGravity(Gravity.CENTER);
      menuBtn.setMinimumHeight(px(48));
    }
    headline = text(bar, title, 18, WHITE);
    headline.setIncludeFontPadding(false);
    headline.setGravity(Gravity.CENTER_VERTICAL);
    headline.setMinHeight(px(48));
    headline.setShadowLayer(3 * dp, 0, dp, 0x36083058);
    weight(headline);
    headline.setSingleLine();
    headline.setEllipsize(android.text.TextUtils.TruncateAt.END);
    if (main) {
      headline.setOnClickListener(v -> cities());
      barSummary = text(bar, f == null ? "" : temp(f.n("temperature_2m")) + " " + sky(f.code), 18, WHITE);
      barSummary.setIncludeFontPadding(false);
      barSummary.setGravity(Gravity.CENTER_VERTICAL);
      barSummary.setMinHeight(px(48));
      barSummary.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
      barSummary.setShadowLayer(3 * dp, 0, dp, 0x36083058);
      barSummary.setAlpha(0f);
      barSummary.setPadding(px(6), 0, px(8), 0);
      barSummary.setOnClickListener(v -> scroll.smoothScrollTo(0, 0));
      TextView refBtn = action(bar, "↻", () -> refresh(true));
      refBtn.setTextSize(21);
      refBtn.setIncludeFontPadding(false);
      refBtn.setGravity(Gravity.CENTER);
      refBtn.setMinimumHeight(px(48));
      TextView setBtn = action(bar, "设置", this::settings);
      setBtn.setTextSize(17);
      setBtn.setIncludeFontPadding(false);
      setBtn.setGravity(Gravity.CENTER);
      setBtn.setMinimumHeight(px(48));
      pullHint = new TextView(this);
      pullHint.setText("下拉刷新");
      pullHint.setTextSize(13);
      pullHint.setTextColor(WHITE);
      pullHint.setGravity(Gravity.CENTER);
      pullHint.setPadding(px(16), px(6), px(16), px(6));
      GradientDrawable pill = new GradientDrawable();
      pill.setColor(0x990c2c42);
      pill.setCornerRadius(px(16));
      pill.setStroke(max(1, px(1)), 0x80d8f5ff);
      pullHint.setBackground(pill);
      pullHint.setAlpha(0f);
      FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(W, W, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
      plp.topMargin = top + px(58);
      root.addView(pullHint, plp);
      JSONArray allCities = db.cities();
      if (allCities.length() > 0) {
        boolean[] gpsFlags = new boolean[allCities.length()];
        int activeIdx = 0;
        String activeId = db.active();
        for (int ci = 0; ci < allCities.length(); ci++) {
          String cid = allCities.optJSONObject(ci).optString("id");
          gpsFlags[ci] = cid.equals("gps");
          if (cid.equals(activeId)) activeIdx = ci;
        }
        cityDots =
            new Controls.CityDots(
                this,
                gpsFlags,
                activeIdx,
                idx -> {
                  JSONObject target = allCities.optJSONObject(idx);
                  if (target != null) choose(target);
                });
        FrameLayout.LayoutParams dlp =
            new FrameLayout.LayoutParams(W, W, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        dlp.bottomMargin = bottom + px(14);
        root.addView(cityDots, dlp);
      }
    }
    body.addOnLayoutChangeListener(
        (view, l, t, r, b, ol, ot, or, ob) -> {
          if (view == body) updatePanels(scroll.getScrollY());
        });
    scroll.setOnScrollChangeListener(
        (v, x, y, ox, oy) -> {
          scene.shift = max(0, min(px(44), y * .12f));
          scene.invalidate();
          updatePanels(y);
          float u = max(0, min(1, y / (150 * dp)));
          bar.setBackgroundColor((scene.palette.glass() & 0xffffff) | ((int) (230 * u) << 24));
          if (heroView != null) {
            float fade = max(0f, min(1f, 1f - u * 1.15f));
            heroView.setAlpha(fade);
            float sc = 1f - u * .1f;
            heroView.setScaleX(sc);
            heroView.setScaleY(sc);
            heroView.setTranslationY(-u * px(16));
          }
          if (barSummary != null) {
            float show = max(0f, min(1f, (u - .45f) / .55f));
            barSummary.setAlpha(show);
            barSummary.setTranslationY((1f - show) * px(6));
          }
          if (cityDots != null) {
            if (y > px(20) && dotsShown) {
              dotsShown = false;
              cityDots.setEnabled(false);
              cityDots.animate().alpha(0f).translationY(px(14)).setDuration(200).start();
            } else if (y <= px(16) && !dotsShown) {
              dotsShown = true;
              cityDots.setEnabled(true);
              cityDots.animate().alpha(1f).translationY(0f).setDuration(240).start();
            }
          }
        });
  }

  float sx, sy;
  boolean swipe;

  public boolean dispatchTouchEvent(MotionEvent e) {
    if (page.equals("home")) {
      if (e.getAction() == 0) {
        sx = e.getX();
        sy = e.getY();
        swipe = scroll.getScrollY() == 0 && sy < root.getHeight() * .56f;
      }
      float dx = e.getX() - sx, dy = e.getY() - sy;
      if (e.getAction() == 1
          && scene.walker != null
          && scroll.getScrollY() == 0
          && abs(dx) + abs(dy) < px(14)
          && sx > root.getWidth() * .65f
          && sy > root.getHeight() * .405f
          && sy < root.getHeight() * .578f) {
        Walker person = scene.walker;
        GlassPrompt prompt =
            new GlassPrompt()
                .setTitle(
                    "今日穿搭  ·  "
                        + (Double.isFinite(f.n("apparent_temperature")) ? "体感 " : "气温 ")
                        + temp(person.feels))
                .setMessage(
                    (p.getBoolean("autoOutfit", true) ? "" : "自动换装已关闭，人物保留上次穿搭。\n\n")
                        + person.outfit
                        + "。");
        prompt.setPositiveButton("知道了", null);
        prompt.show();
        return true;
      }
      if (swipe && e.getAction() == MotionEvent.ACTION_MOVE) {
        if (dy > px(12) && dy > abs(dx) * 1.2f) {
          float pull = min(px(68), (dy - px(12)) * .36f);
          body.setTranslationY(pull);
          if (pullHint != null) {
            pullHint.setAlpha(min(1f, pull / px(40)));
            pullHint.setTranslationY(pull * .45f);
            pullHint.setText(dy > px(90) ? "松手立即更新" : "下拉刷新");
          }
        } else if (abs(dx) > px(14) && abs(dx) > abs(dy) * 1.2f && db.cities().length() > 1) {
          if (heroView != null) heroView.setTranslationX(max(-px(52), min(px(52), dx * .28f)));
        }
      }
      if (swipe && (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL)) {
        if (body.getTranslationY() != 0) body.animate().translationY(0).setDuration(220).start();
        if (heroView != null && heroView.getTranslationX() != 0)
          heroView.animate().translationX(0).setDuration(220).start();
        if (pullHint != null && pullHint.getAlpha() > 0)
          pullHint.animate().alpha(0).translationY(0).setDuration(180).start();
        if (e.getAction() == MotionEvent.ACTION_UP) {
          if (abs(dx) > px(78) && abs(dx) > abs(dy) * 1.5) {
            JSONArray arr = db.cities();
            int n = arr.length();
            if (n > 1)
              for (int j = 0; j < n; j++)
                if (arr.optJSONObject(j).optString("id").equals(db.active())) {
                  choose(arr.optJSONObject((j + (dx < 0 ? 1 : n - 1)) % n));
                  return true;
                }
          }
          if (dy > px(90) && dy > abs(dx) * 1.6) {
            refresh(true);
            return true;
          }
        }
      }
    }
    return super.dispatchTouchEvent(e);
  }

  void intro() {
    base("intro", "");
    gap(body, 40);
    ImageView logo = new ImageView(this);
    logo.setImageResource(R.drawable.crystal);
    body.addView(logo, M, px(96));
    text(body, "乐游天气", 31, WHITE).setGravity(17);
    text(body, "L E Y O    W E A T H E R", 12, WHITE).setGravity(17);
    gap(body, 86);
    Glass g = panel("从你所在的地方开始");
    text(g, "仅在使用时获取位置，用于查询当地天气和地名。天气服务会收到约 0.001° 精度的坐标。你也可以手动选择城市。", 15, WHITE);
    action(g, "使用当前位置", this::locate).setTextColor(ACCENT);
    action(g, "搜索城市或输入坐标", this::cities);
  }

  void home() {
    if (db.active().isEmpty()) {
      cities();
      return;
    }
    f = db.cached(db.active());
    JSONObject city = db.city(db.active());
    String title = city.optString("title");
    if (db.active().equals("gps") && title.equals(city.optString("pair"))) title = "当前位置";
    base("home", Places.homeTitle(title));
    if (f == null) {
      gap(body, 112);
      Glass g = panel("乐游天气");
      status = text(g, message.isEmpty() ? "正在获取天气…" : message, 16, WHITE);
      action(g, "重新获取", () -> refresh(true));
      action(g, "管理城市", this::cities);
      action(g, "网络诊断", this::diagnose);
      return;
    }
    LinearLayout hero = new LinearLayout(this);
    heroView = hero;
    hero.setOrientation(1);
    hero.setPadding(px(10), 0, px(4), 0);
    body.addView(hero, M, W);
    hero.setMinimumHeight(
        max(
            px(286),
            (int) (getResources().getDisplayMetrics().heightPixels * .595f) - top - px(71)));
    TextView condView =
        text(hero, sky(f.code) + "   ·   体感 " + temp(f.n("apparent_temperature")), 18, WHITE);
    condView.setShadowLayer(4 * dp, 0, dp, 0x3808325a);
    double targetC = f.n("temperature_2m");
    TextView big = text(hero, temp(targetC), 106, WHITE);
    big.setTypeface(Typeface.create("sans-serif-thin", 0));
    big.setLetterSpacing(-.055f);
    big.setSingleLine();
    big.setAutoSizeTextTypeUniformWithConfiguration(52, 110, 2, 2);
    big.setHeight(px(134));
    big.setShadowLayer(6 * dp, 0, 2 * dp, 0x3408325a);
    if (transitions() && Double.isFinite(targetC)) {
      double fromC =
          Double.isFinite(lastHeroTemp) && Math.abs(lastHeroTemp - targetC) >= 0.8
              ? lastHeroTemp
              : targetC - 4.0;
      android.animation.ValueAnimator roll =
          android.animation.ValueAnimator.ofFloat((float) fromC, (float) targetC);
      roll.setDuration(460);
      roll.setInterpolator(new android.view.animation.DecelerateInterpolator(2.2f));
      roll.addUpdateListener(
          a -> {
            if (big.isAttachedToWindow()) big.setText(temp((float) a.getAnimatedValue()));
          });
      roll.start();
    }
    lastHeroTemp = targetC;
    TextView rangeView =
        text(
            hero,
            "最高 "
                + temp(f.day("temperature_2m_max", 0))
                + "     最低 "
                + temp(f.day("temperature_2m_min", 0)),
            17,
            WHITE);
    rangeView.setShadowLayer(4 * dp, 0, dp, 0x3808325a);
    status =
        text(
            hero,
            (f.stale() ? "已过期 · " : "")
                + f.time.toLocalDate().toString().substring(5)
                + "  "
                + clock(f.time.toLocalTime()),
            13,
            WHITE);
    status.setShadowLayer(3 * dp, 0, dp, 0x3808325a);
    if (!message.isEmpty()) text(hero, message, 13, WHITE);
    if (p.getBoolean("lunar", true))
      text(hero, lunar(), 14, WHITE).setShadowLayer(3 * dp, 0, dp, 0x3808325a);
    List<Alerts.Warning> warnings = Alerts.forCity(p, city, f.zone.getId());
    if (!warnings.isEmpty()) {
      Glass alertCard = panel("");
      LinearLayout hdr = row(alertCard);
      hdr.setPadding(0, 0, 0, px(8));
      Controls.WarnIcon warnIcon = new Controls.WarnIcon(this);
      LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(px(18), px(18));
      wlp.setMarginEnd(px(8));
      hdr.addView(warnIcon, wlp);
      text(hdr, "恶劣天气提醒", 14, SOFT);
      String scope = warnings.get(0).scope();
      if (!scope.isEmpty() && !scope.equals("中央气象台")) {
        TextView sc = text(hdr, "  ·  " + scope, 12, SOFT);
        sc.setAlpha(.78f);
      }

      int[] idx = {0};
      TextView bodyText = text(alertCard, "", 15, WHITE);
      bodyText.setLineSpacing(px(4), 1f);
      bodyText.setPadding(0, 0, 0, warnings.size() > 1 ? px(12) : px(2));

      LinearLayout dotsRow = null;
      View[] dotViews = new View[warnings.size()];
      if (warnings.size() > 1) {
        dotsRow = new LinearLayout(this);
        dotsRow.setOrientation(LinearLayout.HORIZONTAL);
        dotsRow.setGravity(Gravity.CENTER);
        alertCard.addView(dotsRow, M, W);
      }

      Runnable[] renderAlert = new Runnable[1];
      renderAlert[0] =
          () -> {
            Alerts.Warning w = warnings.get(idx[0]);
            String msg =
                w.title()
                    + (w.time().isEmpty() ? "" : "，发布于 " + w.time())
                    + "。来源：中央气象台";
            bodyText.setText(msg);
            for (int di = 0; di < dotViews.length; di++) {
              if (dotViews[di] != null && dotViews[di].getBackground() instanceof GradientDrawable gd)
                gd.setColor(di == idx[0] ? WHITE : 0x5cffffff);
            }
          };

      java.util.function.IntConsumer switchTo =
          next -> {
            int n = warnings.size();
            int target = ((next % n) + n) % n;
            if (target == idx[0]) return;
            int dir = next > idx[0] ? 1 : -1;
            idx[0] = target;
            if (transitions()) {
              bodyText.setAlpha(0f);
              bodyText.setTranslationX(dir * px(18));
              renderAlert[0].run();
              bodyText
                  .animate()
                  .alpha(1f)
                  .translationX(0f)
                  .setDuration(220)
                  .setInterpolator(new android.view.animation.DecelerateInterpolator(2f))
                  .start();
            } else {
              renderAlert[0].run();
            }
          };

      if (dotsRow != null) {
        for (int di = 0; di < warnings.size(); di++) {
          int target = di;
          View d = new View(this);
          GradientDrawable gd = new GradientDrawable();
          gd.setShape(GradientDrawable.OVAL);
          gd.setColor(di == 0 ? WHITE : 0x5cffffff);
          d.setBackground(gd);
          LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(px(7), px(7));
          dlp.setMarginStart(px(5));
          dlp.setMarginEnd(px(5));
          d.setOnClickListener(v -> switchTo.accept(target));
          dotsRow.addView(d, dlp);
          dotViews[di] = d;
        }
      }
      renderAlert[0].run();

      float[] ax = {0f};
      alertCard.setOnTouchListener(
          (v, e) -> {
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
              ax[0] = e.getX();
              return false;
            }
            if (act == MotionEvent.ACTION_MOVE && warnings.size() > 1) {
              if (abs(e.getX() - ax[0]) > px(12) && v.getParent() != null)
                v.getParent().requestDisallowInterceptTouchEvent(true);
            }
            if (act == MotionEvent.ACTION_UP && warnings.size() > 1) {
              float dx = e.getX() - ax[0];
              if (abs(dx) > px(36)) {
                switchTo.accept(idx[0] + (dx < 0 ? 1 : -1));
                return true;
              }
            }
            return false;
          });
      alertCard.setOnClickListener(v -> openPage(warnings.get(idx[0]).url()));
    }
    for (String k : order()) if (!p.getBoolean("hide" + k, false)) module(Integer.parseInt(k));
    TextView credit =
        text(body, "Open-Meteo  ·  Best Match    /    当地时间 " + f.zone + "  ›", 12, SOFT);
    credit.setMinHeight(px(40));
    credit.setOnClickListener(v -> sources(false));
  }

  static String lunar() {
    android.icu.util.ChineseCalendar cal = new android.icu.util.ChineseCalendar();
    return "农历 "
        + lunarDate(
            cal.get(android.icu.util.Calendar.MONTH) + 1,
            cal.get(android.icu.util.Calendar.DAY_OF_MONTH),
            cal.get(android.icu.util.Calendar.IS_LEAP_MONTH) == 1);
  }

  String[] order() {
    String raw = p.getString("order", "0,1,6,3,4,5");
    if (raw.equals("0,1,2,3,4,5,6") || raw.equals("0,1,3,4,5,6")) raw = "0,1,6,3,4,5";
    List<String> valid = new ArrayList<>();
    for (String k : raw.split(",")) if (!k.equals("2") && !k.isEmpty()) valid.add(k);
    return valid.toArray(new String[0]);
  }

  Glass bentoCard(LinearLayout row, String title, boolean first) {
    Glass card = new Glass(scene);
    card.setPadding(px(14), px(12), px(14), px(13));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, M, 1);
    if (!first) lp.setMarginStart(px(10));
    row.addView(card, lp);
    TextView t = text(card, title, 12, SOFT);
    t.setLetterSpacing(.06f);
    t.setPadding(0, 0, 0, px(4));
    return card;
  }

  LinearLayout bentoRow() {
    LinearLayout r = new LinearLayout(this);
    r.setOrientation(LinearLayout.HORIZONTAL);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(M, W);
    lp.bottomMargin = px(10);
    body.addView(r, lp);
    return r;
  }

  static String uvLevel(double u) {
    if (!Double.isFinite(u)) return "—";
    if (u < 3) return "低";
    if (u < 6) return "中等";
    if (u < 8) return "高";
    if (u < 11) return "很强";
    return "极强";
  }

  void module(int k) {
    if (k == 4) {
      int i = max(0, f.start - (f.time.getMinute() == 0 ? 0 : 1));
      double vis = f.hour("visibility", i);
      double uv = f.hour("uv_index", i);
      double hum = f.n("relative_humidity_2m");
      double pres = f.n("surface_pressure");
      double cloud = f.n("cloud_cover");
      double wdir = f.n("wind_direction_10m");

      LinearLayout r1 = bentoRow();
      Glass windCard = bentoCard(r1, "风向与风速", true);
      windCard.addView(new Controls.Gauge(this, 0, (float) wdir, ACCENT), M, px(76));
      text(windCard, dir(wdir) + "风  " + wind(f.n("wind_speed_10m")), 15, WHITE);
      text(windCard, "阵风 " + wind(f.n("wind_gusts_10m")), 12, SOFT);

      Glass uvCard = bentoCard(r1, "紫外线指数", false);
      text(uvCard, Double.isFinite(uv) ? String.format(Locale.US, "%.1f", uv) : "—", 28, WHITE);
      text(uvCard, uvLevel(uv), 14, ACCENT);
      uvCard.addView(new Controls.Gauge(this, 1, (float) uv, ACCENT), M, px(28));
      text(uvCard, uv >= 3 ? "户外注意防晒" : "无需特殊防护", 12, SOFT);

      LinearLayout r2 = bentoRow();
      Glass humCard = bentoCard(r2, "湿度与露点", true);
      text(humCard, num(hum) + "%", 28, WHITE);
      humCard.addView(
          new Controls.Gauge(this, 2, (float) (hum / 100.0), 0xff7bdfff), M, px(22));
      text(humCard, "露点 " + temp(f.hour("dew_point_2m", i)), 12, SOFT);

      Glass presCard = bentoCard(r2, "地面气压", false);
      presCard.addView(new Controls.Gauge(this, 3, (float) pres, ACCENT), M, px(66));
      text(presCard, num(pres) + " hPa", 17, WHITE);
      text(presCard, pres >= 1020 ? "偏高" : pres <= 1000 ? "偏低" : "正常区间", 12, SOFT);

      LinearLayout r3 = bentoRow();
      Glass visCard = bentoCard(r3, "能见度与云量", true);
      text(
          visCard,
          p.getBoolean("mile", false) ? num(vis / 1609.34) + " mi" : num(vis / 1000) + " km",
          24,
          WHITE);
      visCard.addView(
          new Controls.Gauge(this, 2, (float) (cloud / 100.0), 0xffc8e4ff), M, px(20));
      text(visCard, "云量 " + num(cloud) + "%", 12, SOFT);

      Glass precipCard = bentoCard(r3, "降水与积雪", false);
      text(precipCard, f.c.optString("precipitation", "0") + " mm", 24, WHITE);
      text(precipCard, "降雪 " + f.c.optString("snowfall", "0") + " cm", 12, SOFT);
      text(precipCard, "积雪深度 " + num(100 * f.hour("snow_depth", i)) + " cm", 12, SOFT);
      return;
    }
    Glass g =
        panel(
            modules[k]
                + (k == 0 ? "   /   48 小时" : k == 1 ? "   /   " + days() + " 天" : ""));
    if (k == 0) {
      // Sliding liquid-glass segmented control (Motion / AffectUI morphing pill)
      FrameLayout segWrap = new FrameLayout(this);
      GradientDrawable trackBg = new GradientDrawable();
      trackBg.setColor(0x28041628);
      trackBg.setCornerRadius(px(18));
      trackBg.setStroke(max(1, px(1)), 0x45d8f2ff);
      segWrap.setBackground(trackBg);
      segWrap.setPadding(px(4), px(4), px(4), px(4));
      g.addView(segWrap, M, px(44));

      View thumb = new View(this);
      GradientDrawable thumbBg = new GradientDrawable();
      thumbBg.setColor(0x587ad8ff);
      thumbBg.setCornerRadius(px(14));
      thumbBg.setStroke(max(1, px(1)), 0x88e8fbff);
      thumb.setBackground(thumbBg);
      segWrap.addView(thumb, new FrameLayout.LayoutParams(px(120), M));

      LinearLayout tabs = new LinearLayout(this);
      tabs.setOrientation(LinearLayout.HORIZONTAL);
      tabs.setGravity(Gravity.CENTER_VERTICAL);
      segWrap.addView(tabs, M, M);

      HorizontalScrollView hs = new HorizontalScrollView(this);
      hs.setHorizontalScrollBarEnabled(false);
      TextView[] buttons = new TextView[2];
      Runnable[] show = new Runnable[1];
      boolean[] firstShow = {true};
      show[0] =
          () -> {
            int mode = p.getInt("hourlyMode", 0);
            hs.removeAllViews();
            Plot plot = new Plot(this, mode);
            hs.addView(plot, px(66 * 48), px(166));
            if (!firstShow[0] && transitions()) {
              plot.setAlpha(0f);
              plot.setTranslationY(px(8));
              plot.animate()
                  .alpha(1f)
                  .translationY(0f)
                  .setDuration(260)
                  .setInterpolator(new android.view.animation.DecelerateInterpolator(2f))
                  .start();
            }
            firstShow[0] = false;
            buttons[0].setTextColor(mode == 0 ? WHITE : SOFT);
            buttons[1].setTextColor(mode == 1 ? WHITE : SOFT);
            int half = max(1, (segWrap.getWidth() - segWrap.getPaddingLeft() - segWrap.getPaddingRight()) / 2);
            if (segWrap.getWidth() > 0) {
              thumb.getLayoutParams().width = half;
              thumb.requestLayout();
              float tx = mode == 0 ? 0f : half;
              if (transitions()) {
                thumb
                    .animate()
                    .translationX(tx)
                    .setDuration(280)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(1.05f))
                    .start();
              } else {
                thumb.setTranslationX(tx);
              }
            }
          };
      segWrap.addOnLayoutChangeListener(
          (v, l, t, r, b, ol, ot, or, ob) -> {
            int w = r - l - v.getPaddingLeft() - v.getPaddingRight();
            if (w <= 0) return;
            int half = w / 2;
            if (thumb.getLayoutParams().width != half) {
              thumb.getLayoutParams().width = half;
              thumb.requestLayout();
              thumb.setTranslationX(p.getInt("hourlyMode", 0) == 0 ? 0f : half);
            }
          });
      String[] tabNames = {"温度曲线", "降水趋势"};
      for (int idx = 0; idx < 2; idx++) {
        int targetMode = idx;
        TextView btn = new TextView(this);
        btn.setText(tabNames[idx]);
        btn.setTextSize(14);
        btn.setGravity(Gravity.CENTER);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        Controls.pressSpring(btn);
        btn.setOnClickListener(
            v -> {
              if (p.getInt("hourlyMode", 0) == targetMode) return;
              p.edit().putInt("hourlyMode", targetMode).apply();
              show[0].run();
            });
        tabs.addView(btn, new LinearLayout.LayoutParams(0, M, 1));
        buttons[idx] = btn;
      }
      gap(g, 8);
      g.addView(hs, M, px(166));
      show[0].run();
      text(g, "轻触时段查看风速与降水详情", 12, SOFT);
    } else if (k == 1) {
      // Inline spring accordion with ambient weather tint glow
      LinearLayout[] activeDrawer = {null};
      View[] activeChevron = {null};
      LinearLayout[] activeRow = {null};
      for (int j = 0; j < days(); j++) {
        int i = j;
        LinearLayout itemWrap = new LinearLayout(this);
        itemWrap.setOrientation(LinearLayout.VERTICAL);
        itemWrap.setPadding(px(6), px(2), px(6), px(2));
        g.addView(itemWrap, M, W);

        LinearLayout l = row(itemWrap);
        l.setMinimumHeight(px(50));
        LocalDate date = LocalDate.parse(at(f.d, "time", i));
        String day = date.format(DateTimeFormatter.ofPattern("E", Locale.CHINA));
        String md = date.getMonthValue() + "/" + date.getDayOfMonth();
        LinearLayout dayCol = new LinearLayout(this);
        dayCol.setOrientation(LinearLayout.VERTICAL);
        dayCol.setGravity(Gravity.CENTER_VERTICAL);
        dayCol.setMinimumWidth(px(44));
        TextView dayLabel = text(dayCol, i == 0 ? "今天" : day, 14, WHITE);
        dayLabel.setIncludeFontPadding(false);
        TextView mdLabel = text(dayCol, md, 11, SOFT);
        mdLabel.setIncludeFontPadding(false);
        mdLabel.setAlpha(.85f);
        mdLabel.setPadding(0, px(2), 0, 0);
        l.addView(dayCol, px(44), W);
        l.addView(new Plot(this, 100 + i), px(37), px(34));
        text(l, num(f.day("precipitation_probability_max", i)) + "%", 12, ACCENT)
            .setMinWidth(px(43));
        TextView lo = text(l, temp(f.day("temperature_2m_min", i)), 15, SOFT);
        lo.setGravity(17);
        lo.setMinWidth(px(39));
        Plot line = new Plot(this, 10 + i);
        l.addView(line, new LinearLayout.LayoutParams(0, px(34), 1));
        TextView hi = text(l, temp(f.day("temperature_2m_max", i)), 15, WHITE);
        hi.setGravity(17);
        hi.setMinWidth(px(41));
        TextView chev = text(l, "›", 18, SOFT);
        chev.setPadding(px(4), 0, px(2), 0);

        LinearLayout drawer = new LinearLayout(this);
        drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setPadding(px(8), px(4), px(8), px(10));
        drawer.setVisibility(View.GONE);
        itemWrap.addView(drawer, M, 0);

        int dayCode = (int) f.day("weather_code", i);
        int baseGlass = scene.darkGlass() && scene.theme != 2 ? scene.palette.nightSky() : scene.palette.glass();
        int topTint = (Scene.blend(baseGlass, scene.palette.haze(), .22f) & 0x00ffffff) | 0x42000000;
        int botTint = (baseGlass & 0x00ffffff) | 0x26000000;
        int rimTint = (Scene.blend(scene.palette.haze(), WHITE, .55f) & 0x00ffffff) | 0x48000000;
        GradientDrawable expandedBg =
            new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[] {topTint, botTint});
        expandedBg.setCornerRadius(px(16));
        expandedBg.setStroke(max(1, px(1)), rimTint);

        Controls.pressSpring(l);
        l.setOnClickListener(
            v -> {
              boolean opening = drawer.getVisibility() != View.VISIBLE;
              if (activeDrawer[0] != null && activeDrawer[0] != drawer) {
                morphDrawer(activeDrawer[0], activeChevron[0], activeRow[0], null, false);
                activeDrawer[0] = null;
                activeChevron[0] = null;
                activeRow[0] = null;
              }
              if (opening && drawer.getChildCount() == 0) {
                text(
                    drawer,
                    sky(dayCode)
                        + "  ·  日出 "
                        + f.sun("sunrise", i)
                        + "  /  日落 "
                        + f.sun("sunset", i),
                    13,
                    ACCENT);
                metric(drawer, "最大风速", wind(f.day("wind_speed_10m_max", i)));
                String psum = at(f.d, "precipitation_sum", i);
                metric(drawer, "降水量", psum.equals("—") ? "—" : psum + " mm");
                double umax = f.day("uv_index_max", i);
                metric(
                    drawer,
                    "紫外线峰值",
                    Double.isFinite(umax) ? num(umax) + " (" + uvLevel(umax) + ")" : "—");
                TextView more = text(drawer, "查看完整分日详情  ›", 13, ACCENT);
                more.setPadding(0, px(6), 0, px(2));
                more.setOnClickListener(mv -> dayInfo(i));
              }
              morphDrawer(drawer, chev, itemWrap, expandedBg, opening);
              if (opening) {
                activeDrawer[0] = drawer;
                activeChevron[0] = chev;
                activeRow[0] = itemWrap;
              } else {
                activeDrawer[0] = null;
                activeChevron[0] = null;
                activeRow[0] = null;
              }
            });
      }
      action(
          g,
          days() == 7 ? "查看 15 天  ﹀" : "收起  ︿",
          () -> {
            p.edit().putBoolean("long", days() == 7).apply();
            int y = scroll.getScrollY();
            home();
            scroll.post(() -> scroll.scrollTo(0, y));
          });
    } else if (k == 3) {
      JSONObject air = f.raw.optJSONObject("air");
      if (air == null) {
        text(g, "暂未取得空气数据", 15, WHITE);
        return;
      }
      Air regional = new Air(f, db.city(db.active()));
      int index = regional.index;
      LinearLayout summary = row(g);
      text(summary, index < 0 ? "—" : String.valueOf(index), 34, WHITE);
      text(summary, "   " + regional.grade, 20, WHITE);
      if (index >= 0) {
        String tip =
            regional.poor()
                ? "空气质量偏弱，敏感人群建议减少长时间户外活动"
                : index <= (regional.standard == Air.Standard.EU ? 20 : 50)
                    ? "空气清新，适合户外活动"
                    : "空气质量尚可，可正常户外活动";
        text(g, tip, 13, ACCENT);
        g.addView(
            new Controls.Gauge(
                this,
                2,
                min(1f, index / (regional.standard == Air.Standard.EU ? 120f : 300f)),
                regional.poor() ? 0xffffb875 : 0xff87e3bc),
            M,
            px(18));
      }
      if (regional.levels == null) {
        text(g, "需刷新空气数据", 14, SOFT);
        return;
      }
      JSONObject levels = regional.levels;
      String stamp = air.optString("time").replace('T', ' ');
      if (stamp.length() > 11) stamp = stamp.substring(11);
      String basis = regional.label.isEmpty() ? "模型估算参考" : regional.label + " · 模型参考";
      text(g, basis + " · " + stamp + " 更新 · 单位 μg/m³", 12, SOFT);
      String[] names = {
        "PM2.5  细颗粒物", "PM10  可吸入颗粒物", "O₃  臭氧", "NO₂  二氧化氮", "SO₂  二氧化硫", "CO  一氧化碳"
      };
      int j = 0;
      for (String key :
          "pm2_5 pm10 ozone nitrogen_dioxide sulphur_dioxide carbon_monoxide".split(" "))
        metric(g, names[j++], levels.isNull(key) ? "—" : levels.optString(key));
    } else if (k == 5) {
      g.addView(new Plot(this, 2), M, px(84));
      metric(g, "日出 " + f.sun("sunrise", 0), "日落 " + f.sun("sunset", 0));
      double a = age(Instant.now());
      metric(g, "白昼", num(f.day("daylight_duration", 0) / 60) + " 分钟");
      metric(g, moon(a), "月龄 " + num(a) + " 天");
    } else {
      double t = f.n("apparent_temperature"), u = f.hour("uv_index", max(0, f.start - 1));
      boolean wet = f.day("precipitation_probability_max", 0) >= 40 || f.n("precipitation") > 0;
      text(g, "本地计算，仅供参考，非官方预警", 13, ACCENT);
      text(g, "穿衣建议  ·  " + scene.walker.outfit, 15, WHITE);
      metric(g, "雨具", wet ? "随身带伞" : "降水风险较低");
      metric(g, "洗车", wet || f.day("precipitation_probability_max", 1) > 45 ? "建议推迟" : "可安排");
      metric(
          g,
          "运动",
          wet || t < -10 || t > 32 || new Air(f, db.city(db.active())).poor() ? "优先室内" : "可适量户外活动");
      metric(g, "防晒", u >= 3 ? "注意遮阳" : "常规防护");
      metric(g, "晾晒", wet || f.n("relative_humidity_2m") > 80 ? "优先室内" : "可户外晾晒");
      metric(
          g,
          "出行",
          t < 2 && wet ? "留意道路结冰" : t > 32 ? "注意防暑补水" : t < 0 ? "低温注意保暖" : wet ? "路滑慢行" : "关注沿途天气");
    }
  }

  void metric(LinearLayout g, String a, String b) {
    LinearLayout l = row(g);
    weight(text(l, a, 15, SOFT));
    text(l, b, 15, WHITE);
  }

  // A single host for the app's choices, confirmations and custom details.
  final class GlassPrompt {
    final Dialog dialog = new Dialog(MainActivity.this);
    final Glass sheet = new Glass(scene);
    int selected = -1;
    String positive, negative;
    DialogInterface.OnClickListener accept, cancel;

    GlassPrompt() {
      dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
      Window window = dialog.getWindow();
      window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
      window.setDimAmount(.26f);
      window.setElevation(0);
      sheet.modal = true;
      sheet.setPadding(px(23), px(18), px(23), px(10));
      ScrollView holder = new ScrollView(MainActivity.this);
      holder.setVerticalScrollBarEnabled(false);
      holder.addView(sheet, M, W);
      dialog.setContentView(holder);
      dialog.setCanceledOnTouchOutside(true);
    }

    GlassPrompt setTitle(String label) {
      TextView title = text(sheet, label, 20, WHITE);
      title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
      title.setPadding(0, px(3), 0, px(13));
      dialog.setTitle(label);
      return this;
    }

    GlassPrompt selected(int value) {
      selected = value;
      return this;
    }

    GlassPrompt setMessage(String content) {
      TextView message = text(sheet, content, 16, SOFT);
      message.setLineSpacing(px(3), 1);
      gap(sheet, 12);
      return this;
    }

    GlassPrompt setPositiveButton(String label, DialogInterface.OnClickListener click) {
      positive = label;
      accept = click;
      return this;
    }

    GlassPrompt setNegativeButton(String label, DialogInterface.OnClickListener click) {
      negative = label;
      cancel = click;
      return this;
    }

    void line() {
      View separator = new View(MainActivity.this);
      separator.setBackgroundColor(0x38ffffff);
      sheet.addView(separator, M, 1);
    }

    void chooseItem(DialogInterface.OnClickListener click, int index) {
      dialog.dismiss();
      if (click != null) click.onClick(dialog, index);
    }

    GlassPrompt setItems(String[] options, DialogInterface.OnClickListener click) {
      for (int i = 0; i < options.length; i++) {
        int index = i;
        line();
        LinearLayout option = row(sheet);
        option.setMinimumHeight(px(51));
        TextView label = text(option, options[i], 16, i == selected ? ACCENT : WHITE);
        weight(label);
        if (i == selected) text(option, "✓", 19, ACCENT);
        option.setSelected(i == selected);
        option.setOnClickListener(v -> chooseItem(click, index));
      }
      negative = "取消";
      return this;
    }

    void show() {
      if (isFinishing() || isDestroyed() || !root.isAttachedToWindow()) return;
      if (positive != null || negative != null) {
        line();
        LinearLayout buttons = row(sheet);
        if (negative != null)
          weight(
              action(buttons, negative, () -> chooseItem(cancel, DialogInterface.BUTTON_NEGATIVE)));
        if (positive != null) {
          TextView button =
              action(buttons, positive, () -> chooseItem(accept, DialogInterface.BUTTON_POSITIVE));
          weight(button);
          button.setTextColor(negative == null ? ACCENT : 0xffffc8b4);
        }
      }
      try {
        dialog.show();
        if (transitions()) {
          sheet.setAlpha(.2f);
          sheet.setScaleX(.94f);
          sheet.setScaleY(.94f);
          sheet.animate().alpha(1).scaleX(1).scaleY(1).setDuration(300).start();
        }
        dialog.getWindow().setLayout(min(px(380), max(px(120), root.getWidth() - px(40))), W);
      } catch (WindowManager.BadTokenException closed) {
        // The activity was closed while processing the input event.
      }
    }
  }

  void hourInfo(int j) {
    int i = f.start + j;
    GlassPrompt prompt = new GlassPrompt();
    Glass sheet = prompt.sheet;
    LocalDateTime when = LocalDateTime.parse(at(f.h, "time", i));
    text(
        sheet,
        when.format(DateTimeFormatter.ofPattern("M月d日 E", Locale.CHINA))
            + "   "
            + clock(when.toLocalTime()),
        16,
        SOFT);
    text(
        sheet,
        sky((int) f.hour("weather_code", i)) + "   " + temp(f.hour("temperature_2m", i)),
        28,
        WHITE);
    gap(sheet, 9);
    metric(sheet, "风速", wind(f.hour("wind_speed_10m", i)));
    metric(sheet, "降水概率", num(f.hour("precipitation_probability", i)) + "%");
    metric(sheet, "降水量", at(f.h, "precipitation", i) + " mm");
    gap(sheet, 10);
    prompt.setPositiveButton("知道了", null).show();
  }

  void dayInfo(int i) {
    base("detail", at(f.d, "time", i));
    Glass g = panel("当地时间");
    text(
        g,
        sky((int) f.day("weather_code", i))
            + "   "
            + temp(f.day("temperature_2m_min", i))
            + " ~ "
            + temp(f.day("temperature_2m_max", i)),
        25,
        WHITE);
    metric(
        g,
        "主导风向 · 最大风速",
        dir(f.day("wind_direction_10m_dominant", i)) + "风 " + wind(f.day("wind_speed_10m_max", i)));
    metric(g, "日出 " + f.sun("sunrise", i), "日落 " + f.sun("sunset", i));
    g = panel("分时天气    /    降水概率");
    for (int j = 0; j < f.h.optJSONArray("time").length(); j++)
      if (at(f.h, "time", j).startsWith(at(f.d, "time", i)))
        metric(
            g,
            (f.hour("is_day", j) == 1 ? "昼 " : "夜 ") + at(f.h, "time", j).substring(11),
            sky((int) f.hour("weather_code", j))
                + "   "
                + temp(f.hour("temperature_2m", j))
                + "    "
                + num(f.hour("precipitation_probability", j))
                + "%");
  }

  void refresh(boolean force) {
    String id = db.active();
    if (id.isEmpty() || busy && force) return;
    int seq = ++token;
    busy = true;
    note("正在更新…");
    Store.pool.execute(
        () -> {
          String error = "";
          try {
            db.refresh(id, force);
            Widgets.all(this);
          } catch (Exception e) {
            error = "更新失败 · " + e.getMessage();
          }
          String msg = error;
          runOnUiThread(
              () -> {
                if (isDestroyed() || seq != token) return;
                busy = false;
                message = msg;
                if (page.equals("home") && db.active().equals(id)) {
                  int y = scroll.getScrollY();
                  home();
                  scroll.post(() -> scroll.scrollTo(0, y));
                } else if (page.equals("diag")) diagnose();
              });
        });
  }

  void choose(JSONObject o) {
    try {
      db.select(o);
      message = "";
      home();
      Store.pool.execute(() -> Widgets.all(getApplicationContext()));
      if (f == null || p.getInt("interval", 30) > 0) refresh(false);
    } catch (Exception ex) {
      toast(ex.toString());
    }
  }

  void cities() {
    p.edit().putBoolean("asked", true).apply();
    base("cities", "城市管理");
    Glass g = panel("自动定位");
    action(g, "获取当前位置", () -> locate(true));
    if (granted() && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != 0)
      action(
          g,
          "开启精确位置以获取街道",
          () ->
              startActivity(
                  new Intent(
                      android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                      android.net.Uri.parse("package:" + getPackageName()))));
    status = text(g, message, 14, ACCENT);
    status.setVisibility(message.isEmpty() ? 8 : 0);
    g = panel("城市、拼音或经纬度");
    EditText q = new EditText(this);
    q.setSingleLine();
    q.setHint("城市名或 纬度,经度");
    q.setTextSize(16);
    Controls.styleInput(q, dp);
    g.addView(q, M, W);
    gap(g, 6);
    Glass results = g;
    LinearLayout list = new LinearLayout(this);
    list.setOrientation(1);
    Runnable search =
        () -> {
          String s = q.getText().toString().trim();
          if (s.isEmpty()) return;
          list.removeAllViews();
          double[] pair = coords(s);
          if (pair != null) {
            try {
              choose(Store.place("", pair[0], pair[1], false));
            } catch (Exception ignored) {
            }
            return;
          }
          note("正在搜索…");
          Store.pool.execute(
              () -> {
                try {
                  JSONArray arr =
                      db.provider
                          .fetch("search", "language=zh&count=12&name=" + android.net.Uri.encode(s))
                          .optJSONArray("results");
                  runOnUiThread(
                      () -> {
                        if (!results.isAttachedToWindow()) return;
                        list.removeAllViews();
                        note(arr == null || arr.length() == 0 ? "没有匹配结果，请尝试拼音或坐标" : "选择地点即可保存");
                        if (arr != null)
                          for (int i = 0; i < arr.length(); i++) {
                            JSONObject r = arr.optJSONObject(i);
                            link(
                                list,
                                r.optString("name")
                                    + "  ·  "
                                    + r.optString("admin1")
                                    + " "
                                    + r.optString("country"),
                                () -> {
                                  try {
                                    choose(
                                        Store.place(
                                                r.getString("name"),
                                                r.getDouble("latitude"),
                                                r.getDouble("longitude"),
                                                false)
                                            .put("country", r.optString("country_code"))
                                            .put("province", r.optString("admin1")));
                                  } catch (Exception e) {
                                    toast(e.getMessage());
                                  }
                                });
                          }
                      });
                } catch (Exception e) {
                  runOnUiThread(
                      () -> {
                        if (results.isAttachedToWindow()) note("搜索失败 · " + e.getMessage());
                      });
                }
              });
        };
    action(g, "搜索", search);
    q.setOnEditorActionListener(
        (v, id, e) -> {
          search.run();
          return true;
        });
    g.addView(list, M, W);
    JSONArray arr = db.cities();
    if (arr.length() == 0) return;
    g = panel("我的收藏  ·  点击切换，长按城市名拖动排序");
    LinearLayout favorites = new LinearLayout(this);
    favorites.setOrientation(LinearLayout.VERTICAL);
    g.addView(favorites, M, W);
    enableSorting(
        favorites,
        (from, to) -> {
          List<JSONObject> saved = new ArrayList<>();
          for (int n = 0; n < arr.length(); n++) saved.add(arr.optJSONObject(n));
          saved.add(to, saved.remove(from.intValue()));
          p.edit().putString("cities", new JSONArray(saved).toString()).apply();
          int y = scroll.getScrollY();
          cities();
          ScrollView current = scroll;
          current.post(() -> current.scrollTo(0, y));
        });
    for (int i = 0; i < arr.length(); i++) {
      int j = i;
      JSONObject x = arr.optJSONObject(i);
      String id = x.optString("id");
      boolean active = id.equals(db.active());
      Forecast cf = db.cached(id);
      LinearLayout card = new LinearLayout(this);
      card.setOrientation(LinearLayout.VERTICAL);
      card.setPadding(px(16), px(14), px(12), px(14));
      boolean isRain = cf != null && (cf.code >= 51 || cf.n("precipitation") > 0);
      boolean isDay = cf != null && cf.n("is_day") == 1;
      int c1 =
          cf == null
              ? 0x3a153b59
              : isRain ? 0x621b3854 : isDay ? 0x5c277688 : 0x6c172140;
      int c2 =
          cf == null
              ? 0x260c2238
              : isRain ? 0x4e0c1a2e : isDay ? 0x48104252 : 0x580a0f20;
      GradientDrawable cardBg =
          new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {c1, c2});
      cardBg.setCornerRadius(px(22));
      cardBg.setStroke(max(1, px(active ? 2 : 1)), active ? 0xddaeecff : 0x48ffffff);
      card.setBackground(cardBg);
      card.setElevation(px(active ? 7 : 3));
      LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(M, W);
      clp.bottomMargin = px(11);
      favorites.addView(card, clp);
      if (transitions()) {
        card.setAlpha(0f);
        card.setTranslationY(px(24));
        card.setScaleX(.94f);
        card.setScaleY(.94f);
        card.animate()
            .alpha(1f)
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setStartDelay(min(320, i * 48L))
            .setDuration(420)
            .setInterpolator(t -> 1f - Meteo.springOffset(t))
            .start();
      }

      LinearLayout topRow = row(card);
      LinearLayout info = new LinearLayout(this);
      info.setOrientation(LinearLayout.VERTICAL);
      topRow.addView(info, new LinearLayout.LayoutParams(0, W, 1));
      TextView name = text(info, x.optString("title"), 17, active ? ACCENT : WHITE);
      name.setMaxLines(1);
      name.setEllipsize(android.text.TextUtils.TruncateAt.END);
      if (active) {
        GradientDrawable marker = new GradientDrawable();
        marker.setShape(GradientDrawable.OVAL);
        marker.setColor(ACCENT);
        marker.setSize(px(7), px(7));
        name.setCompoundDrawablesRelativeWithIntrinsicBounds(marker, null, null, null);
        name.setCompoundDrawablePadding(px(7));
      }
      String sub =
          cf != null
              ? sky(cf.code)
                  + "  ·  "
                  + temp(cf.day("temperature_2m_min", 0))
                  + " / "
                  + temp(cf.day("temperature_2m_max", 0))
              : "点击获取实时天气";
      text(info, sub, 13, SOFT);
      if (id.equals("gps"))
        text(
            info,
            x.optString("detail")
                + "  ·  "
                + new java.text.SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
                    .format(new Date(x.optLong("stamp"))),
            11,
            SOFT);

      if (cf != null) {
        TextView deg = text(topRow, temp(cf.n("temperature_2m")), 30, WHITE);
        deg.setTypeface(Typeface.create("sans-serif-thin", 0));
        deg.setPadding(px(8), 0, px(8), 0);
      }
      action(
          topRow,
          "移除",
          () ->
              new GlassPrompt()
                  .setTitle("移除城市")
                  .setMessage("移除 " + x.optString("title") + "？")
                  .setPositiveButton(
                      "移除",
                      (d, b) -> {
                        arr.remove(j);
                        p.edit().putString("cities", arr.toString()).apply();
                        if (id.equals(db.active()))
                          p.edit()
                              .putString(
                                  "active",
                                  arr.length() > 0 ? arr.optJSONObject(0).optString("id") : "")
                              .apply();
                        db.getWritableDatabase()
                            .delete("forecast", "id=?", new String[] {x.optString("pair")});
                        Widgets.all(this);
                        cities();
                      })
                  .setNegativeButton("取消", null)
                  .show());
      Controls.pressSpring(card);
      card.setOnClickListener(v -> choose(x));
      if (arr.length() > 1) dragHandle(card, card);
    }
  }

  void locate() {
    locate(false);
  }

  void locate(boolean fresh) {
    p.edit().putBoolean("asked", true).apply();
    if (!granted()) {
      requestPermissions(
          new String[] {
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION
          },
          1);
      return;
    }
    stopLocation();
    note("正在定位…");
    LocationManager lm = getSystemService(LocationManager.class);
    Location best = null;
    for (String k : new String[] {"network", "gps", "passive"})
      try {
        Location l = lm.getLastKnownLocation(k);
        if (l != null
            && l.getTime() > System.currentTimeMillis() - 180000
            && (best == null || best.getTime() < l.getTime())) best = l;
      } catch (Exception ignored) {
      }
    if (best != null && !fresh) {
      onLocationChanged(best);
      return;
    }
    for (String k : new String[] {"network", "gps"})
      try {
        if (lm.isProviderEnabled(k)) {
          lm.requestLocationUpdates(k, 0, 0, this);
          locating = true;
        }
      } catch (Exception ignored) {
      }
    if (!locating) failed("没有可用的位置服务，请开启定位或手动选择");
    else handler.postDelayed(timeout, 16000);
  }

  final Runnable timeout = () -> failed("定位超时，请重试或手动选择");

  void stopLocation() {
    handler.removeCallbacks(timeout);
    if (locating) getSystemService(LocationManager.class).removeUpdates(this);
    locating = false;
  }

  void failed(String why) {
    stopLocation();
    message = why;
    if (db.active().isEmpty()) cities();
    else {
      home();
      toast(why);
    }
  }

  public void onRequestPermissionsResult(int code, String[] keys, int[] res) {
    super.onRequestPermissionsResult(code, keys, res);
    if (code == 1) {
      if (granted()) locate();
      else failed("未授权定位，请手动选择城市");
    }
  }

  public void onStatusChanged(String provider, int status, Bundle b) {}

  public void onProviderEnabled(String provider) {}

  public void onProviderDisabled(String provider) {}

  public void onLocationChanged(Location l) {
    stopLocation();
    note("正在解析地名…");
    double lat = l.getLatitude(), lon = l.getLongitude();
    Store.pool.execute(
        () -> {
          Places.Label label =
              Places.resolve(
                  this, l, checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == 0);
          try {
            JSONObject city =
                Store.place(label.title().trim(), lat, lon, true)
                    .put("stamp", l.getTime())
                    .put("country", label.country())
                    .put("province", label.province())
                    .put("detail", label.detail())
                    .put("approx", label.approximate())
                    .put("accuracy", l.hasAccuracy() ? Math.round(l.getAccuracy()) : -1);
            runOnUiThread(
                () -> {
                  if (!isDestroyed()) choose(city);
                });
          } catch (Exception e) {
            runOnUiThread(() -> failed("定位结果无效"));
          }
        });
  }

  void toggle(LinearLayout g, String title, String key, Runnable next) {
    toggle(g, title, key, false, next);
  }

  void toggle(LinearLayout g, String title, String key, boolean fallback, Runnable next) {
    LinearLayout l = row(g);
    l.setMinimumHeight(px(48));
    TextView label = text(l, title, 16, WHITE);
    weight(label);
    Controls.GlassSwitch sw =
        new Controls.GlassSwitch(
            this,
            p.getBoolean(key, fallback),
            () -> {
              p.edit().putBoolean(key, !p.getBoolean(key, fallback)).apply();
              if (next != null) next.run();
            });
    l.addView(sw);
    l.setOnClickListener(v -> sw.performClick());
  }

  void pick(LinearLayout g, String title, String key, String[] options, int def, Runnable next) {
    link(
        g,
        title + "   ·   " + options[p.getInt(key, def)],
        () ->
            new GlassPrompt()
                .setTitle(title)
                .selected(p.getInt(key, def))
                .setItems(
                    options,
                    (d, i) -> {
                      p.edit().putInt(key, i).apply();
                      next.run();
                    })
                .show());
  }

  void slider(LinearLayout g, String title, String key, int def, int max, Runnable next) {
    LinearLayout header = row(g);
    weight(text(header, title, 15, WHITE));
    TextView val = text(header, String.valueOf(p.getInt(key, def)), 14, ACCENT);
    Controls.GlassSlider s =
        new Controls.GlassSlider(
            this,
            max,
            p.getInt(key, def),
            i -> {
              p.edit().putInt(key, i).apply();
              val.setText(String.valueOf(i));
              g.invalidate();
              if (next != null) next.run();
            });
    g.addView(s, M, px(44));
  }

  void settings() {
    base("settings", "设置");
    Glass g = panel("地点与数据");
    link(g, "城市与定位", this::cities);
    link(g, "天气数据源与网络诊断", this::diagnose);
    int interval = p.getInt("interval", 30);
    link(
        g,
        "刷新频率   ·   " + (interval == 0 ? "手动" : interval + " 分钟"),
        () ->
            new GlassPrompt()
                .setTitle("刷新频率")
                .selected(Arrays.asList(0, 15, 30, 60, 120).indexOf(interval))
                .setItems(
                    new String[] {"手动", "15 分钟", "30 分钟", "60 分钟", "120 分钟"},
                    (d, i) -> {
                      p.edit().putInt("interval", new int[] {0, 15, 30, 60, 120}[i]).apply();
                      Updates.schedule(this);
                      settings();
                    })
                .show());
    link(g, "天气提醒", this::alerts);
    g = panel("个性化");
    link(g, "主题、玻璃与动态场景", this::theme);
    link(g, "人物与穿搭", this::wardrobePage);
    link(g, "首页模块管理", this::modules);
    link(g, "小组件中心", this::widgets);
    g = panel("显示单位");
    toggle(g, "华氏度", "F", () -> Widgets.all(this));
    toggle(g, "12 小时制", "12", null);
    toggle(g, "风速使用米/秒", "ms", null);
    toggle(g, "距离使用英里", "mile", null);
    toggle(g, "显示农历（设备日期）", "lunar", true, null);
    g = panel("本机存储");
    link(
        g,
        "清空天气缓存",
        () ->
            new GlassPrompt()
                .setTitle("清空天气缓存")
                .setMessage("清除后需要联网刷新。")
                .setPositiveButton(
                    "清空",
                    (d, i) -> {
                      db.getWritableDatabase().delete("forecast", null, null);
                      f = null;
                      Widgets.all(this);
                      toast("已清空");
                    })
                .setNegativeButton("取消", null)
                .show());
    g = panel("应用信息");
    link(g, "关于乐游天气", this::about);
    link(g, "隐私说明", this::privacy);
    link(g, "数据来源与授权", () -> sources(true));
  }

  void wardrobePage() {
    base("sub", "人物与穿搭");
    Glass options = panel("");
    pick(options, "人物", "person", new String[] {"男生", "女生"}, 0, this::wardrobePage);
    toggle(
        options,
        "按气候自动换装",
        "autoOutfit",
        true,
        () -> {
          if (p.getBoolean("autoOutfit", true)) p.edit().remove("heldOutfit").apply();
          else
            p.edit()
                .putInt("heldOutfit", scene.walker == null ? 0 : scene.walker.style + 1)
                .apply();
          wardrobePage();
        });
  }

  void applyVisualPreset(int lens, int opacity, int blur, int quality, int effects, boolean noWin) {
    p.edit()
        .putInt("lens", lens)
        .putInt("opacity", opacity)
        .putInt("blur", blur)
        .putInt("quality", quality)
        .putInt("effects", effects)
        .putBoolean("noWindow", noWin)
        .apply();
    theme();
  }

  void theme() {
    base("sub", "视觉与动效");
    Glass preview = panel("实时预览");
    LinearLayout pr = row(preview);
    ImageView icon = new ImageView(this);
    icon.setImageResource(R.drawable.crystal);
    pr.addView(icon, px(44), px(44));
    LinearLayout pInfo = new LinearLayout(this);
    pInfo.setOrientation(LinearLayout.VERTICAL);
    pInfo.setPadding(px(12), 0, 0, 0);
    pr.addView(pInfo, new LinearLayout.LayoutParams(0, W, 1));
    text(pInfo, f != null ? sky(f.code) + "   " + temp(f.n("temperature_2m")) : "天池晴空   22°", 21, WHITE);
    text(pInfo, "拖动下方参数或切换预设可即时查看玻璃折射与质感", 12, SOFT);

    Glass presets = panel("一键风格预设");
    LinearLayout r1 = row(presets);
    weight(action(r1, "液态冰晶", () -> applyVisualPreset(75, 48, 12, 1, 0, false)));
    weight(action(r1, "极简通透", () -> applyVisualPreset(40, 28, 8, 1, 1, false)));
    LinearLayout r2 = row(presets);
    weight(action(r2, "柔和磨砂", () -> applyVisualPreset(20, 68, 24, 1, 1, false)));
    weight(action(r2, "流畅省电", () -> applyVisualPreset(0, 62, 0, 2, 2, true)));

    Glass g = panel("主题与动效");
    pick(
        g,
        "主题",
        "theme",
        new String[] {"自然原境", "极冰透明", "暗夜黑晶", "极光幻彩", "跟随系统"},
        0,
        () -> {
          Store.pool.execute(() -> Widgets.all(getApplicationContext()));
          theme();
        });
    if (p.getInt("theme", 0) == 4)
      text(g, scene.theme == 2 ? "当前随系统使用暗色外观" : "当前随系统使用浅色外观", 14, ACCENT);
    else pick(g, "玻璃明暗", "light", new String[] {"当地昼夜", "跟随系统", "深色", "浅色"}, 0, this::theme);
    text(g, "天空随城市当地时间和天气变化。", 13, SOFT);
    pick(g, "场景画质", "quality", new String[] {"高画质", "均衡", "省电", "静态"}, 1, this::theme);
    pick(g, "页面转场与滚动淡入", "effects", new String[] {"明显", "轻柔", "关闭"}, 0, this::theme);
    if (!android.animation.ValueAnimator.areAnimatorsEnabled())
      text(g, "系统已停用动画，请检查系统的移除动画或省电设置。", 13, SOFT);

    Glass adv = panel("");
    link(
        adv,
        advancedVisual ? "收起高级参数微调  ︿" : "展开高级参数微调  ﹀",
        () -> {
          advancedVisual = !advancedVisual;
          int y = scroll.getScrollY();
          theme();
          scroll.post(() -> scroll.scrollTo(0, y));
        });
    if (advancedVisual) {
      Runnable refreshPreview =
          () -> {
            preview.invalidate();
            updatePanels(scroll.getScrollY());
          };
      toggle(adv, "传感器视差", "tilt", this::motion);
      toggle(adv, "关闭贴屏雨雪", "noWindow", null);
      slider(adv, "液态玻璃 · 水滴折射", "lens", 75, 100, refreshPreview);
      if (scene.quality == 3) {
        text(adv, "静态画质已暂停天气动画，切换为非静态画质即可调节强度。", 13, SOFT);
      } else {
        slider(
            adv,
            "天气动画强度",
            "motion",
            70,
            100,
            () -> {
              scene.invalidate();
              refreshPreview.run();
            });
      }
      slider(adv, "玻璃不透明度", "opacity", 48, 100, refreshPreview);
      slider(adv, "模糊强度", "blur", 12, 35, refreshPreview);
    }
  }

  void dragHandle(View handle, View item) {
    handle.setOnLongClickListener(
        v ->
            v.startDragAndDrop(
                ClipData.newPlainText("排序", ""), new View.DragShadowBuilder(v), item, 0));
  }

  void enableSorting(LinearLayout g, java.util.function.BiConsumer<Integer, Integer> moved) {
    g.setOnDragListener(
        (panel, e) -> {
          if (!(e.getLocalState() instanceof View source) || source.getParent() != g) return false;
          int from = g.indexOfChild(source);
          int event = e.getAction();
          if (event == DragEvent.ACTION_DRAG_STARTED) return true;
          int target = 0;
          float nearest = Float.MAX_VALUE;
          for (int i = 0; i < g.getChildCount(); i++) {
            View item = g.getChildAt(i);
            item.setBackgroundColor(Color.TRANSPARENT);
            float distance = Math.abs(e.getY() - (item.getTop() + item.getBottom()) * .5f);
            if (distance < nearest) {
              nearest = distance;
              target = i;
            }
          }
          if (event == DragEvent.ACTION_DRAG_LOCATION) {
            g.getChildAt(target).setBackgroundColor(0x3087dfff);
            int[] pos = new int[2];
            g.getLocationOnScreen(pos);
            float screenY = pos[1] + e.getY();
            if (screenY < bar.getBottom() + px(48)) scroll.scrollBy(0, -px(8));
            if (screenY > root.getHeight() - bottom - px(48)) scroll.scrollBy(0, px(8));
          } else if (event == DragEvent.ACTION_DROP && from != target) {
            int to = target;
            g.post(
                () -> {
                  if (g.isAttachedToWindow()) moved.accept(from, to);
                });
          }
          return true;
        });
  }

  void modules() {
    base("sub", "首页模块");
    String[] order = order();
    Glass g = panel("关闭即隐藏，长按模块名拖动排序");
    LinearLayout list = new LinearLayout(this);
    list.setOrientation(LinearLayout.VERTICAL);
    g.addView(list, M, W);
    enableSorting(
        list,
        (from, to) -> {
          List<String> reordered = new ArrayList<>(Arrays.asList(order));
          reordered.add(to, reordered.remove(from.intValue()));
          p.edit().putString("order", String.join(",", reordered)).apply();
          modules();
        });
    for (int i = 0; i < order.length; i++) {
      String k = order[i];
      LinearLayout l = row(list);
      l.setMinimumHeight(px(48));
      TextView label = text(l, modules[Integer.parseInt(k)], 16, WHITE);
      weight(label);
      Controls.GlassSwitch sw =
          new Controls.GlassSwitch(
              this,
              !p.getBoolean("hide" + k, false),
              () -> p.edit().putBoolean("hide" + k, !p.getBoolean("hide" + k, false)).apply());
      l.addView(sw);
      l.setOnClickListener(v -> sw.performClick());
      dragHandle(l, l);
    }
  }

  void diagnose() {
    base("diag", "网络诊断");
    String report = LocalErrors.read(this);
    if (!report.isEmpty()) {
      Glass error = panel("上次异常 · 仅本机保存");
      text(error, report, 12, WHITE).setTextIsSelectable(true);
      action(
          error,
          "清除异常记录",
          () -> {
            deleteFile(LocalErrors.FILE);
            diagnose();
          });
    }
    Glass g = panel("Open-Meteo    /    最近请求");
    for (String key : new String[] {"forecast", "air-quality", "search"})
      text(g, key + "   " + p.getString(key, "暂无记录"), 14, WHITE);
    if (!db.active().isEmpty())
      action(
          g,
          "重新请求天气和空气质量",
          () -> {
            refresh(true);
            toast("正在请求");
          });
    g = panel("可选备用服务器");
    text(g, "直连重试失败后向该 HTTPS 地址发送查询坐标或搜索词。仅填写你信任且兼容 /v1 路径的服务器。留空关闭。", 14, SOFT);
    EditText u = new EditText(this);
    u.setSingleLine();
    u.setHint("https://");
    u.setText(p.getString("backup", ""));
    Controls.styleInput(u, dp);
    g.addView(u, M, W);
    gap(g, 6);
    action(
        g,
        "保存",
        () -> {
          String s = u.getText().toString().trim().replaceAll("/+$", "");
          if (!s.isEmpty() && (!s.matches("https://[a-zA-Z0-9.-]+(:[0-9]+)?(/[a-zA-Z0-9_/-]+)?"))) {
            toast("请检查 HTTPS 地址");
            return;
          }
          p.edit().putString("backup", s).apply();
          toast("已保存");
        });
  }

  void about() {
    base("sub", "关于乐游天气");
    ImageView logo = new ImageView(this);
    logo.setImageResource(R.drawable.crystal);
    body.addView(logo, M, px(88));
    text(body, "乐游天气", 28, WHITE).setGravity(Gravity.CENTER);
    text(body, "Leyo Weather   ·   v2.1.5", 15, WHITE).setGravity(Gravity.CENTER);
    gap(body, 24);
    Glass g = panel("开发者");
    text(g, "By:Dons", 22, WHITE);
    link(g, "主页   www.richldh.com", () -> openPage("https://www.richldh.com/"));
    text(g, "GitHub", 13, SOFT);
    link(g, "https://github.com/ldhtang-spec/", () -> openPage("https://github.com/ldhtang-spec/"));
    g = panel("版权声明");
    text(g, "© 2026 Dons 版权所有", 16, WHITE);
    text(g, "第三方天气与地理数据的权利归各自权利人所有，使用时须遵守相应许可。", 14, SOFT);
  }

  void openPage(String url) {
    try {
      startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
    } catch (ActivityNotFoundException e) {
      toast("未找到浏览器，请访问 " + url);
    }
  }

  void sources(boolean fromSettings) {
    base(fromSettings ? "sub" : "detail", "数据来源与授权");
    Glass g = panel("天气与地理数据");
    text(
        g,
        "天气来自 Open-Meteo Best Match，当前天气由数值预报模型计算，与气象站直接观测有区别。空气质量由哥白尼大气监测服务（CAMS ENSEMBLE）和"
            + " Open-Meteo 提供。中国大陆按 HJ 633—2026"
            + " 分级，以相邻整点模型浓度的均值估算小时参考指数，非监测站实测。适用欧洲地区使用欧洲指数，其余地区显示美国标准并标明备用情况。地名来自"
            + " GeoNames（离线中文地名节选，CC BY 4.0）和系统地理编码。数据按 CC BY 4.0 署名，已作翻译、单位转换和可视化。免费 API 仅供非商业使用。",
        15,
        WHITE);
    link(g, "Open-Meteo", () -> openPage("https://open-meteo.com/"));
    link(g, "CC BY 4.0", () -> openPage("https://creativecommons.org/licenses/by/4.0/"));
    link(g, "GeoNames", () -> openPage("https://www.geonames.org/"));
  }

  void privacy() {
    base("sub", "隐私说明");
    Glass g = panel("隐私");
    text(
        g,
        "不含广告、账户或营销追踪。地点与偏好保存在本机。系统地理编码用于解析位置，天气请求仅携带约 0.001°"
            + " 的坐标。后台使用已保存的地点，不申请后台定位。手动搜索会发送关键词。移除城市可删除其缓存。",
        15,
        WHITE);
  }

  int widgetScroll;

  void widgets() {
    boolean returning = page.equals("widgetDetail");
    base("sub", "小组件中心");
    for (int k = 0; k < Widgets.types.length; k++) {
      int j = k;
      int[] ids = Widgets.ids(this, j);
      int previewId = ids.length == 0 ? Widgets.defaults[j] : ids[0];
      Glass card = panel("");
      LinearLayout head = row(card);
      weight(text(head, Widgets.names[k] + (ids.length > 0 ? "  ·  已添加 " + ids.length : ""), 16, WHITE));
      text(head, "编辑 ›", 14, ACCENT);
      gap(card, 8);
      int w = k < 3 ? 260 : 132, h = k == 0 || k == 3 ? 68 : 124;
      FrameLayout box = new FrameLayout(this);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(w), px(h));
      lp.gravity = Gravity.CENTER_HORIZONTAL;
      card.addView(box, lp);
      box.addView(Widgets.views(this, j, previewId, w, h).apply(this, box));
      card.setOnClickListener(
          v -> {
            int[] current = Widgets.ids(this, j);
            if (current.length < 2) {
              custom(j, current.length == 0 ? Widgets.defaults[j] : current[0]);
              return;
            }
            java.util.Arrays.sort(current);
            String[] options = new String[current.length + 1];
            options[0] = "全部同款";
            for (int i = 0; i < current.length; i++) options[i + 1] = "桌面组件 " + (i + 1);
            new GlassPrompt()
                .setTitle(Widgets.names[j])
                .setItems(options, (d, i) -> custom(j, i == 0 ? Widgets.defaults[j] : current[i - 1]))
                .show();
          });
    }
    if (returning) {
      ScrollView target = scroll;
      target.post(() -> target.scrollTo(0, widgetScroll));
    }
  }

  void custom(int k, int id) {
    if (!page.equals("widgetDetail")) widgetScroll = scroll.getScrollY();
    base("widgetDetail", Widgets.names[k]);
    String key = "w" + id;
    int w = k < 3 ? 270 : 134, h = k == 0 || k == 3 ? 70 : 132;
    FrameLayout box = new FrameLayout(this);
    body.addView(
        box,
        new LinearLayout.LayoutParams(px(w), px(h)) {
          {
            gravity = Gravity.CENTER_HORIZONTAL;
          }
        });
    Runnable update =
        () -> {
          box.removeAllViews();
          box.addView(Widgets.views(this, k, id, w, h).apply(this, box));
        };
    update.run();
    gap(body, 12);
    Glass g = panel("");
    int mode = Widgets.themeMode(p, k, id);
    java.util.function.Function<String, Runnable> rebuild =
        field ->
            () -> {
              Widgets.changed(this, k, id, field);
              custom(k, id);
            };
    java.util.function.Function<String, Runnable> redraw =
        field ->
            () -> {
              Widgets.changed(this, k, id, field);
              update.run();
            };
    pick(
        g,
        "小组件主题",
        key + "thememode",
        new String[] {"跟随应用", "跟随系统", "自定义"},
        mode,
        rebuild.apply("thememode"));
    if (mode == WIDGET_SYSTEM)
      text(g, Build.VERSION.SDK_INT >= 31 ? "使用系统动态配色，随系统切换明暗。" : "当前系统使用浅色和深色备用配色。", 13, SOFT);
    if (mode == WIDGET_CUSTOM) {
      pick(
          g,
          "底色",
          key + "color",
          new String[] {"深海", "墨黑", "丁香", "松绿", "冰白"},
          Widgets.colorChoice(p, k, id, "color"),
          rebuild.apply("color"));
      pick(
          g,
          "文字",
          key + "ink",
          new String[] {"白", "蓝", "金", "黑"},
          Widgets.colorChoice(p, k, id, "ink"),
          rebuild.apply("ink"));
    }

    slider(
        g, "不透明度", key + "alpha", Widgets.style(p, k, id, "alpha", 65), 100, redraw.apply("alpha"));
    slider(
        g,
        "圆角",
        key + "radius",
        Widgets.style(p, k, id, "radius", 28),
        100,
        redraw.apply("radius"));
    slider(
        g, "高光", key + "shine", Widgets.style(p, k, id, "shine", 35), 100, redraw.apply("shine"));
    slider(g, "字体", key + "font", Widgets.style(p, k, id, "font", 10), 18, redraw.apply("font"));
    if (k == 1 || k == 2)
      toggle(g, "紧凑布局", key + "compact", Widgets.compact(p, k, id), redraw.apply("compact"));
    action(g, "恢复默认", rebuild.apply("reset"));
    action(g, "返回小组件中心", this::widgets);
  }

  void alerts() {
    base("sub", "天气提醒");
    Glass official = panel("官方气象预警");
    link(official, "中央气象台 · 全国预警信号", () -> openPage("https://www.nmc.cn/publish/alarm.html"));
    text(official, "在浏览器查看各地发布的预警。下方是本机预报提醒，不代表官方预警。", 14, SOFT);
    Glass g = panel("按系统调度检查，手动刷新模式下暂停");
    for (int i = 0; i < Updates.labels.length; i++)
      toggle(
          g,
          Updates.labels[i],
          "alert" + i,
          () -> {
            if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != 0)
              requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 2);
          });
    slider(g, "高温阈值（°C）", "threshold", 35, 55, null);
  }
}
