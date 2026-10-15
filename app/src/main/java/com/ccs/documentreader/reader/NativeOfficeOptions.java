// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import java.io.IOException;
import java.nio.ByteBuffer;

/** Stable LibreOfficeKit loading API; no native runtime code is modified. */
final class NativeOfficeOptions {
  static {
    System.loadLibrary("reader-office-options");
  }

  private static native ByteBuffer loadDocument(ByteBuffer office, String path) throws IOException;

  static org.libreoffice.kit.Document load(ByteBuffer office, String path) throws IOException {
    ByteBuffer document = loadDocument(office, path);
    return document == null ? null : new org.libreoffice.kit.Document(document);
  }
}
