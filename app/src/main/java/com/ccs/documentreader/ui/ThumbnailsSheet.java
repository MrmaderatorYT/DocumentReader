// SPDX-License-Identifier: GPL-3.0-only
package com.ccs.documentreader.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ColorFilter;
import android.graphics.drawable.GradientDrawable;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.ccs.documentreader.R;
import com.ccs.documentreader.reader.PagesView;
import com.google.android.material.R.attr;
import com.google.android.material.bottomsheet.BottomSheetDialog;

/** All pages of the document as small pictures. They are drawn only when scrolled into view. */
public final class ThumbnailsSheet {
  private static final int CELL = 112;

  public static void show(Context c, PagesView pages, ColorFilter colors) {
    View body = View.inflate(c, R.layout.sheet_list, null);
    ((TextView) body.findViewById(R.id.sheet_title)).setText(R.string.reader_thumbnails);
    BottomSheetDialog sheet = Views.sheet(c, body);
    RecyclerView grid = body.findViewById(R.id.sheet_list);
    int side = Views.dp(c, 16), width = Math.min(pages.getWidth(), Views.dp(c, 640)) - side * 2;
    GridLayoutManager layout =
        new GridLayoutManager(c, Math.max(2, width / Views.dp(c, CELL)));
    grid.setLayoutManager(layout);
    grid.setPadding(side, 0, side, side);
    grid.setAdapter(new Adapter(pages, colors, sheet));
    layout.scrollToPosition(pages.page());
    sheet.setOnDismissListener(d -> grid.setAdapter(null));
    sheet.show();
  }

  private static final class Holder extends RecyclerView.ViewHolder {
    final ImageView image;
    final TextView number;
    volatile int page = -1;

    Holder(View cell) {
      super(cell);
      image = cell.findViewById(R.id.page_image);
      number = cell.findViewById(R.id.page_number);
    }
  }

  private static final class Adapter extends RecyclerView.Adapter<Holder> {
    private final LruCache<Integer, Bitmap> ready =
        new LruCache<Integer, Bitmap>(24 << 20) {
          @Override
          protected int sizeOf(Integer page, Bitmap bitmap) {
            return bitmap.getAllocationByteCount();
          }
        };
    private final PagesView pages;
    private final ColorFilter colors;
    private final BottomSheetDialog sheet;

    Adapter(PagesView pages, ColorFilter colors, BottomSheetDialog sheet) {
      this.pages = pages;
      this.colors = colors;
      this.sheet = sheet;
    }

    @Override
    public int getItemCount() {
      return pages.source().pageCount();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
      Holder holder =
          new Holder(
              LayoutInflater.from(parent.getContext()).inflate(R.layout.item_page, parent, false));
      holder.image.setColorFilter(colors);
      holder.itemView.setOnClickListener(
          v -> {
            int page = holder.page;
            sheet.dismiss();
            if (page >= 0) pages.show(page);
          });
      return holder;
    }

    /** Pages of a document never change their places. */
    @SuppressLint("RecyclerView")
    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
      Context c = holder.itemView.getContext();
      boolean current = position == pages.page();
      holder.page = position;
      holder.number.setText(String.valueOf(position + 1));
      GradientDrawable mark = new GradientDrawable();
      mark.setCornerRadius(Views.dp(c, 12));
      mark.setColor(current ? Views.color(c, androidx.appcompat.R.attr.colorPrimary) : 0);
      holder.number.setBackground(mark);
      holder.number.setTextColor(
          Views.color(c, current ? attr.colorOnPrimary : attr.colorOnSurfaceVariant));
      holder.itemView.setSelected(current);
      holder.itemView.setContentDescription(c.getString(R.string.reader_page, position + 1));
      Bitmap bitmap = ready.get(position);
      holder.image.setImageBitmap(bitmap);
      if (bitmap == null) draw(holder, position);
    }

    private void draw(Holder holder, int page) {
      pages.inBackground(
          () -> {
            // A fast scroll leaves many pages behind before their turn comes.
            if (holder.page != page) return;
            Bitmap drawn;
            try {
              drawn = pages.source().thumbnail(page);
            } catch (RuntimeException | OutOfMemoryError damaged) {
              return;
            }
            if (drawn == null) return;
            holder.image.post(
                () -> {
                  ready.put(page, drawn);
                  if (holder.page == page) holder.image.setImageBitmap(drawn);
                });
          });
    }

    @Override
    public void onViewRecycled(@NonNull Holder holder) {
      holder.page = -1;
      holder.image.setImageBitmap(null);
    }
  }
}
