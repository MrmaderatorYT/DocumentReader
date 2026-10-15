// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.view.View;
import java.io.*;

public final class PdfRendererImpl implements DocumentRenderer {
  private ParcelFileDescriptor fd;
  private PdfRenderer pdf;
  private Bitmap bitmap;
  private File cache;

  public void open(Context c, Uri uri) throws Exception {
    try {
      fd = c.getContentResolver().openFileDescriptor(uri, "r");
      if (fd == null) throw new IOException("Немає доступу до PDF.");
      try {
        pdf = new PdfRenderer(fd);
      } catch (IllegalArgumentException e) {
        fd.close();
        fd = null;
        cache = File.createTempFile("pdf-", ".pdf", c.getCacheDir());
        try (InputStream in = c.getContentResolver().openInputStream(uri);
            OutputStream out = new FileOutputStream(cache)) {
          byte[] b = new byte[8192];
          int n;
          long total = 0;
          while ((n = in.read(b)) != -1) {
            total += n;
            if (total > 256L * 1024 * 1024) throw new IOException("PDF перевищує 256 МБ.");
            out.write(b, 0, n);
          }
        }
        fd = ParcelFileDescriptor.open(cache, ParcelFileDescriptor.MODE_READ_ONLY);
        pdf = new PdfRenderer(fd);
      }
    } catch (SecurityException e) {
      close();
      throw new IOException(
          "PDF захищено паролем або DRM, або доступ відкликано. Розблокуйте документ у його"
              + " власника.",
          e);
    }
  }

  public int pageCount() {
    return pdf.getPageCount();
  }

  public void prepare(int number) {
    try (PdfRenderer.Page p = pdf.openPage(number)) {
      float factor = Math.min(2f, 2048f / Math.max(p.getWidth(), p.getHeight()));
      bitmap =
          Bitmap.createBitmap(
              Math.max(1, (int) (p.getWidth() * factor)),
              Math.max(1, (int) (p.getHeight() * factor)),
              Bitmap.Config.ARGB_8888);
      bitmap.eraseColor(Color.WHITE);
      p.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
    }
  }

  public Bitmap thumbnail(int number) {
    if (pdf == null) return null;
    try (PdfRenderer.Page p = pdf.openPage(number)) {
      float scale = 240f / Math.max(p.getWidth(), p.getHeight());
      Bitmap image =
          Bitmap.createBitmap(
              Math.max(1, Math.round(p.getWidth() * scale)),
              Math.max(1, Math.round(p.getHeight() * scale)),
              Bitmap.Config.ARGB_8888);
      image.eraseColor(Color.WHITE);
      p.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
      return image;
    }
  }

  public View createView(Context c, ReaderStyle style) {
    ZoomImageView v = new ZoomImageView(c);
    v.setBackgroundColor(Color.parseColor(style.background()));
    v.setImageBitmap(bitmap);
    return v;
  }

  public void close() {
    if (pdf != null) {
      pdf.close();
      pdf = null;
    }
    if (fd != null)
      try {
        fd.close();
      } catch (IOException ignored) {
      }
    fd = null;
    if (cache != null) cache.delete();
    bitmap = null;
  }
}
