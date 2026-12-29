// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader;

import com.ccs.documentreader.reader.ReaderException;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.ccs.documentreader.data.LibraryRepository;
import com.ccs.documentreader.data.ReadingProgress;
import com.ccs.documentreader.domain.Document;
import com.ccs.documentreader.reader.DocumentRenderer;
import com.ccs.documentreader.reader.HtmlRenderer;
import com.ccs.documentreader.reader.OfficeDocumentRendererImpl;
import com.ccs.documentreader.reader.RendererFactory;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Keeps the document open while its screen is rebuilt, for example after a rotation. */
public final class ReaderViewModel extends AndroidViewModel {
  /** An open document or the reason why there is none. */
  static final class State {
    final Document document;
    final DocumentRenderer renderer;
    final String error;

    /** Shown once over an open document. */
    String notice;

    private State(Document document, DocumentRenderer renderer, String error) {
      this.document = document;
      this.renderer = renderer;
      this.error = error;
    }
  }

  /** A place in a text to return to. */
  static final class Place {
    final int page;
    final float inside;

    Place(int page, float inside) {
      this.page = page;
      this.inside = inside;
    }
  }

  /** Where links were followed from; the back button returns there. */
  final Deque<Place> history = new ArrayDeque<>();

  int page;
  float place;

  /** The scroll position that earlier versions kept in pixels, or -1. */
  int oldPlace = -1;

  boolean fullscreen, fitWidth;

  private final Application app;
  private final SharedPreferences preferences;
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private final MutableLiveData<State> state = new MutableLiveData<>();
  private DocumentRenderer renderer;
  private boolean started;

  public ReaderViewModel(@NonNull Application app) {
    super(app);
    this.app = app;
    preferences = app.getSharedPreferences("reader", Context.MODE_PRIVATE);
  }

  LiveData<State> state() {
    return state;
  }

  void open(Intent intent) {
    if (started) return;
    started = true;
    long id = intent.getLongExtra("document_id", -1);
    Uri incoming = intent.getData();
    if (id < 0 && (incoming == null || !"content".equals(incoming.getScheme())))
      state.setValue(new State(null, null, app.getString(R.string.error_source)));
    else worker.execute(() -> state.postValue(load(id, incoming)));
  }

  private State load(long known, Uri incoming) {
    try {
      LibraryRepository library = LibraryRepository.get(app);
      Document document = library.find(known < 0 ? add(library, incoming) : known);
      if (document == null) throw new ReaderException(app.getString(R.string.error_not_found));
      renderer = RendererFactory.create(document.format);
      if (renderer instanceof HtmlRenderer) HtmlRenderer.loadEngine();
      renderer.open(app, Uri.parse(document.uri));
      if (preferences.getBoolean("office_fixed_" + document.id, false))
        try {
          ((OfficeDocumentRendererImpl) renderer).enablePageLayout(app);
        } catch (IOException noPages) {
          // The document itself is fine and opens the usual way.
        }
      page = Math.max(0, Math.min(document.position, renderer.pageCount() - 1));
      place = preferences.getFloat("place_" + document.id, 0);
      if (!preferences.contains("place_" + document.id))
        oldPlace = preferences.getInt("scroll_" + document.id, -1);
      return new State(document, renderer, null);
    } catch (Exception | OutOfMemoryError e) {
      return new State(null, null, explain(e));
    }
  }

  private long add(LibraryRepository library, Uri uri) {
    try {
      app.getContentResolver()
          .takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
    } catch (SecurityException onlyForNow) {
      // The other app shared the document for this one time.
    }
    return library.add(uri);
  }

  private String explain(Throwable e) {
    if (e instanceof OutOfMemoryError) return app.getString(R.string.error_memory);
    if (e instanceof FileNotFoundException || e instanceof SecurityException)
      return app.getString(R.string.error_access);
    // Technical messages of the system and the libraries would not help the reader.
    return e instanceof ReaderException && e.getMessage() != null
        ? e.getMessage()
        : app.getString(R.string.error_generic);
  }

  /**
   * Turns an Office document into pages.
   *
   * @param failure why the document cannot be shown without pages, or null when it can
   */
  void convertToPages(String failure) {
    State before = state.getValue();
    worker.execute(
        () -> {
          State after = new State(before.document, before.renderer, null);
          try {
            ((OfficeDocumentRendererImpl) before.renderer).enablePageLayout(app);
            preferences.edit().putBoolean("office_fixed_" + before.document.id, true).apply();
            page = 0;
          } catch (Exception | OutOfMemoryError e) {
            if (failure == null) after.notice = explain(e);
            else after = new State(null, null, failure);
          }
          state.postValue(after);
        });
  }

  /** Remembers where the reader stopped; the percent is -1 when the viewer reports it itself. */
  void save(int percent) {
    Document document = state.getValue().document;
    int position = page;
    if (percent >= 0)
      ReadingProgress.save(app, document.uri, position + 1, renderer.pageCount(), percent);
    preferences
        .edit()
        .putFloat("place_" + document.id, place)
        .remove("scroll_" + document.id)
        .apply();
    worker.execute(() -> LibraryRepository.get(app).progress(document.id, position));
  }

  void annotate() {
    Document document = state.getValue().document, copy = new Document();
    copy.id = document.id;
    copy.favorite = document.favorite;
    copy.note = document.note;
    copy.tags = document.tags;
    worker.execute(() -> LibraryRepository.get(app).annotate(copy));
  }

  @Override
  protected void onCleared() {
    worker.execute(
        () -> {
          if (renderer != null) renderer.close();
        });
    worker.shutdown();
  }
}
