package com.leyou.weather;

import android.content.Context;
import android.os.Build;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Only the latest unhandled Java failure. No messages, arguments, network data or coordinates. */
final class LocalErrors {
  static final String FILE = "last-error.txt";
  private static boolean installed;

  static synchronized void install(Context owner) {
    if (installed) return;
    Context app = owner.getApplicationContext();
    Thread.UncaughtExceptionHandler platform = Thread.getDefaultUncaughtExceptionHandler();
    if (platform == null) return;
    installed = true;
    Thread.setDefaultUncaughtExceptionHandler(
        (thread, failure) -> {
          try (PrintWriter out = new PrintWriter(app.openFileOutput(FILE, Context.MODE_PRIVATE))) {
            out.println(
                "Leyo 2.1.2 · Android "
                    + Build.VERSION.RELEASE
                    + " / API "
                    + Build.VERSION.SDK_INT);
            Throwable t = failure;
            for (int n = 0; t != null && n < 4; n++, t = t.getCause()) {
              out.println(t.getClass().getName());
              int count = 0;
              for (StackTraceElement frame : t.getStackTrace()) {
                if (count++ < 5 || frame.getClassName().startsWith("com.leyou.weather."))
                  out.println(frame);
                if (count >= 30) break;
              }
            }
          } catch (IOException | RuntimeException ignored) {
          } finally {
            platform.uncaughtException(thread, failure);
          }
        });
  }

  static String read(Context c) {
    try (InputStream in = c.openFileInput(FILE)) {
      byte[] data = new byte[8192];
      int count = in.read(data);
      return count > 0 ? new String(data, 0, count, StandardCharsets.UTF_8) : "";
    } catch (IOException ignored) {
      return "";
    }
  }
}
