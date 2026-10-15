// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

public final class ReaderStyle {
  public int size = 18, theme = 0;
  public float spacing = 1.6f;
  public String font = "sans-serif", align = "left";

  public String background() {
    return new String[] {"#FFFBFE", "#F4ECD8", "#202124", "#000000"}[theme];
  }

  public String foreground() {
    return theme < 2 ? "#24212A" : "#ECE6F0";
  }
}
