// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.app.Application;
import android.app.UiModeManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import androidx.annotation.RequiresApi;
import androidx.appcompat.app.AppCompatDelegate;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.DynamicColorsOptions;

/** The light, dark or system look of the whole app and its optional wallpaper colours. */
public final class AppTheme {
  public static final int SYSTEM = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
  public static final int LIGHT = AppCompatDelegate.MODE_NIGHT_NO;
  public static final int DARK = AppCompatDelegate.MODE_NIGHT_YES;

  private static SharedPreferences preferences(Context c) {
    return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
  }

  /** Applies the saved choice before the first screen is created. */
  public static void start(Application app) {
    int mode = mode(app);
    if (Build.VERSION.SDK_INT < 31) AppCompatDelegate.setDefaultNightMode(mode);
    else if (mode != SYSTEM) {
      // Android 12+ remembers the mode by itself, unless it was chosen before an update or restored
      // from a backup. The screen that is being started then takes it from AppCompat.
      if ((mode == DARK) != isNight(app)) AppCompatDelegate.setDefaultNightMode(mode);
      tellSystem(app, mode);
    }
    DynamicColors.applyToActivitiesIfAvailable(
        app,
        new DynamicColorsOptions.Builder()
            .setPrecondition((activity, theme) -> dynamic(activity))
            .build());
  }

  public static boolean isNight(Context c) {
    return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
        == Configuration.UI_MODE_NIGHT_YES;
  }

  public static int mode(Context c) {
    return preferences(c).getInt("theme", SYSTEM);
  }

  public static void setMode(Context c, int mode) {
    preferences(c).edit().putInt("theme", mode).apply();
    if (Build.VERSION.SDK_INT < 31
        || AppCompatDelegate.getDefaultNightMode() != AppCompatDelegate.MODE_NIGHT_UNSPECIFIED)
      AppCompatDelegate.setDefaultNightMode(mode);
    if (Build.VERSION.SDK_INT >= 31) tellSystem(c, mode);
  }

  /** With the mode known to the system, even the launch screen has the right colour. */
  @RequiresApi(31)
  private static void tellSystem(Context c, int mode) {
    ((UiModeManager) c.getSystemService(Context.UI_MODE_SERVICE))
        .setApplicationNightMode(
            mode == LIGHT
                ? UiModeManager.MODE_NIGHT_NO
                : mode == DARK ? UiModeManager.MODE_NIGHT_YES : UiModeManager.MODE_NIGHT_AUTO);
  }

  public static boolean dynamicAvailable() {
    return DynamicColors.isDynamicColorAvailable();
  }

  public static boolean dynamic(Context c) {
    return dynamicAvailable() && preferences(c).getBoolean("dynamic", true);
  }

  public static void setDynamic(Context c, boolean value) {
    preferences(c).edit().putBoolean("dynamic", value).apply();
  }
}
