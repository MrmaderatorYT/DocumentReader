// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import static org.junit.Assert.*;

import java.util.*;
import org.junit.Test;

public class NaturalOrderTest {
  @Test
  public void countsNumbersInsideNames() {
    List<String> names =
        Arrays.asList("page10.png", "Page2.png", "page1.png", "cover.png", "page02b.png", "page");
    Collections.sort(names, new NaturalOrder());
    assertEquals(
        Arrays.asList("cover.png", "page", "page1.png", "Page2.png", "page02b.png", "page10.png"),
        names);
  }

  @Test
  public void comparesNumbersOfAnyLength() {
    assertTrue(NaturalOrder.compareNames("9", "123456789012345678901234567890") < 0);
    assertTrue(NaturalOrder.compareNames("x0009", "x10") < 0);
  }

  /** Sorting fails with an exception when an order contradicts itself. */
  @Test
  public void isConsistent() {
    String[] names = {"", "0", "00", "1", "01", "a", "A", "a1", "a01", "a1b", "a01a", "ї2", "Ї10"};
    for (String a : names)
      for (String b : names) {
        int order = Integer.signum(NaturalOrder.compareNames(a, b));
        assertEquals(a + " and " + b, -order, Integer.signum(NaturalOrder.compareNames(b, a)));
        assertEquals(a + " and " + b, a.equals(b), order == 0);
        for (String c : names)
          if (order < 0 && NaturalOrder.compareNames(b, c) < 0)
            assertTrue(a + ", " + b + ", " + c, NaturalOrder.compareNames(a, c) < 0);
      }
  }
}
