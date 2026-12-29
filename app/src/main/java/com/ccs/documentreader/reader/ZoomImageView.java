// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.OverScroller;

/**
 * One page that can be zoomed and dragged. After zooming, the visible part is requested again in
 * full sharpness. Sideways drags that the page does not need are left to the pager around it.
 */
public final class ZoomImageView extends View {
  public interface Listener {
    void tapped();

    /** Asks for a sharp picture of a part of the page, given in fractions of the page. */
    void needsDetail(RectF part, int width, int height);
  }

  private static final float MAX_ZOOM = 8, DOUBLE_TAP_ZOOM = 2.5f;

  private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
  private final RectF page = new RectF(), detailPart = new RectF(), detailPlace = new RectF();
  private final GestureDetector gestures;
  private final ScaleGestureDetector scaler;
  private final OverScroller scroller;
  private final int slop;
  private final Runnable askDetail = this::askDetail;
  private Bitmap bitmap, detail;
  private Listener listener;
  private ValueAnimator animation;
  private int coveredTop, coveredBottom;
  private float zoom = 1, downX, downY, focusX, focusY;
  private boolean fitWidth, startedAtLeft, startedAtRight, scaled;

  public ZoomImageView(Context c) {
    super(c);
    slop = ViewConfiguration.get(c).getScaledTouchSlop();
    scroller = new OverScroller(c);
    gestures = new GestureDetector(c, new Gestures());
    scaler = new ScaleGestureDetector(c, new Scaling());
  }

  public void setListener(Listener value) {
    listener = value;
  }

  /** Changes the colours of the page, for example to light text on dark paper. */
  public void setColors(ColorFilter filter) {
    paint.setColorFilter(filter);
    invalidate();
  }

  public void setPage(Bitmap value) {
    stop();
    bitmap = value;
    detail = null;
    rest(false);
  }

  /** The bars cover these strips; the page rests between them. */
  public void setCovered(int top, int bottom, boolean animate) {
    if (coveredTop == top && coveredBottom == bottom) return;
    boolean laidOut = bitmap != null && getWidth() > 0,
        resting = isResting(),
        atTop = page.top >= coveredTop - 2;
    float before = laidOut ? fitScale() : 1;
    coveredTop = top;
    coveredBottom = bottom;
    if (!laidOut) return;
    // A zoomed page keeps its size and place, a resting one uses the new room.
    float next = resting ? restZoom() : Math.max(1, zoom * before / fitScale());
    if (animate) animateTo(next, page.left, atTop ? top : page.top);
    else place(next, page.left, atTop ? top : page.top);
  }

  public void setFitWidth(boolean value, boolean animate) {
    fitWidth = value;
    rest(animate);
  }

  public void setDetail(Bitmap value, RectF part) {
    detail = value;
    detailPart.set(part);
    invalidate();
  }

  private float freeHeight() {
    return Math.max(1, getHeight() - coveredTop - coveredBottom);
  }

  private float fitScale() {
    return Math.min(
        getWidth() / (float) bitmap.getWidth(), freeHeight() / bitmap.getHeight());
  }

  private float widthZoom() {
    return Math.min(MAX_ZOOM, getWidth() / (bitmap.getWidth() * fitScale()));
  }

  private float restZoom() {
    return fitWidth ? widthZoom() : 1;
  }

  private boolean isResting() {
    return bitmap == null || getWidth() == 0 || Math.abs(zoom - restZoom()) < .02f;
  }

  private void rest(boolean animate) {
    if (bitmap == null || getWidth() == 0) return;
    float target = restZoom(),
        width = bitmap.getWidth() * fitScale() * target,
        left = (getWidth() - width) / 2;
    if (animate) animateTo(target, left, coveredTop);
    else place(target, left, coveredTop);
  }

  /** Moves the page and keeps it on the screen. */
  private void place(float newZoom, float left, float top) {
    if (bitmap == null || getWidth() == 0) return;
    zoom = newZoom;
    page.set(bounded(newZoom, left, top));
    invalidate();
    removeCallbacks(askDetail);
    postDelayed(askDetail, 140);
  }

  private RectF bounded(float newZoom, float left, float top) {
    float scale = fitScale() * newZoom,
        width = bitmap.getWidth() * scale,
        height = bitmap.getHeight() * scale;
    float x =
        width <= getWidth() + 1
            ? (getWidth() - width) / 2
            : Math.min(0, Math.max(getWidth() - width, left));
    float lowest = getHeight() - coveredBottom - height;
    float y =
        height <= freeHeight() + 1
            // In the middle of the screen, unless a bar would cover it there.
            ? Math.max(coveredTop, Math.min((getHeight() - height) / 2, lowest))
            : Math.min(coveredTop, Math.max(lowest, top));
    return new RectF(x, y, x + width, y + height);
  }

  private void animateTo(float targetZoom, float left, float top) {
    stop();
    float fromZoom = zoom;
    RectF from = new RectF(page), to = bounded(targetZoom, left, top);
    if (from.isEmpty()) {
      place(targetZoom, left, top);
      return;
    }
    animation = ValueAnimator.ofFloat(0, 1).setDuration(220);
    animation.setInterpolator(new DecelerateInterpolator(1.6f));
    animation.addUpdateListener(
        a -> {
          float t = (float) a.getAnimatedValue();
          zoom = fromZoom + (targetZoom - fromZoom) * t;
          page.set(
              from.left + (to.left - from.left) * t,
              from.top + (to.top - from.top) * t,
              from.right + (to.right - from.right) * t,
              from.bottom + (to.bottom - from.bottom) * t);
          invalidate();
          if (t == 1) place(targetZoom, to.left, to.top);
        });
    animation.start();
  }

