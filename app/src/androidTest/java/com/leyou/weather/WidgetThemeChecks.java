package com.leyou.weather;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.FrameLayout;
import android.widget.RemoteViews;

/**
 * Exercise the same RemoteViews builders used by AppWidgetManager, without touching user settings.
 */
public final class WidgetThemeChecks extends Instrumentation {
  @Override
  public void onCreate(Bundle arguments) {
    super.onCreate(arguments);
    start();
  }

  @Override
  public void onStart() {
    Bundle result = new Bundle();
    try {
      runOnMainSync(this::checkLayouts);
      result.putString(
          "stream", "OK (1 test) - five widget types, inherited theme, override, reset");
      finish(Activity.RESULT_OK, result);
    } catch (Throwable error) {
      result.putString("stream", "FAILED " + error);
      finish(Activity.RESULT_CANCELED, result);
    }
  }

  private void checkLayouts() {
    Context context = getTargetContext();
    Store old = Store.instance;
    SharedPreferences test = context.getSharedPreferences("widget_theme_checks", 0);
    Store isolated =
        new Store(
            new ContextWrapper(context) {
              @Override
              public SharedPreferences getSharedPreferences(String name, int mode) {
                return test;
              }
            }) {
          @Override
          Forecast cached(String id) {
            return null;
          }
        };
    try {
      Store.instance = isolated;
      for (int k = 0; k < Widgets.types.length; k++) {
        int id = 900001 + k;
        String key = "w" + id + "thememode";
        test.edit()
            .clear()
            .putInt("theme", 0)
            .putInt("w" + Widgets.defaults[k] + "thememode", Meteo.WIDGET_SYSTEM)
            .apply();
        check(context, k, id, R.layout.widget_dynamic);
        test.edit().putInt(key, Meteo.WIDGET_APP).apply();
        check(context, k, id, R.layout.widget);
        test.edit().remove(key).apply();
        check(context, k, id, R.layout.widget_dynamic);
        String local = "w" + id, shared = "w" + Widgets.defaults[k];
        test.edit()
            .putInt(shared + "alpha", 42)
            .putBoolean(shared + "compact", true)
            .putInt(local + "alpha", 90)
            .putInt(local + "edge", 5)
            .putInt(local + "0edge", 3)
            .apply();
        if (Widgets.style(test, k, id, "alpha", 65) != 90) throw new AssertionError("local alpha");
        SharedPreferences.Editor edit = test.edit();
        Widgets.clearOverride(test, edit, id, "alpha");
        edit.apply();
        if (Widgets.style(test, k, id, "alpha", 65) != 42
            || !Widgets.compact(test, k, id)
            || Widgets.style(test, k, id, "edge", 1) != 5)
          throw new AssertionError("style inheritance");
        check(context, k, id, R.layout.widget_dynamic);
        edit = test.edit();
        Widgets.clearOverride(test, edit, id, "reset");
        edit.apply();
        if (test.contains(local + "edge") || !test.contains(local + "0edge"))
          throw new AssertionError("reset scope");
      }
    } finally {
      Store.instance = old;
      isolated.close();
      test.edit().clear().commit();
    }
  }

  private static void check(Context c, int k, int id, int layout) {
    RemoteViews views = Widgets.views(c, k, id, 250, 80);
    if (views.getLayoutId() != layout) throw new AssertionError("Incorrect widget layout: " + k);
    views.apply(c, new FrameLayout(c));
  }
}
