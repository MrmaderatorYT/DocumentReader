// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.domain;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public final class Document {
  public static final int BOOKS = 1, DOCUMENTS = 2, DATA = 3, COMICS = 4;

  private static final Set<String> FORMATS =
      new HashSet<>(
          Arrays.asList(
              "pdf", "epub", "fb2", "fb2.zip", "cbz", "cbr", "mobi", "azw", "azw3", "prc", "doc",
              "docx", "dox", "docs", "ppt", "pptx", "xls", "xlsx", "rtf", "txt", "htm", "html",
              "chm", "djvu", "csv", "json", "yml", "yaml", "acsm"));

  public long id, size, added, opened;
  public String uri, name, format, tags = "", note = "";
  public int position;
  public boolean favorite;

  /** Percent already read, or -1 when the document has not been opened yet. */
  public int progress = -1;

  private String searchable;

  public static String format(String name) {
    String n = name.toLowerCase(Locale.ROOT);
    if (n.endsWith(".fb2.zip")) return "fb2.zip";
    int i = n.lastIndexOf('.');
    return i < 0 ? "" : n.substring(i + 1);
  }

  public static boolean supported(String name) {
    String filename = name.substring(name.lastIndexOf('/') + 1);
    if (filename.startsWith("~$") || filename.startsWith(".")) return false;
    return FORMATS.contains(format(name));
  }

  public static int category(String format) {
    switch (format) {
      case "epub":
      case "fb2":
      case "fb2.zip":
      case "mobi":
      case "azw":
      case "azw3":
      case "prc":
      case "acsm":
        return BOOKS;
      case "csv":
      case "json":
      case "yml":
      case "yaml":
      case "xls":
      case "xlsx":
        return DATA;
      case "cbz":
      case "cbr":
        return COMICS;
      default:
        return DOCUMENTS;
    }
  }

  /** The file name without its extension. */
  public String title() {
    int length = name.length() - format.length() - 1;
    return length > 0 && name.toLowerCase(Locale.ROOT).endsWith("." + format)
        ? name.substring(0, length)
        : name;
  }

  /** Whether the name or tags contain the text, which must already be in lower case. */
  public boolean matches(String lowerCaseText) {
    if (searchable == null) searchable = (name + " " + tags).toLowerCase(Locale.ROOT);
    return searchable.contains(lowerCaseText);
  }
}
