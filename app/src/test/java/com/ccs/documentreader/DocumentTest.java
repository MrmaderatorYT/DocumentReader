// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader;

import static org.junit.Assert.*;

import com.ccs.documentreader.domain.Document;
import com.ccs.documentreader.reader.SafeFiles;
import java.io.*;
import org.junit.Test;

public class DocumentTest {
  @Test
  public void compoundExtension() {
    assertEquals("fb2.zip", Document.format("Книга.FB2.ZIP"));
    assertTrue(Document.supported("Звіт.XLSX"));
    assertFalse(Document.supported("payload.apk"));
  }

  private static Document document(String name, String tags) {
    Document document = new Document();
    document.name = name;
    document.format = Document.format(name);
    document.tags = tags;
    return document;
  }

  @Test
  public void titleHidesTheExtension() {
    assertEquals("Книга", document("Книга.FB2.ZIP", "").title());
    assertEquals("Звіт 2.0", document("Звіт 2.0.docx", "").title());
    assertEquals("README", document("README", "").title());
    assertEquals(".txt", document(".txt", "").title());
  }

  @Test
  public void searchLooksAtNamesAndTags() {
    Document document = document("Їжак і Ґанок.epub", "Казки, ДІТЯМ");
    for (String found : new String[] {"ґанок", "їжак", "epub", "дітям", ""})
      assertTrue(found, document.matches(found));
    assertFalse(document.matches("роман"));
  }

  @Test
  public void everyFormatHasACategory() {
    assertEquals(Document.BOOKS, Document.category("fb2.zip"));
    assertEquals(Document.DATA, Document.category("xlsx"));
    assertEquals(Document.COMICS, Document.category("cbz"));
    assertEquals(Document.DOCUMENTS, Document.category("pdf"));
  }

  @Test
  public void rejectsTraversal() throws Exception {
    assertEquals("OPS/images/cover.png", SafeFiles.resolve("OPS/book.opf", "images/cover.png"));
    for (String path : new String[] {"../../secret", "https://evil.example/a", "/absolute"})
      try {
        SafeFiles.resolve("OPS/book.opf", path);
        fail(path);
      } catch (IOException expected) {
      }
  }

  @Test
  public void boundsInput() throws Exception {
    try {
      SafeFiles.read(new ByteArrayInputStream(new byte[16]), 8);
      fail();
    } catch (IOException expected) {
    }
    assertEquals(8, SafeFiles.read(new ByteArrayInputStream(new byte[8]), 8).length);
  }

  @Test
  public void escapesMarkup() {
    assertEquals("&lt;script&gt;&amp;&quot;", SafeFiles.escape("<script>&\""));
  }

  @Test
  public void rejectsExternalEntities() throws Exception {
    try {
      SafeFiles.xml("<!DOCTYPE x [<!ENTITY e SYSTEM 'file:///etc/passwd'>]><x>&e;</x>".getBytes());
      fail();
    } catch (IOException expected) {
    }
  }

  @Test
  public void rejectsUtf16ExternalEntities() throws Exception {
    try {
      SafeFiles.xml(
          "<!DOCTYPE x [<!ENTITY e SYSTEM 'file:///etc/passwd'>]><x>&e;</x>"
              .getBytes(java.nio.charset.StandardCharsets.UTF_16));
      fail();
    } catch (IOException expected) {
    }
  }
}
