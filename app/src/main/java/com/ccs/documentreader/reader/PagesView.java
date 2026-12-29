// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.*;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.MarginPageTransformer;
import androidx.viewpager2.widget.ViewPager2;
import com.ccs.documentreader.R;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Pages of a PDF or a comic. They follow the finger, and the neighbours are drawn ahead of time so
 * that turning a page never shows an empty screen.
 */
@SuppressLint("ViewConstructor")
public final class PagesView extends FrameLayout {
  public interface Listener {
    void pageShown(int page);

    void tapped();
  }

  private final Handler main = new Handler(Looper.getMainLooper());
  private final PageSource source;
  private final ViewPager2 pager;
  private final Pages adapter = new Pages();

  /** One thread: the PDF engine cannot draw two pages at once anyway. */
  private final ThreadPoolExecutor worker =
      new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>());

  private final LruCache<Integer, Bitmap> ready =
      new LruCache<Integer, Bitmap>(
          (int) Math.min(Runtime.getRuntime().maxMemory() / 4, 96 << 20)) {
        @Override
        protected int sizeOf(Integer page, Bitmap bitmap) {
          return bitmap.getAllocationByteCount();
        }
      };

  private Listener listener;
  private ReaderStyle style;
  private int coveredTop, coveredBottom;
  private boolean fitWidth;

  /** The first page appears at once, later ones softly. */
  private boolean opened;

  public PagesView(Context c, PageSource source, int page, ReaderStyle style) {
    super(c);
    this.source = source;
    this.style = style;
    setBackgroundColor(style.desk);
    pager = new ViewPager2(c);
    pager.setAdapter(adapter);
    pager.setOffscreenPageLimit(1);
    pager.setPageTransformer(
        new MarginPageTransformer(Math.round(12 * getResources().getDisplayMetrics().density)));
    pager.setCurrentItem(page, false);
    pager.registerOnPageChangeCallback(
        new ViewPager2.OnPageChangeCallback() {
          @Override
          public void onPageSelected(int selected) {
            if (listener != null) listener.pageShown(selected);
          }
        });
    addView(pager, new LayoutParams(-1, -1));
  }

  public void setListener(Listener value) {
    listener = value;
  }

  public PageSource source() {
    return source;
  }

  public int page() {
    return pager.getCurrentItem();
  }

  /** Turns to a neighbour with the usual movement and jumps to a distant page. */
  public void show(int page) {
    pager.setCurrentItem(page, Math.abs(page - page()) == 1);
  }

  public boolean isFitWidth() {
    return fitWidth;
  }

  public void setFitWidth(boolean value) {
    fitWidth = value;
    for (Holder h : adapter.holders()) h.image.setFitWidth(value, h.page == page());
  }

  public void setCovered(int top, int bottom, boolean animate) {
    coveredTop = top;
    coveredBottom = bottom;
    for (Holder h : adapter.holders()) h.image.setCovered(top, bottom, animate && h.page == page());
  }

  /** Shows the same pages in other colours. */
  public void setStyle(ReaderStyle value) {
    style = value;
    setBackgroundColor(style.desk);
    for (Holder h : adapter.holders()) h.paint();
  }

  /** Runs after the pages that are waiting to be drawn. */
  public void inBackground(Runnable work) {
    if (!worker.isShutdown()) worker.execute(work);
  }

  /** Must be called when the view is thrown away. */
  public void release() {
    listener = null;
    // No interruption: it would close the file that the document keeps open.
    worker.getQueue().clear();
    worker.shutdown();
    main.removeCallbacksAndMessages(null);
    pager.setAdapter(null);
    ready.evictAll();
  }

  private final class Holder extends RecyclerView.ViewHolder implements ZoomImageView.Listener {
    final ZoomImageView image;
    final TextView failure;
    volatile int page = -1;

    Holder(FrameLayout frame) {
      super(frame);
      Context c = frame.getContext();
      image = new ZoomImageView(c);
      image.setListener(this);
      failure = new TextView(c);
      failure.setText(R.string.reader_page_failed);
      failure.setTextSize(16);
      failure.setGravity(Gravity.CENTER);
      failure.setVisibility(GONE);
      frame.setLayoutParams(new RecyclerView.LayoutParams(-1, -1));
      frame.addView(image, new LayoutParams(-1, -1));
      frame.addView(failure, new LayoutParams(-2, -2, Gravity.CENTER));
      paint();
    }

    void paint() {
      image.setColors(style.pageColors());
      failure.setTextColor(style.ink);
    }

    void bind(int position) {
      page = position;
      failure.setVisibility(GONE);
      image.setCovered(coveredTop, coveredBottom, false);
      image.setFitWidth(fitWidth, false);
      image.setContentDescription(
          getContext().getString(R.string.reader_page_description, position + 1));
      Bitmap bitmap = ready.get(position);
      image.animate().cancel();
      image.setAlpha(bitmap == null ? 0 : 1);
      image.setPage(bitmap);
      if (bitmap == null) request(position);
    }

    private void request(int position) {
      int width = PagesView.this.getWidth(), height = PagesView.this.getHeight();
      if (width == 0 || height == 0) {
        main.post(() -> {
          if (page == position) request(position);
        });
        return;
      }
      worker.execute(
          () -> {
            // The reader may have moved on while this page waited for its turn.
            if (page != position) return;
            Bitmap drawn = null;
            try {
              drawn = source.render(position, width, height);
              if (drawn != null) drawn.prepareToDraw();
            } catch (Exception | OutOfMemoryError damaged) {
              // Other pages can still be fine.
            }
            Bitmap bitmap = drawn;
            main.post(
                () -> {
                  if (bitmap != null) ready.put(position, bitmap);
                  if (page != position) return;
                  if (bitmap == null) failure.setVisibility(VISIBLE);
                  else {
                    image.setPage(bitmap);
                    if (opened) image.animate().alpha(1).setDuration(120).start();
                    else image.setAlpha(1);
                    opened = true;
                  }
                });
          });
    }

    @Override
    public void tapped() {
      if (listener != null) listener.tapped();
    }

    @Override
    public void needsDetail(RectF part, int width, int height) {
      int position = page;
      if (worker.isShutdown()) return;
      worker.execute(
          () -> {
            if (page != position) return;
            try {
              Bitmap detail = source.renderPart(position, part, width, height);
              main.post(
                  () -> {
                    if (page == position && detail != null) image.setDetail(detail, part);
                  });
            } catch (Exception | OutOfMemoryError staysAsItIs) {
              // The enlarged page remains visible, only less sharp.
            }
          });
    }
  }

  private final class Pages extends RecyclerView.Adapter<Holder> {
    private final java.util.Set<Holder> all = new java.util.HashSet<>();

    java.util.Set<Holder> holders() {
      return all;
    }

    @Override
    public int getItemCount() {
      return source.pageCount();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
      Holder holder = new Holder(new FrameLayout(parent.getContext()));
      all.add(holder);
      return holder;
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
      holder.bind(position);
    }

    @Override
    public void onViewRecycled(@NonNull Holder holder) {
      holder.page = -1;
      holder.image.setPage(null);
    }
  }
}
