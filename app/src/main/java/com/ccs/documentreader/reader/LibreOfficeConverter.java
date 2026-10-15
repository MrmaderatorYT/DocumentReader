// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.content.*;
import android.os.*;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Bounded IPC to an app-private native process; original files are never passed to it. */
public final class LibreOfficeConverter {
  private static final Object LOCK = new Object();

  public static File toPdf(Context context, File input) throws IOException {
    return convert(context, input, "pdf");
  }

  public static File convert(Context context, File input, String format) throws IOException {
    if (Looper.myLooper() == Looper.getMainLooper())
      throw new IOException("Конвертацію потрібно виконувати у фоновому потоці.");
    synchronized (LOCK) {
      if (!java.util.Arrays.asList("pdf", "doc", "ppt", "xls", "docx", "pptx", "xlsx")
          .contains(format)) throw new IOException("Непідтримуваний формат конвертації.");
      String job = java.util.UUID.randomUUID().toString();
      Context app = context.getApplicationContext();
      CountDownLatch done = new CountDownLatch(1);
      AtomicReference<String> output = new AtomicReference<>(), error = new AtomicReference<>();
      AtomicReference<IBinder> remote = new AtomicReference<>();
      Messenger callback =
          new Messenger(
              new Handler(Looper.getMainLooper()) {
                public void handleMessage(Message reply) {
                  if (reply.what == 2) {
                    output.set(reply.getData().getString("output"));
                    error.set(reply.getData().getString("error"));
                    done.countDown();
                  }
                }
              });
      ServiceConnection connection =
          new ServiceConnection() {
            public void onServiceConnected(ComponentName name, IBinder binder) {
              remote.set(binder);
              Message request = Message.obtain(null, 1);
              Bundle data = new Bundle();
              data.putString("input", input.getAbsolutePath());
              data.putString("format", format);
              data.putString("job", job);
              request.setData(data);
              request.replyTo = callback;
              try {
                new Messenger(binder).send(request);
              } catch (RemoteException e) {
                error.set("Не вдалося запустити Office-рушій.");
                done.countDown();
              }
            }

            public void onServiceDisconnected(ComponentName name) {
              error.set("Office-рушій завершив роботу. Спробуйте інший режим перегляду.");
              done.countDown();
            }

            public void onNullBinding(ComponentName name) {
              error.set("Office-рушій недоступний.");
              done.countDown();
            }
          };
      boolean bound =
          app.bindService(
              new Intent(app, OfficeConversionService.class), connection, Context.BIND_AUTO_CREATE);
      if (!bound) throw new IOException("Не вдалося запустити Office-рушій.");
      boolean finished = false;
      try {
        finished = done.await(input.length() > 32L * 1024 * 1024 ? 180 : 45, TimeUnit.SECONDS);
        if (!finished)
          throw new IOException(
              "Документ не вдалося відкрити за відведений час. Спробуйте інтерактивний режим або"
                  + " інший файл.");
        if (error.get() != null) throw new IOException(error.get());
        if (output.get() == null) throw new IOException("Office-рушій не повернув документ.");
        File result = new File(output.get()).getCanonicalFile();
        if (!result.getPath().startsWith(app.getCacheDir().getCanonicalPath() + File.separator)
            || !result.isFile()) throw new IOException("Не вдалося отримати сторінки документа.");
        return result;
      } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
        throw new IOException("Відкриття скасовано.", interrupted);
      } finally {
        if (!finished && remote.get() != null) {
          Parcel parcel = Parcel.obtain();
          try {
            remote
                .get()
                .transact(
                    OfficeConversionService.CANCEL_PROCESS, parcel, null, IBinder.FLAG_ONEWAY);
          } catch (RemoteException ignored) {
          } finally {
            parcel.recycle();
          }
        }
        if (output.get() == null)
          new File(app.getCacheDir(), "office-render-" + job + "." + format).delete();
        app.unbindService(connection);
      }
    }
  }
}
