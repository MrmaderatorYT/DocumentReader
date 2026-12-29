// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import java.io.IOException;
import java.util.*;

public final class ComicRendererImpl implements DocumentRenderer, PageSource {
  /** Older graphics chips cannot draw larger pictures. */
  private static final int MAX_SIDE = 4096;

  private ZipArchive archive;
  private List<String> images = Collections.emptyList();
  private int page;

  /** The picture that is being zoomed stays open: its pieces are requested one after another. */
  private BitmapRegionDecoder decoder;

  private int decoded = -1;

  @Override
  public void open(Context c, Uri uri) throws Exception {
    archive = ZipArchive.open(c, uri);
    List<String> found = new ArrayList<>();
    for (String name : archive.names())
      if (!name.startsWith("__MACOSX/")
          && name.toLowerCase(Locale.ROOT).matches(".*\\.(png|jpe?g|webp|gif)")) found.add(name);
    Collections.sort(found, new NaturalOrder());
    if (found.isEmpty()) throw new ReaderException("The archive has no pictures.");
    images = found;
  }

  @Override
  public int pageCount() {
    return images.size();
  }

  @Override
  public void prepare(int number) {
    page = number;
  }

  @Override
  public PageSource pages() {
    return this;
  }

  @Override
  public View createView(Context c, ReaderStyle style) {
    return new PagesView(c, this, page, style);
  }

  @Override
  public Bitmap render(int number, int width, int height) throws IOException {
    byte[] data = archive.read(images.get(number), SafeFiles.MAX);
    BitmapFactory.Options o = new BitmapFactory.Options();
    o.inJustDecodeBounds = true;
    BitmapFactory.decodeByteArray(data, 0, data.length, o);
    o.inSampleSize = 1;
    while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > MAX_SIDE
        || o.outWidth / (o.inSampleSize * 2) >= width
            && o.outHeight / (o.inSampleSize * 2) >= height) o.inSampleSize *= 2;
    o.inJustDecodeBounds = false;
    // Kept in graphics memory only, so pages do not fill the app's own heap.
    if (Build.VERSION.SDK_INT >= 26) o.inPreferredConfig = Bitmap.Config.HARDWARE;
    Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, o);
    if (bitmap == null) throw new ReaderException("Could not read the picture.");
    return bitmap;
  }

  @Override
  @SuppressWarnings("deprecation")
  public synchronized Bitmap renderPart(int number, RectF part, int width, int height)
      throws IOException {
    if (decoded != number) {
      release();
      byte[] data = archive.read(images.get(number), SafeFiles.MAX);
      decoder = BitmapRegionDecoder.newInstance(data, 0, data.length, false);
      decoded = number;
    }
    if (decoder == null) return null;
    int w = decoder.getWidth(), h = decoder.getHeight();
    Rect rect =
        new Rect(
            (int) (part.left * w),
            (int) (part.top * h),
            (int) Math.ceil(part.right * w),
            (int) Math.ceil(part.bottom * h));
    if (rect.isEmpty()) return null;
    BitmapFactory.Options o = new BitmapFactory.Options();
    o.inSampleSize = 1;
    while (rect.width() / (o.inSampleSize * 2) >= width) o.inSampleSize *= 2;
    return decoder.decodeRegion(rect, o);
  }

  @Override
  public Bitmap thumbnail(int number) {
    try {
      return render(number, 200, 280);
    } catch (IOException damaged) {
      return null;
    }
  }

  private void release() {
    if (decoder != null) decoder.recycle();
    decoder = null;
    decoded = -1;
  }

  @Override
  public synchronized void close() {
    release();
    if (archive != null) archive.close();
  }
}
