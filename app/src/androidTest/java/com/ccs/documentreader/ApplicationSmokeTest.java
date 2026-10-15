// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class ApplicationSmokeTest {
  @Test
  public void navigationAndUkrainianSettings() {
    try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
      onView(withId(R.id.navigation)).check(matches(isDisplayed()));
      onView(withId(R.id.settings)).perform(click());
      onView(withText("Тема застосунку")).check(matches(isDisplayed()));
      onView(withId(R.id.favorites)).perform(click());
      onView(withText("Обрані документи")).check(matches(isDisplayed()));
    }
  }
}
