// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.w3c.dom.*;

public final class EpubRendererImpl extends HtmlRenderer {
  private static final Pattern ENCODING =
      Pattern.compile("^\\s*<\\?xml[^>]*encoding\\s*=\\s*[\"']([^\"']+)");

  private ZipArchive archive;

  @Override
  public void open(Context c, Uri uri) throws Exception {
    archive = ZipArchive.open(c, uri);
    if (archive.contains("META-INF/rights.xml"))
      throw new ReaderException(
          "This EPUB is protected with Adobe DRM. It needs authorization with the licensed Adobe Reader SDK.");
    if (archive.contains("META-INF/encryption.xml")) {
      org.w3c.dom.Document encryption = xml("META-INF/encryption.xml");
      NodeList methods = encryption.getElementsByTagNameNS("*", "EncryptionMethod");
      for (int i = 0; i < methods.getLength(); i++) {
        String algorithm = ((Element) methods.item(i)).getAttribute("Algorithm");
        if (!algorithm.contains("embedding") && !algorithm.contains("obfuscation"))
          throw new ReaderException(
              "This EPUB is protected with DRM. It needs authorization with the licensed Adobe Reader SDK.");
      }
    }
    NodeList roots = xml("META-INF/container.xml").getElementsByTagNameNS("*", "rootfile");
    if (roots.getLength() == 0) throw new ReaderException("Invalid EPUB: the package is missing.");
    String opf = ((Element) roots.item(0)).getAttribute("full-path");
    org.w3c.dom.Document packageDoc = xml(opf);
    Map<String, String> manifest = new HashMap<>();
    NodeList items = packageDoc.getElementsByTagNameNS("*", "item");
    for (int i = 0; i < items.getLength(); i++) {
      Element e = (Element) items.item(i);
      try {
        manifest.put(e.getAttribute("id"), SafeFiles.resolve(opf, e.getAttribute("href")));
      } catch (IOException outsideOfTheBook) {
        // An online resource does not prevent reading the rest.
      }
    }
    NodeList spine = packageDoc.getElementsByTagNameNS("*", "itemref");
    for (int i = 0; i < spine.getLength(); i++) {
      String path = manifest.get(((Element) spine.item(i)).getAttribute("idref"));
      if (path != null && archive.contains(path)) paths.add(path);
    }
    if (paths.isEmpty()) throw new ReaderException("This EPUB has no chapters to read.");
    // Chapters are unpacked one by one, when they are opened.
    pages =
        new AbstractList<String>() {
          @Override
          public String get(int index) {
            return chapter(paths.get(index));
          }

          @Override
          public int size() {
            return paths.size();
          }
        };
  }

  private org.w3c.dom.Document xml(String path) throws Exception {
    return SafeFiles.xml(archive.read(path, SafeFiles.MAX));
  }

  private String chapter(String path) {
    try {
      byte[] bytes = archive.read(path, SafeFiles.MAX);
      String start =
          new String(bytes, 0, Math.min(200, bytes.length), StandardCharsets.ISO_8859_1);
      Matcher declared = ENCODING.matcher(start);
      if (declared.find() && !declared.group(1).toUpperCase(Locale.ROOT).startsWith("UTF"))
        return new String(bytes, Charset.forName(declared.group(1)));
      return SafeFiles.decode(bytes);
    } catch (IOException | IllegalArgumentException damaged) {
      return "<p>This chapter is damaged and could not be shown.</p>";
    }
  }

  @Override
  protected InputStream resource(String path) throws IOException {
    return archive.contains(path) ? archive.open(path) : null;
  }

  @Override
  public void close() {
    super.close();
    if (archive != null) archive.close();
  }
}
