// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader;

import static org.junit.Assert.*;

import android.content.*;
import android.net.Uri;
import android.view.*;
import androidx.core.content.FileProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.ccs.documentreader.reader.*;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

public class LegacyOfficeTest {
  @Test
  public void realPptConversion() throws Exception {
    Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    String source = InstrumentationRegistry.getArguments().getString("legacyInput");
    org.junit.Assume.assumeTrue(
        source != null); // Personal documents are never bundled with the test APK.
    File folder = new File(context.getCacheDir(), "fixtures");
    folder.mkdirs();
    File input = new File(folder, "real.ppt");
    try (InputStream in = new FileInputStream(source);
        OutputStream out = new FileOutputStream(input)) {
      byte[] bytes = new byte[8192];
      int n;
      while ((n = in.read(bytes)) != -1) out.write(bytes, 0, n);
    }
    Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".files", input);
    Intent intent =
        new Intent(context, ReaderActivity.class)
            .setData(uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    try (ActivityScenario<ReaderActivity> scenario = ActivityScenario.launch(intent)) {
      boolean ready = false;
      for (int i = 0; i < 120; i++) {
        AtomicReference<Boolean> value = new AtomicReference<>(false);
        scenario.onActivity(
            a -> {
              try {
                java.lang.reflect.Field f = ReaderActivity.class.getDeclaredField("renderer");
                f.setAccessible(true);
                Object r = f.get(a);
                if (r instanceof OfficeDocumentRendererImpl)
                  value.set(
                      ((OfficeDocumentRendererImpl) r).isFixedLayout()
                          && ((OfficeDocumentRendererImpl) r).pageCount() > 1);
              } catch (Exception e) {
                throw new RuntimeException(e);
              }
            });
        if (value.get()) {
          ready = true;
          break;
        }
        Thread.sleep(500);
      }
      assertTrue("LibreOffice must render the real binary PPT as multiple pages", ready);
    }
  }
}
