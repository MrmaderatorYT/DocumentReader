// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.text.LineBreaker;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewOutlineProvider;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.graphics.ColorUtils;
import com.ccs.documentreader.R;
import com.ccs.documentreader.domain.Document;
import com.google.android.material.R.attr;
import java.util.Locale;

/**
 * A document's cover: its own artwork, or a printed-looking one with the title when it has none. One
 * view draws everything, including progress, star and selection, to keep scrolling light.
 */
public final class CoverView extends View {
  private static final float RATIO = 4 / 3f;
  private static final long FADE = 160;

  /** Paper and ink by category, for the light and the dark theme. */
  private static final int[][] LIGHT = {
    {0xFFE7DCC6, 0xFF55411E}, {0xFFCBE3D2, 0xFF1C4A35}, {0xFFE7DCC6, 0xFF55411E},
    {0xFFCCDFE8, 0xFF1B4657}, {0xFFE4D5E8, 0xFF52345C},
  };

  private static final int[][] DARK = {
    {0xFF453A28, 0xFFEBDDC3}, {0xFF264737, 0xFFCDE8D7}, {0xFF453A28, 0xFFEBDDC3},
    {0xFF24434F, 0xFFCBE3ED}, {0xFF43314A, 0xFFEAD7EF},
  };

  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
  private final Rect source = new Rect();
  private final RectF target = new RectF();
  private final boolean dark;
  private final int accent, onAccent, surface, line;
  private final float radius, density;
  private Document document;
  private Bitmap artwork;
  private StaticLayout title;
  private boolean ready, checked;
  private long shownAt;
  private volatile long waitingFor = -1;

