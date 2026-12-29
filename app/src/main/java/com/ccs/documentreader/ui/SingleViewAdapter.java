// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/** Puts one ready-made view, such as a header, into a scrolling list. */
final class SingleViewAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
  private final View view;
  private boolean visible;

  SingleViewAdapter(View view) {
    this.view = view;
  }

  void setVisible(boolean value) {
    if (visible == value) return;
    visible = value;
    if (value) notifyItemInserted(0);
    else notifyItemRemoved(0);
  }

  @Override
  public int getItemCount() {
    return visible ? 1 : 0;
  }

  @NonNull
  @Override
  public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
    return new RecyclerView.ViewHolder(view) {};
  }

  @Override
  public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {}
}
