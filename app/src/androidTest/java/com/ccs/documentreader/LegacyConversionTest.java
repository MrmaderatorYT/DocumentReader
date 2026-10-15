// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader;

import static org.junit.Assert.*;

import android.content.*;
import android.net.Uri;
import android.view.*;
import android.webkit.WebView;
import androidx.core.content.FileProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.ccs.documentreader.reader.*;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.Test;

public class LegacyConversionTest {
  @Test
  public void binaryDocAndDocsAlias() throws Exception {
    check("docx", "doc", "docs");
  }

  @Test
  public void binaryXlsWithImagesAndSheets() throws Exception {
    check("xlsx", "xls", "xls");
  }

  private WebView web(View v) {
    if (v instanceof WebView) return (WebView) v;
    if (v instanceof ViewGroup)
      for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
        WebView w = web(((ViewGroup) v).getChildAt(i));
        if (w != null) return w;
      }
    return null;
  }

  private void check(String source, String target, String alias) throws Exception {
    Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
    File folder = new File(c.getCacheDir(), "fixtures");
    folder.mkdirs();
    File original = new File(folder, "original." + source);
    try (InputStream in =
            InstrumentationRegistry.getInstrumentation()
                .getContext()
                .getAssets()
                .open("office/layout." + source);
        OutputStream out = new FileOutputStream(original)) {
      byte[] b = new byte[8192];
      int n;
      while ((n = in.read(b)) != -1) out.write(b, 0, n);
    }
    File binary;
    try (ActivityScenario<MainActivity> main = ActivityScenario.launch(MainActivity.class)) {
      AtomicReference<MainActivity> activity = new AtomicReference<>();
      main.onActivity(activity::set);
      binary = LibreOfficeConverter.convert(activity.get(), original, target);
    }
    File input = new File(folder, "binary." + alias);
    assertTrue(binary.renameTo(input));
    Uri uri = FileProvider.getUriForFile(c, c.getPackageName() + ".files", input);
    try (ActivityScenario<ReaderActivity> scenario =
        ActivityScenario.launch(
            new Intent(c, ReaderActivity.class)
                .setData(uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))) {
      boolean rendered = false;
      AtomicReference<String> diagnostic = new AtomicReference<>("not ready");
      for (int attempt = 0; attempt < 150; attempt++) {
        AtomicReference<Boolean> ready = new AtomicReference<>(false);
        CountDownLatch latch = new CountDownLatch(1);
        scenario.onActivity(
            a -> {
              try {
                java.lang.reflect.Field f = ReaderActivity.class.getDeclaredField("renderer");
                f.setAccessible(true);
                Object renderer = f.get(a);
                if (renderer instanceof OfficeDocumentRendererImpl
                    && ((OfficeDocumentRendererImpl) renderer).isReady()) {
                  if (target.equals("doc")) {
                    ready.set(((OfficeDocumentRendererImpl) renderer).pageCount() > 1);
                    latch.countDown();
                  } else {
                    WebView w = web(a.getWindow().getDecorView());
                    if (w == null) latch.countDown();
                    else
                      w.evaluateJavascript(
                          "Boolean(window.officeReady &&"
                              + " document.getElementById('viewer').shadowRoot.querySelectorAll('.sheet-tab').length===2)",
                          r -> {
                            ready.set("true".equals(r));
                            w.evaluateJavascript(
                                "JSON.stringify({ready:window.officeReady,error:window.officeError,tabs:document.getElementById(\"viewer\")?.shadowRoot?.querySelectorAll(\".sheet-tab\").length})",
                                diagnostic::set);
                            latch.countDown();
                          });
                  }
                } else latch.countDown();
              } catch (Exception e) {
                throw new RuntimeException(e);
              }
            });
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        if (ready.get()) {
          rendered = true;
          break;
        }
        Thread.sleep(500);
      }
      assertTrue(
          target + " must render after actual binary conversion: " + diagnostic.get(), rendered);
    }
  }
}
