// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.net.Uri;
import android.view.View;

public interface DocumentRenderer extends AutoCloseable {
  void open(Context context, Uri uri) throws Exception;

  int pageCount();

  void prepare(int page) throws Exception;

  View createView(Context context, ReaderStyle style);

  default android.graphics.Bitmap thumbnail(int page) {
    return null;
  }

  default void search(String text) {}

  default int scroll() {
    return 0;
  }

  default void restoreScroll(int y) {}

  void close();
}
