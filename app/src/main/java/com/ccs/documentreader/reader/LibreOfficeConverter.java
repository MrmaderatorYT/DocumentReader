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

  /** The engine is optional: a build without it still opens all modern Office files. */
  public static boolean isAvailable(Context context) {
    ClassLoader loader = context.getClassLoader();
    return loader instanceof dalvik.system.BaseDexClassLoader
        && ((dalvik.system.BaseDexClassLoader) loader).findLibrary("lo-native-code") != null;
  }

  public static File toPdf(Context context, File input) throws IOException {
    return convert(context, input, "pdf");
  }

  public static File convert(Context context, File input, String format) throws IOException {
    if (Looper.myLooper() == Looper.getMainLooper())
      throw new ReaderException("The conversion must run on a background thread.");
    synchronized (LOCK) {
      if (!java.util.Arrays.asList("pdf", "doc", "ppt", "xls", "docx", "pptx", "xlsx")
          .contains(format)) throw new ReaderException("This format cannot be converted.");
      if (!isAvailable(context))
        throw new ReaderException(
            "The old DOC, XLS and PPT formats cannot be opened yet. Save the document"
                + " as DOCX, XLSX, PPTX or PDF.");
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
                error.set("Could not start the Office engine.");
                done.countDown();
              }
            }

            public void onServiceDisconnected(ComponentName name) {
              error.set("The Office engine has stopped. Try another view.");
              done.countDown();
            }

            public void onNullBinding(ComponentName name) {
              error.set("The Office engine is unavailable.");
              done.countDown();
            }
          };
      boolean bound =
          app.bindService(
              new Intent(app, OfficeConversionService.class), connection, Context.BIND_AUTO_CREATE);
      if (!bound) throw new ReaderException("Could not start the Office engine.");
      boolean finished = false;
      try {
        finished = done.await(input.length() > 32L * 1024 * 1024 ? 180 : 45, TimeUnit.SECONDS);
        if (!finished)
          throw new ReaderException(
              "The document took too long to open. Try the interactive view or"
                  + " another file.");
        if (error.get() != null) throw new ReaderException(error.get());
        if (output.get() == null) throw new ReaderException("The Office engine returned no document.");
        File result = new File(output.get()).getCanonicalFile();
        if (!result.getPath().startsWith(app.getCacheDir().getCanonicalPath() + File.separator)
            || !result.isFile()) throw new ReaderException("Could not get the pages of the document.");
        return result;
      } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
        throw new ReaderException("Opening was canceled.", interrupted);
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
