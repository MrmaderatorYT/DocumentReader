// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.content.Context;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.ccs.documentreader.R;
import com.ccs.documentreader.domain.Document;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Document cards: covers in a grid, rows in a list, or the "continue reading" strip. */
final class DocumentAdapter extends ListAdapter<Document, DocumentAdapter.Holder> {
  interface Actions {
    void open(Document d);

    void select(Document d);

    void menu(View anchor, Document d);
  }

  private static final Object SELECTION = new Object();

  private final Actions actions;
  private final Set<Long> selected;
  private int layout;

  DocumentAdapter(int layout, Set<Long> selected, Actions actions) {
    super(
        new DiffUtil.ItemCallback<Document>() {
          @Override
          public boolean areItemsTheSame(@NonNull Document a, @NonNull Document b) {
            return a.id == b.id;
          }

          @Override
          public boolean areContentsTheSame(@NonNull Document a, @NonNull Document b) {
            return a.name.equals(b.name)
                && a.size == b.size
                && a.favorite == b.favorite
                && a.progress == b.progress;
          }
        });
    this.layout = layout;
    this.selected = selected;
    this.actions = actions;
  }

  void setLayout(int value) {
    if (layout == value) return;
    layout = value;
    // Every card changes its shape, so there is nothing to keep.
    notifyItemRangeRemoved(0, getItemCount());
    notifyItemRangeInserted(0, getItemCount());
  }

  /** Redraws only the check marks. */
  void selectionChanged() {
    notifyItemRangeChanged(0, getItemCount(), SELECTION);
  }

  @Override
  public int getItemViewType(int position) {
    return layout;
  }

  @NonNull
  @Override
  public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
    Holder holder = new Holder(LayoutInflater.from(parent.getContext()).inflate(type, parent, false));
    holder.itemView.setOnClickListener(
        v -> {
          Document d = at(holder);
          if (d == null) return;
          if (selected.isEmpty()) actions.open(d);
          else actions.select(d);
        });
    if (holder.more != null) {
      holder.itemView.setOnLongClickListener(
          v -> {
            Document d = at(holder);
            if (d != null) actions.select(d);
            return true;
          });
      holder.more.setOnClickListener(
          v -> {
            Document d = at(holder);
            if (d != null) actions.menu(v, d);
          });
    }
    return holder;
  }

  private Document at(Holder holder) {
    int position = holder.getBindingAdapterPosition();
    return position == RecyclerView.NO_POSITION ? null : getItem(position);
  }

  @Override
  public void onBindViewHolder(
      @NonNull Holder holder, int position, @NonNull List<Object> payloads) {
    if (payloads.isEmpty() || payloads.get(0) != SELECTION) onBindViewHolder(holder, position);
    else bindSelection(holder, getItem(position));
  }

  @Override
  public void onBindViewHolder(@NonNull Holder holder, int position) {
    Document d = getItem(position);
    Context c = holder.itemView.getContext();
    CoverLoader.load(holder.cover, d);
    holder.name.setText(d.title());
    String format = d.format.toUpperCase(Locale.ROOT);
    String progress = d.progress > 0 ? c.getString(R.string.percent, d.progress) : null;
    if (holder.getItemViewType() == R.layout.item_document_list)
      holder.meta.setText(
          c.getString(
              R.string.item_meta,
              format,
              progress != null ? progress : Formatter.formatShortFileSize(c, d.size)));
    // Under a cover there is room for one of them.
    else holder.meta.setText(progress != null ? progress : format);
    holder.itemView.setContentDescription(
        d.favorite ? c.getString(R.string.item_favorite, d.name) : d.name);
    bindSelection(holder, d);
  }

  private void bindSelection(Holder holder, Document d) {
    boolean checked = selected.contains(d.id);
    Context c = holder.itemView.getContext();
    holder.cover.setChecked(checked);
    ViewCompat.setStateDescription(
        holder.itemView,
        checked
            ? c.getString(R.string.item_selected)
            : d.progress > 0 ? c.getString(R.string.item_progress, d.progress) : null);
    if (holder.more != null)
      holder.more.setVisibility(selected.isEmpty() ? View.VISIBLE : View.INVISIBLE);
  }

  static final class Holder extends RecyclerView.ViewHolder {
    final CoverView cover;
    final TextView name, meta;

    /** Absent in the "continue reading" strip. */
    final View more;

    Holder(View v) {
      super(v);
      cover = v.findViewById(R.id.cover);
      name = v.findViewById(R.id.name);
      meta = v.findViewById(R.id.meta);
      more = v.findViewById(R.id.more);
    }
  }
}
