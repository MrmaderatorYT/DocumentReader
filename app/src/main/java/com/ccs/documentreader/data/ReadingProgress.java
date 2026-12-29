// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.data;

import android.content.Context;
import android.content.SharedPreferences;

/** How far each document has been read, kept as "3 / 20 · 15%" under the document's address. */
public final class ReadingProgress {
  private static SharedPreferences preferences(Context c) {
    return c.getSharedPreferences("reading-progress", Context.MODE_PRIVATE);
  }

  public static void save(Context c, String uri, int position, int total, int percent) {
    preferences(c)
        .edit()
        .putString(uri, position + " / " + total + " · " + percent + "%")
        .apply();
  }

  /** Percent read, or -1 when nothing has been saved. */
  public static int percent(Context c, String uri) {
    return parse(preferences(c).getString(uri, null));
  }

  public static int parse(String saved) {
    if (saved == null || !saved.endsWith("%")) return -1;
    int start = saved.lastIndexOf(' ') + 1;
    try {
      return Math.max(0, Math.min(100, Integer.parseInt(saved.substring(start, saved.length() - 1))));
    } catch (NumberFormatException unknown) {
      return -1;
    }
  }

  static SharedPreferences.Editor edit(Context c) {
    return preferences(c).edit();
  }
}
