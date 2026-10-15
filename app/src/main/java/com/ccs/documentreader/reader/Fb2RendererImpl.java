// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.util.*;
import org.w3c.dom.*;

public final class Fb2RendererImpl extends HtmlRenderer {
  private final boolean zipped;

  public Fb2RendererImpl(boolean zipped) {
    this.zipped = zipped;
  }

  public void open(Context c, Uri uri) throws Exception {
    byte[] bytes = null;
    if (zipped) {
      Map<String, byte[]> zip = SafeFiles.zip(c, uri);
      for (String name : zip.keySet())
        if (name.toLowerCase(Locale.ROOT).endsWith(".fb2")) {
          bytes = zip.get(name);
          break;
        }
    } else
      try (InputStream in = c.getContentResolver().openInputStream(uri)) {
        bytes = SafeFiles.read(in, SafeFiles.MAX);
      }
    org.w3c.dom.Document doc = SafeFiles.xml(bytes);
    NodeList binaries = doc.getElementsByTagNameNS("*", "binary");
    for (int i = 0; i < binaries.getLength(); i++) {
      Element e = (Element) binaries.item(i);
      resources.put(
          e.getAttribute("id"),
          android.util.Base64.decode(e.getTextContent(), android.util.Base64.DEFAULT));
    }
    NodeList bodies = doc.getElementsByTagNameNS("*", "body");
    StringBuilder html = new StringBuilder();
    for (int i = 0; i < bodies.getLength(); i++) html.append(render(bodies.item(i)));
    pages.add(html.toString());
    paths.add("book.html");
  }

  private String render(Node node) {
    if (node.getNodeType() == Node.TEXT_NODE) return SafeFiles.escape(node.getNodeValue());
    if (!(node instanceof Element)) return "";
    Element e = (Element) node;
    String n = e.getLocalName();
    if ("binary".equals(n) || "description".equals(n)) return "";
    if ("image".equals(n)) {
      String id = e.getAttributeNS("http://www.w3.org/1999/xlink", "href").replaceFirst("^#", "");
      return "<img src='" + SafeFiles.escape(id) + "'>";
    }
    String tag =
        "p".equals(n)
            ? "p"
            : "title".equals(n)
                ? "h2"
                : "strong".equals(n)
                    ? "strong"
                    : "emphasis".equals(n)
                        ? "em"
                        : "table".equals(n)
                            ? "table"
                            : "tr".equals(n)
                                ? "tr"
                                : "td".equals(n) ? "td" : "th".equals(n) ? "th" : "div";
    StringBuilder out = new StringBuilder("<" + tag + ">");
    for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling())
      out.append(render(child));
    return out.append("</" + tag + ">").toString();
  }
}
