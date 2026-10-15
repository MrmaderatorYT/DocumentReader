// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.data;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import android.net.Uri;
import android.provider.*;
import com.ccs.documentreader.domain.Document;
import java.util.*;

public final class LibraryRepository {
  private final Context context;
  private final DocumentDao dao;
  private static volatile LibraryRepository instance;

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

  public synchronized long add(Uri uri) {
    String name = "Документ";
    long size = 0;
    try (Cursor c = context.getContentResolver().query(uri, null, null, null, null)) {
      if (c != null && c.moveToFirst()) {
        int n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME),
            s = c.getColumnIndex(OpenableColumns.SIZE);
        if (n >= 0) name = c.getString(n);
        if (s >= 0) size = c.getLong(s);
      }
    }
    if (!Document.supported(name)) return -1;
    DocumentEntity entity = new DocumentEntity();
    entity.uri = uri.toString();
    entity.name = name;
    entity.format = Document.format(name);
    entity.size = size;
    entity.added = System.currentTimeMillis();
    long inserted = dao.insert(entity);
    if (inserted > 0) {
      CoverCache.generate(context, entity.uri, entity.format, inserted);
      return inserted;
    }
    Long existing = dao.idForUri(uri.toString());
    return existing == null ? -1 : existing;
  }

  public List<Document> list() {
    List<Document> result = new ArrayList<>();
    for (DocumentEntity entity : dao.all()) result.add(entity.toDomain());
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
    dao.remove(id);
    CoverCache.file(context, id).delete();
  }

  public int scan(Uri tree) {
    Uri parent =
        DocumentsContract.buildDocumentUriUsingTree(
            tree, DocumentsContract.getTreeDocumentId(tree));
    return scanDirectory(tree, parent, 0, new HashSet<>());
  }

  private int scanDirectory(Uri tree, Uri parent, int depth, Set<String> seen) {
    if (depth > 30 || seen.size() > 10000) return 0;
    String id = DocumentsContract.getDocumentId(parent);
    if (!seen.add(id)) return 0;
    int count = 0;
    Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id);
    try (Cursor c =
        context
            .getContentResolver()
            .query(
                children,
                new String[] {
                  DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                  DocumentsContract.Document.COLUMN_MIME_TYPE,
                  DocumentsContract.Document.COLUMN_DISPLAY_NAME
                },
                null,
                null,
                null)) {
      if (c != null)
        while (c.moveToNext()) {
          Uri u = DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0));
          if (DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(1)))
            count += scanDirectory(tree, u, depth + 1, seen);
          else if (Document.supported(c.getString(2)) && add(u) > 0) count++;
        }
    }
    return count;
  }
}
