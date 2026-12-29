// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.data;

import static org.junit.Assert.*;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.ccs.documentreader.domain.Document;
import java.io.File;
import java.io.FileOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Which embedded pictures of Office files become covers in the library. */
@RunWith(AndroidJUnit4.class)
public class CoverCacheTest {
  private static final long ID = Long.MAX_VALUE;

  private final Context context =
      InstrumentationRegistry.getInstrumentation().getTargetContext();
  private final File file = new File(context.getCacheDir(), "cover-test.docx");

  @After
  public void clean() {
    file.delete();
    CoverCache.file(context, ID).delete();
  }

  /** The cover of a document whose embedded picture has these colours on the left and right. */
  private Bitmap cover(int left, int right) throws Exception {
    Bitmap picture = Bitmap.createBitmap(60, 80, Bitmap.Config.ARGB_8888);
    for (int y = 0; y < 80; y++)
      for (int x = 0; x < 60; x++) picture.setPixel(x, y, x < 59 ? left : right);
    try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
      zip.putNextEntry(new ZipEntry("docProps/thumbnail.png"));
      picture.compress(Bitmap.CompressFormat.PNG, 100, zip);
      zip.closeEntry();
    }
    Document document = new Document();
    document.id = ID;
    document.format = "docx";
    document.uri = Uri.fromFile(file).toString();
    return CoverCache.load(context, document);
  }

  @Test
  public void pictureOfTheDocumentBecomesItsCover() throws Exception {
    Bitmap cover = cover(Color.WHITE, Color.BLUE);
    assertNotNull(cover);
    assertEquals(60, cover.getWidth());
    assertEquals(80, cover.getHeight());
  }

  @Test
  public void emptyPictureOfTheTemplateIsIgnored() throws Exception {
    assertNull(cover(Color.WHITE, Color.WHITE));
    assertEquals("The answer is remembered", 0, CoverCache.file(context, ID).length());
    assertTrue(CoverCache.file(context, ID).exists());
  }
}
