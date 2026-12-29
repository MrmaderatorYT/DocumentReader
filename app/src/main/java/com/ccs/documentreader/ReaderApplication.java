// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader;

import android.app.Application;
import android.content.ComponentCallbacks2;
import android.os.Build;
import com.ccs.documentreader.reader.SafeFiles;
import com.ccs.documentreader.ui.AppTheme;
import com.ccs.documentreader.ui.CoverLoader;

public final class ReaderApplication extends Application {
  @Override
  public void onCreate() {
    super.onCreate();
    // The ":office" process only converts files, so it needs neither themes nor clean-up.
    if (Build.VERSION.SDK_INT >= 28 && !getPackageName().equals(getProcessName())) return;
    AppTheme.start(this);
    long started = System.currentTimeMillis();
    new Thread(() -> SafeFiles.deleteLeftovers(this, started), "leftovers").start();
  }

  @Override
  public void onTrimMemory(int level) {
    super.onTrimMemory(level);
    if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) CoverLoader.trim();
  }
}
