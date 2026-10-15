// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import androidx.appcompat.widget.AppCompatImageView;

public final class ZoomImageView extends AppCompatImageView {
  private final Matrix transform = new Matrix();
  private final ScaleGestureDetector detector;
  private float scale = 1, lastX, lastY;
  private boolean fitted;
  private float fitScale, downX, downY;
  private boolean multiTouch;

  public interface PageSwipe {
    void move(int direction);
  }

  private PageSwipe swipe;

  public void setPageSwipe(PageSwipe value) {
    swipe = value;
  }

  public void fitPage() {
    fitted = false;
    fit();
  }

  public void fitWidth() {
    if (getDrawable() == null) return;
    scale = (float) getWidth() / getDrawable().getIntrinsicWidth();
    transform.reset();
    transform.postScale(scale, scale);
    setImageMatrix(transform);
  }

  public ZoomImageView(Context c) {
    super(c);
    setScaleType(ScaleType.MATRIX);
    setContentDescription("Сторінка документа. Масштабуйте двома пальцями.");
    detector =
        new ScaleGestureDetector(
            c,
            new ScaleGestureDetector.SimpleOnScaleGestureListener() {
              public boolean onScale(ScaleGestureDetector d) {
                float next = Math.max(.25f, Math.min(8, scale * d.getScaleFactor()));
                transform.postScale(next / scale, next / scale, d.getFocusX(), d.getFocusY());
                scale = next;
                setImageMatrix(transform);
                return true;
              }
            });
  }

  protected void onSizeChanged(int w, int h, int ow, int oh) {
    super.onSizeChanged(w, h, ow, oh);
    fit();
  }

  public void setImageBitmap(Bitmap b) {
    super.setImageBitmap(b);
    fitted = false;
    post(this::fit);
  }

  private void fit() {
    if (fitted || getDrawable() == null || getWidth() == 0) return;
    float sx = (float) getWidth() / getDrawable().getIntrinsicWidth(),
        sy = (float) getHeight() / getDrawable().getIntrinsicHeight();
    scale = Math.min(sx, sy);
    fitScale = scale;
    transform.reset();
    transform.postScale(scale, scale);
    transform.postTranslate(
        (getWidth() - getDrawable().getIntrinsicWidth() * scale) / 2,
        (getHeight() - getDrawable().getIntrinsicHeight() * scale) / 2);
    setImageMatrix(transform);
    fitted = true;
  }

  public boolean onTouchEvent(MotionEvent e) {
    detector.onTouchEvent(e);
    if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
      downX = lastX = e.getX();
      downY = lastY = e.getY();
      multiTouch = false;
    } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE
        && !detector.isInProgress()
        && e.getPointerCount() == 1) {
      if (swipe == null || scale > fitScale * 1.03f)
        transform.postTranslate(e.getX() - lastX, e.getY() - lastY);
      setImageMatrix(transform);
      lastX = e.getX();
      lastY = e.getY();
    } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
      float dx = e.getX() - downX, dy = e.getY() - downY;
      if (!multiTouch
          && swipe != null
          && scale <= fitScale * 1.03f
          && Math.abs(dx) > 64 * getResources().getDisplayMetrics().density
          && Math.abs(dx) > Math.abs(dy) * 1.5f) swipe.move(dx < 0 ? 1 : -1);
      else if (!multiTouch && Math.abs(dx) < 12 && Math.abs(dy) < 12) performClick();
    }
    if (e.getPointerCount() > 1) multiTouch = true;
    if (e.getActionMasked() == MotionEvent.ACTION_POINTER_UP || detector.isInProgress()) {
      lastX = e.getX();
      lastY = e.getY();
    }
    return true;
  }

  public boolean performClick() {
    super.performClick();
    return true;
  }
}
