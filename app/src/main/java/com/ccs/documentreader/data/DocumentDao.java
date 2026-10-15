// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.data;

import androidx.room.*;
import java.util.List;

@Dao
public interface DocumentDao {
  @Insert(onConflict = OnConflictStrategy.IGNORE)
  long insert(DocumentEntity d);

  @Query("SELECT * FROM documents ORDER BY opened DESC, added DESC")
  List<DocumentEntity> all();

  @Query("SELECT * FROM documents WHERE id=:id")
  DocumentEntity find(long id);

  @Query("SELECT id FROM documents WHERE uri=:uri")
  Long idForUri(String uri);

  @Query("UPDATE documents SET position=:position, opened=:opened WHERE id=:id")
  void progress(long id, int position, long opened);

  @Query("UPDATE documents SET favorite=:favorite,tags=:tags,note=:note WHERE id=:id")
  void annotate(long id, boolean favorite, String tags, String note);

  @Query("DELETE FROM documents WHERE id=:id")
  void remove(long id);
}
