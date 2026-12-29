// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.LruCache;
import com.ccs.documentreader.data.CoverCache;
import com.ccs.documentreader.domain.Document;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.*;

/** Brings covers to cards without reading files or documents on the main thread. */
public final class CoverLoader {
  private static final Handler MAIN = new Handler(Looper.getMainLooper());

  private static final LruCache<Long, Bitmap> MEMORY =
      new LruCache<Long, Bitmap>((int) Math.min(Runtime.getRuntime().maxMemory() / 6, 64 << 20)) {
        @Override
        protected int sizeOf(Long id, Bitmap cover) {
          return cover.getAllocationByteCount();
        }
      };

  /** Documents without artwork, or ones that could not be read during this run of the app. */
  private static final Set<Long> ABSENT = new HashSet<>();

  /** Newest requests first: after a fast scroll the visible cards should not wait for old ones. */
  private static final ExecutorService WORKER =
      new ThreadPoolExecutor(
          2,
          2,
          0,
          TimeUnit.SECONDS,
          new LinkedBlockingDeque<Runnable>() {
            @Override
            public boolean offer(Runnable task) {
              return offerFirst(task);
            }
          },
          task ->
              new Thread(
                  () -> {
                    Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                    task.run();
                  },
                  "covers"));

  public static void load(CoverView view, Document d) {
    Bitmap ready = MEMORY.get(d.id);
    if (ready != null || ABSENT.contains(d.id)) {
      view.show(d, ready);
      return;
    }
    view.waitFor(d);
    Context app = view.getContext().getApplicationContext();
    long id = d.id;
    WORKER.execute(
        () -> {
          if (!view.isWaitingFor(id)) return;
          Bitmap loaded = null;
          try {
            loaded = CoverCache.load(app, d);
          } catch (Exception | OutOfMemoryError unreadable) {
            // The generated cover is shown; opening the document explains what is wrong with it.
          }
          Bitmap cover = loaded;
          MAIN.post(
              () -> {
                if (cover == null) ABSENT.add(id);
                else MEMORY.put(id, cover);
                if (view.isWaitingFor(id)) view.show(d, cover);
              });
        });
  }

  /** A better cover has been saved for this document. */
  public static void forget(long id) {
    ABSENT.remove(id);
    MEMORY.remove(id);
  }

  public static void trim() {
    MEMORY.evictAll();
  }
}
