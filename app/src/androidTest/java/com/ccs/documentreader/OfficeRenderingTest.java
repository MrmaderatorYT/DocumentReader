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
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

/** Actual Android WebView rendering, using only owned fixtures in a separate verification app. */
public class OfficeRenderingTest {
  private WebView find(View view) {
    if (view instanceof WebView) return (WebView) view;
    if (view instanceof ViewGroup)
      for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
        WebView found = find(((ViewGroup) view).getChildAt(i));
        if (found != null) return found;
      }
    return null;
  }

  private String evaluate(ActivityScenario<ReaderActivity> scenario, String expression)
      throws Exception {
    CountDownLatch latch = new CountDownLatch(1);
    AtomicReference<String> value = new AtomicReference<>();
    scenario.onActivity(
        activity -> {
          WebView web = find(activity.getWindow().getDecorView());
          if (web == null) {
            value.set("null");
            latch.countDown();
          } else
            web.evaluateJavascript(
                expression,
                result -> {
                  value.set(result);
                  latch.countDown();
                });
        });
    assertTrue(latch.await(5, TimeUnit.SECONDS));
    return value.get();
  }

  private void render(String format) throws Exception {
    String fixtureFormat = "docs".equals(format) || "dox".equals(format) ? "docx" : format;
    Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    File folder = new File(context.getCacheDir(), "fixtures");
    folder.mkdirs();
    File file = new File(folder, "layout." + format);
    try (InputStream input =
            InstrumentationRegistry.getInstrumentation()
                .getContext()
                .getAssets()
                .open("office/layout." + fixtureFormat);
        OutputStream output = new FileOutputStream(file)) {
      byte[] buffer = new byte[8192];
      int n;
      while ((n = input.read(buffer)) != -1) output.write(buffer, 0, n);
    }
    Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".files", file);
    Intent intent =
        new Intent(context, ReaderActivity.class)
            .setData(uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    try (ActivityScenario<ReaderActivity> scenario = ActivityScenario.launch(intent)) {
      long deadline = System.currentTimeMillis() + 95000;
      String state = "null";
      while (System.currentTimeMillis() < deadline) {
        state =
            evaluate(
                scenario,
                "JSON.stringify({ready:!!window.officeReady,error:!!window.officeError})");
        if (state.contains("true")) break;
        Thread.sleep(250);
      }
      assertTrue(format + " did not render: " + state, state.contains("ready\\\":true"));
      assertFalse(format + " render failed: " + state, state.contains("error\\\":true"));
      if (!"rtf".equals(format)) {
        String images = "0";
        long imageDeadline = System.currentTimeMillis() + 15000;
        while (System.currentTimeMillis() < imageDeadline) {
          images =
              evaluate(
                  scenario,
                  "(()=>{const roots=[document];for(let i=0;i<roots.length;i++)for(const e of"
                      + " roots[i].querySelectorAll('*'))if(e.shadowRoot)roots.push(e.shadowRoot);return"
                      + " roots.flatMap(r=>[...r.querySelectorAll('img')]).filter(i=>i.complete&&i.naturalWidth>0).length})()");
          if (Integer.parseInt(images) > 0) break;
          Thread.sleep(200);
        }
        assertTrue(format + " image missing: " + images, Integer.parseInt(images) > 0);
      }
      assertEquals("true", evaluate(scenario, "!!window.officeController.getViewState()"));
      SharedPreferences saved =
          context.getSharedPreferences("office-view-state", Context.MODE_PRIVATE);
      long savedDeadline = System.currentTimeMillis() + 5000;
      while (!saved.contains(uri.toString()) && System.currentTimeMillis() < savedDeadline)
        Thread.sleep(100);
      assertTrue(format + " must persist its native view state", saved.contains(uri.toString()));
      scenario.onActivity(
          activity -> {
            WebView web = find(activity.getWindow().getDecorView());
            assertFalse(web.getSettings().getAllowFileAccess());
            assertFalse(web.getSettings().getAllowContentAccess());
            assertTrue(web.getSettings().getBlockNetworkLoads());
          });
    }
  }

  @Test
  public void docxImagesAndLayout() throws Exception {
    render("docx");
  }

  @Test
  public void pptxImagesAndLayout() throws Exception {
    render("pptx");
  }

  @Test
  public void xlsxImagesAndSheets() throws Exception {
    render("xlsx");
  }

  @Test
  public void rtfFormatting() throws Exception {
    render("rtf");
  }

  @Test
  public void docsAliasUsesActualDocxContent() throws Exception {
    render("docs");
  }

  @Test
  public void doxAliasUsesActualDocxContent() throws Exception {
    render("dox");
  }
}
