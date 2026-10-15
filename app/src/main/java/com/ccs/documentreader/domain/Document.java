// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.domain;

public final class Document {
  public long id, size, added, opened;
  public String uri, name, format, tags = "", note = "";
  public int position;
  public boolean favorite;

  public static String format(String name) {
    String n = name.toLowerCase(java.util.Locale.ROOT);
    if (n.endsWith(".fb2.zip")) return "fb2.zip";
    int i = n.lastIndexOf('.');
    return i < 0 ? "" : n.substring(i + 1);
  }

  public static boolean supported(String name) {
    String filename = name.substring(name.lastIndexOf('/') + 1);
    if (filename.startsWith("._") || filename.startsWith("~$") || filename.startsWith("."))
      return false;
    return java.util.Arrays.asList(
            "pdf", "epub", "fb2", "fb2.zip", "cbz", "cbr", "mobi", "azw", "azw3", "prc", "doc",
            "docx", "dox", "docs", "ppt", "pptx", "xls", "xlsx", "rtf", "txt", "htm", "html", "chm",
            "djvu", "csv", "json", "yml", "yaml", "acsm")
        .contains(format(name));
  }
}
