// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.data;

import androidx.room.*;

@Database(
    entities = {DocumentEntity.class},
    version = 1,
    exportSchema = true)
public abstract class LibraryDatabase extends RoomDatabase {
  public abstract DocumentDao documents();
}
