// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader;

import android.app.Application;
import androidx.appcompat.app.AppCompatDelegate;
import com.google.android.material.color.DynamicColors;

public final class ReaderApplication extends Application {
  public void onCreate() {
    super.onCreate();
    AppCompatDelegate.setDefaultNightMode(
        getSharedPreferences("settings", 0)
            .getInt("theme", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM));
    DynamicColors.applyToActivitiesIfAvailable(this);
  }
}
