// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.SystemClock;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.webkit.WebView;

/** Shows one chapter of a text: knows how far it has been read and tells taps from scrolling. */
@SuppressLint("ViewConstructor")
final class ChapterView extends WebView {
  interface Listener {
    void tapped();

    void scrolled(int distance);
  }

  /** Scrolling that starts after such a pause, in milliseconds, is a new movement. */
  private static final int PAUSE = 200;

  private final GestureDetector taps;
  private Listener listener;
  private long moved;
  private float before;

  ChapterView(Context c) {
    super(c);
    taps =
        new GestureDetector(
            c,
            new GestureDetector.SimpleOnGestureListener() {
              @Override
              public boolean onSingleTapConfirmed(MotionEvent e) {
                int target = getHitTestResult().getType();
                if (listener != null
                    && target != HitTestResult.SRC_ANCHOR_TYPE
                    && target != HitTestResult.SRC_IMAGE_ANCHOR_TYPE) listener.tapped();
                return false;
              }
            });
  }

  void setListener(Listener value) {
    listener = value;
  }

  private int range() {
    return Math.max(0, computeVerticalScrollRange() - getHeight());
  }

  /** From 0 at the beginning to 1 at the end; a chapter that fits the screen has been read. */
  float progress() {
    int range = range();
    return range == 0 ? 1 : Math.max(0, Math.min(1, getScrollY() / (float) range));
  }

  float place() {
    return range() == 0 ? 0 : progress();
  }

  /** The place that the last movement started from, such as the one with the link just followed. */
  float before() {
    return before;
  }

  void scrollToPlace(float place) {
    scrollTo(0, Math.round(range() * place));
  }

  /** How much of the chapter one screen shows. */
  float screen() {
    return getHeight() / (float) Math.max(1, range());
  }

  @Override
  @SuppressLint("ClickableViewAccessibility")
  public boolean onTouchEvent(MotionEvent event) {
    if (event.getActionMasked() == MotionEvent.ACTION_DOWN) before = place();
    taps.onTouchEvent(event);
    return super.onTouchEvent(event);
  }

  @Override
  protected void onScrollChanged(int l, int t, int oldL, int oldT) {
    super.onScrollChanged(l, t, oldL, oldT);
    long now = SystemClock.uptimeMillis();
    if (now - moved > PAUSE) before = Math.max(0, Math.min(1, oldT / (float) Math.max(1, range())));
    moved = now;
    if (listener != null) listener.scrolled(t - oldT);
  }
}
