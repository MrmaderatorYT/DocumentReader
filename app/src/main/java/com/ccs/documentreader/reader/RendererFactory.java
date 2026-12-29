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
          @Override
          public void open(android.content.Context c, android.net.Uri u) throws Exception {
            pages.add(SafeFiles.text(c, u));
            paths.add("document.html");
          }
        };
      case "acsm":
        throw new ReaderException(
            "An ACSM file is a receipt for a protected book, not the book itself. It needs an Adobe"
                + " ID and the licensed Adobe Content Server / Reader SDK. Open the file in"
                + " a compatible authorized app.");
      default:
        throw new ReaderException(
            "The "
                + f.toUpperCase(java.util.Locale.ROOT)
                + " format needs an extra engine, which this version does not have. Convert"
                + " the document to PDF or to EPUB without DRM.");
    }
  }
}
