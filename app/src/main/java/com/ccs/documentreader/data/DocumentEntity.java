// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.data;

import androidx.annotation.NonNull;
import androidx.room.*;
import com.ccs.documentreader.domain.Document;

@Entity(
    tableName = "documents",
    indices = {@Index(value = "uri", unique = true)})
public final class DocumentEntity {
  @PrimaryKey(autoGenerate = true)
  public long id;

  @NonNull public String uri = "";
  public String name = "", format = "", tags = "", note = "";
  public long size, added, opened;
  public int position;
  public boolean favorite;

  public Document toDomain() {
    Document d = new Document();
    d.id = id;
    d.uri = uri;
    d.name = name;
    d.format = format;
    d.tags = tags;
    d.note = note;
    d.size = size;
    d.added = added;
    d.opened = opened;
    d.position = position;
    d.favorite = favorite;
    return d;
  }
}
