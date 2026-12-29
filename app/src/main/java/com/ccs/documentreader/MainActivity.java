// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader;

import android.os.Bundle;
import android.view.View;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.Lifecycle;
import com.ccs.documentreader.ui.LibraryFragment;
import com.ccs.documentreader.ui.Section;
import com.ccs.documentreader.ui.SettingsFragment;
import com.ccs.documentreader.ui.Views;
import com.google.android.material.navigation.NavigationBarView;

public final class MainActivity extends AppCompatActivity {
  private static final int[] SECTIONS = {R.id.library, R.id.favorites, R.id.settings};

  private final OnBackPressedCallback toLibrary =
      new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
          navigation.setSelectedItemId(R.id.library);
        }
      };

  private NavigationBarView navigation;

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    Views.edgeToEdge(this);
    setContentView(R.layout.activity_main);
    navigation = findViewById(R.id.navigation);
    setUpInsets();
    getOnBackPressedDispatcher().addCallback(toLibrary);
    if (state == null) show(R.id.library);
    navigation.setOnItemSelectedListener(
        item -> {
          show(item.getItemId());
          return true;
        });
    navigation.setOnItemReselectedListener(
        item -> {
          Fragment section = section(item.getItemId());
          if (section instanceof Section) ((Section) section).scrollToTop();
        });
  }

  @Override
  protected void onRestoreInstanceState(Bundle state) {
    super.onRestoreInstanceState(state);
    toLibrary.setEnabled(navigation.getSelectedItemId() != R.id.library);
  }

  private Fragment section(int id) {
    return getSupportFragmentManager().findFragmentByTag(tag(id));
  }

  private static String tag(int id) {
    return id == R.id.library ? "library" : id == R.id.favorites ? "favorites" : "settings";
  }

  /** Sections stay in memory, so switching tabs keeps the scroll position and does no new work. */
  private void show(int id) {
    FragmentTransaction change =
        getSupportFragmentManager()
            .beginTransaction()
            .setReorderingAllowed(true)
            .setCustomAnimations(R.anim.section_in, R.anim.section_out);
    for (int other : SECTIONS) {
      Fragment section = section(other);
      if (other == id) {
        if (section == null)
          change.add(
              R.id.main,
              id == R.id.settings
                  ? new SettingsFragment()
                  : LibraryFragment.create(id == R.id.favorites),
              tag(id));
        else change.show(section).setMaxLifecycle(section, Lifecycle.State.RESUMED);
      } else if (section != null)
        change.hide(section).setMaxLifecycle(section, Lifecycle.State.STARTED);
    }
    change.commit();
    toLibrary.setEnabled(id != R.id.library);
  }

  private void setUpInsets() {
    View main = findViewById(R.id.main);
    boolean rail = getResources().getBoolean(R.bool.navigation_rail);
    // The navigation gets its padding below; its own listener would add the same insets again.
    ViewCompat.setOnApplyWindowInsetsListener(navigation, (v, insets) -> insets);
    ViewCompat.setOnApplyWindowInsetsListener(
        findViewById(R.id.root),
        (v, insets) -> {
          Insets bars =
              insets.getInsets(
                  WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
          int keyboard = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
          if (rail) {
            navigation.setPadding(bars.left, bars.top, 0, bars.bottom);
            main.setPadding(0, 0, bars.right, keyboard);
          } else {
            navigation.setPadding(bars.left, 0, bars.right, bars.bottom);
            int covered =
                keyboard == 0 ? 0 : Math.max(0, keyboard - (v.getHeight() - main.getBottom()));
            main.setPadding(bars.left, 0, bars.right, covered);
          }
          return insets;
        });
  }
}
