// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.core.content.FileProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.material.appbar.MaterialToolbar;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
import org.hamcrest.Matcher;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class ReaderFailureTest {
  @Test
  public void drmErrorDisablesReaderActionsAndSurvivesRotation() throws Exception {
    Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    File folder = new File(context.getCacheDir(), "fixtures");
    folder.mkdirs();
    File file = new File(folder, "locked.epub");
    try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
      zip.putNextEntry(new ZipEntry("META-INF/rights.xml"));
      zip.write("<rights/>".getBytes(StandardCharsets.UTF_8));
      zip.closeEntry();
    }
    Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".files", file);
    Intent intent =
        new Intent(context, ReaderActivity.class)
            .setData(uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    try (ActivityScenario<ReaderActivity> scenario = ActivityScenario.launch(intent)) {
      awaitError();
      onView(withText("До бібліотеки")).check(matches(isDisplayed()));
      scenario.onActivity(activity -> assertNoReaderActions(activity.getWindow().getDecorView()));
      scenario.recreate();
      awaitError();
      scenario.onActivity(activity -> assertNoReaderActions(activity.getWindow().getDecorView()));
    }
  }

  private void awaitError() {
    onView(isRoot())
        .perform(
            new ViewAction() {
              public Matcher<View> getConstraints() {
                return isRoot();
              }

              public String getDescription() {
                return "wait for DRM error panel";
              }

              public void perform(UiController controller, View root) {
                long deadline = SystemClock.uptimeMillis() + 10000;
                while (!contains(root, "Документ недоступний")) {
                  if (SystemClock.uptimeMillis() > deadline)
                    throw new AssertionError("Reader did not display DRM error");
                  controller.loopMainThreadForAtLeast(50);
                }
              }
            });
  }

  private boolean contains(View view, String text) {
    if (view instanceof TextView && text.contentEquals(((TextView) view).getText())) return true;
    if (view instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) view;
      for (int i = 0; i < group.getChildCount(); i++)
        if (contains(group.getChildAt(i), text)) return true;
    }
    return false;
  }

  private void assertNoReaderActions(View view) {
    if (view instanceof MaterialToolbar) assertEquals(0, ((MaterialToolbar) view).getMenu().size());
    if (view instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) view;
      for (int i = 0; i < group.getChildCount(); i++) assertNoReaderActions(group.getChildAt(i));
    }
  }
}
