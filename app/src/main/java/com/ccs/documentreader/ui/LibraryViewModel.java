// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.app.Application;
import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.lifecycle.*;
import com.ccs.documentreader.data.LibraryRepository;
import com.ccs.documentreader.domain.Document;
import java.util.*;
import java.util.concurrent.*;

public final class LibraryViewModel extends AndroidViewModel {
  public final MutableLiveData<List<Document>> documents = new MutableLiveData<>(new ArrayList<>());
  public final MutableLiveData<String> message = new MutableLiveData<>();
  public final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private final LibraryRepository repository;

  public LibraryViewModel(@NonNull Application a) {
    super(a);
    repository = LibraryRepository.get(a);
    refresh();
  }

  public void refresh() {
    worker.execute(() -> documents.postValue(repository.list()));
  }

  public void importFiles(List<Uri> uris) {
    busy.setValue(true);
    worker.execute(
        () -> {
          try {
            int count = 0;
            for (Uri u : uris) if (repository.add(u) > 0) count++;
            message.postValue("Додано документів: " + count);
          } catch (Exception e) {
            message.postValue("Не вдалося прочитати файли. Перевірте доступ.");
          } finally {
            documents.postValue(repository.list());
            busy.postValue(false);
          }
        });
  }

  public void scan(Uri uri) {
    busy.setValue(true);
    worker.execute(
        () -> {
          try {
            message.postValue("Знайдено документів: " + repository.scan(uri));
          } catch (Exception e) {
            message.postValue("Не вдалося відкрити папку.");
          } finally {
            documents.postValue(repository.list());
            busy.postValue(false);
          }
        });
  }

  public void annotate(Document d) {
    worker.execute(
        () -> {
          repository.annotate(d);
          documents.postValue(repository.list());
        });
  }

  public void remove(long id) {
    worker.execute(
        () -> {
          repository.remove(id);
          documents.postValue(repository.list());
        });
  }

  public void removeMany(Collection<Long> ids) {
    List<Long> snapshot = new ArrayList<>(ids);
    worker.execute(
        () -> {
          for (long id : snapshot) repository.remove(id);
          documents.postValue(repository.list());
          message.postValue("Вилучено з бібліотеки: " + snapshot.size());
        });
  }

  protected void onCleared() {
    worker.shutdown();
  }
}
