// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.data;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import com.ccs.documentreader.domain.Document;
import java.util.*;

public final class LibraryRepository {
  /** What happened to the files of one import. */
  public static final class Import {
    public int added, known, unsupported;
  }

  /** Holds only the application context, which lives as long as the process. */
  @SuppressLint("StaticFieldLeak")
  private static volatile LibraryRepository instance;

  private final Context context;
  private final DocumentDao dao;

  public static LibraryRepository get(Context c) {
    if (instance == null)
      synchronized (LibraryRepository.class) {
        if (instance == null) instance = new LibraryRepository(c.getApplicationContext());
      }
    return instance;
  }

  private LibraryRepository(Context c) {
    context = c;
    dao =
        androidx.room.Room.databaseBuilder(c, LibraryDatabase.class, "reader-library.db")
            .build()
            .documents();
  }

  /** Returns the document's id, also when it was already in the library, or -1. */
  public synchronized long add(Uri uri) {
    DocumentEntity entity = describe(uri);
    if (entity == null) return -1;
    long inserted = dao.insert(entity);
    if (inserted > 0) return inserted;
    Long existing = dao.idForUri(entity.uri);
    return existing == null ? -1 : existing;
  }

  public Import addAll(List<Uri> uris) {
    Import result = new Import();
    List<DocumentEntity> entities = new ArrayList<>();
    for (Uri uri : uris) {
      DocumentEntity entity = describe(uri);
      if (entity == null) result.unsupported++;
      else entities.add(entity);
    }
    for (long id : dao.insertAll(entities))
      if (id > 0) result.added++;
      else result.known++;
    return result;
  }

  private DocumentEntity describe(Uri uri) {
    String name = "Document";
    long size = 0;
    try (Cursor c =
        context
            .getContentResolver()
            .query(
                uri,
                new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE},
                null,
                null,
                null)) {
      if (c != null && c.moveToFirst()) {
        int n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME),
            s = c.getColumnIndex(OpenableColumns.SIZE);
        if (n >= 0 && !c.isNull(n)) name = c.getString(n);
        if (s >= 0) size = c.getLong(s);
      }
    }
    return Document.supported(name) ? entity(uri, name, size) : null;
  }

  private static DocumentEntity entity(Uri uri, String name, long size) {
    DocumentEntity entity = new DocumentEntity();
    entity.uri = uri.toString();
    entity.name = name;
    entity.format = Document.format(name);
    entity.size = size;
    entity.added = System.currentTimeMillis();
    return entity;
  }

  public List<Document> list() {
    List<Document> result = new ArrayList<>();
    for (DocumentEntity entity : dao.all()) {
      Document d = entity.toDomain();
      if (d.opened > 0) d.progress = ReadingProgress.percent(context, d.uri);
      result.add(d);
    }
    return result;
  }

  public Document find(long id) {
    DocumentEntity e = dao.find(id);
    return e == null ? null : e.toDomain();
  }

  public void progress(long id, int position) {
    dao.progress(id, position, System.currentTimeMillis());
  }

  public void annotate(Document d) {
    dao.annotate(d.id, d.favorite, d.tags, d.note);
  }

  public void remove(long id) {
    removeAll(Collections.singletonList(id));
  }

  /** Forgets the documents and everything remembered about them. Original files stay. */
  public void removeAll(Collection<Long> ids) {
    Set<Long> wanted = new HashSet<>(ids);
    SharedPreferences.Editor
        progress = ReadingProgress.edit(context),
        office = context.getSharedPreferences("office-view-state", Context.MODE_PRIVATE).edit(),
        reader = context.getSharedPreferences("reader", Context.MODE_PRIVATE).edit();
    for (DocumentEntity entity : dao.all()) {
      if (!wanted.contains(entity.id)) continue;
      progress.remove(entity.uri);
      office.remove(entity.uri);
      for (String key :
          new String[] {"scroll_", "place_", "bookmarks_", "office_fixed_", "office_bookmarks_"})
        reader.remove(key + entity.id);
      CoverCache.file(context, entity.id).delete();
    }
    progress.apply();
    office.apply();
    reader.apply();
    // SQLite accepts a limited number of values in one statement.
    List<Long> all = new ArrayList<>(wanted);
    for (int i = 0; i < all.size(); i += 500)
      dao.removeAll(all.subList(i, Math.min(all.size(), i + 500)));
  }

  /** Adds every supported file of the folder tree; returns how many were found. */
  public int scan(Uri tree) {
    List<DocumentEntity> found = new ArrayList<>();
    collect(tree, DocumentsContract.getTreeDocumentId(tree), 0, new HashSet<>(), found);
    dao.insertAll(found);
    return found.size();
  }

  private void collect(
      Uri tree, String folder, int depth, Set<String> seen, List<DocumentEntity> found) {
    if (depth > 30 || seen.size() > 10000 || !seen.add(folder)) return;
    List<String> folders = new ArrayList<>();
    try (Cursor c =
        context
            .getContentResolver()
            .query(
                DocumentsContract.buildChildDocumentsUriUsingTree(tree, folder),
                new String[] {
                  DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                  DocumentsContract.Document.COLUMN_MIME_TYPE,
                  DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                  DocumentsContract.Document.COLUMN_SIZE
                },
                null,
                null,
                null)) {
      while (c != null && c.moveToNext()) {
        String id = c.getString(0), name = c.getString(2);
        if (DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(1))) folders.add(id);
        else if (name != null && Document.supported(name))
          found.add(
              entity(
                  DocumentsContract.buildDocumentUriUsingTree(tree, id),
                  name,
                  c.isNull(3) ? 0 : c.getLong(3)));
      }
    }
    for (String child : folders) collect(tree, child, depth + 1, seen, found);
  }
}
