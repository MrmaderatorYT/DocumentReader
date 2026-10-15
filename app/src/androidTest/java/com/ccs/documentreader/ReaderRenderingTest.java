// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader;

import static org.junit.Assert.*;

import android.content.*;
import android.net.Uri;
import android.view.*;
import android.webkit.WebView;
import androidx.core.content.FileProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.*;
import java.util.zip.*;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class ReaderRenderingTest {
  @Test
  public void fb2DisplaysDocumentText() throws Exception {
    assertRendered(
        "rendering.fb2",
        "<FictionBook xmlns='http://www.gribuser.ru/xml/fictionbook/2.0'><body><section><p>Видимий текст документа</p></section></body></FictionBook>"
            .getBytes(StandardCharsets.UTF_8));
  }

  @Test
  public void epubXhtmlDisplaysDocumentText() throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
      entry(
          zip,
          "META-INF/container.xml",
          "<container><rootfiles><rootfile full-path='OPS/book.opf'/></rootfiles></container>");
      entry(
          zip,
          "OPS/book.opf",
          "<package><manifest><item id='chapter' href='chapter.xhtml'/></manifest><spine><itemref"
              + " idref='chapter'/></spine></package>");
      entry(
          zip,
          "OPS/chapter.xhtml",
          "<html"
              + " xmlns='http://www.w3.org/1999/xhtml'><head><title>Книга</title></head><body><p>Видимий"
              + " текст документа</p></body></html>");
    }
    assertRendered("rendering.epub", bytes.toByteArray());
  }

  private void entry(ZipOutputStream zip, String name, String text) throws Exception {
    zip.putNextEntry(new ZipEntry(name));
    zip.write(text.getBytes(StandardCharsets.UTF_8));
    zip.closeEntry();
  }

  private void assertRendered(String filename, byte[] bytes) throws Exception {
    Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    File folder = new File(context.getCacheDir(), "fixtures");
    folder.mkdirs();
    File file = new File(folder, filename);
    try (FileOutputStream output = new FileOutputStream(file)) {
      output.write(bytes);
    }
    Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".files", file);
    try (ActivityScenario<ReaderActivity> scenario =
        ActivityScenario.launch(new Intent(context, ReaderActivity.class).setData(uri))) {
      AtomicReference<String> text = new AtomicReference<>("");
      AtomicReference<String> detail = new AtomicReference<>("");
      AtomicBoolean inspected = new AtomicBoolean(false);
      long deadline = android.os.SystemClock.uptimeMillis() + 10000;
      while (android.os.SystemClock.uptimeMillis() < deadline
          && !text.get().contains("Видимий текст документа")) {
        scenario.onActivity(
            a -> {
              WebView web = find(a.getWindow().getDecorView());
              if (web != null) {
                detail.set(
                    "url="
                        + web.getUrl()
                        + ", progress="
                        + web.getProgress()
                        + ", contentHeight="
                        + web.getContentHeight()
                        + ", alpha="
                        + web.getAlpha());
                if (web.getProgress() == 100
                    && web.getContentHeight() > 0
                    && web.getAlpha() >= .99f) {
                  if (inspected.compareAndSet(false, true)) {
                    assertFalse(
                        "Document scripts must be disabled",
                        web.getSettings()
                            .getJavaScriptEnabled()); /* Only this script-free fixture enables JS so the test can inspect its DOM. */
                    web.getSettings().setJavaScriptEnabled(true);
                  }
                  web.evaluateJavascript(
                      "document.body.innerText", value -> text.set(value == null ? "" : value));
                }
              }
            });
        android.os.SystemClock.sleep(100);
      }
      assertTrue(
          filename + ": " + text.get() + ", " + detail.get(),
          text.get().contains("Видимий текст документа"));
      scenario.onActivity(
          a -> {
            WebView web = find(a.getWindow().getDecorView());
            assertNotNull(web);
            assertEquals(1f, web.getAlpha(), 0.01f);
            assertTrue(web.getWidth() > 0 && web.getHeight() > 0);
          });
    }
  }

  private WebView find(View view) {
    if (view instanceof WebView) return (WebView) view;
    if (view instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) view;
      for (int i = 0; i < group.getChildCount(); i++) {
        WebView found = find(group.getChildAt(i));
        if (found != null) return found;
      }
    }
    return null;
  }
}
