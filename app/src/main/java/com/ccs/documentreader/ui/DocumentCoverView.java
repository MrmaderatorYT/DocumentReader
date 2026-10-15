// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import com.ccs.documentreader.domain.Document;
import java.util.Locale;

/** A readable cover for documents without artwork, rather than an empty thumbnail. */
public final class DocumentCoverView extends View {
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Document document;

  public DocumentCoverView(Context c, Document d) {
    super(c);
    document = d;
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  }

  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    float w = getWidth(), h = getHeight();
    int base =
        document.format.equals("pdf")
            ? 0xFFF0C8AE
            : document.format.matches("json|ya?ml|csv|xlsx?")
                ? 0xFFB8CBDF
                : document.format.matches("cb[rz]") ? 0xFFCABAD9 : 0xFFA9CCB6;
    paint.setShader(
        new LinearGradient(0, 0, w, h, base, blend(base, 0xFFF5EEE1, .25f), Shader.TileMode.CLAMP));
    canvas.drawRect(0, 0, w, h, paint);
    paint.setShader(null);
    paint.setColor(0x16354735);
    canvas.drawCircle(w * .92f, h * .1f, w * .75f, paint);
    paint.setColor(0x11354735);
    canvas.drawCircle(w * .15f, h * .95f, w * .6f, paint);
    paint.setColor(0x20354735);
    canvas.drawRect(0, 0, Views.dp(getContext(), 9), h, paint);
    paint.setColor(0xFF294638);
    paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    paint.setTextSize(Views.dp(getContext(), 12));
    canvas.drawText(document.format.toUpperCase(Locale.ROOT), w * .14f, h * .24f, paint);
    paint.setColor(0x99294638);
    paint.setStrokeWidth(Views.dp(getContext(), 1));
    canvas.drawLine(w * .14f, h * .31f, w * .5f, h * .31f, paint);
    paint.setTypeface(Typeface.create("serif", Typeface.NORMAL));
    paint.setTextSize(Math.min(w * .21f, Views.dp(getContext(), 38)));
    String name = document.name.trim();
    String initial =
        name.isEmpty()
            ? "Ч"
            : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
    canvas.drawText(initial, w * .14f, h * .72f, paint);
  }

  private int blend(int a, int b, float f) {
    return Color.rgb(
        (int) (Color.red(a) * (1 - f) + Color.red(b) * f),
        (int) (Color.green(a) * (1 - f) + Color.green(b) * f),
        (int) (Color.blue(a) * (1 - f) + Color.blue(b) * f));
  }
}
