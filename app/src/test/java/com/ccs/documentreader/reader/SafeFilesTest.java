// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import static org.junit.Assert.assertEquals;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class SafeFilesTest {
  private static final String TEXT = "Їжак і ґанок, 12 €";

  @Test
  public void recognisesTheEncoding() {
    assertEquals(TEXT, SafeFiles.decode(TEXT.getBytes(StandardCharsets.UTF_8)));
    assertEquals(TEXT, SafeFiles.decode(("\uFEFF" + TEXT).getBytes(StandardCharsets.UTF_8)));
    assertEquals(TEXT, SafeFiles.decode(TEXT.getBytes(Charset.forName("windows-1251"))));
    // Java puts a byte order mark in front of "UTF-16".
    assertEquals(TEXT, SafeFiles.decode(TEXT.getBytes(StandardCharsets.UTF_16)));
    assertEquals(
        TEXT, SafeFiles.decode(("\uFEFF" + TEXT).getBytes(StandardCharsets.UTF_16LE)));
    assertEquals("plain", SafeFiles.decode("plain".getBytes(StandardCharsets.US_ASCII)));
    assertEquals("", SafeFiles.decode(new byte[0]));
  }

  @Test
  public void oneDamagedLetterDoesNotChangeTheEncoding() {
    StringBuilder text = new StringBuilder();
    for (int i = 0; i < 50; i++) text.append("рядок ");
    byte[] bytes = text.toString().getBytes(StandardCharsets.UTF_8);
    bytes[0] = (byte) 0xff;
    assertEquals("ядок рядок", SafeFiles.decode(bytes).substring(2, 12));
  }
}
