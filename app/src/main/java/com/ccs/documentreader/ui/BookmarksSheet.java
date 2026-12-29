// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.ccs.documentreader.R;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import java.util.List;

/** Bookmarks of the open document. */
public final class BookmarksSheet {
  public interface Marks {
    /** Names in the order of the document. */
    List<String> names();

    void open(int index);

    void remove(int index);
  }

  public static void show(Context c, Marks marks) {
    View body = View.inflate(c, R.layout.sheet_list, null);
    ((TextView) body.findViewById(R.id.sheet_title)).setText(R.string.reader_bookmarks);
    TextView empty = body.findViewById(R.id.sheet_empty);
    empty.setText(R.string.reader_bookmarks_empty);
    Views.show(empty, marks.names().isEmpty());
    BottomSheetDialog sheet = Views.sheet(c, body);
    RecyclerView list = body.findViewById(R.id.sheet_list);
    list.setLayoutManager(new LinearLayoutManager(c));
    list.setAdapter(new Adapter(marks, sheet, empty));
    sheet.show();
  }

  private static final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private final Marks marks;
    private final BottomSheetDialog sheet;
    private final View empty;

    Adapter(Marks marks, BottomSheetDialog sheet, View empty) {
      this.marks = marks;
      this.sheet = sheet;
      this.empty = empty;
    }

    @Override
    public int getItemCount() {
      return marks.names().size();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
      RecyclerView.ViewHolder holder =
          new RecyclerView.ViewHolder(
              LayoutInflater.from(parent.getContext())
                  .inflate(R.layout.item_bookmark, parent, false)) {};
      holder.itemView.setOnClickListener(
          v -> {
            int index = holder.getBindingAdapterPosition();
            if (index < 0) return;
            sheet.dismiss();
            marks.open(index);
          });
      holder
          .itemView
          .findViewById(R.id.bookmark_remove)
          .setOnClickListener(
              v -> {
                int index = holder.getBindingAdapterPosition();
                if (index < 0) return;
                marks.remove(index);
                notifyItemRemoved(index);
                Views.show(empty, getItemCount() == 0);
              });
      return holder;
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
      String name = marks.names().get(position);
      ((TextView) holder.itemView.findViewById(R.id.bookmark_name)).setText(name);
      View remove = holder.itemView.findViewById(R.id.bookmark_remove);
      remove.setContentDescription(
          remove.getContext().getString(R.string.reader_bookmark_delete, name));
    }
  }
}
