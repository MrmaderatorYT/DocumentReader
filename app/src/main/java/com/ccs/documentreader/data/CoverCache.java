// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.data;

import android.content.Context;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import com.ccs.documentreader.reader.SafeFiles;
import java.io.*;
import java.util.*;
import org.w3c.dom.*;

public final class CoverCache {
  public static File file(Context c, long id) {
    return new File(c.getCacheDir(), "cover-" + id + ".png");
  }

  public static void capture(android.view.View view, long id) {
    if (id <= 0
        || file(view.getContext(), id).exists()
        || view.getWidth() < 1
        || view.getHeight() < 1) return;
    Bitmap bitmap =
        Bitmap.createBitmap(
            240, Math.max(1, 240 * view.getHeight() / view.getWidth()), Bitmap.Config.ARGB_8888);
    try {
      Canvas canvas = new Canvas(bitmap);
      canvas.scale(240f / view.getWidth(), 240f / view.getWidth());
      view.draw(canvas);
      try (OutputStream out = new FileOutputStream(file(view.getContext(), id))) {
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
      }
    } catch (IOException ignored) {
    } finally {
      bitmap.recycle();
    }
  }

  public static void generate(Context c, String uri, String format, long id) {
    Bitmap cover = null;
    try {
      if (format.equals("pdf")) {
        try (ParcelFileDescriptor fd =
                c.getContentResolver().openFileDescriptor(Uri.parse(uri), "r");
            PdfRenderer pdf = new PdfRenderer(fd);
            PdfRenderer.Page p = pdf.openPage(0)) {
          float ratio = 240f / Math.max(p.getWidth(), p.getHeight());
          cover =
              Bitmap.createBitmap(
                  Math.max(1, (int) (p.getWidth() * ratio)),
                  Math.max(1, (int) (p.getHeight() * ratio)),
                  Bitmap.Config.ARGB_8888);
          cover.eraseColor(Color.WHITE);
          p.render(cover, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
        }
      } else if (format.equals("epub")
          || format.equals("cbz")
          || format.matches("docx|pptx|xlsx|docs|dox")) {
        Map<String, byte[]> zip = SafeFiles.zip(c, Uri.parse(uri));
        String coverPath = null;
        boolean office = format.matches("docx|pptx|xlsx|docs|dox");
        if (office)
          for (String candidate : zip.keySet())
            if (candidate.toLowerCase(Locale.ROOT).matches("docprops/thumbnail\\.(png|jpe?g)")) {
              coverPath = candidate;
              break;
            }
        if (format.equals("epub")) {
          org.w3c.dom.Document container = SafeFiles.xml(zip.get("META-INF/container.xml"));
          NodeList roots = container.getElementsByTagNameNS("*", "rootfile");
          if (roots.getLength() > 0) {
            String opf = ((Element) roots.item(0)).getAttribute("full-path");
            org.w3c.dom.Document doc = SafeFiles.xml(zip.get(opf));
            String coverId = "";
            NodeList meta = doc.getElementsByTagNameNS("*", "meta");
            for (int i = 0; i < meta.getLength(); i++) {
              Element e = (Element) meta.item(i);
              if ("cover".equals(e.getAttribute("name"))) coverId = e.getAttribute("content");
            }
            NodeList items = doc.getElementsByTagNameNS("*", "item");
            for (int i = 0; i < items.getLength(); i++) {
              Element e = (Element) items.item(i);
              if (e.getAttribute("properties").contains("cover-image")
                  || !coverId.isEmpty() && coverId.equals(e.getAttribute("id"))) {
                coverPath = SafeFiles.resolve(opf, e.getAttribute("href"));
                break;
              }
            }
          }
        }
        if (coverPath == null && !office) {
          List<String> names = new ArrayList<>(zip.keySet());
          Collections.sort(names);
          for (String name : names)
            if (name.toLowerCase(Locale.ROOT).matches(".*\\.(png|jpe?g|webp)")) {
              coverPath = name;
              break;
            }
        }
        byte[] b = zip.get(coverPath);
        if (b != null) {
          BitmapFactory.Options o = new BitmapFactory.Options();
          o.inJustDecodeBounds = true;
          BitmapFactory.decodeByteArray(b, 0, b.length, o);
          o.inSampleSize = 1;
          while (o.outWidth / o.inSampleSize > 400 || o.outHeight / o.inSampleSize > 400)
            o.inSampleSize *= 2;
          o.inJustDecodeBounds = false;
          cover = BitmapFactory.decodeByteArray(b, 0, b.length, o);
        }
      }
      if (cover != null)
        try (OutputStream out = new FileOutputStream(file(c, id))) {
          cover.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    } catch (Exception ignored) {
      /* Cover failure must not prevent importing a valid document. */
    } finally {
      if (cover != null) cover.recycle();
    }
  }
}
