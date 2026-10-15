// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.util.*;
import org.w3c.dom.*;

public final class EpubRendererImpl extends HtmlRenderer {
  public void open(Context c, Uri uri) throws Exception {
    resources = SafeFiles.zip(c, uri);
    if (resources.containsKey("META-INF/rights.xml"))
      throw new IOException(
          "EPUB захищено Adobe DRM. Потрібна авторизація через ліцензований Adobe Reader SDK.");
    if (resources.containsKey("META-INF/encryption.xml")) {
      org.w3c.dom.Document encryption = SafeFiles.xml(resources.get("META-INF/encryption.xml"));
      NodeList methods = encryption.getElementsByTagNameNS("*", "EncryptionMethod");
      for (int i = 0; i < methods.getLength(); i++) {
        String algorithm = ((Element) methods.item(i)).getAttribute("Algorithm");
        if (!algorithm.contains("embedding") && !algorithm.contains("obfuscation"))
          throw new IOException(
              "EPUB захищено DRM. Потрібна авторизація через ліцензований Adobe Reader SDK.");
      }
    }
    org.w3c.dom.Document container = SafeFiles.xml(resources.get("META-INF/container.xml"));
    NodeList roots = container.getElementsByTagNameNS("*", "rootfile");
    if (roots.getLength() == 0) throw new IOException("Некоректний EPUB: немає пакета.");
    String opf = ((Element) roots.item(0)).getAttribute("full-path");
    org.w3c.dom.Document packageDoc = SafeFiles.xml(resources.get(opf));
    Map<String, String> manifest = new HashMap<>();
    NodeList items = packageDoc.getElementsByTagNameNS("*", "item");
    for (int i = 0; i < items.getLength(); i++) {
      Element e = (Element) items.item(i);
      manifest.put(e.getAttribute("id"), SafeFiles.resolve(opf, e.getAttribute("href")));
    }
    NodeList spine = packageDoc.getElementsByTagNameNS("*", "itemref");
    for (int i = 0; i < spine.getLength(); i++) {
      String path = manifest.get(((Element) spine.item(i)).getAttribute("idref"));
      byte[] bytes = resources.get(path);
      if (bytes != null) {
        paths.add(path);
        pages.add(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
      }
    }
    if (pages.isEmpty()) throw new IOException("EPUB не містить розділів для читання.");
  }
}
