// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.net.Uri;
import android.view.View;

/** An open document. {@link #open} and {@link #close} run in the background, the rest on screen. */
public interface DocumentRenderer extends AutoCloseable {
  void open(Context context, Uri uri) throws Exception;

  int pageCount();

  /** Chooses the page or chapter that {@link #createView} will show. */
  void prepare(int page);

  View createView(Context context, ReaderStyle style);

  /** The document as fixed page images, or null when it is a flowing text. */
  default PageSource pages() {
    return null;
  }

  /** The screen that showed the document is going away; the document stays open. */
  default void detach() {}

  @Override
  void close();
}
