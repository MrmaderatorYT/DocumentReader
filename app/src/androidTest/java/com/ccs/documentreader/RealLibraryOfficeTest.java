// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader;

import static org.junit.Assert.*;

import android.content.*;
import android.net.Uri;
import android.view.*;
import android.widget.TextView;
import androidx.core.content.FileProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.ccs.documentreader.reader.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Assume;
import org.junit.Test;

/** Opt-in real-document regression. Documents remain outside project/test APK assets. */
public class RealLibraryOfficeTest {
  private String labels(View view) {
    StringBuilder text = new StringBuilder();
    if (view instanceof TextView) text.append(((TextView) view).getText()).append(" ");
    if (view instanceof ViewGroup)
      for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++)
        text.append(labels(((ViewGroup) view).getChildAt(i)));
    return text.toString();
  }

  @Test
  public void officeFilesFromAuthorizedFolder() throws Exception {
    String folder = InstrumentationRegistry.getArguments().getString("officeInputFolder");
    Assume.assumeTrue(folder != null);
    Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
    assertTrue(c.getPackageName().endsWith(".officeverification"));
    File[] sources = new File(folder).listFiles(f -> f.getName().matches(".*\\.(ppt|pptx)"));
    assertNotNull(sources);
    assertTrue(sources.length > 0);
    Arrays.sort(sources);
    File cache = new File(c.getCacheDir(), "fixtures");
    cache.mkdirs();
    int passed = 0;
    for (File source : sources) {
      File input = new File(cache, source.getName());
      try (InputStream in = new FileInputStream(source);
          OutputStream out = new FileOutputStream(input)) {
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) != -1) out.write(b, 0, n);
      }
      Uri uri = FileProvider.getUriForFile(c, c.getPackageName() + ".files", input);
      try (ActivityScenario<ReaderActivity> scenario =
          ActivityScenario.launch(
              new Intent(c, ReaderActivity.class)
                  .setData(uri)
                  .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))) {
        boolean ready = false;
        AtomicReference<String> diagnostic = new AtomicReference<>("no diagnostic");
        AtomicReference<OfficeDocumentRendererImpl> renderer = new AtomicReference<>();
        for (int i = 0; i < 420; i++) {
          scenario.onActivity(
              a -> {
                diagnostic.set(labels(a.getWindow().getDecorView()));
                try {
                  java.lang.reflect.Field f = ReaderActivity.class.getDeclaredField("renderer"),
                      loading = ReaderActivity.class.getDeclaredField("loading"),
                      view = ReaderActivity.class.getDeclaredField("current");
                  f.setAccessible(true);
                  loading.setAccessible(true);
                  view.setAccessible(true);
                  Object r = f.get(a);
                  if (!loading.getBoolean(a)
                      && view.get(a) != null
                      && r instanceof OfficeDocumentRendererImpl
                      && ((OfficeDocumentRendererImpl) r).isReady())
                    renderer.set((OfficeDocumentRendererImpl) r);
                } catch (Exception e) {
                  throw new RuntimeException(e);
                }
              });
          if (renderer.get() != null) {
            ready = true;
            break;
          }
          if (diagnostic.get().contains("Документ недоступний")) break;
          Thread.sleep(500);
        }
        assertTrue(
            "Real Office document " + (passed + 1) + " must render: " + diagnostic.get(), ready);
        OfficeDocumentRendererImpl r = renderer.get();
        if (r.isFixedLayout()) {
          assertTrue(r.pageCount() > 0);
          android.graphics.Bitmap first = r.thumbnail(0);
          assertNotNull(first);
          boolean ink = false;
          for (int y = 0; y < first.getHeight() && !ink; y += 2)
            for (int x = 0; x < first.getWidth(); x += 2) {
              int pixel = first.getPixel(x, y);
              if (android.graphics.Color.alpha(pixel) > 0
                  && (android.graphics.Color.red(pixel) < 240
                      || android.graphics.Color.green(pixel) < 240
                      || android.graphics.Color.blue(pixel) < 240)) {
                ink = true;
                break;
              }
            }
          first.recycle();
          assertTrue("Rendered first page must contain visible content", ink);
          android.graphics.Bitmap last = r.thumbnail(r.pageCount() - 1);
          assertNotNull(last);
          assertTrue(last.getWidth() > 0 && last.getHeight() > 0);
          last.recycle();
        }
      }
      com.ccs.documentreader.data.LibraryRepository repository =
          com.ccs.documentreader.data.LibraryRepository.get(c);
      for (com.ccs.documentreader.domain.Document d : repository.list())
        if (d.uri.equals(uri.toString())) repository.remove(d.id);
      input.delete();
      passed++;
      android.util.Log.i(
          "RealOfficeVerification", "REAL_OFFICE_PASS " + passed + " / " + sources.length);
    }
  }
}
