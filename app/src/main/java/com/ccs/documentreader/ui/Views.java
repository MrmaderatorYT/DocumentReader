// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import androidx.core.view.*;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;

public final class Views {
  public static int dp(Context c, int n) {
    return Math.round(n * c.getResources().getDisplayMetrics().density);
  }

  public static int color(Context c, int attr) {
    return MaterialColors.getColor(c, attr, 0xFF22694F);
  }

  public static LinearLayout column(Context c) {
    LinearLayout l = new LinearLayout(c);
    l.setOrientation(LinearLayout.VERTICAL);
    l.setPadding(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 8));
    return l;
  }

  public static MaterialButton button(Context c, String text) {
    MaterialButton b = new MaterialButton(c);
    b.setText(text);
    b.setAllCaps(false);
    b.setCornerRadius(dp(c, 14));
    b.setMinimumHeight(dp(c, 48));
    return b;
  }

  public static MaterialButton textButton(Context c, String text) {
    MaterialButton b = new MaterialButton(c);
    b.setBackgroundTintList(ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
    b.setTextColor(color(c, androidx.appcompat.R.attr.colorPrimary));
    b.setIconTint(ColorStateList.valueOf(color(c, androidx.appcompat.R.attr.colorPrimary)));
    b.setStrokeWidth(0);
    b.setText(text);
    b.setAllCaps(false);
    b.setMinimumHeight(dp(c, 48));
    return b;
  }

  public static MaterialButton iconButton(Context c, int icon, String description) {
    MaterialButton b = textButton(c, "");
    b.setIconResource(icon);
    int iconColor = color(c, com.google.android.material.R.attr.colorOnSurfaceVariant);
    b.setIconTint(
        new ColorStateList(
            new int[][] {{android.R.attr.state_enabled}, {}},
            new int[] {
              iconColor, androidx.core.graphics.ColorUtils.setAlphaComponent(iconColor, 90)
            }));
    b.setIconSize(dp(c, 22));
    b.setIconPadding(0);
    b.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
    b.setPadding(dp(c, 12), 0, dp(c, 12), 0);
    b.setMinWidth(0);
    b.setMinimumWidth(0);
    b.setInsetTop(0);
    b.setInsetBottom(0);
    b.setContentDescription(description);
    return b;
  }

  public static TextView text(Context c, String s, int size) {
    TextView t = label(c, s, size, false);
    t.setPadding(0, dp(c, 8), 0, dp(c, 8));
    return t;
  }

  public static TextView label(Context c, String s, int size, boolean bold) {
    TextView t = new TextView(c);
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(color(c, com.google.android.material.R.attr.colorOnSurface));
    t.setFontFeatureSettings("kern");
    if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    return t;
  }

  public static TextView secondary(Context c, String text, int size) {
    TextView t = label(c, text, size, false);
    t.setTextColor(color(c, com.google.android.material.R.attr.colorOnSurfaceVariant));
    return t;
  }

  public static GradientDrawable rounded(Context c, int color, int radius) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(c, radius));
    return d;
  }

  public static MaterialCardView card(Context c) {
    MaterialCardView card = new MaterialCardView(c);
    card.setRadius(dp(c, 20));
    card.setCardElevation(0);
    card.setCardBackgroundColor(
        color(c, com.google.android.material.R.attr.colorSurfaceContainerLow));
    card.setStrokeWidth(dp(c, 1));
    card.setStrokeColor(color(c, com.google.android.material.R.attr.colorOutlineVariant));
    return card;
  }

  public static void gap(LinearLayout l, int dp) {
    View spacer = new View(l.getContext());
    l.addView(spacer, new LinearLayout.LayoutParams(1, dp(l.getContext(), dp)));
  }

  public static void insets(View v) {
    ViewCompat.setOnApplyWindowInsetsListener(
        v,
        (view, i) -> {
          androidx.core.graphics.Insets b =
              i.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
          view.setPadding(b.left, b.top, b.right, b.bottom);
          return i;
        });
  }
}
