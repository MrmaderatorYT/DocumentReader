// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.view.View;
import java.io.*;
import java.util.*;

public final class ComicRendererImpl implements DocumentRenderer {
  private Map<String, byte[]> entries;
  private List<String> images;
  private Bitmap bitmap;

  public void open(Context c, Uri uri) throws Exception {
    entries = SafeFiles.zip(c, uri);
    images = new ArrayList<>();
    for (String name : entries.keySet())
      if (name.toLowerCase(Locale.ROOT).matches(".*\\.(png|jpe?g|webp|gif)")) images.add(name);
    Collections.sort(images, (a, b) -> natural(a).compareTo(natural(b)));
    if (images.isEmpty()) throw new IOException("Архів не містить зображень.");
  }

  private String natural(String s) {
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("[0-9]+").matcher(s);
    StringBuffer b = new StringBuffer();
    while (m.find()) {
      String digits = m.group();
      m.appendReplacement(
          b,
          java.util.regex.Matcher.quoteReplacement(
              String.format(Locale.ROOT, "%20s", digits).replace(' ', '0')));
    }
    m.appendTail(b);
    return b.toString();
  }

  public int pageCount() {
    return images.size();
  }

  public void prepare(int n) throws IOException {
    byte[] data = entries.get(images.get(n));
    BitmapFactory.Options o = new BitmapFactory.Options();
    o.inJustDecodeBounds = true;
    BitmapFactory.decodeByteArray(data, 0, data.length, o);
    o.inSampleSize = 1;
    while (o.outWidth / o.inSampleSize > 2048 || o.outHeight / o.inSampleSize > 2048)
      o.inSampleSize *= 2;
    o.inJustDecodeBounds = false;
    bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, o);
    if (bitmap == null) throw new IOException("Не вдалося декодувати зображення.");
  }

  public View createView(Context c, ReaderStyle s) {
    ZoomImageView v = new ZoomImageView(c);
    v.setBackgroundColor(Color.parseColor(s.background()));
    v.setImageBitmap(bitmap);
    return v;
  }

  public void close() {
    if (entries != null) entries.clear();
    bitmap = null;
  }
}
