// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.content.Context;
import android.os.Build;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import androidx.activity.ComponentActivity;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import com.ccs.documentreader.R;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

public final class Views {
  public interface TextResult {
    void accept(String text);
  }

  public static int dp(Context c, float n) {
    return Math.round(n * c.getResources().getDisplayMetrics().density);
  }

  public static int color(Context c, int attr) {
    return MaterialColors.getColor(c, attr, 0xFF22694F);
  }

  /** Draws behind the system bars; every screen pads its own content. */
  public static void edgeToEdge(ComponentActivity activity) {
    EdgeToEdge.enable(activity);
    // The app's own bars already give the buttons a background, so no extra system scrim.
    if (Build.VERSION.SDK_INT >= 29)
      activity.getWindow().setNavigationBarContrastEnforced(false);
  }

  public static void show(View view, boolean visible) {
    view.setVisibility(visible ? View.VISIBLE : View.GONE);
  }

  /** A bottom sheet that opens at once to its full height and leaves the document visible above. */
  public static BottomSheetDialog sheet(Context c, View body) {
    BottomSheetDialog sheet = new BottomSheetDialog(c);
    sheet.setContentView(body);
    sheet.getBehavior().setMaxHeight(c.getResources().getDisplayMetrics().heightPixels * 4 / 5);
    sheet.getBehavior().setSkipCollapsed(true);
    sheet.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
    return sheet;
  }

  /** A dialog with one text field. */
  public static AlertDialog prompt(
      Context c,
      int title,
      String hint,
      String value,
      int inputType,
      int lines,
      int confirm,
      TextResult result) {
    View body = View.inflate(c, R.layout.dialog_text, null);
    ((TextInputLayout) body.findViewById(R.id.field)).setHint(hint);
    EditText input = body.findViewById(R.id.text);
    input.setInputType(inputType);
    input.setMinLines(lines);
    input.setMaxLines(Math.max(lines, 10));
    input.setText(value);
    input.setSelection(input.length());
    AlertDialog dialog =
        new MaterialAlertDialogBuilder(c)
            .setTitle(title)
            .setView(body)
            .setPositiveButton(confirm, (d, which) -> result.accept(input.getText().toString()))
            .setNegativeButton(R.string.cancel, null)
            .create();
    if (lines == 1)
      input.setOnEditorActionListener(
          (TextView v, int action, android.view.KeyEvent event) -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
          });
    dialog
        .getWindow()
        .setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
    dialog.show();
    input.requestFocus();
    return dialog;
  }
}
