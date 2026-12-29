// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.app.Application;
import android.content.Intent;
import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.ccs.documentreader.R;
import com.ccs.documentreader.data.LibraryRepository;
import com.ccs.documentreader.domain.Document;
import java.text.CollationKey;
import java.text.Collator;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LibraryViewModel extends AndroidViewModel {
  private interface Work {
    String run() throws Exception;
  }

  private final MutableLiveData<List<Document>> documents = new MutableLiveData<>();
  private final MutableLiveData<String> message = new MutableLiveData<>();
  private final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private final LibraryRepository repository;

  public LibraryViewModel(@NonNull Application a) {
    super(a);
    repository = LibraryRepository.get(a);
  }

  /** The library in alphabetical order; null until it has been read for the first time. */
  public LiveData<List<Document>> documents() {
    return documents;
  }

  public LiveData<Boolean> busy() {
    return busy;
  }

  public LiveData<String> message() {
    return message;
  }

  public void messageShown() {
    message.setValue(null);
  }

  public void refresh() {
    worker.execute(this::publish);
  }

  private void publish() {
    List<Document> list = repository.list();
    // The alphabet of the device: a plain comparison would put accented letters at the end.
    Collator collator = Collator.getInstance(Locale.getDefault());
    Map<Document, CollationKey> keys = new IdentityHashMap<>(list.size() * 2);
    for (Document d : list) keys.put(d, collator.getCollationKey(d.name));
    Collections.sort(list, (a, b) -> keys.get(a).compareTo(keys.get(b)));
    documents.postValue(list);
  }

  public void importFiles(List<Uri> uris) {
    longWork(
        R.string.import_failed,
        () -> {
          for (Uri uri : uris) keepAccess(uri);
          LibraryRepository.Import result = repository.addAll(uris);
          return result.added > 0
              ? text(R.string.import_done, result.added)
              : text(
                  result.known > 0 ? R.string.import_nothing_new : R.string.import_unsupported);
        });
  }

  public void scan(Uri folder) {
    longWork(
        R.string.scan_failed,
        () -> {
          keepAccess(folder);
          return text(R.string.scan_done, repository.scan(folder));
        });
  }

  private void keepAccess(Uri uri) {
    try {
      getApplication()
          .getContentResolver()
          .takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
    } catch (SecurityException offeredForThisSessionOnly) {
      // The document still opens until the app is closed.
    }
  }

  private void longWork(int failure, Work work) {
    busy.setValue(true);
    worker.execute(
        () -> {
          String result;
          try {
            result = work.run();
          } catch (Exception e) {
            result = text(failure);
          }
          publish();
          message.postValue(result);
          busy.postValue(false);
        });
  }

  private String text(int id, Object... arguments) {
    return getApplication().getString(id, arguments);
  }

  public void annotate(Document d) {
    worker.execute(
        () -> {
          repository.annotate(d);
          publish();
        });
  }

  public void remove(Collection<Long> ids) {
    List<Long> snapshot = new ArrayList<>(ids);
    worker.execute(
        () -> {
          repository.removeAll(snapshot);
          publish();
          message.postValue(text(R.string.removed_done, snapshot.size()));
        });
  }

  @Override
  protected void onCleared() {
    worker.shutdown();
  }
}
