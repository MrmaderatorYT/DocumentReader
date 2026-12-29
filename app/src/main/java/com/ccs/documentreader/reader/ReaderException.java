// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import java.io.IOException;

/** A failure whose message is written for the reader; messages of other exceptions are not shown. */
public final class ReaderException extends IOException {
  public ReaderException(String message) {
    super(message);
  }

  public ReaderException(String message, Throwable cause) {
    super(message, cause);
  }
}
