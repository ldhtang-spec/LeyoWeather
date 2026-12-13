package com.leyou.weather;

import static com.leyou.weather.Meteo.*;

import android.app.*;
import android.app.job.*;
import android.content.*;
import java.time.*;
import java.util.*;

public class Updates extends JobService {
  static final String[] labels = {
    "早间天气  07–09 时",
    "晚间天气  18–20 时",
    "明日天气  20–22 时",
    "未来三小时降水",
    "未来三小时降雪",
    "明日降温 ≥ 6°C",
    "大风 ≥ 39 km/h",
    "自定义高温"
  };

  static void schedule(Context c) {
    int min = Store.get(c).p.getInt("interval", 30);
    JobScheduler js = c.getSystemService(JobScheduler.class);
    if (min == 0) {
      js.cancel(73);
      return;
    }
    if (js.getPendingJob(73) == null || js.getPendingJob(73).getIntervalMillis() != min * 60000L)
      js.schedule(
          new JobInfo.Builder(73, new ComponentName(c, Updates.class))
              .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
              .setPeriodic(min * 60000L)
              .setPersisted(true)
              .build());
  }

  public boolean onStartJob(JobParameters params) {
    Store.pool.execute(
        () -> {
          Store s = Store.get(this);
          Set<String> ids = new LinkedHashSet<>();
          ids.add(s.active());
          for (int k = 0; k < 7; k++)
            for (int id : Widgets.ids(this, k)) ids.add(Widgets.city(s, id));
          boolean failed = false;
          for (String id : ids)
            if (!id.isEmpty())
              try {
                Forecast f = s.refresh(id, false);
                if (id.equals(s.active())) notifyWeather(s.p, f);
              } catch (Exception e) {
                failed = true;
              }
          Widgets.all(this);
          jobFinished(params, false);
        });
    return true;
  }

  public boolean onStopJob(JobParameters params) {
    return true;
  }

  void notifyWeather(SharedPreferences p, Forecast f) {
    int h = LocalDateTime.now(f.zone).getHour();
    boolean wet = false, ice = false;
    for (int i = f.start; i < f.start + 3; i++) {
      wet |= f.hour("precipitation_probability", i) >= 60;
      ice |= snow((int) f.hour("weather_code", i));
    }
    boolean[] checks = {
      h >= 7 && h < 9,
      h >= 18 && h < 20,
      h >= 20 && h < 22,
      wet,
      ice,
      f.day("temperature_2m_max", 0) - f.day("temperature_2m_max", 1) >= 6,
      f.n("wind_speed_10m") >= 39,
      f.n("temperature_2m") >= p.getInt("threshold", 35)
    };
    for (int i = 0; i < checks.length; i++)
      if (checks[i]
          && p.getBoolean("alert" + i, false)
          && !p.getString("sent" + i, "").equals(f.time.toLocalDate().toString())) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("weather", "天气提醒", 3));
        int j = i == 2 || i == 5 ? 1 : 0;
        boolean ft = p.getBoolean("F", false);
        String info =
            sky((int) f.day("weather_code", j))
                + "  "
                + temp(f.day("temperature_2m_min", j), ft)
                + " ~ "
                + temp(f.day("temperature_2m_max", j), ft)
                + "  ·  模型预报";
        nm.notify(
            i,
            new Notification.Builder(this, "weather")
                .setSmallIcon(R.drawable.mono)
                .setContentTitle(labels[i])
                .setContentText(info)
                .setAutoCancel(true)
                .setContentIntent(
                    PendingIntent.getActivity(
                        this,
                        0,
                        new Intent(this, MainActivity.class),
                        PendingIntent.FLAG_IMMUTABLE))
                .build());
        p.edit().putString("sent" + i, f.time.toLocalDate().toString()).apply();
      }
  }
}
