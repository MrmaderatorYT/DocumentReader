// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.data;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.os.Handler;
import android.util.Base64;
import android.util.Xml;
import android.view.PixelCopy;
import android.view.Window;
import androidx.annotation.RequiresApi;
import com.ccs.documentreader.domain.Document;
import com.ccs.documentreader.reader.*;
import java.io.*;
import java.util.Collections;
import java.util.Locale;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xmlpull.v1.XmlPullParser;

/** Cover pictures in the cache folder. They are made when a card first needs one, not on import. */
public final class CoverCache {
  private static final int WIDTH = 480, HEIGHT = 720;
  private static final int PICTURE_LIMIT = 32 * 1024 * 1024;

  public static File file(Context c, long id) {
    return new File(new File(c.getCacheDir(), "covers"), id + ".jpg");
  }

  /**
   * The stored cover, or a new one made from the document. Null means the document has no artwork;
   * an empty file remembers that. Throws when the document cannot be read right now.
   */
  public static Bitmap load(Context c, Document d) throws Exception {
    File file = file(c, d.id);
    if (file.exists())
      return file.length() == 0 ? null : BitmapFactory.decodeFile(file.getPath());
    Bitmap cover = make(c, Uri.parse(d.uri), d.format);
    save(file, cover);
    return cover;
  }

  private static void save(File file, Bitmap cover) throws IOException {
    File folder = file.getParentFile();
    if (!folder.isDirectory() && !folder.mkdirs() && !folder.isDirectory())
      throw new ReaderException("covers");
    File partial = File.createTempFile("new-", ".part", folder);
    try (OutputStream out = new BufferedOutputStream(new FileOutputStream(partial))) {
      if (cover != null) cover.compress(Bitmap.CompressFormat.JPEG, 86, out);
    }
    if (!partial.renameTo(file)) partial.delete();
  }

  private static Bitmap make(Context c, Uri uri, String format) throws Exception {
    switch (format) {
      case "pdf":
        try (PdfRendererImpl pdf = new PdfRendererImpl()) {
          pdf.open(c, uri);
          return pdf.render(0, WIDTH, HEIGHT);
        }
      case "fb2":
        try (InputStream in = new BufferedInputStream(c.getContentResolver().openInputStream(uri))) {
          return fb2(in);
        }
      case "epub":
      case "cbz":
      case "fb2.zip":
      case "docx":
      case "docs":
      case "dox":
      case "pptx":
      case "xlsx":
        try (ZipArchive archive = ZipArchive.open(c, uri)) {
          return fromArchive(archive, format);
        }
      default:
        return null;
    }
  }

  private static Bitmap fromArchive(ZipArchive archive, String format) throws Exception {
    if (format.equals("epub")) return decode(archive, epubCover(archive));
    if (format.equals("fb2.zip")) {
      for (String name : archive.names())
        if (name.toLowerCase(Locale.ROOT).endsWith(".fb2"))
          try (InputStream in = archive.open(name)) {
            return fb2(in);
          }
      return null;
    }
    java.util.List<String> pictures = new java.util.ArrayList<>();
    for (String name : archive.names())
      if (isPicture(name)
          && !name.startsWith("__MACOSX/")
          && (format.equals("cbz")
              || name.toLowerCase(Locale.ROOT).startsWith("docprops/thumbnail."))) pictures.add(name);
    if (pictures.isEmpty()) return null;
    Bitmap picture = decode(archive, Collections.min(pictures, new NaturalOrder()));
    // Office files made by scripts often carry the empty picture of their template.
    return picture == null || !format.equals("cbz") && isBlank(picture) ? null : picture;
  }

  private static boolean isBlank(Bitmap picture) {
    int width = picture.getWidth(), first = picture.getPixel(0, 0);
    int[] row = new int[width];
    for (int y = 0; y < picture.getHeight(); y++) {
      picture.getPixels(row, 0, width, 0, y, width, 1);
      for (int pixel : row) if (pixel != first) return false;
    }
    return true;
  }

  /** The declared cover wins, then a picture called "cover", then the first one of the book. */
  private static String epubCover(ZipArchive archive) throws Exception {
    NodeList roots =
        SafeFiles.xml(archive.read("META-INF/container.xml", PICTURE_LIMIT))
            .getElementsByTagNameNS("*", "rootfile");
    if (roots.getLength() == 0) return null;
    String opf = ((Element) roots.item(0)).getAttribute("full-path"), declared = "";
    org.w3c.dom.Document book = SafeFiles.xml(archive.read(opf, PICTURE_LIMIT));
    NodeList meta = book.getElementsByTagNameNS("*", "meta");
    for (int i = 0; i < meta.getLength(); i++) {
      Element e = (Element) meta.item(i);
      if ("cover".equals(e.getAttribute("name"))) declared = e.getAttribute("content");
    }
    String named = null, first = null;
    NodeList items = book.getElementsByTagNameNS("*", "item");
    for (int i = 0; i < items.getLength(); i++) {
      Element e = (Element) items.item(i);
      String href = e.getAttribute("href"), id = e.getAttribute("id");
      if (!isPicture(href)) continue;
      if (e.getAttribute("properties").contains("cover-image")
          || !declared.isEmpty() && declared.equals(id)) return SafeFiles.resolve(opf, href);
      if (named == null && (id + href).toLowerCase(Locale.ROOT).contains("cover")) named = href;
      if (first == null) first = href;
    }
    String href = named != null ? named : first;
    return href == null ? null : SafeFiles.resolve(opf, href);
  }

