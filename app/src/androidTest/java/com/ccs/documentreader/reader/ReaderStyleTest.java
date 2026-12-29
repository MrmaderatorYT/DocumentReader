// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.res.Configuration;
import android.view.ContextThemeWrapper;
import androidx.core.graphics.ColorUtils;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.ccs.documentreader.R;
import com.ccs.documentreader.ui.Views;
import com.google.android.material.R.attr;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Everything must stay readable in the light and the dark theme and on every paper. */
@RunWith(AndroidJUnit4.class)
public class ReaderStyleTest {
  private static final int PRIMARY = androidx.appcompat.R.attr.colorPrimary;
  private static final int[][] PAIRS = {
    {attr.colorOnSurface, attr.colorSurface},
    {attr.colorOnSurface, attr.colorSurfaceContainerHighest},
    {attr.colorOnSurfaceVariant, attr.colorSurface},
    {attr.colorOnSurfaceVariant, attr.colorSurfaceContainer},
    {PRIMARY, attr.colorSurface},
    {PRIMARY, attr.colorSurfaceContainerLow},
    {attr.colorOnPrimary, PRIMARY},
    {attr.colorOnPrimaryContainer, attr.colorPrimaryContainer},
    {attr.colorOnSecondaryContainer, attr.colorSecondaryContainer},
  };

  private static Context app(boolean night) {
    Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    Configuration look = new Configuration(context.getResources().getConfiguration());
    look.uiMode =
        look.uiMode & ~Configuration.UI_MODE_NIGHT_MASK
            | (night ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
    return new ContextThemeWrapper(
        context.createConfigurationContext(look), R.style.Theme_DocumentReader);
  }

  private static void assertReadable(String where, int text, int background, double contrast) {
    double actual = ColorUtils.calculateContrast(text, background);
    assertTrue(
        where + ": " + ReaderStyle.css(text) + " on " + ReaderStyle.css(background) + " " + actual,
        actual >= contrast);
  }

  @Test
  public void everyPaperIsReadableInBothThemes() {
    for (boolean night : new boolean[] {false, true})
      for (int choice = ReaderStyle.AUTO; choice <= ReaderStyle.BLACK; choice++) {
        String where = "paper " + choice + (night ? " in the dark app" : " in the light app");
        ReaderStyle style = new ReaderStyle();
        style.choose(app(night), choice);
        boolean dark = choice == ReaderStyle.AUTO ? night : choice >= ReaderStyle.DARK;
        assertEquals(where, dark, style.dark());
        assertEquals(where, dark, ColorUtils.calculateLuminance(style.paper) < .2);
        assertReadable(where, style.ink, style.paper, 7);
        assertReadable(where, style.accent, style.paper, 4.5);
        Context bars = style.wrap(app(night));
        for (int[] pair : PAIRS)
          assertReadable(where, Views.color(bars, pair[0]), Views.color(bars, pair[1]), 4.5);
      }
  }

  @Test
  public void aPaperLooksTheSameInBothThemes() {
    for (int choice = ReaderStyle.LIGHT; choice <= ReaderStyle.BLACK; choice++) {
      ReaderStyle day = new ReaderStyle(), night = new ReaderStyle();
      day.choose(app(false), choice);
      night.choose(app(true), choice);
      assertEquals(ReaderStyle.css(day.paper), ReaderStyle.css(night.paper));
      assertEquals(ReaderStyle.css(day.ink), ReaderStyle.css(night.ink));
      assertEquals(ReaderStyle.css(day.accent), ReaderStyle.css(night.accent));
      assertEquals(ReaderStyle.css(day.bar), ReaderStyle.css(night.bar));
      assertEquals(ReaderStyle.css(day.desk), ReaderStyle.css(night.desk));
    }
  }
}
