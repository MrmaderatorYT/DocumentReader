// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.view.ContextThemeWrapper;
import androidx.core.graphics.ColorUtils;
import com.ccs.documentreader.R;
import com.ccs.documentreader.ui.AppTheme;
import com.ccs.documentreader.ui.Views;
import com.google.android.material.R.attr;
import java.util.Locale;

/** How documents look: paper and ink, letters and spacing. */
public final class ReaderStyle {
  public static final int AUTO = -1, LIGHT = 0, SEPIA = 1, DARK = 2, BLACK = 3;
  public static final String DOCUMENT_FONT = "document";
  public static final int SMALLEST = 12, LARGEST = 36, NORMAL = 18;

  private static final int[] PAPERS = {
    R.style.ThemeOverlay_DocumentReader_Light,
    R.style.ThemeOverlay_DocumentReader_Sepia,
    R.style.ThemeOverlay_DocumentReader_Dark,
    R.style.ThemeOverlay_DocumentReader_Black
  };

  /** What the reader chose; {@link #AUTO} follows the app. */
  public int choice = AUTO;

  /** The paper in use, never {@link #AUTO}. */
  public int theme = LIGHT;

  /** Paper, ink, links, bars and the desk around separate pages. */
  public int paper = 0xFFFFFFFF, ink = 0xFF1C2C23, accent = 0xFF22694F, bar = paper, desk = paper;

  public int size = NORMAL;
  public float spacing = 1.6f;
  public String font = DOCUMENT_FONT;
  public boolean justify, darkPages;

  public static ReaderStyle load(Context c) {
    SharedPreferences saved = c.getSharedPreferences("reader", Context.MODE_PRIVATE);
    ReaderStyle style = new ReaderStyle();
    style.size = Math.max(SMALLEST, Math.min(LARGEST, saved.getInt("size", NORMAL)));
    style.spacing = saved.getFloat("spacing", 1.6f);
    style.font = saved.getString("font", DOCUMENT_FONT);
    style.justify = "justify".equals(saved.getString("align", "left"));
    style.darkPages = saved.getBoolean("dark_pages", false);
    style.choose(c, saved.getInt("theme", AUTO));
    return style;
  }

  public void save(Context c) {
    c.getSharedPreferences("reader", Context.MODE_PRIVATE)
        .edit()
        .putInt("theme", choice)
        .putInt("size", size)
        .putFloat("spacing", spacing)
        .putString("font", font)
        .putString("align", justify ? "justify" : "left")
        .putBoolean("dark_pages", darkPages)
        .apply();
  }

  /** The context supplies the app's own colours for the automatic choice. */
  public void choose(Context c, int value) {
    choice = value < AUTO || value > BLACK ? AUTO : value;
    theme = choice != AUTO ? choice : AppTheme.isNight(c) ? DARK : LIGHT;
    Context look = wrap(c);
    paper = Views.color(look, attr.colorSurface);
    ink = Views.color(look, attr.colorOnSurface);
    accent = Views.color(look, androidx.appcompat.R.attr.colorPrimary);
    bar = Views.color(look, attr.colorSurfaceContainer);
    desk = Views.color(look, attr.colorSurfaceContainerHigh);
  }

  /** A context in which bars, menus and sheets match the paper. */
  public Context wrap(Context c) {
    return choice == AUTO ? c : new ContextThemeWrapper(c, PAPERS[theme]);
  }

  public boolean dark() {
    return theme >= DARK;
  }

  /** A quiet line between the bars and the paper. */
  public int line() {
    return ColorUtils.setAlphaComponent(ink, 28);
  }

  public static String css(int color) {
    return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
  }

  /** Turns white pages into the dark paper of this style; null leaves pages as they are. */
  public ColorFilter pageColors() {
    if (!dark() || !darkPages) return null;
    // Half a turn of the colour wheel first, so that after the inversion red stays reddish.
    ColorMatrix colors =
        new ColorMatrix(
            new float[] {
              -.574f, 1.43f, .144f, 0, 0,
              .426f, .43f, .144f, 0, 0,
              .426f, 1.43f, -.856f, 0, 0,
              0, 0, 0, 1, 0
            });
    float[] scale = new float[20];
    int[] from = {ink >> 16 & 255, ink >> 8 & 255, ink & 255},
        to = {paper >> 16 & 255, paper >> 8 & 255, paper & 255};
    for (int i = 0; i < 3; i++) {
      scale[i * 5 + i] = (to[i] - from[i]) / 255f;
      scale[i * 5 + 4] = from[i];
    }
    scale[18] = 1;
    colors.postConcat(new ColorMatrix(scale));
    return new ColorMatrixColorFilter(colors);
  }
}
