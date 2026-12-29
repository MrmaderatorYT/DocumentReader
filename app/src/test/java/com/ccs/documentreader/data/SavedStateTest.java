// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.data;

import static org.junit.Assert.*;

import java.util.*;
import org.junit.Test;

/** What earlier versions of the app have saved must stay readable. */
public class SavedStateTest {
  @Test
  public void readsProgress() {
    assertEquals(15, ReadingProgress.parse("3 / 20 · 15%"));
    assertEquals(0, ReadingProgress.parse("1 / 1 · 0%"));
    assertEquals(100, ReadingProgress.parse("1 / 1 · 250%"));
    for (String damaged : new String[] {null, "", "%", "3 / 20", "3 / 20 · x%"})
      assertEquals(-1, ReadingProgress.parse(damaged));
  }

  @Test
  public void readsBookmarksInTheOrderOfTheDocument() {
    List<Bookmarks.Mark> marks =
        Bookmarks.parse(Arrays.asList("10", "2@0.75", "x", "", "2", "2@", "2@0.5"));
    assertEquals("[2, 2@0.5, 2@0.75, 10]", marks.toString());
    assertEquals(2, marks.get(1).page);
    assertEquals(.5f, marks.get(1).place, 0);
  }
}
