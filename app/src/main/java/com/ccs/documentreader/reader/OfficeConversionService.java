// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.reader;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import java.io.*;
import java.util.concurrent.*;

/** Native parsing is isolated so a blocked/crashed document cannot take down the reader. */
public final class OfficeConversionService extends Service {
  static final int CANCEL_PROCESS = 1000;
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private Messenger messenger;

  public void onCreate() {
    super.onCreate();
    messenger =
        new Messenger(
            new Handler(Looper.getMainLooper()) {
              public void handleMessage(Message request) {
                if (request.what != 1 || request.replyTo == null) return;
                Bundle input = request.getData();
                Messenger reply = request.replyTo;
                worker.execute(
                    () -> {
                      Bundle result = new Bundle();
                      try {
                        File source = new File(input.getString("input", "")).getCanonicalFile();
                        if (!source
                                .getPath()
                                .startsWith(getCacheDir().getCanonicalPath() + File.separator)
                            || !source.isFile())
                          throw new ReaderException("There is no access to the temporary document.");
                        if (!input.getString("job", "").matches("[a-f0-9-]{36}"))
                          throw new ReaderException("Invalid conversion request.");
                        File output =
                            LibreOfficeRuntime.convert(
                                OfficeConversionService.this,
                                source,
                                input.getString("format", ""),
                                input.getString("job", ""));
                        result.putString("output", output.getAbsolutePath());
                      } catch (Exception | LinkageError error) {
                        result.putString(
                            "error",
                            error instanceof ReaderException && error.getMessage() != null
                                ? error.getMessage()
                                : "Could not show the document.");
                      }
                      Message message = Message.obtain(null, 2);
                      message.setData(result);
                      try {
                        reply.send(message);
                      } catch (RemoteException ignored) {
                      }
                    });
              }
            });
  }

  public IBinder onBind(Intent intent) {
    return new Binder() {
      protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
          throws RemoteException {
        if (code == CANCEL_PROCESS) {
          android.os.Process.killProcess(android.os.Process.myPid());
          return true;
        }
        return messenger.getBinder().transact(code, data, reply, flags);
      }
    };
  }

  public void onDestroy() {
    worker.shutdown();
    super.onDestroy();
  }
}
