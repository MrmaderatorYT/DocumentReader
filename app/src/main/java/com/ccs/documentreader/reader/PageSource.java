// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.graphics.Bitmap;
import android.graphics.RectF;
import java.io.IOException;

/** Pages that are drawn as pictures. All methods may be called from any background thread. */
public interface PageSource {
  int pageCount();

  /** The whole page, large enough for a box of this size; null once the document is closed. */
  Bitmap render(int page, int width, int height) throws IOException;

  /** A sharp piece of a zoomed page. The piece is given in fractions of the page. */
  Bitmap renderPart(int page, RectF part, int width, int height) throws IOException;

  Bitmap thumbnail(int page);
}
