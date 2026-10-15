// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;

public final class SafeFiles {
  public static final int MAX = 64 * 1024 * 1024;

  public static byte[] read(InputStream in, int limit) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] b = new byte[8192];
    int n;
    while ((n = in.read(b)) != -1) {
      if (out.size() > limit - n)
        throw new IOException("Файл завеликий для цього режиму читання (ліміт 64 МБ).");
      out.write(b, 0, n);
    }
    return out.toByteArray();
  }

  public static String text(Context c, Uri u) throws IOException {
    try (InputStream in = c.getContentResolver().openInputStream(u)) {
      if (in == null) throw new IOException("Немає доступу до файла.");
      byte[] b = read(in, 8 * 1024 * 1024);
      if (b.length > 1 && (b[0] & 255) == 255 && (b[1] & 255) == 254)
        return new String(b, java.nio.charset.StandardCharsets.UTF_16LE);
      if (b.length > 1 && (b[0] & 255) == 254 && (b[1] & 255) == 255)
        return new String(b, java.nio.charset.StandardCharsets.UTF_16BE);
      return new String(b, java.nio.charset.StandardCharsets.UTF_8).replaceFirst("^\uFEFF", "");
    }
  }

  public static Map<String, byte[]> zip(Context c, Uri u) throws IOException {
    Map<String, byte[]> entries = new LinkedHashMap<>();
    int total = 0;
    try (InputStream input = c.getContentResolver().openInputStream(u);
        ZipInputStream zip = new ZipInputStream(input)) {
      ZipEntry e;
      while ((e = zip.getNextEntry()) != null) {
        if (e.isDirectory()) continue;
        if (entries.size() >= 4000) throw new IOException("Забагато елементів в архіві.");
        String name = e.getName().replace('\\', '/');
        if (name.startsWith("/") || Arrays.asList(name.split("/")).contains(".."))
          throw new IOException("Небезпечний шлях в архіві.");
        byte[] data = read(zip, MAX - total);
        total += data.length;
        entries.put(name, data);
      }
    }
    return entries;
  }

  public static org.w3c.dom.Document xml(byte[] bytes) throws Exception {
    if (bytes == null) throw new IOException("Відсутня частина документа.");
    String probe =
        new String(bytes, java.nio.charset.StandardCharsets.UTF_8)
            .replace("\u0000", "")
            .toUpperCase(Locale.ROOT);
    if (probe.contains("<!DOCTYPE") || probe.contains("<!ENTITY"))
      throw new IOException("Зовнішні XML-сутності не підтримуються.");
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

  public static String escape(String s) {
    return s.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;");
  }

  public static String resolve(String base, String relative) throws IOException {
    try {
      java.net.URI resolved = new java.net.URI(base).resolve(relative).normalize();
      if (resolved.isAbsolute()
          || resolved.getPath() == null
          || resolved.getPath().startsWith("/")
          || resolved.getPath().startsWith(".."))
        throw new IOException("Некоректний шлях ресурсу.");
      return resolved.getPath();
    } catch (java.net.URISyntaxException e) {
      throw new IOException("Некоректний шлях ресурсу.");
    }
  }
}