  public CoverView(Context c, AttributeSet attrs) {
    super(c, attrs);
    dark =
        (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
    accent = Views.color(c, androidx.appcompat.R.attr.colorPrimary);
    onAccent = Views.color(c, attr.colorOnPrimary);
    surface = Views.color(c, attr.colorSurfaceContainerHigh);
    line = ColorUtils.setAlphaComponent(Views.color(c, attr.colorOnSurface), 30);
    density = getResources().getDisplayMetrics().density;
    radius = 12 * density;
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    setClipToOutline(true);
    setOutlineProvider(
        new ViewOutlineProvider() {
          @Override
          public void getOutline(View view, Outline outline) {
            float corner = view.getWidth() < 72 * density ? 8 * density : radius;
            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), corner);
          }
        });
  }

  /** Shows plain paper until {@link #show} is called for the same document. */
  void waitFor(Document d) {
    set(d, null, false);
    waitingFor = d.id;
  }

  boolean isWaitingFor(long id) {
    return waitingFor == id;
  }

  void show(Document d, Bitmap cover) {
    boolean waited = waitingFor == d.id;
    set(d, cover, true);
    shownAt = waited ? SystemClock.uptimeMillis() : 0;
  }

  private void set(Document d, Bitmap cover, boolean complete) {
    waitingFor = -1;
    document = d;
    artwork = cover;
    title = null;
    ready = complete;
    invalidate();
  }

  void setChecked(boolean value) {
    if (checked == value) return;
    checked = value;
    invalidate();
  }

  @Override
  protected void onMeasure(int widthSpec, int heightSpec) {
    int width = MeasureSpec.getSize(widthSpec);
    setMeasuredDimension(
        width,
        MeasureSpec.getMode(heightSpec) == MeasureSpec.EXACTLY
            ? MeasureSpec.getSize(heightSpec)
            : Math.round(width * RATIO));
  }

  @Override
  protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
    title = null;
  }

  @Override
  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    int w = getWidth(), h = getHeight();
    canvas.drawColor(surface);
    if (document == null || w == 0 || h == 0) return;
    float fade =
        shownAt == 0 ? 1 : Math.min(1, (SystemClock.uptimeMillis() - shownAt) / (float) FADE);
    if (ready) {
      if (artwork != null) drawArtwork(canvas, w, h, fade);
      else drawPrinted(canvas, w, h, fade);
    }
    if (fade < 1) postInvalidateOnAnimation();
    drawProgress(canvas, w, h);
    if (document.favorite) drawStar(canvas, w);
    if (checked) drawCheck(canvas, w, h);
  }

  private void drawArtwork(Canvas canvas, int w, int h, float fade) {
    int alpha = Math.round(255 * fade);
    if (artwork.getWidth() > artwork.getHeight()) {
      // A slide or another wide page is seen as a whole, its own colour goes on around it.
      float height = w * artwork.getHeight() / (float) artwork.getWidth();
      canvas.drawColor(ColorUtils.setAlphaComponent(artwork.getPixel(0, 0), alpha));
      source.set(0, 0, artwork.getWidth(), artwork.getHeight());
      target.set(0, (h - height) / 2, w, (h + height) / 2);
    } else {
      float scale = Math.max(w / (float) artwork.getWidth(), h / (float) artwork.getHeight());
      int width = Math.min(artwork.getWidth(), Math.round(w / scale)),
          height = Math.min(artwork.getHeight(), Math.round(h / scale));
      int left = (artwork.getWidth() - width) / 2;
      // Pages keep their heading, illustrated covers keep their middle.
      int top =
          Document.category(document.format) == Document.BOOKS
              ? (artwork.getHeight() - height) / 2
              : 0;
      source.set(left, top, left + width, top + height);
      target.set(0, 0, w, h);
    }
    paint.setAlpha(alpha);
    canvas.drawBitmap(artwork, source, target, paint);
    paint.setAlpha(255);
    target.set(0, 0, w, h);
    // White pages need an edge on a light background.
    paint.setStyle(Paint.Style.STROKE);
    paint.setStrokeWidth(2 * density);
    paint.setColor(line);
    float corner = w < 72 * density ? 8 * density : radius;
    canvas.drawRoundRect(target, corner, corner, paint);
    paint.setStyle(Paint.Style.FILL);
  }

  /** The way of breaking lines has a new name since Android 10, its value is older. */
  @SuppressLint("InlinedApi")
  private void drawPrinted(Canvas canvas, int w, int h, float fade) {
    int[] colors = (dark ? DARK : LIGHT)[Document.category(document.format)];
    canvas.drawColor(ColorUtils.setAlphaComponent(colors[0], Math.round(255 * fade)));
    int ink = ColorUtils.setAlphaComponent(colors[1], Math.round(255 * fade));
    paint.setColor(ColorUtils.setAlphaComponent(colors[1], Math.round(26 * fade)));
    canvas.drawRect(0, 0, w * .055f, h, paint);
    text.setColor(ink);
    text.setTextLocale(Locale.getDefault());
    String format = document.format.toUpperCase(Locale.ROOT);
    if (w < 88 * density) {
      // Too small for a title: the format is what helps to tell files apart.
      text.setTypeface(Typeface.DEFAULT_BOLD);
      text.setTextSize(w * .24f);
      float width = text.measureText(format), room = w * .78f;
      if (width > room) text.setTextSize(text.getTextSize() * room / width);
      width = text.measureText(format);
      canvas.drawText(format, (w * 1.055f - width) / 2, h / 2f + text.getTextSize() * .35f, text);
      return;
    }
    float left = w * .15f, right = w * .91f;
    text.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
    text.setTextSize(Math.min(w * .115f, 24 * density));
    if (title == null) {
      String name = document.title().replace('_', ' ').trim();
      int width = Math.round(right - left);
      int lines = Math.max(1, (int) (h * .6f / (text.getFontSpacing() * 1.08f)));
      title =
          StaticLayout.Builder.obtain(name, 0, name.length(), text, width)
              .setLineSpacing(0, 1.08f)
              .setIncludePad(false)
              .setMaxLines(lines)
              .setEllipsize(TextUtils.TruncateAt.END)
              .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_FULL)
              .setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
              .build();
    }
    canvas.save();
    canvas.translate(left, h * .12f);
    title.draw(canvas);
    canvas.restore();
    paint.setColor(ColorUtils.setAlphaComponent(colors[1], Math.round(120 * fade)));
    canvas.drawRect(left, h * .83f, left + w * .16f, h * .83f + density, paint);
    text.setTypeface(Typeface.DEFAULT_BOLD);
    text.setTextSize(Math.min(w * .08f, 14 * density));
    canvas.drawText(format, left, h * .92f, text);
    // Restores the paint that the cached title layout shares.
    text.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
    text.setTextSize(Math.min(w * .115f, 24 * density));
  }

  private void drawProgress(Canvas canvas, int w, int h) {
    if (document.progress <= 0) return;
    float height = 4 * density;
    paint.setColor(0x73000000);
    canvas.drawRect(0, h - height, w, h, paint);
    paint.setColor(dark ? accent : ColorUtils.blendARGB(accent, 0xFFFFFFFF, .35f));
    canvas.drawRect(0, h - height, w * document.progress / 100f, h, paint);
  }

  private void drawStar(Canvas canvas, int w) {
    float size = Math.min(24 * density, w * .34f), margin = Math.min(6 * density, w * .06f);
    paint.setColor(0x8C000000);
    canvas.drawCircle(w - margin - size / 2, margin + size / 2, size / 2, paint);
    drawIcon(
        canvas,
        R.drawable.ic_star_filled,
        0xFFFFD873,
        w - margin - size / 2,
        margin + size / 2,
        size * .62f);
  }

  private void drawCheck(Canvas canvas, int w, int h) {
    canvas.drawColor(ColorUtils.setAlphaComponent(accent, 90));
    float size = Math.min(40 * density, w * .6f);
    paint.setColor(accent);
    canvas.drawCircle(w / 2f, h / 2f, size / 2, paint);
    drawIcon(canvas, R.drawable.ic_check, onAccent, w / 2f, h / 2f, size * .62f);
  }

  private void drawIcon(Canvas canvas, int icon, int color, float x, float y, float size) {
    Drawable drawable = AppCompatResources.getDrawable(getContext(), icon);
    if (drawable == null) return;
    drawable.mutate().setTint(color);
    drawable.setBounds(
        Math.round(x - size / 2),
        Math.round(y - size / 2),
        Math.round(x + size / 2),
        Math.round(y + size / 2));
    drawable.draw(canvas);
  }
}
