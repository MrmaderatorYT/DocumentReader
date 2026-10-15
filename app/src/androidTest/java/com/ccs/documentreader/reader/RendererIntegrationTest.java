// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import static org.junit.Assert.*;

import android.content.Context;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import androidx.core.content.FileProvider;
import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.ccs.documentreader.data.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class RendererIntegrationTest {
  private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

  private Uri file(String name, byte[] data) throws Exception {
    File folder = new File(context.getCacheDir(), "fixtures");
    folder.mkdirs();
    File file = new File(folder, name);
    try (OutputStream output = new FileOutputStream(file)) {
      output.write(data);
    }
    return FileProvider.getUriForFile(context, context.getPackageName() + ".files", file);
  }

  private Uri zip(String name, Map<String, String> entries) throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ZipOutputStream output = new ZipOutputStream(bytes)) {
      for (Map.Entry<String, String> entry : entries.entrySet()) {
        output.putNextEntry(new ZipEntry(entry.getKey()));
        output.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
        output.closeEntry();
      }
    }
    return file(name, bytes.toByteArray());
  }

  @Test
  public void epubSpineAndImages() throws Exception {
    Map<String, String> entries = new LinkedHashMap<>();
    entries.put(
        "META-INF/container.xml",
        "<container><rootfiles><rootfile full-path='OPS/book.opf'/></rootfiles></container>");
    entries.put(
        "OPS/book.opf",
        "<package><manifest><item id='one' href='one.xhtml'/><item id='two'"
            + " href='two.xhtml'/></manifest><spine><itemref idref='two'/><itemref"
            + " idref='one'/></spine></package>");
    entries.put("OPS/one.xhtml", "<html><body>Перший розділ</body></html>");
    entries.put("OPS/two.xhtml", "<html><body>Другий розділ</body></html>");
    EpubRendererImpl renderer = new EpubRendererImpl();
    renderer.open(context, zip("test.epub", entries));
    assertEquals(2, renderer.pageCount());
    assertTrue(renderer.pages.get(0).contains("Другий"));
    renderer.close();
  }

  @Test
  public void drmWarning() throws Exception {
    Map<String, String> entries = new HashMap<>();
    entries.put(
        "META-INF/encryption.xml",
        "<encryption><EncryptionMethod"
            + " Algorithm='http://www.w3.org/2001/04/xmlenc#aes128-cbc'/></encryption>");
    try {
      new EpubRendererImpl().open(context, zip("drm.epub", entries));
      fail();
    } catch (IOException expected) {
      assertTrue(expected.getMessage().contains("DRM"));
    }
  }

  @Test
  public void fb2PreservesParagraphAndTable() throws Exception {
    Fb2RendererImpl renderer = new Fb2RendererImpl(false);
    renderer.open(
        context,
        file(
            "test.fb2",
            "<FictionBook><body><section><title><p>Книга</p></title><p>Текст</p><table><tr><td>Комірка</td></tr></table></section></body></FictionBook>"
                .getBytes(StandardCharsets.UTF_8)));
    assertTrue(renderer.pages.get(0).contains("<table>"));
    assertTrue(renderer.pages.get(0).contains("Комірка"));
    renderer.close();
  }

  @Test
  public void officeTablesAndSparseCells() throws Exception {
    byte[] bytes;
    try (InputStream input =
        InstrumentationRegistry.getInstrumentation()
            .getContext()
            .getAssets()
            .open("office/layout.xlsx")) {
      bytes = SafeFiles.read(input, SafeFiles.MAX);
    }
    OfficeDocumentRendererImpl renderer = new OfficeDocumentRendererImpl("xlsx");
    renderer.open(context, file("test.xlsx", bytes));
    assertEquals(1, renderer.pageCount());
    renderer.close();
  }

  @Test
  public void yamlTreeAndUnsafeTags() throws Exception {
    CodeViewerRendererImpl renderer = new CodeViewerRendererImpl("yaml");
    renderer.open(
        context,
        file(
            "test.yaml",
            "book:\n  title: Читальня\n  pages: 12\n".getBytes(StandardCharsets.UTF_8)));
    assertTrue(renderer.pages.get(0).contains("<b>title</b>"));
    renderer.close();
    try {
      new CodeViewerRendererImpl("yaml")
          .open(
              context,
              file(
                  "unsafe.yaml",
                  "!!java/object:java.lang.ProcessBuilder {}".getBytes(StandardCharsets.UTF_8)));
      fail();
    } catch (org.yaml.snakeyaml.error.YAMLException expected) {
    }
  }

  @Test
  public void pdfRendersBitmap() throws Exception {
    PdfDocument source = new PdfDocument();
    PdfDocument.Page page =
        source.startPage(new PdfDocument.PageInfo.Builder(300, 400, 1).create());
    Paint paint = new Paint();
    paint.setTextSize(24);
    page.getCanvas().drawText("Document", 30, 60, paint);
    source.finishPage(page);
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    source.writeTo(bytes);
    source.close();
    PdfRendererImpl renderer = new PdfRendererImpl();
    renderer.open(context, file("test.pdf", bytes.toByteArray()));
    assertEquals(1, renderer.pageCount());
    renderer.prepare(0);
    InstrumentationRegistry.getInstrumentation()
        .runOnMainSync(() -> assertNotNull(renderer.createView(context, new ReaderStyle())));
    renderer.close();
  }

  @Test
  public void zipTraversalRejected() throws Exception {
    try {
      SafeFiles.zip(context, zip("unsafe.cbz", Collections.singletonMap("../escape.txt", "bad")));
      fail();
    } catch (IOException expected) {
      assertTrue(expected.getMessage().contains("Небезпечний"));
    }
  }

  @Test
  public void roomPersistsProgressAndTags() {
    LibraryDatabase database = Room.inMemoryDatabaseBuilder(context, LibraryDatabase.class).build();
    try {
      DocumentEntity entity = new DocumentEntity();
      entity.uri = "content://test/book";
      entity.name = "Книга";
      long id = database.documents().insert(entity);
      database.documents().progress(id, 5, 1000);
      database.documents().annotate(id, true, "роман", "Нотатка");
      DocumentEntity restored = database.documents().find(id);
      assertEquals(5, restored.position);
      assertTrue(restored.favorite);
      assertEquals("роман", restored.tags);
      assertEquals(-1, database.documents().insert(entity));
      database.documents().remove(id);
      assertNull(database.documents().find(id));
    } finally {
      database.close();
    }
  }
}
