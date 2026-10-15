// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.ccs.documentreader.ui.*;
import com.google.android.material.navigation.NavigationBarView;

public final class MainActivity extends AppCompatActivity {
  public void onCreate(Bundle state) {
    super.onCreate(state);
    setContentView(R.layout.activity_main);
    Views.insets(findViewById(R.id.root));
    NavigationBarView navigation = findViewById(R.id.navigation);
    navigation.setOnItemSelectedListener(
        item -> {
          if (item.getItemId() == R.id.settings)
            getSupportFragmentManager()
                .beginTransaction()
                .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
                .replace(R.id.main, new SettingsFragment())
                .commit();
          else {
            LibraryFragment fragment = new LibraryFragment();
            Bundle args = new Bundle();
            args.putBoolean("favorites", item.getItemId() == R.id.favorites);
            fragment.setArguments(args);
            getSupportFragmentManager()
                .beginTransaction()
                .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
                .replace(R.id.main, fragment)
                .commit();
          }
          return true;
        });
    if (state == null) navigation.setSelectedItemId(R.id.library);
    navigation.setOnItemReselectedListener(item -> {});
  }
}
