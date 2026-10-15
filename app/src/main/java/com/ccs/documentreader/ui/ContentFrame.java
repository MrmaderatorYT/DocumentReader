// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

/** Keeps reading and browsing comfortable on wide screens without fixed device sizes. */
public final class ContentFrame extends FrameLayout {
  private final int maximum;

  public ContentFrame(Context context, int maximumDp) {
    super(context);
    maximum = Views.dp(context, maximumDp);
  }

  protected void onMeasure(int widthSpec, int heightSpec) {
    int width =
        Math.min(maximum, MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight());
    for (int i = 0; i < getChildCount(); i++) {
      View child = getChildAt(i);
      LayoutParams params = (LayoutParams) child.getLayoutParams();
      params.width = Math.max(0, width);
      params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
    }
    super.onMeasure(widthSpec, heightSpec);
  }
}
