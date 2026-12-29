// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.TextAppearanceSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import com.ccs.documentreader.R;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

public final class SettingsFragment extends Fragment implements Section {
  private static final int MAX_WIDTH = 720;

  private NestedScrollView scroll;

  public SettingsFragment() {
    super(R.layout.fragment_settings);
  }

  @Override
  public void onViewCreated(@NonNull View root, Bundle state) {
    Context c = requireContext();
    scroll = (NestedScrollView) root;
    setUpInsets(root.findViewById(R.id.settings_content));

    MaterialButtonToggleGroup theme = root.findViewById(R.id.theme);
    int mode = AppTheme.mode(c);
    theme.check(
        mode == AppTheme.LIGHT
            ? R.id.theme_light
            : mode == AppTheme.DARK ? R.id.theme_dark : R.id.theme_system);
    theme.addOnButtonCheckedListener(
        (group, id, checked) -> {
          int chosen =
              id == R.id.theme_light
                  ? AppTheme.LIGHT
                  : id == R.id.theme_dark ? AppTheme.DARK : AppTheme.SYSTEM;
          if (checked && chosen != AppTheme.mode(c)) AppTheme.setMode(c, chosen);
        });

    MaterialSwitch dynamic = root.findViewById(R.id.dynamic);
    Views.show(dynamic, AppTheme.dynamicAvailable());
    dynamic.setText(titled(getString(R.string.settings_dynamic), getString(R.string.settings_dynamic_text)));
    dynamic.setChecked(AppTheme.dynamic(c));
    dynamic.setOnCheckedChangeListener(
        (button, checked) -> {
          if (checked == AppTheme.dynamic(c)) return;
          AppTheme.setDynamic(c, checked);
          // Lets the switch finish its movement before the screen is rebuilt.
          button.postDelayed(
              () -> {
                if (isAdded()) requireActivity().recreate();
              },
              180);
        });

    root.findViewById(R.id.access)
        .setOnClickListener(v -> explain(R.string.access_title, R.string.access_text));
    root.findViewById(R.id.formats)
        .setOnClickListener(v -> explain(R.string.settings_formats, R.string.formats_text));
    root.findViewById(R.id.licenses).setOnClickListener(v -> Licenses.show(c));
    ((TextView) root.findViewById(R.id.version))
        .setText(getString(R.string.settings_version, version(c)));
  }

  private void setUpInsets(View content) {
    int margin = getResources().getDimensionPixelSize(R.dimen.screen_margin),
        top = getResources().getDimensionPixelSize(R.dimen.title_top),
        bottom = Views.dp(requireContext(), 24),
        max = Views.dp(requireContext(), MAX_WIDTH);
    boolean rail = getResources().getBoolean(R.bool.navigation_rail);
    ViewCompat.setOnApplyWindowInsetsListener(
        scroll,
        (v, insets) -> {
          Insets bars =
              insets.getInsets(
                  WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
          v.setPadding(0, bars.top, 0, rail ? bars.bottom : 0);
          return insets;
        });
    scroll.addOnLayoutChangeListener(
        (v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
          int side = Math.max(margin, (r - l - max) / 2);
          if (content.getPaddingLeft() != side)
            content.post(() -> content.setPadding(side, top, side, bottom));
        });
  }

  /** A row title with a quieter explanation under it. */
  private CharSequence titled(String title, String text) {
    SpannableStringBuilder both = new SpannableStringBuilder(title).append('\n').append(text);
    both.setSpan(
        new TextAppearanceSpan(requireContext(), R.style.TextAppearance_Chytalnia_Body),
        title.length() + 1,
        both.length(),
        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    return both;
  }

  private void explain(int title, int text) {
    new MaterialAlertDialogBuilder(requireContext())
        .setTitle(title)
        .setMessage(text)
        .setPositiveButton(R.string.got_it, null)
        .show();
  }

  private static String version(Context c) {
    try {
      return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
    } catch (PackageManager.NameNotFoundException impossible) {
      return "";
    }
  }

  @Override
  public void scrollToTop() {
    if (scroll != null) scroll.smoothScrollTo(0, 0);
  }

  @Override
  public void onDestroyView() {
    super.onDestroyView();
    scroll = null;
  }
}
