// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.net.Uri;
import android.util.Base64;
import java.io.*;
import java.util.*;
import org.w3c.dom.*;

public final class Fb2RendererImpl extends HtmlRenderer {
  private static final String XLINK = "http://www.w3.org/1999/xlink";

  private final boolean zipped;

  public Fb2RendererImpl(boolean zipped) {
    this.zipped = zipped;
  }

  @Override
  public void open(Context c, Uri uri) throws Exception {
    org.w3c.dom.Document doc = SafeFiles.xml(book(c, uri));
    NodeList binaries = doc.getElementsByTagNameNS("*", "binary");
    for (int i = 0; i < binaries.getLength(); i++) {
      Element e = (Element) binaries.item(i);
      try {
        resources.put(e.getAttribute("id"), Base64.decode(e.getTextContent(), Base64.DEFAULT));
      } catch (IllegalArgumentException damagedPicture) {
        // The text is still worth reading.
      }
    }
    NodeList bodies = doc.getElementsByTagNameNS("*", "body");
    StringBuilder html = new StringBuilder();
    for (int i = 0; i < bodies.getLength(); i++) render(bodies.item(i), html);
    pages.add(html.toString());
    paths.add("book.html");
  }

  private byte[] book(Context c, Uri uri) throws IOException {
    if (!zipped)
      try (InputStream in = c.getContentResolver().openInputStream(uri)) {
        if (in == null) throw new FileNotFoundException(uri.toString());
        return SafeFiles.read(in, SafeFiles.MAX);
      }
    try (ZipArchive archive = ZipArchive.open(c, uri)) {
      for (String name : archive.names())
        if (name.toLowerCase(Locale.ROOT).endsWith(".fb2"))
          return archive.read(name, SafeFiles.MAX);
    }
    throw new ReaderException("There is no FB2 book in the archive.");
  }

  private static void render(Node node, StringBuilder out) {
    if (node.getNodeType() == Node.TEXT_NODE) {
      out.append(SafeFiles.escape(node.getNodeValue()));
      return;
    }
    if (!(node instanceof Element)) return;
    Element e = (Element) node;
    String name = e.getLocalName();
    String link = e.getAttributeNS(XLINK, "href");
    switch (name) {
      case "binary":
      case "description":
        return;
      case "image":
        out.append("<img src='")
            .append(SafeFiles.escape(link.replaceFirst("^#", "")).replace("'", "&#39;"))
            .append("'>");
        return;
      case "empty-line":
        out.append("<br>");
        return;
      default:
        break;
    }
    String tag = tag(name);
    out.append('<').append(tag);
    if ("a".equals(tag) && link.startsWith("#")) attribute(out, "href", link);
    else if ("poem".equals(name)) attribute(out, "class", "poem");
    else if ("text-author".equals(name)) attribute(out, "class", "author");
    if (e.hasAttribute("id")) attribute(out, "id", e.getAttribute("id"));
    out.append('>');
    for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling())
      render(child, out);
    out.append("</").append(tag).append('>');
  }

  private static void attribute(StringBuilder out, String name, String value) {
    out.append(' ').append(name).append("=\"").append(SafeFiles.escape(value)).append('"');
  }

  private static String tag(String name) {
    switch (name) {
      case "p":
      case "v":
      case "text-author":
        return "p";
      case "title":
        return "h2";
      case "subtitle":
        return "h3";
      case "emphasis":
        return "em";
      case "strikethrough":
        return "s";
      case "cite":
      case "epigraph":
        return "blockquote";
      case "a":
      case "strong":
      case "sub":
      case "sup":
      case "code":
      case "table":
      case "tr":
      case "td":
      case "th":
        return name;
      case "style":
        return "span";
      default:
        return "div";
    }
  }
}
