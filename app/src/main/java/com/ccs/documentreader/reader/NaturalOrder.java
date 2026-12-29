// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import java.util.Comparator;

/** Orders file names the way people count: "page 2" comes before "page 10". */
public final class NaturalOrder implements Comparator<String> {
  @Override
  public int compare(String a, String b) {
    return compareNames(a, b);
  }

  public static int compareNames(String a, String b) {
    int i = 0, j = 0;
    while (i < a.length() && j < b.length()) {
      char x = a.charAt(i), y = b.charAt(j);
      if (digit(x) && digit(y)) {
        int startA = skipZeros(a, i), startB = skipZeros(b, j);
        int endA = startA, endB = startB;
        while (endA < a.length() && digit(a.charAt(endA))) endA++;
        while (endB < b.length() && digit(b.charAt(endB))) endB++;
        int order = Integer.compare(endA - startA, endB - startB);
        if (order == 0) order = a.substring(startA, endA).compareTo(b.substring(startB, endB));
        if (order != 0) return order;
        i = endA;
        j = endB;
      } else {
        int order = Character.compare(Character.toLowerCase(x), Character.toLowerCase(y));
        if (order != 0) return order;
        i++;
        j++;
      }
    }
    int order = Integer.compare(a.length() - i, b.length() - j);
    return order != 0 ? order : a.compareTo(b);
  }

  private static boolean digit(char c) {
    return c >= '0' && c <= '9';
  }

  private static int skipZeros(String s, int at) {
    while (at < s.length() && s.charAt(at) == '0') at++;
    return at;
  }
}