  private static Bitmap fb2(InputStream in) throws Exception {
    XmlPullParser xml = Xml.newPullParser();
    xml.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
    xml.setInput(in, null);
    boolean inside = false;
    String cover = null;
    for (int event = xml.next(); event != XmlPullParser.END_DOCUMENT; event = xml.next()) {
      String name = xml.getName();
      if (event == XmlPullParser.END_TAG && "description".equals(name) && cover == null)
        return null;
      if (event != XmlPullParser.START_TAG) continue;
      if ("coverpage".equals(name)) inside = true;
      else if (inside && cover == null && "image".equals(name)) {
        for (int i = 0; i < xml.getAttributeCount(); i++)
          if ("href".equals(xml.getAttributeName(i)))
            cover = xml.getAttributeValue(i).replaceFirst("^#", "");
      } else if ("binary".equals(name)
          && cover != null
          && cover.equals(xml.getAttributeValue(null, "id")))
        return decode(Base64.decode(xml.nextText(), Base64.DEFAULT));
    }
    return null;
  }

  private static boolean isPicture(String name) {
    return name.toLowerCase(Locale.ROOT).matches(".*\\.(png|jpe?g|webp|gif)");
  }

  private static Bitmap decode(ZipArchive archive, String name) throws IOException {
    return name == null ? null : decode(archive.read(name, PICTURE_LIMIT));
  }

  private static Bitmap decode(byte[] picture) {
    if (picture == null) return null;
    BitmapFactory.Options options = new BitmapFactory.Options();
    options.inJustDecodeBounds = true;
    BitmapFactory.decodeByteArray(picture, 0, picture.length, options);
    if (options.outWidth < 1 || options.outHeight < 1) return null;
    options.inSampleSize = 1;
    while (options.outWidth / options.inSampleSize >= WIDTH * 2
        && options.outHeight / options.inSampleSize >= HEIGHT * 2) options.inSampleSize *= 2;
    options.inJustDecodeBounds = false;
    Bitmap source = BitmapFactory.decodeByteArray(picture, 0, picture.length, options);
    if (source == null) return null;
    float scale =
        Math.min(1, Math.min(WIDTH / (float) source.getWidth(), HEIGHT / (float) source.getHeight()));
    Bitmap cover =
        Bitmap.createBitmap(
            Math.max(1, Math.round(source.getWidth() * scale)),
            Math.max(1, Math.round(source.getHeight() * scale)),
            Bitmap.Config.ARGB_8888);
    Canvas canvas = new Canvas(cover);
    canvas.drawColor(Color.WHITE);
    canvas.drawBitmap(
        source,
        null,
        new Rect(0, 0, cover.getWidth(), cover.getHeight()),
        new Paint(Paint.FILTER_BITMAP_FLAG));
    source.recycle();
    return cover;
  }

  /**
   * Office files rarely contain a picture of themselves, so this part of the window, where the first
   * page is seen, becomes their cover. The graphics chip makes the copy, a thread saves it.
   */
  @RequiresApi(26)
  public static void capture(Window window, Rect part, long id, Runnable saved) {
    Context c = window.getContext().getApplicationContext();
    File file = file(c, id);
    if (id <= 0 || file.length() > 0 || part.isEmpty()) return;
    Bitmap cover =
        Bitmap.createBitmap(WIDTH, WIDTH * part.height() / part.width(), Bitmap.Config.ARGB_8888);
    try {
      PixelCopy.request(
          window,
          part,
          cover,
          result -> {
            if (result != PixelCopy.SUCCESS) return;
            new Thread(
                    () -> {
                      try {
                        save(file, extend(cover));
                        saved.run();
                      } catch (IOException ignored) {
                        // The generated cover stays.
                      }
                    },
                    "cover")
                .start();
          },
          new Handler(c.getMainLooper()));
    } catch (IllegalArgumentException windowIsGone) {
      cover.recycle();
    }
  }

  /** Continues the empty end of a page seen on a wide screen down to the shape of a cover. */
  private static Bitmap extend(Bitmap page) {
    int height = WIDTH * 4 / 3;
    if (page.getHeight() >= height - 1) return page;
    Bitmap cover = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888);
    Canvas canvas = new Canvas(cover);
    // The colour of the margin at the left.
    canvas.drawColor(page.getPixel(WIDTH / 16, page.getHeight() - 1));
    canvas.drawBitmap(page, 0, 0, null);
    return cover;
  }
}
