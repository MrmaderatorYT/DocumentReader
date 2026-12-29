// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.view.View;
import java.io.*;

/** The platform PDF engine draws one page at a time, so every use of it is synchronized. */
public final class PdfRendererImpl implements DocumentRenderer, PageSource {
  private static final int THUMBNAIL = 320;
  private static final long MAX_PIXELS = 12_000_000;

  private ParcelFileDescriptor file;
  private PdfRenderer pdf;
  private int count, page;

  @Override
  public synchronized void open(Context c, Uri uri) throws Exception {
    ParcelFileDescriptor opened = SafeFiles.seekable(c, uri);
    try {
      pdf = new PdfRenderer(opened);
      count = pdf.getPageCount();
      file = opened;
    } catch (SecurityException e) {
      opened.close();
      throw new ReaderException(
          "This PDF is protected with a password or DRM. Ask its owner to unlock it.", e);
    } catch (IOException | RuntimeException e) {
      opened.close();
      throw e;
    }
  }

  @Override
  public int pageCount() {
    return count;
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
  public synchronized Bitmap render(int number, int width, int height) {
    if (pdf == null) return null;
    try (PdfRenderer.Page p = pdf.openPage(number)) {
      double scale = Math.min(width / (double) p.getWidth(), height / (double) p.getHeight());
      double pixels = scale * p.getWidth() * scale * p.getHeight();
      if (pixels > MAX_PIXELS) scale *= Math.sqrt(MAX_PIXELS / pixels);
      return draw(
          p,
          null,
          Math.max(1, (int) Math.round(p.getWidth() * scale)),
          Math.max(1, (int) Math.round(p.getHeight() * scale)));
    }
  }

  @Override
  public synchronized Bitmap renderPart(int number, RectF part, int width, int height) {
    if (pdf == null) return null;
    try (PdfRenderer.Page p = pdf.openPage(number)) {
      Matrix transform = new Matrix();
      transform.setRectToRect(
          new RectF(
              part.left * p.getWidth(),
              part.top * p.getHeight(),
              part.right * p.getWidth(),
              part.bottom * p.getHeight()),
          new RectF(0, 0, width, height),
          Matrix.ScaleToFit.FILL);
      return draw(p, transform, width, height);
    }
  }

  @Override
  public Bitmap thumbnail(int number) {
    return render(number, THUMBNAIL, THUMBNAIL);
  }

  private static Bitmap draw(PdfRenderer.Page p, Matrix transform, int width, int height) {
    Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
    bitmap.eraseColor(Color.WHITE);
    p.render(bitmap, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
    bitmap.setHasAlpha(false);
    return bitmap;
  }

  @Override
  public synchronized void close() {
    if (pdf != null) pdf.close();
    pdf = null;
    if (file != null)
      try {
        file.close();
      } catch (IOException ignored) {
        // The engine has already closed it.
      }
    file = null;
  }
}
