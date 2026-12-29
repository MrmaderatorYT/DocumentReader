// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;

public final class SafeFiles {
  public static final int MAX = 64 * 1024 * 1024;
  private static final int COPY_LIMIT = 256 * 1024 * 1024;

  public static byte[] read(InputStream in, int limit) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(8192, in.available()));
    byte[] b = new byte[16 * 1024];
    int n;
    while ((n = in.read(b)) != -1) {
      if (out.size() > limit - n)
        throw new ReaderException(
            "The file is too large for this view (limit " + (limit >> 20) + " MB).");
      out.write(b, 0, n);
    }
    return out.toByteArray();
  }

  public static String text(Context c, Uri u) throws IOException {
    try (InputStream in = c.getContentResolver().openInputStream(u)) {
      if (in == null) throw new FileNotFoundException(u.toString());
      return decode(read(in, 8 * 1024 * 1024));
    }
  }

  /** Text files rarely say how they are encoded: UTF is recognised, the rest is Windows-1251. */
  static String decode(byte[] b) {
    if (b.length > 1 && (b[0] & 255) == 255 && (b[1] & 255) == 254)
      return new String(b, 2, b.length - 2, StandardCharsets.UTF_16LE);
    if (b.length > 1 && (b[0] & 255) == 254 && (b[1] & 255) == 255)
      return new String(b, 2, b.length - 2, StandardCharsets.UTF_16BE);
    String text = new String(b, StandardCharsets.UTF_8);
    int broken = 0, letters = 0;
    for (int i = 0; i < text.length(); i++) {
      char ch = text.charAt(i);
      if (ch == '\uFFFD') broken++;
      else if (ch > 127) letters++;
    }
    // A few damaged characters do not turn a UTF-8 file into something else.
    if (broken > letters / 20) return new String(b, Charset.forName("windows-1251"));
    return text.startsWith("\uFEFF") ? text.substring(1) : text;
  }

  /**
   * A descriptor that can be read from any position. Cloud storage may offer only a stream, so such
   * a document is copied first; the copy has no name and disappears with the descriptor.
   */
  static ParcelFileDescriptor seekable(Context c, Uri uri) throws IOException {
    ParcelFileDescriptor file = c.getContentResolver().openFileDescriptor(uri, "r");
    if (file == null) throw new FileNotFoundException(uri.toString());
    try {
      Os.lseek(file.getFileDescriptor(), 0, OsConstants.SEEK_CUR);
      return file;
    } catch (ErrnoException stream) {
      file.close();
    }
    File copy = File.createTempFile("document-", ".copy", c.getCacheDir());
    try (InputStream in = c.getContentResolver().openInputStream(uri);
        OutputStream out = new FileOutputStream(copy)) {
      if (in == null) throw new FileNotFoundException(uri.toString());
      byte[] b = new byte[64 * 1024];
      long total = 0;
      for (int n = in.read(b); n != -1; n = in.read(b)) {
        total += n;
        if (total > COPY_LIMIT) throw new ReaderException("The file is over 256 MB.");
        out.write(b, 0, n);
      }
      return ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY);
    } finally {
      copy.delete();
    }
  }

  /** Removes temporary files of documents that were open when the app was stopped. */
  public static void deleteLeftovers(Context c, long before) {
    File[] files = c.getCacheDir().listFiles();
    if (files == null) return;
    for (File file : files)
      if (file.isFile()
          && file.lastModified() < before
          && file.getName().matches("(pdf|office|document|cover)-.*")) file.delete();
  }

  static String checkedPath(String entry) throws IOException {
    String name = entry.replace('\\', '/');
    if (name.startsWith("/") || Arrays.asList(name.split("/")).contains(".."))
      throw new ReaderException("Unsafe path in the archive.");
    return name;
  }

  public static Map<String, byte[]> zip(Context c, Uri u) throws IOException {
    Map<String, byte[]> entries = new LinkedHashMap<>();
    int total = 0;
    try (InputStream input = c.getContentResolver().openInputStream(u);
        ZipInputStream zip = new ZipInputStream(new BufferedInputStream(input))) {
      ZipEntry e;
      while ((e = next(zip)) != null) {
        if (e.isDirectory()) continue;
        if (entries.size() >= 4000) throw new ReaderException("The archive has too many entries.");
        String name = checkedPath(e.getName());
        byte[] data = read(zip, MAX - total);
        total += data.length;
        entries.put(name, data);
      }
    }
    return entries;
  }

  /** Android 14+ refuses unsafe names on its own, with a message in English. */
  private static ZipEntry next(ZipInputStream zip) throws IOException {
    try {
      return zip.getNextEntry();
    } catch (ZipException e) {
      throw e.getMessage() != null && e.getMessage().contains("path")
          ? new ReaderException("Unsafe path in the archive.", e)
          : new ReaderException("The archive is damaged.", e);
    }
  }

  public static org.w3c.dom.Document xml(byte[] bytes) throws Exception {
    if (bytes == null) throw new ReaderException("A part of the document is missing.");
    if (declares(bytes, "DOCTYPE") || declares(bytes, "ENTITY"))
      throw new ReaderException("External XML entities are not supported.");
    DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
    f.setNamespaceAware(true);
    // Android's platform DOM parser does not implement these SAX feature flags.
    // Rejecting all DTD/entity declarations above is the mandatory protection;
    // entity resolution is additionally blocked below on every platform.
    for (String feature :
        new String[] {
          "http://xml.org/sax/features/external-general-entities",
          "http://xml.org/sax/features/external-parameter-entities"
        }) {
      try {
        f.setFeature(feature, false);
      } catch (ParserConfigurationException unsupportedOnAndroid) {
      }
    }
    f.setExpandEntityReferences(false);
    DocumentBuilder b = f.newDocumentBuilder();
    b.setEntityResolver((p, s) -> new org.xml.sax.InputSource(new StringReader("")));
    return b.parse(new ByteArrayInputStream(bytes));
  }

  /**
   * Looks for a "&lt;!WORD" declaration in any letter case, also between the zero bytes of UTF-16.
   * It works on the bytes because a book with pictures would not fit in memory three more times.
   */
  private static boolean declares(byte[] bytes, String word) {
    String wanted = "<!" + word;
    int matched = 0;
    for (byte b : bytes) {
      if (b == 0) continue;
      int ch = b >= 'a' && b <= 'z' ? b - 32 : b;
      if (ch == wanted.charAt(matched)) {
        if (++matched == wanted.length()) return true;
      } else matched = ch == '<' ? 1 : 0;
    }
    return false;
  }

  public static String escape(String s) {
    StringBuilder out = new StringBuilder(s.length() + s.length() / 16 + 16);
    for (int i = 0; i < s.length(); i++) {
      char ch = s.charAt(i);
      if (ch == '&') out.append("&amp;");
      else if (ch == '<') out.append("&lt;");
      else if (ch == '>') out.append("&gt;");
      else if (ch == '"') out.append("&quot;");
      else out.append(ch);
    }
    return out.toString();
  }

  public static String resolve(String base, String relative) throws IOException {
    try {
      java.net.URI resolved =
          new java.net.URI(base.replace(" ", "%20"))
              .resolve(relative.replace(" ", "%20"))
              .normalize();
      if (resolved.isAbsolute()
          || resolved.getPath() == null
          || resolved.getPath().startsWith("/")
          || resolved.getPath().startsWith(".."))
        throw new ReaderException("Invalid resource path.");
      return resolved.getPath();
    } catch (java.net.URISyntaxException | IllegalArgumentException e) {
      throw new ReaderException("Invalid resource path.");
    }
  }
}
