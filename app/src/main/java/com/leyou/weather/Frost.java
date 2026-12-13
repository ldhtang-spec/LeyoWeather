package com.leyou.weather;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import java.io.*;

final class Frost {
  static File file(Context c, int id) {
    return new File(c.getFilesDir(), "frost" + id + ".png");
  }

  static void save(Context c, int id, Uri uri) throws IOException {
    BitmapFactory.Options o = new BitmapFactory.Options();
    o.inJustDecodeBounds = true;
    try (InputStream in = c.getContentResolver().openInputStream(uri)) {
      BitmapFactory.decodeStream(in, null, o);
    }
    if (o.outWidth < 1 || o.outHeight < 1) throw new IOException("图片无法解码");
    o.inJustDecodeBounds = false;
    o.inSampleSize = 1;
    while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 384) o.inSampleSize *= 2;
    try (InputStream in = c.getContentResolver().openInputStream(uri);
        FileOutputStream out = new FileOutputStream(file(c, id))) {
      Bitmap raw = BitmapFactory.decodeStream(in, null, o);
      if (raw == null) throw new IOException("图片无法解码");
      Bitmap thumb = Bitmap.createScaledBitmap(raw, 32, 18, true);
      thumb.compress(Bitmap.CompressFormat.PNG, 100, out);
    }
  }

  static void draw(Context ctx, int id, Canvas c, float w, float h, float radius, float opacity) {
    File file = file(ctx, id);
    if (!file.exists() || opacity == 0) return;
    Bitmap b = BitmapFactory.decodeFile(file.getPath());
    if (b == null) return;
    Paint paint = new Paint(3);
    BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    Matrix m = new Matrix();
    m.setScale(w / b.getWidth(), h / b.getHeight());
    s.setLocalMatrix(m);
    paint.setShader(s);
    paint.setAlpha((int) (opacity * 255));
    c.drawRoundRect(1, 1, w - 1, h - 1, radius, radius, paint);
  }
}
