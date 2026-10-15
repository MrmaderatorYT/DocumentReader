// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import java.io.IOException;

public final class RendererFactory {
  public static DocumentRenderer create(String f) throws IOException {
    switch (f) {
      case "pdf":
        return new PdfRendererImpl();
      case "epub":
        return new EpubRendererImpl();
      case "fb2":
      case "fb2.zip":
        return new Fb2RendererImpl(f.endsWith("zip"));
      case "cbz":
        return new ComicRendererImpl();
      case "docx":
      case "doc":
      case "docs":
      case "dox":
      case "rtf":
      case "ppt":
      case "pptx":
      case "xls":
      case "xlsx":
        return new OfficeDocumentRendererImpl(f);
      case "json":
      case "csv":
      case "yaml":
      case "yml":
        return new CodeViewerRendererImpl(f);
      case "txt":
        return new HtmlRenderer();
      case "html":
      case "htm":
        return new HtmlRenderer() {
          public void open(android.content.Context c, android.net.Uri u) throws Exception {
            pages.add(SafeFiles.text(c, u));
            paths.add("document.html");
          }
        };
      case "acsm":
        throw new IOException(
            "ACSM — квитанція для отримання захищеної книги, а не книга. Активація потребує Adobe"
                + " ID та ліцензованого Adobe Content Server / Reader SDK. Відкрийте файл у"
                + " сумісному авторизованому застосунку.");
      default:
        throw new IOException(
            "Формат "
                + f.toUpperCase(java.util.Locale.ROOT)
                + " потребує додаткового двигуна. Ця версія не відтворює цей формат. Перетворіть"
                + " документ на PDF або EPUB без DRM.");
    }
  }
}
