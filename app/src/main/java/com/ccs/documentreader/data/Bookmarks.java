// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.data;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;

/** Marked places of one document, kept as "3" for a page or "3@0.42" for a place in a chapter. */
public final class Bookmarks {
  public static final class Mark implements Comparable<Mark> {
    public final int page;

    /** How far inside the chapter, from 0 to 1. */
    public final float place;

    public Mark(int page, float place) {
      this.page = page;
      this.place = place;
    }

    /** Returns null for text that is not a mark. */
    static Mark parse(String saved) {
      int at = saved.indexOf('@');
      try {
        return at < 0
            ? new Mark(Integer.parseInt(saved), 0)
            : new Mark(
                Integer.parseInt(saved.substring(0, at)),
                Float.parseFloat(saved.substring(at + 1)));
      } catch (NumberFormatException damaged) {
        return null;
      }
    }

    @Override
    public String toString() {
      return place > 0 ? page + "@" + place : String.valueOf(page);
    }

    @Override
    public int compareTo(Mark other) {
      return page != other.page
          ? Integer.compare(page, other.page)
          : Float.compare(place, other.place);
    }
  }

  private final SharedPreferences preferences;
  private final String key;
  private final List<Mark> marks = new ArrayList<>();

  public Bookmarks(Context c, long id) {
    preferences = c.getSharedPreferences("reader", Context.MODE_PRIVATE);
    key = "bookmarks_" + id;
    marks.addAll(parse(preferences.getStringSet(key, Collections.emptySet())));
  }

  static List<Mark> parse(Collection<String> saved) {
    List<Mark> result = new ArrayList<>();
    for (String text : saved) {
      Mark mark = Mark.parse(text);
      if (mark != null) result.add(mark);
    }
    Collections.sort(result);
    return result;
  }

  public List<Mark> all() {
    return marks;
  }

  /** The mark in this part of the page or chapter, or null. */
  public Mark find(int page, float from, float to) {
    for (Mark mark : marks)
      if (mark.page == page && mark.place >= from && mark.place <= to) return mark;
    return null;
  }

  public void add(Mark mark) {
    marks.add(mark);
    Collections.sort(marks);
    save();
  }

  public void remove(Mark mark) {
    marks.remove(mark);
    save();
  }

  private void save() {
    Set<String> texts = new HashSet<>();
    for (Mark mark : marks) texts.add(mark.toString());
    preferences.edit().putStringSet(key, texts).apply();
  }
}
