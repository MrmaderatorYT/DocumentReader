// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.data;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Marked places of an Office document. A place is the state of its viewer, written as JSON. */
public final class OfficeBookmarks {
  public static final class Mark {
    public final String name, state;

    Mark(String name, String state) {
      this.name = name;
      this.state = state;
    }
  }

  private final SharedPreferences preferences;
  private final String key;
  private final List<Mark> marks = new ArrayList<>();

  public OfficeBookmarks(Context c, long id) {
    preferences = c.getSharedPreferences("reader", Context.MODE_PRIVATE);
    key = "office_bookmarks_" + id;
    try {
      JSONArray saved = new JSONArray(preferences.getString(key, "[]"));
      for (int i = 0; i < saved.length(); i++) {
        JSONObject mark = saved.getJSONObject(i);
        marks.add(new Mark(mark.getString("name"), mark.getJSONObject("state").toString()));
      }
    } catch (JSONException damaged) {
      // The places that could be read are kept.
    }
  }

  public List<Mark> all() {
    return marks;
  }

  public Mark find(String state) {
    for (Mark mark : marks) if (mark.state.equals(normal(state))) return mark;
    return null;
  }

  /** The number in the name continues after the highest one, so names stay different. */
  public void add(String title, String state) {
    int number = 0;
    for (Mark mark : marks)
      if (mark.name.startsWith(title + " "))
        try {
          number = Math.max(number, Integer.parseInt(mark.name.substring(title.length() + 1)));
        } catch (NumberFormatException otherName) {
          // Named in some other way.
        }
    marks.add(new Mark(title + " " + (number + 1), normal(state)));
    save();
  }

  public void remove(Mark mark) {
    marks.remove(mark);
    save();
  }

  private static String normal(String state) {
    try {
      return new JSONObject(state).toString();
    } catch (JSONException impossible) {
      return "{}";
    }
  }

  private void save() {
    JSONArray all = new JSONArray();
    try {
      for (Mark mark : marks)
        all.put(new JSONObject().put("name", mark.name).put("state", new JSONObject(mark.state)));
    } catch (JSONException impossible) {
      return;
    }
    preferences.edit().putString(key, all.toString()).apply();
  }
}
