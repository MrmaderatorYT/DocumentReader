// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader;

import static androidx.test.espresso.Espresso.*;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.*;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;

import android.content.Context;
import android.net.Uri;
import androidx.core.content.FileProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.ccs.documentreader.data.LibraryRepository;
import java.io.*;
import java.util.*;
import org.junit.Test;

public class LibraryUxTest {
  @Test
  public void selectManyAndRemoveOnlyLibraryEntries() throws Exception {
    Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
    assertTrue(c.getPackageName().endsWith(".officeverification"));
    LibraryRepository repository = LibraryRepository.get(c);
    File folder = new File(c.getCacheDir(), "fixtures");
    folder.mkdirs();
    List<File> files = new ArrayList<>();
    List<Long> ids = new ArrayList<>();
    for (int i = 0; i < 3; i++) {
      File file = new File(folder, "UX_TEST_" + i + ".txt");
      try (FileWriter out = new FileWriter(file)) {
        out.write("UI verification document " + i);
      }
      files.add(file);
      Uri uri = FileProvider.getUriForFile(c, c.getPackageName() + ".files", file);
      ids.add(repository.add(uri));
    }
    try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
      onView(withHint("Search the library")).perform(replaceText("UX_TEST"), androidx.test.espresso.action.ViewActions.closeSoftKeyboard());
      Thread.sleep(400);
      onView(withContentDescription("UX_TEST_0.txt")).perform(longClick());
      onView(withText("Selected: 1")).check(matches(isDisplayed()));
      onView(org.hamcrest.Matchers.allOf(withText("All"),isAssignableFrom(com.google.android.material.button.MaterialButton.class))).perform(click());
      onView(withText("Selected: 3")).check(matches(isDisplayed()));
      onView(withText("Remove")).perform(click());
      onView(withId(android.R.id.button1)).perform(click());
      for (int attempt = 0; attempt < 20; attempt++) {
        if (repository.find(ids.get(0)) == null) break;
        Thread.sleep(100);
      }
      for (int i = 0; i < 3; i++) {
        assertNull(repository.find(ids.get(i)));
        assertTrue("Original file must survive library removal", files.get(i).exists());
      }
    } finally {
      for (long id : ids) repository.remove(id);
      for (File file : files) file.delete();
    }
  }
}