  private void stop() {
    scroller.forceFinished(true);
    if (animation != null) animation.cancel();
    animation = null;
  }

  private void askDetail() {
    if (bitmap == null || listener == null) return;
    if (page.width() <= bitmap.getWidth() * 1.1f) {
      detail = null;
      invalidate();
      return;
    }
    RectF visible = new RectF(page);
    if (!visible.intersect(0, 0, getWidth(), getHeight())) return;
    listener.needsDetail(
        new RectF(
            (visible.left - page.left) / page.width(),
            (visible.top - page.top) / page.height(),
            (visible.right - page.left) / page.width(),
            (visible.bottom - page.top) / page.height()),
        Math.max(1, Math.round(visible.width())),
        Math.max(1, Math.round(visible.height())));
  }

  @Override
  protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
    stop();
    detail = null;
    rest(false);
  }

  @Override
  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    if (bitmap == null) return;
    canvas.drawBitmap(bitmap, null, page, paint);
    if (detail == null) return;
    detailPlace.set(
        page.left + detailPart.left * page.width(),
        page.top + detailPart.top * page.height(),
        page.left + detailPart.right * page.width(),
        page.top + detailPart.bottom * page.height());
    canvas.drawBitmap(detail, null, detailPlace, paint);
  }

  @Override
  public void computeScroll() {
    if (!scroller.computeScrollOffset()) return;
    place(zoom, scroller.getCurrX(), scroller.getCurrY());
    postInvalidateOnAnimation();
  }

  private boolean canPan() {
    return page.width() > getWidth() + 1 || page.height() > freeHeight() + 1;
  }

  @Override
  @SuppressWarnings("ClickableViewAccessibility") // Taps are reported by the gesture detector.
  public boolean onTouchEvent(MotionEvent e) {
    if (bitmap != null) scaler.onTouchEvent(e);
    gestures.onTouchEvent(e);
    switch (e.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        downX = e.getX();
        downY = e.getY();
        startedAtLeft = page.left >= -1;
        startedAtRight = page.right <= getWidth() + 1;
        scaled = false;
        getParent().requestDisallowInterceptTouchEvent(canPan());
        break;
      case MotionEvent.ACTION_POINTER_DOWN:
        getParent().requestDisallowInterceptTouchEvent(true);
        break;
      case MotionEvent.ACTION_MOVE:
        float dx = e.getX() - downX, dy = e.getY() - downY;
        // A drag that began at the edge and goes further turns the page.
        if (e.getPointerCount() == 1
            && !scaled
            && Math.abs(dx) > slop
            && Math.abs(dx) > Math.abs(dy) * 1.5f
            && (dx > 0 ? startedAtLeft : startedAtRight))
          getParent().requestDisallowInterceptTouchEvent(false);
        break;
      default:
        break;
    }
    return true;
  }

  @Override
  public boolean performClick() {
    super.performClick();
    if (listener != null) listener.tapped();
    return true;
  }

  private final class Scaling extends ScaleGestureDetector.SimpleOnScaleGestureListener {
    @Override
    public boolean onScaleBegin(ScaleGestureDetector d) {
      stop();
      scaled = true;
      focusX = d.getFocusX();
      focusY = d.getFocusY();
      getParent().requestDisallowInterceptTouchEvent(true);
      return true;
    }

    @Override
    public boolean onScale(ScaleGestureDetector d) {
      float next = Math.max(1, Math.min(MAX_ZOOM, zoom * d.getScaleFactor())), by = next / zoom;
      // The point between the fingers stays between the fingers.
      float left = d.getFocusX() - (focusX - page.left) * by,
          top = d.getFocusY() - (focusY - page.top) * by;
      focusX = d.getFocusX();
      focusY = d.getFocusY();
      place(next, left, top);
      return true;
    }
  }

  private final class Gestures extends GestureDetector.SimpleOnGestureListener {
    @Override
    public boolean onDown(MotionEvent e) {
      boolean moving = animation != null;
      stop();
      if (moving) place(zoom, page.left, page.top);
      return true;
    }

    @Override
    public boolean onSingleTapConfirmed(MotionEvent e) {
      return performClick();
    }

    @Override
    public boolean onDoubleTapEvent(MotionEvent e) {
      if (e.getActionMasked() != MotionEvent.ACTION_UP || bitmap == null || scaled) return true;
      if (zoom > restZoom() * 1.05f) {
        rest(true);
        return true;
      }
      float width = widthZoom(),
          next = !fitWidth && width > 1.25f ? width : restZoom() * DOUBLE_TAP_ZOOM,
          by = next / zoom;
      animateTo(next, e.getX() - (e.getX() - page.left) * by, e.getY() - (e.getY() - page.top) * by);
      return true;
    }

    @Override
    public boolean onScroll(MotionEvent first, MotionEvent e, float dx, float dy) {
      if (bitmap == null || scaler.isInProgress() || !canPan()) return false;
      place(zoom, page.left - dx, page.top - dy);
      return true;
    }

    @Override
    public boolean onFling(MotionEvent first, MotionEvent e, float vx, float vy) {
      if (bitmap == null || scaled || !canPan()) return false;
      boolean wide = page.width() > getWidth() + 1, tall = page.height() > freeHeight() + 1;
      scroller.fling(
          Math.round(page.left),
          Math.round(page.top),
          Math.round(vx),
          Math.round(vy),
          Math.round(wide ? getWidth() - page.width() : page.left),
          Math.round(wide ? 0 : page.left),
          Math.round(tall ? getHeight() - coveredBottom - page.height() : page.top),
          Math.round(tall ? coveredTop : page.top));
      postInvalidateOnAnimation();
      return true;
    }
  }
}
